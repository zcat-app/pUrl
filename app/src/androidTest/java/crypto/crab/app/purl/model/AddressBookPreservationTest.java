package crypto.crab.app.purl.model;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import io.realm.DynamicRealm;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class AddressBookPreservationTest {
    private static final String URL = "https://example.invalid/preserved?q=%C4%8D#part";
    private Context context;
    private File directory;
    private RealmConfiguration production;
    private RealmConfiguration previous;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "address-preservation-").toFile();
        production = AddressBookDatabase.configuration(directory, "fixture.realm");
        previous = Realm.getDefaultConfiguration();
        Realm.setDefaultConfiguration(production);
    }

    @After public void tearDown() {
        Realm.setDefaultConfiguration(previous);
        if (production != null) Realm.deleteRealm(production);
        if (directory != null) {
            final var files = directory.listFiles();
            if (files != null) for (final var file : files) file.delete();
            directory.delete();
        }
    }

    @Test public void productionPolicyRetainsLegacyRecordsAndDetachedDaoWrites() throws Exception {
        try (final var input = InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("realm-10.15.1.realm")) {
            Files.copy(input, new File(production.getPath()).toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        final var legacy = UrlRecordDao.findByUrl("https://example.invalid/saved?q=%C4%8D#section");
        assertNotNull(legacy);
        assertFalse(legacy.isManaged());
        assertEquals("Příliš žluťoučký", legacy.name);
        assertEquals("Legacy fixture", legacy.topic);
        assertEquals("Saved before dependency upgrade", legacy.description);
        assertEquals(123456789L, legacy.timestamp);
        legacy.description = "Detached draft";
        assertEquals("Saved before dependency upgrade", UrlRecordDao.findByUrl(legacy.url).description);
        UrlRecordDao.updateOrCreate(legacy);
        assertEquals("Detached draft", UrlRecordDao.findByUrl(legacy.url).description);
        final var nullable = UrlRecordDao.findByUrl("https://example.invalid/nullable");
        assertNull(nullable.topic);
        assertNull(nullable.description);
        assertEquals("Nullable fields", nullable.name);
        assertEquals(987654321L, nullable.timestamp);
        final var results = UrlRecordDao.findAllByTopics(Collections.singleton(null));
        assertEquals(1, results.size());
        assertFalse(results.get(0).isManaged());
        // Nullable historical topics must be displayable, not merely readable by Realm.
        try (final var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(activity -> assertEquals(View.VISIBLE, activity.findViewById(R.id.address_list).getVisibility()));
        }
        try (final var reopened = Realm.getInstance(production)) {
            assertEquals(2, reopened.where(UrlRecord.class).count());
        }
    }

    @Test public void newerSchemaIsRejectedByEveryDaoOperationWithoutErasingRecords() {
        final var newer = matching(2, false);
        seed(newer);
        assertStorageFailure(() -> UrlRecordDao.findByUrl(URL));
        assertStorageFailure(UrlRecordDao::findAllTopics);
        assertStorageFailure(() -> UrlRecordDao.findAllByTopics(Set.of("Synthetic topic")));
        assertStorageFailure(() -> UrlRecordDao.findAllByTopics(Collections.emptySet()));
        assertStorageFailure(() -> UrlRecordDao.updateOrCreate(record()));
        assertStorageFailure(() -> UrlRecordDao.deleteAddress(URL));
        assertRecordUnchanged(newer);
    }

    @Test public void incompatibleSchemaShapeIsRejectedWithoutErasingUnknownData() {
        seed(production);
        try (final var realm = DynamicRealm.getInstance(production)) {
            realm.executeTransaction(database -> {
                database.getSchema().get("UrlRecord")
                        .removeField("timestamp")
                        .addField("timestamp", String.class)
                        .addField("unknownSavedField", String.class);
                final var saved = database.where("UrlRecord").equalTo("url", URL).findFirst();
                saved.setString("name", "Original incompatible record");
                saved.setString("timestamp", "Legacy timestamp representation");
                saved.setString("unknownSavedField", "Preserve unknown content");
            });
        }
        assertStorageFailure(UrlRecordDao::findAllTopics);
        assertStorageFailure(() -> UrlRecordDao.updateOrCreate(record()));
        try (final var realm = DynamicRealm.getInstance(production)) {
            assertEquals(1, realm.getVersion());
            assertEquals(1, realm.where("UrlRecord").count());
            final var saved = realm.where("UrlRecord").equalTo("url", URL).findFirst();
            assertNotNull(saved);
            assertEquals("Original incompatible record", saved.getString("name"));
            assertEquals("Synthetic topic", saved.getString("topic"));
            assertEquals("Preserve all saved fields", saved.getString("description"));
            assertEquals("Legacy timestamp representation", saved.getString("timestamp"));
            assertEquals("Preserve unknown content", saved.getString("unknownSavedField"));
        }
    }

    @Test public void rejectedDatabaseShowsLoadFailureInsteadOfEmptyBookOrAddSuccess() {
        final var newer = matching(2, false);
        seed(newer);
        try (final var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(activity -> {
                final TextView message = activity.findViewById(R.id.address_list_info);
                assertEquals(activity.getString(R.string.saved_ui_error_body), message.getText().toString());
                assertEquals(View.VISIBLE, message.getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.address_list).getVisibility());
                assertFalse(activity.findViewById(R.id.add_address).isEnabled());
            });
        }
        try (final var scenario = launchDetail()) {
            scenario.onActivity(activity -> {
                assertDetailError(activity, R.string.address_book_unavailable);
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertFalse(activity.isFinishing());
            });
        }
        assertRecordUnchanged(newer);
    }

    @Test public void failedSavePreservesDraftAndOriginalRecord() {
        seed(production);
        try (final var scenario = launchDetail()) {
            // The real Realm transaction rejects UI-thread writes; reads still succeed.
            Realm.setDefaultConfiguration(matching(1, true));
            scenario.onActivity(activity -> {
                final EditText name = activity.findViewById(R.id.add_name);
                final EditText description = activity.findViewById(R.id.add_description);
                name.setText("Unsaved draft name");
                description.setText("Unsaved draft description");
                activity.findViewById(R.id.add_save).performClick();
                assertFalse(activity.isFinishing());
                assertDetailError(activity, R.string.address_book_save_failed);
                assertEquals("Unsaved draft name", name.getText().toString());
                assertEquals("Unsaved draft description", description.getText().toString());
            });
        }
        assertRecordUnchanged(production);
    }

    @Test public void failedDetailDeleteKeepsRecordAndActivityOpen() {
        seed(production);
        try (final var scenario = launchDetail()) {
            // The real Realm transaction rejects UI-thread writes; reads still succeed.
            Realm.setDefaultConfiguration(matching(1, true));
            scenario.onActivity(activity -> activity.findViewById(R.id.remove_address).performClick());
            clickDisplayedDialogAction(R.id.address_remove_yes);
            scenario.onActivity(activity -> {
                assertFalse(activity.isFinishing());
                assertDetailError(activity, R.string.address_book_delete_failed);
                final EditText name = activity.findViewById(R.id.add_name);
                assertEquals("Příliš žluťoučký", name.getText().toString());
            });
        }
        assertRecordUnchanged(production);
    }

    @Test public void failedListDeleteKeepsVisibleRowAndExplainsFailure() {
        seed(production);
        final var listWindow = new AtomicReference<View>();
        try (final var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(activity -> listWindow.set(activity.getWindow().getDecorView()));
            // The real Realm transaction rejects UI-thread writes; reads still succeed.
            Realm.setDefaultConfiguration(matching(1, true));
            onView(withId(R.id.address_more)).perform(click());
            clickDisplayedDialogAction(R.id.address_menu_delete);
            clickDisplayedDialogAction(R.id.address_remove_yes);
            onView(withId(R.id.address_remove_error)).inRoot(isDialog()).check((view, error) -> {
                if (error != null) throw error;
                assertEquals(View.VISIBLE, view.getVisibility());
                assertEquals(view.getContext().getString(R.string.address_book_delete_failed), ((TextView) view).getText().toString());
            });
            clickDisplayedDialogAction(R.id.address_remove_no);
            onView(withId(R.id.address_name)).inRoot(withDecorView(sameInstance(listWindow.get())))
                    .check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                final androidx.recyclerview.widget.RecyclerView rows = activity.findViewById(R.id.address_list);
                assertEquals(1, rows.getAdapter().getItemCount());
                assertTrue(rows.isShown());
            });
        }
        assertRecordUnchanged(production);
    }

    private static void clickDisplayedDialogAction(final int id) {
        // The confirmation may still animate. This test exercises the actual action's storage path.
        onView(withId(id)).inRoot(isDialog()).check(matches(isDisplayed()))
                .perform(new androidx.test.espresso.ViewAction() {
                    @Override public org.hamcrest.Matcher<View> getConstraints() { return isDisplayed(); }
                    @Override public String getDescription() { return "performClick"; }
                    @Override public void perform(final androidx.test.espresso.UiController controller, final View view) {
                        assertTrue(view.performClick());
                        controller.loopMainThreadUntilIdle();
                    }
                });
    }

    private ActivityScenario<AddressBookDetailActivity> launchDetail() {
        return ActivityScenario.launch(new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, URL));
    }

    /** Match the intended window first. A menu dismissal can briefly expose the list
     * before the confirmation gains focus. Never replay a destructive tap. */
    private static androidx.test.espresso.ViewAction oneSettledTap() {
        return new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<View> getConstraints() { return click().getConstraints(); }
            @Override public String getDescription() { return "one touchscreen tap after the window transition"; }
            @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                controller.loopMainThreadForAtLeast(750);
                assertTrue(view.isAttachedToWindow() && view.hasWindowFocus());
                assertTrue(view.isEnabled() && view.isClickable());
                assertTrue(click().getConstraints().matches(view));
                final var center = androidx.test.espresso.action.GeneralLocation.CENTER.calculateCoordinates(view);
                final var precision = androidx.test.espresso.action.Press.FINGER.describePrecision();
                final long start = android.os.SystemClock.uptimeMillis();
                final long end = start + android.view.ViewConfiguration.getTapTimeout() / 2;
                final var down = MotionEvent.obtain(start, start, MotionEvent.ACTION_DOWN,
                        center[0], center[1], 1f, 1f, 0, precision[0], precision[1], 0, 0);
                final var up = MotionEvent.obtain(start, end, MotionEvent.ACTION_UP,
                        center[0], center[1], 0f, 1f, 0, precision[0], precision[1], 0, 0);
                try {
                    down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    assertTrue("Both tap events injected", controller.injectMotionEventSequence(java.util.Arrays.asList(down, up)));
                } catch (androidx.test.espresso.InjectEventSecurityException failure) {
                    throw new AssertionError(failure);
                } finally {
                    up.recycle();
                    down.recycle();
                }
                controller.loopMainThreadUntilIdle();
            }
        };
    }

    @Test public void finalDeletionDuringSearchClearsTopicsInBothSkins() {
        final var appearance = SharedPreferencesUtils.getAppearance(context);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, old -> old.select(skin)));
                seed(production);
                try (final var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
                    scenario.onActivity(activity -> {
                        final EditText search = activity.findViewById(R.id.address_search);
                        search.requestFocus();
                        search.setText("unmatched");
                        assertTrue(search.isFocused());
                        search.setText("still unmatched");
                        assertTrue(search.isFocused());
                        search.setText("Příliš");
                        assertTrue(activity.findViewById(R.id.saved_topics).isShown());
                    });
                    onView(withId(R.id.address_more)).perform(oneSettledTap());
                    final var menu = allOf(isDialog(), withDecorView(hasDescendant(withId(R.id.address_menu_delete))));
                    onView(withId(R.id.saved_record_name)).inRoot(menu).check(matches(withText("Příliš žluťoučký")));
                    onView(withId(R.id.address_menu_delete)).inRoot(menu)
                            .check(matches(isDisplayed())).perform(oneSettledTap());
                    final var confirmation = allOf(isDialog(), withDecorView(hasDescendant(withId(R.id.address_remove_yes))));
                    onView(withId(R.id.address_remove_url)).inRoot(confirmation).check(matches(withText(URL)));
                    onView(withId(R.id.address_remove_yes)).inRoot(confirmation)
                            .check(matches(isDisplayed())).perform(oneSettledTap());
                    assertTrue(UrlRecordDao.findAllTopics().isEmpty());
                    assertNull(UrlRecordDao.findByUrl(URL));
                    scenario.onActivity(activity -> {
                        assertTrue(activity.findViewById(R.id.saved_no_match_card).isShown());
                        assertFalse(activity.findViewById(R.id.saved_topics).isShown());
                    });
                    final var replacement = record();
                    replacement.topic = "Fresh topic";
                    UrlRecordDao.updateOrCreate(replacement);
                    scenario.recreate();
                    final var recreated = new AtomicReference<View>();
                    scenario.onActivity(activity -> recreated.set(activity.getWindow().getDecorView()));
                    onView(withId(R.id.saved_topics)).inRoot(withDecorView(sameInstance(recreated.get())))
                            .check(matches(isDisplayed())).perform(oneSettledTap());
                    final var topics = allOf(isDialog(), withDecorView(hasDescendant(withText("Fresh topic"))));
                    onView(withText("Fresh topic")).inRoot(topics).check(matches(isDisplayed()));
                    onView(withText("Synthetic topic")).inRoot(topics)
                            .check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
                    androidx.test.espresso.Espresso.pressBack();
                    UrlRecordDao.deleteAddress(URL);
                }
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, old -> appearance);
        }
    }

    private RealmConfiguration matching(final long version, final boolean forbidUiWrites) {
        final var builder = new RealmConfiguration.Builder().directory(directory).name("fixture.realm")
                .schemaVersion(version).allowWritesOnUiThread(!forbidUiWrites);
        return builder.build();
    }

    private static UrlRecord record() {
        final var saved = new UrlRecord();
        saved.url = URL;
        saved.name = "Příliš žluťoučký";
        saved.topic = "Synthetic topic";
        saved.description = "Preserve all saved fields";
        saved.timestamp = 123456789L;
        return saved;
    }

    private static void seed(final RealmConfiguration configuration) {
        try (final var realm = Realm.getInstance(configuration)) {
            realm.executeTransaction(database -> database.copyToRealmOrUpdate(record()));
        }
    }

    private static void assertRecordUnchanged(final RealmConfiguration configuration) {
        try (final var realm = Realm.getInstance(configuration)) {
            assertEquals(1, realm.where(UrlRecord.class).count());
            final var managed = realm.where(UrlRecord.class).equalTo("url", URL).findFirst();
            assertNotNull(managed);
            // Test-APK field access is not Realm-woven; inspect an actual detached copy.
            final var saved = realm.copyFromRealm(managed);
            assertEquals(URL, saved.url);
            assertEquals("Příliš žluťoučký", saved.name);
            assertEquals("Synthetic topic", saved.topic);
            assertEquals("Preserve all saved fields", saved.description);
            assertEquals(123456789L, saved.timestamp);
        }
    }

    private static void assertStorageFailure(final Runnable operation) {
        try {
            operation.run();
            fail("An incompatible database must not be returned as an empty or successful operation");
        } catch (AddressBookException expected) {
            assertEquals("Address book storage operation failed", expected.getMessage());
            assertNull("Do not expose sensitive Realm diagnostic content", expected.getCause());
        }
    }

    private static void assertDetailError(final AddressBookDetailActivity activity, final int message) {
        final TextView error = activity.findViewById(R.id.address_storage_error);
        assertEquals(View.VISIBLE, error.getVisibility());
        assertEquals(activity.getString(message), error.getText().toString());
    }
}
