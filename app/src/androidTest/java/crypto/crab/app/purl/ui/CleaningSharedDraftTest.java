package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY;
import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;

@RunWith(AndroidJUnit4.class)
public class CleaningSharedDraftTest {
    private static final String LINK = "https://youtube.com/watch?v=abc&list=xyz&t=90&si=tracking";
    private static final String MESSAGE = "Read " + LINK + "\n" + LINK;
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test public void chooserResultsLeaveBothEditorsAndUndoIntact() {
        for (boolean external : new boolean[]{true, false}) {
            for (int result : new int[]{Activity.RESULT_CANCELED, Activity.RESULT_OK}) {
                final var sends = new ArrayList<Intent>();
                final var monitor = new Instrumentation.ActivityMonitor() {
                    @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                        if (!Intent.ACTION_CHOOSER.equals(intent.getAction())) return null;
                        sends.add(intent.getParcelableExtra(Intent.EXTRA_INTENT));
                        return new Instrumentation.ActivityResult(result, null);
                    }
                };
                instrumentation.addMonitor(monitor);
                final var intent = new Intent(instrumentation.getTargetContext(), PurlActivity.class)
                        .putExtra(external ? URL_TO_PROCESS : URL_TYPED_ENTRY, LINK);
                try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(intent)) {
                    scenario.onActivity(activity -> {
                        final EditText output = activity.findViewById(R.id.base_url);
                        output.setText("  exact %26  ");
                        output.setSelection(2, 7);
                        activity.findViewById(R.id.action_share).performClick();
                        assertFalse(activity.isFinishing());
                        assertEquals(1, sends.size());
                        assertEquals("  exact %26  ", sends.get(0).getStringExtra(Intent.EXTRA_TEXT));
                    });
                    scenario.recreate();
                    scenario.onActivity(activity -> {
                        final EditText output = activity.findViewById(R.id.base_url);
                        assertEquals("  exact %26  ", output.getText().toString());
                        assertEquals(2, output.getSelectionStart());
                        assertEquals(7, output.getSelectionEnd());
                        assertEquals(1, sends.size());
                        activity.findViewById(R.id.action_undo).performClick();
                        assertEquals("https://youtube.com/watch?v=abc&list=xyz&t=90", output.getText().toString());
                    });
                } finally {
                    instrumentation.removeMonitor(monitor);
                }
            }
        }
    }

    @Test public void captionStaysLiteralUntilExplicitChoiceAndDoesNotReplay() {
        final var intent = new Intent(instrumentation.getTargetContext(), PurlActivity.class)
                .setAction(Intent.ACTION_SEND).putExtra(URL_TO_PROCESS, MESSAGE);
        try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                assertFalse(activity.hasPendingEditorSheet());
                assertEquals(View.GONE, activity.findViewById(R.id.cleaning_browser_section).getVisibility());
                assertFalse(activity.findViewById(R.id.action_save).isEnabled());
                activity.findViewById(R.id.clean_choose_link).performClick();
                sheet(activity).cancel();
                assertEquals(MESSAGE, output(activity));
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertFalse(activity.hasPendingEditorSheet());
                activity.findViewById(R.id.clean_choose_link).performClick();
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                final RecyclerView list = sheet(activity).findViewById(R.id.clean_shared_list);
                assertEquals(3, list.getAdapter().getItemCount());
                final TextView option = list.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.clean_link_option);
                assertEquals(LINK, option.getText().toString());
                assertTrue(option.performClick());
                assertEquals("https://youtube.com/watch?v=abc&list=xyz&t=90", output(activity));
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertFalse(activity.hasPendingEditorSheet());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.clean_choose_link).getVisibility());
                activity.findViewById(R.id.action_undo).performClick();
                assertEquals(MESSAGE, output(activity));
            });
        }
    }

    @Test public void backDismissesOnlyLinkChoicesAndUndoRestoresTheEditedFirstLink() {
        final String second = "https://google.com/maps/search/?api=1&query=Prague&utm=ref";
        final String message = "Read " + LINK + "
Then " + second + "
Again " + LINK;
        final String edited = "  https://example.org/a%26b  ";
        final var intent = new Intent(instrumentation.getTargetContext(), PurlActivity.class)
                .setAction(Intent.ACTION_SEND).putExtra(URL_TO_PROCESS, message);
        try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(intent);
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            showOption(scenario, 0, LINK, true);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(CleaningTestRows.reveal(activity, 2).findViewById(R.id.parameter_name_add).performClick());
                assertEquals("https://youtube.com/watch?v=abc&list=xyz", output(activity));
                final EditText result = activity.findViewById(R.id.base_url);
                result.setText(edited);
                result.setSelection(3, 10);
                activity.<EditText>findViewById(R.id.original_url).setSelection(1, 5);
            });

            // Show the repeated candidate and wait for the sheet window to receive real Back.
            showOption(scenario, 2, LINK, false);
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            awaitEditorFocus(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> assertEditedFirstLink(activity, edited));

            showOption(scenario, 1, second, true);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(second, owner(activity).state().source);
                assertEquals("https://google.com/maps/search/?api=1&query=Prague", output(activity));
                assertEquals(4, owner(activity).historySize());
            });
            // Recreate with a visible sheet. Neither that sheet nor an option is replayed.
            showOption(scenario, 0, LINK, false);
            scenario.recreate();
            awaitEditorFocus(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(second, owner(activity).state().source);
                assertEquals("https://google.com/maps/search/?api=1&query=Prague", output(activity));
                assertEquals(4, owner(activity).historySize());
                assertTrue(activity.findViewById(R.id.action_undo).performClick());
                assertEditedFirstLink(activity, edited);
                assertTrue(activity.findViewById(R.id.action_undo).performClick());
                assertEquals("https://youtube.com/watch?v=abc&list=xyz", output(activity));
            });
        }
    }

    private static void assertEditedFirstLink(PurlActivity activity, String edited) {
        assertFalse(activity.isFinishing());
        assertFalse(activity.hasPendingEditorSheet());
        final var session = owner(activity);
        final var state = session.state();
        assertEquals(LINK, state.source);
        assertTrue(state.directOutput);
        assertEquals(edited, output(activity));
        final EditText source = activity.findViewById(R.id.original_url);
        final EditText result = activity.findViewById(R.id.base_url);
        assertEquals(1, source.getSelectionStart());
        assertEquals(5, source.getSelectionEnd());
        assertEquals(3, result.getSelectionStart());
        assertEquals(10, result.getSelectionEnd());
        assertEquals(4, state.occurrences.size());
        assertTrue(state.occurrences.get(0).selected);
        assertTrue(state.occurrences.get(1).selected);
        assertEquals(CleaningSession.Reason.MANUAL_DROP, state.occurrences.get(2).reason);
        assertFalse(state.occurrences.get(2).selected);
        assertFalse(state.occurrences.get(3).selected);
        assertEquals(3, session.historySize());
        assertTrue(activity.findViewById(R.id.action_undo).isEnabled());
    }

    private static CleaningSession owner(PurlActivity activity) {
        try {
            final var field = PurlActivity.class.getDeclaredField("session");
            field.setAccessible(true);
            return (CleaningSession) field.get(activity);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void showOption(ActivityScenario<PurlActivity> scenario, int position, String raw, boolean select) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(activity.findViewById(R.id.clean_choose_link).performClick());
            final RecyclerView list = sheet(activity).findViewById(R.id.clean_shared_list);
            assertEquals(4, list.getAdapter().getItemCount());
            list.scrollToPosition(position);
        });
        await(scenario, "Focused link option " + position, activity -> {
            final var dialog = sheet(activity);
            if (dialog == null || !dialog.isShowing() || !dialog.getWindow().getDecorView().hasWindowFocus())
                return false;
            final RecyclerView list = dialog.findViewById(R.id.clean_shared_list);
            final var row = list.findViewHolderForAdapterPosition(position);
            if (row == null) return false;
            final TextView button = row.itemView.findViewById(R.id.clean_link_option);
            if (!button.isShown() || !button.isLaidOut()) return false;
            assertEquals(raw, button.getText().toString());
            if (select) assertTrue(button.performClick());
            return true;
        });
        if (select) awaitEditorFocus(scenario);
    }

    private static void awaitEditorFocus(ActivityScenario<PurlActivity> scenario) {
        await(scenario, "Editor regained focus without a sheet",
                activity -> activity.hasWindowFocus() && !activity.hasPendingEditorSheet());
    }

    private static void await(ActivityScenario<PurlActivity> scenario, String description, Predicate<PurlActivity> ready) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        final var done = new AtomicBoolean();
        while (SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> done.set(ready.test(activity)),
                    Math.max(1L, deadline - SystemClock.elapsedRealtime()));
            if (done.get()) return;
            SystemClock.sleep(30);
        }
        fail(description);
    }

    @Test public void blankWholePastePreservesSelectionAndNonblankTextSurvives() {
        final var intent = new Intent(instrumentation.getTargetContext(), PurlActivity.class)
                .putExtra(URL_TO_PROCESS, LINK);
        try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                final EditText output = activity.findViewById(R.id.base_url);
                final String before = output.getText().toString();
                output.selectAll();
                paste(output, " \n\u00a0");
                assertEquals(before, output(activity));
                assertEquals(0, output.getSelectionStart());
                assertEquals(before.length(), output.getSelectionEnd());
                paste(output, "  exact  ");
                assertEquals("  exact  ", output(activity));
            });
        }
    }

    @Test public void compactDraftRetainsManualFlagsExactOutputAndLiteralText() {
        final var session = new CleaningSession("https://example.org/?a&b&c&d&e&f&g&h&i");
        session.toggle(0);
        session.toggle(3);
        session.toggle(7);
        session.toggle(7);
        session.toggle(8);
        session.edit(CleaningSession.Field.OUTPUT, "https://example.org/?a&👋&i");
        session.dismissOutputWarning();
        session.selections(2, 6, 8, 3);
        final var state = new Bundle();
        CleaningDraftState.write(state, session.state(), false);
        final var fresh = CleaningDraftState.read(state);
        assertTrue(session.state().sameContent(fresh));
        assertEquals(8, fresh.outputStart);
        assertEquals(3, fresh.outputEnd);
        final var text = CleaningSession.messageDraft(MESSAGE, MESSAGE, false, false);
        final var literal = new Bundle();
        CleaningDraftState.write(literal, text, true);
        assertTrue(text.sameContent(CleaningDraftState.read(literal)));
    }

    private static void paste(EditText field, String text) {
        ViewCompat.performReceiveContent(field, new ContentInfoCompat.Builder(
                ClipData.newPlainText("fixture", text), ContentInfoCompat.SOURCE_CLIPBOARD).build());
    }

    private static String output(PurlActivity activity) {
        return ((EditText) activity.findViewById(R.id.base_url)).getText().toString();
    }

    private static Dialog sheet(PurlActivity activity) {
        try {
            final var field = PurlActivity.class.getDeclaredField("openSheet");
            field.setAccessible(true);
            return (Dialog) field.get(activity);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
