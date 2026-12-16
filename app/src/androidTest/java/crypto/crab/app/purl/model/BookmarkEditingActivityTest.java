package crypto.crab.app.purl.model;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.ClipData;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.BaseInputConnection;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.DraftBackInput;
import crypto.crab.app.purl.ui.LongUrlEntryTest;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.web.ViewerTestReadiness;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import io.realm.Realm;
import io.realm.RealmConfiguration;

@RunWith(AndroidJUnit4.class)
public class BookmarkEditingActivityTest {
    private static final String A = "https://example.invalid/a";
    private static final String B = "https://example.invalid/b?q=%2f&q=2#part?x=3";
    private static final String C = "https://example.invalid/c";
    private Context context;
    private File directory;
    private RealmConfiguration configuration;
    private RealmConfiguration previous;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        directory = Files.createTempDirectory(context.getCacheDir().toPath(), "bookmark-edit-ui-").toFile();
        configuration = AddressBookDatabase.configuration(directory, "fixture.realm");
        previous = Realm.getDefaultConfiguration();
        Realm.setDefaultConfiguration(configuration);
    }

    @After public void tearDown() {
        Realm.setDefaultConfiguration(previous);
        if (configuration != null) Realm.deleteRealm(configuration);
        if (directory != null) {
            final var files = directory.listFiles();
            if (files != null) for (final var file : files) file.delete();
            directory.delete();
        }
    }

    @Test public void bothSkinsDistinguishInvalidLongLinkCommandsAndDispatchExactCorrection() {
        final var original = SharedPreferencesUtils.getAppearance(context);
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var launched = new AtomicReference<Intent>();
        final var monitor = viewerMonitor(launched);
        final String exact = A + "x".repeat(6026 - A.length() - 3) + "é🌍";
        seed(exact, "original");
        instrumentation.addMonitor(monitor);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, old -> original.select(skin)));
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                launched.set(null);
                try (final var editor = edit(exact)) {
                    editor.onActivity(activity -> {
                        assertEquals(skin, activity.presentation().skin());
                        final EditText field = activity.findViewById(R.id.add_url);
                        assertEquals(exact, field.getText().toString());
                        assertTrue(field.isHorizontallyScrollable());
                        LongUrlEntryTest.assertWrapping(field);
                        field.setText(exact + " bad");
                    });
                    editor.recreate();
                    awaitFocus(editor);
                    editor.onActivity(activity -> {
                        final var clipboard = activity.getSystemService(ClipboardManager.class);
                        final var before = clipboard.getPrimaryClip();
                        try {
                            clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "unchanged"));
                            for (final String invalid : new String[]{exact + " bad", "invalid"}) {
                                if (invalid.length() < 5000) set(activity, R.id.add_url, invalid);
                                assertEquals(invalid, text(activity, R.id.add_url));
                                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                                assertError(activity, R.id.add_url_error, R.string.error_add_not_valid_url);
                                assertError(activity, R.id.add_save_reason, zorro
                                        ? R.string.editor_save_reason_zorro : R.string.editor_save_reason_clear);
                                for (int id : new int[]{R.id.add_visit, R.id.add_clipboard}) {
                                    final var command = activity.findViewById(id);
                                    assertEquals(zorro, command.isEnabled());
                                    if (zorro) {
                                        assertTrue(command.isClickable());
                                        assertTrue(command.performClick());
                                        assertError(activity, R.id.add_url_error, R.string.error_add_not_valid_url);
                                    }
                                }
                                assertNull(launched.get());
                                assertEquals("unchanged", clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                            }
                            set(activity, R.id.add_url, exact);
                            assertTrue(activity.findViewById(R.id.add_save).isEnabled());
                            assertTrue(activity.findViewById(R.id.add_clipboard).isEnabled());
                            assertTrue(activity.findViewById(R.id.add_visit).isEnabled());
                            activity.findViewById(R.id.add_clipboard).performClick();
                            assertEquals(exact, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                            activity.findViewById(R.id.add_visit).performClick();
                            assertNotNull(launched.get());
                            assertEquals(exact, launched.get().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                        } finally {
                            if (before == null) clipboard.clearPrimaryClip();
                            else clipboard.setPrimaryClip(before);
                        }
                    });
                }
                assertOriginal(exact, "original");
            }
        } finally {
            instrumentation.removeMonitor(monitor);
            assertTrue(SharedPreferencesUtils.updateAppearance(context, old -> original));
        }
    }

    @Test public void legacyPureDeletionAndWholeRefusalPreserveTheEditedKey() {
        final String exact = LongUrlEntryTest.segmented(65540);
        final String deleted = exact.substring(0, 30) + exact.substring(31);
        seed(exact, "original");
        try (final var editor = edit(exact)) {
            editor.onActivity(activity -> {
                final EditText field = activity.findViewById(R.id.add_url);
                field.setSelection(30, 32);
                field.getText().replace(30, 32, "xyz");
                assertEquals(exact, field.getText().toString());
                field.setText(LongUrlEntryTest.segmented(65537));
                assertEquals(exact, field.getText().toString());
                assertEquals(30, field.getSelectionStart());
                assertEquals(32, field.getSelectionEnd());
                field.getText().delete(30, 31);
                assertEquals(deleted, field.getText().toString());
                assertEquals(65539, field.length());
                field.getText().insert(30, "x");
                assertEquals(deleted, field.getText().toString());
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertEquals(deleted, text(activity, R.id.add_url));
                set(activity, R.id.add_name, "edited");
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.add_save_reason, R.string.editor_url_limit);
                activity.findViewById(R.id.add_save).performClick(); // even a direct listener call must refuse
                assertEquals(deleted, text(activity, R.id.add_url));
                assertEquals("edited", text(activity, R.id.add_name));
            });
        }
        assertOriginal(exact, "original");
        assertNull(UrlRecordDao.findByUrl(deleted));
        assertNull(UrlRecordDao.findByUrl(exact.substring(0, 5000)));
        assertNull(UrlRecordDao.findByUrl(LongUrlEntryTest.segmented(65537)));
    }

    @Test public void longOriginalSurvivesRefusalRecreationAndMetadataSave() {
        assertMetadataSave(A + "x".repeat(6026 - A.length() - 3) + "é🌍");
    }

    @Test public void maximumAndLegacyOriginalSurviveRecreationAndMetadataSave() {
        assertMetadataSave(LongUrlEntryTest.segmented(65536));
        assertMetadataSave(LongUrlEntryTest.segmented(65540));
    }

    private void assertMetadataSave(String exact) {
        seed(exact, "original");
        try (final var editor = edit(exact)) {
            editor.onActivity(activity -> {
                final EditText url = activity.findViewById(R.id.add_url);
                assertEquals(exact, url.getText().toString());
                if (exact.length() == 6026) {
                    url.setSelection(20, 25);
                    url.getText().replace(url.getSelectionStart(), url.getSelectionEnd(),
                            LongUrlEntryTest.segmented(65537 - exact.length() + 5));
                    assertEquals(exact, url.getText().toString());
                }
                set(activity, R.id.add_name, "edited");
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertEquals(exact, text(activity, R.id.add_url));
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        assertEquals("edited", UrlRecordDao.findByUrl(exact).name);
        assertNull(UrlRecordDao.findByUrl(exact.substring(0, 5000)));
    }

    @Test public void longIncomingAddKeepsTailAndRefusesOversizeBeforeConflict() {
        final String exact = A + "x".repeat(6000) + "é🌍";
        try (final var editor = ActivityScenario.<AddressBookDetailActivity>launch(
                new Intent(context, AddressBookDetailActivity.class)
                        .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, exact))) {
            seed(exact, "destination");
            editor.onActivity(activity -> {
                assertEquals(exact, text(activity, R.id.add_url));
                set(activity, R.id.add_name, "draft");
                activity.findViewById(R.id.add_save).performClick();
                assertEquals(exact, text(activity, R.id.add_url));
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.add_save_reason, R.string.editor_url_limit);
                assertEquals("draft", text(activity, R.id.add_name));
            });
            assertOriginal(exact, "destination");
            assertNull(UrlRecordDao.findByUrl(exact.substring(0, 5000)));
        }
    }

    @Test public void exactLimitRemainsActionableAndOverLimitDraftCanBeCorrected() {
        final String exact = A + "x".repeat(2048 - A.length() - 6) + "é🌍";
        try (final var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                draft(activity, exact + "x");
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.add_save_reason, R.string.editor_url_limit);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, exact + "x");
                set(activity, R.id.add_url, exact);
                assertTrue(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.add_save_reason, R.string.editor_url_fits);
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        assertSaved(exact);
        assertNull(UrlRecordDao.findByUrl(exact + "x"));
    }

    @Test public void inlineMetadataErrorsRejectWholeEditAndRetainDraft() {
        final String oversized = "é ".repeat(1366);
        try (final var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                draft(activity, A);
                set(activity, R.id.add_name, "   ");
                set(activity, R.id.add_topic, oversized);
                assertEquals("  topic draft  ", text(activity, R.id.add_topic));
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.add_name_error, R.string.error_add_empty_name);
                set(activity, R.id.add_topic, oversized);
                set(activity, R.id.add_name, oversized);
                assertError(activity, R.id.add_name_error, R.string.editor_name_limit);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertEquals("  topic draft  ", text(activity,R.id.add_topic));
                assertEquals("   ", text(activity,R.id.add_name));
                final com.google.android.material.textfield.TextInputLayout topic = activity.findViewById(R.id.add_topic_layout);
                assertEquals(activity.getString(R.string.editor_topic_limit),topic.getError().toString());
                assertError(activity, R.id.add_name_error, R.string.editor_name_limit);
            });
        }
        assertNull(UrlRecordDao.findByUrl(A));
    }

    @Test public void unchangedLegacyLinkWarnsOnlyBeyondBackupLimitAndKeepsOptionalIdentity() {
        for (int length : new int[]{16384,16385}) {
            final String exact = A + "x".repeat(length - A.length());
            final var old = new UrlRecord();
            old.url = exact; old.name = "original"; old.topic = " padded "; old.description = null;
            UrlRecordDao.updateOrCreate(old);
            try (final var editor = edit(exact)) {
                editor.recreate();
                editor.onActivity(activity -> {
                    assertTrue(activity.findViewById(R.id.add_save).isEnabled());
                    assertError(activity, R.id.add_save_reason,
                            length == 16384 ? R.string.editor_url_unchanged : R.string.editor_url_backup);
                    set(activity, R.id.add_name,"updated");
                    activity.findViewById(R.id.add_save).performClick();
                });
            }
            final var saved = UrlRecordDao.findByUrl(exact);
            assertEquals("updated",saved.name);
            assertEquals(" padded ",saved.topic);
            assertNull(saved.description);
        }
    }

    @Test public void legacyOversizedNameAndTopicRemainExactAndIdentified() {
        final var old = new UrlRecord();
        old.url = A;
        old.name = "old name ".repeat(600);
        old.topic = " old topic ".repeat(470);
        old.description = "original";
        UrlRecordDao.updateOrCreate(old);
        try (final var editor = edit(A)) {
            editor.recreate();
            editor.onActivity(activity -> {
                assertLegacyPreview(activity, old.name, old.topic);
                final String warning = activity.<TextView>findViewById(R.id.add_save_reason).getText().toString();
                assertTrue(warning.contains(activity.getString(R.string.editor_name)));
                assertTrue(warning.contains(activity.getString(R.string.editor_topic)));
                set(activity,R.id.add_description,"new");
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        final var saved = UrlRecordDao.findByUrl(A);
        assertEquals(old.name,saved.name);
        assertEquals(old.topic,saved.topic);
        assertEquals("new",saved.description);
    }

    @Test public void freshAddAndNativeSuggestionPopupRespectNoteBoundary() {
        for (boolean fits : new boolean[]{true, false}) {
            String prefix = "x".repeat(fits ? 2043 : 2044) + " ";
            String original = prefix + "wrd";
            try (var scenario = ActivityScenario.launch(AddressBookDetailActivity.class)) {
                scenario.onActivity(activity -> {
                    if (!activity.findViewById(R.id.saved_optional).isShown())
                        activity.findViewById(R.id.saved_details).performClick();
                    EditText note = activity.findViewById(R.id.add_description);
                    note.setShowSoftInputOnFocus(false);
                    assertTrue(note.requestFocus());
                    // No setText first. Exercise the initially inflated Editable.
                    note.getText().append("x".repeat(2049));
                    assertEquals(0, note.length());
                    note.getText().append(original);
                    note.setSelection(original.length() - 1);
                    activity.<android.widget.ScrollView>findViewById(R.id.editor_scroll).scrollTo(0, Integer.MAX_VALUE);
                });
                scenario.onActivity(activity -> {
                    EditText note = activity.findViewById(R.id.add_description);
                    note.requestFocus();
                    note.setSelection(original.length() - 1);
                    var span = new android.text.style.SuggestionSpan(activity, new String[]{"word"},
                            android.text.style.SuggestionSpan.FLAG_EASY_CORRECT);
                    note.getText().setSpan(span, prefix.length(), original.length(),
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    assertTrue(note.onTextContextMenuItem(android.R.id.replaceText));
                });
                onView(androidx.test.espresso.matcher.ViewMatchers.withText("word"))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isPlatformPopup())
                        .perform(androidx.test.espresso.action.ViewActions.click());
                scenario.onActivity(activity -> {
                    EditText note = activity.findViewById(R.id.add_description);
                    assertEquals(fits ? prefix + "word" : original, note.getText().toString());
                    int cursor = fits ? prefix.length() + 4 : original.length() - 1;
                    assertEquals(cursor, note.getSelectionStart());
                    assertEquals(cursor, note.getSelectionEnd());
                    if (!fits) {
                        com.google.android.material.textfield.TextInputLayout field =
                                activity.findViewById(R.id.add_description_layout);
                        assertEquals(activity.getString(R.string.editor_note_refused), field.getError().toString());
                    }
                });
            }
        }
    }

    private static void assertLegacyPreview(AddressBookDetailActivity activity, String name, String topic) {
        assertEquals(name.substring(0, 31) + "…", text(activity, R.id.add_name));
        assertEquals(topic.substring(0, 31) + "…", text(activity, R.id.add_topic));
        assertFalse(activity.findViewById(R.id.add_name).isEnabled());
        assertFalse(activity.findViewById(R.id.add_topic).isEnabled());
        assertTrue(activity.findViewById(R.id.add_replace_name).isShown());
        assertTrue(activity.findViewById(R.id.add_replace_topic).isShown());
        assertEquals(0, activity.<android.view.ViewGroup>findViewById(R.id.add_topic_suggestions).getChildCount());
    }

    @Test public void explicitNameReplacementKeepsLongButExportableTopic() {
        var old = new UrlRecord();
        old.url = A;
        old.name = "n".repeat(201);
        old.topic = "t".repeat(61);
        UrlRecordDao.updateOrCreate(old);
        try (var scenario = edit(A)) {
            scenario.onActivity(activity -> {
                assertLegacyPreview(activity, old.name, old.topic);
                assertFalse(activity.findViewById(R.id.add_save_reason_row).isShown());
                activity.findViewById(R.id.add_replace_name).performClick();
                set(activity, R.id.add_name, "🌍".repeat(200));
            });
            scenario.recreate();
            scenario.onActivity(activity -> activity.findViewById(R.id.add_save).performClick());
        }
        assertEquals("🌍".repeat(200), UrlRecordDao.findByUrl(A).name);
        assertEquals(old.topic, UrlRecordDao.findByUrl(A).topic);
    }

    @Test public void surroundingDeletionChecksBothSidesBeforeChangingTheDraft() {
        try (var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                draft(activity, A);
                for (int id : new int[]{R.id.add_name, R.id.add_topic, R.id.add_description}) {
                    EditText field = activity.findViewById(id);
                    field.requestFocus();
                    field.setText("A𠀀BY");
                    field.setSelection(3, 4);
                    var ime = field.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
                    assertFalse(ime.deleteSurroundingText(1, 1));
                    assertEquals("A𠀀BY", field.getText().toString());
                    assertEquals(3, field.getSelectionStart());
                    assertEquals(4, field.getSelectionEnd());
                    assertTrue(ime.deleteSurroundingText(2, 1));
                    assertEquals("AB", field.getText().toString());

                    field.setText("AXB𠀀Y");
                    field.setSelection(2);
                    assertTrue(ime.setComposingRegion(2, 3));
                    assertFalse(ime.deleteSurroundingText(1, 1));
                    assertEquals("AXB𠀀Y", field.getText().toString());
                    assertEquals(2, field.getSelectionStart());
                    assertEquals(2, field.getSelectionEnd());
                    assertEquals(2, BaseInputConnection.getComposingSpanStart(field.getText()));
                    assertEquals(3, BaseInputConnection.getComposingSpanEnd(field.getText()));
                    assertTrue(ime.deleteSurroundingText(1, 2));
                    assertEquals("ABY", field.getText().toString());
                    assertTrue(ime.finishComposingText());
                }
            });
        }
    }

    @Test public void extremeSurroundingDeletionKeepsSelectionAndComposition() throws InterruptedException {
        try (var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            final int[] ids = {R.id.add_name, R.id.add_topic, R.id.add_description};
            final EditText[] controls = new EditText[ids.length];
            final var ready = new java.util.concurrent.CountDownLatch(ids.length);
            editor.onActivity(activity -> {
                draft(activity, A);
                final android.view.ViewGroup content = activity.findViewById(android.R.id.content);
                for (int i = 0; i < ids.length; i++) {
                    EditText field = activity.findViewById(ids[i]);
                    EditText stock = controls[i] = new EditText(activity);
                    stock.setInputType(field.getInputType());
                    stock.setImeOptions(field.getImeOptions());
                    stock.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                        @Override public void onLayoutChange(View view, int l, int t, int r, int b,
                                                             int oldL, int oldT, int oldR, int oldB) {
                            view.removeOnLayoutChangeListener(this);
                            ready.countDown();
                        }
                    });
                    content.addView(stock, android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                }
            });
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            editor.onActivity(activity -> {
                for (int i = 0; i < ids.length; i++) {
                    EditText field = activity.findViewById(ids[i]);
                    final var expected = surroundingSelection(controls[i], false);
                    final var actual = surroundingSelection(field, true);
                    assertArrayEquals("Selection direction for " + ids[i], expected, actual);
                }
            });
        }
    }

    private static int[] surroundingSelection(EditText field, boolean extreme) {
        assertTrue(field.isLaidOut());
        assertTrue(field.requestFocus());
        // Editor.sendOnTextChanged can order a reversed selection when its native
        // selection controller exists. Initialize it identically on both widgets.
        final long now = SystemClock.uptimeMillis();
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_CANCEL}) {
            final var event = android.view.MotionEvent.obtain(now, now, action, 1f, 1f, 0);
            try { field.onTouchEvent(event); }
            finally { event.recycle(); }
        }
        field.setText("abcd");
        field.setSelection(2, 3);
        var ime = field.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
        assertTrue(ime.deleteSurroundingText(1, extreme ? Integer.MAX_VALUE : 1));
        assertEquals("ac", field.getText().toString());
        assertEquals(1, field.getSelectionStart());
        assertEquals(2, field.getSelectionEnd());

        field.setText("abcdef");
        field.setSelection(3, 2);
        assertTrue(ime.setComposingRegion(1, 4));
        assertEquals(3, field.getSelectionStart());
        assertEquals(2, field.getSelectionEnd());
        assertEquals(1, BaseInputConnection.getComposingSpanStart(field.getText()));
        assertEquals(4, BaseInputConnection.getComposingSpanEnd(field.getText()));
        assertTrue(ime.deleteSurroundingText(extreme ? Integer.MAX_VALUE : 1,
                extreme ? Integer.MAX_VALUE : 2));
        assertEquals("bcd", field.getText().toString());
        final int start = field.getSelectionStart();
        final int end = field.getSelectionEnd();
        assertEquals(1, Math.min(start, end));
        assertEquals(2, Math.max(start, end));
        assertEquals(0, BaseInputConnection.getComposingSpanStart(field.getText()));
        assertEquals(3, BaseInputConnection.getComposingSpanEnd(field.getText()));
        assertTrue(ime.finishComposingText());
        return new int[]{start, end};
    }

    @Test public void accessibilityPasteReportsActualReplacementAndMenuConsumesRefusal() {
        try (var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            awaitFocus(editor);
            editor.onActivity(activity -> {
                draft(activity, A);
                final var clipboard = activity.getSystemService(ClipboardManager.class);
                for (int id : new int[]{R.id.add_name, R.id.add_topic, R.id.add_description}) {
                    EditText field = activity.findViewById(id);
                    assertTrue(field.requestFocus());
                    boolean note = id == R.id.add_description;
                    String full = "x".repeat(note ? 2048 : id == R.id.add_name ? 200 : 60);
                    field.setText(full);
                    field.setSelection(1, 2);
                    clipboard.setPrimaryClip(ClipData.newPlainText("fixture", note ? "é" : "yz"));
                    assertFalse(field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_PASTE, null));
                    assertEquals(full, field.getText().toString());
                    assertEquals(1, field.getSelectionStart());
                    assertEquals(2, field.getSelectionEnd());
                    if (id == R.id.add_name) {
                        assertError(activity, R.id.add_name_error, R.string.editor_name_limit);
                    } else {
                        com.google.android.material.textfield.TextInputLayout layout = activity.findViewById(
                                note ? R.id.add_description_layout : R.id.add_topic_layout);
                        assertEquals(activity.getString(note ? R.string.editor_note_paste_refused
                                : R.string.editor_topic_limit), layout.getError().toString());
                    }
                    assertTrue(field.onTextContextMenuItem(android.R.id.paste));
                    assertEquals(full, field.getText().toString());
                    clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "z"));
                    assertTrue(field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_PASTE, null));
                    assertEquals("xz" + full.substring(2), field.getText().toString());
                    assertEquals(2, field.getSelectionStart());
                    assertEquals(2, field.getSelectionEnd());
                }
            });
        }
    }

    @Test public void accessibilityReplacementReportsRefusalWithoutMovingSelection() {
        try (var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                draft(activity, A);
                for (int id : new int[]{R.id.add_name, R.id.add_topic, R.id.add_description}) {
                    EditText field = activity.findViewById(id);
                    field.requestFocus();
                    field.setText("keep this");
                    field.setSelection(1, 4);
                    var args = new android.os.Bundle();
                    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                            "x".repeat(2049));
                    assertFalse(field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args));
                    assertEquals("keep this", field.getText().toString());
                    assertEquals(1, field.getSelectionStart());
                    assertEquals(4, field.getSelectionEnd());
                    if (id == R.id.add_name) {
                        assertError(activity, R.id.add_name_error, R.string.editor_name_limit);
                    } else {
                        boolean topic = id == R.id.add_topic;
                        com.google.android.material.textfield.TextInputLayout layout = activity.findViewById(
                                topic ? R.id.add_topic_layout : R.id.add_description_layout);
                        assertEquals(activity.getString(topic ? R.string.editor_topic_limit
                                : R.string.editor_note_refused), layout.getError().toString());
                    }
                    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "new");
                    assertTrue(field.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args));
                    assertEquals("new", field.getText().toString());
                    assertEquals(3, field.getSelectionStart());
                    assertEquals(3, field.getSelectionEnd());
                }
            });
        }
    }

    @Test public void metadataImeAndPasteRespectCompositionAndSupplementaryBoundaries() {
        try (var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                for (int id : new int[]{R.id.add_name, R.id.add_topic}) {
                    EditText field = activity.findViewById(id);
                    field.requestFocus();
                    String full = "🌍".repeat(id == R.id.add_name ? 200 : 60);
                    field.setText(full);
                    field.setSelection(0, 2);
                    var clip = ClipData.newPlainText("fixture", "x");
                    clip.addItem(new ClipData.Item("y"));
                    androidx.core.view.ViewCompat.performReceiveContent(field,
                            new androidx.core.view.ContentInfoCompat.Builder(clip,
                                    androidx.core.view.ContentInfoCompat.SOURCE_CLIPBOARD).build());
                    assertEquals(full, field.getText().toString());
                    assertEquals(0, field.getSelectionStart());
                    assertEquals(2, field.getSelectionEnd());
                    var ime = field.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
                    assertTrue(ime.setComposingRegion(0, 2));
                    assertFalse(ime.setComposingText("xy", 1));
                    assertFalse(ime.commitText("xy", 1));
                    assertEquals(0, android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText()));
                    assertEquals(2, android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(field.getText()));
                    assertTrue(ime.commitText("🙂", 1));
                    assertEquals("🙂" + full.substring(2), field.getText().toString());
                    field.getText().delete(0, 1);
                    assertEquals("🙂" + full.substring(2), field.getText().toString());
                    // Isolate this undo step from the IME's preceding composing transaction.
                    field.setText("🙂" + full.substring(2));
                    field.setSelection(2);
                    field.getText().delete(0, 2);
                    assertEquals(full.substring(2), field.getText().toString());
                    assertTrue(field.onTextContextMenuItem(android.R.id.undo));
                    assertEquals("🙂" + full.substring(2), field.getText().toString());
                }
            });
        }
    }

    @Test public void oversizedDraftAndLegacyIdentitySurviveStopAndRecreation() {
        var random = new java.util.Random(37);
        String name = random.ints(270000, 'a', 'z' + 1).collect(StringBuilder::new,
                StringBuilder::appendCodePoint, StringBuilder::append).toString();
        String topic = new StringBuilder(name).reverse().toString();
        var legacy = new UrlRecord();
        legacy.url = A;
        legacy.name = name;
        legacy.topic = topic;
        legacy.timestamp = 123;
        UrlRecordDao.updateOrCreate(legacy);
        try (var scenario = edit(A)) {
            scenario.onActivity(activity -> {
                assertLegacyPreview(activity, name, topic);
                activity.findViewById(R.id.add_replace_name).performClick();
                activity.findViewById(R.id.add_replace_topic).performClick();
                set(activity, R.id.add_name, topic);
                set(activity, R.id.add_topic, name);
                assertEquals("", text(activity, R.id.add_name));
                assertEquals("", text(activity, R.id.add_topic));
                activity.findViewById(R.id.add_save).performClick();
                assertFalse(activity.isFinishing());
                set(activity, R.id.add_name, topic.substring(0, 200));
                set(activity, R.id.add_topic, name.substring(0, 60));
                set(activity, R.id.add_name, topic);
                set(activity, R.id.add_topic, name);
                activity.<EditText>findViewById(R.id.add_name).setSelection(27, 38);
                activity.<EditText>findViewById(R.id.add_topic).setSelection(33, 42);
                var state = new android.os.Bundle();
                InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, state);
                var parcel = android.os.Parcel.obtain();
                try {
                    parcel.writeBundle(state);
                    android.util.Log.i("SavedDraft", "activityStateBytes=" + parcel.dataSize());
                    assertTrue(parcel.dataSize() < 512 * 1024);
                    assertTrue(state.containsKey("bookmark.owner"));
                } finally { parcel.recycle(); }
            });
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertEquals(topic.substring(0, 200), text(activity, R.id.add_name));
                assertEquals(name.substring(0, 60), text(activity, R.id.add_topic));
                assertEquals(38, activity.<EditText>findViewById(R.id.add_name).getSelectionEnd());
                assertEquals(33, activity.<EditText>findViewById(R.id.add_topic).getSelectionStart());
                assertEquals(27, activity.<EditText>findViewById(R.id.add_name).getSelectionStart());
                assertEquals(42, activity.<EditText>findViewById(R.id.add_topic).getSelectionEnd());
                assertEquals(A, text(activity, R.id.add_url));
                assertEquals(name, UrlRecordDao.findByUrl(A).name);
                assertEquals(topic, UrlRecordDao.findByUrl(A).topic);
                assertEquals(123, UrlRecordDao.findByUrl(A).timestamp);
                activity.findViewById(R.id.add_replace_name).performClick();
                activity.findViewById(R.id.add_replace_topic).performClick();
                assertLegacyPreview(activity, name, topic);
                set(activity, R.id.add_description, "updated");
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        var result = UrlRecordDao.findByUrl(A);
        assertEquals(name, result.name);
        assertEquals(topic, result.topic);
        assertEquals("updated", result.description);
    }

    @Test public void noteRejectsPasteAndImeBeforeLosingSelectionOrComposition() {
        try (final var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> {
                draft(activity, B);
                final EditText note = activity.findViewById(R.id.add_description);
                note.requestFocus();
                note.setText("Keep this note");
                note.setSelection(5, 9);
                final var clip = ClipData.newPlainText("fixture", "short");
                clip.addItem(new ClipData.Item("🌍".repeat(512)));
                final var payload = new androidx.core.view.ContentInfoCompat.Builder(clip,
                        androidx.core.view.ContentInfoCompat.SOURCE_CLIPBOARD).build();
                androidx.core.view.ViewCompat.performReceiveContent(note, payload);
                assertEquals("Keep this note", note.getText().toString());
                assertEquals(5, note.getSelectionStart());
                assertEquals(9, note.getSelectionEnd());
                final com.google.android.material.textfield.TextInputLayout field =
                        activity.findViewById(R.id.add_description_layout);
                assertEquals(activity.getString(R.string.editor_note_paste_refused), field.getError().toString());
                final var ime = note.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
                assertTrue(ime.setComposingRegion(5, 9));
                assertFalse(ime.setComposingText("x".repeat(65537), 1));
                assertFalse(ime.commitText("é".repeat(1025), 1));
                assertEquals(activity.getString(R.string.editor_note_refused), field.getError().toString());
                assertEquals(5, android.view.inputmethod.BaseInputConnection.getComposingSpanStart(note.getText()));
                assertEquals(9, android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(note.getText()));
                assertEquals("Keep this note", note.getText().toString());
                assertTrue(ime.finishComposingText());
                note.setText("🌍".repeat(512));
                assertNull(field.getError());
                assertEquals(activity.getString(R.string.editor_note_exact), field.getHelperText().toString());
                note.setSelection(note.length());
                assertFalse(ime.commitText("x", 1));
                assertEquals(activity.getString(R.string.editor_note_refused), field.getError().toString());
                assertEquals(note.length(), note.getSelectionStart());
                assertEquals(note.length(), note.getSelectionEnd());
                note.getText().append('x');
                assertEquals("🌍".repeat(512), note.getText().toString());
            });
        }
        assertNull(UrlRecordDao.findByUrl(B));
    }

    @Test public void importedLongNoteSurvivesMetadataSaveAndShrinksInSteps() {
        final String original = ("字".repeat(85) + "\n").repeat(256);
        final var row = new BookmarkTransferRecord(A, "original", null, original, 9, true);
        assertEquals(UrlRecordDao.ImportResult.IMPORTED, UrlRecordDao.importNew(java.util.List.of(row)));
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                set(activity, R.id.add_name, "updated");
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        assertEquals(original, UrlRecordDao.findByUrl(A).description);
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                final EditText note = activity.findViewById(R.id.add_description);
                note.setText("x".repeat(2050));
                note.getText().delete(0, 1);
                note.getText().append('y');
                assertEquals(2049, note.length());
                activity.findViewById(R.id.add_save).performClick();
                assertEquals(original, UrlRecordDao.findByUrl(A).description);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                final EditText note = activity.findViewById(R.id.add_description);
                assertEquals(2049, note.length());
                note.getText().delete(0, 1);
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        assertEquals("x".repeat(2048), UrlRecordDao.findByUrl(A).description);
    }

    @Test public void visibleSaveRenamesAndListRefreshShowsOnlyDestination() {
        seed(A, "original");
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(AddressBookDetailActivity.class.getName(), null, false);
        final var openedEditor = new AtomicReference<AddressBookDetailActivity>();
        final var originalList = new AtomicReference<AddressBookActivity>();
        try (final var list = ActivityScenario.launch(AddressBookActivity.class)) {
            try {
                awaitListRow(list, A);
                BoundedActivityAction.onActivity(list, activity -> {
                    originalList.set(activity);
                    final RecyclerView rows = activity.findViewById(R.id.address_list);
                    final var holder = rows.findViewHolderForAdapterPosition(0);
                    assertNotNull("Original bookmark row must be laid out", holder);
                    assertTrue("Use the real card edit action", holder.itemView.findViewById(R.id.address_card).performClick());
                });
                final var editor = (AddressBookDetailActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull("List row did not open the bookmark editor", editor);
                openedEditor.set(editor);
                BoundedActivityAction.onActivity(list, activity -> {
                    assertEquals(A, editor.getIntent().getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
                    assertTrue(editor.getIntent().getBooleanExtra(AddressBookDetailActivity.EDIT_EXISTING, false));
                    draft(editor, B);
                    editor.findViewById(R.id.add_save).performClick();
                });
                awaitEditorDestroyed(list, editor);
                awaitListRow(list, B);
                BoundedActivityAction.onActivity(list, activity -> {
                    assertSame("Save must return to the original list Activity", originalList.get(), activity);
                    assertTrue("Original list must resume visibly", activity.hasWindowFocus());
                    final RecyclerView rows = activity.findViewById(R.id.address_list);
                    assertEquals(View.VISIBLE, rows.getVisibility());
                    assertEquals(1, rows.getAdapter().getItemCount());
                    final var holder = rows.findViewHolderForAdapterPosition(0);
                    assertNotNull("Refreshed row must be laid out", holder);
                    assertEquals(B, ((TextView) holder.itemView.findViewById(R.id.address_url)).getText().toString());
                });
            } finally {
                final var editor = openedEditor.get();
                if (editor != null && !editor.isDestroyed()) {
                    BoundedActivityAction.onActivity(list, activity -> editor.finish());
                    awaitEditorDestroyed(list, editor);
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertSaved(B);
    }

    private static void awaitListRow(final ActivityScenario<AddressBookActivity> list, final String expectedUrl) {
        final var visible = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(list, activity -> {
                final RecyclerView rows = activity.findViewById(R.id.address_list);
                final var holder = rows.findViewHolderForAdapterPosition(0);
                visible.set(activity.hasWindowFocus() && rows.getVisibility() == View.VISIBLE
                        && rows.getAdapter() != null && rows.getAdapter().getItemCount() == 1
                        && holder != null && expectedUrl.equals(
                        ((TextView) holder.itemView.findViewById(R.id.address_url)).getText().toString()));
            });
            if (visible.get()) return;
            SystemClock.sleep(50);
        }
        fail("Expected bookmark row did not become visible in the original list");
    }

    private static void awaitEditorDestroyed(final ActivityScenario<AddressBookActivity> list,
                                              final AddressBookDetailActivity editor) {
        final var destroyed = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(list, activity -> destroyed.set(editor.isDestroyed()));
            if (destroyed.get()) return;
            SystemClock.sleep(50);
        }
        fail("List-launched bookmark editor did not finish");
    }

    @Test public void realBackExitsUntouchedAndDiscardsConflictingDraftWithoutWriting() {
        seed(A, "source");
        seed(B, "destination");
        for (boolean gesture : DraftBackInput.modes()) {
            try (var editor = edit(A)) {
                DraftBackInput.back(editor, gesture);
                DraftBackInput.finished(editor);
            }
            try (var editor = edit(A)) {
                editor.onActivity(activity -> {
                    draft(activity, B);
                    assertTrue(activity.findViewById(R.id.add_save).performClick());
                    assertError(activity, R.id.address_storage_error, R.string.saved_ui_conflict_body);
                });
                DraftBackInput.back(editor, gesture);
                DraftBackInput.discard();
                DraftBackInput.finished(editor);
            }
            assertOriginal(A, "source");
            assertOriginal(B, "destination");
        }
    }

    @Test public void settingsLanguageReturnPreservesSavedSearchSelectionAndListOffset() throws Exception {
        for (int i = 0; i < 40; i++) seed(A + i, "needle " + i);
        final var original = SharedPreferencesUtils.getAppLanguage(context);
        String next = original.equals("cs") ? "es" : "cs";
        try (var list = ActivityScenario.launch(AddressBookActivity.class)) {
            list.onActivity(a -> {
                EditText search = a.findViewById(R.id.address_search);
                search.setText("needle");
                search.setSelection(1, 4);
                RecyclerView rows = a.findViewById(R.id.address_list);
                assertEquals(40, rows.getAdapter().getItemCount());
                ((androidx.recyclerview.widget.LinearLayoutManager) rows.getLayoutManager()).scrollToPositionWithOffset(12, 0);
            });
            awaitListPosition(list, 12);
            crypto.crab.app.purl.ui.DelayedSettings.language(list, AddressBookActivity.class,
                    next.equals("cs") ? R.id.czech : R.id.spanish, next);
            awaitListPosition(list, 12);
            list.onActivity(a -> {
                EditText search = a.findViewById(R.id.address_search);
                assertEquals("needle", search.getText().toString());
                assertEquals(1, search.getSelectionStart());
                assertEquals(4, search.getSelectionEnd());
            });
        } finally { assertTrue(SharedPreferencesUtils.setAppLanguage(context, original)); }
    }

    private static void awaitListPosition(ActivityScenario<AddressBookActivity> list, int expected) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        var settled = new AtomicBoolean();
        while (SystemClock.elapsedRealtime() < deadline) {
            list.onActivity(a -> {
                RecyclerView rows = a.findViewById(R.id.address_list);
                var manager = (androidx.recyclerview.widget.LinearLayoutManager) rows.getLayoutManager();
                settled.set(manager != null && !rows.isLayoutRequested() && manager.findFirstVisibleItemPosition() == expected);
            });
            if (settled.get()) return;
            SystemClock.sleep(25);
        }
        fail("Expected first visible Saved result " + expected);
    }

    @Test public void sameKeyVisibleSaveUpdatesFieldsAndSuccessfulTimestamp() {
        seed(A, "source");
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                draft(activity, A);
                activity.findViewById(R.id.add_save).performClick();
                assertTrue(activity.isFinishing());
            });
        }
        assertSaved(A);
        try (final var reopened = Realm.getInstance(configuration)) {
            assertEquals(1, reopened.where(UrlRecord.class).count());
        }
    }

    @Test public void recreatedConflictPreservesAllFieldsAndOriginalIdentityThenCorrectionSucceeds() {
        seed(A, "source");
        seed(B, "destination");
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                draft(activity, B);
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.address_storage_error, R.string.saved_ui_conflict_body);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, B);
                assertError(activity, R.id.address_storage_error, R.string.saved_ui_conflict_body);
                set(activity, R.id.add_url, C);
                activity.findViewById(R.id.add_save).performClick();
            });
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertOriginal(B, "destination");
        assertSaved(C);
    }

    @Test public void destinationLabelsTrackUnsavedHostsAndRecreationWithoutOpeningAViewer() {
        seed(A, "source");
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var web = instrumentation.addMonitor(WebActivity.class.getName(), null, true);
        final var i2p = instrumentation.addMonitor(crypto.crab.app.purl.i2p.I2pVisitActivity.class.getName(), null, true);
        final var oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            for (final var language : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                try (final var editor = edit(A)) {
                    BoundedActivityAction.onActivity(editor, activity -> {
                        assertLabel(activity, R.string.destination_web);
                        set(activity, R.id.add_url, "https://site.i2p/");
                        assertLabel(activity, R.string.destination_eepsite);
                        set(activity, R.id.add_url,
                                "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/page");
                        assertLabel(activity, R.string.destination_onion);
                        set(activity, R.id.add_url, "https://example.invalid/site.i2p?host=site.onion");
                        assertLabel(activity, R.string.destination_web);
                        set(activity, R.id.add_url, "not a URL");
                        assertLabel(activity, R.string.destination_unknown);
                        set(activity, R.id.add_url, "https://site.i2p/");
                    });
                    editor.recreate();
                    BoundedActivityAction.onActivity(editor, activity -> {
                        assertLabel(activity, R.string.destination_eepsite);
                        assertEquals("https://site.i2p/", ((EditText) activity.findViewById(R.id.add_url)).getText().toString());
                    });
                }
                assertOriginal(A, "source");
                assertNull("Typing/recreation cannot save a new bookmark", UrlRecordDao.findByUrl("https://site.i2p/"));
            }
            assertEquals("Labels never launch the Web viewer", 0, web.getHits());
            assertEquals("Labels never launch an I2P visit", 0, i2p.getHits());
        } finally {
            instrumentation.removeMonitor(web); instrumentation.removeMonitor(i2p);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
        }
    }

    private static void assertLabel(AddressBookDetailActivity activity, int label) {
        final TextView destination = activity.findViewById(R.id.address_destination);
        assertEquals(View.VISIBLE, destination.getVisibility());
        assertEquals(activity.getString(label), destination.getText().toString());
    }

    @Test public void newDraftStaysNewAcrossRecreationAndRefusesNewlyOccupiedUrl() {
        try (final var editor = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            editor.onActivity(activity -> draft(activity, B));
            seed(B, "destination");
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, B);
                assertEquals(View.GONE, activity.findViewById(R.id.add_visit).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.add_clipboard).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.remove_address).getVisibility());
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.address_storage_error, R.string.saved_ui_conflict_body);
                assertDraft(activity, B);
            });
        }
        assertOriginal(B, "destination");
    }

    @Test public void deletedSourceBeforeRecreationRemainsMissingEdit() {
        seed(A, "source");
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> draft(activity, B));
            UrlRecordDao.deleteAddress(A);
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, B);
                assertEquals(View.VISIBLE, activity.findViewById(R.id.remove_address).getVisibility());
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.address_storage_error, R.string.address_book_missing_original);
                assertDraft(activity, B);
                assertFalse(activity.isFinishing());
            });
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertNull(UrlRecordDao.findByUrl(B));
    }

    @Test public void staleExistingLaunchDiffersFromIntentionalViewerPrefilledAdd() {
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                assertError(activity, R.id.address_storage_error, R.string.address_book_missing_original);
                draft(activity, B);
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.address_storage_error, R.string.address_book_missing_original);
            });
        }
        assertNull(UrlRecordDao.findByUrl(B));
        try (final var editor = ActivityScenario.<AddressBookDetailActivity>launch(new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, B)
                .putExtra(AddressBookDetailActivity.EDIT_URL_NAME, "Viewer title"))) {
            editor.onActivity(activity -> {
                assertEquals("Viewer title", text(activity, R.id.add_name));
                assertEquals(View.GONE, activity.findViewById(R.id.add_visit).getVisibility());
            });
            editor.recreate();
            editor.onActivity(activity -> activity.findViewById(R.id.add_save).performClick());
        }
        assertEquals("Viewer title", UrlRecordDao.findByUrl(B).name);
    }

    @Test public void failedRenameAndRecreationPreserveDraftAndAllowExplicitRetry() {
        seed(A, "source");
        try (final var editor = edit(A)) {
            Realm.setDefaultConfiguration(new RealmConfiguration.Builder().directory(directory).name("fixture.realm")
                    .schemaVersion(1).allowWritesOnUiThread(false).build());
            editor.onActivity(activity -> {
                draft(activity, B);
                activity.findViewById(R.id.add_save).performClick();
                assertError(activity, R.id.address_storage_error, R.string.address_book_save_failed);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, B);
                assertError(activity, R.id.address_storage_error, R.string.address_book_save_failed);
            });
            assertOriginal(A, "source");
            assertNull(UrlRecordDao.findByUrl(B));
            Realm.setDefaultConfiguration(configuration);
            editor.onActivity(activity -> activity.findViewById(R.id.add_save).performClick());
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertSaved(B);
    }

    @Test public void copyAndCapturedExplicitVisitUseVisibleUrlWithBlankNameWithoutWrites() {
        assertCopyAndVisit(B);
    }

    @Test public void copyAndCapturedVisitPreserveLongMultibyteTail() {
        assertCopyAndVisit(A + "x".repeat(6026 - A.length() - 3) + "é🌍");
    }

    private void assertCopyAndVisit(final String exact) {
        seed(A, "source");
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var launched = new AtomicReference<Intent>();
        final var monitor = viewerMonitor(launched);
        instrumentation.addMonitor(monitor);
        try (final var editor = edit(A)) {
            awaitFocus(editor);
            editor.onActivity(activity -> {
                draft(activity, exact);
                set(activity, R.id.add_name, "");
                final var clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                final var previousClip = clipboard.getPrimaryClip();
                try {
                    if (exact.equals(B)) {
                        activity.findViewById(R.id.add_save).performClick();
                        assertError(activity, R.id.add_name_error, R.string.error_add_empty_name);
                    } else {
                        assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                        assertError(activity, R.id.add_save_reason, R.string.editor_url_limit);
                    }
                    assertTrue(activity.findViewById(R.id.add_clipboard).isEnabled());
                    assertTrue(activity.findViewById(R.id.add_visit).isEnabled());
                    activity.findViewById(R.id.add_clipboard).performClick();
                    assertEquals(exact, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                    activity.findViewById(R.id.add_visit).performClick();
                    assertNotNull(launched.get());
                    assertEquals(WebActivity.class.getName(), launched.get().getComponent().getClassName());
                    assertEquals(exact, launched.get().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                } finally {
                    clipboard.setPrimaryClip(previousClip == null ? ClipData.newPlainText("", "") : previousClip);
                }
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertEquals("", text(activity, R.id.add_name));
                assertEquals(exact, text(activity, R.id.add_url));
                assertEquals("  topic draft  ", text(activity, R.id.add_topic));
                assertEquals("draft description\nsecond line", text(activity, R.id.add_description));
            });
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        assertOriginal(A, "source");
        assertNull(UrlRecordDao.findByUrl(exact));
    }

    @Test public void actualViewerBackReturnsUnsavedDraftAndRecreatedSaveKeepsOriginalIdentity() throws Exception {
        seed(A, "source");
        final var fixtureUrl = "https://127.0.0.1/p037-draft?q=%2f&q=2#part";
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final boolean previousTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean previousSafeBrowsing = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        final var previousClient = (OkHttpClient) clientField.get(null);
        final var fixtureClient = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!"127.0.0.1".equals(request.url().host())) {
                throw new java.io.IOException("Unexpected bookmark fixture destination");
            }
            // Never call proceed: supply only local bytes, without a socket or DNS lookup.
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                    .header("Cache-Control", "no-store")
                    .body(ResponseBody.create(MediaType.parse("text/html"),
                            "<!doctype html><title>p037-local-draft</title><p>Local bookmark fixture</p>"))
                    .build();
        }).build();
        final var monitor = instrumentation.addMonitor(WebActivity.class.getName(), null, false);
        final var openedViewer = new AtomicReference<WebActivity>();
        try {
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            clientField.set(null, fixtureClient);
            try (final var editor = edit(A)) {
                try {
                    BoundedActivityAction.onActivity(editor, activity -> {
                        draft(activity, fixtureUrl);
                        activity.findViewById(R.id.add_visit).performClick();
                    });
                    final var viewer = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                    assertNotNull("Explicit Visit did not launch the actual viewer", viewer);
                    openedViewer.set(viewer);
                    final var rendered = new AtomicBoolean();
                    final var lastViewerState = new AtomicReference<String>();
                    final long pageDeadline = SystemClock.elapsedRealtime() + 10000;
                    while (SystemClock.elapsedRealtime() < pageDeadline && !rendered.get()) {
                        BoundedActivityAction.onActivity(editor, activity -> {
                            final WebView web = viewer.findViewById(R.id.activity_web_view);
                            rendered.set(web != null && "p037-local-draft".equals(web.getTitle())
                                    && web.getProgress() == 100);
                            if (!rendered.get()) lastViewerState.set(ViewerTestReadiness.describe(viewer));
                        });
                        if (!rendered.get()) SystemClock.sleep(50);
                    }
                    assertTrue("Actual viewer did not render local fixture bytes; " + lastViewerState.get(), rendered.get());
                    assertEquals(fixtureUrl, viewer.getIntent().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    assertOriginal(A, "source");
                    assertNull(UrlRecordDao.findByUrl(fixtureUrl));
                    BoundedActivityAction.onActivity(editor, activity -> {
                        final WebView web = viewer.findViewById(R.id.activity_web_view);
                        assertTrue("The observed document must still own the viewer before Back",
                                web != null && "p037-local-draft".equals(web.getTitle()) && web.getProgress() == 100);
                        assertTrue(viewer.findViewById(R.id.back_arrow).performClick());
                    });
                    awaitViewerDestroyed(editor, viewer);
                    awaitFocus(editor);
                    editor.onActivity(activity -> assertDraft(activity, fixtureUrl));
                    assertOriginal(A, "source");
                    assertNull(UrlRecordDao.findByUrl(fixtureUrl));
                    editor.recreate();
                    editor.onActivity(activity -> {
                        assertDraft(activity, fixtureUrl);
                        activity.findViewById(R.id.add_save).performClick();
                    });
                } finally {
                    final var viewer = openedViewer.get();
                    if (viewer != null && !viewer.isDestroyed()) {
                        BoundedActivityAction.onActivity(editor, activity -> viewer.finish());
                        awaitViewerDestroyed(editor, viewer);
                    }
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
            clientField.set(null, previousClient);
            SharedPreferencesUtils.setAppUseTor(context, previousTor);
            SharedPreferencesUtils.setAppUseJavascript(context, previousScripts);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, previousSafeBrowsing);
            fixtureClient.connectionPool().evictAll();
            fixtureClient.dispatcher().executorService().shutdownNow();
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertSaved(fixtureUrl);
    }

    private static void awaitViewerDestroyed(final ActivityScenario<AddressBookDetailActivity> editor,
                                             final WebActivity viewer) {
        final var destroyed = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(editor, activity -> destroyed.set(viewer.isDestroyed()));
            if (destroyed.get()) return;
            SystemClock.sleep(50);
        }
        fail("Bookmark Visit viewer did not finish before transport restoration");
    }

    @Test public void invalidUrlBlocksSaveCopyAndVisitAndRetainsErrorsAfterRecreation() {
        seed(A, "source");
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var launched = new AtomicReference<Intent>();
        final var monitor = viewerMonitor(launched);
        instrumentation.addMonitor(monitor);
        try (final var editor = edit(A)) {
            awaitFocus(editor);
            editor.onActivity(activity -> {
                final var clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                final var previousClip = clipboard.getPrimaryClip();
                try {
                    clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "unchanged"));
                    for (final var url : new String[]{"", "https://", "ftp://example.invalid/", "https://host/%zz"}) {
                        draft(activity, url);
                        activity.findViewById(R.id.add_save).performClick();
                        activity.findViewById(R.id.add_clipboard).performClick();
                        activity.findViewById(R.id.add_visit).performClick();
                        assertEquals("unchanged", clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                        assertNull(launched.get());
                        assertFalse(activity.isFinishing());
                        assertError(activity, R.id.add_url_error, url.isEmpty()
                                ? R.string.error_add_empty_url : R.string.error_add_not_valid_url);
                    }
                } finally {
                    clipboard.setPrimaryClip(previousClip == null ? ClipData.newPlainText("", "") : previousClip);
                }
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, "https://host/%zz");
                assertError(activity, R.id.add_url_error, R.string.error_add_not_valid_url);
            });
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        assertOriginal(A, "source");
    }

    @Test public void languageRecreationPreservesDraftIdentityAndLocalizesConflict() {
        seed(A, "source");
        seed(B, "destination");
        final var previousLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final var previousLocale = Locale.getDefault();
        try {
            SharedPreferencesUtils.setAppLanguage(context, "en");
            try (final var editor = edit(A)) {
                editor.onActivity(activity -> {
                    draft(activity, B);
                    activity.findViewById(R.id.add_save).performClick();
                });
                for (final var language : new String[]{"cs", "es", "ru", "en"}) {
                    SharedPreferencesUtils.setAppLanguage(context, language);
                    editor.recreate();
                    editor.onActivity(activity -> {
                        assertEquals(language, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                        assertDraft(activity, B);
                        assertError(activity, R.id.address_storage_error, R.string.saved_ui_conflict_body);
                    });
                }
                editor.onActivity(activity -> {
                    set(activity, R.id.add_url, C);
                    activity.findViewById(R.id.add_save).performClick();
                });
            }
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, previousLanguage);
            Locale.setDefault(previousLocale);
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertOriginal(B, "destination");
        assertSaved(C);
    }

    @Test public void rejectedInitialLoadRemainsDisabledAcrossRecreation() {
        final var newer = new RealmConfiguration.Builder().directory(directory).name("fixture.realm")
                .schemaVersion(2).allowWritesOnUiThread(true).build();
        try (final var realm = Realm.getInstance(newer)) {
            realm.executeTransaction(database -> {
                final var record = new UrlRecord();
                record.url = A;
                record.name = "preserved";
                database.copyToRealm(record);
            });
        }
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> {
                draft(activity, B);
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.address_storage_error, R.string.address_book_unavailable);
            });
            editor.recreate();
            editor.onActivity(activity -> {
                assertDraft(activity, B);
                assertFalse(activity.findViewById(R.id.add_save).isEnabled());
                assertError(activity, R.id.address_storage_error, R.string.address_book_unavailable);
                assertEquals(View.GONE, activity.findViewById(R.id.remove_address).getVisibility());
            });
        }
        try (final var realm = Realm.getInstance(newer)) {
            assertEquals(1, realm.where(UrlRecord.class).count());
            assertEquals("preserved", realm.copyFromRealm(realm.where(UrlRecord.class).findFirst()).name);
        }
    }

    @Test public void deleteAfterDraftRenameAndRecreationTargetsOriginalOnly() {
        seed(A, "source");
        seed(B, "destination");
        try (final var editor = edit(A)) {
            editor.onActivity(activity -> draft(activity, B));
            editor.recreate();
            editor.onActivity(activity -> activity.findViewById(R.id.remove_address).performClick());
            onView(withId(R.id.address_remove_yes)).inRoot(isDialog()).perform(new androidx.test.espresso.ViewAction() {
                @Override public org.hamcrest.Matcher<View> getConstraints() { return isDisplayed(); }
                @Override public String getDescription() { return "confirm deletion of original bookmark"; }
                @Override public void perform(final androidx.test.espresso.UiController controller, final View view) {
                    assertTrue(view.performClick());
                    controller.loopMainThreadUntilIdle();
                }
            });
        }
        assertNull(UrlRecordDao.findByUrl(A));
        assertOriginal(B, "destination");
    }

    private ActivityScenario<AddressBookDetailActivity> edit(final String url) {
        return ActivityScenario.launch(new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, url)
                .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true));
    }

    private static Instrumentation.ActivityMonitor viewerMonitor(final AtomicReference<Intent> launched) {
        // Blocks the explicit launch before WebView/network work. Captures the real Activity intent.
        return new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(final Intent intent) {
                if (intent.getComponent() != null && WebActivity.class.getName().equals(intent.getComponent().getClassName())) {
                    launched.set(new Intent(intent));
                    return new Instrumentation.ActivityResult(0, null);
                }
                return null;
            }
        };
    }

    private static void seed(final String url, final String name) {
        final var record = new UrlRecord();
        record.url = url;
        record.name = name;
        record.topic = "original topic";
        record.description = "original description";
        record.timestamp = 123;
        if (url.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 2048) {
            UrlRecordDao.updateOrCreate(record); // Existing historical key, never a new manual save.
            assertOriginal(url, name);
        } else assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record));
    }

    private static void draft(final AddressBookDetailActivity activity, final String url) {
        set(activity, R.id.add_name, "draft name");
        set(activity, R.id.add_topic, "  topic draft  ");
        set(activity, R.id.add_url, url);
        set(activity, R.id.add_description, "draft description\nsecond line");
    }

    private static void assertDraft(final AddressBookDetailActivity activity, final String url) {
        assertEquals("draft name", text(activity, R.id.add_name));
        assertEquals("  topic draft  ", text(activity, R.id.add_topic));
        assertEquals(url, text(activity, R.id.add_url));
        assertEquals("draft description\nsecond line", text(activity, R.id.add_description));
    }

    private static void assertSaved(final String url) {
        final var saved = UrlRecordDao.findByUrl(url);
        assertNotNull(saved);
        assertEquals(url, saved.url);
        assertEquals("draft name", saved.name);
        assertEquals("topic draft", saved.topic);
        assertEquals("draft description\nsecond line", saved.description);
        assertTrue(saved.timestamp > 123);
    }

    private static void assertOriginal(final String url, final String name) {
        final var saved = UrlRecordDao.findByUrl(url);
        assertNotNull(saved);
        assertEquals(url, saved.url);
        assertEquals(name, saved.name);
        assertEquals("original topic", saved.topic);
        assertEquals("original description", saved.description);
        assertEquals(123, saved.timestamp);
    }

    private static void assertError(final AddressBookDetailActivity activity, final int viewId, final int stringId) {
        final TextView error = activity.findViewById(viewId);
        assertEquals(View.VISIBLE, error.getVisibility());
        assertEquals(activity.getString(stringId), error.getText().toString());
    }

    private static void set(final AddressBookDetailActivity activity, final int viewId, final String value) {
        ((EditText) activity.findViewById(viewId)).setText(value);
    }

    private static String text(final AddressBookDetailActivity activity, final int viewId) {
        return ((EditText) activity.findViewById(viewId)).getText().toString();
    }

    private static void awaitFocus(final ActivityScenario<AddressBookDetailActivity> scenario) {
        final var focused = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> focused.set(activity.hasWindowFocus()));
            if (focused.get()) return;
            SystemClock.sleep(50);
        }
        fail("Bookmark editor did not receive clipboard access focus");
    }
}
