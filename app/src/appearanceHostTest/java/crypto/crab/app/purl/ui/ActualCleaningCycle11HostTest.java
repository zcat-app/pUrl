package crypto.crab.app.purl.ui;

import android.app.Application;
import android.widget.TextView;
import crypto.crab.app.purl.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Cycle 11 regressions. F1-b at ordinary lengths: {@link UrlBreaks#fractionOf} (asked on every selection entry and focusing tap) found the touched character's pixels by asking the
 * view about all 160 pixels of a window; it now walks out from the pointer where the line maps pixels to offsets in order. The answer must be exactly the whole-window answer.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle11HostTest {
    /** The previous implementation, verbatim: every pixel of the window around the pointer. */
    static float wholeWindow(TextView view, int offset, float x, float y) {
        int first = -1, last = -1;
        for (int probe = Math.max(0, (int) x - 80); probe < Math.min(view.getWidth(), (int) x + 80); probe++)
            if (view.getOffsetForPosition(probe, y) == offset) { if (first < 0) first = probe; last = probe; }
        if (first < 0 || x < first || x > last + 1) return 0.25f;
        return Math.min(0.95f, Math.max(0.05f, (x - first) / (last + 1 - first)));
    }

    static final String[] TEXTS = {
            "https://www.example.com/products/item-12345?utm_source=newsletter&utm_medium=email&utm_campaign=spring_sale&fbclid=IwAR0abc123def456&ref=home#top",
            "https://example.com/" + "a/".repeat(120),
            "https://example.com/" + "segment_name.part-".repeat(12),
            "https://exámple.com/café/não?q=résumé&x=é́́",            // combining marks
            "https://example.com/😀👍🏽/🇨🇿?e=😀&f=1",  // emoji, modifiers, flags
            "https://例え.テスト/パス/路径?名=値&键=值",          // CJK
            "https://example.com/שלום/path?q=עברית&x=1",               // Hebrew: bidirectional, the whole window is kept
            "https://example.com/مرحبا/abc?q=١٢٣",                           // Arabic and Arabic digits
            "name = value with spaces and a-very_long.token/that/wraps?and=more&things=here plus words",
    };

    private static int[] check(String what, TextView v, int[] tally) {
        final var layout = v.getLayout();
        assertNotNull(what + ": laid out", layout);
        final int lines = Math.min(layout.getLineCount(), 2);       // bounded: the whole-window reference costs 160 queries per case
        for (int line = 0; line < lines; line++)
            for (int offset = layout.getLineStart(line); offset < layout.getLineEnd(line); offset++)
                for (final float fraction : new float[]{0.1f, 0.9f}) {
                    final float[] at = UrlBreaks.pointForOffset(v, offset, fraction);
                    if (at[0] < 0 || at[0] >= v.getWidth()) continue;
                    final int hit = v.getOffsetForPosition(at[0], at[1]);
                    for (final int asked : hit == offset ? new int[]{hit} : new int[]{hit, offset}) {
                        final float expected = wholeWindow(v, asked, at[0], at[1]), actual = UrlBreaks.fractionOf(v, asked, at[0], at[1]);
                        if (expected != actual) {
                            final var map = new StringBuilder();
                            for (int p = Math.max(0, (int) at[0] - 80); p < Math.min(v.getWidth(), (int) at[0] + 80); p++) map.append(p).append(':').append(v.getOffsetForPosition(p, at[1])).append(' ');
                            fail(what + " line " + line + " offset " + asked + " x=" + at[0] + " expected " + expected + " actual " + actual + " map " + map);
                        }
                        tally[0]++;
                        if (expected != 0.25f) tally[1]++;
                    }
                }
        return tally;
    }

    /** The platform's answer for a point right of a line's end, on ordinary wrapping: the line's end on the last line, the boundary before it on a wrapped line. */
    private static int pastTheEnd(TextView v, int line) {
        final var layout = v.getLayout();
        final int end = layout.getLineEnd(line);
        return line < layout.getLineCount() - 1 ? UrlBreaks.step(v.getText(), end, -1) : end;
    }

    /**
     * A point in the empty space right of a design line (cycle 11: the layout answered the START of the line's last unit there, e.g. offset 38 of "item-12345?" whose line ends at
     * 44). The rule is first established on platform TextViews with ordinary wrapping (the same texts), then required of every design line in both tables.
     */
    @Test public void aPointPastADesignLineIsItsEndAsOnAnOrdinaryLine() {
        int checked = 0;
        for (final String text : TEXTS) {
            if (java.text.Bidi.requiresBidi(text.toCharArray(), 0, text.length())) continue;
            final TextView oracle = ActualCleaningCycle7SelectionHostTest.attached(ActualCleaningCycle9SelectionHostTest.plainSelectable(text));
            for (int line = 0; line < oracle.getLayout().getLineCount(); line++) {
                final float y = (oracle.getLayout().getLineTop(line) + oracle.getLayout().getLineBottom(line)) / 2f + oracle.getTotalPaddingTop();
                if (oracle.getLayout().getLineRight(line) + oracle.getTotalPaddingLeft() >= oracle.getWidth() - oracle.getTotalPaddingRight() - 2) continue;
                assertEquals("platform rule, " + text + " line " + line, pastTheEnd(oracle, line), oracle.getOffsetForPosition(oracle.getWidth() - oracle.getTotalPaddingRight() - 1, y));
            }
            for (final boolean extended : new boolean[]{true, false}) {
                final UrlTextView v = ActualCleaningCycle8GestureHostTest.readOnly(text);
                v.setExtendedBreaks(extended);
                ActualCleaningCycle7HostTest.measure(v, ActualCleaningCycle9SelectionHostTest.W);
                final var layout = v.getLayout();
                for (int line = 0; line < layout.getLineCount(); line++) {
                    final float y = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f + v.getTotalPaddingTop();
                    final float x = layout.getLineRight(line) + v.getTotalPaddingLeft() + 2;
                    if (x >= v.getWidth() - v.getTotalPaddingRight() - 1) continue;      // a full line: no space past its end
                    assertEquals((extended ? "zorro " : "clear ") + text + " line " + line, pastTheEnd(v, line), v.getOffsetForPosition(x, y));
                    assertEquals("the far edge too", pastTheEnd(v, line), v.getOffsetForPosition(v.getWidth() - 1, y));
                    checked++;
                }
            }
        }
        System.out.println("PAST-END design lines checked=" + checked);
        assertTrue(checked > 10);
    }

    // ------------------------------------------------------------------------------------------------ R-E1: Zorro's wide already-clean link (E clean_clean tablet)
    private static boolean carries(android.content.Intent intent, String url) {
        if (intent == null) return false;
        if (intent.getExtras() != null) for (final String key : intent.getExtras().keySet()) {
            final Object value = intent.getExtras().get(key);
            if (url.equals(String.valueOf(value)) || value instanceof android.content.Intent inner && carries(inner, url)) return true;
        }
        return url.equals(intent.getDataString());
    }

    /**
     * Wide panes (100% and 200%, en and ru, light and dark): an already clean link shows E's round dock (Copy, Share, Save, Open) instead of the parameter state's route panel and
     * labelled bar; every round command reaches the same owner as before (clipboard, address book, the per-visit route sheet and then the viewer, share); the Original stays open
     * below the result; an edit that brings a parameter back restores the route panel and bar. Images are written for inspection.
     */
    @Test public void zorroWideAlreadyCleanUsesTheRoundDockWithEveryCommand() throws Exception {
        final Application application = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        final java.io.File output = ActualCleaningHostTest.output();
        for (final int profile : new int[]{3, 4}) for (final String locale : new String[]{"en", "ru"})
            for (final var mode : crypto.crab.app.purl.utils.Appearance.Mode.values()) {
                ActualCleaningHostTest.select(application, locale, profile, crypto.crab.app.purl.utils.Appearance.Skin.ZORRO, mode);
                final String cell = "zorro-" + mode.name().toLowerCase() + "-" + locale + "-" + profile + "-c11-noparams";
                final var controller = org.robolectric.Robolectric.buildActivity(PurlActivity.class, new android.content.Intent(application, PurlActivity.class)
                        .putExtra(crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.NO_PARAMS)).setup();
                try {
                    final PurlActivity activity = controller.get();
                    final android.view.View content = activity.findViewById(android.R.id.content);
                    ActualCleaningHostTest.layoutContent(content, profile);
                    final int[] round = {R.id.action_copy_round, R.id.action_share_round, R.id.action_save_round, R.id.action_preview_round};
                    assertTrue(cell + ": the round dock is shown", activity.findViewById(R.id.clean_dock_round).isShown());
                    assertEquals(cell + ": no route panel", android.view.View.GONE, activity.findViewById(R.id.route_inline).getVisibility());
                    for (final int id : new int[]{R.id.action_copy, R.id.action_share, R.id.action_preview})
                        assertEquals(cell + ": the bar's command is replaced by the round one", android.view.View.GONE, activity.findViewById(id).getVisibility());
                    final float density = activity.getResources().getDisplayMetrics().density;
                    int left = -1;
                    for (final int id : round) {
                        final var item = (android.view.ViewGroup) activity.findViewById(id);
                        assertTrue(cell + ": shown " + id, item.isShown());
                        assertTrue(cell + ": a 48dp target", item.getHeight() >= Math.round(48 * density) - 1 && item.getWidth() >= Math.round(48 * density) - 1);
                        assertTrue(cell + ": named", item.getContentDescription() != null && item.getContentDescription().length() > 0);
                        final var label = (TextView) item.getChildAt(1);
                        assertTrue(cell + ": label shown", label.isShown());
                        assertEquals(cell + ": the label is not ellipsized", 0, label.getLayout().getEllipsisCount(label.getLayout().getLineCount() - 1));
                        final int[] at = new int[2];
                        item.getLocationOnScreen(at);
                        assertTrue(cell + ": in order, one row", at[0] > left);
                        left = at[0];
                    }
                    assertEquals(cell + ": Save", activity.getString(R.string.design_save), ((TextView) ((android.view.ViewGroup) activity.findViewById(R.id.action_save_round)).getChildAt(1)).getText().toString());
                    assertEquals(cell + ": Open names the route", activity.getString(R.string.design_open_via_direct), String.valueOf(activity.findViewById(R.id.action_preview_round).getContentDescription()));
                    assertEquals(cell + ": and shows it", activity.getString(R.string.design_open_via_direct), ((TextView) activity.findViewById(R.id.action_preview_round_label)).getText().toString());
                    assertTrue(cell + ": the Original stays", activity.findViewById(R.id.original_view).isShown());
                    assertTrue(cell + ": and can be edited", activity.findViewById(R.id.original_edit).isShown());
                    ActualCleaningHostTest.capture(activity, content, profile, new java.io.File(output, cell + ".png"));
                    if (profile != 3 || mode != crypto.crab.app.purl.utils.Appearance.Mode.LIGHT) continue;

                    final String url = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                    final var shadow = org.robolectric.Shadows.shadowOf(activity);
                    while (shadow.getNextStartedActivity() != null) { }      // the started-activity queue is shared by the cells (the previous cell's Share)
                    assertTrue(activity.findViewById(R.id.action_copy_round).performClick());
                    final var clipboard = (android.content.ClipboardManager) activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    assertEquals(cell + ": Copy", url, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                    assertTrue(activity.findViewById(R.id.action_save_round).performClick());
                    final var save = shadow.getNextStartedActivity();
                    assertEquals(cell + ": Save opens the address book", crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.class.getName(), save.getComponent().getClassName());
                    assertEquals(url, save.getStringExtra(crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity.EDIT_URL_DETAIL));
                    assertTrue(activity.findViewById(R.id.action_preview_round).performClick());
                    final var sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                    assertNotNull(cell + ": Open asks for the route in the sheet", sheet);
                    assertTrue(sheet.isShowing());
                    assertNull(cell + ": nothing opened before the confirmation", shadow.getNextStartedActivity());
                    sheet.findViewById(R.id.route_choice_tor).performClick();
                    sheet.findViewById(R.id.route_sheet_confirm).performClick();
                    final var visit = shadow.getNextStartedActivity();
                    assertTrue(cell + ": the confirmed visit carries the link", carries(visit, url));
                    assertEquals(cell + ": the dock names the chosen route", activity.getString(R.string.design_open_via_tor), String.valueOf(activity.findViewById(R.id.action_preview_round).getContentDescription()));
                    assertFalse("the visit route is not the global preference", crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(application));

                    // an edit that adds a parameter: the parameter state returns, with its route panel and bar
                    final var field = (android.widget.EditText) activity.findViewById(R.id.base_url);
                    field.requestFocus();
                    field.setText(ActualCleaningHostTest.NO_PARAMS + "?utm_source=x");
                    field.clearFocus();
                    org.robolectric.shadows.ShadowLooper.idleMainLooper();
                    ActualCleaningHostTest.layoutContent(content, profile);
                    if (activity.findViewById(R.id.cleaning_scroll).getVisibility() == android.view.View.VISIBLE) {
                        assertEquals(cell + ": the route panel returns", android.view.View.VISIBLE, activity.findViewById(R.id.route_inline).getVisibility());
                        assertEquals(cell + ": the round dock gives way", android.view.View.GONE, activity.findViewById(R.id.clean_dock_round).getVisibility());
                        assertTrue(cell + ": the bar returns", activity.findViewById(R.id.action_preview).isShown());
                        ActualCleaningHostTest.capture(activity, content, profile, new java.io.File(output, cell + "-after-edit.png"));
                    } else fail(cell + ": the edit did not bring the parameters pane back");

                    assertTrue(activity.findViewById(R.id.action_share).performClick());
                } finally { controller.pause().stop().destroy(); }
            }
    }

    @Test public void fractionOfIsExactlyTheWholeWindowAnswer() {
        final int[] tally = new int[2];
        for (final String text : TEXTS) {
            final String what = text.substring(0, Math.min(40, text.length()));
            final UrlTextView zorro = ActualCleaningCycle8GestureHostTest.readOnly(text);       // Zorro's table, design wrapping
            assertTrue(what + ": shaped", UrlBreaks.isShaped(zorro.getText()));
            check(what + " zorro design", zorro, tally);
            final UrlTextView clear = ActualCleaningCycle8GestureHostTest.readOnly(text);
            clear.setExtendedBreaks(false);
            ActualCleaningCycle7HostTest.measure(clear, ActualCleaningCycle9SelectionHostTest.W);
            check(what + " clear design", clear, tally);
            assertTrue(UrlBreaks.setPlainDisplay(clear, true));
            check(what + " ordinary wrapping", clear, tally);
            final UrlEditText field = ActualCleaningCycle8GestureHostTest.field(text, ActualCleaningCycle9SelectionHostTest.W);
            check(what + " unfocused field", field, tally);
            field.requestFocus();
            ActualCleaningCycle7HostTest.measure(field, ActualCleaningCycle9SelectionHostTest.W);
            assertFalse(what + ": the focused field is plain", UrlBreaks.isShaped(field.getText()));
            check(what + " focused field", field, tally);
        }
        System.out.println("FRACTION cases=" + tally[0] + " insideACharacter=" + tally[1]);
        assertTrue("enough cases measured inside characters", tally[1] > 400);
    }
}
