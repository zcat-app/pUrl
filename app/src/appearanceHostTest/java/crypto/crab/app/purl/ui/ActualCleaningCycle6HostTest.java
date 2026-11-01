package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.Selection;
import android.view.MotionEvent;
import android.os.SystemClock;
import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.EditText;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import android.text.Spanned;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** Cycle-6 regressions for the URL-cleaning editor: dense-link layout cost (R-1), Open labels (E-2), stacking (N-2). Host evidence only. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle6HostTest {
    private static final int WIDTH = 700;

    static String dense(int length) { return ("https://example.com/" + "a/".repeat(length / 2 + 1)).substring(0, length); }
    static String typical(int length) { return ("https://example.com/" + "segment_name.part-".repeat(length / 18 + 1)).substring(0, length); }

    /** One end-to-end measurement: build/shape, measure, layout and draw of the visible viewport; {shapeAndLayoutMs, drawMs, lines, spans}. */
    static long[] cost(String text, boolean shaped) {
        final Application application = ApplicationProvider.getApplicationContext();
        final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
        final TextView view = shaped ? new UrlTextView(ctx) : new TextView(ctx);
        view.setLayoutParams(new ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.setTextSize(17);
        view.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        view.setHyphenationFrequency(android.graphics.text.LineBreaker.HYPHENATION_FREQUENCY_NONE);
        if (shaped) ((UrlTextView) view).setExtendedBreaks(true);
        final long start = System.nanoTime();
        if (shaped) view.setText(UrlBreaks.shaped(text, view.getPaint(), WIDTH, true, true), TextView.BufferType.SPANNABLE); else view.setText(text);
        view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, WIDTH, view.getMeasuredHeight());
        final long layoutMs = (System.nanoTime() - start) / 1_000_000;
        final var bitmap = Bitmap.createBitmap(WIDTH, 1600, Bitmap.Config.ARGB_8888);
        final long drawStart = System.nanoTime();
        view.draw(new Canvas(bitmap));
        final long drawMs = (System.nanoTime() - drawStart) / 1_000_000;
        bitmap.recycle();
        final int spans = view.getText() instanceof Spanned s ? s.getSpans(0, text.length(), UrlBreaks.Unit.class).length : 0;
        assertEquals(text, view.getText().toString());
        return new long[]{layoutMs, drawMs, view.getLayout().getLineCount(), spans};
    }

    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final String CLEAN = ActualCleaningHostTest.CLEAN;
    private static final String DELIMITERS = "-./?&#=_";

    // ------------------------------------------------------------------------------------------------ R-1 dense links
    private static UrlTextView laidOut(String text, int width, boolean host) {
        final Application application = ApplicationProvider.getApplicationContext();
        final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
        final var view = new UrlTextView(ctx);
        view.setLayoutParams(new ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.setTextSize(17);
        view.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        view.setHyphenationFrequency(android.graphics.text.LineBreaker.HYPHENATION_FREQUENCY_NONE);
        view.setExtendedBreaks(true);
        view.setUrlText(host);
        view.setText(text);
        remeasure(view, width);
        return view;
    }

    private static void remeasure(TextView view, int width) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, width, view.getMeasuredHeight());
    }

    // (cycle 7: the coalescing tests and cost cases of this region were superseded by ActualCleaningCycle7HostTest: shaped text now keeps one unit per opportunity at every length.)

    // ------------------------------------------------------------------------------------------------ helpers for the sheets and the dock
    private static void layoutDialog(android.app.Dialog dialog, int width, int height, int passes) {
        final View root = dialog.getWindow().getDecorView();
        for (int pass = 0; pass < passes; pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
            root.layout(0, 0, width, root.getMeasuredHeight());
            ShadowLooper.idleMainLooper();
        }
    }

    /** The label shows its whole text between whole words: every line but the last ends at a space, nothing is ellipsized or taller than its view. */
    private static int assertWholeWords(String cell, TextView label, String expected) {
        final Layout layout = label.getLayout();
        assertNotNull(cell, layout);
        assertEquals(cell + ": the whole phrase with its verb is shown", expected, label.getText().toString());
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals(cell + ": line " + line + " not ellipsized", 0, layout.getEllipsisCount(line));
            if (line + 1 < layout.getLineCount()) {
                final int end = layout.getLineEnd(line);
                assertTrue(cell + ": line " + line + " of '" + expected + "' ends between words", Character.isWhitespace(expected.charAt(end - 1)) || Character.isWhitespace(expected.charAt(end)));
            }
            assertTrue(cell + ": line " + line + " fits the label's width", layout.getLineMax(line) <= label.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight() + 1);
        }
        assertEquals(cell + ": every character is laid out", expected.length(), layout.getLineEnd(layout.getLineCount() - 1));
        assertTrue(cell + ": the label is as tall as its text", label.getHeight() >= layout.getHeight());
        return layout.getLineCount();
    }

    // ------------------------------------------------------------------------------------------------ E-2 Open labels keep the verb
    /**
     * Zorro: visible Open labels use the localized verb; accessible names and the pinned route-sheet caption retain route context.
     * Every locale/profile still checks complete words and targets; actions stack when required.
     */
    @Test public void openLabelsKeepShortVerbAndFullAccessibleRouteAtEveryCell() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int dockLabels = 0, iconOnly = 0, wideButtons = 0, sheets = 0, wrapped = 0, stackedConfirm = 0, multiLineConfirm = 0;
        final var multiLineCells = new ArrayList<String>();
        final String onion = ActualCleaningCycle4HostTest.syntheticOnion();
        for (String locale : LOCALES) for (int profile = 0; profile < 6; profile++) for (String route : new String[]{"direct", "tor", "i2p", "onion"}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, route.equals("tor")));
            final String url = route.equals("i2p") ? "http://synthetic.i2p/page?utm_source=a&id=3" : route.equals("onion") ? "http://" + onion + "/page?utm_source=a&id=3" : CLEAN;
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final String cell = "zorro " + locale + " p" + profile + " " + route;
                final String full = activity.getString(route.equals("i2p") ? R.string.design_open_via_i2p : route.equals("direct") ? R.string.design_open_via_direct
                        : R.string.design_open_via_tor);
                final String verb = activity.getString(R.string.appearance_open);
                assertTrue(cell + ": the phrase begins with the verb Open", full.startsWith(verb));
                final View open = activity.findViewById(R.id.action_preview);
                final var dockLabel = activity.findViewById(R.id.action_preview_label);
                if (dockLabel instanceof TextView label && label.isShown()) {
                    final int lines = assertWholeWords(cell + " dock", label, verb);
                    if (lines > 1) wrapped++;
                    assertEquals(cell + ": the dock command's accessible name is the same phrase", full, String.valueOf(open.getContentDescription()));
                    dockLabels++;
                } else if (open instanceof TextView button && button.isShown()) {
                    assertWholeWords(cell + " wide dock button", button, verb);
                    wideButtons++;
                } else if (open != null && open.isShown()) {
                    assertEquals(cell + ": icon-only dock names the whole phrase", full, String.valueOf(open.getContentDescription()));
                    assertEquals(cell + ": and its tooltip", full, String.valueOf(open.getTooltipText()));
                    iconOnly++;
                }
                if (profile < 3 && activity.findViewById(R.id.route_inline) == null && open.performClick()) {
                    final var dialog = ShadowDialog.getLatestDialog();
                    final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                    layoutDialog(dialog, w, h, 3);
                    final var confirm = (TextView) dialog.findViewById(R.id.route_sheet_confirm);
                    final int lines = ActualCleaningCycle7HostTest.assertConfirmShowsRoute(cell + " sheet confirm", dialog, activity, full, route.equals("i2p"), route.equals("direct") ? false : !route.equals("i2p"));
                    final var actions = (LinearLayout) confirm.getParent();
                    assertEquals(cell + ": the confirm button is the primary action, first in the order it is read", 0, actions.indexOfChild(confirm));
                    if (actions.getOrientation() == LinearLayout.VERTICAL) stackedConfirm++;
                    if (lines > 1) { multiLineConfirm++; multiLineCells.add(cell + " (" + lines + " lines, " + (actions.getOrientation() == LinearLayout.VERTICAL ? "stacked" : "side by side") + ")"); }
                    assertWholeWords(cell + " sheet cancel", (TextView) dialog.findViewById(R.id.route_sheet_cancel), activity.getString(android.R.string.cancel));
                    sheets++;
                    dialog.dismiss();
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("OPEN-LABELS dockLabels=" + dockLabels + " iconOnly=" + iconOnly + " wideButtons=" + wideButtons + " sheets=" + sheets + " dockLabelsOnTwoLines=" + wrapped
                + " stackedConfirm=" + stackedConfirm + " confirmOnSeveralLines=" + multiLineConfirm + " " + multiLineCells);
        assertTrue(dockLabels >= 40 && sheets >= 40 && wideButtons >= 16 && iconOnly >= 4);
    }

    /** The confirm label is the whole phrase after every route choice and every re-layout, stacked or not (nothing is shortened for good). The width of an open sheet does not change in the host; resizing is covered by the helper test below. */
    @Test public void sheetConfirmShowsTheWholePhraseAfterEveryRouteChoiceInEveryLocale() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) {
            ActualCleaningHostTest.select(application, locale, 2, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 2, 3);
                assertTrue(activity.findViewById(R.id.action_preview).performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                final var confirm = (TextView) dialog.findViewById(R.id.route_sheet_confirm);
                final var tor = (android.widget.RadioButton) dialog.findViewById(R.id.route_choice_tor);
                final String direct = activity.getString(R.string.design_open_via_direct), viaTor = activity.getString(R.string.design_open_via_tor);
                for (int[] size : new int[][]{{640, 960}, {1600, 1800}, {640, 960}, {1000, 1800}}) {
                    layoutDialog(dialog, size[0], size[1], 3);
                    ActualCleaningCycle7HostTest.assertConfirmShowsRoute(locale + " " + size[0] + " confirm direct", dialog, activity, direct, false, false);
                    tor.performClick();
                    layoutDialog(dialog, size[0], size[1], 3);
                    ActualCleaningCycle7HostTest.assertConfirmShowsRoute(locale + " " + size[0] + " confirm tor", dialog, activity, viaTor, false, true);
                    ((android.widget.RadioButton) dialog.findViewById(R.id.route_choice_direct)).performClick();
                    layoutDialog(dialog, size[0], size[1], 2);
                }
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ N-2 stacking measurement
    private static float longestWord(TextView view) {
        float widest = 0;
        for (final String word : view.getText().toString().trim().split("\\s+")) widest = Math.max(widest, view.getPaint().measureText(word));
        return widest;
    }

    private static float chrome(com.google.android.material.button.MaterialButton button) {
        return button.getPaddingLeft() + button.getPaddingRight() + (button.getIcon() == null ? 0 : button.getIconSize() + button.getIconPadding());
    }

    /**
     * The route sheet's two actions share a row exactly while every word of each stays whole, measured with an icon's room only for a button that HAS an icon;
     * otherwise they stack with the primary (confirm) first. B's buttons carry no icon, E's confirm does; fit, overflow and both skins are covered.
     */
    @Test public void routeSheetActionsStackOnlyWhenAWordWouldSplitAndThePrimaryComesFirst() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int sideBySide = 0, stacked = 0, withIcon = 0, withoutIcon = 0;
        for (var skin : Appearance.Skin.values()) for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 5}) for (boolean tor : new boolean[]{false, true}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.setAppUseTor(application, tor));
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, profile, 3);
                final View trigger = skin == Appearance.Skin.ZORRO ? activity.findViewById(R.id.action_preview) : activity.findViewById(R.id.editor_route);
                if (trigger == null || !trigger.isShown() || !trigger.performClick()) continue;
                final var dialog = ShadowDialog.getLatestDialog();
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                layoutDialog(dialog, w, h, 3);
                final var ok = (com.google.android.material.button.MaterialButton) dialog.findViewById(R.id.route_sheet_confirm);
                final var cancel = (com.google.android.material.button.MaterialButton) dialog.findViewById(R.id.route_sheet_cancel);
                final var row = (LinearLayout) ok.getParent();
                final String cell = skin + " " + locale + " p" + profile + (tor ? " tor" : " direct");
                final boolean vertical = row.getOrientation() == LinearLayout.VERTICAL;
                                if (vertical) {
                    assertEquals(cell + ": confirm is above cancel", 0, row.indexOfChild(ok));
                    assertEquals(cell + ": cancel follows", 1, row.indexOfChild(cancel));
                    assertTrue(cell + ": stacked buttons use the row's whole width", ok.getWidth() >= row.getWidth() - row.getPaddingLeft() - row.getPaddingRight() - 1);
                    stacked++;
                } else {
                    for (final var button : new com.google.android.material.button.MaterialButton[]{ok, cancel})
                        assertTrue(cell + ": side by side, every word of '" + button.getText() + "' stays whole", longestWord(button) <= button.getWidth() - chrome(button) + 0.5f);
                    sideBySide++;
                }
                // independent test of the decision: if both single-line labels fit the row side by side, the row must not be stacked
                final float natural = (float) (Math.ceil(ok.getPaint().measureText(ok.getText().toString())) + chrome(ok) + Math.ceil(cancel.getPaint().measureText(cancel.getText().toString())) + chrome(cancel)
                        + 12 * activity.getResources().getDisplayMetrics().density);
                final int room = row.getWidth() - row.getPaddingLeft() - row.getPaddingRight();
                if (natural <= room) assertFalse(cell + ": both labels fit one row (" + natural + " <= " + room + "), so no stacking", vertical);
                if (ok.getIcon() != null) withIcon++; else withoutIcon++;
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("STACKING sideBySide=" + sideBySide + " stacked=" + stacked + " confirmWithIcon=" + withIcon + " confirmWithoutIcon=" + withoutIcon);
        assertTrue("both outcomes occur", sideBySide >= 8 && stacked >= 4);
        assertTrue("both button kinds are covered", withIcon >= 4 && withoutIcon >= 4);
    }

    /**
     * The stack is not for good. The production helper that decides it ({@code PurlActivity.stackWhenAWordWouldSplit}, called by reflection on a real Activity) is given
     * a row of two real buttons attached to the window: stacked in a narrow window, one row again when the window grows (no flip-flop), stacked again when it narrows, with
     * the primary action first whenever stacked and the original order and margins restored. Both skins' orders, with and without an icon on the primary button.
     * (A bottom sheet does not change width while it is open, so its own rows cannot show a resize; this drives the same code by window width.)
     */
    @Test public void stackedActionsReturnToOneRowWhenTheWindowGrowsAndStackAgain() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int cases = 0;
        for (var skin : Appearance.Skin.values()) for (boolean icon : new boolean[]{false, true}) for (String locale : new String[]{"ru", "es"}) {
            ActualCleaningHostTest.select(application, locale, 2, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final float density = activity.getResources().getDisplayMetrics().density;
                final var ok = new com.google.android.material.button.MaterialButton(activity);
                final var cancel = new com.google.android.material.button.MaterialButton(activity);
                final boolean ru = locale.equals("ru");
                ok.setText(ru ? "Продолжить" : "Reconfirmar ahora"); cancel.setText(ru ? "Закрыть" : "Cancelación");
                if (icon) ok.setIconResource(R.drawable.e_ic_tor);
                final var row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                final var first = new LinearLayout.LayoutParams(-2, -2);
                final var second = new LinearLayout.LayoutParams(-2, -2);
                second.setMarginStart(Math.round(8 * density));
                if (skin == Appearance.Skin.ZORRO) { row.addView(ok, first); row.addView(cancel, second); }       // E: the primary first
                else { row.addView(cancel, first); row.addView(ok, second); }                                  // B: the primary last
                final var host = new android.widget.FrameLayout(activity);
                host.addView(row, new android.widget.FrameLayout.LayoutParams(-1, -2));
                activity.addContentView(host, new android.widget.FrameLayout.LayoutParams(640, -2));
                final var method = PurlActivity.class.getDeclaredMethod("stackWhenAWordWouldSplit", LinearLayout.class, float.class, com.google.android.material.button.MaterialButton[].class);
                method.setAccessible(true);
                method.invoke(activity, row, density, new com.google.android.material.button.MaterialButton[]{ok, cancel});
                final String cell = skin + " " + locale + (icon ? " icon" : " no icon");
                int[] widths = {640, 2400, 2400, 640, 640, 2400};
                int[] expected = {LinearLayout.VERTICAL, LinearLayout.HORIZONTAL, LinearLayout.HORIZONTAL, LinearLayout.VERTICAL, LinearLayout.VERTICAL, LinearLayout.HORIZONTAL};
                for (int step = 0; step < widths.length; step++) {
                    for (int pass = 0; pass < 3; pass++) {
                        host.getLayoutParams().width = widths[step];
                        host.measure(View.MeasureSpec.makeMeasureSpec(widths[step], View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                        host.layout(0, 0, widths[step], host.getMeasuredHeight());
                        ShadowLooper.idleMainLooper();
                    }
                    final String at = cell + " step " + step + " width " + widths[step];
                    assertEquals(at + ": orientation", expected[step], row.getOrientation());
                    assertEquals(at + ": both actions present", 2, row.getChildCount());
                    if (expected[step] == LinearLayout.VERTICAL) {
                        assertSame(at + ": the primary action is first", ok, row.getChildAt(0));
                        assertTrue(at + ": full width", ok.getWidth() >= row.getWidth() - 1 && cancel.getWidth() >= row.getWidth() - 1);
                    } else {
                        assertSame(at + ": the original order is back", skin == Appearance.Skin.ZORRO ? ok : cancel, row.getChildAt(0));
                        assertEquals(at + ": and the original margin", Math.round(8 * density), ((LinearLayout.LayoutParams) row.getChildAt(1).getLayoutParams()).getMarginStart());
                        for (final var button : new com.google.android.material.button.MaterialButton[]{ok, cancel})
                            assertTrue(at + ": every word of '" + button.getText() + "' stays whole", longestWord(button) <= button.getWidth() - chrome(button) + 0.5f);
                    }
                    cases++;
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("STACK-RESIZE cases=" + cases);
        assertEquals(8 * 6, cases);
    }

    // ------------------------------------------------------------------------------------------------ oracle gap: "key" / "= value"
    private static TextView plainLine(String text, int width) {
        final Application application = ApplicationProvider.getApplicationContext();
        final var view = new TextView(new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light));
        view.setLayoutParams(new ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.setTextSize(17);
        view.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        view.setText(text);
        remeasure(view, width);
        return view;
    }

    private static boolean someLineStartsWith(TextView view, char c) {
        final String t = view.getText().toString();
        for (int line = 1; line < view.getLayout().getLineCount(); line++) if (t.charAt(view.getLayout().getLineStart(line)) == c) return true;
        return false;
    }

    /**
     * The break oracle also refuses a line that starts with "= value" after whitespace. Proof both ways: a plain TextView (a known malformed case) really
     * starts a line with '=' at some widths and the oracle then fails; the shaped view never does at any of the same widths, and the oracle accepts it.
     */
    @Test public void aLineStartingWithADelimiterAfterWhitespaceIsRefusedByTheOracleAndNeverProduced() throws Exception {
        final String text = "spring-sale-2026 = campaign_value_one two = three_four_five";
        int malformed = 0, rejected = 0, shapedChecked = 0;
        for (int width = 120; width <= 700; width += 7) {
            final TextView plain = plainLine(text, width);
            if (someLineStartsWith(plain, '=')) {
                malformed++;
                try { ActualCleaningCycle5HostTest.assertBreaksOnlyWhereAllowed("plain " + width, plain, true); }
                catch (AssertionError expected) { rejected++; assertTrue(expected.getMessage(), expected.getMessage().contains("starts with '='")); }
            }
            final UrlTextView shaped = laidOut(text, width, false);
            assertFalse("shaped at " + width + " never starts a line with '='", someLineStartsWith(shaped, '='));
            ActualCleaningCycle5HostTest.assertBreaksOnlyWhereAllowed("shaped " + width, shaped, true);
            assertEquals(text, shaped.getText().toString());
            shapedChecked++;
        }
        System.out.println("ORACLE-GAP malformedWidths=" + malformed + " rejectedByOracle=" + rejected + " shapedWidths=" + shapedChecked);
        assertTrue("the malformed case really occurs", malformed >= 3);
        assertEquals("the oracle refuses every malformed layout", malformed, rejected);
    }

    // ------------------------------------------------------------------------------------------------ N-1 hints break between words
    private static Layout hintLayout(TextView view) throws Exception {
        final var field = TextView.class.getDeclaredField("mHintLayout");
        field.setAccessible(true);
        return (Layout) field.get(view);
    }

    /** Clear's output hint (the erased cleaned link) wraps only between whole words in every locale and profile; the drawn lines are the real hint layout. */
    @Test public void clearOutputHintBreaksOnlyBetweenWholeWordsInEveryLocaleAndProfile() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int checked = 0, wrapped = 0, knownDefects = 0;
        for (String locale : LOCALES) for (int profile = 0; profile < 6; profile++) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final var field = (EditText) activity.findViewById(R.id.base_url);
                field.setText("");
                ActualCleaningCycle5HostTest.layout(activity, profile, 2);
                if (!field.isShown()) continue;
                final String hint = field.getHint().toString();
                final Layout layout = hintLayout(field);
                final String cell = "clear " + locale + " p" + profile + " hint '" + hint + "'";
                assertNotNull(cell, layout);
                assertEquals(cell + ": the hint is the cleaned-link hint string", activity.getString(R.string.cleaning_output_hint), hint);
                for (int line = 0; line + 1 < layout.getLineCount(); line++) {
                    final int end = layout.getLineEnd(line);
                    assertTrue(cell + ": line " + line + " ends between words", Character.isWhitespace(hint.charAt(end - 1)) || Character.isWhitespace(hint.charAt(end)));
                }
                assertEquals(cell + ": every character is laid out", hint.length(), layout.getLineEnd(layout.getLineCount() - 1));
                for (int line = 0; line < layout.getLineCount(); line++)
                    assertTrue(cell + ": line " + line + " fits the field", layout.getLineMax(line) <= field.getWidth() - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight() + 1);
                if (layout.getLineCount() > 1) wrapped++;
                if (locale.equals("ru") && profile == 4) {
                    // the known defect: the previous wording "Редактировать очищенный URL" is cut inside its first word by this very field's settings
                    final String previous = "Редактировать очищенный URL";
                    final var old = android.text.StaticLayout.Builder.obtain(previous, 0, previous.length(), field.getPaint(), field.getWidth() - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight())
                            .setBreakStrategy(field.getBreakStrategy()).setHyphenationFrequency(field.getHyphenationFrequency()).build();
                    boolean midWord = false;
                    for (int line = 0; line + 1 < old.getLineCount(); line++) midWord |= !Character.isWhitespace(previous.charAt(old.getLineEnd(line) - 1)) && !Character.isWhitespace(previous.charAt(old.getLineEnd(line)));
                    assertTrue(cell + ": the previous wording really was cut mid-word here (negative proof of the check)", midWord);
                    knownDefects++;
                }
                checked++;
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println("HINT-WORDS checked=" + checked + " wrapped=" + wrapped + " previousWordingCutMidWord=" + knownDefects);
        assertTrue(checked >= 20);
        assertEquals(1, knownDefects);
    }

    // ------------------------------------------------------------------------------------------------ first tap on a coalesced field
    @Test public void firstTapOnACoalescedUnfocusedFieldPlacesTheCaretOnTheTouchedCharacter() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        int taps = 0;
        ActualCleaningHostTest.select(application, "en", 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
        final String text = dense(16384);
        final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, text);
        try {
            final PurlActivity activity = controller.get();
            ActualCleaningCycle5HostTest.layout(activity, 0, 1);
            final var field = (UrlEditText) activity.findViewById(R.id.base_url);
            assertTrue(field.isShown());
            assertTrue("shaped: the field carries its break units", ((Spanned) field.getText()).getSpans(0, text.length(), UrlBreaks.Unit.class).length > 1000);
            for (int target = 7; target < 400; target += 17) {
                activity.findViewById(android.R.id.content).requestFocus();
                field.clearFocus();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), 0);
                assertTrue(UrlBreaks.isShaped(field.getText()));
                final float[] point = ActualCleaningCycle5HostTest.shapedPoint(field, target);
                if (point[1] < 0 || point[1] > field.getHeight()) continue;
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
                final long now = SystemClock.uptimeMillis();
                field.dispatchTouchEvent(ActualCleaningCycle5HostTest.event(MotionEvent.ACTION_DOWN, now, point[0], point[1]));
                field.dispatchTouchEvent(ActualCleaningCycle5HostTest.event(MotionEvent.ACTION_UP, now + 40, point[0], point[1]));
                assertTrue("tap focused the field", field.isFocused());
                assertEquals("caret at the touched character " + target, target, field.getSelectionStart());
                assertEquals(text, field.getText().toString());
                taps++;
            }
        } finally { controller.pause().stop().destroy(); }
        System.out.println("COALESCED-TAPS " + taps);
        assertTrue(taps >= 15);
    }

    /** A caller's own builder is copied, never adopted: editing the field does not touch the caller's object, and later changes of that object do not reach the view. */
    @Test public void aCallersBuilderIsNeverSharedWithTheFields() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var ctx = new android.view.ContextThemeWrapper(application, androidx.appcompat.R.style.Theme_AppCompat_Light);
        final var field = new UrlEditText(ctx);
        final var callers = new android.text.SpannableStringBuilder("https://example.com/a?b=c");
        callers.setSpan(new android.text.style.StrikethroughSpan(), 8, 11, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        field.setText(callers);
        assertNotSame("the field has its own Editable", callers, field.getText());
        field.getText().append("x");
        assertEquals("editing the field does not change the caller's builder", "https://example.com/a?b=c", callers.toString());
        callers.append("y");
        assertEquals("a later change of the caller's builder does not reach the field", "https://example.com/a?b=cx", field.getText().toString());
        final var view = new UrlTextView(ctx);
        final var other = new android.text.SpannableStringBuilder("https://example.com/a?b=c");
        view.setText(other);
        assertNotSame("the read-only view keeps its own Spannable", other, view.getText());
        other.append("z");
        assertEquals("https://example.com/a?b=c", view.getText().toString());
        // the shaped builder IS adopted (it is made for that one view): still not shared with anything else
        field.measure(View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        assertTrue(UrlBreaks.isShaped(field.getText()));
        assertEquals("https://example.com/a?b=cx", field.getText().toString());
    }
}
