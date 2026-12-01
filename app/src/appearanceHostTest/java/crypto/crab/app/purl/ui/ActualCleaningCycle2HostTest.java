package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.text.Layout;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import static org.junit.Assert.*;

/** Cycle-2 regressions for the URL-cleaning editor (PurlActivity), real production Activity, synthetic URLs only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle2HostTest {
    private static final String CLEAN = "https://www.novinky.cz/clanek/domaci-xyz-40412345?utm_source=hp&page=2&utm_source=feed#dop_ab_variant=0&source=hp";

    private static void select(Application application, Appearance.Skin skin) {
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    /** B10: manual-entry Reset must capture the current carets first, so Undo restores the caret the user had when they pressed Reset. */
    @Test public void manualResetCapturesTheCurrentCaretsSoUndoRestoresThem() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TYPED_ENTRY, CLEAN)).setup();
            try {
                final PurlActivity activity = controller.get();
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_name_add).performClick();   // a real content change, so Reset has something to undo
                final var output = (EditText) activity.findViewById(R.id.base_url);
                final var source = (EditText) activity.findViewById(R.id.original_url);
                output.setSelection(4, 9);                                                  // caret moves without any text change
                source.setSelection(6, 6);
                activity.findViewById(R.id.action_refresh).performClick();
                assertTrue(skin + ": Reset is undoable", activity.findViewById(R.id.action_undo).isEnabled());
                activity.findViewById(R.id.action_undo).performClick();
                assertEquals(skin + ": output selection start restored by Undo", 4, output.getSelectionStart());
                assertEquals(skin + ": output selection end restored by Undo", 9, output.getSelectionEnd());
                assertEquals(skin + ": source caret restored by Undo", 6, source.getSelectionStart());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static ActivityController<PurlActivity> launch(Application application, String extra, String value) {
        final var intent = new Intent(application, PurlActivity.class);
        if (extra != null) intent.putExtra(extra, value);
        return Robolectric.buildActivity(PurlActivity.class, intent).setup();
    }

    private static void clip(Application application, String text) {
        ((ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("t", text));
    }

    /** B1: the clipboard is read only by the explicit paste tap, never by create/resume/recreate; the pasted text joins the one session. */
    @Test public void entryReadsTheClipboardOnlyOnTheExplicitTapAndCommitsIntoTheSameSession() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            clip(application, "https://example.invalid/p?utm_source=a&id=3");
            final var controller = launch(application, null, null);
            try {
                PurlActivity activity = controller.get();
                final var source = (EditText) activity.findViewById(R.id.original_url);
                assertEquals(skin + ": create does not read the clipboard", "", source.getText().toString());
                controller.pause().resume().recreate();
                activity = controller.get();
                assertEquals(skin + ": resume/recreate do not read the clipboard", "", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                assertTrue(skin + ": the entry state is kept by recreation", activity.findViewById(R.id.clean_entry_panel).isShown());
                if (!AppearanceActivity.isZorro(activity)) assertFalse(skin + ": Check parameters is locked while empty", activity.findViewById(R.id.entry_check).isEnabled());
                assertTrue(skin + ": the locked/empty reason is stated", activity.findViewById(R.id.entry_reason_row) == null || activity.findViewById(R.id.entry_reason_row).isShown());
                activity.findViewById(R.id.entry_paste).performClick();
                final var field = (EditText) activity.findViewById(R.id.original_url);
                assertEquals(skin.toString(), "https://example.invalid/p?utm_source=a&id=3", field.getText().toString());
                assertTrue(skin + ": Check is available after a link exists", activity.findViewById(R.id.entry_check).isEnabled());
                activity.findViewById(R.id.entry_check).performClick();
                assertFalse(skin + ": entry panel left", activity.findViewById(R.id.clean_entry_panel).isShown());
                assertTrue(skin + ": result shown", ActualCleaningHostTest.resultGroupShown(activity));
                assertNotSame(skin + ": the field returned to the Original disclosure", activity.findViewById(R.id.entry_field_host), field.getParent());
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                assertEquals(skin.toString(), 2, CleaningTestRows.childCountAfterTraversal(activity));
                assertEquals(skin.toString(), "https://example.invalid/p", ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_name_add).performClick();
                assertEquals(skin.toString(), "https://example.invalid/p?id=3", ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                activity.findViewById(R.id.action_undo).performClick();
                assertEquals(skin.toString(), "https://example.invalid/p", ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                // The entry never reappears by itself and recreation now keeps the result.
                controller.recreate();
                final View panel = controller.get().findViewById(R.id.clean_entry_panel);
                assertTrue(skin + ": a recreated result does not inflate the entry panel at all", panel == null || !panel.isShown());
                assertEquals(skin.toString(), field.getText().toString(), ((EditText) controller.get().findViewById(R.id.original_url)).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void entryRefusesOversizedAndNonTextClipboardsWithoutChangingTheField() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, null, null);
            try {
                final PurlActivity activity = controller.get();
                clip(application, "x".repeat(40_000));
                activity.findViewById(R.id.entry_paste).performClick();
                assertEquals(skin.toString(), activity.getString(R.string.design_entry_clip_long), ((TextView) activity.findViewById(R.id.entry_error_text)).getText().toString());
                assertEquals(skin.toString(), "", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                ((ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newRawUri("u", Uri.parse("content://example.invalid/a")));
                activity.findViewById(R.id.entry_paste).performClick();
                assertEquals(skin.toString(), activity.getString(R.string.design_entry_clip_empty), ((TextView) activity.findViewById(R.id.entry_error_text)).getText().toString());
                // Typing clears the refusal; the field the user types into is the one entry field.
                final var field = (EditText) activity.findViewById(R.id.original_url);
                assertTrue(skin + ": the field is marked while refused", field.isActivated());
                field.setText("https://example.invalid/");
                assertFalse(skin + ": typing clears the refusal", activity.findViewById(R.id.entry_error_text).isShown());
                assertFalse(skin.toString(), field.isActivated());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** B2: the inline correction owns empty-output feedback and clears once the output exists again. */
    @Test public void emptyOutputCommandsReuseValidationAndDoNotDispatch() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var output = (EditText) activity.findViewById(R.id.base_url);
                output.setText("");
                final TextView feedback = activity.findViewById(R.id.cleaning_input_feedback);
                final var clipboard = activity.getSystemService(android.content.ClipboardManager.class);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("fixture", "keep this"));
                assertTrue(skin.toString(), feedback.isShown());
                final String instruction = activity.getString(R.string.feedback_output_empty);
                for (int action : new int[]{R.id.action_copy, R.id.action_save, R.id.action_share,
                        R.id.action_preview, R.id.clean_open_tor, R.id.action_open_link}) {
                    activity.findViewById(action).performClick();
                    assertNull(skin + ": empty output starts nothing", Shadows.shadowOf(activity).getNextStartedActivity());
                    assertEquals(skin.toString(), instruction, feedback.getText().toString());
                }
                assertEquals(skin.toString(), "keep this", clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                assertTrue(skin.toString(), feedback.isShown());
                assertTrue(skin + ": error stroke state on the field", output.isActivated());
                if (skin == Appearance.Skin.CLEAR)
                    assertTrue("error icon on the field", activity.findViewById(R.id.cleaning_error_icon).isShown());
                assertEquals(skin + ": the parameter rows are not replaced by the error", 5, CleaningTestRows.childCountAfterTraversal(activity));
                output.setText("https://example.invalid/");
                assertFalse(skin + ": the error clears with a valid output", feedback.isShown());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** B3: an already-clean link keeps its localized message, with the irrelevant heading, hint and counts removed. */
    @Test public void alreadyCleanLinkShowsOnlyTheMessageAndNoInventedCounts() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.NO_PARAMS);
            try {
                final PurlActivity activity = controller.get();
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_clean_note).isShown());
                assertEquals(skin.toString(), 0, ((ViewGroup) activity.findViewById(R.id.dynamicLayout)).getChildCount());
                assertFalse(skin + ": Undo/Restore only show when they can act", activity.findViewById(R.id.action_undo).isShown() || activity.findViewById(R.id.action_refresh).isShown());
                assertFalse(skin + ": no empty Parameters heading", activity.findViewById(R.id.cleaning_head).isShown());
                final View counts = activity.findViewById(R.id.cleaning_counts);
                assertFalse(skin + ": no zero-count summary", counts != null && counts.isShown());
                final View original = activity.findViewById(R.id.original_toggle);
                assertTrue(skin + ": Original remains reachable", original.isShown());
                if (!activity.findViewById(R.id.original_source).isShown()) assertTrue(original.performClick());
                assertTrue(activity.findViewById(R.id.original_source).isShown());
                assertEquals(ActualCleaningHostTest.NO_PARAMS,
                        activity.<TextView>findViewById(R.id.original_view).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** B8: the Original label states only what the entry actually shows. */
    @Test public void originalProvenanceIsTruthfulForEveryEntry() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final String[][] cases = {{ViewUtils.URL_TO_PROCESS, "design_original_from_app"}, {ViewUtils.URL_TYPED_ENTRY, "design_original_entered"}};
            for (String[] c : cases) {
                final var controller = launch(application, c[0], ActualCleaningHostTest.CLEAN);
                try {
                    final PurlActivity activity = controller.get();
                    final int id = application.getResources().getIdentifier(c[1], "string", application.getPackageName());
                    assertEquals(skin + " " + c[0], activity.getString(id), ((TextView) activity.findViewById(R.id.cleaning_source_label)).getText().toString());
                    activity.findViewById(R.id.original_edit).performClick();
                    assertEquals(skin + ": editing is stated", activity.getString(R.string.design_original_editing), ((TextView) activity.findViewById(R.id.cleaning_source_label)).getText().toString());
                } finally { controller.pause().stop().destroy(); }
            }
            // An empty entry that was typed in the editor itself has no known origin: the neutral wording.
            final var controller = launch(application, null, null);
            try {
                final PurlActivity activity = controller.get();
                ((EditText) activity.findViewById(R.id.original_url)).setText(ActualCleaningHostTest.CLEAN);
                activity.findViewById(R.id.entry_check).performClick();
                assertEquals(skin.toString(), activity.getString(R.string.design_original_readonly), ((TextView) activity.findViewById(R.id.cleaning_source_label)).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** Each visible disclosure names and explains the matching duplicate occurrence. */
    @Test public void explainTargetsIdentifyTheOccurrenceAndTheRowDoesNotStealKeepDrop() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String original = "https://www.novinky.cz/p?a=1&a=1#a=1";
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            ShadowDialog.reset();
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, original);
            try {
                final PurlActivity activity = controller.get();
                final TextView output = activity.findViewById(R.id.base_url);
                final String cleaned = output.getText().toString();
                final String reason = activity.getString(R.string.cleaning_reason_default_drop);
                for (int index = 0; index < 3; index++) {
                    final View row = CleaningTestRows.prepare(activity, index);
                    final View explanation = row.findViewById(R.id.cleaning_parameter_explanation);
                    final String location = activity.getString(index == 2 ? R.string.cleaning_fragment : R.string.cleaning_query);
                    final String label = activity.getString(R.string.cleaning_explain_parameter, index + 1, 3, location, "a");
                    final var node = explanation.createAccessibilityNodeInfo();
                    try {
                        assertTrue(explanation.isShown() && node.isClickable());
                        assertEquals(activity.getString(R.string.cleaning_occurrence_reason, index + 1, location, reason),
                                node.getContentDescription().toString());
                        final var clicks = node.getActionList().stream()
                                .filter(action -> action.getId() == AccessibilityNodeInfo.ACTION_CLICK).toList();
                        assertEquals(1, clicks.size());
                        assertEquals(label, clicks.getFirst().getLabel());
                    } finally { node.recycle(); }

                    assertTrue(explanation.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
                    final var sheet = ShadowDialog.getLatestDialog();
                    assertNotNull(sheet);
                    assertTrue(sheet.isShowing());
                    final int position = skin == Appearance.Skin.ZORRO ? R.string.design_position_e : R.string.design_position;
                    final String capitalized = location.substring(0, 1).toUpperCase(java.util.Locale.ENGLISH) + location.substring(1);
                    assertEquals(activity.getString(position, capitalized, index + 1, 3),
                            sheet.<TextView>findViewById(R.id.explain_location).getText().toString());
                    assertEquals("a = 1", sheet.<TextView>findViewById(R.id.explain_pair).getText().toString());
                    assertEquals(reason, sheet.<TextView>findViewById(R.id.explain_why).getText().toString());
                    assertEquals(cleaned, output.getText().toString());
                    assertFalse(activity.findViewById(R.id.action_undo).isEnabled());
                    sheet.dismiss();
                }
                ShadowDialog.reset();
                assertTrue(CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_name_add).performClick());
                assertNull("Keep/Drop does not open the sheet", ShadowDialog.getLatestDialog());
                assertEquals("https://www.novinky.cz/p?a=1", output.getText().toString());
            } finally {
                controller.pause().stop().destroy();
                ShadowDialog.reset();
            }
        }
    }

    /** B12: "What this site keeps" comes from the real rule for the URL's actual host and the session's choices. */
    @Test public void whatThisSiteKeepsIsDerivedFromTheActualHostRuleAndChoices() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            for (String url : new String[]{ActualCleaningHostTest.CLEAN, ActualCleaningHostTest.RULE}) {
                final String host = Uri.parse(url).getHost();
                final var controller = launch(application, ViewUtils.URL_TO_PROCESS, url);
                try {
                    final PurlActivity activity = controller.get();
                    assertTrue(CleaningTestRows.reveal(activity, 1).findViewById(R.id.cleaning_parameter_explanation).performClick());
                    final var dialog = ShadowDialog.getLatestDialog();
                    final String keeps = String.valueOf(((TextView) dialog.findViewById(R.id.explain_keeps)).getText());
                    final String expectedRule = url.equals(ActualCleaningHostTest.RULE)
                            ? activity.getString(R.string.design_explain_keeps_rule, host, "YouTube", "v")
                            : activity.getString(R.string.design_explain_keeps_none, host);
                    assertEquals(expectedRule, keeps);
                    final View keep = skin == Appearance.Skin.ZORRO ? dialog.findViewById(R.id.explain_keep) : dialog.findViewById(R.id.explain_toggle);
                    keep.performClick();
                    assertEquals(expectedRule, dialog.<TextView>findViewById(R.id.explain_keeps).getText().toString());
                    assertEquals(activity.getString(R.string.cleaning_reason_manual_keep),
                            dialog.<TextView>findViewById(R.id.explain_why).getText().toString());
                } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
            }
        }
    }

    private static void measureAt(TextView view, int widthPx) {
        view.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, widthPx, view.getMeasuredHeight());
    }

    /** N-4/B7: the break units are display-only spans that partition the real text; the canonical text, offsets, copy, selection and accessibility text are exact. */
    @Test public void urlBreakSpansNeverChangeTheCanonicalTextOrSelection() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final String url = ActualCleaningHostTest.CLEAN;
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                final var view = (TextView) activity.findViewById(R.id.original_view);
                assertTrue(skin + ": the read-only view is the break-aware view", view instanceof UrlTextView);
                measureAt(view, 520);
                assertEquals(skin.toString(), url, view.getText().toString());
                assertEquals(skin.toString(), url.length(), view.getText().length());
                final var spanned = (Spanned) view.getText();
                final var units = spanned.getSpans(0, url.length(), UrlBreaks.Unit.class);
                int covered = 0;
                for (var unit : units) {
                    assertTrue(skin + ": a unit is never empty", spanned.getSpanEnd(unit) > spanned.getSpanStart(unit));
                    covered += spanned.getSpanEnd(unit) - spanned.getSpanStart(unit);
                }
                assertEquals(skin + ": the units partition the text exactly (no overlap, no gap)", url.length(), covered);
                assertTrue(skin + ": break opportunities exist", units.length > 8);
                // Whole and partial selection copy the exact real text.
                final var manager = (ClipboardManager) application.getSystemService(Context.CLIPBOARD_SERVICE);
                view.setTextIsSelectable(true);
                Selection(view, 0, url.length());
                assertTrue(view.onTextContextMenuItem(android.R.id.copy));
                assertEquals(skin.toString(), url, manager.getPrimaryClip().getItemAt(0).getText().toString());
                Selection(view, 8, 31);
                assertTrue(view.onTextContextMenuItem(android.R.id.copy));
                assertEquals(skin + ": a partial selection keeps character precision", url.substring(8, 31), manager.getPrimaryClip().getItemAt(0).getText().toString());
                // A selection survives a width change that reshapes the units.
                measureAt(view, 380);
                assertEquals(skin + ": the text is unchanged by a reshape", url, view.getText().toString());
                assertEquals(skin + ": the selection is kept", 8, view.getSelectionStart());
                assertEquals(skin + ": the selection is kept", 31, view.getSelectionEnd());
                // Accessibility sees the same characters; no marker is injected anywhere.
                final AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
                assertEquals(skin.toString(), url, node.getText().toString());
                for (int i = 0; i < url.length(); i++) assertTrue("no injected marker", url.charAt(i) != '\u200B' && url.charAt(i) != '\u2060' && url.charAt(i) != '\uFFFC');
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static void Selection(TextView view, int start, int end) { android.text.Selection.setSelection((Spannable) view.getText(), start, end); }

    /** URL structures that stress the rule: scheme, hosts, a long label, runs of delimiters, a trailing dash, IPv4, emoji and a user-supplied zero-width character. */
    static final String[] BREAK_URLS = {
        ActualCleaningHostTest.CLEAN,
        "https://" + "verylonglabelwithoutanydelimiter".repeat(4) + ".example.com/p",
        "http://abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrstuvwxyz2345.onion/a-b/c?d=e&f=g",
        "https://example.com/a?&&==#--x=-b&c=-",
        "http://192.168.100.200:8080/path-4041/x_y.z/file.name.html?token=a-b-c-d&utm_source=a_b",
        "https://ex.ample/\uD83D\uDCCE\uD83D\uDCCE\uD83D\uDCCE-\u00E9-\u00E9/\u0434\u043E\u043C-\u0442\u0435\u0441\u0442?\u043A=\u0437",
        "https://ex.com/a\u200Bb-c?q=1\u200B&r=2",
        "https://example.com/" + "-".repeat(6) + "abc" + "/".repeat(4) + "def",
        "https://example.com/a b?c=d e-f",
    };

    /** N-4/B7: over many widths and structures no line starts with a delimiter, none overflows, and a word is split only when a single word is wider than the line. */
    @Test public void urlBreakRulesHoldAtEveryWidthAndStructure() {
        final Application application = ApplicationProvider.getApplicationContext();
        int sweeps = 0, lines = 0, unavoidable = 0;
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var view = (TextView) activity.findViewById(R.id.original_view);
                for (String url : BREAK_URLS) for (int width = 200; width <= 1100; width += 7) {
                    view.setText(url);
                    measureAt(view, width);
                    final var layout = view.getLayout();
                    final int available = width - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
                    final String where = skin + " w" + width + " " + url;
                    assertEquals(where, url, view.getText().toString());
                    sweeps++;
                    for (int line = 0; line < layout.getLineCount(); line++) {
                        lines++;
                        assertTrue(where + ": line " + line + " overflows (" + layout.getLineMax(line) + " > " + available + ")", layout.getLineMax(line) <= available + 1);
                        final int start = layout.getLineStart(line);
                        if (line == 0 || start >= url.length()) continue;
                        final char first = url.charAt(start);
                        assertTrue(where + ": line " + line + " starts with the delimiter '" + first + "'", UrlBreaks.LINE_START_PROHIBITED.indexOf(first) < 0);
                        assertFalse(where + ": line " + line + " starts inside a surrogate pair", Character.isLowSurrogate(first));
                        final char last = url.charAt(start - 1);
                        if (Character.isLetterOrDigit(last) && Character.isLetterOrDigit(first)) {
                            int from = start - 1, to = start;
                            while (from > 0 && Character.isLetterOrDigit(url.charAt(from - 1))) from--;
                            while (to < url.length() && Character.isLetterOrDigit(url.charAt(to))) to++;
                            // the delimiters after the word may not start a line, so the word counts together with them
                            while (to < url.length() && UrlBreaks.LINE_START_PROHIBITED.indexOf(url.charAt(to)) >= 0) to++;
                            assertTrue(where + ": line " + line + " splits a word that fits the line with its delimiter", view.getPaint().measureText(url, from, to) > available);
                            unavoidable++;
                        }
                        final int scheme = url.indexOf("://");
                        if (scheme >= 0 && start < scheme + 3) fail(where + ": breaks inside the scheme or its slashes");
                    }
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("URLBREAKS sweeps=" + sweeps + " lines=" + lines + " wordsWiderThanLine=" + unavoidable);
        assertTrue(sweeps > 500);
    }

    /** N-4: strike-through of removed parameters still draws through the units that replace their characters. */
    @Test public void strikeThroughStillCoversRemovedParametersInsideTheUnits() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                activity.findViewById(R.id.original_toggle);
                final var view = (TextView) activity.findViewById(R.id.original_view);
                measureAt(view, 520);
                final var spanned = (Spanned) view.getText();
                final var strikes = spanned.getSpans(0, spanned.length(), android.text.style.StrikethroughSpan.class);
                assertTrue(skin + ": removed parameters are struck", strikes.length >= 3);
                final var bitmap = android.graphics.Bitmap.createBitmap(520, view.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                final var plain = android.graphics.Bitmap.createBitmap(520, view.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                view.draw(new android.graphics.Canvas(bitmap));
                for (var strike : strikes) ((android.text.Spannable) spanned).removeSpan(strike);
                view.draw(new android.graphics.Canvas(plain));
                int different = 0;
                for (int x = 0; x < 520; x++) for (int y = 0; y < bitmap.getHeight(); y++) if (bitmap.getPixel(x, y) != plain.getPixel(x, y)) different++;
                assertTrue(skin + ": the strike lines are drawn (" + different + " pixels differ)", different > 200);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void zorroTabletDockHasLabelsAndSavesTheExactOutput() {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 3, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
        try {
            final PurlActivity activity = controller.get();
            final ViewGroup dock = activity.findViewById(R.id.clean_dock_grid);
            assertEquals(3, dock.getChildCount());
            final int[] actions = {R.id.action_copy, R.id.action_share, R.id.action_save};
            final int[] labels = {R.string.design_copy, R.string.share_url, R.string.design_save};
            for (int index = 0; index < actions.length; index++) {
                final ViewGroup action = activity.findViewById(actions[index]);
                assertSame(action, dock.getChildAt(index));
                final String label = activity.getString(labels[index]);
                assertEquals(label, ((TextView) action.getChildAt(1)).getText().toString());
                assertEquals(label, action.getContentDescription());
            }
            final View save = activity.findViewById(R.id.action_save);
            final String expected = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
            assertTrue(save.performClick());
            final Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
            assertEquals(AddressBookDetailActivity.class.getName(), intent.getComponent().getClassName());
            assertEquals(expected, intent.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
            final var label = (TextView) activity.findViewById(R.id.action_preview);
            assertEquals(activity.getString(R.string.clean_route_web), label.getText().toString());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void largeTextResultActionsKeepWholeWordsAndFitCompleteTargets() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String[] c : new String[][]{{"ru", "1"}, {"cs", "2"}, {"es", "1"}, {"en", "2"}, {"ru", "2"}, {"cs", "1"}}) {
            final int profile = Integer.parseInt(c[1]);
            ActualCleaningHostTest.select(application, c[0], profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, profile);
                ActualCleaningHostTest.layoutContent(content, profile);   // the stacking decision is made from the first real layout
                final String cell = c[0] + " profile " + profile;
                final var group = activity.<ViewGroup>findViewById(R.id.cleaning_primary_actions_flow);
                final int[] ids = {R.id.action_share, R.id.action_copy, R.id.action_save};
                final int[] captions = {R.string.share_url, R.string.design_copy, R.string.design_save};
                final Rect limits = new Rect(group.getPaddingLeft(), group.getPaddingTop(),
                        group.getWidth() - group.getPaddingRight(), group.getHeight() - group.getPaddingBottom());
                final int min = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                assertEquals(cell, ids.length, group.getChildCount());
                Rect previous = null;
                for (int index = 0; index < ids.length; index++) {
                    final TextView button = activity.findViewById(ids[index]);
                    assertSame(cell, button, group.getChildAt(index));
                    assertTrue(cell, button.isShown() && button.isEnabled());
                    final String caption = activity.getString(captions[index]);
                    assertEquals(cell, caption, button.getText().toString());
                    ActualCleaningHostTest.assertNoMidWordBreak(cell, caption, button);
                    final Layout layout = button.getLayout();
                    assertNotNull(cell, layout);
                    for (int line = 0; line < layout.getLineCount(); line++) {
                        assertEquals(cell, 0, layout.getEllipsisCount(line));
                        assertTrue(cell, layout.getLineMax(line) <= layout.getWidth() + 1);
                    }
                    assertEquals(cell, caption.length(), layout.getLineEnd(layout.getLineCount() - 1));
                    assertTrue(cell, layout.getHeight() <= button.getHeight()
                            - button.getCompoundPaddingTop() - button.getCompoundPaddingBottom());
                    final Rect target = new Rect(button.getLeft(), button.getTop(), button.getRight(), button.getBottom());
                    assertTrue(cell + " full 48 dp target", target.width() >= min && target.height() >= min && limits.contains(target));
                    if (previous != null && target.top == previous.top) {
                        assertTrue(cell + " row order", target.left >= previous.right);
                        assertEquals(cell + " equal row heights", previous.height(), target.height());
                        assertTrue(cell + " equal row widths", Math.abs(previous.width() - target.width()) <= 1);
                    } else {
                        if (previous != null) assertTrue(cell + " row separation", target.top >= previous.bottom);
                        assertEquals(cell + " row starts at the group edge", limits.left, target.left);
                    }
                    previous = target;
                }
                final EditText link = activity.findViewById(R.id.base_url);
                final int[] linkPosition = new int[2];
                final int[] actionPosition = new int[2];
                link.getLocationInWindow(linkPosition);
                group.getLocationInWindow(actionPosition);
                assertTrue(cell + " result commands follow the cleaned link", actionPosition[1] >= linkPosition[1] + link.getHeight());
                if (profile == 2) {
                    final Rect visible = new Rect();
                    assertTrue(cell + " first two lines visible on the short screen",
                            link.getGlobalVisibleRect(visible) && visible.height() >= 2 * link.getLineHeight());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The entry state is part of the saved draft: a retained or restored Activity keeps its field and mode. */
    @Test public void entryModeRoundTripsThroughSavedState() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, null, null);
            try {
                ((EditText) controller.get().findViewById(R.id.original_url)).setText("https://example.invalid/a?x=1");
                final var bundle = new Bundle();
                controller.saveInstanceState(bundle);
                assertTrue(skin.toString(), bundle.getBoolean("cleaning.entry"));
                controller.recreate();
                assertTrue(skin + ": still in entry after recreation", controller.get().findViewById(R.id.clean_entry_panel).isShown());
                assertEquals(skin.toString(), "https://example.invalid/a?x=1", ((EditText) controller.get().findViewById(R.id.original_url)).getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
