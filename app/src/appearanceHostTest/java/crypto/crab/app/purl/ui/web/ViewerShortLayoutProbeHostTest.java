package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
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
 * P-054 DISPOSABLE INVESTIGATION PROBE (2026-10-27), not a production test. Measures, with the PRODUCTION dialog builders/decorators and the
 * production Links controller, CURRENT vs SHORTER (original alignment) vs SHORTER CENTERED Viewer compositions, and the B debugger bar with
 * current vs candidate labels and non-equal columns. Every prototype is a host-side mutation applied after the production code has built the
 * dialog/bar; nothing in app/src/main changes. The short warning/label wordings are UNAPPROVED proposals. Metrics are printed and written to
 * build/viewer-short-probe/*.tsv; frames are written there as PNG.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerShortLayoutProbeHostTest {
    static final File OUT = new File("build/viewer-short-probe");
    static final int[][] PROFILES = {{411, 891, 100}, {411, 891, 200}, {320, 480, 100}, {320, 480, 200}};
    static final String[] PROFILE_NAMES = {"phone-100", "phone-200", "compact-100", "compact-200"};

    // UNAPPROVED proposed short pinned warnings (B). The complete existing warning stays in the body.
    static final Map<String, String[]> SHORT_WARNING = Map.of(
            // tor, i2p, onion(DNS)
            "en", new String[] {"JavaScript may bypass Tor and expose your IP address.",
                    "JavaScript can expose extra network paths and identify you.",
                    "DNS warning: page hints can bypass Tor, even with JavaScript off."},
            "cs", new String[] {"JavaScript může obejít Tor a odhalit vaši IP adresu.",
                    "JavaScript může zpřístupnit další síťové cesty a identifikovat vás.",
                    "Upozornění na DNS: pokyny stránky mohou obejít Tor i bez JavaScriptu."},
            "es", new String[] {"JavaScript puede eludir Tor y revelar tu dirección IP.",
                    "JavaScript puede exponer más rutas de red e identificarte.",
                    "Aviso de DNS: las sugerencias de la página pueden eludir Tor, incluso sin JavaScript."},
            "ru", new String[] {"JavaScript может обойти Tor и раскрыть ваш IP-адрес.",
                    "JavaScript может открыть иные сетевые пути и выдать вас.",
                    "Предупреждение о DNS: подсказки страницы могут обходить Tor и без JavaScript."});

    // Proposed shorter E intro label (ordinary clear label shortening; the fresh GET fact stays in the body).
    static final Map<String, String> SHORT_INTRO = Map.of("en", "Your choice · Not opened yet", "cs", "Vaše volba · Zatím neotevřeno",
            "es", "Tu elección · Aún sin abrir", "ru", "Ваш выбор · Пока не открыто");

    // Debugger bar candidate label sets: name, Step, Drop, Run all, Reload. "current" is read from resources.
    static final Map<String, String[][]> BAR = Map.of(
            "en", new String[][] {{"cand", "Step oldest", "Drop oldest", "Run all", "Reload"}},
            "cs", new String[][] {{"candA", "Krok prvního", "Zahodit první", "Spustit vše", "Obnovit"}},
            "es", new String[][] {{"candA", "Paso: primera", "Descartar primera", "Ejecutar todo", "Recargar"},
                    {"candB", "Pasar primera", "Quitar primera", "Ejecutar todo", "Recargar"},
                    {"candC", "Pasar primera", "Quitar primera", "Seguir todas", "Recargar"}},
            "ru", new String[][] {{"candA", "Шаг: первый", "Отбросить первый", "Запустить все", "Обновить"},
                    {"candB", "Шаг: первый", "Убрать первый", "Продолжить все", "Обновить"},
                    {"candC", "Шаг: первый", "Убрать первый", "Пустить все", "Обновить"}});

    // ---------------------------------------------------------------- B consent dialogs (Clear)

    @Test public void bConsentEnglish() throws Exception { bConsent("en", Appearance.Mode.LIGHT, true); }
    @Test public void bConsentCzech() throws Exception { bConsent("cs", Appearance.Mode.LIGHT, false); }
    @Test public void bConsentSpanish() throws Exception { bConsent("es", Appearance.Mode.LIGHT, false); }
    @Test public void bConsentRussian() throws Exception { bConsent("ru", Appearance.Mode.DARK, true); }

    static AlertDialog buildB(AppearanceActivity host, String which) {
        return switch (which) {
            case "js" -> ViewerPresentation.jsChoiceDialog(host, false, null, null, null, null);
            case "i2p-js" -> ViewerPresentation.jsChoiceDialog(host, true, null, null, null, null);
            case "onion" -> ViewerPresentation.onionDialog(host, "http://syntheticonionaddressexamplesyntheticonionaddressexample234567abcdefg.onion/x", null, null, null);
            default -> new AlertDialog.Builder(host).setTitle(R.string.native_forms_javascript)
                    .setView(ViewerPresentation.consentFacts(host, false, R.string.native_forms_javascript_explanation, host.getString(R.string.native_forms_javascript_explanation),
                            new int[] {R.drawable.b_ic_warning_s}, new int[] {which.endsWith("i2p") ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning}))
                    .setPositiveButton(R.string.native_forms_javascript, null).setNegativeButton(android.R.string.cancel, null).create();
        };
    }

    static int completeWarning(String which) {
        return switch (which) {
            case "js", "native-js-private" -> R.string.tor_javascript_warning;
            case "i2p-js", "native-js-private-i2p" -> R.string.i2p_javascript_warning;
            default -> R.string.tor_network_privacy_limits;
        };
    }

    /** SHORTER prototype: the pinned banner shows the short sentence; the complete existing warning is put back into the scrolling body as text. */
    static void shorten(AlertDialog dialog, AppearanceActivity host, String which, String locale) {
        final View decor = dialog.getWindow().getDecorView();
        final LinearLayout banner = decor.findViewById(R.id.consent_warning);
        final TextView lead = lastText(banner);
        final String[] s = SHORT_WARNING.get(locale);
        final String shortText = which.equals("onion") ? s[2] : which.contains("i2p") ? s[1] : s[0];
        final float density = host.getResources().getDisplayMetrics().density;
        switch (which) {
            case "js", "i2p-js" -> {
                // body: lead, secondary (+ banner home). Add the complete first sentence (the existing fact string) back as secondary text after the secondary paragraph.
                final LinearLayout body = decor.findViewById(R.id.consent_body);
                final TextView fact = new TextView(host);
                fact.setText(HistoricalJsChoiceCopy.text(host,which.equals("js") ? "js_choice_fact_tor" : "js_choice_fact_i2p"));
                fact.setTextSize(14);
                fact.setLineSpacing(0, 1.35f);
                fact.setTextColor(host.getColor(R.color.b_on_surface_variant));
                final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                params.topMargin = Math.round(8 * density);
                int at = 0;
                for (int i = 0; i < body.getChildCount(); i++) if (body.getChildAt(i) instanceof TextView && !(body.getChildAt(i) instanceof android.widget.Button)) at = i + 1;
                body.addView(fact, at, params);
            }
            case "native-js-private", "native-js-private-i2p" -> {
                // the fact row holds the warning's remainder; it holds the complete warning again
                final LinearLayout body = decor.findViewById(R.id.consent_body);
                for (int i = 0; i < body.getChildCount(); i++) if (body.getChildAt(i) instanceof LinearLayout row && row != banner) {
                    final TextView rest = lastText(row);
                    if (rest != null) rest.setText(completeWarning(which));
                }
            }
            default -> ((TextView) decor.findViewById(R.id.onion_note)).setText(R.string.tor_network_privacy_limits);
        }
        lead.setText(shortText);
    }

    static TextView lastText(ViewGroup group) {
        TextView found = null;
        if (group != null) for (int i = 0; i < group.getChildCount(); i++) if (group.getChildAt(i) instanceof TextView t) found = t;
        return found;
    }

    private void bConsent(String locale, Appearance.Mode mode, boolean allImages) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "b-consent");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final StringBuilder tsv = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                for (String which : new String[] {"js", "i2p-js", "native-js-private", "native-js-private-i2p", "onion"}) for (String variant : new String[] {"current", "shorter"}) {
                    final AlertDialog dialog = buildB(host, which);
                    final ViewerPresentation.Consent kind = which.endsWith("js") && !which.startsWith("native") ? ViewerPresentation.Consent.JS_CHOICE
                            : which.equals("onion") ? ViewerPresentation.Consent.ONION : ViewerPresentation.Consent.SCRIPT_EXPLANATION;
                    ViewerPresentation.consentIcon(dialog, host, false, kind);
                    ScreenCapturePolicy.showDialog(dialog, host);
                    ViewerPresentation.consentBody(dialog, host, false, kind);
                    if (variant.equals("shorter")) shorten(dialog, host, which, locale);
                    final View decor = dialog.getWindow().getDecorView();
                    settle(decor, w - 96, h);
                    final String name = "b__" + locale + "-" + mode.name().toLowerCase() + "__" + PROFILE_NAMES[p] + "__" + which + "__" + variant;
                    final String row = bMetrics(name, host, decor, which, density, h);
                    tsv.append(row).append('\n');
                    System.out.println(row);
                    final boolean image = allImages ? !(which.equals("native-js-private-i2p") && p != 3) : p == 3;
                    if (image) draw(decor, host, w, h, new File(frames, name + ".png"));
                    dialog.dismiss();
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("b-consent.tsv", "name\tpinned\tbannerLines\tbannerH\tactionsH\tbodyViewport\troom\tdecorH\twindow\truleLimitOk\twouldPin96dp\ttitleInFirstFrame\tbannerFirstFrame\tbuttonsInView\tcompleteWarningPresent\tbodyScrollRange\tbannerText", tsv);
    }

    static String bMetrics(String name, AppearanceActivity host, View decor, String which, float density, int h) {
        final ViewGroup actions = decor.findViewById(R.id.dialog_actions);
        final LinearLayout banner = decor.findViewById(R.id.consent_warning);
        final boolean pinned = ViewerCycle10HostTest.isIn(banner, actions);
        final TextView lead = lastText(banner);
        final int bannerH = banner.getHeight() + (banner.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m.topMargin + m.bottomMargin : 0);
        final int actionsOnly = actions.getHeight() - (pinned ? bannerH : 0);
        final android.widget.ScrollView body = (android.widget.ScrollView) decor.findViewById(R.id.parentPanel).getParent();
        final View column = (View) actions.getParent();
        final boolean constrained = decor.getMeasuredHeight() >= h - 1;
        final int room = constrained ? h - (decor.getMeasuredHeight() - column.getHeight()) : -1;
        final int reserve = Math.max(room / 4, Math.round(96 * density));
        final boolean ruleOk = room < 0 || actionsOnly + bannerH <= room - reserve;
        final boolean pin96 = room < 0 || actionsOnly + bannerH <= room - Math.round(96 * density);
        final View title = decor.findViewById(R.id.alertTitle);
        final int titleBottom = ViewerCycle10HostTest.within(body.getChildAt(0), title) + title.getHeight();
        final boolean titleIn = titleBottom <= body.getHeight();
        final String bannerFrame;
        if (pinned) bannerFrame = "pinned-visible";
        else {
            final int top = ViewerCycle10HostTest.within(body.getChildAt(0), banner);
            bannerFrame = top + banner.getHeight() <= body.getHeight() ? "in-body-visible" : top < body.getHeight() ? "in-body-partly(" + (body.getHeight() - top) + "px)" : "in-body-NOT-visible(top " + top + " vs " + body.getHeight() + ")";
        }
        boolean buttonsIn = true;
        for (int id : new int[] {android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
            final View b = decor.findViewById(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            buttonsIn &= ViewerCycle10HostTest.within(decor, b) + b.getHeight() <= decor.getHeight();
        }
        // every sentence of the complete existing warning is drawn somewhere in the dialog's text
        final StringBuilder all = new StringBuilder();
        collect(decor, all);
        final String text = all.toString().replace(' ', ' ').replace("​", "").replace("⁠", "").replace("­", "");
        final String complete = host.getString(completeWarning(which));
        boolean present = true;
        for (String sentence : complete.split("(?<=\\.) ")) present &= text.contains(sentence.trim());
        final int range = Math.max(0, body.getChildAt(0).getHeight() - body.getHeight());
        return String.join("\t", name, String.valueOf(pinned), String.valueOf(lead.getLineCount()), String.valueOf(bannerH), String.valueOf(actionsOnly),
                String.valueOf(body.getHeight()), String.valueOf(room), String.valueOf(decor.getMeasuredHeight()), String.valueOf(h), String.valueOf(ruleOk), String.valueOf(pin96),
                String.valueOf(titleIn), bannerFrame, String.valueOf(buttonsIn), String.valueOf(present), String.valueOf(range), lead.getText().toString());
    }

    static void collect(View view, StringBuilder out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView t && !(view instanceof android.widget.Button)) out.append(t.getText()).append(' ');
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
    }

    // ---------------------------------------------------------------- E Open online (Zorro), production Links controller

    @Test public void eOpenOnlineEnglish() throws Exception { eOpen("en", Appearance.Mode.DARK, 2); }
    @Test public void eOpenOnlineCzech() throws Exception { eOpen("cs", Appearance.Mode.DARK, 0); }
    @Test public void eOpenOnlineSpanish() throws Exception { eOpen("es", Appearance.Mode.DARK, 0); }
    @Test public void eOpenOnlineRussian() throws Exception { eOpen("ru", Appearance.Mode.LIGHT, 1); }

    static void eVariant(android.app.Dialog dialog, AppearanceActivity host, String variant, String locale) {
        if (variant.equals("current")) return;
        final View decor = dialog.getWindow().getDecorView();
        final float density = host.getResources().getDisplayMetrics().density;
        final TextView label = decor.findViewById(R.id.archive_confirm_choice);
        final LinearLayout row = (LinearLayout) label.getParent();
        // V4 (experimental, disclosed): E label icon at the design's sp token; original soft divider and ~14dp spacing above the actions
        final View info = row.getChildAt(0);
        final int icon = Math.round(host.getResources().getDimension(R.dimen.e_icon_inline));
        final ViewGroup.LayoutParams ip = info.getLayoutParams();
        ip.width = icon; ip.height = icon;
        info.setLayoutParams(ip);
        final View divider = decor.findViewById(R.id.consent_actions_divider);
        if (divider != null) divider.setBackgroundColor(host.getColor(R.color.e_outline_soft));
        final View flow = decor.findViewWithTag("e_button_flow");
        if (flow != null && flow.getLayoutParams() instanceof ViewGroup.MarginLayoutParams fp) { fp.topMargin = Math.round(14 * density); flow.setLayoutParams(fp); }
        if (variant.equals("v4")) return;
        label.setText(SHORT_INTRO.get(locale));
        if (variant.equals("centered")) {
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) label.getLayoutParams();
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT; lp.weight = 0;
            label.setLayoutParams(lp);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            if (decor.findViewById(R.id.alertTitle) instanceof TextView title) title.setGravity(Gravity.CENTER_HORIZONTAL);
            if (decor.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(Gravity.CENTER_HORIZONTAL);
        }
    }

    private void eOpen(String locale, Appearance.Mode mode, int imageSet) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "e-open");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final String longUrl = ActualViewerSceneHostTest.LONG_URL, i2p = "http://stats.i2p/cgi-bin/newhosts.cgi", first = "https://example.invalid/synthetic-one";
        final byte[] html = ("<!doctype html><html><body><a href=\"" + first + "\">One</a><a href=\"" + i2p + "\">I2P</a><a href=\"" + longUrl + "\">Long</a></body></html>")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        final StringBuilder tsv = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.ZORRO).mode(mode)));
            final var activity = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = activity.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * density), h = Math.round(PROFILES[p][1] * density);
                for (boolean tor : new boolean[] {true, false}) for (int chosen = 0; chosen < 3; chosen++) {
                    if (tor && chosen == 1) continue;
                    final String link = (tor ? "torViewer-" : "direct-") + (chosen == 0 ? "ordinary" : chosen == 1 ? "i2p" : "long");
                    final String destination = chosen == 0 ? first : chosen == 1 ? i2p : longUrl;
                    for (String variant : new String[] {"current", "v4", "shorter", "centered"}) {
                        final var links = new com.google.android.material.button.MaterialButton(host);
                        final var controller = new ArchiveLinksController(host, tor, () -> true, (url, policy) -> { }, links, new TextView(host));
                        controller.replace(ArchiveDocument.read(new java.io.ByteArrayInputStream(html), () -> false));
                        assertTrue(links.performClick());
                        ShadowLooper.idleMainLooper();
                        android.app.Dialog dialog = ShadowDialog.getLatestDialog();
                        final android.widget.ListView list = ViewerCycle10HostTest.findList(dialog.getWindow().getDecorView());
                        list.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST));
                        list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
                        list.performItemClick(list.getAdapter().getView(chosen, null, list), chosen, 0);
                        ShadowLooper.idleMainLooper();
                        dialog = ShadowDialog.getLatestDialog();
                        eVariant(dialog, host, variant, locale);
                        final View decor = dialog.getWindow().getDecorView();
                        decor.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                        settle(decor, w - 96, h);
                        final String name = "e__" + locale + "-" + mode.name().toLowerCase() + "__" + PROFILE_NAMES[p] + "__" + link + "__" + variant;
                        final String row = eMetrics(name, host, decor, destination);
                        tsv.append(row).append('\n');
                        System.out.println(row);
                        final boolean image = !variant.equals("v4") && switch (imageSet) {
                            case 2 -> link.equals("torViewer-ordinary") || p == 1 || p == 3; // en: all profiles for the original's case, long/I2P at 200%
                            case 1 -> link.equals("torViewer-ordinary");
                            default -> link.equals("torViewer-ordinary") && p == 3;
                        };
                        if (image) draw(decor, host, w, h, new File(frames, name + ".png"));
                        dialog.dismiss();
                        ShadowLooper.idleMainLooper();
                    }
                }
            } finally { activity.pause().stop().destroy(); }
        }
        append("e-open.tsv", "name\tbodyViewport\tlabelLines\tlabelRowBottom\ttitleBottom\tkindBottom\turlFirstLineBottom\turlLinesVisible\turlLines\turlCharsVisible\turlChars\tdestinationEnd\trouteEnd\trouteInFirstFrame\tchoicesTop\tchoicesInFirstFrame\tbuttonsInView\trouteReachedByScroll\texactUrlSelectable\tfreshGetInBody\tlabel", tsv);
    }

    static String eMetrics(String name, AppearanceActivity host, View decor, String destination) {
        final ViewerUrlTextView message = ViewerCycle10HostTest.findOwner(decor);
        final android.widget.ScrollView body = (android.widget.ScrollView) decor.findViewById(R.id.parentPanel).getParent();
        final View content = body.getChildAt(0);
        final TextView label = decor.findViewById(R.id.archive_confirm_choice);
        final View labelRow = (View) label.getParent();
        final View title = decor.findViewById(R.id.alertTitle);
        final View kind = decor.findViewById(R.id.archive_confirm_destination);
        final String text = message.getText().toString();
        final int destinationEnd = text.indexOf("\n\n"), routeEnd = ViewerPresentation.wellEnd(text);
        final android.text.Layout l = message.getLayout();
        final int messageTop = ViewerCycle10HostTest.within(content, message) + message.getTotalPaddingTop();
        final int window = body.getHeight();
        final int firstLineBottom = messageTop + l.getLineBottom(0);
        final int lastUrlLine = l.getLineForOffset(Math.max(0, destinationEnd - 1));
        int linesVisible = 0, charsVisible = 0;
        for (int line = 0; line <= lastUrlLine; line++) if (messageTop + l.getLineBottom(line) <= window) { linesVisible++; charsVisible = Math.min(destinationEnd, l.getLineEnd(line)); }
        final int destinationBottom = messageTop + l.getLineBottom(lastUrlLine);
        final int routeBottom = routeEnd < 0 ? -1 : messageTop + l.getLineBottom(l.getLineForOffset(routeEnd - 1));
        final View choices = findRadioGroup(content);
        final int choicesTop = choices == null ? -1 : ViewerCycle10HostTest.within(content, choices);
        boolean buttonsIn = true;
        for (int id : new int[] {android.R.id.button1, android.R.id.button2}) {
            final View b = decor.findViewById(id);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            buttonsIn &= ViewerCycle10HostTest.within(decor, b) + b.getHeight() <= decor.getHeight();
        }
        // real scroll: the body can be scrolled so that the Route line's bottom is in view
        final int wanted = Math.max(0, routeBottom - window);
        body.scrollTo(0, wanted);
        final boolean reached = body.getScrollY() == wanted;
        body.scrollTo(0, 0);
        final String canonical = ViewerUrlBreaks.canonicalOf(message);
        final boolean exact = canonical.startsWith(destination + "\n\n") && message.isTextSelectable();
        final boolean freshGet = canonical.contains("GET");
        final int labelRowBottom = ViewerCycle10HostTest.within(content, labelRow) + labelRow.getHeight();
        final int titleBottom = ViewerCycle10HostTest.within(content, title) + title.getHeight();
        final int kindBottom = ViewerCycle10HostTest.within(content, kind) + kind.getHeight();
        return String.join("\t", name, String.valueOf(window), String.valueOf(label.getLineCount()), String.valueOf(labelRowBottom), String.valueOf(titleBottom), String.valueOf(kindBottom),
                String.valueOf(firstLineBottom), String.valueOf(linesVisible), String.valueOf(lastUrlLine + 1), String.valueOf(charsVisible), String.valueOf(destinationEnd),
                String.valueOf(destinationBottom), String.valueOf(routeBottom), String.valueOf(routeBottom >= 0 && routeBottom <= window), String.valueOf(choicesTop),
                String.valueOf(choices == null ? "n/a" : choicesTop + choices.getHeight() <= window), String.valueOf(buttonsIn), String.valueOf(reached), String.valueOf(exact),
                String.valueOf(freshGet), label.getText().toString());
    }

    static View findRadioGroup(View view) {
        if (view instanceof android.widget.RadioGroup group) return group;
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final View found = findRadioGroup(g.getChildAt(i)); if (found != null) return found; }
        return null;
    }

    // ---------------------------------------------------------------- B debugger bar

    @Test public void bDebuggerBarAllLocales() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File frames = new File(OUT, "b-bar");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final int[][] cells = {{411, 891, 100}, {411, 891, 200}, {320, 480, 100}, {320, 480, 200}, {900, 600, 200}};
        final String[] cellNames = {"phone-100", "phone-200", "compact-100", "compact-200", "wide-200"};
        final StringBuilder tsv = new StringBuilder();
        for (String locale : new String[] {"en", "cs", "es", "ru"}) for (int c = 0; c < cells.length; c++) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w" + cells[c][0] + "dp-h" + cells[c][1] + "dp-" + (cells[c][0] > cells[c][1] ? "land" : "port") + "-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(cells[c][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float density = host.getResources().getDisplayMetrics().density;
                final int pane = Math.round((cells[c][0] >= 600 ? 400 : cells[c][0]) * density);
                final List<String[]> sets = new ArrayList<>();
                sets.add(new String[] {"current", host.getString(R.string.step_oldest), host.getString(R.string.drop_oldest), host.getString(R.string.run_all), host.getString(R.string.reload).trim()});
                for (String[] s : BAR.get(locale)) sets.add(s);
                for (String[] set : sets) for (String arrangement : new String[] {"equal", "weighted", "weighted-hyph"}) {
                    final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                    host.setContentView(root);
                    final LinearLayout bar = root.findViewById(R.id.inspector_command_bar);
                    final int[] ids = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};
                    final String[] full = {host.getString(R.string.step_oldest), host.getString(R.string.drop_oldest), host.getString(R.string.debug_prompt_run), host.getString(R.string.reload).trim()};
                    for (int i = 0; i < 4; i++) {
                        final TextView b = root.findViewById(ids[i]);
                        b.setText(set[i + 1]);
                        b.setContentDescription(full[i]); // full accessible name keeps the complete current phrase
                    }
                    ViewerPresentation.syncInspectorBar(root);
                    bar.setVisibility(View.VISIBLE);
                    measureBar(bar, pane);
                    ViewerPresentation.syncInspectorBar(root); // settles at the laid-out width, as production does on the next pass
                    bar.setVisibility(View.VISIBLE);
                    measureBar(bar, pane);
                    String weights = "-";
                    boolean weightedFits = true;
                    final String quarter = quarterLines(bar, ids, pane);
                    if (arrangement.startsWith("weighted")) {
                        final int[] widths = weightedWidths(bar, ids, pane, density, arrangement.endsWith("hyph"));
                        weightedFits = widths != null;
                        if (widths == null) {
                            final int[] need = NEED[0];
                            int total = 0;
                            final StringBuilder wd = new StringBuilder("NEED ");
                            for (int x : need) { total += x; wd.append(Math.round(x / density)).append('/'); }
                            weights = wd + "=" + Math.round(total / density) + "dp > row " + Math.round((pane - bar.getPaddingLeft() - bar.getPaddingRight()) / density) + "dp";
                        }
                        if (widths != null) {
                            flatten(bar, ids, widths, density);
                            measureBar(bar, pane);
                            final StringBuilder wd = new StringBuilder();
                            for (int x : widths) wd.append(wd.length() == 0 ? "" : "/").append(Math.round(x / density));
                            weights = wd + "dp";
                        }
                    }
                    final boolean row = bar.getOrientation() == LinearLayout.HORIZONTAL;
                    final StringBuilder lines = new StringBuilder();
                    boolean complete = true, wholeWords = true, pillsFit = true, targets = true;
                    for (int i = 0; i < 4; i++) {
                        final com.google.android.material.button.MaterialButton b = root.findViewById(ids[i]);
                        final android.text.Layout layout = b.getLayout();
                        final String t = b.getText().toString();
                        complete &= layout != null && layout.getLineEnd(layout.getLineCount() - 1) == t.length() && layout.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
                        final StringBuilder split = new StringBuilder();
                        for (int k = 0; layout != null && k < layout.getLineCount(); k++) {
                            final int s = layout.getLineStart(k), e = layout.getLineEnd(k);
                            split.append(k == 0 ? "" : "|").append(t, s, e);
                            if (k < layout.getLineCount() - 1 && e > 0 && e < t.length() && !Character.isWhitespace(t.charAt(e - 1)) && !Character.isWhitespace(t.charAt(e))) wholeWords = false;
                        }
                        lines.append(i == 0 ? "" : " ; ").append(layout == null ? 0 : layout.getLineCount()).append(":[").append(split.toString().trim()).append(']');
                        final android.graphics.drawable.Drawable top = b.getCompoundDrawablesRelative()[1];
                        if (top != null) pillsFit &= top.getBounds().width() <= b.getWidth() - b.getPaddingLeft() - b.getPaddingRight() + 1;
                        targets &= b.getWidth() >= Math.round(48 * density) && b.getHeight() >= Math.round(48 * density);
                    }
                    final String name = "bar__" + locale + "__" + cellNames[c] + "__" + set[0] + "__" + arrangement;
                    final String rowText = String.join("\t", name, row ? "one-row" : "2x2", String.valueOf(weightedFits), weights, String.valueOf(complete), String.valueOf(wholeWords),
                            String.valueOf(pillsFit), String.valueOf(targets), String.valueOf(bar.getMeasuredHeight()), lines.toString(), quarter, String.join(" / ", java.util.Arrays.copyOfRange(set, 1, 5)));
                    tsv.append(rowText).append('\n');
                    System.out.println(rowText);
                    if (weightedFits && (c != 2 || locale.equals("en"))) drawBar(bar, host, pane, new File(frames, name + ".png"));
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("b-bar.tsv", "name\tarrangement\tweightedFits\tcolumns\tcompleteLabels\twholeWords\tpillsInsideColumns\ttargets48dp\tbarH\tlines\tquarterLinesProductionRule\tlabels", tsv);
    }

    static void measureBar(LinearLayout bar, int pane) {
        for (int pass = 0; pass < 3; pass++) {
            bar.measure(View.MeasureSpec.makeMeasureSpec(pane, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            bar.layout(0, 0, bar.getMeasuredWidth(), bar.getMeasuredHeight());
        }
    }

    /**
     * Non-equal columns in one row: each column gets the least width at which its complete label takes at most three lines with whole words (no word broken), and at
     * least 48dp and its pill's width; the rest is shared equally. Null when the four minimums exceed the row.
     */
    static final int[][] NEED = new int[1][];

    /** Each label's line count at an EQUAL quarter column under the production rule (whole words; a word wider than the column hyphenates), as arrangeInspectorBar decides. */
    static String quarterLines(LinearLayout bar, int[] ids, int pane) {
        final int quarter = (pane - bar.getPaddingLeft() - bar.getPaddingRight()) / 4;
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            final com.google.android.material.button.MaterialButton b = bar.findViewById(ids[i]);
            final int margins = b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m.leftMargin + m.rightMargin : 0;
            final int room = quarter - margins - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight();
            final CharSequence t = b.getText();
            final android.text.StaticLayout l = android.text.StaticLayout.Builder.obtain(t, 0, t.length(), b.getPaint(), Math.max(1, room)).setBreakStrategy(b.getBreakStrategy())
                    .setHyphenationFrequency(ViewerWordRow.longestWord(b) > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE)
                    .setIncludePad(b.getIncludeFontPadding()).setLineSpacing(b.getLineSpacingExtra(), b.getLineSpacingMultiplier()).build();
            final StringBuilder split = new StringBuilder();
            for (int k = 0; k < l.getLineCount(); k++) split.append(k == 0 ? "" : "|").append(t, l.getLineStart(k), l.getLineEnd(k));
            out.append(i == 0 ? "" : " ; ").append(l.getLineCount()).append(":[").append(split.toString().trim()).append(']');
        }
        return out.toString();
    }

    static int[] weightedWidths(LinearLayout bar, int[] ids, int pane, float density, boolean hyphenate) {
        final int available = pane - bar.getPaddingLeft() - bar.getPaddingRight();
        final int[] min = new int[4];
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            final com.google.android.material.button.MaterialButton button = bar.findViewById(ids[i]);
            final int margins = Math.round(6 * density);
            final int chrome = button.getCompoundPaddingLeft() + button.getCompoundPaddingRight();
            final CharSequence text = button.getText();
            final int word = ViewerWordRow.longestWord(button);
            int room = hyphenate ? Math.round(8 * density) : Math.max(word, 1);
            while (room < available && lineCount(button, text, room, hyphenate && word > room) > 3) room++;
            final android.graphics.drawable.Drawable top = button.getCompoundDrawablesRelative()[1];
            final int pill = top == null ? 0 : top.getBounds().width() + button.getPaddingLeft() + button.getPaddingRight();
            min[i] = Math.max(Math.max(room + chrome, Math.round(48 * density)), pill) + margins;
            sum += min[i];
        }
        NEED[0] = min.clone();
        if (sum > available) return null;
        final int extra = (available - sum) / 4;
        for (int i = 0; i < 4; i++) min[i] += extra;
        return min;
    }

    static int lineCount(TextView like, CharSequence text, int width, boolean hyphenate) {
        return android.text.StaticLayout.Builder.obtain(text, 0, text.length(), like.getPaint(), width).setBreakStrategy(like.getBreakStrategy())
                .setHyphenationFrequency(hyphenate ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE).setIncludePad(like.getIncludeFontPadding())
                .setLineSpacing(like.getLineSpacingExtra(), like.getLineSpacingMultiplier()).build().getLineCount();
    }

    /** One row with the computed column widths (the same four views, ids, order and listeners). */
    static void flatten(LinearLayout bar, int[] ids, int[] widths, float density) {
        final View[] commands = new View[4];
        for (int i = 0; i < 4; i++) commands[i] = bar.findViewById(ids[i]);
        for (View v : commands) if (v.getParent() instanceof ViewGroup parent) parent.removeView(v);
        bar.removeAllViews();
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final int margin = Math.round(3 * density);
        for (int i = 0; i < 4; i++) {
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(widths[i] - 2 * margin, -2);
            params.setMargins(margin, margin, margin, margin);
            bar.addView(commands[i], params);
        }
    }

    // ---------------------------------------------------------------- shared

    static void settle(View decor, int width, int h) {
        for (int pass = 0; pass < 6; pass++) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        }
    }

    static void draw(View decor, AppearanceActivity host, int w, int h, File file) throws Exception {
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
        canvas.translate((w - decor.getMeasuredWidth()) / 2f, Math.max(0, (h - decor.getMeasuredHeight()) / 2f));
        decor.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { bitmap.recycle(); }
    }

    static void drawBar(View bar, AppearanceActivity host, int pane, File file) throws Exception {
        final Bitmap bitmap = Bitmap.createBitmap(pane, Math.max(1, bar.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
        bar.draw(canvas);
        try (var stream = new FileOutputStream(file)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { bitmap.recycle(); }
    }

    static synchronized void append(String file, String header, StringBuilder rows) throws Exception {
        assertTrue(OUT.isDirectory() || OUT.mkdirs());
        final File f = new File(OUT, file);
        final boolean fresh = !f.exists();
        try (var writer = new FileWriter(f, true)) { if (fresh) writer.write(header + "\n"); writer.write(rows.toString()); }
    }
}
