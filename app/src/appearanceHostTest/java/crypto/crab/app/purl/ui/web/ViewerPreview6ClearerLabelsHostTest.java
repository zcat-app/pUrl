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
 * P-054 DISPOSABLE PREVIEW6 PROBE (2026-10-27), not a production test. Spanish and Russian only. Debugger word breaks: the PRIOR trials ("p3" = preview4 final
 * labels, "p5" = preview5's failed trial) against the IMPROVED wording ("n*"), both skins (B Clear, E Zorro), phone 411x891 and compact 320x480 at 100%/200%, through
 * the production layout, scene binder (ActualViewerSceneHostTest, by reflection, unchanged) and ViewerPresentation.apply.
 * The preview changes only visible texts and accessible names (setText/setContentDescription after production built the views): the four command labels, the
 * visible explanation (B debug_pause_hint, E debug_oldest_helper) and, where a variant says so, the pause-heading text (enable_debug). Nothing else is changed:
 * no font size, spacing, hyphenation, layout, ids or listeners. Debugger listeners are NOT wired in this host scene (production wires them in WebActivity.onCreate);
 * the modal prompt records its own listeners. Line ranges come from the real TextView Layout. The sweep tests (sweepWords/sweepTexts) are exploratory
 * measurements and are never an acceptance check. Output: build/viewer-preview6.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerPreview6ClearerLabelsHostTest {
    static final File OUT = new File("build/viewer-preview6");
    static final int[][] PROFILES = ViewerShortLayoutProbeHostTest.PROFILES;
    static final String[] PROFILE_NAMES = ViewerShortLayoutProbeHostTest.PROFILE_NAMES;
    static final Map<String, String> WAIT = ViewerPreview3LabelsHostTest.WAIT;

    /** One resolved wording for one profile: labels {Step, Drop, Run, Reload}, accessible names {Step, Drop, Run} (null = production), spoken Reload name, visible explanation (B hint / E helper), heading override. */
    record V(String id, String[] dbg, String[] a11y, String reload, String hintAppend, String helper, String title, boolean candidate, String zorroHint) {
        V(String id, String[] dbg, String[] a11y, String reload, String hintAppend, String helper, String title, boolean candidate) { this(id, dbg, a11y, reload, hintAppend, helper, title, candidate, null); }
    }
    static final String[] NONE = {null, null, null};

    // ---- prior wording, reproduced exactly from the preview5 fixture (p3 = preview4 final selection, p5 = preview5's failed trial)
    static final String[] ES_A11Y = {null, "Anula la solicitud o respuesta en pausa más antigua", "Sigue: reanuda toda la actividad en pausa, desactiva la depuración"};
    static String esHint(String drop, String run) { return "La actividad en pausa espera tu decisión. El tiempo no envía ni descarta. " + drop + " solo la primera solicitud o respuesta; no borra un envío ya hecho. " + run + " reanuda toda la actividad en pausa y desactiva la depuración."; }
    static String esHelper(String drop, String run) { return "Paso y " + drop + " afectan la primera solicitud o respuesta del aviso. Un envío ya hecho no se puede borrar. " + run + " reanuda toda la actividad en pausa y desactiva la depuración. El tiempo no envía ni descarta."; }
    static String esReloadHint(String label) { return "La actividad en pausa espera tu decisión. El tiempo no envía ni descarta. Anula: primera solicitud o respuesta; lo enviado no se deshace. Sigue: reanuda toda la actividad y apaga la depuración. " + label + ": nuevo GET de esta página; no reenvía formularios."; }
    static String esReloadHelper(String label) { return "Paso y Anula: primera solicitud o respuesta del aviso; lo enviado no se deshace. Sigue: reanuda toda la actividad y apaga la depuración. El tiempo no envía ni descarta. " + label + ": nuevo GET de esta página; no reenvía formularios."; }
    static final String[] RU_A11Y = {null, null, "Пуск: возобновить всю работу на паузе, выключить отладку"};
    static final String RU_HINT = "Операции на паузе ждут решения. Время ничего не пошлёт и не отбросит. Пуск возобновляет всю работу на паузе и выключает отладку.";
    static final String RU_HELPER = "Шаг и Отбросить действуют на самый старый запрос или ответ в уведомлении. Отправленное нельзя отменить. Пуск возобновляет всю работу на паузе и выключает отладку. Время ничего не отправляет и не отбрасывает.";
    static final String RU_DENY_HINT = "Операции на паузе ждут решения. Время ничего не отправит и не отбросит. Отказ: самый старый запрос или ответ; отправленное не отменить. Пуск возобновляет всю работу и выключает отладку.";
    static final String RU_DENY_HELPER = "Шаг и Отказ: самый старый запрос или ответ в уведомлении; отправленное не отменить. Пуск возобновляет всю работу и выключает отладку. Время ничего не отправит и не отбросит.";
    static final String RU_DENY_A11Y = "Отказ: отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить";

    static V prior(String locale, String id) {
        if (locale.equals("es")) return id.equals("p3")
                ? new V("p3", new String[] {"Paso", "Anula", "Sigue", "Recargar"}, ES_A11Y, "Recargar", esHint("Anula", "Sigue"), esHelper("Anula", "Sigue"), null, false)
                : new V("p5", new String[] {"Paso", "Anula", "Sigue", "Carga"}, ES_A11Y, "Carga: recarga la página actual con GET, sin reenviar formularios", esReloadHint("Carga"), esReloadHelper("Carga"), null, false);
        return id.equals("p3")
                ? new V("p3", new String[] {"Шаг", "Отбросить", "Пуск", "Обновить"}, RU_A11Y, "Обновить", RU_HINT, RU_HELPER, null, false)
                : new V("p5", new String[] {"Шаг", "Отказ", "Пуск", "Обнови"}, new String[] {null, RU_DENY_A11Y, RU_A11Y[2]}, "Обнови: загрузить текущую страницу новым GET, не отправляя форму снова", RU_DENY_HINT, RU_DENY_HELPER, null, false);
    }

    /** IMPROVED wording, by profile (the label may differ between the 100% and 200% profiles; see the report). IMPROVED_IDS lists the variant ids per locale. */
    static final Map<String, List<String>> IMPROVED_IDS = Map.of("es", List.of("n1", "x1"), "ru", List.of("n1", "x1"));
    static boolean scaled(int p) { return PROFILE_NAMES[p].endsWith("-200"); }

    // Spanish: n1 = "Recargar" where it fits whole, "Otra vez" (two whole words) at 200%; x1 = measured alternative "Carga web" at 200% (not counted; see report).
    static String esFinalHint(String d, String r, String l) { return "Lo pausado espera tu decisión. El tiempo no envía ni descarta. " + d + ": solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace. " + r + ": reanuda todo lo pausado y apaga la depuración. " + l + ": vuelve a cargar esta página; no reenvía formularios."; }
    static String esFinalHelper(String d, String r, String l) { return "Paso y " + d + ": solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace. " + r + ": reanuda todo lo pausado y apaga la depuración. " + l + ": vuelve a cargar esta página; no reenvía formularios."; }
    static final String ES_ZORRO_HINT = "Lo pausado espera tu decisión. El tiempo no envía ni descarta.";
    static final String RU_ZORRO_HINT = "Запросы на паузе ждут вас; время их не отправит и не отбросит.";
    // Russian: n1 = "Отказ" everywhere, "Обновить" where it fits whole, "Ещё раз" at 200%; x1 = measured alternative "Стоп" (fits every cell; rejected as ambiguous, see report).
    static String ruFinalHint(String d, String r, String l) { return "Запросы на паузе ждут вас; время их не отправит и не отбросит. " + d + ": только самый старый запрос или ответ; отправленное не вернуть. " + r + ": снимает всё с паузы и выключает отладку. " + l + ": заново загрузит страницу; формы не уйдут повторно."; }
    static String ruFinalHelper(String d, String r, String l) { return "Шаг и " + d + ": только самый старый запрос или ответ; отправленное не вернуть. " + r + ": снимает всё с паузы и выключает отладку. " + l + ": заново загрузит страницу; формы не уйдут повторно."; }

    static V improved(String locale, String id, int p) {
        final boolean big = scaled(p), cand = id.startsWith("n");
        if (locale.equals("es")) {
            final String reload = !big ? "Recargar" : id.equals("n1") ? "Otra vez" : "Carga web";
            return new V(id, new String[] {"Paso", "Anula", "Sigue", reload}, ES_A11Y, big ? reload + ": vuelve a cargar la página actual; no reenvía formularios" : reload,
                    esFinalHint("Anula", "Sigue", reload), esFinalHelper("Anula", "Sigue", reload), "Pausar nuevas solicitudes", cand, ES_ZORRO_HINT);
        }
        final String drop = id.equals("n1") ? "Отказ" : "Стоп", reload = big ? "Ещё раз" : "Обновить";
        return new V(id, new String[] {"Шаг", drop, "Пуск", reload}, new String[] {null, drop + ": отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить", RU_A11Y[2]},
                big ? reload + ": заново загрузить текущую страницу; формы повторно не отправляются" : reload, ruFinalHint(drop, "Пуск", reload), ruFinalHelper(drop, "Пуск", reload), "Ставить новые запросы на паузу", cand, RU_ZORRO_HINT);
    }

    static List<String> ids(String locale) {
        final List<String> ids = new ArrayList<>(List.of("p3", "p5"));
        ids.addAll(IMPROVED_IDS.get(locale));
        return ids;
    }
    static V resolve(String locale, String id, int p) { return id.startsWith("p") ? prior(locale, id) : improved(locale, id, p); }
    static boolean candidate(String locale, String variant) { return variant.startsWith("n"); }
    static String reloadName(V v, String locale) { return v.reload(); }

    /** Failing checks of production text/labels that no wording change in this preview can reach (reported, never counted as passes): the inline prompt message, the paused summary and the dock's other labels. The pause heading and Zorro's pause hint are NOT ambient: improved variants replace them and must pass. */
    static final java.util.Set<String> AMBIENT = java.util.Set.of("promptMessageSplit", "promptMessageIncomplete", "promptMessageUnreachable", "pausedSummarySplit", "pausedSummaryIncomplete", "pausedSummaryUnreachable", "dockAnyLabel");
    static final String INVISIBLE = "​‌‍⁠﻿­";
    static final int[] COMMANDS = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};

    final List<String> invariants = new ArrayList<>(), goal = new ArrayList<>();
    final Map<String, String> facts = new HashMap<>();
    View lastRoot;

    @Test public void clearSpanish() throws Exception { run("es", Appearance.Skin.CLEAR); }
    @Test public void clearRussian() throws Exception { run("ru", Appearance.Skin.CLEAR); }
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
                for (String scene : new String[] {"INSPECT_PAUSED", "INSPECT_PROMPT"}) for (String vid : ids(locale)) {
                    final V v = resolve(locale, vid, p);
                    final String name = skinName + "__" + locale + "__" + PROFILE_NAMES[p] + "__" + (scene.equals("INSPECT_PAUSED") ? "debugger" : "debugger-prompt") + "__" + v.id();
                    scenes.append(scene(name, skinName, locale, p, scene, v, host, zorro, w, h, new File(frames, name + ".png"), lines)).append('\n');
                }
                // the modal debugger prompt (WebActivity.presentDebugPrompt replica from the preview3 probe, recording listeners)
                for (String vid : ids(locale)) {
                    final V v = resolve(locale, vid, p);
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
            + "\tnoOverlap\ttextSizesPx\tidOrder\tqueueContext\tcommands\tdockLabels\tcontext\twatched\tfails";
    static final String LINES_HEADER = "name\tid\ttext\tlineCount\tlineRanges\tmidWordBreak\twidthPx\theightPx\ttextSizePx\tenabled\tvisible\taccessibleName\trectDp(x,y,w,h in root)";

    String scene(String name, String skin, String locale, int p, String sceneName, V v, AppearanceActivity host, boolean zorro, int w, int h, File png,
                 StringBuilder linesOut) throws Exception {
        final String variant = v.id();
        final String[] dbg = v.dbg();
        final float d = host.getResources().getDisplayMetrics().density;
        final Object scene = ViewerPreview3LabelsHostTest.sceneValue(sceneName);
        final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
        lastRoot = root;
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
        // The pause heading keeps its production text unless a variant overrides it (preview-only text; same TextView, size and layout).
        if (v.title() != null && root.findViewById(R.id.enable_debug) instanceof TextView heading) heading.setText(v.title());
        // E also shows its production pause hint; a variant may replace that text (same TextView). It is measured below as watched "pauseHint".
        if (zorro && v.zorroHint() != null && root.findViewById(R.id.debug_pause_hint) instanceof TextView zhint) zhint.setText(v.zorroHint());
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
        final StringBuilder completeDetail = new StringBuilder(), watched = new StringBuilder();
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
            if (!ok) completeDetail.append(id).append(" layoutH=").append(l == null ? -1 : l.getHeight()).append(" availH=").append(b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom())
                    .append(" lines=").append(l == null ? 0 : l.getLineCount()).append(" end=").append(l == null ? -1 : l.getLineEnd(l.getLineCount() - 1)).append('/').append(text.length()).append(" ell=").append(ellipsisDetail(l)).append("; ");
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
            commands.append(completeDetail.length() == 0 ? "" : " ; INCOMPLETE{" + completeDetail + "}").append(" ; action_reload_label:[").append(iconOnly ? "" : ranges[0]).append("] ").append(iconOnly ? "icon-only tooltip='" + tip + "' " : "").append(Math.round(owner.getWidth() / d)).append('x')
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
        // Other explanatory text on the same screen: the pause heading (changed only by a variant title), the inline prompt message and the paused summary
        // (production texts, unchanged; URLs may break by design). Each is measured for completeness, word breaks and reachability in the pane.
        // E also shows its production pause hint (debug_pause_hint) above the queue; in B that same view is the measured context above, so it is watched only for E.
        for (int wid : new int[] {R.id.enable_debug, R.id.debug_prompt_message, R.id.debug_paused, R.id.debug_pause_hint}) {
            if (wid == R.id.debug_pause_hint && !zorro) continue;
            if (!(root.findViewById(wid) instanceof TextView t) || !ViewerPreview3LabelsHostTest.shown(t) || t.getLayout() == null || t.getText().length() == 0) continue;
            final android.text.Layout wl = t.getLayout();
            final String wt = t.getText().toString(), wname = host.getResources().getResourceEntryName(wid);
            final String[] wr = rangesNoUrl(wl, wt);
            boolean wok = wl.getLineEnd(wl.getLineCount() - 1) == wt.length();
            for (int k = 0; wok && k < wl.getLineCount(); k++) wok = wl.getEllipsisCount(k) == 0;
            boolean wreach = false;
            if (ViewerCycle10HostTest.isIn(t, paneContent)) {
                final int top = ViewerCycle10HostTest.within(paneContent, t) + t.getTotalPaddingTop();
                wreach = top + wl.getLineBottom(wl.getLineCount() - 1) <= paneContent.getHeight();
            }
            final String key = wid == R.id.enable_debug ? "heading" : wid == R.id.debug_prompt_message ? "promptMessage" : wid == R.id.debug_pause_hint ? "pauseHint" : "pausedSummary";
            if (wr[1].equals("true")) fails.add(key + "Split");
            if (!wok) fails.add(key + "Incomplete");
            if (!wreach) fails.add(key + "Unreachable");
            watched.append(watched.length() == 0 ? "" : " ; ").append(wname).append(" lines=").append(wl.getLineCount()).append(wr[1].equals("true") ? " SPLIT" : "").append(wok ? "" : " INCOMPLETE")
                    .append(wreach ? "" : " UNREACHABLE").append(" [").append(wr[0]).append(']');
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
                if (candidate(locale, variant)) for (String f : fails) if (!AMBIENT.contains(f)) goal.add(name + "\t" + f + "\t" + commands + " || watched " + watched);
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
            // The real heading and explanation TextViews drawn whole (the pane shows only part of them in compact cells): "__text.png"
            final List<TextView> texts = new ArrayList<>();
            if (root.findViewById(R.id.enable_debug) instanceof TextView heading && ViewerPreview3LabelsHostTest.shown(heading)) texts.add(heading);
            if (context != null && ViewerPreview3LabelsHostTest.shown(context)) texts.add(context);
            if (!texts.isEmpty()) {
                final int gap = Math.round(8 * d);
                int bw = 1, bh = 0;
                for (TextView t : texts) { bw = Math.max(bw, t.getWidth()); bh += t.getHeight() + gap; }
                final Bitmap textBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                final Canvas tc = new Canvas(textBitmap);
                tc.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                int y = 0;
                for (TextView t : texts) { tc.save(); tc.translate(0, y); t.draw(tc); tc.restore(); y += t.getHeight() + gap; }
                try (var stream = new FileOutputStream(new File(png.getParentFile(), png.getName().replace(".png", "__text.png")))) { assertTrue(textBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); } finally { textBitmap.recycle(); }
            }
        }
        if (alt && !inv.isEmpty()) fails.add("altFindings:" + String.join("/", inv).replace('\t', ' '));
        final String arrangement = bar == null ? "E-group" : bar.getVisibility() != View.VISIBLE ? "hidden(prompt)" : bar.getOrientation() == LinearLayout.HORIZONTAL ? "one-row" : "2x2";
        return String.join("\t", name, skin, locale, PROFILE_NAMES[p], sceneName, variant, arrangement, bar == null ? "-" : String.valueOf(bar.getHeight()), String.valueOf(pane.getHeight()),
                String.valueOf(complete), String.valueOf(whole), String.valueOf(leq2), String.valueOf(targets), String.valueOf(lin), String.valueOf(noOverlap) + (alt || fails.stream().anyMatch(f -> f.startsWith("overlap") || f.startsWith("bounds") || f.equals("barOutOfWindow") || f.equals("dockOverlap")) ? "(" + String.join(",", fails) + ")" : ""),
                sizes.toString(), order.toString(), queueContext, commands.toString(), dockLabels.toString(), contextState, watched.toString(), String.join(",", fails));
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

    /** Per line: ellipsisCount@lineWidthPx/layoutWidthPx, for the incomplete-command diagnostics. */
    static String ellipsisDetail(android.text.Layout l) {
        final StringBuilder s = new StringBuilder("[");
        for (int k = 0; l != null && k < l.getLineCount(); k++) s.append(k == 0 ? "" : ",").append(l.getEllipsisCount(k)).append('@').append(Math.round(l.getLineWidth(k))).append('/').append(l.getWidth());
        return s.append(']').toString();
    }

    /** As {@link #ranges}, but a break inside a URL-like run (contains '/' or ':') is by design (ViewerUrlTextView) and is not a split. */
    static String[] rangesNoUrl(android.text.Layout l, String text) {
        final StringBuilder s = new StringBuilder();
        boolean split = false;
        for (int k = 0; l != null && k < l.getLineCount(); k++) {
            final int s0 = l.getLineStart(k), e0 = l.getLineEnd(k);
            s.append(k == 0 ? "" : "|").append(text.substring(s0, e0).trim());
            if (k < l.getLineCount() - 1 && e0 > 0 && e0 < text.length() && !Character.isWhitespace(text.charAt(e0 - 1)) && !Character.isWhitespace(text.charAt(e0))) {
                int a = e0, b = e0;
                while (a > 0 && !Character.isWhitespace(text.charAt(a - 1))) a--;
                while (b < text.length() && !Character.isWhitespace(text.charAt(b))) b++;
                final String run = text.substring(a, b);
                if (!run.contains("/") && !run.contains(":")) split = true;
            }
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

    // ================================================================ exploratory sweeps (data only; no acceptance)

    /** Candidate command words per locale/slot (0 Step, 1 Drop, 2 Run, 3 Reload), measured against the REAL button paints and widths of each cell. */
    static final Map<String, Object[][]> WORDS = Map.of(
            "es", new Object[][] {{3, "Recargar"}, {3, "Recarga"}, {3, "Carga"}, {3, "Cargar"}, {3, "Nueva carga"}, {3, "Otra vez"}, {3, "De nuevo"}, {3, "Carga web"}, {3, "Repetir"}, {3, "Actualizar"},
                    {3, "Actualiza"}, {3, "Refrescar"}, {3, "Volver"}, {3, "Volver a cargar"}, {3, "Cargar otra vez"}, {3, "Otra carga"}, {3, "Nueva"}, {1, "Anula"}, {1, "Descarta"}, {1, "Descartar"}, {1, "Quita"}, {1, "Rechaza"}},
            "ru", new Object[][] {{3, "Обновить"}, {3, "Обнови"}, {3, "Заново"}, {3, "Ещё раз"}, {3, "Повтор"}, {3, "Повторить"}, {3, "Снова"}, {3, "Опять"}, {3, "Загрузить"}, {3, "Загрузка"}, {3, "Перезагрузка"}, {3, "Обновка"},
                    {3, "Загрузи ещё"}, {3, "Обнови страницу"}, {3, "Новая загрузка"}, {1, "Отбросить"}, {1, "Отказ"}, {1, "Сброс"}, {1, "Отбой"}, {1, "Нет"}, {1, "Прочь"}, {1, "Стоп"}, {1, "Бросить"}, {1, "Убрать"},
                    {1, "Не слать"}, {1, "Не пускать"}, {1, "Отклонить"}, {1, "Отмена"}, {1, "Брось"}, {1, "Выкинь"}, {1, "Долой"}, {1, "Отбросить"}, {1, "Откажи"}, {1, "Не надо"}, {1, "Не нужно"}, {1, "Убери"}});

    @Test public void sweepWordsSpanish() throws Exception { sweepWords("es"); }
    @Test public void sweepWordsRussian() throws Exception { sweepWords("ru"); }

    private void sweepWords(String locale) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final StringBuilder rows = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        for (Appearance.Skin skin : new Appearance.Skin[] {Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
            final boolean zorro = skin == Appearance.Skin.ZORRO;
            for (int p = 0; p < PROFILES.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final float d = host.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                    scene((zorro ? "E" : "B") + "__" + locale + "__" + PROFILE_NAMES[p] + "__sweep__p3", zorro ? "E" : "B", locale, p, "INSPECT_PAUSED", prior(locale, "p3"), host, zorro, w, h, null, new StringBuilder());
                    for (Object[] c : WORDS.get(locale)) {
                        final int slot = (int) c[0];
                        final String word = (String) c[1];
                        final TextView b = lastRoot.findViewById(COMMANDS[slot]);
                        rows.append(measureWord(zorro ? "E" : "B", locale, PROFILE_NAMES[p], slot, "button", word, b, b.getLayout() == null ? 0 : b.getLayout().getWidth(), d)).append('\n');
                        if (slot == 3) {
                            final TextView dockLabel = lastRoot.findViewById(R.id.action_reload_label);
                            if (dockLabel.getVisibility() == View.VISIBLE && dockLabel.getLayout() != null) rows.append(measureWord(zorro ? "E" : "B", locale, PROFILE_NAMES[p], slot, "dock", word, dockLabel, dockLabel.getLayout().getWidth(), d)).append('\n');
                            else rows.append(String.join("\t", zorro ? "E" : "B", locale, PROFILE_NAMES[p], "3", "dock", word, "-", "-", "-", "-", "icon-only")).append('\n');
                        }
                    }
                } finally { controller.pause().stop().destroy(); }
            }
        }
        append("sweep-words.tsv", "skin\tlocale\tprofile\tslot\twhere\tword\tnaturalPx\tavailPx\tlines\tlongestWordPx\tfitsWhole(noHyphen)", rows);
    }

    static String measureWord(String skin, String locale, String profile, int slot, String where, String word, TextView b, int avail, float d) {
        final android.text.TextPaint paint = b.getPaint();
        final float natural = android.text.Layout.getDesiredWidth(word, paint);
        float longest = 0;
        for (String part : word.split(" ")) longest = Math.max(longest, android.text.Layout.getDesiredWidth(part, paint));
        final int lines = avail <= 0 ? 0 : android.text.StaticLayout.Builder.obtain(word, 0, word.length(), paint, avail).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE)
                .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE).build().getLineCount();
        return String.join("\t", skin, locale, profile, String.valueOf(slot), where, word, String.valueOf(Math.round(natural)), String.valueOf(avail), String.valueOf(lines), String.valueOf(Math.round(longest)), String.valueOf(longest <= avail));
    }

    // ---- text candidates ({D} drop label, {R} run label, {L} reload label); each is {id, B hint, E helper (names Step and Drop), heading or null}
    static String fill(String t, String d, String r, String l) { return t.replace("{D}", d).replace("{R}", r).replace("{L}", l); }

    static final Map<String, String[][]> TEXTS = Map.of(
            "es", new String[][] {
                    {"t1", "Lo pausado espera tu decisión; el tiempo no lo envía ni lo descarta. {D}: solo la solicitud o respuesta más antigua; lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: vuelve a cargar esta página; no reenvía formularios.",
                            "Paso y {D}: solo la solicitud o respuesta más antigua del aviso; lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: vuelve a cargar esta página; no reenvía formularios. El tiempo no envía ni descarta."},
                    {"t2", "El tiempo no envía ni descarta nada: lo pausado espera tu decisión. {D} descarta solo la solicitud o respuesta más antigua; lo enviado no se deshace. {R} reanuda todo y apaga la depuración. {L} carga de nuevo esta página, sin reenviar formularios.",
                            "Paso y {D} actúan sobre la solicitud o respuesta más antigua del aviso. {D} no deshace lo enviado. {R} reanuda todo y apaga la depuración. {L} carga de nuevo esta página, sin reenviar formularios. El tiempo no envía ni descarta nada."},
                    {"t3", "Lo pausado espera tu decisión. El tiempo no envía ni descarta. {D}: solo la solicitud o respuesta más antigua; lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: nueva carga de esta página; no reenvía formularios.",
                            "Paso y {D}: solo la solicitud o respuesta más antigua del aviso. Lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: nueva carga de esta página; no reenvía formularios. El tiempo no envía ni descarta."},
                    {"t4", "Nada pausado se envía ni se descarta por el tiempo. {D}: solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: vuelve a pedir esta página; no reenvía formularios.",
                            "Paso y {D}: solo lo más antiguo del aviso (solicitud o respuesta); lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: vuelve a pedir esta página; no reenvía formularios. Nada se envía ni se descarta por el tiempo."},
                    {"t5", "Lo pausado espera tu decisión; el tiempo no envía ni descarta. {D}: la solicitud o respuesta más antigua; lo enviado no se deshace. {R}: reanuda todo, sin depuración. {L}: carga esta página otra vez; no reenvía formularios.",
                            "Paso y {D}: la solicitud o respuesta más antigua del aviso; lo enviado no se deshace. {R}: reanuda todo, sin depuración. {L}: carga esta página otra vez; no reenvía formularios. El tiempo no envía ni descarta."},
                    {"t6", "Esperan tu decisión. El tiempo no envía ni descarta. {D}: solo la solicitud o respuesta más antigua; lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: otra carga de esta página; no reenvía formularios.",
                            "Paso y {D}: solo la solicitud o respuesta más antigua del aviso. Lo enviado no se deshace. {R}: reanuda todo y apaga la depuración. {L}: otra carga de esta página; no reenvía formularios. El tiempo no envía ni descarta."}},
            "ru", new String[][] {
                    {"t1", "Пауза ждёт вашего решения; время ничего не отправит и не отбросит. {D}: самый старый запрос или ответ; отправленное не вернуть. {R}: возобновляет всё и выключает отладку. {L}: заново загружает эту страницу; формы не отправляются повторно.",
                            "Шаг и {D}: самый старый запрос или ответ в уведомлении; отправленное не вернуть. {R}: возобновляет всё и выключает отладку. {L}: заново загружает эту страницу; формы не отправляются повторно. Время ничего не отправит и не отбросит."},
                    {"t2", "Запросы на паузе ждут решения. Время их не отправит и не отбросит. {D}: самый старый запрос или ответ; отправку не вернуть. {R}: возобновляет всё, выключает отладку. {L}: заново загружает страницу; формы не отправляются.",
                            "Шаг и {D}: самый старый запрос или ответ в уведомлении. Отправку не вернуть. {R}: возобновляет всё, выключает отладку. {L}: заново загружает страницу; формы не отправляются. Время ничего не отправит и не отбросит."},
                    {"t3", "Время ничего не отправляет и не отбрасывает: пауза ждёт вас. {D}: только самый старый запрос или ответ; ушедшее не вернуть. {R}: всё продолжается, отладка выключена. {L}: страница загружается заново; формы не уходят снова.",
                            "Шаг и {D}: только самый старый запрос или ответ в уведомлении; ушедшее не вернуть. {R}: всё продолжается, отладка выключена. {L}: страница загружается заново; формы не уходят снова. Время ничего не отправляет и не отбрасывает."},
                    {"t4", "Пауза ждёт вас. Время ничего не отправит и не отбросит. {D}: самый старый запрос или ответ; отправку не вернуть. {R}: возобновляет всё и выключает отладку. {L}: загрузить эту страницу снова; формы не отправляются снова.",
                            "Шаг и {D}: самый старый запрос или ответ в уведомлении; отправку не вернуть. {R}: возобновляет всё и выключает отладку. {L}: загрузить эту страницу снова; формы не отправляются снова. Время ничего не отправит и не отбросит."},
                    {"t5", "Пауза ждёт вашего решения. Время ничего не отправит и не отбросит. {D}: самый старый запрос или ответ. Отправку не вернуть. {R}: возобновляет всё и выключает отладку. {L}: заново загрузить страницу; формы не уйдут снова.",
                            "Шаг и {D}: самый старый запрос или ответ в уведомлении. Отправку не вернуть. {R}: возобновляет всё и выключает отладку. {L}: заново загрузить страницу; формы не уйдут снова. Время ничего не отправит и не отбросит."}});

    /** Pause-heading candidates (preview-only text of enable_debug); the first is the production text. */
    static final Map<String, String[]> TITLES = Map.of(
            "es", new String[] {"Pausar solicitudes nuevas", "Pausar nuevas solicitudes", "Pausar peticiones nuevas", "Pausar las nuevas solicitudes", "Pausar solicitudes futuras", "Pausar al enviar"},
            "ru", new String[] {"Приостанавливать новые запросы", "Ставить новые запросы на паузу", "Пауза для новых запросов", "Пауза новых запросов"});
    /** Reload/Drop/Run label sets used while sweeping texts: {id, drop100, reload100, drop200, reload200}. */
    static final Map<String, String[][]> LABELSETS = Map.of(
            "es", new String[][] {{"L1", "Anula", "Recargar", "Anula", "Nueva carga"}, {"L2", "Anula", "Recargar", "Anula", "Carga web"}, {"L3", "Anula", "Recargar", "Anula", "Otra vez"}},
            "ru", new String[][] {{"L1", "Отбросить", "Обновить", "Отказ", "Обнови"}, {"L2", "Отказ", "Обновить", "Отказ", "Ещё раз"}});

    @Test public void sweepTextsSpanish() throws Exception { sweepTexts("es"); }
    @Test public void sweepTextsRussian() throws Exception { sweepTexts("ru"); }

    private void sweepTexts(String locale) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final StringBuilder rows = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        final String[] run = locale.equals("es") ? new String[] {"Sigue"} : new String[] {"Пуск"};
        for (Appearance.Skin skin : new Appearance.Skin[] {Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
            final boolean zorro = skin == Appearance.Skin.ZORRO;
            for (int p = 0; p < PROFILES.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final float d = host.getResources().getDisplayMetrics().density;
                    final int w = Math.round(PROFILES[p][0] * d), h = Math.round(PROFILES[p][1] * d);
                    final V base = prior(locale, "p3");
                    for (String[] ls : LABELSETS.get(locale)) for (String[] t : TEXTS.get(locale)) {
                        final String drop = scaled(p) ? ls[3] : ls[1], reload = scaled(p) ? ls[4] : ls[2];
                        final String[] dbg = {base.dbg()[0], drop, base.dbg()[2], reload};
                        final V v = new V("s-" + ls[0] + "-" + t[0], dbg, base.a11y(), reload, fill(t[1], drop, run[0], reload), fill(t[2], drop, run[0], reload), null, false);
                        rows.append(scene((zorro ? "E" : "B") + "__" + locale + "__" + PROFILE_NAMES[p] + "__sweep__" + v.id(), zorro ? "E" : "B", locale, p, "INSPECT_PAUSED", v, host, zorro, w, h, null, new StringBuilder())).append('\n');
                    }
                    for (String title : TITLES.get(locale)) {
                        final V v = new V("s-title-" + title.replace(' ', '_'), base.dbg(), base.a11y(), base.reload(), base.hintAppend(), base.helper(), title, false);
                        rows.append(scene((zorro ? "E" : "B") + "__" + locale + "__" + PROFILE_NAMES[p] + "__sweep__" + v.id(), zorro ? "E" : "B", locale, p, "INSPECT_PAUSED", v, host, zorro, w, h, null, new StringBuilder())).append('\n');
                    }
                } finally { controller.pause().stop().destroy(); }
            }
        }
        append("sweep-texts.tsv", SCENE_HEADER, rows);
    }

    // ---- combinatorial phrasing sweep: each clause has equivalent phrasings, listed in order of preference (clarity first); selection is by measurement afterwards
    static final Map<String, String[][]> CLAUSES = Map.of(
            // {pause/time}, {drop}, {run}, {reload}
            "es", new String[][] {
                    {"Lo pausado espera tu decisión; el tiempo no lo envía ni lo descarta.", "Lo pausado espera tu decisión. El tiempo no envía ni descarta.", "Nada pausado se envía ni se descarta por el tiempo; espera tu decisión."},
                    {"{D}: solo la solicitud o respuesta más antigua; lo enviado no se deshace.", "{D} descarta solo la solicitud o respuesta más antigua; lo enviado no se deshace.", "{D}: solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace."},
                    {"{R}: reanuda todo y apaga la depuración.", "{R} reanuda todo lo pausado y apaga la depuración."},
                    {"{L}: vuelve a cargar esta página; no reenvía formularios.", "{L}: carga de nuevo esta página; no reenvía formularios.", "{L}: vuelve a pedir esta página; no reenvía formularios."}},
            "ru", new String[][] {
                    {"Пауза ждёт вашего решения; время ничего не отправит и не отбросит.", "Время ничего не отправит и не отбросит: пауза ждёт вас.", "Запросы на паузе ждут вас; время их не отправит и не отбросит.", "Пауза ждёт вас. Время ничего не отправит и не отбросит."},
                    {"{D}: только самый старый запрос или ответ; отправленное не вернуть.", "{D}: самый старый запрос или ответ; отправку не вернуть.", "{D}: сбрасывает самый старый запрос или ответ; отправку не вернуть.", "{D}: убирает только самый старый запрос или ответ; ушедшее не вернуть."},
                    {"{R}: возобновляет всё и выключает отладку.", "{R}: продолжает всё и выключает отладку.", "{R}: всё продолжается, отладка выключена.", "{R}: снимает всё с паузы и выключает отладку."},
                    {"{L}: заново загружает эту страницу; формы не отправляются повторно.", "{L}: загрузит страницу ещё раз; формы не уйдут снова.", "{L}: страница загружается заново, форма не отправляется.", "{L}: открывает эту страницу снова; формы не повторяются.",
                            "{L}: загрузит эту страницу заново; форма не уйдёт снова.", "{L}: страница загрузится заново; формы не уйдут снова.", "{L}: заново загрузит страницу; формы не уйдут повторно.", "{L}: загрузит страницу снова; формы не отправятся повторно."}});
    /** {id, drop100, reload100, drop200, reload200}: Spanish and Russian label sets for the combination sweep. */
    static final Map<String, String[][]> COMBO_LABELS = Map.of(
            "es", new String[][] {{"otravez", "Anula", "Recargar", "Anula", "Otra vez"}, {"cargaweb", "Anula", "Recargar", "Anula", "Carga web"}},
            "ru", new String[][] {{"eschyo", "Отказ", "Обновить", "Отказ", "Ещё раз"}});

    /** Phrasings kept per clause (0-based indexes into CLAUSES), pruned to bound the host run (the shared runner caps one test task at 6 minutes); dropped phrasings are less clear or change the meaning. */
    static final Map<String, int[][]> KEEP = Map.of("es", new int[][] {{0, 1, 2}, {0, 1, 2}, {0, 1}, {0, 1, 2}}, "ru", new int[][] {{2}, {0}, {0, 3}, {1, 3, 4, 5, 6, 7}});

    @Test public void sweepCombosSpanish() throws Exception { sweepCombos("es"); }
    @Test public void sweepCombosRussian() throws Exception { sweepCombos("ru"); }

    private void sweepCombos(String locale) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final StringBuilder rows = new StringBuilder();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        final String run = locale.equals("es") ? "Sigue" : "Пуск";
        final String[][] cl = CLAUSES.get(locale);
        final int[][] keep = KEEP.get(locale);
        for (Appearance.Skin skin : new Appearance.Skin[] {Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) for (int p = 0; p < PROFILES.length; p++) {
            final boolean zorro = skin == Appearance.Skin.ZORRO;
            RuntimeEnvironment.setQualifiers(locale + "-w" + PROFILES[p][0] + "dp-h" + PROFILES[p][1] + "dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(PROFILES[p][2] / 100f);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults().select(skin).mode(zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
            for (String[] ls : COMBO_LABELS.get(locale)) for (int a : keep[0]) {
                // a fresh Activity per chunk: hundreds of inflated scene trees in one Activity exhaust the 2 GB test heap
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final int w = Math.round(PROFILES[p][0] * host.getResources().getDisplayMetrics().density), h = Math.round(PROFILES[p][1] * host.getResources().getDisplayMetrics().density);
                    final V base = prior(locale, "p3");
                    for (int dd : keep[1]) for (int r : keep[2]) for (int l : keep[3]) {
                        final String drop = scaled(p) ? ls[3] : ls[1], reload = scaled(p) ? ls[4] : ls[2];
                        final String hint = fill(cl[0][a] + " " + cl[1][dd] + " " + cl[2][r] + " " + cl[3][l], drop, run, reload);
                        final String helper = fill(cl[1][dd].replaceFirst("\\{D\\}", (locale.equals("es") ? "Paso y {D}" : "Шаг и {D}")) + " " + cl[2][r] + " " + cl[3][l] + " " + cl[0][a], drop, run, reload);
                        final String[] dbg = {base.dbg()[0], drop, base.dbg()[2], reload};
                        final V v = new V("s-" + ls[0] + "-A" + (a + 1) + "D" + (dd + 1) + "R" + (r + 1) + "L" + (l + 1), dbg, base.a11y(), reload, hint, helper, null, false);
                        rows.append(scene((zorro ? "E" : "B") + "__" + locale + "__" + PROFILE_NAMES[p] + "__sweep__" + v.id(), zorro ? "E" : "B", locale, p, "INSPECT_PAUSED", v, host, zorro, w, h, null, new StringBuilder())).append('\n');
                    }
                } finally { controller.pause().stop().destroy(); }
            }
        }
        append("sweep-combos.tsv", SCENE_HEADER, rows);
    }
}
