package crypto.crab.app.purl.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.Test;
import org.junit.runner.RunWith;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ViewTapReadiness;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Synthetic local editing; outgoing actions are never needed to validate Undo. */
@RunWith(AndroidJUnit4.class)
public class CleaningUndoTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();

    @Test public void localizedReasonsDescribeActualOccurrenceAndManualReturnToDefault() {
        final var language = SharedPreferencesUtils.getAppLanguage(context);
        final var locale = Locale.getDefault();
        try {
            for (final var next : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, next));
                try (final var scenario = launch("https://youtube.com/watch?v=%2f&v=%2f&flag&empty=");
                     final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        CleaningTestRows.prepare(activity, 2); // explicit setup for the following reason observations
                        assertReason(activity, 0, R.string.cleaning_reason_rule_keep, activity.getString(R.string.rule_name_youtube));
                        assertReason(activity, 1, R.string.cleaning_reason_rule_later, activity.getString(R.string.rule_name_youtube));
                        assertReason(activity, 2, R.string.cleaning_reason_default_drop, null);
                        final TextView undo = activity.findViewById(R.id.action_undo);
                        assertEquals(activity.getString(R.string.ux_cleaning_undo), undo.getText().toString());
                        assertEquals(activity.getString(R.string.ux_cleaning_undo_action),
                                undo.getContentDescription().toString());
                        toggle(activity, 0); assertReason(activity, 0, R.string.cleaning_reason_manual_drop, null);
                        toggle(activity, 0); assertReason(activity, 0, R.string.cleaning_reason_manual_keep, null);
                    });
                    touchUndo();
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertReason(activity, 0, R.string.cleaning_reason_manual_drop, null);
                        assertEquals("https://youtube.com/watch", output(activity));
                        final View undo = activity.findViewById(R.id.action_undo);
                        final float density = activity.getResources().getDisplayMetrics().density;
                        assertTrue(undo.getHeight() >= Math.round(48 * density));
                        assertTrue(undo.getWidth() >= Math.round(48 * density));
                        final var visible = new Rect(); assertTrue(undo.getGlobalVisibleRect(visible));
                        assertEquals(undo.getHeight(), visible.height());
                        assertTrue(undo.isFocusable()); assertTrue(undo.isClickable());
                    });
                    touchUndo();
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertReason(activity, 0, R.string.cleaning_reason_rule_keep, activity.getString(R.string.rule_name_youtube));
                        assertEquals("https://youtube.com/watch?v=%2f", output(activity));
                        assertFalse(activity.findViewById(R.id.action_undo).isEnabled());
                        assertRuleExplanation(activity);
                    });
                }
            }
        } finally { SharedPreferencesUtils.setAppLanguage(context, language); Locale.setDefault(locale); }
    }

    @Test public void activeOutputGroupControlAndResetUndoRestoreExactWarningAndRawChoices() {
        final String source = "https://www.novinky.cz/p?a=%2f&flag&empty=&a=%2f#a=%2B&x=";
        final String draft = "exact://draft%2f?flag&empty=#opaque";
        try (final var scenario = launch(source);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final EditText output = activity.findViewById(R.id.base_url);
                assertTrue(activity.findViewById(R.id.edit_result).performClick());
                output.setSelection(1, 3);
                output.setText("first paste"); output.setText(draft);
                assertTrue(activity.findViewById(R.id.cleaning_output_explanation).isShown());
                assertUnsupportedOutputNotice(activity, true);
                assertEquals(1, owner(activity).historySize());
            });
            // Dismiss only the keyboard. The output field and its active edit group keep focus.
            dismissKeyboard(scenario);
            CleaningAccessibilityTest.reveal(scenario, a -> a.findViewById(R.id.action_undo));
            final View undo = ViewTapReadiness.await(scenario, a -> a.findViewById(R.id.action_undo),
                    "Undo after keyboard dismissal and scrolling");
            onView(sameInstance(undo)).perform(click()); // Undo the active group itself.
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("https://www.novinky.cz/p", output(activity));
                assertEquals(View.GONE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
                assertUnsupportedOutputNotice(activity, false);
                assertEquals(1, ((EditText) activity.findViewById(R.id.base_url)).getSelectionStart());
                assertEquals(3, ((EditText) activity.findViewById(R.id.base_url)).getSelectionEnd());
                final EditText field = activity.findViewById(R.id.base_url); field.setText(draft); field.setSelection(5, 9);
                toggle(activity, 1); // valueless query flag
                assertEquals("https://www.novinky.cz/p?flag", output(activity));
                assertEquals(View.GONE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
                assertUnsupportedOutputNotice(activity, false);
            });
            touchUndo();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(draft, output(activity));
                assertEquals(View.VISIBLE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
                assertUnsupportedOutputNotice(activity, true);
                assertEquals(5, ((EditText) activity.findViewById(R.id.base_url)).getSelectionStart());
                assertEquals(9, ((EditText) activity.findViewById(R.id.base_url)).getSelectionEnd());
                toggle(activity, 4); // recognized fragment kept after #
                assertEquals("https://www.novinky.cz/p#a=%2B", output(activity));
                assertReason(activity, 4, R.string.cleaning_reason_manual_keep, null);
                activity.findViewById(R.id.action_refresh).performClick();
                assertEquals("https://www.novinky.cz/p", output(activity));
            });
            touchUndo();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("https://www.novinky.cz/p#a=%2B", output(activity));
                assertReason(activity, 4, R.string.cleaning_reason_manual_keep, null);
                assertEquals(source, ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
            });
        }
    }

    @Test public void sourceGroupingAndRecreationRetainOwnerAndCloseCurrentStep() {
        try (final var scenario = ActivityScenario.<PurlActivity>launch(PurlActivity.class);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final EditText source = activity.findViewById(R.id.original_url);
                assertTrue(source.isEnabled()); assertTrue("both fields are editable in every entry mode (P-054 compatibility decision 2)", activity.findViewById(R.id.base_url).isEnabled());
                source.requestFocus(); source.setText("h"); source.setText("https://example.org/?a=1");
                source.setText("https://example.org/?a=paste");
                assertEquals(1, owner(activity).historySize());
                // A background draft save alone is not a focus/control/config boundary.
                instrumentation.callActivityOnSaveInstanceState(activity, new Bundle());
                source.setText("https://example.org/?a=after_saved_draft");
                assertEquals("Draft saving keeps the same active field step", 1, owner(activity).historySize());
            });
            final var originalOwner = read(scenario, CleaningUndoTest::owner);
            scenario.recreate();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertSame(originalOwner, owner(activity));
                assertEquals("https://example.org/?a=after_saved_draft", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                ((EditText) activity.findViewById(R.id.original_url)).setText("https://youtube.com/watch?v=new");
                assertEquals(2, owner(activity).historySize());
                // The empty manual draft is the designed entry state: Check/Clean (the explicit step) reveals the result and its Undo.
                activity.findViewById(R.id.entry_check).performClick();
                assertEquals("Check/Clean closes the field step without adding history", 2, owner(activity).historySize());
            });
            touchUndoAfterEntry(scenario, 2);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("https://example.org/?a=after_saved_draft", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                assertEquals("https://example.org/", output(activity));
            });
            touchUndo();
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                assertEquals("", output(activity)); assertFalse(activity.findViewById(R.id.action_undo).isEnabled());
            });
        }
    }

    @Test public void savedDraftPreservesProvenanceButFreshOwnerAndClosingHaveNoHistory() throws Exception {
        final var bundle = new Bundle();
        final CleaningSession retained;
        try (final var scenario = launch("https://youtube.com/watch?v=one&v=one");
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                toggle(activity, 0); toggle(activity, 0); toggle(activity, 1);
                ((EditText) activity.findViewById(R.id.base_url)).setText("exact://draft?flag&empty=");
                instrumentation.callActivityOnSaveInstanceState(activity, bundle);
            });
            retained = read(scenario, CleaningUndoTest::owner);
            assertTrue(retained.canUndo());
            final var restore = PurlActivity.class.getDeclaredMethod("readDraft", Bundle.class);
            restore.setAccessible(true);
            final var fresh = new CleaningSession((CleaningSession.State) restore.invoke(null, bundle));
            assertTrue(fresh.state().sameContent(retained.state())); assertFalse(fresh.canUndo());
            assertEquals(CleaningSession.Reason.MANUAL_KEEP, fresh.state().occurrences.get(0).reason);
            assertEquals(CleaningSession.Reason.MANUAL_KEEP, fresh.state().occurrences.get(1).reason);
            assertTrue(fresh.state().directOutput);
            for (final String key : bundle.keySet()) assertFalse("History is not saved", bundle.get(key) instanceof CleaningSession);
        }
        instrumentation.waitForIdleSync();
        assertFalse("Normal editor close clears retained predecessors", retained.canUndo());
        // This tests the actual saved-draft decoding path; it does not claim an OS process-kill run.
    }

    @Test public void oversizedPredecessorShowsInterruptionAndLaterBoundedHistoryRemainsUsable() {
        try (final var scenario = ActivityScenario.<PurlActivity>launch(PurlActivity.class);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            // A real one-occurrence URL exceeds the history payload cap while its
            // default output remains short. Short slash-separated raw chunks avoid
            // turning this history/UI test into an unbounded-word shaping benchmark.
            final var rawValue = "chunk/".repeat(12000);
            final var huge = "https://example.org/?payload=" + rawValue;
            BoundedActivityAction.onActivity(scenario, activity -> {
                final long start = SystemClock.uptimeMillis();
                ((EditText) activity.findViewById(R.id.original_url)).setText(huge);
                Log.i("P040Undo", "set-large-source elapsedMs=" + (SystemClock.uptimeMillis() - start)
                        + " payload=" + owner(activity).state().payload());
                assertEquals(huge, ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                assertEquals("https://example.org/", output(activity));
                assertEquals(1, owner(activity).state().occurrences.size());
                assertEquals(rawValue, owner(activity).state().occurrences.get(0).value);
                assertFalse(owner(activity).state().occurrences.get(0).selected);
                assertTrue(owner(activity).state().payload() > CleaningSession.MAX_PAYLOAD);
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                final long start = SystemClock.uptimeMillis();
                useDetailControlAndLeaveExpanded(activity);
                Log.i("P040Undo", "show-large-detail elapsedMs=" + (SystemClock.uptimeMillis() - start));
                assertEquals(huge, ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                final long start = SystemClock.uptimeMillis();
                final EditText source = activity.findViewById(R.id.original_url);
                source.setText("new");
                Log.i("P040Undo", "replace-large-source elapsedMs=" + (SystemClock.uptimeMillis() - start));
                assertEquals("new", source.getText().toString());
                assertFalse(activity.findViewById(R.id.action_undo).isEnabled());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.cleaning_history_notice).getVisibility());
                assertEquals(activity.getString(R.string.cleaning_undo_interrupted),
                        ((TextView) activity.findViewById(R.id.cleaning_history_notice)).getText().toString());
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                useDetailControlAndLeaveExpanded(activity);
                ((EditText) activity.findViewById(R.id.original_url)).setText("recordable");
                assertEquals(1, owner(activity).historySize());
                activity.findViewById(R.id.entry_check).performClick();   // reveals the result commands; no history change
                assertEquals(1, owner(activity).historySize());
            });
            touchUndoAfterEntry(scenario, 1);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals("new", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                assertFalse(activity.findViewById(R.id.action_undo).isEnabled());
            });
        }
    }

    @Test public void keyboardUndoHasNoOutgoingActionOrTorPreferenceSideEffectAndResetNoOp() {
        final boolean tor = SharedPreferencesUtils.isAppUseTor(context);
        final var launches = new AtomicInteger();
        try (final var scenario = launch("https://youtube.com/watch?v=one");
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            final var monitor = new Instrumentation.ActivityMonitor() {
                @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                    launches.incrementAndGet(); return new Instrumentation.ActivityResult(0, null);
                }
            };
            instrumentation.addMonitor(monitor);
            try {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    activity.findViewById(R.id.action_refresh).performClick();
                    assertFalse(owner(activity).canUndo()); toggle(activity, 0);
                });
                onView(withId(R.id.action_undo)).perform(scrollTo());
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.action_undo).requestFocus()));
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
                BoundedActivityAction.onActivity(scenario, activity -> {
                    assertEquals("https://youtube.com/watch?v=one", output(activity));
                    assertFalse(owner(activity).canUndo());
                    assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context));
                });
                assertEquals(0, launches.get());
            } finally { instrumentation.removeMonitor(monitor); }
        }
    }

    private ActivityScenario<PurlActivity> launch(String source) {
        return ActivityScenario.launch(new Intent(context, PurlActivity.class).putExtra(URL_TO_PROCESS, source));
    }
    /** Preserve the original explicit editor-control boundary as well as the
     * fixture's expanded end state. A default-expanded disclosure needs two
     * activations; silently skipping it would merge the following source edit. */
    private static void useDetailControlAndLeaveExpanded(final PurlActivity activity) {
        final var before = owner(activity).state();
        final int historySize = owner(activity).historySize();
        final long payload = owner(activity).historyPayload();
        if (activity.findViewById(R.id.dynamicLayout).getVisibility() == View.VISIBLE) {
            assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
            assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
        }
        assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.dynamicLayout).getVisibility());
        final var after = owner(activity).state();
        assertTrue("Disclosure preserves complete editing content and provenance", before.sameContent(after));
        assertEquals(before.sourceStart, after.sourceStart); assertEquals(before.sourceEnd, after.sourceEnd);
        assertEquals(before.outputStart, after.outputStart); assertEquals(before.outputEnd, after.outputEnd);
        assertEquals("Disclosure adds no Undo step", historySize, owner(activity).historySize());
        assertEquals("Disclosure preserves bounded history payload", payload, owner(activity).historyPayload());
    }
    private static void dismissKeyboard(ActivityScenario<PurlActivity> scenario) {
        // An early hide can precede the editor's queued show request.
        awaitKeyboardVisibility(scenario, true);
        BoundedActivityAction.onActivity(scenario, activity ->
                activity.getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(), 0));
        awaitKeyboardVisibility(scenario, false);
    }

    private static void awaitKeyboardVisibility(ActivityScenario<PurlActivity> scenario, boolean visible) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            if (read(scenario, activity -> {
                final View output = activity.findViewById(R.id.base_url);
                final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(activity.findViewById(R.id.cleaning_root));
                final var keyboard = activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
                return activity.hasWindowFocus() && output.hasFocus() && insets != null
                        && (!visible || keyboard.isActive(output))
                        && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == visible;
            })) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Expected the focused output keyboard to be " + (visible ? "visible" : "dismissed"));
    }

    private static void touchUndoAfterEntry(ActivityScenario<PurlActivity> scenario, int steps) {
        // Check moves the source, dismisses the IME and shows the result and dock. Wait for
        // their viewport before scrolling once, then tap the fully visible button exactly once.
        CleaningAccessibilityTest.reveal(scenario, activity -> activity.findViewById(R.id.action_undo));
        final View undo = ViewTapReadiness.await(scenario, activity -> activity.findViewById(R.id.action_undo),
                "Undo after Check and result layout");
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertEquals("Entry transition preserves history", steps, owner(activity).historySize());
            assertTrue(undo.isClickable());
        });
        onView(sameInstance(undo)).perform(click());
        BoundedActivityAction.onActivity(scenario, activity ->
                assertEquals("One Undo tap consumes exactly one step", steps - 1, owner(activity).historySize()));
    }

    private static void touchUndo() { onView(withId(R.id.action_undo)).perform(scrollTo(), click()); }
    private static CleaningSession owner(PurlActivity activity) {
        try { final Field f = PurlActivity.class.getDeclaredField("session"); f.setAccessible(true); return (CleaningSession) f.get(activity); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static <T> T read(ActivityScenario<PurlActivity> scenario, Function<PurlActivity, T> action) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, a -> result.set(action.apply(a))); return result.get();
    }
    private static String output(PurlActivity activity) { return ((EditText) activity.findViewById(R.id.base_url)).getText().toString(); }
    private static void assertUnsupportedOutputNotice(PurlActivity activity, boolean expected) {
        final TextView notice = activity.findViewById(R.id.cleaning_input_feedback);
        assertEquals(expected ? View.VISIBLE : View.GONE, notice.getVisibility());
        if (expected) assertEquals(activity.getString(R.string.feedback_output_invalid), notice.getText().toString());
    }

    private static void assertReason(PurlActivity activity, int index, int reason, String rule) {
        final View row = CleaningTestRows.existing(activity, index);
        assertNotNull("Prepared reason row", row);
        final var expected = rule == null ? activity.getString(reason) : activity.getString(reason, rule);
        final var location = activity.getString(owner(activity).state().occurrences.get(index).inFragment
                ? R.string.cleaning_fragment : R.string.cleaning_query);
        final var explanation = (TextView) row.findViewById(R.id.cleaning_parameter_explanation);
        // The visible row names the reason category. The spoken text gives the full occurrence reason.
        final int caption = reason == R.string.cleaning_reason_manual_drop || reason == R.string.cleaning_reason_manual_keep
                ? R.string.clean_reason_manual : rule != null ? R.string.clean_reason_rule : R.string.clean_reason_default;
        assertEquals(activity.getString(caption), explanation.getText().toString());
        assertEquals(activity.getString(R.string.cleaning_occurrence_reason, index + 1, location, expected),
                explanation.getContentDescription().toString());
    }

    private static void assertRuleExplanation(PurlActivity activity) {
        final View row = CleaningTestRows.reveal(activity, 0);
        assertTrue(row.findViewById(R.id.cleaning_parameter_explanation).performClick());
        final var sheet = currentExplanation(activity);
        try {
            assertTrue(sheet.isShowing());
            final var expected = activity.getString(R.string.cleaning_reason_rule_keep, activity.getString(R.string.rule_name_youtube));
            assertEquals(expected, sheet.<TextView>findViewById(R.id.explain_why).getText().toString());
        } finally {
            sheet.dismiss();
        }
    }

    private static android.app.Dialog currentExplanation(PurlActivity activity) {
        try {
            final var field = PurlActivity.class.getDeclaredField("openSheet");
            field.setAccessible(true);
            final var dialog = (android.app.Dialog) field.get(activity);
            assertNotNull("Actual occurrence explanation sheet", dialog);
            return dialog;
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot observe the occurrence explanation", failure);
        }
    }

    private static void toggle(PurlActivity activity, int index) {
        final View action = CleaningTestRows.reveal(activity, index).findViewById(R.id.parameter_name_add);
        assertNotNull("Occurrence action " + index, action);
        assertTrue(action.performClick());
    }
}
