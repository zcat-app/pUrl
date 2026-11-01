package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * P-054 DISPOSABLE INVESTIGATION2 PROBE (2026-10-27), not a production test. Measures COMBINATIONS of shorter clear ACTION labels with
 * spacing / body-reserve / chrome policies on the production Viewer dialogs (B five consent dialogs, E "Open online?") and the B debugger
 * bar. Every variant is a host-side mutation applied after the production builders/decorators ran; nothing in app/src/main changes.
 * All shorter wordings are UNAPPROVED proposals; spacing values that leave the original tokens are marked DEVIATION in the variant name
 * ("tight", "mw"). The forced pin ("pin") is an EXPERIMENTAL host mutation that disables PinnedColumn's body-reserve decision so the actual
 * pinned geometry can be measured; the reserve policies are then evaluated from the measured parts. Output: build/viewer-action-probe2.
 * Reuses the static helpers of the preserved ViewerShortLayoutProbeHostTest (unchanged).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerActionSpacingProbe2HostTest {
    static final File OUT = new File("build/viewer-action-probe2");
    static final int[][] PROFILES = ViewerShortLayoutProbeHostTest.PROFILES;
    static final String[] PROFILE_NAMES = ViewerShortLayoutProbeHostTest.PROFILE_NAMES;

    // ---- UNAPPROVED shorter clear action labels (no native-speaker approval claimed)
    /** js / i2p-js negative "Continue with JavaScript" (turns JavaScript on for this viewer and continues). */
    static final Map<String, String> TURN_ON = Map.of("en", "Turn on JavaScript", "cs", "Zapnout JavaScript", "es", "Activar JavaScript", "ru", "Включить JavaScript");
    /** A2, the shortest clear form measured; ru has no shorter clear form than TURN_ON, so it repeats it. */
    static final Map<String, String> USE_JS = Map.of("en", "Use JavaScript", "cs", "Použít JavaScript", "es", "Usar JavaScript", "ru", "Включить JavaScript");
    /** onion negative "Cancel and close viewer" (the not-open answer; it closes the viewer). */
    static final Map<String, String> CLOSE_VIEWER = Map.of("en", "Close viewer", "cs", "Zavřít prohlížeč", "es", "Cerrar el visor", "ru", "Закрыть просмотрщик");
    /** E "Open online" under the title "Open online?": the contextual verb E already uses on its onion Open (onion_route_open). */
    static final Map<String, String> OPEN = Map.of("en", "Open", "cs", "Otevřít", "es", "Abrir", "ru", "Открыть");
    /** Debugger bar "N": Step/Drop name the queue's existing "Next" marker (the oldest pending request); Run all; Reload. */
    static final Map<String, String[]> BAR_NEXT = Map.of(
            "en", new String[] {"Step next", "Drop next", "Run all", "Reload"},
            "cs", new String[] {"Krokovat další", "Zahodit další", "Spustit vše", "Obnovit"},
            "es", new String[] {"Pasar siguiente", "Descartar siguiente", "Ejecutar todo", "Recargar"},
            "ru", new String[] {"Отправить следующий", "Отбросить следующий", "Запустить все", "Обновить"});
    /** cs only: "let the next one through" (Pustit, 6 letters) instead of Krokovat (8), so every word is at most 7 letters. */
    static final String[] CS_N2 = {"Pustit další", "Zahodit další", "Spustit vše", "Obnovit"};
    static final String ONION = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";

    // ================================================================ B consent dialogs (Clear)

    static final String[] B_DIALOGS = {"js", "i2p-js", "native-js-private", "native-js-private-i2p", "onion"};
    static final String[] B_VARIANTS = {"cur", "A", "A-orig-pin", "A-tight-pin", "A-tightB-pin", "A-S-orig-pin", "A-S-tight-pin", "A-S-tightB-pin", "A2-S-tight-pin", "A2-S-tightB-pin"};

    @Test public void bConsentEnglish() throws Exception { bConsent("en", Appearance.Mode.LIGHT, 2); }
    @Test public void bConsentCzech() throws Exception { bConsent("cs", Appearance.Mode.LIGHT, 1); }
    @Test public void bConsentSpanish() throws Exception { bConsent("es", Appearance.Mode.LIGHT, 1); }
    @Test public void bConsentRussian() throws Exception { bConsent("ru", Appearance.Mode.DARK, 2); }

    static DialogInterface.OnClickListener record(StringBuilder out, String tag) { return (d, w) -> out.append(tag).append('/').append(w).append(';'); }

    static AlertDialog buildB(AppearanceActivity host, String which, StringBuilder rec) {
        return switch (which) {
            case "js", "i2p-js" -> ViewerPresentation.jsChoiceDialog(host, which.startsWith("i2p"), record(rec, "keepOff"), record(rec, "turnOn"), record(rec, "cancel"), null);
            case "onion" -> ViewerPresentation.onionDialog(host, ONION, record(rec, "open"), record(rec, "cancel"), null);
            default -> new AlertDialog.Builder(host).setTitle(R.string.native_forms_javascript)
                    .setView(ViewerPresentation.consentFacts(host, false, R.string.native_forms_javascript_explanation, host.getString(R.string.native_forms_javascript_explanation),
                            new int[] {R.drawable.b_ic_warning_s}, new int[] {which.endsWith("i2p") ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning}))
                    .setPositiveButton(R.string.native_forms_javascript, record(rec, "enable")).setNegativeButton(android.R.string.cancel, record(rec, "cancel")).create();
        };
    }

    static ViewerPresentation.Consent kindOf(String which) {
        return which.equals("js") || which.equals("i2p-js") ? ViewerPresentation.Consent.JS_CHOICE
                : which.equals("onion") ? ViewerPresentation.Consent.ONION : ViewerPresentation.Consent.SCRIPT_EXPLANATION;
    }

    /** Production show + decoration, then the variant's host mutations. */
    static AlertDialog showB(AppearanceActivity host, String which, String variant, String locale, StringBuilder rec) {
        final AlertDialog dialog = buildB(host, which, rec);
        final ViewerPresentation.Consent kind = kindOf(which);
        ViewerPresentation.consentIcon(dialog, host, false, kind);
        ScreenCapturePolicy.showDialog(dialog, host);
        ViewerPresentation.consentBody(dialog, host, false, kind);
        final View decor = dialog.getWindow().getDecorView();
        final float d = host.getResources().getDisplayMetrics().density;
        final LinearLayout actions = decor.findViewById(R.id.dialog_actions);
        final View banner = decor.findViewById(R.id.consent_warning);
        if (variant.contains("pin")) {
            // EXPERIMENTAL forced pin: the banner stays directly above the actions whatever the body reserve (PinnedColumn's decision is detached)
            final ViewerPresentation.PinnedColumn column = (ViewerPresentation.PinnedColumn) actions.getParent();
            if (banner.getParent() != actions) {
                ((ViewGroup) banner.getParent()).removeView(banner);
                final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
                p.topMargin = Math.round(8 * d);
                actions.addView(banner, 0, p);
            }
            column.banner(null, null, 0, null);
        }
        if (variant.startsWith("A")) {
            final Map<String, String> negative = which.equals("onion") ? CLOSE_VIEWER : which.endsWith("js") && !which.startsWith("native") ? (variant.startsWith("A2") ? USE_JS : TURN_ON) : null;
            if (negative != null) dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setText(negative.get(locale));
        }
        if (variant.contains("-S-")) ViewerShortLayoutProbeHostTest.shorten(dialog, host, which, locale);
        if (variant.contains("orig") || variant.contains("tight")) bSpacing(decor, which, variant.contains("orig"), d);
        if (variant.contains("tightB")) { // DEVIATION: banner padding 14/12dp -> 10/8dp and icon-to-text 12dp -> 8dp (original screen_viewer_js_consent: 14/12, 12)
            banner.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
            final TextView lead = ViewerShortLayoutProbeHostTest.lastText((ViewGroup) banner);
            if (lead.getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.setMarginStart(Math.round(8 * d)); lead.setLayoutParams(lp); }
        }
        return dialog;
    }

    /**
     * Pinned-area spacing. orig = B's original screen_viewer_js_consent / enable_js tokens: 16dp body-to-banner (4dp body end + 12dp), 12dp banner-to-first
     * action, 8dp between pill actions, 4dp before the text Cancel, 16dp bottom. tight = DEVIATION: 8 / 8 / 4 / 4 / 12dp. Current production: 12 / 8 / 8 / 8 / 20dp.
     */
    static void bSpacing(View decor, String which, boolean orig, float d) {
        final LinearLayout actions = decor.findViewById(R.id.dialog_actions);
        final View banner = decor.findViewById(R.id.consent_warning);
        if (banner.getParent() == actions && banner.getLayoutParams() instanceof LinearLayout.LayoutParams p) { p.topMargin = Math.round((orig ? 12 : 4) * d); banner.setLayoutParams(p); }
        final View panel = decor.findViewById(R.id.buttonPanel);
        panel.setPadding(panel.getPaddingLeft(), Math.round((orig ? 12 : 8) * d), panel.getPaddingRight(), panel.getPaddingBottom());
        final int textAction = which.equals("onion") ? android.R.id.button2 : which.endsWith("js") && !which.startsWith("native") ? android.R.id.button3 : 0;
        boolean first = true;
        for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            final View b = decor.findViewById(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            if (!first && b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m) { m.topMargin = Math.round((orig ? (id == textAction ? 4 : 8) : 4) * d); b.setLayoutParams(m); }
            first = false;
        }
        actions.setPadding(actions.getPaddingLeft(), actions.getPaddingTop(), actions.getPaddingRight(), Math.round((orig ? 16 : 12) * d));
    }

    private void bConsent(String locale, Appearance.Mode mode, int imageSet) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "b-consent");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final StringBuilder tsv = new StringBuilder(), listeners = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float d = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                for (String which : B_DIALOGS) for (String variant : B_VARIANTS) {
                    if (variant.startsWith("A2") && !(which.equals("js") || which.equals("i2p-js"))) continue;
                    final AlertDialog dialog = showB(host, which, variant, locale, new StringBuilder());
                    final View decor = dialog.getWindow().getDecorView();
                    ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h);
                    // natural (unconstrained) height of the pinned group: under an over-full forced pin the laid-out actions are squeezed, so policies use this
                    final View actionsView = decor.findViewById(R.id.dialog_actions);
                    actionsView.measure(View.MeasureSpec.makeMeasureSpec(actionsView.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    final int natural = actionsView.getMeasuredHeight();
                    ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h);
                    final String name = "b__" + locale + "-" + mode.name().toLowerCase() + "__" + PROFILE_NAMES[p] + "__" + which + "__" + variant;
                    final String row = bRow(name, variant, host, decor, which, d, h, natural);
                    tsv.append(row).append('\n');
                    System.out.println(row);
                    final boolean image = switch (imageSet) {
                        case 2 -> p == 3 || (p == 0 || p == 1) && (variant.equals("cur") || variant.equals("A-orig-pin") || variant.equals("A-S-tight-pin")) || p == 2 && (variant.equals("cur") || variant.equals("A-tight-pin"));
                        default -> p == 3 && (variant.equals("cur") || variant.equals("A-tightB-pin") || variant.equals("A-S-tightB-pin"));
                    };
                    if (image) ViewerShortLayoutProbeHostTest.draw(decor, host, w, h, new File(frames, name + ".png"));
                    dialog.dismiss();
                    ShadowLooper.idleMainLooper();
                }
                // consent listeners after the most-mutated variant: each visible answer reaches its own listener
                if (p == 3) for (String which : B_DIALOGS) for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                    final StringBuilder rec = new StringBuilder();
                    final String variant = which.equals("js") || which.equals("i2p-js") ? "A2-S-tightB-pin" : "A-S-tightB-pin";
                    final AlertDialog dialog = showB(host, which, variant, locale, rec);
                    final View decor = dialog.getWindow().getDecorView();
                    ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h);
                    final Button b = decor.findViewById(id);
                    if (b == null || b.getVisibility() != View.VISIBLE) { dialog.dismiss(); continue; }
                    final String text = b.getText().toString();
                    assertTrue(b.performClick());
                    ShadowLooper.idleMainLooper();
                    final String expected = switch (which) {
                        case "js", "i2p-js" -> id == android.R.id.button1 ? "keepOff/-1;" : id == android.R.id.button2 ? "turnOn/-2;" : "cancel/-3;";
                        case "onion" -> id == android.R.id.button1 ? "open/-1;" : "cancel/-2;";
                        default -> id == android.R.id.button1 ? "enable/-1;" : "cancel/-2;";
                    };
                    final String line = String.join("\t", locale, PROFILE_NAMES[p], which, variant, String.valueOf(id == android.R.id.button1 ? 1 : id == android.R.id.button2 ? 2 : 3), text, rec.toString(), String.valueOf(rec.toString().equals(expected)));
                    listeners.append(line).append('\n');
                    System.out.println("LISTENER\t" + line);
                    assertEquals(name(which, id), expected, rec.toString());
                    if (dialog.isShowing()) dialog.dismiss();
                    ShadowLooper.idleMainLooper();
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("b-consent.tsv", "name\tvariant\tpinned\tbannerLines\tbannerH\tactionsH\tbodyViewport\troom\tneedNatural\tbodyIfPinnedNatural\tprodRule\tfit96dp\tfit64dp\tfit48dp\tfit0\ttitleInView\tfirstBodyLineInView\tbannerInView\tbuttonsInView\tbuttonsComplete\tbuttonsMin48dp\tbuttonsMax3Lines\tcompleteWarningPresent\tbodyScrollReach\tbuttonLines\tspacingDp\tbuttonsWholeWords\tbuttonSplits\tbannerText", tsv);
        append("b-listeners.tsv", "locale\tprofile\tdialog\tvariant\tbutton\ttext\trecorded\tok", listeners);
    }

    static String name(String which, int id) { return which + " button " + id; }

    static String bRow(String name, String variant, AppearanceActivity host, View decor, String which, float d, int h, int natural) {
        final LinearLayout actions = decor.findViewById(R.id.dialog_actions);
        final LinearLayout banner = decor.findViewById(R.id.consent_warning);
        final boolean pinned = banner.getParent() == actions;
        final TextView lead = ViewerShortLayoutProbeHostTest.lastText(banner);
        final int bannerH = banner.getHeight() + (banner.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m.topMargin + m.bottomMargin : 0);
        final int actionsOnly = actions.getHeight() - (pinned ? bannerH : 0);
        final android.widget.ScrollView body = (android.widget.ScrollView) decor.findViewById(R.id.parentPanel).getParent();
        final View column = (View) actions.getParent();
        final boolean constrained = decor.getMeasuredHeight() >= h - 1;
        final int room = constrained ? h - (decor.getMeasuredHeight() - column.getHeight()) : -1;
        final int need = natural + (pinned ? 0 : bannerH); // actions + banner, unconstrained
        final boolean prodRule = room < 0 || need <= room - Math.max(room / 4, Math.round(96 * d));
        final String fit96 = String.valueOf(room < 0 || need <= room - Math.round(96 * d)), fit64 = String.valueOf(room < 0 || need <= room - Math.round(64 * d)),
                fit48 = String.valueOf(room < 0 || need <= room - Math.round(48 * d)), fit0 = String.valueOf(room < 0 || need <= room);
        final View content = body.getChildAt(0);
        final View title = decor.findViewById(R.id.alertTitle);
        final boolean titleIn = ViewerCycle10HostTest.within(content, title) + title.getHeight() <= body.getHeight();
        final TextView firstBody = firstBodyText(decor.findViewById(R.id.customPanel), banner);
        final boolean firstLineIn = firstBody != null && firstBody.getLayout() != null
                && ViewerCycle10HostTest.within(content, firstBody) + firstBody.getTotalPaddingTop() + firstBody.getLayout().getLineBottom(0) <= body.getHeight();
        final boolean bannerIn = pinned && ViewerCycle10HostTest.within(decor, banner) + banner.getHeight() <= decor.getHeight();
        boolean buttonsIn = true, complete = true, min48 = true, max3 = true, wholeButtons = true;
        final StringBuilder lines = new StringBuilder(), texts = new StringBuilder();
        for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            final TextView b = decor.findViewById(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            buttonsIn &= ViewerCycle10HostTest.within(decor, b) + b.getHeight() <= decor.getHeight();
            final android.text.Layout l = b.getLayout();
            final String t = b.getText().toString();
            boolean whole = l != null && l.getLineEnd(l.getLineCount() - 1) == t.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
            for (int k = 0; whole && k < l.getLineCount(); k++) whole = l.getEllipsisCount(k) == 0;
            complete &= whole;
            min48 &= b.getHeight() >= Math.round(48 * d) && b.getWidth() >= Math.round(48 * d);
            max3 &= l != null && l.getLineCount() <= 3;
            lines.append(lines.length() == 0 ? "" : "/").append(l == null ? 0 : l.getLineCount());
            texts.append(texts.length() == 0 ? "" : " | ");
            for (int k = 0; l != null && k < l.getLineCount(); k++) {
                final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
                texts.append(k == 0 ? "" : "|").append(t, s0, e0);
                // a break inside a word (not at a space and not after a hyphen already in the text) is a mid-word break
                if (k < l.getLineCount() - 1 && e0 > 0 && e0 < t.length() && !Character.isWhitespace(t.charAt(e0 - 1)) && !Character.isWhitespace(t.charAt(e0)) && t.charAt(e0 - 1) != '-') wholeButtons = false;
            }
        }
        final StringBuilder all = new StringBuilder();
        ViewerShortLayoutProbeHostTest.collect(decor, all);
        final String text = all.toString().replace('\u00A0', ' ').replace("\u200B", "").replace("\u2060", "").replace("\u00AD", "");
        boolean present = true;
        for (String sentence : host.getString(ViewerShortLayoutProbeHostTest.completeWarning(which)).split("(?<=\\.) ")) present &= text.contains(sentence.trim());
        final int range = Math.max(0, content.getHeight() - body.getHeight());
        body.scrollTo(0, range);
        final boolean reach = body.getScrollY() == range;
        body.scrollTo(0, 0);
        return String.join("\t", name, variant, String.valueOf(pinned), String.valueOf(lead.getLineCount()), String.valueOf(bannerH), String.valueOf(actionsOnly),
                String.valueOf(body.getHeight()), String.valueOf(room), String.valueOf(need), String.valueOf(room < 0 ? -1 : room - need), String.valueOf(prodRule), fit96, fit64, fit48, fit0, String.valueOf(titleIn), String.valueOf(firstLineIn),
                String.valueOf(bannerIn), String.valueOf(buttonsIn), String.valueOf(complete), String.valueOf(min48), String.valueOf(max3), String.valueOf(present), String.valueOf(reach),
                lines.toString(), spacing(decor, d), String.valueOf(wholeButtons), texts.toString(), lead.getText().toString());
    }

    /** Body-end to banner / banner to first action / action gaps / bottom, in dp (as laid out). */
    static String spacing(View decor, float d) {
        final LinearLayout actions = decor.findViewById(R.id.dialog_actions);
        final View banner = decor.findViewById(R.id.consent_warning), panel = decor.findViewById(R.id.buttonPanel), parent = decor.findViewById(R.id.parentPanel);
        final StringBuilder out = new StringBuilder();
        final boolean pinned = banner.getParent() == actions;
        out.append("bodyEnd").append(Math.round(parent.getPaddingBottom() / d));
        if (pinned) out.append(" +bannerTop").append(Math.round(((ViewGroup.MarginLayoutParams) banner.getLayoutParams()).topMargin / d));
        out.append(" panelTop").append(Math.round(panel.getPaddingTop() / d)).append(" gaps");
        boolean first = true;
        for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            final View b = decor.findViewById(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            if (!first) out.append(Math.round(((ViewGroup.MarginLayoutParams) b.getLayoutParams()).topMargin / d)).append(',');
            first = false;
        }
        out.append(" bottom").append(Math.round(actions.getPaddingBottom() / d));
        return out.toString();
    }

    static TextView firstBodyText(View view, View skip) {
        if (view == null || view == skip || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView t && !(view instanceof Button) && t.getText().length() > 0) return t;
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final TextView found = firstBodyText(g.getChildAt(i), skip); if (found != null) return found; }
        return null;
    }

    // ================================================================ E "Open online?" (Zorro), production Links controller

    static final String[] E_VARIANTS = {"cur", "v4i", "v4g", "v4", "v4-A", "v4-mw", "v4-A-mw", "v4-A-mw-S", "v4-A-mw-S-C", "v4-A-mw-S-C-o", "v4-A-mw-S-C-o-x", "v4-A-mw-S-C-o-x2"};

    @Test public void eOpenOnlineEnglish() throws Exception { eOpen("en", Appearance.Mode.DARK, 2); }
    @Test public void eOpenOnlineCzech() throws Exception { eOpen("cs", Appearance.Mode.DARK, 0); }
    @Test public void eOpenOnlineSpanish() throws Exception { eOpen("es", Appearance.Mode.DARK, 0); }
    @Test public void eOpenOnlineRussian() throws Exception { eOpen("ru", Appearance.Mode.LIGHT, 1); }

    static void eMutate(android.app.Dialog dialog, AppearanceActivity host, String variant, String locale) {
        if (variant.equals("cur")) return;
        final View decor = dialog.getWindow().getDecorView();
        final float d = host.getResources().getDisplayMetrics().density;
        final TextView label = decor.findViewById(R.id.archive_confirm_choice);
        final LinearLayout row = (LinearLayout) label.getParent();
        final boolean icon = !variant.equals("v4g"), gap = !variant.equals("v4i");
        if (icon) { // V4 icon: E's label-icon token e_icon_inline (20sp) instead of a fixed 24dp box (original screen_archive_open_online)
            final View info = row.getChildAt(0);
            final int size = Math.round(host.getResources().getDimension(R.dimen.e_icon_inline));
            final ViewGroup.LayoutParams ip = info.getLayoutParams();
            ip.width = size; ip.height = size;
            info.setLayoutParams(ip);
        }
        if (gap) { // V4 gap: original soft 2dp divider and 14dp divider-to-actions (production: e_ink, 6dp)
            final View divider = decor.findViewById(R.id.consent_actions_divider);
            if (divider != null) divider.setBackgroundColor(host.getColor(R.color.e_outline_soft));
            final View flow = decor.findViewWithTag("e_button_flow");
            if (flow != null && flow.getLayoutParams() instanceof ViewGroup.MarginLayoutParams fp) { fp.topMargin = Math.round(14 * d); flow.setLayoutParams(fp); }
        }
        if (variant.contains("-A")) ((TextView) dialog.findViewById(android.R.id.button1)).setText(OPEN.get(locale));
        if (variant.contains("mw")) for (int id : new int[] {android.R.id.button1, android.R.id.button2}) {
            // DEVIATION: the original's 148dp minimum button width is dropped (width = content, still >= 48dp target; 52dp height kept)
            final TextView b = dialog.findViewById(id);
            b.setMinWidth(0); b.setMinimumWidth(Math.round(48 * d));
        }
        if (variant.contains("-S")) label.setText(ViewerShortLayoutProbeHostTest.SHORT_INTRO.get(locale).replace(" \u00B7 ", "\u00A0\u00B7 ")); // NBSP before the separator: the dot never starts a line
        if (variant.contains("-C")) {
            if (decor.findViewById(R.id.alertTitle) instanceof TextView title) title.setGravity(Gravity.CENTER_HORIZONTAL);
            if (decor.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(Gravity.CENTER_HORIZONTAL);
            // icon + label centered as ONE group; the label is narrowed to its longest line after measurement (tightWrap) so the icon stays at the first line
            final LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) row.getLayoutParams();
            rp.width = ViewGroup.LayoutParams.WRAP_CONTENT; rp.gravity = Gravity.CENTER_HORIZONTAL;
            row.setLayoutParams(rp);
            final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) label.getLayoutParams();
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT; lp.weight = 0;
            label.setLayoutParams(lp);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
        }
        if (variant.contains("-o")) { // E original card chrome (screen_archive_open_online): 18dp top/bottom (production 20/16); the 16dp card margins are applied as the window width
            final View panel = decor.findViewById(R.id.parentPanel);
            panel.setPadding(panel.getPaddingLeft(), Math.round(18 * d), panel.getPaddingRight(), panel.getPaddingBottom());
            final View actions = decor.findViewById(R.id.dialog_actions);
            actions.setPadding(actions.getPaddingLeft(), actions.getPaddingTop(), actions.getPaddingRight(), Math.round(18 * d));
        }
        if (variant.endsWith("-x") || variant.endsWith("-x2")) { // DEVIATION: button side padding 18 -> 12dp (-x2: 10dp), icon padding 8 -> 4dp, chip spacing 10 -> 8dp
            final int side = variant.endsWith("-x2") ? 10 : 12;
            for (int id : new int[] {android.R.id.button1, android.R.id.button2}) {
                final MaterialButton b = (MaterialButton) dialog.findViewById(id);
                b.setPadding(Math.round(side * d), b.getPaddingTop(), Math.round(side * d), b.getPaddingBottom());
                b.setIconPadding(Math.round(4 * d));
            }
            if (decor.findViewWithTag("e_button_flow") instanceof com.google.android.material.chip.ChipGroup flow) flow.setChipSpacingHorizontal(Math.round(8 * d));
        }
    }

    /** EXPERIMENTAL helper for the centered group: after a measure, narrow a wrapped label to its longest drawn line (as a tight-wrapping TextView would). */
    static void tightWrap(View decor) {
        final TextView label = decor.findViewById(R.id.archive_confirm_choice);
        final android.text.Layout l = label.getLayout();
        if (l == null || l.getLineCount() < 2) return;
        float max = 0;
        for (int k = 0; k < l.getLineCount(); k++) max = Math.max(max, l.getLineWidth(k));
        final ViewGroup.LayoutParams lp = label.getLayoutParams();
        lp.width = (int) Math.ceil(max) + label.getTotalPaddingLeft() + label.getTotalPaddingRight() + 1;
        label.setLayoutParams(lp);
    }

    private void eOpen(String locale, Appearance.Mode mode, int imageSet) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "e-open");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final String longUrl = ActualViewerSceneHostTest.LONG_URL, i2p = "http://stats.i2p/cgi-bin/newhosts.cgi", first = "https://example.invalid/synthetic-one";
        final byte[] html = ("<!doctype html><html><body><a href=\"" + first + "\">One</a><a href=\"" + i2p + "\">I2P</a><a href=\"" + longUrl + "\">Long</a><a href=\"" + ONION + "\">Onion</a></body></html>")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        // link name, tor viewer, list position, destination, host
        final Object[][] links = {{"torViewer-ordinary", true, 0, first, "example.invalid"}, {"torViewer-onion", true, 3, ONION, ONION.substring(8, ONION.length() - 1)},
                {"direct-i2p", false, 1, i2p, "stats.i2p"}, {"torViewer-long", true, 2, longUrl, "very-long-subdomain-name.example.invalid"}};
        final StringBuilder tsv = new StringBuilder(), listeners = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.ZORRO).mode(mode)));
            final var activity = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = activity.get();
                final float d = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                for (Object[] link : links) for (String variant : E_VARIANTS) {
                    final List<String> opened = new ArrayList<>();
                    final android.app.Dialog dialog = openE(host, (boolean) link[1], (int) link[2], html, opened);
                    eMutate(dialog, host, variant, locale);
                    final View decor = dialog.getWindow().getDecorView();
                    decor.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                    final int window = variant.contains("-o") ? w - Math.round(32 * d) : w - 96; // -o: E's original 16dp card margins (otherwise the cycle-10 host window, 24dp each side)
                    ViewerShortLayoutProbeHostTest.settle(decor, window, h);
                    if (variant.contains("-C")) { tightWrap(decor); ViewerShortLayoutProbeHostTest.settle(decor, window, h); }
                    final String name = "e__" + locale + "-" + mode.name().toLowerCase() + "__" + PROFILE_NAMES[p] + "__" + link[0] + "__" + variant;
                    final String row = eRow(name, variant, host, decor, (String) link[3], (String) link[4], d);
                    tsv.append(row).append('\n');
                    System.out.println(row);
                    final boolean main = variant.equals("cur") || variant.equals("v4") || variant.equals("v4-A-mw-S-C") || variant.equals("v4-A-mw-S-C-o-x") || variant.equals("v4-A-mw-S-C-o-x2");
                    final boolean image = switch (imageSet) {
                        case 2 -> link[0].equals("torViewer-ordinary") ? !variant.equals("v4i") && !variant.equals("v4g") : p == 3 && (variant.equals("cur") || variant.equals("v4-A-mw-S-C-o") || variant.equals("v4-A-mw-S-C-o-x2"));
                        case 1 -> link[0].equals("torViewer-ordinary") && main;
                        default -> link[0].equals("torViewer-ordinary") && p == 3 && main;
                    };
                    if (image) ViewerShortLayoutProbeHostTest.draw(decor, host, w, h, new File(frames, name + ".png"));
                    // listeners: on the most-mutated variant, the route choice and Open/Cancel keep their production behaviour
                    if (variant.equals("v4-A-mw-S-C-o-x") && (p == 0 || p == 3)) {
                        final String result = eListeners(dialog, decor, (String) link[0], (String) link[3], opened, host);
                        listeners.append(String.join("\t", locale, PROFILE_NAMES[p], (String) link[0], variant, result)).append('\n');
                        System.out.println("LISTENER\t" + result);
                    }
                    if (dialog.isShowing()) dialog.dismiss();
                    ShadowLooper.idleMainLooper();
                }
            } finally { activity.pause().stop().destroy(); }
        }
        append("e-open.tsv", "name\tvariant\tbodyViewport\tlabelLines\tlabelLineStartsWithDot\ticonToTextDp\tgroupCenterOffsetDp\ttitleBottom\tkindBottom\turlFirstLineBottom\turlLinesVisible\turlLines\thostVisible\thostLineBottom\trouteBottom\trouteInView\troutePara\tchoices\tchoicesInView\tactionsH\tactionsOneRow\tbuttonsH_dp\tbuttonsW_dp\tbuttonsMin52dp\tbuttonsComplete\tbuttonsInView\tdividerToActionsDp\tendClearanceDp\trouteReachedByScroll\texactUrlSelectable\tfreshGetInBody\tbuttons\tlabel", tsv);
        append("e-listeners.tsv", "locale\tprofile\tlink\tvariant\tresult", listeners);
    }

    static android.app.Dialog openE(AppearanceActivity host, boolean tor, int chosen, byte[] html, List<String> opened) throws Exception {
        final var button = new MaterialButton(host);
        final var controller = new ArchiveLinksController(host, tor, () -> true, (url, policy) -> opened.add(url + " " + policy), button, new TextView(host));
        controller.replace(ArchiveDocument.read(new java.io.ByteArrayInputStream(html), () -> false));
        assertTrue(button.performClick());
        ShadowLooper.idleMainLooper();
        android.app.Dialog dialog = ShadowDialog.getLatestDialog();
        final android.widget.ListView list = ViewerCycle10HostTest.findList(dialog.getWindow().getDecorView());
        list.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
        list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
        list.performItemClick(list.getAdapter().getView(chosen, null, list), chosen, 0);
        ShadowLooper.idleMainLooper();
        return ShadowDialog.getLatestDialog();
    }

    /** Ordinary: choose Direct, then Open must launch DIRECT_HTTP; forced onion/I2P: Open launches their forced policy; a fresh dialog's Cancel opens nothing. */
    static String eListeners(android.app.Dialog dialog, View decor, String link, String destination, List<String> opened, AppearanceActivity host) throws Exception {
        final StringBuilder out = new StringBuilder();
        final View direct = decor.findViewById(R.id.archive_child_direct);
        if (link.endsWith("ordinary") || link.endsWith("long")) {
            assertNotNull("radios present for an ordinary link", direct);
            ((android.widget.RadioButton) direct).performClick(); // returns false (no OnClickListener); the RadioGroup's change listener is what matters
            assertTrue(((android.widget.RadioButton) direct).isChecked());
            out.append("chose Direct; ");
        } else assertNull("no route choice for a forced route", direct);
        assertTrue(decor.findViewById(android.R.id.button1).performClick());
        ShadowLooper.idleMainLooper();
        final String expected = link.endsWith("i2p") ? destination + " I2P_ONLY" : link.endsWith("onion") ? destination + " TOR_HTTP_AND_ONION" : destination + " DIRECT_HTTP";
        out.append("Open -> ").append(opened).append(" ok=").append(opened.size() == 1 && opened.get(0).equals(expected));
        assertEquals(List.of(expected), opened);
        return out.toString();
    }

    static String eRow(String name, String variant, AppearanceActivity host, View decor, String destination, String hostName, float d) {
        final ViewerUrlTextView message = ViewerCycle10HostTest.findOwner(decor);
        final android.widget.ScrollView body = (android.widget.ScrollView) decor.findViewById(R.id.parentPanel).getParent();
        final View content = body.getChildAt(0);
        final TextView label = decor.findViewById(R.id.archive_confirm_choice);
        final View row = (View) label.getParent(), info = ((ViewGroup) row).getChildAt(0);
        final View title = decor.findViewById(R.id.alertTitle), kind = decor.findViewById(R.id.archive_confirm_destination);
        final String text = message.getText().toString();
        final int destinationEnd = text.indexOf("\n\n"), routeEnd = ViewerPresentation.wellEnd(text);
        final android.text.Layout l = message.getLayout();
        final int messageTop = ViewerCycle10HostTest.within(content, message) + message.getTotalPaddingTop();
        final int window = body.getHeight();
        final int lastUrlLine = l.getLineForOffset(Math.max(0, destinationEnd - 1));
        int linesVisible = 0;
        for (int line = 0; line <= lastUrlLine; line++) if (messageTop + l.getLineBottom(line) <= window) linesVisible++;
        final int hostAt = text.indexOf(hostName);
        final int hostBottom = hostAt < 0 ? -1 : messageTop + l.getLineBottom(l.getLineForOffset(hostAt + hostName.length() - 1));
        final int routeBottom = routeEnd < 0 ? -1 : messageTop + l.getLineBottom(l.getLineForOffset(routeEnd - 1));
        final String routePara = routeEnd < 0 ? "" : text.substring(destinationEnd + 2, routeEnd).trim();
        final View choices = ViewerShortLayoutProbeHostTest.findRadioGroup(content);
        String choiceText = "none";
        if (choices instanceof ViewGroup g) {
            final StringBuilder c = new StringBuilder();
            for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i) instanceof android.widget.RadioButton r) c.append(c.length() == 0 ? "" : "|").append(r.getText()).append(r.isChecked() ? "*" : "");
            choiceText = c.toString();
        }
        final int choicesTop = choices == null ? -1 : ViewerCycle10HostTest.within(content, choices);
        final TextView b1 = decor.findViewById(android.R.id.button1), b2 = decor.findViewById(android.R.id.button2);
        final boolean oneRow = ViewerCycle10HostTest.within(decor, b1) == ViewerCycle10HostTest.within(decor, b2);
        boolean min52 = true, complete = true, buttonsIn = true;
        final StringBuilder hs = new StringBuilder(), ws = new StringBuilder();
        for (TextView b : new TextView[] {b1, b2}) {
            final android.text.Layout bl = b.getLayout();
            boolean whole = bl != null && bl.getLineEnd(bl.getLineCount() - 1) == b.getText().length();
            for (int k = 0; whole && k < bl.getLineCount(); k++) whole = bl.getEllipsisCount(k) == 0;
            complete &= whole;
            min52 &= b.getHeight() >= Math.round(52 * d) && b.getWidth() >= Math.round(48 * d);
            buttonsIn &= ViewerCycle10HostTest.within(decor, b) + b.getHeight() <= decor.getHeight();
            hs.append(hs.length() == 0 ? "" : "/").append(Math.round(b.getHeight() / d));
            ws.append(ws.length() == 0 ? "" : "/").append(Math.round(b.getWidth() / d)).append(bl == null ? "" : "(" + bl.getLineCount() + "l)");
        }
        final View actions = decor.findViewById(R.id.dialog_actions), divider = decor.findViewById(R.id.consent_actions_divider);
        final int dividerGap = divider == null ? -1 : ViewerCycle10HostTest.within(decor, b1) - (ViewerCycle10HostTest.within(decor, divider) + divider.getHeight());
        // horizontal clearance between the body's right edge (where the scrollbar is drawn) and the message's text area
        final int messageRight = xWithin(body, message) + message.getWidth() - message.getTotalPaddingRight();
        final int clearance = body.getWidth() - messageRight;
        final android.text.Layout ll = label.getLayout();
        boolean dotStart = false;
        for (int k = 1; ll != null && k < ll.getLineCount(); k++) dotStart |= text(label, ll, k).trim().startsWith("·");
        final float iconGap = ll == null ? -1 : (xWithin(row, label) + label.getTotalPaddingLeft() + ll.getLineLeft(0) - (info.getLeft() + info.getWidth())) / d;
        final View parent = (View) row.getParent();
        final float groupOffset = ((xWithin(parent, row) + row.getWidth() / 2f) - (parent.getPaddingLeft() + (parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight()) / 2f)) / d;
        final int wanted = Math.max(0, routeBottom - window);
        body.scrollTo(0, wanted);
        final boolean reached = body.getScrollY() == wanted;
        body.scrollTo(0, 0);
        final String canonical = ViewerUrlBreaks.canonicalOf(message);
        final boolean exact = canonical.startsWith(destination + "\n\n") && message.isTextSelectable();
        return String.join("\t", name, variant, String.valueOf(window), String.valueOf(ll == null ? 0 : ll.getLineCount()), String.valueOf(dotStart), String.format(java.util.Locale.ROOT, "%.1f", iconGap),
                String.format(java.util.Locale.ROOT, "%.1f", groupOffset), String.valueOf(ViewerCycle10HostTest.within(content, title) + title.getHeight()),
                String.valueOf(ViewerCycle10HostTest.within(content, kind) + kind.getHeight()), String.valueOf(messageTop + l.getLineBottom(0)), String.valueOf(linesVisible),
                String.valueOf(lastUrlLine + 1), String.valueOf(hostBottom >= 0 && hostBottom <= window), String.valueOf(hostBottom), String.valueOf(routeBottom),
                String.valueOf(routeBottom >= 0 && routeBottom <= window), routePara.replace('\n', ' '), choiceText,
                String.valueOf(choices == null ? "n/a" : choicesTop + choices.getHeight() <= window), String.valueOf(actions.getHeight()), String.valueOf(oneRow), hs.toString(), ws.toString(),
                String.valueOf(min52), String.valueOf(complete), String.valueOf(buttonsIn), String.valueOf(dividerGap < 0 ? -1 : Math.round(dividerGap / d)), String.valueOf(Math.round(clearance / d)),
                String.valueOf(reached), String.valueOf(exact), String.valueOf(canonical.contains("GET")), b1.getText() + " | " + b2.getText(), label.getText().toString());
    }

    static String text(TextView t, android.text.Layout l, int line) { return t.getText().subSequence(l.getLineStart(line), l.getLineEnd(line)).toString(); }

    static int xWithin(View root, View view) { int x = 0; for (View v = view; v != root && v != null; v = (View) v.getParent()) x += v.getLeft(); return x; }

    // ================================================================ B debugger bar: equal columns (the original's row of four)

    @Test public void bDebuggerBarAllLocales() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "b-bar");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final int[][] cells = {{411, 891, 100}, {411, 891, 200}, {320, 480, 100}, {320, 480, 200}, {900, 600, 200}};
        final String[] cellNames = {"phone-100", "phone-200", "compact-100", "compact-200", "wide-200"};
        final int[] ids = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};
        final StringBuilder tsv = new StringBuilder();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) for (int c = 0; c < cells.length; c++) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + cells[c][0] + "dp-h" + cells[c][1] + "dp-" + (cells[c][0] > cells[c][1] ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(cells[c][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float d = host.getResources().getDisplayMetrics().density;
                final int pane = Math.round((cells[c][0] >= 600 ? 400 : cells[c][0]) * d);
                final String[] cur = {host.getString(R.string.step_oldest), host.getString(R.string.drop_oldest), host.getString(R.string.run_all), host.getString(R.string.reload).trim()};
                final String[] runName = {host.getString(R.string.debug_prompt_run)};
                for (String set : locale.equals("cs") ? new String[] {"cur", "N", "N2"} : new String[] {"cur", "N"}) for (String spacing : new String[] {"prod", "tight"}) for (String arrangement : new String[] {"production", "row"}) {
                    final String[] labels = set.equals("cur") ? cur : set.equals("N2") ? CS_N2 : BAR_NEXT.get(locale);
                    final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                    host.setContentView(root);
                    final LinearLayout bar = root.findViewById(R.id.inspector_command_bar);
                    for (int i = 0; i < 4; i++) {
                        final TextView b = root.findViewById(ids[i]);
                        b.setText(labels[i]);
                        // accessible name: the visible label (label-in-name), Run keeps the complete "Run all, debug off" phrase
                        b.setContentDescription(i == 2 ? runName[0] : labels[i]);
                        if (spacing.equals("tight")) { // DEVIATION: bar side padding 4->0dp, button margins 3->1dp, button side padding 2->0dp
                            b.setPadding(0, b.getPaddingTop(), 0, b.getPaddingBottom());
                            final ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) b.getLayoutParams();
                            m.setMargins(Math.round(d), Math.round(3 * d), Math.round(d), Math.round(3 * d));
                            b.setLayoutParams(m);
                        }
                    }
                    if (spacing.equals("tight")) bar.setPadding(0, bar.getPaddingTop(), 0, bar.getPaddingBottom());
                    ViewerPresentation.syncInspectorBar(root);
                    bar.setVisibility(View.VISIBLE);
                    ViewerShortLayoutProbeHostTest.measureBar(bar, pane);
                    ViewerPresentation.syncInspectorBar(root);
                    bar.setVisibility(View.VISIBLE);
                    ViewerShortLayoutProbeHostTest.measureBar(bar, pane);
                    final String production = bar.getOrientation() == LinearLayout.HORIZONTAL ? "one-row" : "2x2";
                    if (arrangement.equals("row") && production.equals("2x2")) equalRow(bar, ids);
                    if (arrangement.equals("row") && production.equals("one-row")) continue; // identical to the production row
                    ViewerShortLayoutProbeHostTest.measureBar(bar, pane);
                    final boolean row = bar.getOrientation() == LinearLayout.HORIZONTAL;
                    final StringBuilder lines = new StringBuilder(), deficits = new StringBuilder();
                    boolean complete = true, whole = true, pills = true, targets = true, max2 = true, labelInName = true;
                    for (int i = 0; i < 4; i++) {
                        final MaterialButton b = root.findViewById(ids[i]);
                        final android.text.Layout l = b.getLayout();
                        final String t = b.getText().toString();
                        boolean ok = l != null && l.getLineEnd(l.getLineCount() - 1) == t.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
                        for (int k = 0; ok && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
                        complete &= ok;
                        final StringBuilder split = new StringBuilder();
                        for (int k = 0; l != null && k < l.getLineCount(); k++) {
                            final int s = l.getLineStart(k), e = l.getLineEnd(k);
                            split.append(k == 0 ? "" : "|").append(t, s, e);
                            if (k < l.getLineCount() - 1 && e > 0 && e < t.length() && !Character.isWhitespace(t.charAt(e - 1)) && !Character.isWhitespace(t.charAt(e))) whole = false;
                        }
                        max2 &= l != null && l.getLineCount() <= 2;
                        lines.append(i == 0 ? "" : " ; ").append(l == null ? 0 : l.getLineCount()).append(":[").append(split.toString().trim()).append(']');
                        final int room = b.getWidth() - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight();
                        final int word = ViewerWordRow.longestWord(b);
                        deficits.append(i == 0 ? "" : "/").append(Math.round((word - room) / d));
                        final android.graphics.drawable.Drawable top = b.getCompoundDrawablesRelative()[1];
                        if (top != null) pills &= top.getBounds().width() <= b.getWidth() + 1;
                        targets &= b.getWidth() >= Math.round(48 * d) && b.getHeight() >= Math.round(48 * d);
                        labelInName &= b.getContentDescription() != null && b.getContentDescription().toString().toLowerCase(java.util.Locale.ROOT).startsWith(t.toLowerCase(java.util.Locale.ROOT));
                    }
                    // smallest horizontal gap between the drawn texts of neighbouring commands in the same row (labels must not run together)
                    float minGap = Float.MAX_VALUE;
                    for (int i = 0; row && i < 3; i++) {
                        final MaterialButton a = root.findViewById(ids[i]), n = root.findViewById(ids[i + 1]);
                        final android.text.Layout la = a.getLayout(), ln = n.getLayout();
                        if (la == null || ln == null) continue;
                        float right = -Float.MAX_VALUE, left = Float.MAX_VALUE;
                        for (int k = 0; k < la.getLineCount(); k++) right = Math.max(right, la.getLineRight(k));
                        for (int k = 0; k < ln.getLineCount(); k++) left = Math.min(left, ln.getLineLeft(k));
                        final float gap = (xWithin(bar, n) + n.getTotalPaddingLeft() + left) - (xWithin(bar, a) + a.getTotalPaddingLeft() + right);
                        minGap = Math.min(minGap, gap / d);
                    }
                    final String name = "bar__" + locale + "__" + cellNames[c] + "__" + set + "__" + spacing + "__" + arrangement;
                    final MaterialButton step = root.findViewById(ids[0]);
                    final String rowText = String.join("\t", name, set, spacing, arrangement, production, row ? "one-row" : "2x2", String.valueOf(complete), String.valueOf(whole),
                            String.valueOf(max2), String.valueOf(pills), String.valueOf(targets), String.valueOf(labelInName), String.valueOf(Math.round(step.getWidth() / d)),
                            String.valueOf(bar.getMeasuredHeight()), deficits.toString(), minGap == Float.MAX_VALUE ? "n/a" : String.format(java.util.Locale.ROOT, "%.1f", minGap), lines.toString(), String.join(" / ", labels));
                    tsv.append(rowText).append('\n');
                    System.out.println(rowText);
                    ViewerShortLayoutProbeHostTest.drawBar(bar, host, pane, new File(frames, name + ".png"));
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("b-bar.tsv", "name\tset\tspacing\tarrangement\tproductionDecision\tdrawn\tcompleteLabels\twholeWords\tmax2Lines(original)\tpillsInColumns\ttargets48dp\tlabelInName\tcolumnDp\tbarH\tlongestWordMinusRoomDp\tminLabelGapDp\tlines\tlabels", tsv);
    }

    /** The same four views (ids, order, listeners) in one row of equal weighted columns, as the original's row of four. */
    static void equalRow(LinearLayout bar, int[] ids) {
        final View[] commands = new View[4];
        final ViewGroup.MarginLayoutParams[] params = new ViewGroup.MarginLayoutParams[4];
        for (int i = 0; i < 4; i++) { commands[i] = bar.findViewById(ids[i]); params[i] = (ViewGroup.MarginLayoutParams) commands[i].getLayoutParams(); }
        for (View v : commands) if (v.getParent() instanceof ViewGroup parent) parent.removeView(v);
        bar.removeAllViews();
        bar.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 4; i++) {
            final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.setMargins(params[i].leftMargin, params[i].topMargin, params[i].rightMargin, params[i].bottomMargin);
            bar.addView(commands[i], p);
        }
    }

    static synchronized void append(String file, String header, StringBuilder rows) throws Exception {
        assertTrue(OUT.isDirectory() || OUT.mkdirs());
        final File f = new File(OUT, file);
        final boolean fresh = !f.exists();
        try (var writer = new FileWriter(f, true)) { if (fresh) writer.write(header + "\n"); writer.write(rows.toString()); }
    }
}
