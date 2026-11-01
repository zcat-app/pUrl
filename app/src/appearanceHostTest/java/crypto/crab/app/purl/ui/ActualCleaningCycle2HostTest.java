package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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

    /** B2: the empty-output error is skin specific and goes away once the output exists again. */
    @Test public void emptyOutputErrorIsSkinSpecificAndClearsWhenTheOutputReturns() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var output = (EditText) activity.findViewById(R.id.base_url);
                output.setText("");
                activity.findViewById(R.id.action_save).performClick();
                assertNull(skin + ": nothing is started", Shadows.shadowOf(activity).getNextStartedActivity());
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_error_text).isShown());
                if (skin == Appearance.Skin.ZORRO) {
                    assertTrue("stop mascot + Error bubble", activity.findViewById(R.id.cleaning_error_group).isShown());
                    assertEquals(activity.getString(R.string.design_error_title), ((TextView) ((ViewGroup) ((ViewGroup) ((ViewGroup) activity.findViewById(R.id.cleaning_error_group)).getChildAt(1)).getChildAt(0)).getChildAt(1)).getText().toString());
                } else {
                    assertTrue("error icon on the field", activity.findViewById(R.id.cleaning_error_icon).isShown());
                    assertTrue("error stroke state on the field", output.isActivated());
                }
                assertEquals(skin + ": the parameter rows are not replaced by the error", 5, CleaningTestRows.childCountAfterTraversal(activity));
                output.setText("https://example.invalid/");
                assertFalse(skin + ": the error clears with a valid output", activity.findViewById(R.id.cleaning_error_text).isShown());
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
                assertEquals(skin + ": Zorro keeps its head for the Original toggle, Clear has none", skin == Appearance.Skin.ZORRO, activity.findViewById(R.id.cleaning_head).isShown());
                if (skin == Appearance.Skin.ZORRO) {
                    assertEquals(activity.getString(R.string.design_nothing_to_remove), ((TextView) activity.findViewById(R.id.cleaning_counts)).getText().toString());
                    assertFalse(activity.findViewById(R.id.cleaning_heading_row).isShown());
                } else {
                    assertFalse("0 kept / 0 dropped pills are hidden", activity.findViewById(R.id.cleaning_kept_count).isShown() || activity.findViewById(R.id.cleaning_dropped_count).isShown());
                    assertFalse("empty rows card is hidden", activity.findViewById(R.id.cleaning_rows_card).isShown());
                }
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

    /** B6: every explain target names its occurrence; Zorro's whole row explains and its Keep/Drop button still toggles. */
    @Test public void explainTargetsIdentifyTheOccurrenceAndTheRowDoesNotStealKeepDrop() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                final var names = new java.util.HashSet<String>();
                for (int i = 0; i < 5; i++) {
                    CleaningTestRows.prepare(activity, i); // explicit setup before passive label observations
                    final String name = String.valueOf(CleaningTestRows.existing(activity, i).findViewById(R.id.parameter_why).getContentDescription());
                    assertTrue(skin + " " + name, name.contains((i + 1) + " ") && name.contains(" 5"));
                    names.add(name);
                }
                assertEquals(skin + ": five distinct names", 5, names.size());
                assertTrue(skin.toString(), String.valueOf(CleaningTestRows.existing(activity, 3).findViewById(R.id.parameter_why).getContentDescription()).contains(activity.getString(R.string.cleaning_fragment)));
                assertTrue(skin.toString(), String.valueOf(CleaningTestRows.existing(activity, 3).findViewById(R.id.parameter_why).getContentDescription()).contains("dop_ab_variant"));
                if (skin == Appearance.Skin.ZORRO) {
                    final View row = CleaningTestRows.existing(activity, 1).findViewById(R.id.cleaning_parameter_row);
                    assertTrue("whole row is a keyboard target", row.isClickable() && row.isFocusable());
                    assertNull("the row keeps its contents for accessibility instead of replacing them with one label", row.getContentDescription());
                    final var node = row.createAccessibilityNodeInfo();
                    assertTrue(node.isClickable() && node.isFocusable());
                    CharSequence actionLabel = null;
                    for (var action : node.getActionList()) if (action.getId() == AccessibilityNodeInfo.ACTION_CLICK) actionLabel = action.getLabel();
                    assertEquals(CleaningTestRows.existing(activity, 1).findViewById(R.id.parameter_why).getContentDescription(), actionLabel);
                    final String before = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                    CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_name_add).performClick();
                    assertNull("Keep/Drop does not open the sheet", ShadowDialog.getLatestDialog());
                    assertNotEquals("Keep/Drop still changes the output", before, ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                    row.performClick();
                    assertNotNull("the row opens the explanation", ShadowDialog.getLatestDialog());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** B12: "What this site keeps" comes from the real rule for the URL's actual host and the session's choices. */
    @Test public void whatThisSiteKeepsIsDerivedFromTheActualHostRuleAndChoices() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            select(application, skin);
            for (String[] c : new String[][]{{ActualCleaningHostTest.CLEAN, "www.novinky.cz", "Nothing by rule"}, {ActualCleaningHostTest.RULE, "www.youtube.com", "“v”"}}) {
                final var controller = launch(application, ViewUtils.URL_TO_PROCESS, c[0]);
                try {
                    final PurlActivity activity = controller.get();
                    CleaningTestRows.reveal(activity, 1).findViewById(R.id.parameter_why).performClick();
                    final var dialog = ShadowDialog.getLatestDialog();
                    final String keeps = String.valueOf(((TextView) dialog.findViewById(R.id.explain_keeps)).getText());
                    assertTrue(skin + " " + keeps, keeps.contains(c[1]) && keeps.contains(c[2]));
                    assertFalse("no chosen sentence before a manual Keep", keeps.contains("You chose"));
                    final View keep = skin == Appearance.Skin.ZORRO ? dialog.findViewById(R.id.explain_keep) : dialog.findViewById(R.id.explain_toggle);
                    keep.performClick();
                    final String after = String.valueOf(((TextView) dialog.findViewById(R.id.explain_keeps)).getText());
                    assertTrue(skin + " " + after, after.contains("You chose to keep"));
                } finally { controller.pause().stop().destroy(); }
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

    /** B9: Zorro tablet has the labelled bar and Save to address book in the route panel, both reaching the original command owners. */
    @Test public void zorroTabletBarIsLabelledAndSaveLivesInTheRoutePanel() {
        final Application application = ApplicationProvider.getApplicationContext();
        ActualCleaningHostTest.select(application, "en", 3, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
        try {
            final PurlActivity activity = controller.get();
            assertTrue(activity.findViewById(R.id.action_copy) instanceof com.google.android.material.button.MaterialButton);
            assertEquals(activity.getString(R.string.design_copy), ((TextView) activity.findViewById(R.id.action_copy)).getText().toString());
            assertEquals(activity.getString(R.string.share_url), ((TextView) activity.findViewById(R.id.action_share)).getText().toString());
            final View save = activity.findViewById(R.id.action_save);
            assertEquals(activity.getString(R.string.design_save_address_book), ((TextView) save).getText().toString());
            assertSame("Save lives in the route panel", activity.findViewById(R.id.route_inline), save.getParent());
            assertNull("no duplicate legacy dock grid", activity.findViewById(R.id.clean_dock_grid));
            final String expected = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
            save.performClick();
            final Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
            assertEquals(AddressBookDetailActivity.class.getName(), intent.getComponent().getClassName());
            assertEquals(expected, intent.getStringExtra(AddressBookDetailActivity.EDIT_URL_DETAIL));
            final var label = (TextView) activity.findViewById(R.id.action_preview);
            assertTrue("Open names its route", label.getText().length() > 0);
        } finally { controller.pause().stop().destroy(); }
    }

    /** B5: at 200% Copy and Save never split a word, and the two targets are equal. */
    @Test public void largeTextCopyAndSaveKeepWholeWordsAndEqualTargets() throws Exception {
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
                for (int id : new int[]{R.id.action_copy, R.id.action_save}) {
                    final var button = (com.google.android.material.button.MaterialButton) activity.findViewById(id);
                    ActualCleaningHostTest.assertNoMidWordBreak(c[0] + c[1], button.getText().toString(), button);
                    final Layout layout = button.getLayout();
                    for (int line = 0; line < layout.getLineCount(); line++) assertEquals(0, layout.getEllipsisCount(line));
                    assertTrue(c[0] + c[1] + " " + button.getText() + " target is at least 48dp", button.getHeight() >= Math.round(48 * button.getResources().getDisplayMetrics().density) - 1);
                }
                final View copy = activity.findViewById(R.id.action_copy), save = activity.findViewById(R.id.action_save);
                if (profile == 1) {   // pinned arrangement (tall phone): the pair is one equal target pair, side by side or stacked
                    assertEquals(c[0] + c[1] + ": equal widths", copy.getWidth(), save.getWidth());
                    assertEquals(c[0] + c[1] + ": equal heights", copy.getHeight(), save.getHeight());
                } else {   // compact 320x480: the commands stay in the card flow below the visible cleaned link
                    assertTrue(c[0] + c[1] + ": not pinned on a short screen", copy.getParent() instanceof androidx.constraintlayout.widget.ConstraintLayout);
                    final var visible = new android.graphics.Rect();
                    final View link = activity.findViewById(R.id.base_url);
                    assertTrue(c[0] + c[1] + ": the first two lines of the cleaned link are on screen without scrolling", link.getGlobalVisibleRect(visible) && visible.height() >= 2 * ((EditText) link).getLineHeight());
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
