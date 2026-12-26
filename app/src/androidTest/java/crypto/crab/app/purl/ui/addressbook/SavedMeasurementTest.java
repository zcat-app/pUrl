package crypto.crab.app.purl.ui.addressbook;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferDatabaseFixture;
import crypto.crab.app.purl.model.BookmarkTransferRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** Opt-in measurements on a disposable book. No product timing threshold is assumed. */
@crypto.crab.app.purl.tor.IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class SavedMeasurementTest {
    private static final String TAG = "SavedMeasure";
    private static final String BASE = "https://example.invalid/";
    private File directory;
    private RealmConfiguration previous, configuration;

    @Before public void setUp() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("purlSavedMeasurement")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "saved-measure-").toFile();
        previous = Realm.getDefaultConfiguration();
        configuration = BookmarkTransferDatabaseFixture.configuration(directory, "fixture.realm");
        Realm.setDefaultConfiguration(configuration);
    }

    @After public void tearDown() {
        if (configuration == null) return;
        Realm.setDefaultConfiguration(previous);
        Realm.deleteRealm(configuration);
        final var files = directory.listFiles();
        if (files != null) for (final var file : files) file.delete();
        directory.delete();
    }

    // Stop at the first draw of the requested result, before compositor presentation.
    private static void measure(View view, String phase, CountDownLatch drawn,
                                Runnable mutation, BooleanSupplier ready) {
        final long start = System.nanoTime();
        mutation.run();
        final long synchronous = System.nanoTime() - start;
        Log.i(TAG, phase + " synchronousUs=" + synchronous / 1000);
        view.getViewTreeObserver().addOnDrawListener(new ViewTreeObserver.OnDrawListener() {
            private boolean done;
            @Override public void onDraw() {
                if (done || !ready.getAsBoolean()) return;
                done = true;
                Log.i(TAG, phase + " drawUs=" + (System.nanoTime() - start) / 1000);
                view.post(() -> {
                    view.getViewTreeObserver().removeOnDrawListener(this);
                    drawn.countDown();
                });
            }
        });
        view.invalidate();
    }

    private static BookmarkTransferRecord row(int index, String topic) {
        return new BookmarkTransferRecord(BASE + index, "Item " + index, topic,
                "Sample ".repeat(20) + (index % 2 == 0 ? "quartz" : "granite"), index, true);
    }

    private static void position(AddressBookActivity activity, String phase) {
        final RecyclerView list = activity.findViewById(R.id.address_list);
        final var layout = (LinearLayoutManager) list.getLayoutManager();
        if (phase.equals("afterEdit")) assertEquals(0, layout.findFirstVisibleItemPosition());
        else assertTrue("Expected a deep position across pause", layout.findFirstVisibleItemPosition() > 500);
        Log.i(TAG, phase + " first=" + layout.findFirstVisibleItemPosition()
                + " count=" + list.getAdapter().getItemCount());
    }

    @Test public void clearSearchAfterNoMatchesRestoresExistingBook() {
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(List.of(row(1, "Topic"))));
        try (var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(a -> {
                assertEquals(View.GONE, a.findViewById(R.id.address_clear_search).getVisibility());
                a.<EditText>findViewById(R.id.address_search).setText("Weekend");
            });
            scenario.recreate();
            scenario.onActivity(a -> {
                assertTrue(a.findViewById(R.id.saved_no_match_card).isShown());
                View clear = a.findViewById(R.id.address_clear_search);
                assertTrue(clear.isShown());
                assertTrue(clear.performClick());
                assertEquals("", a.<EditText>findViewById(R.id.address_search).getText().toString());
                assertEquals(View.GONE, clear.getVisibility());
                assertEquals(1, a.<RecyclerView>findViewById(R.id.address_list).getAdapter().getItemCount());
            });
        }
    }

    @Test public void searchToDrawAndReturn() throws Exception {
        final var rows = new ArrayList<BookmarkTransferRecord>();
        for (int i = 0; i < 2000; i++) rows.add(row(i, "Topic " + i % 20));
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(rows));
        try (var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(activity -> activity.<RecyclerView>findViewById(R.id.address_list).scrollToPosition(600));
            scenario.onActivity(activity -> position(activity, "beforePause"));
            scenario.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> position(activity, "resumed"));
            for (final String query : List.of("q", "qu", "qua", "quar", "quart", "quartz", "")) {
                final var drawn = new CountDownLatch(1);
                final int count = query.isEmpty() ? 2000 : 1000;
                scenario.onActivity(activity -> {
                    final EditText search = activity.findViewById(R.id.address_search);
                    final RecyclerView list = activity.findViewById(R.id.address_list);
                    measure(list, "searchLength=" + query.length(), drawn, () -> search.setText(query),
                            () -> list.isShown() && list.getAdapter().getItemCount() == count
                                    && !list.hasPendingAdapterUpdates());
                });
                assertTrue("Expected result draw", drawn.await(15, TimeUnit.SECONDS));
                scenario.onActivity(activity -> position(activity, "afterEdit"));
            }
        }
    }

    @Test public void deepFilteredPositionSurvivesRecreationOnlyUntilNextEdit() {
        final var rows = new ArrayList<BookmarkTransferRecord>();
        for (int i = 0; i < 1600; i++) rows.add(row(i, "Topic"));
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(rows));
        try (var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            scenario.onActivity(activity -> activity.<EditText>findViewById(R.id.address_search).setText("q"));
            scenario.onActivity(activity -> activity.<RecyclerView>findViewById(R.id.address_list).scrollToPosition(600));
            scenario.onActivity(activity -> position(activity, "beforePause"));
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertEquals("q", activity.<EditText>findViewById(R.id.address_search).getText().toString());
                position(activity, "rotated");
                activity.<EditText>findViewById(R.id.address_search).setText("qu");
            });
            scenario.onActivity(activity -> position(activity, "afterEdit"));
        }
    }

    @Test public void longNoteEditThenSave() throws Exception {
        for (final int length : new int[]{1024, 2048, 2049, 65536, 65537}) {
            final String note = "x".repeat(length);
            final String expected = length > 2048 ? "" : note;
            final String url = BASE + length;
            try (var scenario = ActivityScenario.launch(AddressBookDetailActivity.class)) {
                scenario.onActivity(activity -> {
                    activity.<EditText>findViewById(R.id.add_name).setText("Fixture");
                    activity.<EditText>findViewById(R.id.add_url).setText(url);
                });
                final var drawn = new CountDownLatch(1);
                scenario.onActivity(activity -> {
                    final EditText editor = activity.findViewById(R.id.add_description);
                    measure(editor, "noteLength=" + length, drawn, () -> editor.setText(note),
                            () -> editor.length() == expected.length() && editor.getLayout() != null);
                });
                assertTrue("Expected note layout", drawn.await(30, TimeUnit.SECONDS));
                scenario.onActivity(activity -> {
                    final long start = System.nanoTime();
                    assertTrue(activity.findViewById(R.id.add_save).performClick());
                    Log.i(TAG, "saveLength=" + length + " synchronousUs=" + (System.nanoTime() - start) / 1000);
                });
                final var record = UrlRecordDao.findByUrl(url);
                Log.i(TAG, "length=" + length + " stored=" + (record != null));
                assertTrue(record != null);
                assertEquals(expected, record.description);
            }
        }
    }

    private static void label(AddressBookActivity activity, String phase) {
        final TextView label = activity.findViewById(R.id.saved_topics);
        final String value = label.getText().toString();
        assertTrue(label.isShown());
        assertTrue(value.contains(phase.equals("uncheckedAll")
                ? activity.getString(R.string.saved_ui_none_selected) : "Alpha"));
        Log.i(TAG, phase + " visible=" + label.isShown() + " namesMissing=" + value.contains("Alpha")
                + " emptySuffix=" + value.trim().endsWith(":"));
    }

    // RESUMED can precede the recreated window becoming a touch target. Wait for a
    // focused draw and the next frame before sending the single real Topics click.
    private static void awaitTopicsWindow(ActivityScenario<AddressBookActivity> scenario) throws InterruptedException {
        final var ready = new CountDownLatch(1);
        scenario.onActivity(activity -> {
            final View topics = activity.findViewById(R.id.saved_topics);
            topics.getViewTreeObserver().addOnDrawListener(new ViewTreeObserver.OnDrawListener() {
                private boolean posted;
                @Override public void onDraw() {
                    if (posted) return;
                    if (!topics.hasWindowFocus()) {
                        topics.postInvalidateOnAnimation();
                        return;
                    }
                    posted = true;
                    topics.postOnAnimation(() -> {
                        topics.getViewTreeObserver().removeOnDrawListener(this);
                        ready.countDown();
                    });
                }
            });
            topics.invalidate();
        });
        assertTrue("Recreated Topics window did not draw with focus", ready.await(5, TimeUnit.SECONDS));
        // API 36 can still have no touchable window at the button center during the
        // recreation transition. Pump the main loop before the click, never retry it.
        onView(withId(R.id.saved_topics)).perform(new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<View> getConstraints() {
                return click().getConstraints();
            }
            @Override public String getDescription() {
                return "let the recreated Saved window finish its input transition";
            }
            @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                controller.loopMainThreadForAtLeast(750);
                assertTrue("Topics lost its focused window", view.isAttachedToWindow() && view.hasWindowFocus());
                assertTrue("Topics is not actionable", view.isShown() && view.isEnabled() && view.isClickable());
            }
        });
    }

    @Test public void missingAndEmptyTopicSelection() throws InterruptedException {
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(
                List.of(row(1, "Alpha"), row(2, "Beta"))));
        try (var scenario = ActivityScenario.launch(AddressBookActivity.class)) {
            onView(withId(R.id.saved_topics)).perform(click());
            onView(withText(R.string.saved_ui_all)).inRoot(isDialog()).perform(click());
            scenario.onActivity(activity -> label(activity, "uncheckedAll"));
            onView(withText("Alpha")).inRoot(isDialog()).perform(click());
            androidx.test.espresso.Espresso.pressBack();
            scenario.onActivity(activity -> {
                label(activity, "selected");
                assertTrue(activity.<TextView>findViewById(R.id.saved_topics).getText().toString().contains("Alpha"));
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            UrlRecordDao.deleteAddress(BASE + 1);
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> label(activity, "deleted"));
            scenario.recreate();
            scenario.onActivity(activity -> label(activity, "rotated"));
            awaitTopicsWindow(scenario);
            onView(withId(R.id.saved_topics)).perform(click());
            onView(withText("Alpha")).inRoot(isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.matches(
                    androidx.test.espresso.matcher.ViewMatchers.isChecked())).perform(click());
            scenario.onActivity(activity -> label(activity, "uncheckedAll"));
            onView(withText(R.string.saved_ui_all)).inRoot(isDialog()).perform(click());
            androidx.test.espresso.Espresso.pressBack();
            scenario.onActivity(activity -> {
                final RecyclerView list = activity.findViewById(R.id.address_list);
                assertTrue(list.isShown());
                assertEquals(1, list.getAdapter().getItemCount());
            });
        }
    }
}
