package crypto.crab.app.purl.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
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
import crypto.crab.app.purl.ViewTapReadiness;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public class CleaningSharedDraftTest {
    private static final String LINK = "https://youtube.com/watch?v=abc&list=xyz&t=90&si=tracking";
    private static final String MESSAGE = "Read " + LINK + "\n" + LINK;
    private static final String SECOND = "https://google.com/maps/search/?api=1&query=Prague&utm=ref";
    private static final String THREE = "Read " + LINK + "\nThen " + SECOND + "\nAgain " + LINK;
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
            awaitEditorFocus(scenario);
            openChoices(scenario, 2);
            checkOption(scenario, 0, LINK, 2, true);
            BoundedActivityAction.onActivity(scenario, activity ->
                    assertEquals("https://youtube.com/watch?v=abc&list=xyz&t=90", output(activity)));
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
        final String edited = "  https://example.org/a%26b  ";
        final var intent = new Intent(instrumentation.getTargetContext(), PurlActivity.class)
                .setAction(Intent.ACTION_SEND).putExtra(URL_TO_PROCESS, THREE);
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

            showOption(scenario, 1, SECOND, true);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(SECOND, owner(activity).state().source);
                assertEquals("https://google.com/maps/search/?api=1&query=Prague", output(activity));
                assertEquals(4, owner(activity).historySize());
            });
            // Recreate with a visible sheet. Neither that sheet nor an option is replayed.
            showOption(scenario, 0, LINK, false);
            scenario.recreate();
            awaitEditorFocus(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(SECOND, owner(activity).state().source);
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

    @Test public void zorroDarkSelectsFirstCardAfterExpandingOriginalMessage() {
        exerciseDisclosure(Appearance.Skin.ZORRO, Appearance.Mode.DARK);
    }

    @Test public void clearShowsSingularAndMultipleGuidanceAndOriginalMessage() {
        exerciseDisclosure(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
    }

    private void exerciseDisclosure(Appearance.Skin skin, Appearance.Mode mode) {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin).mode(mode)));
            for (int count : new int[]{1, 3}) {
                final String message = count == 1 ? "Read this " + LINK : THREE;
                final var intent = new Intent(context, PurlActivity.class)
                        .setAction(Intent.ACTION_SEND).putExtra(URL_TO_PROCESS, message);
                try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(intent);
                     var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertEquals(skin, activity.presentation().skin());
                        assertEquals(mode == Appearance.Mode.DARK, activity.presentation().dark());
                    });
                    openChoices(scenario, count);
                    checkOption(scenario, 0, LINK, count, false);
                    if (count == 3) {
                        checkOption(scenario, 1, SECOND, count, false);
                        checkOption(scenario, 2, LINK, count, false);
                    }
                    if (count == 1) {
                        onView(sameInstance(disclosure(scenario, count, message, true))).perform(click());
                    }
                    onView(sameInstance(disclosure(scenario, count, message, false))).perform(click());
                    disclosure(scenario, count, message, true);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertEquals(message, output(activity));
                        assertEquals(0, owner(activity).historySize());
                    });
                    checkOption(scenario, 0, LINK, count, true);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertEquals(LINK, owner(activity).state().source);
                        assertEquals("https://youtube.com/watch?v=abc&list=xyz&t=90", output(activity));
                        assertEquals(1, owner(activity).historySize());
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    private static View disclosure(ActivityScenario<PurlActivity> scenario, int count,
                                   String message, boolean expanded) {
        final View label = reach(scenario, count, R.id.clean_message_label);
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertEquals(activity.getString(expanded ? R.string.design_disclosure_expanded
                    : R.string.design_disclosure_collapsed), ViewCompat.getStateDescription(label));
            final TextView body = ((View) label.getParent()).findViewById(R.id.clean_message_text);
            assertEquals(expanded, body.isShown());
            assertEquals(expanded ? message : "", body.getText().toString());
        });
        return label;
    }

    private static void showOption(ActivityScenario<PurlActivity> scenario, int position, String raw, boolean select) {
        openChoices(scenario, 3);
        checkOption(scenario, position, raw, 3, select);
    }

    private static void openChoices(ActivityScenario<PurlActivity> scenario, int count) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(activity.findViewById(R.id.clean_choose_link).performClick());
            final RecyclerView list = sheet(activity).findViewById(R.id.clean_shared_list);
            assertEquals(count + 1, list.getAdapter().getItemCount());
        });
    }

    private static View reach(ActivityScenario<PurlActivity> scenario, int position, int id) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final RecyclerView list = sheet(activity).findViewById(R.id.clean_shared_list);
            ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(position, 0);
        });
        return ViewTapReadiness.await(scenario, activity -> {
            final Dialog dialog = sheet(activity);
            if (dialog == null || !dialog.isShowing()) return null;
            final RecyclerView list = dialog.findViewById(R.id.clean_shared_list);
            final var row = list.findViewHolderForAdapterPosition(position);
            return row == null || list.isLayoutRequested() || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE
                    ? null : row.itemView.findViewById(id);
        }, "Shared link row " + position);
    }

    private static void checkOption(ActivityScenario<PurlActivity> scenario, int position, String raw,
                                    int count, boolean select) {
        final View card = reach(scenario, position, R.id.clean_link_card);
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertTrue(card.isClickable());
            assertTrue(card.isFocusable());
            assertEquals(Integer.toString(position + 1),
                    card.<TextView>findViewById(R.id.clean_link_number).getText().toString());
            final TextView option = card.findViewById(R.id.clean_link_option);
            assertFalse(option.isClickable());
            assertEquals(raw, option.getText().toString());
            assertNotNull(card.getContentDescription());
            assertTrue(card.getContentDescription().length() > 0);
            assertEquals(activity.getString(R.string.clean_link_position, position + 1, count, raw),
                    card.getContentDescription().toString());
            final TextView guidance = ((View) card.getParent()).findViewById(R.id.clean_choice_guidance);
            assertEquals(position == 0, guidance.isShown());
            if (position == 0) {
                final boolean zorro = activity.presentation().skin() == Appearance.Skin.ZORRO;
                final int prompt = zorro
                        ? (count == 1 ? R.string.clean_pick_one_zorro : R.string.clean_pick_many_zorro)
                        : (count == 1 ? R.string.clean_pick_one : R.string.clean_pick_many);
                assertEquals(activity.getString(prompt), guidance.getText().toString());
            }
        });
        if (select) {
            onView(sameInstance(card)).perform(click());
            awaitEditorFocus(scenario);
        }
    }

    private static void awaitEditorFocus(ActivityScenario<PurlActivity> scenario) {
        await(scenario, "Editor regained focus without a sheet",
                activity -> activity.hasWindowFocus() && !activity.hasPendingEditorSheet());
    }

    private static <A extends Activity> void await(ActivityScenario<A> scenario, String description, Predicate<A> ready) {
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

    private static final String BLANK = " \n\u00a0\u0085";
    private static final String PADDED = " \u00a0https://example.org/%20?x=1\t ";

    @Test public void homePasteCleanAndGoPreserveDraftSelectionAndRoute() {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        final var launches = new ArrayList<String>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (intent.getComponent() == null
                        || !PurlActivity.class.getName().equals(intent.getComponent().getClassName())) return null;
                launches.add(intent.getStringExtra(URL_TYPED_ENTRY));
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            for (var skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                launches.clear();
                try (final var home = ActivityScenario.launch(MainActivity.class)) {
                    await(home, "Home clipboard focus", Activity::hasWindowFocus);
                    home.onActivity(activity -> {
                        assertEquals(skin, activity.presentation().skin());
                        final EditText field = activity.findViewById(R.id.home_field);
                        field.setText(LINK);
                        activity.findViewById(R.id.home_route_toggle).performClick();
                        activity.findViewById(R.id.visit_route_tor).performClick();
                        final android.widget.RadioGroup routes = activity.findViewById(R.id.home_route_choices);
                        assertEquals(R.id.visit_route_tor, routes.getCheckedRadioButtonId());
                        field.requestFocus();
                        field.setSelection(2, 6);
                        setClip(activity, BLANK);
                        activity.findViewById(R.id.home_paste).performClick();
                        assertSelection(field, LINK, 2, 6);
                        field.selectAll();
                        assertTrue(field.onTextContextMenuItem(android.R.id.paste));
                        assertSelection(field, LINK, 0, LINK.length());
                        assertEquals(R.id.visit_route_tor, routes.getCheckedRadioButtonId());
                        setClip(activity, "changed before recreation");
                    });
                    home.recreate();
                    await(home, "Restored Home clipboard focus", Activity::hasWindowFocus);
                    home.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.home_field);
                        assertEquals(LINK, field.getText().toString());
                        final android.widget.RadioGroup routes = activity.findViewById(R.id.home_route_choices);
                        assertEquals(R.id.visit_route_tor, routes.getCheckedRadioButtonId());
                        field.setText(BLANK);
                        field.setSelection(1, 3);
                        activity.findViewById(R.id.manual).performClick();
                        field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
                        assertTrue(launches.isEmpty());
                        assertSelection(field, BLANK, 1, 3);
                        setClip(activity, PADDED);
                        activity.findViewById(R.id.home_paste).performClick();
                        assertEquals(PADDED, field.getText().toString());
                        activity.findViewById(R.id.manual).performClick();
                        field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
                        assertEquals(java.util.List.of(PADDED, PADDED), launches);
                        activity.getSystemService(ClipboardManager.class).clearPrimaryClip();
                    });
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    @Test public void editorPasteAndCleanPreserveSelectionAndRejectBlankInBothSkins() {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                try (final var editor = ActivityScenario.launch(PurlActivity.class)) {
                    awaitEditorFocus(editor);
                    editor.onActivity(activity -> {
                        assertEquals(skin, activity.presentation().skin());
                        final EditText field = activity.findViewById(R.id.original_url);
                        final TextView error = activity.findViewById(R.id.entry_error_text);
                        setClip(activity, BLANK);
                        activity.findViewById(R.id.entry_paste).performClick();
                        assertEquals("", field.getText().toString());
                        assertTrue(error.isShown());
                        assertEquals(activity.getString(R.string.design_entry_clip_empty), error.getText().toString());
                        field.setText(LINK);
                        field.setSelection(2, 6);
                        activity.findViewById(R.id.entry_paste).performClick();
                        assertSelection(field, LINK, 2, 6);
                        field.setText(BLANK);
                        field.setSelection(1, 3);
                        final View clean = activity.findViewById(R.id.entry_check);
                        assertEquals(skin == Appearance.Skin.ZORRO, clean.isEnabled());
                        if (clean.isEnabled()) {
                            clean.performClick();
                            assertTrue(error.isShown());
                            assertEquals(activity.getString(R.string.design_entry_error_empty), error.getText().toString());
                        }
                        assertTrue(clean.isShown());
                        assertSelection(field, BLANK, 1, 3);
                        setClip(activity, PADDED);
                        activity.findViewById(R.id.entry_paste).performClick();
                        assertEquals(PADDED, field.getText().toString());
                        setClip(activity, "changed before recreation");
                    });
                    editor.recreate();
                    awaitEditorFocus(editor);
                    editor.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.original_url);
                        assertEquals(PADDED, field.getText().toString());
                        activity.findViewById(R.id.entry_check).performClick();
                        assertEquals(PADDED, field.getText().toString());
                        assertEquals(" \u00a0https://example.org/%20\t ", output(activity));
                        activity.getSystemService(ClipboardManager.class).clearPrimaryClip();
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    private static void setClip(Activity activity, String value) {
        activity.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("fixture", value));
    }

    private static void assertSelection(EditText field, String text, int start, int end) {
        assertEquals(text, field.getText().toString());
        assertEquals(start, field.getSelectionStart());
        assertEquals(end, field.getSelectionEnd());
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

    @Test public void previousReleaseAutomaticSelectionsSurviveCompactSaveToggleAndUndo() {
        final String maps = "https://google.com/maps/search/";
        final String watch = "https://youtube.com/watch";
        final String[] sources = {maps + "?api=1&query=Prague&utm=ref", watch + "?v=id&list=PL&t=90&utm=ref",
                watch + "?v=&v=id&utm=ref", maps + "?api=1&query=Prague&utm=ref"};
        final String[] previous = {maps, watch + "?v=id", watch + "?v=", maps + "?query=Prague"};
        final String[] reset = {maps + "?api=1&query=Prague", watch + "?v=id&list=PL&t=90",
                watch + "?v=id", maps + "?api=1&query=Prague"};
        final boolean[][] saved = {{false, false, false}, {true, false, false, false},
                {true, false, false}, {false, true, false}};
        for (int i = 0; i < sources.length; i++) {
            final var old = new Bundle();
            final var manual = new boolean[saved[i].length];
            if (i == 3) manual[1] = true;
            old.putString("cleaning.source", sources[i]);
            old.putString("cleaning.output", previous[i]);
            old.putBooleanArray("cleaning.selected", saved[i]);
            old.putBooleanArray("cleaning.manual", manual);
            old.putIntArray("cleaning.carets", new int[]{1, 4, 3, 5});
            final var decoded = CleaningDraftState.read(old);
            assertEquals(previous[i], decoded.output);
            assertEquals(saved[i].length, decoded.occurrences.size());
            for (int j = 0; j < saved[i].length; j++) {
                final var row = decoded.occurrences.get(j);
                assertEquals(saved[i][j], row.selected);
                assertEquals(manual[j] ? CleaningSession.Reason.MANUAL_KEEP
                                : saved[i][j] ? CleaningSession.Reason.RULE_KEEP
                                : i == 2 && j == 1 ? CleaningSession.Reason.RULE_LATER
                                : CleaningSession.Reason.DEFAULT_DROP, row.reason);
            }
            final var compact = new Bundle();
            CleaningDraftState.write(compact, decoded, false);
            final var restored = new CleaningSession(CleaningDraftState.read(compact));
            assertTrue(decoded.sameContent(restored.state()));
            assertFalse(restored.canUndo());
            assertEquals(4, restored.state().sourceEnd);
            restored.toggle(saved[i].length - 1);
            assertEquals(previous[i] + (i == 0 ? "?" : "&") + "utm=ref", restored.state().output);
            assertTrue(restored.undo());
            assertTrue(decoded.sameContent(restored.state()));
            restored.reset();
            assertEquals(reset[i], restored.state().output);
            assertTrue(restored.undo());
            assertTrue(decoded.sameContent(restored.state()));
            old.putBoolean("cleaning.direct", true);
            old.putString("cleaning.output", "hand edited");
            final var direct = CleaningDraftState.read(old);
            CleaningDraftState.write(compact, direct, false);
            final var edited = new CleaningSession(CleaningDraftState.read(compact));
            assertTrue(edited.state().directOutput);
            assertFalse(edited.state().outputWarningDismissed);
            edited.toggle(saved[i].length - 1);
            assertFalse(edited.state().directOutput);
            assertEquals(previous[i] + (i == 0 ? "?" : "&") + "utm=ref", edited.state().output);
            assertTrue(edited.undo());
            assertTrue(edited.state().sameContent(direct));
        }
    }

    @Test public void legacyPaddingKeepsOpaqueFragmentAndDuplicateProvenanceUntilReset() {
        final String article = " https://novinky.cz/p";
        final String video = " https://youtube.com/watch";
        final var story = restorePadded(article + "?a=1&b=2#x=3", article + "?a=1#x=3",
                new boolean[]{true, false}, new boolean[]{true, false});
        final var before = story.state();
        assertEquals(article, before.base);
        assertEquals("#x=3", before.fragment);
        assertEquals(CleaningSession.Reason.MANUAL_KEEP, before.occurrences.get(0).reason);
        assertEquals(CleaningSession.Reason.DEFAULT_DROP, before.occurrences.get(1).reason);
        story.toggle(1);
        assertEquals(article + "?a=1&b=2#x=3", story.state().output);
        assertTrue(story.undo());
        assertTrue(before.sameContent(story.state()));
        story.reset();
        assertFalse(story.state().legacyDefaults);
        assertEquals(article, story.state().output);
        assertEquals(3, story.state().occurrences.size());
        assertTrue(story.state().occurrences.get(2).inFragment);
        assertTrue(story.undo());
        assertTrue(before.sameContent(story.state()));

        final var watch = restorePadded(video + "?v=id&v=second", video, new boolean[2], new boolean[2]);
        final var dropped = watch.state();
        for (final var row : dropped.occurrences) {
            assertEquals(CleaningSession.Reason.DEFAULT_DROP, row.reason);
            assertNull(row.rule);
        }
        watch.toggle(1);
        assertEquals(video + "?v=second", watch.state().output);
        assertTrue(watch.undo());
        assertTrue(dropped.sameContent(watch.state()));
        watch.reset();
        assertEquals(video + "?v=id", watch.state().output);
        assertEquals(CleaningSession.Reason.RULE_KEEP, watch.state().occurrences.get(0).reason);
        assertEquals(CleaningSession.Reason.RULE_LATER, watch.state().occurrences.get(1).reason);
        assertTrue(watch.undo());
        assertTrue(dropped.sameContent(watch.state()));
        watch.edit(CleaningSession.Field.SOURCE, video + "?v=new");
        assertEquals(video + "?v=new", watch.state().output);
        assertFalse(watch.state().legacyDefaults);
        assertTrue(watch.undo());
        assertTrue(dropped.sameContent(watch.state()));

        final var tail = restorePadded(video + "?v=id&v=second\u00a0 ", video + "?v=second\u00a0 ",
                new boolean[]{false, true}, new boolean[]{false, true});
        assertEquals("second\u00a0 ", tail.state().occurrences.get(1).value);
        tail.toggle(1);
        assertEquals(video + "\u00a0 ", tail.state().output);
        tail.toggle(1);
        assertEquals(video + "?v=second\u00a0 ", tail.state().output);
    }

    private static CleaningSession restorePadded(String source, String output, boolean[] selected, boolean[] manual) {
        final var old = new Bundle();
        old.putString("cleaning.source", source);
        old.putString("cleaning.output", output);
        old.putBooleanArray("cleaning.selected", selected);
        old.putBooleanArray("cleaning.manual", manual);
        final var decoded = CleaningDraftState.read(old);
        assertTrue(decoded.legacyDefaults);
        assertEquals(source, decoded.source);
        assertEquals(output, decoded.output);
        assertEquals(selected.length, decoded.occurrences.size());
        final var compact = new Bundle();
        CleaningDraftState.write(compact, decoded, false);
        final var restored = new CleaningSession(CleaningDraftState.read(compact));
        assertTrue(restored.state().legacyDefaults);
        assertTrue(decoded.sameContent(restored.state()));
        assertFalse(restored.canUndo());
        return restored;
    }

    @Test public void externalBlankTextKeepsRawActionsInBothSkins() {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        final var sends = new ArrayList<Intent>();
        final var chooser = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_CHOOSER.equals(intent.getAction())) return null;
                sends.add(intent.getParcelableExtra(Intent.EXTRA_INTENT));
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        instrumentation.addMonitor(chooser);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                try (final var host = ActivityScenario.launch(PurlActivity.class)) {
                    awaitEditorFocus(host);
                    host.onActivity(a -> assertTrue(a.findViewById(R.id.clean_entry_panel).isShown()));
                    for (boolean share : new boolean[]{true, false}) {
                        final var entry = new Intent(context, share ? ShareActivity.class
                                : crypto.crab.app.purl.ui.preprocess.ContextActivity.class)
                                .setType("text/plain").setAction(share ? Intent.ACTION_SEND : Intent.ACTION_PROCESS_TEXT)
                                .putExtra(share ? Intent.EXTRA_TEXT : Intent.EXTRA_PROCESS_TEXT, BLANK);
                        final var monitor = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
                        try {
                            host.onActivity(a -> a.startActivity(entry));
                            final var editor = (PurlActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                            assertNotNull(editor);
                            try {
                                final var focused = new AtomicBoolean();
                                final long deadline = SystemClock.elapsedRealtime() + 5000;
                                do {
                                    instrumentation.runOnMainSync(() -> focused.set(editor.hasWindowFocus()));
                                    if (focused.get()) break;
                                    SystemClock.sleep(30);
                                } while (SystemClock.elapsedRealtime() < deadline);
                                assertTrue(focused.get());
                                BoundedActivityAction.onMain(() -> {
                                    assertEquals(skin, editor.presentation().skin());
                                    assertEquals(BLANK, editor.getIntent().getStringExtra(URL_TO_PROCESS));
                                    assertEquals(BLANK, owner(editor).state().source);
                                    assertEquals(BLANK, output(editor));
                                    final View copy = editor.findViewById(R.id.action_copy);
                                    final View send = editor.findViewById(R.id.action_share);
                                    assertTrue(copy.isShown() && send.isShown());
                                    final var clipboard = editor.getSystemService(ClipboardManager.class);
                                    final var saved = clipboard.getPrimaryClip();
                                    try {
                                        setClip(editor, "sentinel");
                                        assertTrue(copy.performClick());
                                        assertEquals(BLANK, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                                        sends.clear();
                                        assertTrue(send.performClick());
                                        assertEquals(1, sends.size());
                                        assertEquals(Intent.ACTION_SEND, sends.get(0).getAction());
                                        assertEquals("text/plain", sends.get(0).getType());
                                        assertEquals(BLANK, sends.get(0).getStringExtra(Intent.EXTRA_TEXT));
                                    } finally {
                                        if (saved == null) clipboard.clearPrimaryClip();
                                        else clipboard.setPrimaryClip(saved);
                                    }
                                }, 5000);
                            } finally {
                                instrumentation.runOnMainSync(editor::finish);
                            }
                        } finally {
                            instrumentation.removeMonitor(monitor);
                        }
                        awaitEditorFocus(host);
                    }
                }
            }
        } finally {
            instrumentation.removeMonitor(chooser);
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    @Test public void zeroRowLegacyFragmentOffersResetAndUndoOnlyWhenDefaultsChange() {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        final String article = " https://novinky.cz/p";
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                for (String source : new String[]{article, article + "#x=3"}) {
                    final var intent = new Intent(context, PurlActivity.class).putExtra(URL_TO_PROCESS, article);
                    try (ActivityScenario<PurlActivity> editor = ActivityScenario.launch(intent)) {
                        final var old = restorePadded(source, source, new boolean[0], new boolean[0]).state();
                        editor.onActivity(a -> {
                            assertFalse(a.findViewById(R.id.action_refresh).isShown());
                            // Install a decoded draft with no history before the Activity rebinds its retained session.
                            try {
                                final var current = CleaningSession.class.getDeclaredField("current");
                                current.setAccessible(true);
                                current.set(owner(a), old);
                            } catch (ReflectiveOperationException e) {
                                throw new AssertionError(e);
                            }
                        });
                        editor.recreate();
                        awaitEditorFocus(editor);
                        editor.onActivity(a -> {
                            assertEquals(skin, a.presentation().skin());
                            assertTrue(old.sameContent(owner(a).state()));
                            assertFalse(owner(a).canUndo());
                            assertEquals(source, output(a));
                            assertEquals(!source.equals(article), a.findViewById(R.id.action_refresh).isShown());
                        });
                        if (source.equals(article)) continue;
                        tapAction(editor, R.id.action_refresh);
                        editor.onActivity(a -> {
                            assertEquals(article, output(a));
                            final var state = owner(a).state();
                            assertFalse(state.legacyDefaults);
                            assertEquals(1, state.occurrences.size());
                            assertTrue(state.occurrences.get(0).inFragment);
                        });
                        tapAction(editor, R.id.action_undo);
                        editor.onActivity(a -> {
                            assertEquals(source, output(a));
                            assertTrue(old.sameContent(owner(a).state()));
                            assertTrue(owner(a).state().legacyDefaults);
                            assertFalse(owner(a).canUndo());
                            assertTrue(a.findViewById(R.id.action_refresh).isShown());
                        });
                    }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    private static void tapAction(ActivityScenario<PurlActivity> editor, int id) {
        CleaningAccessibilityTest.reveal(editor, a -> a.findViewById(id));
        final View button = ViewTapReadiness.await(editor, a -> a.findViewById(id), "Cleaning action");
        onView(sameInstance(button)).perform(click());
    }

    @Test public void resultFieldsRejectWholeBlankPlatformPasteAndAcceptExactNonblankText() {
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                final var intent = new Intent(context, PurlActivity.class).putExtra(URL_TO_PROCESS, LINK);
                try (ActivityScenario<PurlActivity> editor = ActivityScenario.launch(intent)) {
                    awaitEditorFocus(editor);
                    editor.onActivity(activity -> {
                        assertEquals(skin, activity.presentation().skin());
                        final var clipboard = activity.getSystemService(ClipboardManager.class);
                        final var saved = clipboard.getPrimaryClip();
                        try {
                            for (int id : new int[]{R.id.base_url, R.id.original_url}) {
                                if (id == R.id.original_url) {
                                    if (!activity.findViewById(R.id.original_edit).isShown())
                                        assertTrue(activity.findViewById(R.id.original_toggle).performClick());
                                    assertTrue(activity.findViewById(R.id.original_edit).performClick());
                                } else assertTrue(activity.findViewById(R.id.edit_result).performClick());
                                final EditText field = activity.findViewById(id);
                                assertTrue(field.isShown());
                                final var text = field.getText().toString();
                                field.selectAll();
                                final var before = owner(activity).state();
                                setClip(activity, BLANK);
                                assertTrue(field.onTextContextMenuItem(android.R.id.paste));
                                assertSelection(field, text, 0, text.length());
                                assertTrue(before.sameContent(owner(activity).state()));
                                setClip(activity, PADDED);
                                assertTrue(field.onTextContextMenuItem(android.R.id.paste));
                                assertEquals(PADDED, field.getText().toString());
                            }
                        } finally {
                            if (saved == null) clipboard.clearPrimaryClip();
                            else clipboard.setPrimaryClip(saved);
                        }
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    @Test public void rawCopyAndShareKeepNonemptyWhitespaceAndNeverSendEmptyOutput() {
        final var sends = new ArrayList<String>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_CHOOSER.equals(intent.getAction())) return null;
                final Intent payload = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                sends.add(payload.getStringExtra(Intent.EXTRA_TEXT));
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        instrumentation.addMonitor(monitor);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                final var intent = new Intent(context, PurlActivity.class).setAction(Intent.ACTION_SEND)
                        .putExtra(URL_TO_PROCESS, THREE);
                try (ActivityScenario<PurlActivity> editor = ActivityScenario.launch(intent)) {
                    awaitEditorFocus(editor);
                    editor.onActivity(activity -> {
                        final var clipboard = activity.getSystemService(ClipboardManager.class);
                        final var saved = clipboard.getPrimaryClip();
                        try {
                            final EditText result = activity.findViewById(R.id.base_url);
                            for (String raw : new String[]{THREE, "ordinary text? keep this", BLANK, ""}) {
                                if (!raw.equals(THREE)) result.setText(raw);
                                assertEquals(raw, output(activity));
                                setClip(activity, "sentinel");
                                sends.clear();
                                activity.findViewById(R.id.action_copy).performClick();
                                assertEquals(raw.isEmpty() ? "sentinel" : raw,
                                        clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                                activity.findViewById(R.id.action_share).performClick();
                                assertEquals(raw.isEmpty() ? java.util.List.of() : java.util.List.of(raw), sends);
                                assertEquals(raw, output(activity));
                                assertFalse(activity.isFinishing());
                            }
                        } finally {
                            if (saved == null) clipboard.clearPrimaryClip();
                            else clipboard.setPrimaryClip(saved);
                        }
                    });
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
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
