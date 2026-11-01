package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * P-054 DISPOSABLE PREVIEW3 PROBE (2026-10-27), not a production test. ONE short-label preview against the UNCHANGED CURRENT labels, in both
 * skins (B Clear, E Zorro), four locales, phone 411x891 and compact 320x480 at 100%/200%, with the production builders, decorators, Links
 * controller and the production viewer scene binder. The preview changes ONLY visible label texts and accessible names (host setText /
 * setContentDescription after production built the views); geometry, listeners, routes, emphasis and every other text stay production's.
 * The optional E "short-C" adds the prior centered heading/intro helper (no height claim). Exact labels: preview3/exact-labels.tsv.
 * Output: build/viewer-preview3. Reuses ViewerShortLayoutProbeHostTest, ViewerActionSpacingProbe2HostTest, ViewerCycle10HostTest and
 * (by reflection, unchanged) ActualViewerSceneHostTest's private scene binder and host raster aids.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerPreview3LabelsHostTest {
    static final File OUT = new File("build/viewer-preview3");
    static final int[][] PROFILES = ViewerShortLayoutProbeHostTest.PROFILES;
    static final String[] PROFILE_NAMES = ViewerShortLayoutProbeHostTest.PROFILE_NAMES;

    // ---- the chosen preview labels (preview3/exact-labels.tsv)
    static final Map<String, String[]> JS = Map.of("en", new String[] {"Disable", "Enable"}, "cs", new String[] {"Zakázat", "Povolit"},
            "es", new String[] {"Desactivar", "Activar"}, "ru", new String[] {"Выключить", "Включить"});
    static final Map<String, String> ENABLE = Map.of("en", "Enable", "cs", "Povolit", "es", "Activar", "ru", "Включить");
    static final Map<String, String> OPEN = Map.of("en", "Open", "cs", "Otevřít", "es", "Abrir", "ru", "Открыть");
    static final Map<String, String[]> DBG = Map.of("en", new String[] {"Step", "Drop", "Run", "Reload"}, "cs", new String[] {"Krok", "Zahodit", "Spustit", "Obnovit"},
            "es", new String[] {"Paso", "Descartar", "Ejecutar", "Recargar"}, "ru", new String[] {"Шаг", "Отбросить", "Запустить", "Обновить"});
    /** The connected prompt's continue-waiting answer (continuation, same preview): its callback and the pause/timing body are unchanged. */
    static final Map<String, String> WAIT = Map.of("en", "Wait", "cs", "Čekat", "es", "Esperar", "ru", "Ждать");
    static final String RU_HELPER ="Шаг и Отбросить действуют на самый старый запрос, тот, что в уведомлении. Ничего не отправляется и не отбрасывается из-за времени.";
    /** Onion override (continuation 2): the dialog context already states Tor; full accessible names are the existing onion_route_open_tor / viewer_close strings. */
    static final Map<String, String> CLOSE = Map.of("en", "Close", "cs", "Zavřít", "es", "Cerrar", "ru", "Закрыть");
    static final String[] REC_TOKENS = {"recommend", "doporuč", "recomend", "рекоменд"};

    static final String[] SURFACES = {"js-tor", "js-i2p", "native-tor", "native-i2p", "open-ordinary", "open-onion", "open-i2p", "prompt-dialog"};
    static final String ONION = ViewerActionSpacingProbe2HostTest.ONION, I2P = "http://stats.i2p/cgi-bin/newhosts.cgi", FIRST = "https://example.invalid/synthetic-one";
    static final int[] IDS = {android.R.id.button1, android.R.id.button2, android.R.id.button3};

    final List<String> invariants = new ArrayList<>(), geometry = new ArrayList<>();
    final Map<String, String> curGeometry = new HashMap<>(), curStyle = new HashMap<>();

    @Test public void clearEnglish() throws Exception { run("en", Appearance.Skin.CLEAR); }
    @Test public void clearCzech() throws Exception { run("cs", Appearance.Skin.CLEAR); }
    @Test public void clearSpanish() throws Exception { run("es", Appearance.Skin.CLEAR); }
    @Test public void clearRussian() throws Exception { run("ru", Appearance.Skin.CLEAR); }
    @Test public void zorroEnglish() throws Exception { run("en", Appearance.Skin.ZORRO); }
    @Test public void zorroCzech() throws Exception { run("cs", Appearance.Skin.ZORRO); }
    @Test public void zorroSpanish() throws Exception { run("es", Appearance.Skin.ZORRO); }
    @Test public void zorroRussian() throws Exception { run("ru", Appearance.Skin.ZORRO); }

    // continuation (same preview): only the surfaces the Wait label and the native recommendation checks affect
    static final String[] FOCUS_SURFACES = {"native-tor", "native-i2p", "prompt-dialog"}, FOCUS_SCENES = {"INSPECT_PROMPT"};
    @Test public void focusClearEnglish() throws Exception { run("en", Appearance.Skin.CLEAR, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusClearCzech() throws Exception { run("cs", Appearance.Skin.CLEAR, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusClearSpanish() throws Exception { run("es", Appearance.Skin.CLEAR, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusClearRussian() throws Exception { run("ru", Appearance.Skin.CLEAR, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusZorroEnglish() throws Exception { run("en", Appearance.Skin.ZORRO, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusZorroCzech() throws Exception { run("cs", Appearance.Skin.ZORRO, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusZorroSpanish() throws Exception { run("es", Appearance.Skin.ZORRO, FOCUS_SURFACES, FOCUS_SCENES); }
    @Test public void focusZorroRussian() throws Exception { run("ru", Appearance.Skin.ZORRO, FOCUS_SURFACES, FOCUS_SCENES); }

    // continuation 2 (same preview): the standalone onion override dialog, and the dock Reload checked in both debugger scenes
    static final String[] FOCUS2_SURFACES = {"onion"}, FOCUS2_SCENES = {"INSPECT_PAUSED", "INSPECT_PROMPT"};
    @Test public void focus2ClearEnglish() throws Exception { run("en", Appearance.Skin.CLEAR, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ClearCzech() throws Exception { run("cs", Appearance.Skin.CLEAR, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ClearSpanish() throws Exception { run("es", Appearance.Skin.CLEAR, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ClearRussian() throws Exception { run("ru", Appearance.Skin.CLEAR, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ZorroEnglish() throws Exception { run("en", Appearance.Skin.ZORRO, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ZorroCzech() throws Exception { run("cs", Appearance.Skin.ZORRO, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ZorroSpanish() throws Exception { run("es", Appearance.Skin.ZORRO, FOCUS2_SURFACES, FOCUS2_SCENES); }
    @Test public void focus2ZorroRussian() throws Exception { run("ru", Appearance.Skin.ZORRO, FOCUS2_SURFACES, FOCUS2_SCENES); }

    static byte[] html() {
        return ("<!doctype html><html><body><a href=\"" + FIRST + "\">One</a><a href=\"" + I2P + "\">I2P</a><a href=\"" + ActualViewerSceneHostTest.LONG_URL
                + "\">Long</a><a href=\"" + ONION + "\">Onion</a></body></html>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private void run(String locale, Appearance.Skin skin) throws Exception { run(locale, skin, SURFACES, new String[] {"INSPECT_PAUSED", "INSPECT_PROMPT"}); }

    private void run(String locale, Appearance.Skin skin, String[] surfaces, String[] sceneNames) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final Appearance.Mode mode = zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
        final String skinName = zorro ? "E" : "B";
        final File frames = new File(OUT, "png");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final StringBuilder dialogs = new StringBuilder(), opens = new StringBuilder(), scenes = new StringBuilder(), listeners = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(mode)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float d = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                for (String surface : surfaces) for (String variant : zorro ? new String[] {"cur", "short", "short-C"} : new String[] {"cur", "short"}) {
                    if (variant.equals("short-C") && surface.equals("prompt-dialog")) continue; // no intro label to center
                    final String name = skinName + "__" + locale + "__" + PROFILE_NAMES[p] + "__" + surface + "__" + variant;
                    final List<String> opened = new ArrayList<>();
                    final Dialog dialog = showSettled(host, surface, variant, locale, zorro, new StringBuilder(), opened, w, h);
                    final View decor = dialog.getWindow().getDecorView();
                    dialogs.append(dialogRow(name, skinName, locale, PROFILE_NAMES[p], surface, variant, host, dialog, decor, zorro, d, h)).append('\n');
                    if (surface.startsWith("open-")) opens.append(ViewerActionSpacingProbe2HostTest.eRow(name, variant, host, decor, destination(surface), hostName(surface), d)).append('\n');
                    final boolean image = !variant.equals("short-C") || surface.equals("open-ordinary") || surface.equals("js-tor");
                    if (image) ViewerShortLayoutProbeHostTest.draw(decor, host, w, h, new File(frames, name + ".png"));
                    if (dialog.isShowing()) dialog.dismiss();
                    ShadowLooper.idleMainLooper();
                    if ((p == 0 || p == 3) && !variant.equals("short-C")) listenerChecks(listeners, name, host, surface, variant, locale, zorro, w, h);
                }
                for (String scene : sceneNames) for (String variant : new String[] {"cur", "short"}) {
                    final String name = skinName + "__" + locale + "__" + PROFILE_NAMES[p] + "__" + (scene.equals("INSPECT_PAUSED") ? "debugger" : "debugger-prompt") + "__" + variant;
                    scenes.append(scene(name, skinName, locale, p, scene, variant, host, zorro, w, h, new File(frames, name + ".png"))).append('\n');
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("dialogs.tsv", DIALOG_HEADER, dialogs);
        append("open-extra.tsv", OPEN_HEADER, opens);
        append("scenes.tsv", SCENE_HEADER, scenes);
        append("listeners.tsv", "name\tclicked\texpected\trecorded\tok", listeners);
        final StringBuilder f = new StringBuilder();
        for (String s : invariants) f.append("INVARIANT\t").append(s).append('\n');
        for (String s : geometry) f.append("GEOMETRY\t").append(s).append('\n');
        append("findings.tsv", "kind\tname\tcheck\tdetail", f);
        // hard: every invariant; and no geometry check that the CURRENT labels pass in the same cell fails with the preview labels (regression)
        final List<String> regressions = new ArrayList<>();
        for (String g : geometry) {
            final String[] parts = g.split("\t");
            if (parts[0].endsWith("__cur")) continue;
            final String curName = parts[0].replaceAll("__short(-C)?$", "__cur");
            if (!curGeometry.getOrDefault(curName, "").contains("|" + parts[1] + "|")) regressions.add(g);
        }
        append("regressions.tsv", "name\tcheck\tdetail", new StringBuilder(regressions.isEmpty() ? "" : String.join("\n", regressions) + "\n"));
        assertEquals("invariant findings:\n" + String.join("\n", invariants), 0, invariants.size());
        assertEquals("preview-only geometry regressions:\n" + String.join("\n", regressions), 0, regressions.size());
    }

    static String destination(String surface) { return surface.equals("open-onion") ? ONION : surface.equals("open-i2p") ? I2P : FIRST; }
    static String hostName(String surface) { return surface.equals("open-onion") ? ONION.substring(8, ONION.length() - 1) : surface.equals("open-i2p") ? "stats.i2p" : "example.invalid"; }

    // ================================================================ dialogs

    static Dialog build(AppearanceActivity host, String surface, boolean zorro, StringBuilder rec, List<String> opened) throws Exception {
        return switch (surface) {
            case "js-tor", "js-i2p" -> {
                final AlertDialog dialog = ViewerPresentation.jsChoiceDialog(host, surface.endsWith("i2p"), ViewerActionSpacingProbe2HostTest.record(rec, "keepOff"),
                        ViewerActionSpacingProbe2HostTest.record(rec, "turnOn"), ViewerActionSpacingProbe2HostTest.record(rec, "cancel"), null);
                ViewerPresentation.consentIcon(dialog, host, zorro, ViewerPresentation.Consent.JS_CHOICE);
                ScreenCapturePolicy.showDialog(dialog, host);
                ViewerPresentation.consentBody(dialog, host, zorro, ViewerPresentation.Consent.JS_CHOICE);
                yield dialog;
            }
            case "native-tor", "native-i2p" -> { // WebActivity.showNativeScriptExplanation(true) in a private (Tor/I2P) viewer
                final AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.native_forms_javascript)
                        .setView(ViewerPresentation.consentFacts(host, zorro, R.string.native_forms_javascript_explanation, host.getString(R.string.native_forms_javascript_explanation),
                                new int[] {zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning_s}, new int[] {surface.endsWith("i2p") ? R.string.i2p_javascript_warning : R.string.tor_javascript_warning}))
                        .setPositiveButton(R.string.native_forms_javascript, ViewerActionSpacingProbe2HostTest.record(rec, "enable"))
                        .setNegativeButton(android.R.string.cancel, ViewerActionSpacingProbe2HostTest.record(rec, "cancel")).create();
                ViewerPresentation.consentIcon(dialog, host, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
                ScreenCapturePolicy.showDialog(dialog, host);
                ViewerPresentation.consentBody(dialog, host, zorro, ViewerPresentation.Consent.SCRIPT_EXPLANATION);
                yield dialog;
            }
            case "prompt-dialog" -> { // WebActivity.presentDebugPrompt (the modal place)
                final String message = host.getString(R.string.debug_prompt_message, "GET " + ActualViewerSceneHostTest.LONG_URL);
                final AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.debug_prompt_title).setMessage(message)
                        .setPositiveButton(R.string.debug_prompt_keep, ViewerActionSpacingProbe2HostTest.record(rec, "keep"))
                        .setNegativeButton(R.string.debug_prompt_drop, ViewerActionSpacingProbe2HostTest.record(rec, "drop"))
                        .setNeutralButton(R.string.debug_prompt_run, ViewerActionSpacingProbe2HostTest.record(rec, "run")).create();
                ScreenCapturePolicy.showDialog(dialog, host);
                ViewerPresentation.adaptDialog(dialog, host);
                ViewerPresentation.markDialogMessage(dialog, message);
                ViewerPresentation.pinActions(dialog, null);
                yield dialog;
            }
            case "onion" -> { // WebActivity.showOnionOverride: the standalone onion override (open = Tor-only start; cancel = close the viewer)
                final AlertDialog dialog = ViewerPresentation.onionDialog(host, ONION, ViewerActionSpacingProbe2HostTest.record(rec, "open"), ViewerActionSpacingProbe2HostTest.record(rec, "close"), null);
                ViewerPresentation.consentIcon(dialog, host, zorro, ViewerPresentation.Consent.ONION);
                ScreenCapturePolicy.showDialog(dialog, host);
                ViewerPresentation.consentBody(dialog, host, zorro, ViewerPresentation.Consent.ONION);
                yield dialog;
            }
            // production Links controller: ordinary and onion links from a Tor viewer, the I2P link from a Direct viewer
            case "open-ordinary" -> ViewerActionSpacingProbe2HostTest.openE(host, true, 0, html(), opened);
            case "open-onion" -> ViewerActionSpacingProbe2HostTest.openE(host, true, 3, html(), opened);
            default -> ViewerActionSpacingProbe2HostTest.openE(host, false, 1, html(), opened);
        };
    }

    /** Expected visible text and accessible name (null = the visible label) of each answer, by button id. */
    static Map<Integer, String[]> expected(AppearanceActivity host, String surface, boolean preview, String locale) {
        final Map<Integer, String[]> e = new LinkedHashMap<>();
        final String cancel = host.getString(android.R.string.cancel);
        switch (surface) {
            case "js-tor", "js-i2p" -> {
                e.put(IDS[0], new String[] {preview ? JS.get(locale)[0] : host.getString(R.string.tor_javascript_choose_off), null});
                e.put(IDS[1], new String[] {preview ? JS.get(locale)[1] : host.getString(R.string.tor_javascript_continue), null});
                e.put(IDS[2], new String[] {cancel, null});
            }
            case "native-tor", "native-i2p" -> {
                e.put(IDS[0], new String[] {preview ? ENABLE.get(locale) : host.getString(R.string.native_forms_javascript), null});
                e.put(IDS[1], new String[] {cancel, null});
            }
            case "onion" -> {
                final boolean zorro = AppearanceActivity.isZorro(host);
                e.put(IDS[0], new String[] {preview ? OPEN.get(locale) : host.getString(zorro ? R.string.onion_route_open : R.string.onion_route_open_tor), preview ? host.getString(R.string.onion_route_open_tor) : null});
                e.put(IDS[1], new String[] {preview ? CLOSE.get(locale) : zorro ? cancel : host.getString(R.string.onion_route_cancel_close), preview ? host.getString(R.string.viewer_close) : null});
            }
            case "prompt-dialog" -> {
                e.put(IDS[0], new String[] {preview ? WAIT.get(locale) : host.getString(R.string.debug_prompt_keep), null});
                e.put(IDS[1], new String[] {preview ? DBG.get(locale)[1] : host.getString(R.string.debug_prompt_drop), preview ? host.getString(R.string.drop_oldest) : null});
                e.put(IDS[2], new String[] {preview ? DBG.get(locale)[2] : host.getString(R.string.debug_prompt_run), preview ? host.getString(R.string.debug_prompt_run) : null});
            }
            default -> {
                e.put(IDS[0], new String[] {preview ? OPEN.get(locale) : host.getString(R.string.archive_open_online), null});
                e.put(IDS[1], new String[] {cancel, null});
            }
        }
        return e;
    }

    Dialog showSettled(AppearanceActivity host, String surface, String variant, String locale, boolean zorro, StringBuilder rec, List<String> opened, int w, int h) throws Exception {
        final Dialog dialog = build(host, surface, zorro, rec, opened);
        final View decor = dialog.getWindow().getDecorView();
        if (!variant.equals("cur")) for (Map.Entry<Integer, String[]> a : expected(host, surface, true, locale).entrySet()) {
            final TextView b = decor.findViewById(a.getKey());
            b.setText(a.getValue()[0]);
            if (a.getValue()[1] != null) b.setContentDescription(a.getValue()[1]);
        }
        if (variant.equals("short-C")) center(decor, surface.startsWith("open-") ? R.id.archive_confirm_choice : R.id.consent_choice_label);
        decor.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h);
        if (variant.equals("short-C")) { tightWrap(decor, surface.startsWith("open-") ? R.id.archive_confirm_choice : R.id.consent_choice_label); ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h); }
        return dialog;
    }

    /** Optional E: the title and the intro label (with its glyph) centered as one group, as the prior -C helper; URL, route and prose stay left. */
    static void center(View decor, int labelId) {
        if (decor.findViewById(R.id.alertTitle) instanceof TextView title) title.setGravity(Gravity.CENTER_HORIZONTAL);
        if (decor.findViewById(R.id.title_template) instanceof LinearLayout head) head.setGravity(Gravity.CENTER_HORIZONTAL);
        final TextView label = decor.findViewById(labelId);
        if (label == null) return;
        final LinearLayout row = (LinearLayout) label.getParent();
        final LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) row.getLayoutParams();
        rp.width = ViewGroup.LayoutParams.WRAP_CONTENT; rp.gravity = Gravity.CENTER_HORIZONTAL;
        row.setLayoutParams(rp);
        final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) label.getLayoutParams();
        lp.width = ViewGroup.LayoutParams.WRAP_CONTENT; lp.weight = 0;
        label.setLayoutParams(lp);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
    }

    static void tightWrap(View decor, int labelId) {
        final TextView label = decor.findViewById(labelId);
        if (label == null || label.getLayout() == null || label.getLayout().getLineCount() < 2) return;
        float max = 0;
        for (int k = 0; k < label.getLayout().getLineCount(); k++) max = Math.max(max, label.getLayout().getLineWidth(k));
        final ViewGroup.LayoutParams lp = label.getLayoutParams();
        lp.width = (int) Math.ceil(max) + label.getTotalPaddingLeft() + label.getTotalPaddingRight() + 1;
        label.setLayoutParams(lp);
    }

    static String norm(CharSequence s) { return s.toString().replace(' ', ' ').replace("​", "").replace("⁠", "").replace("­", ""); }

    static String style(TextView b) {
        if (!(b instanceof MaterialButton m)) return "plain";
        return "fill" + (m.getBackgroundTintList() == null ? "-" : Integer.toHexString(m.getBackgroundTintList().getDefaultColor())) + "/stroke" + m.getStrokeWidth()
                + "/text" + Integer.toHexString(m.getCurrentTextColor()) + "/icon" + (m.getIcon() != null || m.getCompoundDrawables()[0] != null);
    }

    static int completeWarningRes(String surface) {
        return switch (surface) {
            case "js-tor", "native-tor" -> R.string.tor_javascript_warning;
            case "js-i2p", "native-i2p" -> R.string.i2p_javascript_warning;
            case "open-onion", "onion" -> R.string.tor_network_privacy_limits;
            default -> 0;
        };
    }

    static final String DIALOG_HEADER = "name\tskin\tlocale\tprofile\tsurface\tvariant\twindowH\tdecorH\tbodyViewport\tbodyContent\tbannerPinned\ttitleLines\ttitleInFirstFrame"
            + "\tfirstBodyLineInFirstFrame\trecCountIntro\trecInButtons\trecInFirstFrame|recA11y\triskInFirstFrame\tcompleteWarning\tallTextReach\treachDetail\tbuttonsComplete\tbuttonsWholeWords"
            + "\ttargets\tbuttonsInView\tminBtnWdp\tminBtnHdp\tlabelInName\tprimary\tbuttons";

    String dialogRow(String name, String skin, String locale, String profile, String surface, String variant, AppearanceActivity host, Dialog dialog, View decor, boolean zorro, float d, int h) {
        final ScrollView body = (ScrollView) decor.findViewById(R.id.parentPanel).getParent();
        final View content = body.getChildAt(0);
        final View banner = decor.findViewById(R.id.consent_warning), actions = decor.findViewById(R.id.dialog_actions);
        final boolean pinned = banner != null && actions != null && ViewerCycle10HostTest.isIn(banner, actions);
        final TextView title = decor.findViewById(R.id.alertTitle);
        final boolean titleIn = ViewerCycle10HostTest.within(content, title) + title.getHeight() <= body.getHeight();
        // the first body text after the heading (not the title, not the intro label)
        final List<TextView> bodyTexts = new ArrayList<>();
        texts(content, bodyTexts);
        TextView firstBody = null;
        for (TextView t : bodyTexts) if (t.getId() != R.id.alertTitle && t.getId() != R.id.consent_choice_label && t.getId() != R.id.archive_confirm_choice) { firstBody = t; break; }
        final boolean firstLineIn = firstBody != null && firstBody.getLayout() != null
                && ViewerCycle10HostTest.within(content, firstBody) + firstBody.getTotalPaddingTop() + firstBody.getLayout().getLineBottom(0) <= body.getHeight();
        final List<String> fails = new ArrayList<>();
        // ---- exact labels (hard) and the label-only claim: emphasis per button identical to the current labels' in the same cell
        final Map<Integer, String[]> want = expected(host, surface, !variant.equals("cur"), locale);
        boolean complete = true, whole = true, targets = true, inView = true, labelInName = true;
        int minW = Integer.MAX_VALUE, minH = Integer.MAX_VALUE;
        final StringBuilder buttons = new StringBuilder(), primary = new StringBuilder();
        final int target = Math.round((zorro ? 52 : 48) * d);
        for (int id : IDS) {
            final TextView b = decor.findViewById(id);
            final boolean visible = b != null && b.getVisibility() == View.VISIBLE;
            if (want.containsKey(id) != visible) invariants.add(name + "\tbutton set\t" + id + " visible=" + visible);
            if (!visible) continue;
            final String[] e = want.get(id);
            final String text = b.getText().toString();
            if (!text.equals(e[0])) invariants.add(name + "\texact label\t" + id + " '" + text + "' != '" + e[0] + "'");
            final CharSequence cd = b.getContentDescription();
            if (e[1] != null && (cd == null || !cd.toString().equals(e[1]))) invariants.add(name + "\taccessible name\t" + id + " '" + cd + "' != '" + e[1] + "'");
            final String spoken = cd == null ? text : cd.toString();
            final boolean lin = spoken.toLowerCase(Locale.ROOT).startsWith(text.toLowerCase(Locale.ROOT));
            labelInName &= lin;
            final String st = style(b);
            final String key = name.replaceAll("__(cur|short|short-C)$", "") + "#" + id;
            if (variant.equals("cur")) curStyle.put(key, st);
            else if (!st.equals(curStyle.get(key))) invariants.add(name + "\temphasis unchanged\t" + id + " " + st + " vs cur " + curStyle.get(key));
            final android.text.Layout l = b.getLayout();
            boolean ok = l != null && l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
            for (int k = 0; ok && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
            complete &= ok;
            final StringBuilder split = new StringBuilder();
            for (int k = 0; l != null && k < l.getLineCount(); k++) {
                final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
                split.append(k == 0 ? "" : "|").append(text, s0, e0);
                if (k < l.getLineCount() - 1 && e0 > 0 && e0 < text.length() && !Character.isWhitespace(text.charAt(e0 - 1)) && !Character.isWhitespace(text.charAt(e0)) && text.charAt(e0 - 1) != '-') whole = false;
            }
            targets &= b.getWidth() >= target && b.getHeight() >= target;
            minW = Math.min(minW, b.getWidth()); minH = Math.min(minH, b.getHeight());
            final boolean in = ViewerCycle10HostTest.within(decor, b) >= 0 && ViewerCycle10HostTest.within(decor, b) + b.getHeight() <= decor.getHeight() && decor.getHeight() <= h;
            inView &= in;
            buttons.append(buttons.length() == 0 ? "" : " ; ").append(id == IDS[0] ? "pos" : id == IDS[1] ? "neg" : "neu").append(":[").append(split.toString().trim()).append("] ")
                    .append(Math.round(b.getWidth() / d)).append('x').append(Math.round(b.getHeight() / d)).append("dp").append(cd == null ? "" : " a11y='" + cd + "'").append(' ').append(st);
            if (b instanceof MaterialButton m && m.getBackgroundTintList() != null && (m.getBackgroundTintList().getDefaultColor() >>> 24) == 0xff) primary.append(primary.length() == 0 ? "" : "+").append(id == IDS[0] ? "pos" : id == IDS[1] ? "neg" : "neu");
        }
        // ---- visible prose: recommendation placement, complete warning
        final StringBuilder all = new StringBuilder();
        ViewerShortLayoutProbeHostTest.collect(decor, all);
        final String prose = norm(all);
        int recCount = -1;
        boolean recInButtons = false;
        String recFirst = "n/a", riskFirst = "n/a", recA11y = "n/a";
        if (surface.startsWith("js-") || surface.startsWith("native-")) {
            final boolean i2p = surface.endsWith("i2p");
            // the existing recommendation sentence: the JS-choice lead's first sentence, which is also the complete warning's second sentence (native dialogs carry that warning)
            final String rec = HistoricalJsChoiceCopy.text(host,i2p ? "js_choice_lead_i2p" : "js_choice_lead_tor").split("(?<=\\.) ")[0];
            recCount = 0;
            for (int at = prose.indexOf(rec); at >= 0; at = prose.indexOf(rec, at + 1)) recCount++;
            final String staleOff = host.getString(R.string.tor_javascript_choose_off);
            for (int id : IDS) if (decor.findViewById(id) instanceof TextView b && b.getVisibility() == View.VISIBLE) {
                final String visible = b.getText().toString().toLowerCase(Locale.ROOT), spoken = b.getContentDescription() == null ? "" : b.getContentDescription().toString().toLowerCase(Locale.ROOT);
                for (String t : REC_TOKENS) recInButtons |= visible.contains(t) || spoken.contains(t);
                if (!variant.equals("cur") && !spoken.isEmpty() && spoken.contains(staleOff.toLowerCase(Locale.ROOT))) invariants.add(name + "\tno stale Keep-off accessible name\t" + id);
            }
            // where the recommendation is drawn, and whether that place is in the scrolling intro/body and readable by accessibility
            final TextView recView = findText(decor, rec);
            final boolean inBody = recView != null && ViewerCycle10HostTest.isIn(recView, content);
            boolean hidden = recView == null || recView.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO;
            String describedBy = "";
            for (View v = recView; v != null && v != decor; v = v.getParent() instanceof View p ? p : null) {
                if (v != recView && v.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) hidden = true;
                if (v != recView && v.getContentDescription() != null && describedBy.isEmpty()) describedBy = norm(v.getContentDescription()).contains(rec) ? "ancestorCD(contains)" : "ancestorCD(other)";
            }
            final boolean accessible = !hidden || describedBy.equals("ancestorCD(contains)");
            recA11y = (recView == null ? "not-found" : inBody ? "body" : "outside-body") + "/" + (accessible ? "readable" : "HIDDEN") + (describedBy.isEmpty() ? "" : "/" + describedBy);
            if (!variant.equals("cur")) {
                if (recCount != 1) invariants.add(name + "\trecommendation once in intro/body\tcount " + recCount);
                if (recInButtons) invariants.add(name + "\trecommendation absent from visible/spoken buttons\tpresent");
                if (!inBody) invariants.add(name + "\trecommendation inside the scrolling intro/body\t" + recA11y);
                if (!accessible) invariants.add(name + "\trecommendation readable by accessibility\t" + recA11y);
            }
            recFirst = sentenceInFirstFrame(decor, body, content, rec);
            riskFirst = sentenceInFirstFrame(decor, body, content, HistoricalJsChoiceCopy.text(host,i2p ? "js_choice_fact_i2p" : "js_choice_fact_tor"));
        }
        boolean warning = true;
        final int res = completeWarningRes(surface);
        if (res != 0) for (String s : host.getString(res).split("(?<=\\.) ")) warning &= prose.contains(s.trim());
        if (surface.startsWith("open-")) {
            final ViewerUrlTextView message = ViewerCycle10HostTest.findOwner(decor);
            final String canonical = ViewerUrlBreaks.canonicalOf(message);
            final boolean exact = canonical.startsWith(destination(surface) + "\n\n") && message.isTextSelectable();
            if (!exact) invariants.add(name + "\texact URL first and selectable\t" + canonical.substring(0, Math.min(80, canonical.length())));
            warning &= exact;
        }
        if (surface.equals("onion")) {
            final TextView url = decor.findViewById(R.id.onion_destination_url);
            final boolean exact = url != null && norm(url.getText()).equals(ONION) && url.isTextSelectable();
            if (!exact) invariants.add(name + "\texact onion destination selectable\t" + (url == null ? "missing" : norm(url.getText())));
            warning &= exact;
        }
        if (surface.equals("prompt-dialog")) warning &= prose.contains(norm(host.getString(R.string.debug_prompt_message, "GET " + ActualViewerSceneHostTest.LONG_URL)));
        if (!warning) invariants.add(name + "\tcomplete warning/message present\tmissing");
        // ---- positive scroll reach of every visible text (zero-height viewport fails)
        final StringBuilder reachDetail = new StringBuilder();
        final boolean reach = textsReach(decor, body, content, reachDetail);
        if (!complete) fails.add("buttonsComplete");
        if (!whole) fails.add("buttonsWholeWords");
        if (!targets) fails.add("targets" + (zorro ? 52 : 48));
        if (!inView) fails.add("buttonsInView");
        if (!labelInName) fails.add("labelInName");
        if (!reach) fails.add("textReach");
        record(name, variant, fails, "buttons " + buttons + " reach " + reachDetail);
        return String.join("\t", name, skin, locale, profile, surface, variant, String.valueOf(h), String.valueOf(decor.getHeight()), String.valueOf(body.getHeight()),
                String.valueOf(content.getHeight()), String.valueOf(pinned), String.valueOf(title.getLineCount()), String.valueOf(titleIn), String.valueOf(firstLineIn), String.valueOf(recCount),
                String.valueOf(recInButtons), recFirst + "|" + recA11y, riskFirst, String.valueOf(warning), String.valueOf(reach), reachDetail.toString(), String.valueOf(complete), String.valueOf(whole),
                String.valueOf(targets), String.valueOf(inView), String.valueOf(Math.round(minW / d)), String.valueOf(Math.round(minH / d)), String.valueOf(labelInName), primary.toString(), buttons.toString());
    }

    void record(String name, String variant, List<String> fails, String detail) {
        if (variant.equals("cur")) { final StringBuilder s = new StringBuilder("|"); for (String f : fails) s.append(f).append('|'); curGeometry.put(name, s.toString()); }
        for (String f : fails) geometry.add(name + "\t" + f + "\t" + detail);
    }

    /** Where a sentence is drawn in the first frame: pinned (outside the scrolling body), in the body viewport, below it, or not found. */
    static String sentenceInFirstFrame(View decor, ScrollView body, View content, String sentence) {
        final TextView t = findText(decor, sentence);
        if (t == null || t.getLayout() == null) return "not-found";
        final int at = norm(t.getText()).indexOf(sentence);
        final String raw = t.getText().toString();
        final int rawAt = raw.indexOf(sentence);
        final int end = (rawAt >= 0 ? rawAt : at) + sentence.length() - 1;
        if (!ViewerCycle10HostTest.isIn(t, content)) return "pinned";
        final int top = ViewerCycle10HostTest.within(content, t) + t.getTotalPaddingTop();
        final int lineEnd = top + t.getLayout().getLineBottom(t.getLayout().getLineForOffset(Math.min(end, raw.length() - 1)));
        final int lineStart = top + t.getLayout().getLineBottom(t.getLayout().getLineForOffset(Math.max(0, rawAt >= 0 ? rawAt : at)));
        return lineEnd <= body.getHeight() ? "whole-in-view" : lineStart <= body.getHeight() ? "starts-in-view" : "below(" + (lineStart - body.getHeight()) + "px)";
    }

    static TextView findText(View view, String sentence) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView t && !(view instanceof Button) && norm(t.getText()).contains(sentence)) return t;
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) { final TextView f = findText(g.getChildAt(i), sentence); if (f != null) return f; }
        return null;
    }

    /** Every visible non-button text: inside the body, its first and last lines can each be scrolled wholly into a viewport at least as tall as its tallest line; outside it (pinned), wholly inside the window. */
    static boolean textsReach(View decor, ScrollView body, View content, StringBuilder detail) {
        final List<TextView> texts = new ArrayList<>();
        texts(decor, texts);
        boolean all = true;
        int checked = 0;
        final int vh = body.getHeight(), saved = body.getScrollY();
        for (TextView t : texts) {
            final android.text.Layout l = t.getLayout();
            if (l == null) { all = false; detail.append("nolayout:").append(norm(t.getText()), 0, Math.min(20, t.length())).append(' '); continue; }
            checked++;
            if (!ViewerCycle10HostTest.isIn(t, content)) {
                final boolean in = ViewerCycle10HostTest.within(decor, t) + t.getHeight() <= decor.getHeight();
                if (!in) { all = false; detail.append("pinned-out:").append(norm(t.getText()), 0, Math.min(20, t.length())).append(' '); }
                continue;
            }
            int tallest = 0;
            for (int k = 0; k < l.getLineCount(); k++) tallest = Math.max(tallest, l.getLineBottom(k) - l.getLineTop(k));
            final int top = ViewerCycle10HostTest.within(content, t) + t.getTotalPaddingTop();
            final int lastTop = top + l.getLineTop(l.getLineCount() - 1), lastBottom = top + l.getLineBottom(l.getLineCount() - 1);
            boolean ok = vh > 0 && vh >= tallest;
            if (ok) {
                body.scrollTo(0, Math.max(0, lastBottom - vh));
                ok = lastTop >= body.getScrollY() && lastBottom <= body.getScrollY() + vh;
                body.scrollTo(0, top + l.getLineTop(0));
                ok &= top + l.getLineTop(0) >= body.getScrollY() && top + l.getLineBottom(0) <= body.getScrollY() + vh;
            }
            if (!ok) { all = false; detail.append("unreached(vh").append(vh).append("<line").append(tallest).append("):").append(norm(t.getText()), 0, Math.min(20, t.length())).append(' '); }
        }
        body.scrollTo(0, saved);
        detail.insert(0, "texts" + checked + " vh" + vh + " ");
        return all && vh > 0;
    }

    static void texts(View view, List<TextView> out) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView t && !(view instanceof Button) && t.getText().length() > 0) out.add(t);
        if (view instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) texts(g.getChildAt(i), out);
    }

    /** Each answer reaches its own listener; Open launches the route shown (and the chosen one); Cancel launches nothing. */
    void listenerChecks(StringBuilder out, String base, AppearanceActivity host, String surface, String variant, String locale, boolean zorro, int w, int h) throws Exception {
        final String name = base.replaceAll("__(cur|short)$", "__" + variant);
        final List<String[]> cases = new ArrayList<>();
        switch (surface) {
            case "js-tor", "js-i2p" -> { cases.add(new String[] {"1", "keepOff/-1;"}); cases.add(new String[] {"2", "turnOn/-2;"}); cases.add(new String[] {"3", "cancel/-3;"}); }
            case "native-tor", "native-i2p" -> { cases.add(new String[] {"1", "enable/-1;"}); cases.add(new String[] {"2", "cancel/-2;"}); }
            case "onion" -> { cases.add(new String[] {"1", "open/-1;"}); cases.add(new String[] {"2", "close/-2;"}); }
            case "prompt-dialog" -> { cases.add(new String[] {"1", "keep/-1;"}); cases.add(new String[] {"2", "drop/-2;"}); cases.add(new String[] {"3", "run/-3;"}); }
            case "open-ordinary" -> { cases.add(new String[] {"1", FIRST + " TOR_HTTP_AND_ONION"}); cases.add(new String[] {"direct+1", FIRST + " DIRECT_HTTP"}); cases.add(new String[] {"2", ""}); }
            case "open-onion" -> { cases.add(new String[] {"1", ONION + " TOR_HTTP_AND_ONION"}); cases.add(new String[] {"2", ""}); }
            default -> { cases.add(new String[] {"1", I2P + " I2P_ONLY"}); cases.add(new String[] {"2", ""}); }
        }
        for (String[] c : cases) {
            final StringBuilder rec = new StringBuilder();
            final List<String> opened = new ArrayList<>();
            final Dialog dialog = showSettled(host, surface, variant, locale, zorro, rec, opened, w, h);
            final View decor = dialog.getWindow().getDecorView();
            final View direct = decor.findViewById(R.id.archive_child_direct);
            if (surface.startsWith("open-") && (direct != null) != surface.equals("open-ordinary")) invariants.add(name + "\troute radios only for an ordinary link\t" + (direct != null));
            String radios = "";
            if (direct != null && ViewerShortLayoutProbeHostTest.findRadioGroup(decor) instanceof ViewGroup g) {
                for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i) instanceof android.widget.RadioButton r) radios += (radios.isEmpty() ? "" : "|") + r.getText() + (r.isChecked() ? "*" : "");
                final String wantRadios = host.getString(R.string.archive_route_direct) + "|" + host.getString(R.string.archive_route_tor) + "*";
                if (!radios.equals(wantRadios)) invariants.add(name + "\tradios unchanged (Tor viewer default)\t" + radios);
            }
            if (c[0].startsWith("direct+")) { ((android.widget.RadioButton) direct).performClick(); assertTrue(((android.widget.RadioButton) direct).isChecked()); }
            final int id = IDS[Integer.parseInt(c[0].substring(c[0].length() - 1)) - 1];
            final View button = decor.findViewById(id);
            assertTrue(name + " " + c[0] + " clickable", button.performClick());
            ShadowLooper.idleMainLooper();
            final String recorded = surface.startsWith("open-") ? String.join(",", opened) : rec.toString();
            final boolean ok = recorded.equals(c[1]) && (!surface.startsWith("open-") || rec.length() == 0);
            if (!ok) invariants.add(name + "\tlistener " + c[0] + "\trecorded '" + recorded + "' expected '" + c[1] + "'");
            if (surface.startsWith("open-") && c[0].equals("2") && dialog.isShowing()) invariants.add(name + "\tCancel dismisses\tstill showing");
            out.append(String.join("\t", name, c[0] + " '" + ((TextView) button).getText() + "'" + (radios.isEmpty() ? "" : " radios=" + radios), c[1].isEmpty() ? "(no launch)" : c[1], recorded.isEmpty() ? "(none)" : recorded, String.valueOf(ok))).append('\n');
            if (dialog.isShowing()) dialog.dismiss();
            ShadowLooper.idleMainLooper();
        }
    }

    // ================================================================ debugger scenes (production scene binder, by reflection)

    static final String SCENE_HEADER = "name\tskin\tlocale\tprofile\tscene\tvariant\tbarArrangement\tbarH\tpaneViewport\tallComplete\twholeWords\ttargets\tlabelInName\tallInFirstFrame"
            + "\tallReach\tpromptMessageExact\tpromptInFirstFrame\thelper\tcommands";

    static Object sceneValue(String n) throws Exception {
        @SuppressWarnings({"unchecked", "rawtypes"}) final Object v = Enum.valueOf((Class) Class.forName("crypto.crab.app.purl.ui.web.ActualViewerSceneHostTest$Scene"), n);
        return v;
    }

    static java.lang.reflect.Method method(String n, Class<?>... types) throws Exception {
        final java.lang.reflect.Method m = ActualViewerSceneHostTest.class.getDeclaredMethod(n, types);
        m.setAccessible(true);
        return m;
    }

    String scene(String name, String skin, String locale, int p, String sceneName, String variant, AppearanceActivity host, boolean zorro, int w, int h, File png) throws Exception {
        final float d = host.getResources().getDisplayMetrics().density;
        final Object scene = sceneValue(sceneName);
        final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
        host.setContentView(root);
        method("bind", AppearanceActivity.class, View.class, scene.getClass(), boolean.class, float.class).invoke(new ActualViewerSceneHostTest(), host, root, scene, zorro, PROFILES[p][2] / 100f);
        final boolean prompt = sceneName.equals("INSPECT_PROMPT");
        final String[] dbg = DBG.get(locale);
        final String stepA = host.getString(R.string.step_oldest), dropA = host.getString(R.string.drop_oldest), runA = host.getString(R.string.debug_prompt_run);
        // expected [id, text, accessible name or null]
        final List<Object[]> want = new ArrayList<>();
        final boolean preview = variant.equals("short");
        if (!zorro) {
            if (!prompt) {
                want.add(new Object[] {R.id.action_step, preview ? dbg[0] : host.getString(R.string.step_oldest), preview ? stepA : null});
                want.add(new Object[] {R.id.action_drop, preview ? dbg[1] : host.getString(R.string.drop_oldest), preview ? dropA : null});
                want.add(new Object[] {R.id.action_run, preview ? dbg[2] : host.getString(R.string.run_all), runA});
                want.add(new Object[] {R.id.action_reload_command, preview ? dbg[3] : host.getString(R.string.reload).trim(), null});
            } else {
                want.add(new Object[] {R.id.debug_prompt_keep, preview ? WAIT.get(locale) : host.getString(R.string.debug_prompt_keep), null});
                want.add(new Object[] {R.id.debug_prompt_step, preview ? dbg[0] : host.getString(R.string.step).trim(), preview ? stepA : null});
                want.add(new Object[] {R.id.debug_prompt_drop, preview ? dbg[1] : host.getString(R.string.drop_oldest), preview ? dropA : null});
                want.add(new Object[] {R.id.debug_prompt_run, preview ? dbg[2] : host.getString(R.string.debug_prompt_run), preview ? runA : null});
            }
        } else {
            want.add(new Object[] {R.id.action_step, preview ? dbg[0] : host.getString(R.string.step).trim(), preview ? stepA : null});
            want.add(new Object[] {R.id.action_drop, preview ? dbg[1] : host.getString(R.string.drop).trim(), preview ? dropA : null});
            want.add(new Object[] {R.id.action_run, preview ? dbg[2] : host.getString(prompt ? R.string.debug_prompt_run : R.string.run_all), runA});
            want.add(new Object[] {R.id.action_reload_command, preview ? dbg[3] : host.getString(R.string.reload).trim(), null});
            if (prompt) want.add(new Object[] {R.id.debug_prompt_keep, preview ? WAIT.get(locale) : host.getString(R.string.debug_prompt_keep), null});
        }
        if (preview) {
            for (Object[] a : want) {
                final TextView b = root.findViewById((int) a[0]);
                b.setText((String) a[1]);
                if (a[2] != null) b.setContentDescription((String) a[2]);
            }
            if (zorro && locale.equals("ru") && root.findViewById(R.id.debug_oldest_helper) instanceof TextView helper) helper.setText(RU_HELPER);
            // continuation 2: the dock Reload uses the same shared word; its owner (action_reload) and listener are unchanged, its name is the visible word
            ((TextView) root.findViewById(R.id.action_reload_label)).setText(dbg[3]);
            root.findViewById(R.id.action_reload).setContentDescription(dbg[3]);
            // production's dense (icon-only) dock copies the name into the tooltip when it arranges the dock (arrangeTaskBar), before this preview text was set
            if (root.findViewById(R.id.action_reload).getTooltipText() != null) root.findViewById(R.id.action_reload).setTooltipText(dbg[3]);
            // as production would fit the dock from the start with this text: layout weights (1), then the production fitting
            final LinearLayout dock = root.findViewById(R.id.viewer_task_bar);
            for (int i = 0; i < dock.getChildCount(); i++) if (dock.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.weight = 1; dock.getChildAt(i).setLayoutParams(lp); }
            ViewerPresentation.fitDockLabels(root, dock);
        }
        // ActualViewerSceneHostTest.renderProfiles: measure, host icon aid, the allocation passes, LTR, settle
        final java.lang.reflect.Method resolve = method("resolveButtonIcons", View.class), ltr = method("forceLtr", View.class), relative = method("anyRelativeIcon", View.class);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        resolve.invoke(null, root);
        for (int pass = 0; pass < 3; pass++) {
            ViewerPresentation.apply(root, ViewerPresentation.observe(root, true));
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
        }
        ltr.invoke(null, root);
        for (int settle = 0; settle < 4; settle++) {
            resolve.invoke(null, root);
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
            if (!(boolean) relative.invoke(null, root)) break;
        }
        final ScrollView pane = root.findViewById(R.id.viewer_details_scroll);
        final View paneContent = pane.getChildAt(0);
        final LinearLayout bar = root.findViewById(R.id.inspector_command_bar);
        final int target = Math.round((zorro ? 52 : 48) * d);
        boolean complete = true, whole = true, targets = true, lin = true, firstFrame = true, reach = true;
        final StringBuilder commands = new StringBuilder();
        final List<String> fails = new ArrayList<>();
        for (Object[] a : want) {
            final TextView b = root.findViewById((int) a[0]);
            final String id = host.getResources().getResourceEntryName((int) a[0]);
            if (b.getVisibility() != View.VISIBLE || !ViewerCycle10HostTest.isIn(b, root) || !shown(b)) { invariants.add(name + "\tcommand drawn\t" + id); continue; }
            final String text = b.getText().toString();
            if (!text.equals(a[1])) invariants.add(name + "\texact label\t" + id + " '" + text + "' != '" + a[1] + "'");
            final CharSequence cd = b.getContentDescription();
            if (a[2] != null && (cd == null || !cd.toString().equals(a[2]))) invariants.add(name + "\taccessible name\t" + id + " '" + cd + "' != '" + a[2] + "'");
            final String spoken = cd == null ? text : cd.toString();
            lin &= spoken.toLowerCase(Locale.ROOT).startsWith(text.toLowerCase(Locale.ROOT));
            final android.text.Layout l = b.getLayout();
            boolean ok = l != null && l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
            for (int k = 0; ok && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
            complete &= ok;
            final StringBuilder split = new StringBuilder();
            for (int k = 0; l != null && k < l.getLineCount(); k++) {
                final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
                split.append(k == 0 ? "" : "|").append(text, s0, e0);
                if (k < l.getLineCount() - 1 && e0 > 0 && e0 < text.length() && !Character.isWhitespace(text.charAt(e0 - 1)) && !Character.isWhitespace(text.charAt(e0)) && text.charAt(e0 - 1) != '-') whole = false;
            }
            targets &= b.getWidth() >= target && b.getHeight() >= target;
            // first frame: inside the pane's current window (scrolling content) or inside the screen (the pinned B bar)
            final boolean inPane = ViewerCycle10HostTest.isIn(b, paneContent);
            final boolean inFrame, reached;
            if (inPane) {
                final int top = ViewerCycle10HostTest.within(paneContent, b), saved = pane.getScrollY();
                inFrame = top >= pane.getScrollY() && top + b.getHeight() <= pane.getScrollY() + pane.getHeight();
                boolean r = pane.getHeight() > 0 && pane.getHeight() >= b.getHeight();
                if (r) { pane.scrollTo(0, Math.max(0, top + b.getHeight() - pane.getHeight())); r = top >= pane.getScrollY() && top + b.getHeight() <= pane.getScrollY() + pane.getHeight(); }
                pane.scrollTo(0, saved);
                reached = r;
            } else {
                final int y = ViewerCycle10HostTest.within(root, b);
                inFrame = reached = y >= 0 && y + b.getHeight() <= h && b.getHeight() > 0;
            }
            firstFrame &= inFrame;
            reach &= reached;
            commands.append(commands.length() == 0 ? "" : " ; ").append(id).append(":[").append(split.toString().trim()).append("] ").append(Math.round(b.getWidth() / d)).append('x')
                    .append(Math.round(b.getHeight() / d)).append("dp").append(cd == null ? "" : " a11y='" + cd + "'").append(inFrame ? " first" : " scroll").append(reached ? "" : " UNREACHED");
        }
        // ---- dock Reload (both variants): exact label/name, label-in-name, complete whole label, target, drawn in the first frame
        {
            final View owner = root.findViewById(R.id.action_reload);
            final TextView label = root.findViewById(R.id.action_reload_label);
            final String wantText = preview ? dbg[3] : host.getString(R.string.reload).trim();
            final String text = label.getText().toString().trim(), cd = owner.getContentDescription() == null ? "" : owner.getContentDescription().toString().trim();
            if (!text.equals(wantText)) invariants.add(name + "\tdock exact label\t'" + text + "' != '" + wantText + "'");
            if (!cd.equals(wantText)) invariants.add(name + "\tdock accessible name\t'" + cd + "' != '" + wantText + "'");
            lin &= cd.toLowerCase(Locale.ROOT).startsWith(text.toLowerCase(Locale.ROOT));
            final boolean iconOnly = label.getVisibility() == View.GONE; // production's dense dock: the name is the description and tooltip
            final String tip = owner.getTooltipText() == null ? null : owner.getTooltipText().toString().trim();
            if (iconOnly && !wantText.equals(tip)) invariants.add(name + "\tdock tooltip (icon-only)\t'" + tip + "' != '" + wantText + "'");
            final android.text.Layout l = iconOnly ? null : label.getLayout();
            final String raw = label.getText().toString();
            boolean ok = iconOnly || l != null && l.getLineEnd(l.getLineCount() - 1) == raw.length() && l.getHeight() <= label.getHeight() + 1;
            for (int k = 0; ok && l != null && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
            boolean dockWhole = true;
            final StringBuilder split = new StringBuilder();
            for (int k = 0; l != null && k < l.getLineCount(); k++) {
                final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
                split.append(k == 0 ? "" : "|").append(raw, s0, e0);
                if (k < l.getLineCount() - 1 && e0 > 0 && e0 < raw.length() && !Character.isWhitespace(raw.charAt(e0 - 1)) && !Character.isWhitespace(raw.charAt(e0))) dockWhole = false;
            }
            final int y = ViewerCycle10HostTest.within(root, owner);
            final boolean inFrame = owner.getVisibility() == View.VISIBLE && y >= 0 && y + owner.getHeight() <= h;
            if (!ok) fails.add("dockComplete");
            if (!dockWhole) fails.add("dockWholeWords");
            if (owner.getWidth() < target || owner.getHeight() < target) fails.add("dockTarget" + (zorro ? 52 : 48));
            if (!inFrame) fails.add("dockInFrame");
            commands.append(" ; action_reload_label:[").append(iconOnly ? "" : split.toString().trim()).append("] ").append(iconOnly ? "icon-only tooltip='" + tip + "' " : "").append(Math.round(owner.getWidth() / d)).append('x').append(Math.round(owner.getHeight() / d))
                    .append("dp a11y='").append(cd).append("'").append(inFrame ? " first" : " OUT");
        }
        String messageExact = "n/a", promptFrame = "n/a";
        if (prompt) {
            final TextView message = root.findViewById(R.id.debug_prompt_message);
            messageExact = String.valueOf(host.getString(R.string.debug_prompt_message, "GET https://example.invalid/synthetic.js").contentEquals(norm(message.getText())));
            if (!Boolean.parseBoolean(messageExact)) invariants.add(name + "\tprompt message canonical\t" + norm(message.getText()));
            final View panel = root.findViewById(R.id.debug_prompt_panel);
            final int top = ViewerCycle10HostTest.within(paneContent, panel);
            promptFrame = top >= pane.getScrollY() && top + panel.getHeight() <= pane.getScrollY() + pane.getHeight() ? "whole" : top >= pane.getScrollY() && top < pane.getScrollY() + pane.getHeight() ? "top-in-view" : "out";
            if (!(pane.getHeight() > 0)) reach = false;
        }
        final String helper = root.findViewById(R.id.debug_oldest_helper) instanceof TextView t ? t.getText().toString() : "-";
        if (!complete) fails.add("commandsComplete");
        if (!whole) fails.add("commandsWholeWords");
        if (!targets) fails.add("targets" + (zorro ? 52 : 48));
        if (!lin) fails.add("labelInName");
        if (!reach) fails.add("reach");
        record(name, variant, fails, commands.toString());
        // the drawn frame (as ActualViewerSceneHostTest)
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
        root.draw(canvas);
        try (var stream = new FileOutputStream(png)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { bitmap.recycle(); }
        final String arrangement = bar == null ? "E-group" : bar.getVisibility() != View.VISIBLE ? "hidden(prompt)" : bar.getOrientation() == LinearLayout.HORIZONTAL ? "one-row" : "2x2";
        return String.join("\t", name, skin, locale, PROFILE_NAMES[p], sceneName, variant, arrangement, bar == null ? "-" : String.valueOf(bar.getHeight()), String.valueOf(pane.getHeight()),
                String.valueOf(complete), String.valueOf(whole), String.valueOf(targets), String.valueOf(lin), String.valueOf(firstFrame), String.valueOf(reach), messageExact, promptFrame,
                helper, commands.toString());
    }

    static boolean shown(View v) { for (View x = v; x != null; x = x.getParent() instanceof View p ? p : null) if (x.getVisibility() != View.VISIBLE) return false; return true; }

    static final String OPEN_HEADER = "name\tvariant\tbodyViewport\tlabelLines\tlabelLineStartsWithDot\ticonToTextDp\tgroupCenterOffsetDp\ttitleBottom\tkindBottom\turlFirstLineBottom\turlLinesVisible"
            + "\turlLines\thostVisible\thostLineBottom\trouteBottom\trouteInView\troutePara\tchoices\tchoicesInView\tactionsH\tactionsOneRow\tbuttonsH_dp\tbuttonsW_dp\tbuttonsMin52x48(raw)"
            + "\tbuttonsComplete\tbuttonsInView\tdividerToActionsDp\tendClearanceDp\trouteReachedByScroll\texactUrlSelectable\tfreshGetInBody\tbuttons\tlabel";

    static synchronized void append(String file, String header, StringBuilder rows) throws Exception {
        assertTrue(OUT.isDirectory() || OUT.mkdirs());
        final File f = new File(OUT, file);
        final boolean fresh = !f.exists();
        try (var writer = new java.io.FileWriter(f, true)) { if (fresh) writer.write(header + "\n"); writer.write(rows.toString()); }
    }
}
