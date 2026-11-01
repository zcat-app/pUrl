package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import org.robolectric.RuntimeEnvironment;
import android.text.Selection;
import android.text.Spannable;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static crypto.crab.app.purl.ui.web.ViewerCycle8HostTest.*;
import static org.junit.Assert.*;

/**
 * Viewer cycle 10 (N3 of viewer-09-opus): a real long press whose pressed line moved DOWN in a field that cannot scroll that far is held by the field's own scroll past the end
 * of its text (cycle 9, V5). That hold must not outlive the selection that owns it when the production path replaces the text (navigation sets {@code web_url}) or the view is
 * detached and attached again (a recycled list row). Each owner case is compared with an ordinary selectable TextView driven by the same gesture and the same interruption.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle10HostTest {

    static final String NEXT = DOWN_CANDIDATES[0];

    /** The scroll range the text itself gives the field: 0 .. content - shown height (0 when it fits). */
    static int range(TextView f) {
        final android.text.Layout l = f.getLayout();
        if (l == null) return 0;
        return Math.max(0, l.getHeight() + f.getTotalPaddingTop() + f.getTotalPaddingBottom() - f.getHeight());
    }

    /** What a person sees and the state behind it, after an interruption. */
    static String state(TextView f) {
        final int[] ed = editor(f);
        final String own = f instanceof ViewerUrlTextView v ? " over=" + v.overForTest() + " selecting=" + v.selecting() + " gap=" + v.gapForTest() + " units=" + v.unitSpans() + " modes=" + v.actionModes() : "";
        return "scroll=" + f.getScrollY() + " range=" + range(f) + " sel=" + f.getSelectionStart() + ".." + f.getSelectionEnd() + " actionMode=" + ed[3] + own;
    }

    enum Cut { SET_TEXT, DETACH }

    static void interrupt(TextView f, Cut cut) { interrupt(f, cut, NEXT); }

    static void interrupt(TextView f, Cut cut, String next) {
        if (cut == Cut.SET_TEXT) f.setText(next); // the production call (WebActivity: urlView.setText(url))
        else {
            final ViewGroup parent = (ViewGroup) f.getParent();
            final ViewGroup.LayoutParams params = f.getLayoutParams();
            final int index = parent.indexOfChild(f);
            parent.removeView(f);
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
            parent.addView(f, index, params);
        }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
    }

    /** The person ends whatever selection is left (taps elsewhere) and the platform's frame runs. */
    static void endSelection(TextView f) { endSelection(f, false); }

    /** ... collapsing the range at its own start ({@code atStart}, a tap on the selected word) or at the text's start. */
    static void endSelection(TextView f, boolean atStart) {
        if (f.getText() instanceof Spannable s) Selection.setSelection(s, atStart && f.getSelectionStart() >= 0 ? Math.min(f.getSelectionStart(), f.getSelectionEnd()) : 0);
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        if (editor(f)[3] == 1) { f.clearFocus(); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS); }
    }

    @Test public void aHeldScrollPastTheEndEndsWithItsSelectionWhenTheTextIsReplacedOrTheViewIsDetachedLikeAnOrdinaryView() {
        final String value = DOWN_CANDIDATES[6];
        final StringBuilder report = new StringBuilder();
        final java.util.List<String> failures = new java.util.ArrayList<>();
        int exercised = 0;
        for (Cut cut : Cut.values())
        for (boolean zorro : new boolean[] {false, true}) for (boolean cap : new boolean[] {true, false})
        for (int width : new int[] {110, 140}) {
            final java.util.regex.Matcher words = java.util.regex.Pattern.compile("[a-z]{4,}").matcher(value);
            int perCell = 0;
            while (words.find() && perCell < 2) {
                final String word = words.group();
                if (value.indexOf(word) != words.start()) continue;
                final String where = cut + " " + (zorro ? "E " : "B ") + width + "dp " + (cap ? "capped " : "unbounded ") + word;
                final ActivityController<Activity> probe = Robolectric.buildActivity(Activity.class).setup();
                final int[] probeHold;
                try { final ViewerUrlTextView f = attach(probe, owner(probe.get(), zorro, cap), width, value, Host.FRAME, 0); pressOnly(f, value, words.start() + word.length() / 2); probeHold = f.lastHoldForTest(); }
                finally { probe.pause().stop().destroy(); }
                if (probeHold[0] <= 0 || probeHold[5] <= 0) continue; // only presses held by the scroll past the end
                perCell++; exercised++;
                // the ordinary control: same frame, gesture and interruption, then a second gesture and its end
                final String[] control = new String[4];
                final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final TextView c = attach(twin, new TextView(twin.get()), width, value, Host.FRAME, 0);
                    final Outcome first = gesture(c, value, word, false);
                    assertEquals(where + ": control action mode at UP", 1, first.afterUp[3]);
                    control[0] = state(c);
                    interrupt(c, cut);
                    control[1] = state(c);
                    endSelection(c);
                    control[2] = state(c);
                } finally { twin.pause().stop().destroy(); }
                final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, cap), width, value, Host.FRAME, 0);
                    final int scrollBefore = f.getScrollY();
                    final Outcome first = gesture(f, value, word, false);
                    final String held = state(f);
                    assertTrue(where + ": the hold is in place before the interruption (" + held + ")", f.overForTest() > 0 && f.getScrollY() > range(f));
                    assertEquals(where + ": action mode at UP", 1, first.afterUp[3]);
                    interrupt(f, cut);
                    final String after = state(f);
                    final int scrollAfter = f.getScrollY(), rangeAfter = range(f);
                    final String text = f.getText().toString();
                    final int overAfter = f.overForTest();
                    endSelection(f);
                    final String ended = state(f);
                    final int overEnded = f.overForTest(), scrollEnded = f.getScrollY(), rangeEnded = range(f);
                    // a second, ordinary long press on the field as it is now, and its end: nothing stale may add to it or be subtracted from it
                    final String second = cut == Cut.SET_TEXT ? "session" : word;
                    final String now = f.getText().toString();
                    String afterSecond = "n/a";
                    int secondScroll = -1, secondBefore = -1;
                    if (now.contains(second) || now.contains("some")) {
                        final String w = now.contains(second) ? second : "some";
                        secondBefore = f.getScrollY();
                        gesture(f, now, w, false);
                        endSelection(f);
                        secondScroll = f.getScrollY();
                        afterSecond = state(f);
                    }
                    report.append("N3 ").append(where).append(" hold=").append(java.util.Arrays.toString(probeHold)).append("\n   owner   held: ").append(held).append("\n   owner  after: ").append(after)
                            .append("\n   owner  ended: ").append(ended).append("\n   owner second: ").append(afterSecond).append(" (before ").append(secondBefore).append(")")
                            .append("\n   control held: ").append(control[0]).append("\n   control after: ").append(control[1]).append("\n   control ended: ").append(control[2]).append('\n');
                    final java.util.List<String> bad = new java.util.ArrayList<>();
                    if (scrollAfter > rangeAfter && !control[1].startsWith("scroll=" + scrollAfter)) bad.add("scroll past the text after the interruption (" + scrollAfter + " > " + rangeAfter + ")");
                    if (overAfter != 0) bad.add("hold kept by the interruption (over " + overAfter + ")");
                    if (overEnded != 0) bad.add("stale hold after the selection ended (over " + overEnded + ")");
                    if (scrollEnded > rangeEnded) bad.add("scroll past the text after the selection ended (" + scrollEnded + " > " + rangeEnded + ")");
                    if (cut == Cut.DETACH && scrollEnded != scrollBefore) bad.add("field scroll not back after the end (" + scrollEnded + " vs " + scrollBefore + ")");
                    if (f.overForTest() != 0) bad.add("hold left after the second selection (" + f.overForTest() + ")");
                    if (secondScroll >= 0 && secondScroll != secondBefore && secondScroll > range(f)) bad.add("second gesture left the scroll past the text (" + secondScroll + ")");
                    if (secondScroll >= 0 && secondScroll != secondBefore) report.append("   (observation) second gesture moved the field's scroll ").append(secondBefore).append(" -> ").append(secondScroll).append('\n');
                    if (f.selecting()) bad.add("still selecting after the end");
                    if (f.unitSpans() == 0) bad.add("design wrapping not back after the end");
                    assertEquals(where + ": canonical text kept", cut == Cut.SET_TEXT ? NEXT : value, text);
                    for (String b : bad) failures.add(where + ": " + b);
                } finally { controller.pause().stop().destroy(); }
            }
        }
        System.out.println(report);
        System.out.println("N3 exercised " + exercised + " held presses; failures " + failures.size());
        for (String fail : failures) System.out.println("N3 FAIL " + fail);
        assertTrue("held presses exercised for both interruptions (" + exercised + ")", exercised >= 8);
        assertTrue("no stale hold or scroll past the text: " + failures, failures.isEmpty());
    }

    /**
     * The next selection after an interruption, compared with the SAME gesture on a fresh owner showing the same text (no earlier hold): a field scrolled to a lower line
     * keeps its scroll when that selection ends, exactly as the fresh owner does; nothing left over from the interrupted hold is subtracted from it.
     */
    @Test public void theSelectionAfterAnInterruptedHoldEndsWhereTheSameSelectionOnAFreshOwnerEnds() {
        final String value = DOWN_CANDIDATES[6];
        final StringBuilder report = new StringBuilder();
        final java.util.List<String> failures = new java.util.ArrayList<>();
        int exercised = 0, visible = 0;
        for (Cut cut : Cut.values()) for (int width : new int[] {110, 140}) {
            final boolean zorro = false, cap = true; // B capped frames: the held presses found by the survey above
            final java.util.regex.Matcher words = java.util.regex.Pattern.compile("[a-z]{4,}").matcher(value);
            String first = null;
            int most = 0;
            while (words.find()) {
                final String word = words.group();
                if (value.indexOf(word) != words.start()) continue;
                final ActivityController<Activity> probe = Robolectric.buildActivity(Activity.class).setup();
                try { final ViewerUrlTextView f = attach(probe, owner(probe.get(), zorro, cap), width, value, Host.FRAME, 0); pressOnly(f, value, words.start() + word.length() / 2); if (f.lastHoldForTest()[5] > most) { most = f.lastHoldForTest()[5]; first = word; } }
                finally { probe.pause().stop().destroy(); }
            }
            if (first == null) continue;
            final String shown = cut == Cut.SET_TEXT ? LONG : value; // a replacement long enough to scroll in the capped field
            final java.util.regex.Matcher next = java.util.regex.Pattern.compile("[a-z]{4,}").matcher(shown);
            int perCell = 0;
            while (next.find()) {
                final String word = next.group();
                if (shown.indexOf(word) != next.start()) continue;
                final String where = cut + " B " + width + "dp capped first=" + first + " second=" + word;
                // the fresh owner: the text shown after the interruption, the second gesture, its end
                final ActivityController<Activity> twin = Robolectric.buildActivity(Activity.class).setup();
                final int freshScroll, freshDuring;
                final int[] freshHold;
                try {
                    final ViewerUrlTextView g = attach(twin, owner(twin.get(), zorro, cap), width, shown, Host.FRAME, 0);
                    gesture(g, shown, word, false); freshDuring = g.getScrollY(); freshHold = g.lastHoldForTest();
                    endSelection(g, true); freshScroll = g.getScrollY();
                } finally { twin.pause().stop().destroy(); }
                if (freshHold[5] > 0 || freshScroll == 0) continue; // a selection that ends with the field scrolled, held without its own past-the-end scroll
                exercised++;
                final ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
                try {
                    final ViewerUrlTextView f = attach(controller, owner(controller.get(), zorro, cap), width, value, Host.FRAME, 0);
                    gesture(f, value, first, false);
                    final int stale = f.overForTest();
                    assertTrue(where + ": the first hold is in place", stale > 0);
                    interrupt(f, cut, LONG);
                    endSelection(f);
                    final int left = f.overForTest();
                    gesture(f, shown, word, false);
                    final int during = f.getScrollY();
                    endSelection(f, true);
                    final int ended = f.getScrollY();
                    report.append("N3b ").append(where).append(" stale=").append(stale).append(" leftAfterInterruption=").append(left).append(" during=").append(during).append(" ended=").append(ended)
                            .append(" | fresh during=").append(freshDuring).append(" ended=").append(freshScroll).append('\n');
                    if (ended != freshScroll) { failures.add(where + ": ended at " + ended + ", a fresh owner at " + freshScroll + " (left hold " + left + ")"); visible++; }
                    if (f.overForTest() != 0) failures.add(where + ": hold left after the second selection (" + f.overForTest() + ")");
                } finally { controller.pause().stop().destroy(); }
                if (++perCell >= 3) break;
            }
        }
        System.out.println(report);
        System.out.println("N3b exercised " + exercised + ", visible differences " + visible);
        for (String fail : failures) System.out.println("N3b FAIL " + fail);
        assertTrue("both interruptions exercised at two widths (" + exercised + ")", exercised >= 6);
        assertTrue("the next selection is not moved by an interrupted hold: " + failures, failures.isEmpty());
    }

    /**
     * Decision data only (N2): the line count of the CURRENT and of candidate shorter labels in B's real debugger button (its paint, break strategy and whole-word rule) at
     * the measured quarter-column widths of the cells where one row would need more than B's three lines. Nothing here changes a string; candidates are not chosen.
     */
    @Test public void diagnosticDebuggerLabelLinesForCurrentAndCandidateWording() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String[][] candidates = {
                {"cs", "Krok nejstaršího", "Zahodit nejstarší", "Spustit vše", "Obnovit", "Krok", "Zahodit", "Krok: nejstarší", "Zahodit: nejstarší", "Krok prvního", "Zahodit první"},
                {"es", "Paso al más antiguo", "Descartar el más antiguo", "Ejecutar todo", "Recargar", "Paso", "Descartar", "Descartar más antiguo", "Descartar el primero", "Descartar antiguo"},
                {"ru", "Шаг для старейшего", "Отбросить старейший", "Продолжить все", "Перезагрузить", "Шаг", "Отбросить", "Запустить все", "Обновить", "Шаг: старейший", "Отбросить старый", "Шаг старого"},
                {"en", "Step oldest", "Drop oldest", "Run all", "Reload"}};
        final int[][] cells = {{411, 891}, {320, 480}, {900, 600}}; // phone, compact, wide at 200%
        final StringBuilder report = new StringBuilder();
        for (String[] locale : candidates) for (int[] cell : cells) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale[0]));
            RuntimeEnvironment.setQualifiers(locale[0] + "-w" + cell[0] + "dp-h" + cell[1] + "dp-" + (cell[0] > cell[1] ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(2f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final android.view.View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                host.setContentView(root);
                final android.view.View bar = root.findViewById(R.id.inspector_command_bar);
                final TextView b = root.findViewById(R.id.action_drop);
                final float density = host.getResources().getDisplayMetrics().density;
                final int pane = Math.round((cell[0] >= 600 ? 400 : cell[0]) * density);
                final int quarter = (pane - bar.getPaddingLeft() - bar.getPaddingRight()) / 4;
                final int room = quarter - Math.round(6 * density) - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight();
                report.append("LABELS ").append(locale[0]).append(' ').append(cell[0]).append('x').append(cell[1]).append("@200% quarter=").append(quarter).append("px room=").append(room).append("px:");
                for (int k = 1; k < locale.length; k++) {
                    final TextView plain = new TextView(host);
                    plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, b.getTextSize()); plain.setTypeface(b.getTypeface()); plain.setLetterSpacing(b.getLetterSpacing());
                    plain.setBreakStrategy(b.getBreakStrategy()); plain.setIncludeFontPadding(b.getIncludeFontPadding());
                    plain.setText(locale[k]);
                    plain.setHyphenationFrequency(ViewerWordRow.longestWord(plain) > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                    plain.measure(android.view.View.MeasureSpec.makeMeasureSpec(room, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
                    plain.layout(0, 0, plain.getMeasuredWidth(), plain.getMeasuredHeight());
                    final StringBuilder lines = new StringBuilder();
                    for (int l = 0; l < plain.getLineCount(); l++) lines.append(l == 0 ? "" : "|").append(locale[k], plain.getLayout().getLineStart(l), plain.getLayout().getLineEnd(l));
                    report.append(k <= 4 ? "\n   current  " : "\n   candidate ").append('"').append(locale[k]).append("\" lines=").append(plain.getLineCount()).append(" [").append(lines.toString().trim()).append(']');
                }
                report.append('\n');
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println(report);
    }

    /**
     * Decision data only (D9-1 of viewer-09-opus): B's five banner dialogs at 320x480 and 200% text, built with the PRODUCTION builders and decorators as
     * ActualConsentDialogsHostTest builds them (window 96px narrower than the screen, as there). For each: the pinned actions' height, the banner's current height and its
     * height at reduced chrome (16dp column padding, 12dp banner padding, glyph above the text) and with no chrome at all (text across the whole window: an upper bound for
     * any arrangement), against the existing rule (pinned while a quarter of the window, at least 96dp, remains for the body). Nothing in production changes here.
     */
    @Test public void diagnosticCompactBannerRoom() {
        final Application application = ApplicationProvider.getApplicationContext();
        final StringBuilder report = new StringBuilder();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) for (var mode : new Appearance.Mode[] {Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w320dp-h480dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(2f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(320 * density), h = Math.round(480 * density);
                final int limit = h - Math.max(h / 4, Math.round(96 * density));
                for (String which : new String[] {"js", "i2p-js", "native-js-private", "native-js-private-i2p", "onion"}) {
                    final androidx.appcompat.app.AlertDialog dialog = switch (which) {
                        case "js" -> ViewerPresentation.jsChoiceDialog(host, false, null, null, null, null);
                        case "i2p-js" -> ViewerPresentation.jsChoiceDialog(host, true, null, null, null, null);
                        case "onion" -> ViewerPresentation.onionDialog(host, "http://syntheticonionaddressexamplesyntheticonionaddressexample234567abcdefg.onion/x", null, null, null);
                        default -> new androidx.appcompat.app.AlertDialog.Builder(host).setTitle(R.string.native_forms_javascript)
                                .setView(ViewerPresentation.consentFacts(host, false, R.string.native_forms_javascript_explanation, host.getString(R.string.native_forms_javascript_explanation),
                                        new int[] {R.drawable.b_ic_warning_s}, new int[] {which.endsWith("i2p") ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning}))
                                .setPositiveButton(R.string.native_forms_javascript, null).setNegativeButton(android.R.string.cancel, null).create();
                    };
                    final ViewerPresentation.Consent kind = which.endsWith("js") && !which.startsWith("native") ? ViewerPresentation.Consent.JS_CHOICE : which.equals("onion") ? ViewerPresentation.Consent.ONION : ViewerPresentation.Consent.SCRIPT_EXPLANATION;
                    ViewerPresentation.consentIcon(dialog, host, false, kind);
                    crypto.crab.app.purl.utils.ScreenCapturePolicy.showDialog(dialog, host);
                    ViewerPresentation.consentBody(dialog, host, false, kind);
                    final android.view.View decor = dialog.getWindow().getDecorView();
                    for (int pass = 0; pass < 6; pass++) {
                        decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(w - 96, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.AT_MOST));
                        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                    }
                    final android.view.ViewGroup actions = decor.findViewById(R.id.dialog_actions);
                    final android.view.ViewGroup banner = decor.findViewById(R.id.consent_warning);
                    final boolean pinned = isIn(banner, actions);
                    final int actionsOnly = actions.getHeight() - (pinned ? banner.getHeight() : 0);
                    final TextView lead = (TextView) banner.getChildAt(1);
                    final int textNow = lead.getWidth();
                    final int bannerNow = banner.getHeight();
                    // reduced chrome: the decor's own width less 2x16dp column and 2x12dp banner padding, glyph (24dp + 6dp gap) above the text
                    final int reducedWidth = decor.getWidth() - Math.round(2 * 16 * density) - Math.round(2 * 12 * density);
                    final int reduced = height(lead, reducedWidth) + Math.round((24 + 6 + 2 * 12) * density);
                    final int bare = height(lead, w); // the sentence alone across the whole screen width: no arrangement can be shorter
                    final int lineHeight = Math.round(lead.getLineHeight());
                    final int capRoom = Math.max(0, limit - actionsOnly - Math.round(2 * 12 * density)); // a capped pinned region under the existing rule
                    report.append(String.format("BANNER %s %s %-22s actions=%4d bannerNow=%4d (text %3dpx wide, %d lines) panelNow=%4d | reducedChrome banner=%4d panel=%4d | bare text=%4d panel>=%4d | rule limit=%d window=%d | capped region shows %d of %d lines%n",
                            locale, mode.name().toLowerCase(), which, actionsOnly, bannerNow, textNow, lead.getLineCount(), actionsOnly + bannerNow, reduced, actionsOnly + reduced, bare, actionsOnly + bare, limit, h,
                            capRoom / Math.max(1, lineHeight), lead.getLineCount()));
                    dialog.dismiss();
                }
            } finally { controller.pause().stop().destroy(); }
        }
        System.out.println(report);
    }

    static int height(TextView like, int width) {
        final CharSequence t = like.getText();
        return android.text.StaticLayout.Builder.obtain(t, 0, t.length(), like.getPaint(), Math.max(1, width)).setLineSpacing(like.getLineSpacingExtra(), like.getLineSpacingMultiplier())
                .setIncludePad(like.getIncludeFontPadding()).setBreakStrategy(like.getBreakStrategy()).setHyphenationFrequency(like.getHyphenationFrequency()).build().getHeight();
    }

    static boolean isIn(android.view.View view, android.view.View ancestor) {
        for (android.view.ViewParent p = view == null ? null : view.getParent(); p != null; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    /**
     * Decision data only (D9-2 of viewer-09-opus): E's "Open online?" at 320x480 and 200% text, opened through the PRODUCTION Links controller (Direct and Tor viewers,
     * ordinary, long and I2P links). Positions inside the scrolling body: where the destination's last line and the Route line end, against the body's window (what is in
     * view when the dialog opens, above the pinned actions). Prototypes measured, not applied: (1) 16dp less horizontal chrome each side; (2) the "Your choice" label row
     * moved below the well (an E structure change). Nothing in production changes here.
     */
    @Test public void diagnosticCompactOpenOnlineDestinationAndRoute() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String longUrl = ActualViewerSceneHostTest.LONG_URL, i2p = "http://stats.i2p/cgi-bin/newhosts.cgi";
        final byte[] html = ("<!doctype html><html><body><a href=\"https://example.invalid/synthetic-one\">One</a><a href=\"" + i2p + "\">I2P</a><a href=\"" + longUrl + "\">Long</a></body></html>")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        final StringBuilder report = new StringBuilder();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) for (boolean tor : new boolean[] {false, true}) for (int chosen = 0; chosen < 3; chosen++) {
            if (tor && chosen == 1) continue; // the I2P form does not depend on the viewer's route
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w320dp-h480dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(2f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.ZORRO).mode(Appearance.Mode.LIGHT)));
            final var activity = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = activity.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(320 * density), h = Math.round(480 * density);
                final var links = new com.google.android.material.button.MaterialButton(host);
                final var controller = new ArchiveLinksController(host, tor, () -> true, (url, policy) -> { }, links, new TextView(host));
                controller.replace(ArchiveDocument.read(new java.io.ByteArrayInputStream(html), () -> false));
                assertTrue(links.performClick());
                ShadowLooper.idleMainLooper();
                android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                final android.widget.ListView list = findList(dialog.getWindow().getDecorView());
                list.measure(android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.AT_MOST));
                list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
                list.performItemClick(list.getAdapter().getView(chosen, null, list), chosen, 0);
                ShadowLooper.idleMainLooper();
                dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                final android.view.View decor = dialog.getWindow().getDecorView();
                decor.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
                for (int pass = 0; pass < 4; pass++) {
                    decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(w - 96, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.AT_MOST));
                    decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                }
                final TextView message = findOwner(decor); // the confirmation's own message (the AlertDialog's empty android.R.id.message comes first in the tree)
                final android.widget.ScrollView body = (android.widget.ScrollView) decor.findViewById(R.id.parentPanel).getParent();
                final android.view.View content = body.getChildAt(0);
                final TextView label = decor.findViewById(R.id.archive_confirm_choice);
                final android.view.View labelRow = (android.view.View) label.getParent();
                final String text = message.getText().toString();
                final int destinationEnd = text.indexOf("\n\n"), routeEnd = ViewerPresentation.wellEnd(text);
                final android.text.Layout l = message.getLayout();
                final int messageTop = within(content, message) + message.getTotalPaddingTop();
                final int destinationBottom = messageTop + l.getLineBottom(l.getLineForOffset(Math.max(0, destinationEnd - 1)));
                final int routeBottom = routeEnd < 0 ? -1 : messageTop + l.getLineBottom(l.getLineForOffset(routeEnd - 1));
                final int window = body.getHeight();
                // (1) 16dp less chrome each side: the same label and message at that much more width
                final int more = Math.round(2 * 16 * density);
                final int labelLess = ViewerCycle10HostTest.height(label, label.getWidth()) - ViewerCycle10HostTest.height(label, label.getWidth() + more);
                final int messageLess = ViewerCycle10HostTest.height(message, message.getWidth() - message.getTotalPaddingLeft() - message.getTotalPaddingRight())
                        - ViewerCycle10HostTest.height(message, message.getWidth() - message.getTotalPaddingLeft() - message.getTotalPaddingRight() + more);
                final int labelRowHeight = labelRow.getHeight();
                report.append(String.format("OPEN %s %s %-6s window=%d labelRow=%d(%d lines) title=%d | destination ends %d, route ends %d -> %s | (1) less chrome: label -%d, message -%d -> route %s | (2) label below well: route ends %d -> %s%n",
                        locale, tor ? "torViewer" : "direct", chosen == 0 ? "first" : chosen == 1 ? "i2p" : "long", window, labelRowHeight, label.getLineCount(), decor.findViewById(R.id.alertTitle).getHeight(),
                        destinationBottom, routeBottom, routeBottom >= 0 && routeBottom <= window ? "route IN VIEW" : destinationBottom <= window ? "destination in view, route not" : "NEITHER whole destination nor route in view",
                        labelLess, messageLess, routeBottom >= 0 && routeBottom - labelLess - messageLess <= window ? "IN VIEW" : "not",
                        routeBottom - labelRowHeight, routeBottom >= 0 && routeBottom - labelRowHeight <= window ? "IN VIEW" : "not"));
                dialog.dismiss();
            } finally { activity.pause().stop().destroy(); }
        }
        System.out.println(report);
    }

    static int within(android.view.View root, android.view.View view) { int y = 0; for (android.view.View v = view; v != root && v != null; v = (android.view.View) v.getParent()) y += v.getTop(); return y; }

    static ViewerUrlTextView findOwner(android.view.View view) {
        if (view instanceof ViewerUrlTextView owner && owner.getId() == android.R.id.message) return owner;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final var found = findOwner(group.getChildAt(i)); if (found != null) return found; }
        return null;
    }

    static android.widget.ListView findList(android.view.View view) {
        if (view instanceof android.widget.ListView list) return list;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final var found = findList(group.getChildAt(i)); if (found != null) return found; }
        return null;
    }

    /**
     * D9-3 same-route frames: "Open online?" opened from a TOR viewer (Route: Tor, as in E archive_open_online) through the production Links controller, in both skins, at
     * phone 100%, phone 200% and wide 200%, English and Russian, light. The Route glyph's size and line fit are asserted (ActualViewerDialogsHostTest.checkRouteGlyphSize);
     * the frames are written for comparison with the originals.
     */
    @Test public void torRouteConfirmationFramesScaleTheRouteGlyphWithTheText() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final java.io.File output = new java.io.File("build/actual-cycle10-tor-route-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        final byte[] html = "<!doctype html><html><body><a href=\"https://example.invalid/synthetic-one\">One</a></body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {900, 600, 2}};
        final String[] names = {"phone", "font200", "wide-font200"};
        int frames = 0;
        final StringBuilder report = new StringBuilder();
        for (String locale : new String[] {"en", "ru"}) for (int p = 0; p < profiles.length; p++) for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + profiles[p][0] + "dp-h" + profiles[p][1] + "dp-" + (profiles[p][0] > profiles[p][1] ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profiles[p][2]);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
            final var activity = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = activity.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(profiles[p][0] * density), h = Math.round(profiles[p][1] * density);
                final var links = new com.google.android.material.button.MaterialButton(host);
                final var controller = new ArchiveLinksController(host, true, () -> true, (url, policy) -> { }, links, new TextView(host));
                controller.replace(ArchiveDocument.read(new java.io.ByteArrayInputStream(html), () -> false));
                assertTrue(links.performClick());
                ShadowLooper.idleMainLooper();
                android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                final android.widget.ListView list = findList(dialog.getWindow().getDecorView());
                list.measure(android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.AT_MOST));
                list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
                list.performItemClick(list.getAdapter().getView(0, null, list), 0, 0);
                ShadowLooper.idleMainLooper();
                dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
                final android.view.View decor = dialog.getWindow().getDecorView();
                decor.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
                final int frame = w - 96;
                for (int pass = 0; pass < 4; pass++) {
                    decor.measure(android.view.View.MeasureSpec.makeMeasureSpec(frame, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.AT_MOST));
                    decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                }
                final String name = skin.name().toLowerCase() + "-light-" + locale + "-" + names[p] + "-archive-confirm-tor-viewer";
                final ViewerUrlTextView message = findOwner(decor);
                assertNotNull(name + ": the confirmation", message);
                assertTrue(name + ": the Tor viewer's ordinary child defaults to Route: Tor", ViewerUrlBreaks.canonicalOf(message).contains(host.getString(R.string.archive_route_tor)));
                ActualViewerDialogsHostTest.checkRouteGlyphSize(name, message, density, skin == Appearance.Skin.ZORRO);
                final var margins = ((android.text.Spanned) message.getText()).getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class);
                report.append(name).append(" glyph ").append(margins[0].getLeadingMargin(true)).append("px margin; text ").append(Math.round(message.getTextSize())).append("px\n");
                final var bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
                final var canvas = new android.graphics.Canvas(bitmap);
                canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(host, R.attr.purlBackground));
                canvas.translate((w - decor.getMeasuredWidth()) / 2f, Math.max(0, (h - decor.getMeasuredHeight()) / 2f));
                decor.draw(canvas);
                try (var stream = new java.io.FileOutputStream(new java.io.File(output, name + ".png"))) { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)); } finally { bitmap.recycle(); }
                frames++;
                dialog.dismiss();
            } finally { activity.pause().stop().destroy(); }
        }
        System.out.println(report);
        assertEquals(2 * 3 * 2, frames);
    }
}
