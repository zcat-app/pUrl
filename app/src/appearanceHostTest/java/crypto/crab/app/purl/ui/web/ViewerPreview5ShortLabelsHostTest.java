package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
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
 * P-054 DISPOSABLE PREVIEW4 PROBE (2026-10-27), not a production test. Debugger word breaks only: the FINAL PREVIEW3 labels ("p3") against ONE
 * finite candidate set ("cand", preview4/exact-wording.tsv), both skins (B Clear, E Zorro), four locales, phone 411x891 and compact 320x480 at
 * 100%/200%, through the production layout, scene binder (ActualViewerSceneHostTest, by reflection, unchanged) and ViewerPresentation.apply.
 * The preview changes only visible label texts and accessible names (setText/setContentDescription after production built the views), as preview3.
 * s03 localized completion: per-locale variants (VARIANTS); context goes into EXISTING text areas (B debug_pause_hint, E debug_oldest_helper); modal prompt dialog added.
 * Debugger listeners are NOT wired in this host scene (production wires them in WebActivity.onCreate); this probe checks ids, order, enabled
 * state, text and names only. Line ranges come from the real TextView Layout (alternatives: the real view after re-layout). Output: build/viewer-preview5.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerPreview5ShortLabelsHostTest {
    static final File OUT = new File("build/viewer-preview5");
    static final int[][] PROFILES = ViewerShortLayoutProbeHostTest.PROFILES;
    static final String[] PROFILE_NAMES = ViewerShortLayoutProbeHostTest.PROFILE_NAMES;

    /** Final preview3 labels {Step, Drop, Run, Reload} (ViewerPreview3LabelsHostTest.DBG, unchanged). */
    static final Map<String, String[]> P3 = ViewerPreview3LabelsHostTest.DBG;
    /** The candidate: only English Reload changes (exact-wording.tsv CHOSEN). */
    static final Map<String, String[]> CAND = Map.of("en", new String[] {"Step", "Drop", "Run", "Load again"}, "cs", P3.get("cs"), "es", P3.get("es"), "ru", P3.get("ru"));
    static final Map<String, String> WAIT = ViewerPreview3LabelsHostTest.WAIT;
    /** Measured alternatives {slot index, word} per locale (exact-wording.tsv "measured-alt"). */
    static final Map<String, Object[][]> ALTS = Map.of(
            "en", new Object[][] {{3, "Refresh"}},
            "cs", new Object[][] {{1, "Zahoď"}, {2, "Start"}, {2, "Pustit"}, {3, "Načíst znovu"}},
            "es", new Object[][] {{1, "Anular"}, {1, "Tirar"}, {2, "Seguir"}, {2, "Iniciar"}, {3, "Cargar de nuevo"}},
            "ru", new Object[][] {{1, "Сбросить"}, {2, "Пуск"}, {3, "Заново"}});
    /** Localized completion (s03; exact-wording.tsv COMPLETION rows): one label/name/context set per variant; rejected variants are measured as data only. */
    record V(String id, String[] dbg, String[] a11y, String hintAppend, String helper, boolean candidate) {}
    static final String CS_HINT = "Pozastavená práce čeká na rozhodnutí. Čas nic neodešle ani nezahodí. Zruš zahodí nejstarší požadavek či odpověď; odeslané nelze vzít zpět. Spusť pustí vše a vypne ladění.";
    static final String CS_HELPER = "Krok a Zruš platí pro nejstarší požadavek či odpověď v upozornění. Odeslané nelze vzít zpět. Spusť pustí vše a vypne ladění. Čas nic neodešle ani nezahodí.";
    static String esHint(String drop, String run) { return "La actividad en pausa espera tu decisión. El tiempo no envía ni descarta. " + drop + " solo la primera solicitud o respuesta; no borra un envío ya hecho. " + run + " reanuda toda la actividad en pausa y desactiva la depuración."; }
    static String esHelper(String drop, String run) { return "Paso y " + drop + " afectan la primera solicitud o respuesta del aviso. Un envío ya hecho no se puede borrar. " + run + " reanuda toda la actividad en pausa y desactiva la depuración. El tiempo no envía ni descarta."; }
    static final String RU_HINT = "Операции на паузе ждут решения. Время ничего не пошлёт и не отбросит. Пуск возобновляет всю работу на паузе и выключает отладку.";
    static final String RU_HELPER = "Шаг и Отбросить действуют на самый старый запрос или ответ в уведомлении. Отправленное нельзя отменить. Пуск возобновляет всю работу на паузе и выключает отладку. Время ничего не отправляет и не отбрасывает.";
    static final String RU_STOP_HINT = "Операции на паузе ждут решения. Время ничего не отправляет и не отбрасывает. Стоп отбрасывает только самый старый запрос или ответ на паузе; отправленное нельзя отменить. Пуск возобновляет всю работу на паузе и выключает отладку.";
    static final String RU_STOP_HELPER = "Шаг и Стоп действуют на самый старый запрос или ответ в уведомлении. Отправленное нельзя отменить. Пуск возобновляет всю работу на паузе и выключает отладку. Время ничего не отправляет и не отбрасывает.";
    static final String RU_DENY_HINT = "Операции на паузе ждут решения. Время ничего не отправит и не отбросит. Отказ: самый старый запрос или ответ; отправленное не отменить. Пуск возобновляет всю работу и выключает отладку.";
    static final String RU_DENY_HELPER = "Шаг и Отказ: самый старый запрос или ответ в уведомлении; отправленное не отменить. Пуск возобновляет всю работу и выключает отладку. Время ничего не отправит и не отбросит.";
    static String esReloadHint(String label) { return "La actividad en pausa espera tu decisión. El tiempo no envía ni descarta. Anula: primera solicitud o respuesta; lo enviado no se deshace. Sigue: reanuda toda la actividad y apaga la depuración. " + label + ": nuevo GET de esta página; no reenvía formularios."; }
    static String esReloadHelper(String label) { return "Paso y Anula: primera solicitud o respuesta del aviso; lo enviado no se deshace. Sigue: reanuda toda la actividad y apaga la depuración. El tiempo no envía ni descarta. " + label + ": nuevo GET de esta página; no reenvía formularios."; }
    static String ruReloadContext(String s) { return s + " Ещё раз: новая загрузка текущей страницы через GET; форма не отправляется снова."; }
    static final String[] NONE = {null, null, null};
    static final String[] CS_A11Y = {null, "Zruš nejstarší pozastavený požadavek nebo odpověď", "Spusť vše, vypni ladění"}, RU_A11Y = {null, null, "Пуск: возобновить всю работу на паузе, выключить отладку"};
    static final Map<String, List<V>> VARIANTS = Map.of(
            "en", List.of(new V("p3", P3.get("en"), NONE, null, null, false), new V("cand", CAND.get("en"), NONE, null, null, true)),
            "cs", List.of(new V("p3", P3.get("cs"), NONE, null, null, false),
                    new V("c-znovu", new String[] {"Krok", "Zruš", "Spusť", "Načti znovu"}, CS_A11Y, CS_HINT, CS_HELPER, true),
                    new V("c-opet", new String[] {"Krok", "Zruš", "Spusť", "Načti opět"}, CS_A11Y, CS_HINT, CS_HELPER, true),
                    new V("c-zas", new String[] {"Krok", "Zruš", "Spusť", "Načti zas"}, CS_A11Y, CS_HINT, CS_HELPER, true)),
            "es", List.of(
                    new V("p3", new String[] {"Paso", "Anula", "Sigue", "Recargar"}, new String[] {null, "Anula la solicitud o respuesta en pausa más antigua", "Sigue: reanuda toda la actividad en pausa, desactiva la depuración"}, esHint("Anula", "Sigue"), esHelper("Anula", "Sigue"), false),
                    new V("c-carga", new String[] {"Paso", "Anula", "Sigue", "Carga"}, new String[] {null, "Anula la solicitud o respuesta en pausa más antigua", "Sigue: reanuda toda la actividad en pausa, desactiva la depuración"}, esReloadHint("Carga"), esReloadHelper("Carga"), true),
                    new V("c-cargaweb", new String[] {"Paso", "Anula", "Sigue", "Carga web"}, new String[] {null, "Anula la solicitud o respuesta en pausa más antigua", "Sigue: reanuda toda la actividad en pausa, desactiva la depuración"}, esReloadHint("Carga web"), esReloadHelper("Carga web"), true),
                    new V("r-denuevo", new String[] {"Paso", "Anula", "Sigue", "De nuevo"}, new String[] {null, "Anula la solicitud o respuesta en pausa más antigua", "Sigue: reanuda toda la actividad en pausa, desactiva la depuración"}, esReloadHint("De nuevo"), esReloadHelper("De nuevo"), false)),
            "ru", List.of(
                    new V("p3", new String[] {"Шаг", "Отбросить", "Пуск", "Обновить"}, RU_A11Y, RU_HINT, RU_HELPER, false),
                    new V("c-otkaz", new String[] {"Шаг", "Отказ", "Пуск", "Обновить"}, new String[] {null, "Отказ: отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить", RU_A11Y[2]}, RU_DENY_HINT, RU_DENY_HELPER, true),
                    new V("c-esche", new String[] {"Шаг", "Отбросить", "Пуск", "Ещё раз"}, RU_A11Y, ruReloadContext(RU_HINT), ruReloadContext(RU_HELPER), true),
                    new V("c-both", new String[] {"Шаг", "Отказ", "Пуск", "Ещё раз"}, new String[] {null, "Отказ: отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить", RU_A11Y[2]}, ruReloadContext(RU_DENY_HINT), ruReloadContext(RU_DENY_HELPER), true),
                    new V("c-obnovi", new String[] {"Шаг", "Отбросить", "Пуск", "Обнови"}, RU_A11Y, RU_HINT, RU_HELPER, true),
                    new V("c-deny-obnovi", new String[] {"Шаг", "Отказ", "Пуск", "Обнови"}, new String[] {null, "Отказ: отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить", RU_A11Y[2]}, RU_DENY_HINT, RU_DENY_HELPER, true)));
    static boolean candidate(String locale, String variant) { for (V v : VARIANTS.get(locale)) if (v.id().equals(variant)) return v.candidate(); return false; }

    /** The visible button stays short; its spoken name and tooltip state the actual reload scope. */
    static String reloadName(V v, String locale) {
        final String label = v.dbg()[3];
        if (locale.equals("es") && (v.id().startsWith("c-carga") || v.id().equals("r-denuevo")))
            return label + ": recarga la página actual con GET, sin reenviar formularios";
        if (locale.equals("ru") && (v.id().equals("c-esche") || v.id().equals("c-both") || v.id().equals("c-obnovi") || v.id().equals("c-deny-obnovi")))
            return label + ": загрузить текущую страницу новым GET, не отправляя форму снова";
        return label;
    }

    /** In the measured profiles, retain the one-word Reload where it already fits. */
    static V forProfile(V v, String locale, int p) {
        if (PROFILE_NAMES[p].equals("compact-200")) return v;
        if (!(locale.equals("en") && v.id().equals("cand")) && !(locale.equals("cs") && v.id().startsWith("c-"))) return v;
        final String[] labels = v.dbg().clone();
        labels[3] = P3.get(locale)[3];
        return new V(v.id(), labels, v.a11y(), v.hintAppend(), v.helper(), v.candidate());
    }

    static final String INVISIBLE = "​‌‍⁠﻿­";
    static final int[] COMMANDS = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};

    final List<String> invariants = new ArrayList<>(), goal = new ArrayList<>();
    final Map<String, String> facts = new HashMap<>();

    @Test public void clearEnglish() throws Exception { run("en", Appearance.Skin.CLEAR); }
    @Test public void clearCzech() throws Exception { run("cs", Appearance.Skin.CLEAR); }
    @Test public void clearSpanish() throws Exception { run("es", Appearance.Skin.CLEAR); }
    @Test public void clearRussian() throws Exception { run("ru", Appearance.Skin.CLEAR); }
    @Test public void zorroEnglish() throws Exception { run("en", Appearance.Skin.ZORRO); }
    @Test public void zorroCzech() throws Exception { run("cs", Appearance.Skin.ZORRO); }
    @Test public void zorroSpanish() throws Exception { run("es", Appearance.Skin.ZORRO); }
    @Test public void zorroRussian() throws Exception { run("ru", Appearance.Skin.ZORRO); }

    private void run(String locale, Appearance.Skin skin) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        final String skinName = zorro ? "E" : "B";
        final File frames = new File(OUT, "png");
        assertTrue(frames.isDirectory() || frames.mkdirs());
        final StringBuilder scenes = new StringBuilder(), lines = new StringBuilder(), dialogs = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (int p = 0; p < PROFILES.length; p++) {
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final float d = host.getResources().getDisplayMetrics().density;
                final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                for (String scene : new String[] {"INSPECT_PAUSED", "INSPECT_PROMPT"}) for (V original : VARIANTS.get(locale)) {
                    final V v = forProfile(original, locale, p);
                    final String name = skinName + "__" + locale + "__" + PROFILE_NAMES[p] + "__" + (scene.equals("INSPECT_PAUSED") ? "debugger" : "debugger-prompt") + "__" + v.id();
                    scenes.append(scene(name, skinName, locale, p, scene, v, host, zorro, w, h, new File(frames, name + ".png"), lines)).append('\n');
                }
                // the modal debugger prompt (WebActivity.presentDebugPrompt replica from the preview3 probe, recording listeners)
                for (V original : VARIANTS.get(locale)) {
                    final V v = forProfile(original, locale, p);
                    final String name = skinName + "__" + locale + "__" + PROFILE_NAMES[p] + "__prompt-dialog__" + v.id();
                    dialogs.append(promptDialog(name, locale, v, host, zorro, w, h, new File(frames, name + ".png"), lines, p == 0 || p == 3)).append('\n');
                }
            } finally { controller.pause().stop().destroy(); }
        }
        append("scenes.tsv", SCENE_HEADER, scenes);
        append("lines.tsv", LINES_HEADER, lines);
        append("dialogs.tsv", "name\tvariant\twholeWords\tcomplete\ttargets\tinWindow\tnoOverlap\tlabelInName\tclicks\tbuttons", dialogs);
        final StringBuilder f = new StringBuilder();
        for (String s : invariants) f.append("INVARIANT\t").append(s).append('\n');
        for (String s : goal) f.append("GOAL\t").append(s).append('\n');
        append("findings.tsv", "kind\tname\tcheck\tdetail", f);
        // regression: no candidate check fails where the same preview3 cell passes it
        final List<String> regressions = new ArrayList<>();
        for (Map.Entry<String, String> e : facts.entrySet()) if (!e.getKey().contains("#") && candidate(locale, e.getKey().substring(e.getKey().lastIndexOf("__") + 2))) {
            final String p3 = facts.getOrDefault(e.getKey().substring(0, e.getKey().lastIndexOf("__")) + "__p3", "");
            for (String check : e.getValue().split("\\|")) if (!check.isEmpty() && !p3.contains("|" + check + "|")) regressions.add(e.getKey() + "\t" + check);
        }
        append("regressions.tsv", "name\tcheck", new StringBuilder(regressions.isEmpty() ? "" : String.join("\n", regressions) + "\n"));
        assertEquals("invariant findings:\n" + String.join("\n", invariants), 0, invariants.size());
        assertEquals("candidate regressions against preview3:\n" + String.join("\n", regressions), 0, regressions.size());
        // the requested goal: every candidate debugger label, prompt answer and dock Reload whole words (B bar <= 2 lines); measured, not waived
        assertEquals("candidate cells still breaking words / over two lines:\n" + String.join("\n", goal), 0, goal.size());
    }

    static synchronized void append(String file, String header, StringBuilder rows) throws Exception {
        assertTrue(OUT.isDirectory() || OUT.mkdirs());
        final File f = new File(OUT, file);
        final boolean fresh = !f.exists();
        try (var writer = new java.io.FileWriter(f, java.nio.charset.StandardCharsets.UTF_8, true)) { if (fresh) writer.write(header + "\n"); writer.write(rows.toString()); }
    }

    static String altRow(String name, int slot, String word, String sceneRow) {
        final String[] c = sceneRow.split("\t");
        // scene row columns: 6 arrangement, 9 complete, 10 whole, 11 twoLines, 18 commands
        String detail = "";
        for (String part : c[18].split(" ; ")) if (part.startsWith(new String[] {"action_step", "action_drop", "action_run", "action_reload_command"}[slot] + ":") || (slot == 3 && part.startsWith("action_reload_label:"))) detail += (detail.isEmpty() ? "" : " ; ") + part;
        final String target = detail.contains(":[") ? detail.substring(detail.indexOf(":[") + 2, detail.indexOf(']')) : "";
        final boolean whole = !detail.contains("SPLIT");
        final boolean leq2 = !detail.contains("LINES>2");
        return String.join("\t", name, String.valueOf(slot), word, c[6], String.valueOf(target.split("\\|").length), String.valueOf(whole), String.valueOf(leq2), c[9], detail + " || checks " + c[14] + (slot == 3 ? " || dock " + c[19] : ""));
    }

    // ================================================================ scene (production scene binder, by reflection, as preview3)

    static final String SCENE_HEADER = "name\tskin\tlocale\tprofile\tscene\tvariant\tbarArrangement\tbarH\tpaneViewport\tallComplete\twholeWords\tbarLeq2Lines\ttargets\tlabelInName"
            + "\tnoOverlap\ttextSizesPx\tidOrder\tqueueContext\tcommands\tdockLabels\tcontext";
    static final String LINES_HEADER = "name\tid\ttext\tlineCount\tlineRanges\tmidWordBreak\twidthPx\theightPx\ttextSizePx\tenabled\tvisible\taccessibleName\trectDp(x,y,w,h in root)";

    String scene(String name, String skin, String locale, int p, String sceneName, V v, AppearanceActivity host, boolean zorro, int w, int h, File png,
                 StringBuilder linesOut) throws Exception {
        final String variant = v.id();
        final String[] dbg = v.dbg();
        final float d = host.getResources().getDisplayMetrics().density;
        final Object scene = ViewerPreview3LabelsHostTest.sceneValue(sceneName);
        final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
        host.setContentView(root);
        ViewerPreview3LabelsHostTest.method("bind", AppearanceActivity.class, View.class, scene.getClass(), boolean.class, float.class)
                .invoke(new ActualViewerSceneHostTest(), host, root, scene, zorro, PROFILES[p][2] / 100f);
        final boolean prompt = sceneName.equals("INSPECT_PROMPT");
        final String stepA = v.a11y()[0] != null ? v.a11y()[0] : host.getString(R.string.step_oldest), dropA = v.a11y()[1] != null ? v.a11y()[1] : host.getString(R.string.drop_oldest),
                runA = v.a11y()[2] != null ? v.a11y()[2] : host.getString(R.string.debug_prompt_run);
        final boolean alt = false;
        final List<String> inv = alt ? new ArrayList<>() : invariants;
        // expected [id, text, accessible name or null (= visible)]; preview3's short assignment, with this variant's words
        final List<Object[]> want = new ArrayList<>();
        if (!zorro && prompt) {
            want.add(new Object[] {R.id.debug_prompt_keep, WAIT.get(locale), null});
            want.add(new Object[] {R.id.debug_prompt_step, dbg[0], stepA});
            want.add(new Object[] {R.id.debug_prompt_drop, dbg[1], dropA});
            want.add(new Object[] {R.id.debug_prompt_run, dbg[2], runA});
        } else {
            want.add(new Object[] {R.id.action_step, dbg[0], stepA});
            want.add(new Object[] {R.id.action_drop, dbg[1], dropA});
            want.add(new Object[] {R.id.action_run, dbg[2], runA});
            want.add(new Object[] {R.id.action_reload_command, dbg[3], reloadName(v, locale)});
            if (zorro && prompt) want.add(new Object[] {R.id.debug_prompt_keep, WAIT.get(locale), null});
        }
        for (Object[] a : want) {
            final TextView b = root.findViewById((int) a[0]);
            b.setText((String) a[1]);
            if (a[2] != null) b.setContentDescription((String) a[2]);
        }
        // Visible context in EXISTING text areas: B rephrases its pause hint; E rewrites its oldest helper.
        TextView context = null;
        String contextWant = null;
        if (zorro && v.helper() != null && root.findViewById(R.id.debug_oldest_helper) instanceof TextView helper) { helper.setText(v.helper()); if (v.hintAppend() != null) { context = helper; contextWant = v.helper(); } }
        if (!zorro && v.hintAppend() != null && root.findViewById(R.id.debug_pause_hint) instanceof TextView hint) { contextWant = v.hintAppend(); hint.setText(contextWant); context = hint; }
        // Measure the actual previous hint too, rather than assuming it never split words.
        if (!zorro && v.id().equals("p3") && !locale.equals("en") && root.findViewById(R.id.debug_pause_hint) instanceof TextView hint) { contextWant = hint.getText().toString(); context = hint; }
        // the dock Reload shares the word (preview3 continuation 2): owner action_reload and its listener unchanged, name = visible word
        ((TextView) root.findViewById(R.id.action_reload_label)).setText(dbg[3]);
        root.findViewById(R.id.action_reload).setContentDescription(reloadName(v, locale));
        if (root.findViewById(R.id.action_reload).getTooltipText() != null) root.findViewById(R.id.action_reload).setTooltipText(reloadName(v, locale));
        final LinearLayout dock = root.findViewById(R.id.viewer_task_bar);
        for (int i = 0; i < dock.getChildCount(); i++) if (dock.getChildAt(i).getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.weight = 1; dock.getChildAt(i).setLayoutParams(lp); }
        ViewerPresentation.fitDockLabels(root, dock);
        // ActualViewerSceneHostTest.renderProfiles: measure, host icon aid, the allocation passes, LTR, settle (as preview3)
        final java.lang.reflect.Method resolve = ViewerPreview3LabelsHostTest.method("resolveButtonIcons", View.class), ltr = ViewerPreview3LabelsHostTest.method("forceLtr", View.class),
                relative = ViewerPreview3LabelsHostTest.method("anyRelativeIcon", View.class);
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
        boolean complete = true, whole = true, leq2 = true, targets = true, lin = true, noOverlap = true;
        final StringBuilder commands = new StringBuilder(), sizes = new StringBuilder(), dockLabels = new StringBuilder();
        final List<String> fails = new ArrayList<>();
        final List<View> drawn = new ArrayList<>();
        for (Object[] a : want) {
            final TextView b = root.findViewById((int) a[0]);
            final String id = host.getResources().getResourceEntryName((int) a[0]);
            if (b.getVisibility() != View.VISIBLE || !ViewerCycle10HostTest.isIn(b, root) || !ViewerPreview3LabelsHostTest.shown(b)) { inv.add(name + "\tcommand drawn\t" + id); continue; }
            drawn.add(b);
            final String text = b.getText().toString();
            if (!text.equals(a[1])) inv.add(name + "\texact label\t" + id + " '" + text + "' != '" + a[1] + "'");
            final CharSequence cd = b.getContentDescription();
            if (a[2] != null && (cd == null || !cd.toString().equals(a[2])) && !alt) inv.add(name + "\taccessible name\t" + id + " '" + cd + "' != '" + a[2] + "'");
            final String spoken = cd == null ? text : cd.toString();
            if (!alt) lin &= spoken.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
            for (char ch : (text + spoken).toCharArray()) if (INVISIBLE.indexOf(ch) >= 0) inv.add(name + "\tinvisible character\t" + id + " U+" + Integer.toHexString(ch));
            final android.text.Layout l = b.getLayout();
            boolean ok = l != null && l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
            for (int k = 0; ok && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0 && l.getLineWidth(k) <= l.getWidth() + 0.5f;
            complete &= ok;
            final String[] ranges = ranges(l, text);
            final boolean split = ranges[1].equals("true");
            whole &= !split;
            final boolean inBar = bar != null && ViewerCycle10HostTest.isIn(b, bar);
            final boolean over2 = inBar && l != null && l.getLineCount() > 2;
            leq2 &= !over2;
            targets &= b.getWidth() >= target && b.getHeight() >= target;
            sizes.append(sizes.length() == 0 ? "" : ",").append(id).append('=').append(b.getTextSize());
            linesOut.append(String.join("\t", name, id, text, String.valueOf(l == null ? 0 : l.getLineCount()), ranges[0], ranges[1], String.valueOf(b.getWidth()), String.valueOf(b.getHeight()),
                    String.valueOf(b.getTextSize()), String.valueOf(b.isEnabled()), String.valueOf(b.getVisibility() == View.VISIBLE), spoken, dp(rect(root, b), d))).append('\n');
            commands.append(commands.length() == 0 ? "" : " ; ").append(id).append(":[").append(ranges[0]).append("] ").append(Math.round(b.getWidth() / d)).append('x')
                    .append(Math.round(b.getHeight() / d)).append("dp").append(cd == null ? "" : " a11y='" + cd + "'").append(split ? " SPLIT" : "").append(over2 ? " LINES>2" : "");
        }
        // no overlap between the drawn commands; each inside the screen width (and the B bar inside the window)
        for (int i = 0; i < drawn.size(); i++) {
            final Rect a = rect(root, drawn.get(i));
            if (a.left < 0 || a.right > w) { noOverlap = false; fails.add("bounds:" + host.getResources().getResourceEntryName(drawn.get(i).getId())); }
            for (int j = i + 1; j < drawn.size(); j++) if (Rect.intersects(a, rect(root, drawn.get(j)))) {
                noOverlap = false;
                final Rect o = new Rect(a);
                o.intersect(rect(root, drawn.get(j)));
                fails.add("overlap:" + host.getResources().getResourceEntryName(drawn.get(i).getId()) + "/" + host.getResources().getResourceEntryName(drawn.get(j).getId()) + "(" + dp(o, d) + ")");
            }
        }
        if (bar != null && bar.getVisibility() == View.VISIBLE) {
            final int y = ViewerCycle10HostTest.within(root, bar);
            if (y < 0 || y + bar.getHeight() > h) { noOverlap = false; fails.add("barOutOfWindow"); }
        }
        // the four command ids exist (B: bar order Step, Drop, Run, Reload; E: the tree order), and their enabled flags
        final StringBuilder order = new StringBuilder();
        final List<Integer> seen = new ArrayList<>();
        treeOrder(root, seen);
        for (int id : seen) order.append(order.length() == 0 ? "" : ",").append(host.getResources().getResourceEntryName(id)).append(root.findViewById(id).isEnabled() ? "" : "(disabled)");
        if (seen.size() != 4) inv.add(name + "\tfour command ids\t" + order);
        if (!zorro && !prompt) {
            if (bar == null || bar.getOrientation() != LinearLayout.HORIZONTAL || bar.getChildCount() != 4) inv.add(name + "\tB pinned row of four (no 2x2)\t" + (bar == null ? "none" : bar.getOrientation() + "/" + bar.getChildCount()));
            else for (int i = 0; i < 4; i++) if (bar.getChildAt(i).getId() != COMMANDS[i]) inv.add(name + "\tB bar order\t" + order);
        }
        // the existing queue context stays visible (paused summary and the queue rows)
        final View paused = root.findViewById(R.id.debug_paused), queue = root.findViewById(R.id.debug_queue);
        final boolean queueShown = paused instanceof TextView t && ViewerPreview3LabelsHostTest.shown(t) && t.getText().length() > 0
                && queue instanceof ViewGroup g && ViewerPreview3LabelsHostTest.shown(g) && g.getChildCount() > 0;
        if (!queueShown) inv.add(name + "\tqueue context visible\tdebug_paused/debug_queue");
        final String queueContext = queueShown ? (ViewerCycle10HostTest.isIn(paused, paneContent) && ViewerCycle10HostTest.within(paneContent, paused) < pane.getScrollY() + pane.getHeight() ? "shown-first-frame" : "shown") : "MISSING";
        // E helper names Step and Drop with the same words
        if (zorro && root.findViewById(R.id.debug_oldest_helper) instanceof TextView helper && helper.getVisibility() == View.VISIBLE && !alt
                && !(helper.getText().toString().contains(dbg[0]) && helper.getText().toString().contains(dbg[1]))) inv.add(name + "\thelper vocabulary\t" + helper.getText());
        // ---- dock Reload: exact label/name, label-in-name, complete whole label, target, drawn in the first frame
        {
            final View owner = root.findViewById(R.id.action_reload);
            final TextView label = root.findViewById(R.id.action_reload_label);
            final String text = label.getText().toString().trim(), cd = owner.getContentDescription() == null ? "" : owner.getContentDescription().toString().trim();
            if (!text.equals(dbg[3])) inv.add(name + "\tdock exact label\t'" + text + "' != '" + dbg[3] + "'");
            if (!cd.equals(reloadName(v, locale))) inv.add(name + "\tdock accessible name\t'" + cd + "' != '" + reloadName(v, locale) + "'");
            if (!alt) lin &= cd.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
            final boolean iconOnly = label.getVisibility() == View.GONE;
            final String tip = owner.getTooltipText() == null ? null : owner.getTooltipText().toString().trim();
            if (iconOnly && !reloadName(v, locale).equals(tip)) inv.add(name + "\tdock tooltip (icon-only)\t'" + tip + "' != '" + reloadName(v, locale) + "'");
            for (char ch : (text + cd + (tip == null ? "" : tip)).toCharArray()) if (INVISIBLE.indexOf(ch) >= 0) inv.add(name + "\tinvisible character\tdock U+" + Integer.toHexString(ch));
            final android.text.Layout l = iconOnly ? null : label.getLayout();
            final String raw = label.getText().toString();
            boolean ok = iconOnly || l != null && l.getLineEnd(l.getLineCount() - 1) == raw.length() && l.getHeight() <= label.getHeight() + 1;
            for (int k = 0; ok && l != null && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
            final String[] ranges = iconOnly ? new String[] {"", "false"} : ranges(l, raw);
            final int y = ViewerCycle10HostTest.within(root, owner);
            final boolean inFrame = owner.getVisibility() == View.VISIBLE && y >= 0 && y + owner.getHeight() <= h;
            if (!ok) fails.add("dockComplete");
            if (ranges[1].equals("true")) fails.add("dockWholeWords");
            if (owner.getWidth() < target || owner.getHeight() < target) fails.add("dockTarget");
            if (!inFrame) fails.add("dockInFrame");
            for (int i = 0; i < dock.getChildCount(); i++) for (int j = i + 1; j < dock.getChildCount(); j++)
                if (dock.getChildAt(i).getVisibility() == View.VISIBLE && dock.getChildAt(j).getVisibility() == View.VISIBLE && Rect.intersects(rect(root, dock.getChildAt(i)), rect(root, dock.getChildAt(j)))) { fails.add("dockOverlap"); noOverlap = false; }
            sizes.append(",dock=").append(iconOnly ? "icon-only" : String.valueOf(label.getTextSize()));
            final List<TextView> dockTexts = new ArrayList<>();
            ViewerPreview3LabelsHostTest.texts(dock, dockTexts);
            boolean dockAll = true;
            for (TextView t : dockTexts) {
                final android.text.Layout tl = t.getLayout();
                final String tt = t.getText().toString();
                final String[] tr = ranges(tl, tt);
                boolean tok = tl != null && tl.getLineEnd(tl.getLineCount() - 1) == tt.length() && tl.getHeight() <= t.getHeight() + 1;
                for (int k = 0; tok && k < tl.getLineCount(); k++) tok = tl.getEllipsisCount(k) == 0;
                dockAll &= tok && !tr[1].equals("true");
                dockLabels.append(dockLabels.length() == 0 ? "" : " ; ").append(host.getResources().getResourceEntryName(t.getId() == View.NO_ID ? android.R.id.text1 : t.getId())).append(":[").append(tr[0]).append("] ")
                        .append(Math.round(t.getWidth() / d)).append("dp").append(tok ? "" : " INCOMPLETE").append(tr[1].equals("true") ? " SPLIT" : "");
            }
            if (!dockAll) fails.add("dockAnyLabel");
            linesOut.append(String.join("\t", name, "action_reload_label", raw, String.valueOf(l == null ? 0 : l.getLineCount()), iconOnly ? "(icon-only tooltip='" + tip + "')" : ranges[0], ranges[1],
                    String.valueOf(owner.getWidth()), String.valueOf(owner.getHeight()), iconOnly ? "-" : String.valueOf(label.getTextSize()), String.valueOf(owner.isEnabled()), String.valueOf(inFrame), cd)).append('\n');
            commands.append(" ; action_reload_label:[").append(iconOnly ? "" : ranges[0]).append("] ").append(iconOnly ? "icon-only tooltip='" + tip + "' " : "").append(Math.round(owner.getWidth() / d)).append('x')
                    .append(Math.round(owner.getHeight() / d)).append("dp a11y='").append(cd).append("'").append(ranges[1].equals("true") ? " SPLIT" : "").append(inFrame ? "" : " OUT");
            whole &= !ranges[1].equals("true");
        }
        // the context: exact, shown, whole words, every line reachable in the pane; where it is in the first frame
        String contextState = "-";
        if (contextWant != null) {
            final android.text.Layout cl = context.getLayout();
            final String ct = context.getText().toString();
            final String[] cr = ranges(cl, ct);
            boolean reachable = false;
            String frame = "below";
            if (cl != null && ViewerPreview3LabelsHostTest.shown(context) && ViewerCycle10HostTest.isIn(context, paneContent)) {
                final int top = ViewerCycle10HostTest.within(paneContent, context) + context.getTotalPaddingTop();
                int tallest = 0;
                for (int k = 0; k < cl.getLineCount(); k++) tallest = Math.max(tallest, cl.getLineBottom(k) - cl.getLineTop(k));
                reachable = pane.getHeight() >= tallest && top + cl.getLineBottom(cl.getLineCount() - 1) <= paneContent.getHeight();
                final int lastBottom = top + cl.getLineBottom(cl.getLineCount() - 1);
                frame = lastBottom <= pane.getScrollY() + pane.getHeight() ? "whole-first-frame" : top < pane.getScrollY() + pane.getHeight() ? "starts-first-frame" : "below-first-frame";
            }
            if (!ct.equals(contextWant)) inv.add(name + "\tcontext exact\t" + ct);
            for (char ch : ct.toCharArray()) if (INVISIBLE.indexOf(ch) >= 0) inv.add(name + "\tinvisible character\tcontext U+" + Integer.toHexString(ch));
            if (!reachable) fails.add("contextUnreachable");
            if (cr[1].equals("true")) fails.add("contextSplit");
            contextState = host.getResources().getResourceEntryName(context.getId()) + " " + frame + (reachable ? " reachable" : " UNREACHABLE") + " lines=" + (cl == null ? 0 : cl.getLineCount()) + (cr[1].equals("true") ? " SPLIT" : "") + " ranges=[" + cr[0] + "]";
        }
        if (!complete) fails.add("commandsComplete");
        if (!whole) fails.add("wholeWords");
        if (!leq2) fails.add("barOver2Lines");
        if (!targets) fails.add("targets" + (zorro ? 52 : 48));
        if (!lin) fails.add("labelInName");
        if (!variant.equals("alt")) {
            final StringBuilder s = new StringBuilder("|");
            for (String f : fails) s.append(f).append('|');
            facts.put(name, s.toString());
            facts.put(name + "#sizes", sizes.toString());
            if (!variant.equals("p3")) {
                if (candidate(locale, variant)) for (String f : fails) if (f.equals("wholeWords") || f.equals("barOver2Lines") || f.startsWith("dockWholeWords")) goal.add(name + "\t" + f + "\t" + commands);
                // the same cell's p3 text sizes and id order (no smaller font, nothing removed or reordered)
                final String p3Name = name.substring(0, name.lastIndexOf("__")) + "__p3";
                final String p3Sizes = facts.get(p3Name + "#sizes"), p3Order = facts.get(p3Name + "#order");
                if (p3Sizes != null && !p3Sizes.equals(sizes.toString())) inv.add(name + "\ttext sizes changed\t" + p3Sizes + " -> " + sizes);
                if (p3Order != null && !p3Order.equals(order.toString())) inv.add(name + "\tid order/enabled changed\t" + p3Order + " -> " + order);
            }
            facts.put(name + "#order", order.toString());
        }
        if (png != null) {
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
            root.draw(canvas);
            try (var stream = new FileOutputStream(png)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { bitmap.recycle(); }
            int top = Integer.MAX_VALUE;
            for (View dv : drawn) if (ViewerCycle10HostTest.isIn(dv, paneContent)) top = Math.min(top, ViewerCycle10HostTest.within(paneContent, dv));
            if (top != Integer.MAX_VALUE) {
                final int saved = pane.getScrollY();
                pane.scrollTo(0, Math.max(0, top - Math.round(24 * d)));
                final Bitmap scrolled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                final Canvas c2 = new Canvas(scrolled);
                c2.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                root.draw(c2);
                try (var stream = new FileOutputStream(new File(png.getParentFile(), png.getName().replace(".png", "__cmds.png")))) { assertTrue(scrolled.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { scrolled.recycle(); }
                pane.scrollTo(0, saved);
            }
        }
        if (alt && !inv.isEmpty()) fails.add("altFindings:" + String.join("/", inv).replace('\t', ' '));
        final String arrangement = bar == null ? "E-group" : bar.getVisibility() != View.VISIBLE ? "hidden(prompt)" : bar.getOrientation() == LinearLayout.HORIZONTAL ? "one-row" : "2x2";
        return String.join("\t", name, skin, locale, PROFILE_NAMES[p], sceneName, variant, arrangement, bar == null ? "-" : String.valueOf(bar.getHeight()), String.valueOf(pane.getHeight()),
                String.valueOf(complete), String.valueOf(whole), String.valueOf(leq2), String.valueOf(targets), String.valueOf(lin), String.valueOf(noOverlap) + (alt || fails.stream().anyMatch(f -> f.startsWith("overlap") || f.startsWith("bounds") || f.equals("barOutOfWindow") || f.equals("dockOverlap")) ? "(" + String.join(",", fails) + ")" : ""),
                sizes.toString(), order.toString(), queueContext, commands.toString(), dockLabels.toString(), contextState);
    }

    /**
     * The modal "Request still paused" prompt as the preview3 probe builds it (WebActivity.presentDebugPrompt replica: production adaptDialog/markDialogMessage/
     * pinActions, RECORDING listeners, not WebActivity's). Wait / Drop / Run texts and names from the variant; line ranges, targets, bounds, overlap; then each
     * answer clicked on a fresh dialog must reach its own recorder (keep/-1, drop/-2, run/-3).
     */
    String promptDialog(String name, String locale, V v, AppearanceActivity host, boolean zorro, int w, int h, File png, StringBuilder linesOut, boolean clicks) throws Exception {
        final float d = host.getResources().getDisplayMetrics().density;
        final String dropA = v.a11y()[1] != null ? v.a11y()[1] : host.getString(R.string.drop_oldest), runA = v.a11y()[2] != null ? v.a11y()[2] : host.getString(R.string.debug_prompt_run);
        final String[][] want = {{WAIT.get(locale), null}, {v.dbg()[1], dropA}, {v.dbg()[2], runA}};
        final int[] ids = {android.R.id.button1, android.R.id.button2, android.R.id.button3};
        final int target = Math.round((zorro ? 52 : 48) * d);
        boolean whole = true, complete = true, targets = true, inWindow = true, noOverlap = true, lin = true;
        final StringBuilder buttons = new StringBuilder(), clicked = new StringBuilder();
        final List<String> fails = new ArrayList<>();
        for (int round = -1; round < (clicks ? 3 : 0); round++) {
            final StringBuilder rec = new StringBuilder();
            final Dialog dialog = ViewerPreview3LabelsHostTest.build(host, "prompt-dialog", zorro, rec, new ArrayList<>());
            final View decor = dialog.getWindow().getDecorView();
            for (int i = 0; i < 3; i++) { final TextView b = decor.findViewById(ids[i]); b.setText(want[i][0]); if (want[i][1] != null) b.setContentDescription(want[i][1]); }
            decor.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            ViewerShortLayoutProbeHostTest.settle(decor, w - 96, h);
            if (round < 0) {
                for (int i = 0; i < 3; i++) {
                    final TextView b = decor.findViewById(ids[i]);
                    final String text = b.getText().toString();
                    if (!text.equals(want[i][0])) invariants.add(name + "\tdialog exact label\t" + text);
                    final String spoken = b.getContentDescription() == null ? text : b.getContentDescription().toString();
                    if (want[i][1] != null && !spoken.equals(want[i][1])) invariants.add(name + "\tdialog accessible name\t" + spoken);
                    lin &= spoken.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
                    for (char ch : (text + spoken).toCharArray()) if (INVISIBLE.indexOf(ch) >= 0) invariants.add(name + "\tinvisible character\tdialog");
                    final android.text.Layout l = b.getLayout();
                    final String[] r = ranges(l, text);
                    boolean ok = l != null && l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
                    for (int k = 0; ok && k < l.getLineCount(); k++) ok = l.getEllipsisCount(k) == 0;
                    complete &= ok;
                    whole &= !r[1].equals("true");
                    targets &= b.getWidth() >= Math.round(48 * d) && b.getHeight() >= Math.round(48 * d);
                    final Rect a = rect(decor, b);
                    inWindow &= b.getVisibility() == View.VISIBLE && a.left >= 0 && a.right <= decor.getWidth() && a.top >= 0 && a.bottom <= decor.getHeight();
                    for (int j = i + 1; j < 3; j++) if (Rect.intersects(a, rect(decor, decor.findViewById(ids[j])))) noOverlap = false;
                    linesOut.append(String.join("\t", name, "button" + (i + 1), text, String.valueOf(l == null ? 0 : l.getLineCount()), r[0], r[1], String.valueOf(b.getWidth()), String.valueOf(b.getHeight()),
                            String.valueOf(b.getTextSize()), String.valueOf(b.isEnabled()), String.valueOf(b.getVisibility() == View.VISIBLE), spoken, dp(a, d))).append('\n');
                    buttons.append(buttons.length() == 0 ? "" : " ; ").append("button").append(i + 1).append(":[").append(r[0]).append("] ").append(Math.round(b.getWidth() / d)).append('x').append(Math.round(b.getHeight() / d))
                            .append("dp").append(want[i][1] == null ? "" : " a11y='" + spoken + "'").append(r[1].equals("true") ? " SPLIT" : "");
                }
                ViewerShortLayoutProbeHostTest.draw(decor, host, w, h, png);
            } else {
                assertTrue(name + " click " + round, decor.findViewById(ids[round]).performClick());
                ShadowLooper.idleMainLooper();
                final String expect = new String[] {"keep/-1;", "drop/-2;", "run/-3;"}[round];
                clicked.append(clicked.length() == 0 ? "" : ",").append(rec.length() == 0 ? "(none)" : rec.toString());
                if (!rec.toString().equals(expect)) invariants.add(name + "\tdialog listener\tbutton" + (round + 1) + " recorded '" + rec + "' expected '" + expect + "'");
            }
            if (dialog.isShowing()) dialog.dismiss();
            ShadowLooper.idleMainLooper();
        }
        if (!whole) fails.add("wholeWords");
        if (!complete) fails.add("dialogComplete");
        if (!targets) fails.add("dialogTargets48");
        if (!inWindow) fails.add("dialogInWindow");
        if (!noOverlap) fails.add("dialogOverlap");
        if (!lin) fails.add("labelInName");
        final StringBuilder f = new StringBuilder("|");
        for (String x : fails) f.append(x).append('|');
        facts.put(name, f.toString());
        if (candidate(locale, v.id()) && !whole) goal.add(name + "\twholeWords\t" + buttons);
        return String.join("\t", name, v.id(), String.valueOf(whole), String.valueOf(complete), String.valueOf(targets), String.valueOf(inWindow), String.valueOf(noOverlap), String.valueOf(lin),
                clicks ? clicked.toString() : "-", buttons.toString());
    }

    /** {"line1|line2", "true" when a line ends inside a word (no whitespace on either side of the break)}, from the real Layout. */
    static String[] ranges(android.text.Layout l, String text) {
        final StringBuilder s = new StringBuilder();
        boolean split = false;
        for (int k = 0; l != null && k < l.getLineCount(); k++) {
            final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
            s.append(k == 0 ? "" : "|").append(text.substring(s0, e0).trim());
            if (k < l.getLineCount() - 1 && e0 > 0 && e0 < text.length() && !Character.isWhitespace(text.charAt(e0 - 1)) && !Character.isWhitespace(text.charAt(e0))) split = true;
        }
        return new String[] {s.toString(), String.valueOf(split)};
    }

    static String dp(Rect r, float d) { return Math.round(r.left / d) + "," + Math.round(r.top / d) + "," + Math.round(r.width() / d) + "x" + Math.round(r.height() / d); }

    static Rect rect(View root, View v) {
        int x = 0, y = 0;
        for (View c = v; c != root && c != null; c = c.getParent() instanceof View p ? p : null) { x += c.getLeft() - (c == v ? 0 : c.getScrollX()); y += c.getTop() - (c == v ? 0 : c.getScrollY()); }
        return new Rect(x, y, x + v.getWidth(), y + v.getHeight());
    }

    static void treeOrder(View v, List<Integer> out) {
        for (int id : COMMANDS) if (v.getId() == id && !out.contains(id)) out.add(id);
        if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) treeOrder(g.getChildAt(i), out);
    }
}
