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
 * P-054 DISPOSABLE PREVIEW9 PROBE (2026-10-27), not a production test. English, Spanish and (retention control) Russian. Extends the preview8 fixture (same production layouts, scene binder,
 * ViewerPresentation.apply, the same preview-only text replacement, the preview7 compact Clear geometry and the corrected getLineMax / pixel-proof metrics) with the user's label decision:
 * the Viewer debugger bar, E command and dock Reload show the visible words "Load" (English) and "Carga" (Spanish) at every size, instead of "Load again" / "Volver a cargar".
 *  - c9 = the new candidate (en, es). Equal bar columns, preview7 compact margins/padding in the 320 dp profiles; no label-sized columns are needed for one short word. Its spoken name starts with the visible
 *    word and states the actual behaviour read from WebActivity (Reload cancels paused work, which is not resumed, then explicitly loads the current page again; it does not resend forms); its visible explanation says the same.
 *  - l4 (en) = the preview4 final English as the user last saw it ("Reload", and "Load again" at compact 200%); v8 (es) = preview8's "Volver a cargar" with label-sized columns at 200%. Reference only.
 *  - p3 = preview4 final selection; n7 (ru) = preview7 candidate (Russian unchanged; kept so the approved compact Russian geometry is shown still passing).
 *  - hit test (new): in every cell the four debugger commands (or the prompt answers), the dock Reload and the other dock items get RECORDING listeners, and a real ACTION_DOWN/UP pair is dispatched
 *    through the root at each drawn view's centre; each tap must reach exactly its own recorder. This checks host geometry/overlap/hit-testing only, NOT the production listeners, which this host scene does not wire
 *    (WebActivity.onCreate wires them). The modal prompt records its own listeners as before.
 * Line ranges come from the real TextView Layout. Output: build/viewer-preview9.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerPreview9LoadLabelHostTest {
    static final File OUT = new File("build/viewer-preview9");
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
    static final String[] RU_A11Y = {null, null, "Пуск: возобновить всю работу на паузе, выключить отладку"};
    static final String RU_HINT = "Операции на паузе ждут решения. Время ничего не пошлёт и не отбросит. Пуск возобновляет всю работу на паузе и выключает отладку.";
    static final String RU_HELPER = "Шаг и Отбросить действуют на самый старый запрос или ответ в уведомлении. Отправленное нельзя отменить. Пуск возобновляет всю работу на паузе и выключает отладку. Время ничего не отправляет и не отбрасывает.";

    static final String EN_PAUSE_HINT = "Paused requests wait until you decide. Time passing never sends or drops them.";
    static final String EN_OLDEST_HELPER = "Step and Drop act on the oldest request, the one in the notice. Nothing is sent or dropped because time passed.";
    static final String EN_LOAD_CLAUSE = "Load cancels any paused work (it is not resumed), then loads the current page again; forms are not resent.";
    // Final text. Measured selection (preview9 s02-s04, kept as history): longer clauses of the same meaning ("... (no se reanuda) y carga esta página otra vez", "... sin reanudarlo ...", "... vuelve a cargar ...",
    // a separate paragraph) each broke a word in Clear's hyphenating prose at one or more profiles; this shorter one is clean in all 16 Spanish cells. The "not resumed" fact stays in the spoken name.
    static final String ES_LOAD_CLAUSE = "cancela lo pausado y carga la página; no reenvía formularios.";
    static final String EN_LOAD_SPOKEN = "Load: cancels any paused work, which is not resumed, then loads the current page again; does not resend forms";
    static final String ES_LOAD_SPOKEN = "Carga: cancela lo pausado, que no se reanuda, y carga de nuevo la página actual; no reenvía formularios";

    static V prior(String locale, String id) {
        if (locale.equals("en")) return new V("p3", new String[] {"Step", "Drop", "Run", "Reload"}, NONE, "Reload", null, null, null, false);
        if (locale.equals("es")) return new V("p3", new String[] {"Paso", "Anula", "Sigue", "Recargar"}, ES_A11Y, "Recargar", esHint("Anula", "Sigue"), esHelper("Anula", "Sigue"), null, false);
        return new V("p3", new String[] {"Шаг", "Отбросить", "Пуск", "Обновить"}, RU_A11Y, "Обновить", RU_HINT, RU_HELPER, null, false);
    }

    static boolean scaled(int p) { return PROFILE_NAMES[p].endsWith("-200"); }
    /** Variants that carry the compact-bar geometry adjustment (applied only in the compact profiles, only to Clear's pinned bar). */
    static boolean geometry(String id) { return id.equals("n7") || id.equals("c9") || id.equals("v8"); }
    static boolean compact(int p) { return PROFILES[p][0] <= 320; }

    static final String ES_ZORRO_HINT = "Lo pausado espera tu decisión. El tiempo no envía ni descarta.";
    static final String RU_ZORRO_HINT = "Запросы на паузе ждут вас; время их не отправит и не отбросит.";
    static String esFinalHint(String d, String r, String l, String reloadClause) { return "Lo pausado espera tu decisión. El tiempo no envía ni descarta. " + d + ": solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace. " + r + ": reanuda todo lo pausado y apaga la depuración. " + l + ": " + reloadClause; }
    static String esFinalHelper(String d, String r, String l, String reloadClause) { return "Paso y " + d + ": solo lo más antiguo (solicitud o respuesta); lo enviado no se deshace. " + r + ": reanuda todo lo pausado y apaga la depuración. " + l + ": " + reloadClause; }
    static String ruFinalHint(String d, String r, String l) { return "Запросы на паузе ждут вас; время их не отправит и не отбросит. " + d + ": только самый старый запрос или ответ; отправленное не вернуть. " + r + ": снимает всё с паузы и выключает отладку. " + l + ": заново загрузит страницу; формы не уйдут повторно."; }
    static String ruFinalHelper(String d, String r, String l) { return "Шаг и " + d + ": только самый старый запрос или ответ; отправленное не вернуть. " + r + ": снимает всё с паузы и выключает отладку. " + l + ": заново загрузит страницу; формы не уйдут повторно."; }
    static final String ES_RELOAD_CLAUSE_V = "recarga la página actual; no reenvía formularios.";
    static final String ES_RELOAD_CLAUSE = "vuelve a cargar esta página; no reenvía formularios.";

    /** p6/g6 = preview6 final wording (Spanish "Recargar" / "Otra vez"; Russian "Обновить" / "Ещё раз"); n7 = Spanish "Recargar" / "Nueva carga" with the full spoken name at both sizes; x7 = Spanish "Volver a cargar" at 200%. */
    static V improved(String locale, String id, int p) {
        final boolean big = scaled(p), cand = id.equals("n7") || id.equals("c9");
        if (locale.equals("en")) {
            if (id.equals("l4")) { final String reload = big && compact(p) ? "Load again" : "Reload"; return new V(id, new String[] {"Step", "Drop", "Run", reload}, NONE, reload, null, null, null, false); }
            return new V(id, new String[] {"Step", "Drop", "Run", "Load"}, NONE, EN_LOAD_SPOKEN, EN_PAUSE_HINT + " " + EN_LOAD_CLAUSE, EN_OLDEST_HELPER + " " + EN_LOAD_CLAUSE, null, true);
        }
        if (id.equals("c9") && locale.equals("es")) {
            return new V(id, new String[] {"Paso", "Anula", "Sigue", "Carga"}, ES_A11Y, ES_LOAD_SPOKEN, esFinalHint("Anula", "Sigue", "Carga", ES_LOAD_CLAUSE), esFinalHelper("Anula", "Sigue", "Carga", ES_LOAD_CLAUSE), "Pausar nuevas solicitudes", id.equals("c9"), ES_ZORRO_HINT);
        }
        if (locale.equals("es")) {
            final String reload = id.equals("v8") ? "Volver a cargar" : id.equals("r8") || !big ? "Recargar" : id.equals("n7") ? "Nueva carga" : "Otra vez";
            final String clause = id.equals("v8") ? ES_RELOAD_CLAUSE_V : ES_RELOAD_CLAUSE;
            // preview6 spoke the full meaning only at 200% (the visible word alone at 100%); n7 speaks it at both sizes; r8 starts with the visible word and says what it reloads
            final String spoken = id.equals("r8") || id.equals("v8") ? reload + " la página actual; no reenvía formularios" : (big || id.equals("n7")) ? reload + ": vuelve a cargar la página actual; no reenvía formularios" : reload;
            return new V(id, new String[] {"Paso", "Anula", "Sigue", reload}, ES_A11Y, spoken, esFinalHint("Anula", "Sigue", reload, clause), esFinalHelper("Anula", "Sigue", reload, clause), "Pausar nuevas solicitudes", cand, ES_ZORRO_HINT);
        }
        final String drop = "Отказ", reload = big ? "Ещё раз" : "Обновить";
        return new V(id, new String[] {"Шаг", drop, "Пуск", reload}, new String[] {null, drop + ": отбросить самый старый запрос или ответ на паузе; отправленное нельзя отменить", RU_A11Y[2]},
                big ? reload + ": заново загрузить текущую страницу; формы повторно не отправляются" : reload, ruFinalHint(drop, "Пуск", reload), ruFinalHelper(drop, "Пуск", reload), "Ставить новые запросы на паузу", cand, RU_ZORRO_HINT);
    }

    static List<String> ids(String locale) { return locale.equals("es") ? List.of("p3", "v8", "c9") : locale.equals("en") ? List.of("p3", "l4", "c9") : List.of("p3", "n7"); }
    static V resolve(String locale, String id, int p) { return id.equals("p3") ? prior(locale, id) : improved(locale, id, p); }
    static boolean candidate(String locale, String variant) { return variant.equals("c9") || (locale.equals("ru") && variant.equals("n7")); }
    static String reloadName(V v, String locale) { return v.reload(); }

    /** Failing checks of production text/labels that no wording change in this preview can reach (reported, never counted as passes): the inline prompt message, the paused summary and the dock's other labels. The pause heading and Zorro's pause hint are NOT ambient: improved variants replace them and must pass. */
    static final java.util.Set<String> AMBIENT = java.util.Set.of("promptMessageSplit", "promptMessageIncomplete", "promptMessageUnreachable", "pausedSummarySplit", "pausedSummaryIncomplete", "pausedSummaryUnreachable", "dockAnyLabel");
    static final String INVISIBLE = "​‌‍⁠﻿­";
    static final int[] COMMANDS = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};

    final List<String> invariants = new ArrayList<>(), goal = new ArrayList<>(), legacyFindings = new ArrayList<>();
    final Map<String, String> facts = new HashMap<>();
    View lastRoot;

    @Test public void clearEnglish() throws Exception { run("en", Appearance.Skin.CLEAR); }
    @Test public void zorroEnglish() throws Exception { run("en", Appearance.Skin.ZORRO); }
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
        for (String s : legacyFindings) f.append("LEGACY\t").append(s).append('\n');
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
            + "\tnoOverlap\ttextSizesPx\tidOrder\tqueueContext\tcommands\tdockLabels\tcontext\twatched\tfails\tgeometry\tlegacyStrictComplete\tpixelInk\ttaps";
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
        if (!zorro && v.id().equals("p3") && root.findViewById(R.id.debug_pause_hint) instanceof TextView hint) { contextWant = hint.getText().toString(); context = hint; }
        // the dock Reload shares the word (preview3 continuation 2): owner action_reload and its listener unchanged, name = visible word
        // PREVIEW8 GEOMETRY (compact Clear only): the four pinned-bar buttons get horizontal margin 3dp -> 1dp and horizontal padding 2dp -> 1dp on the real views, before any measure/apply pass.
        final LinearLayout geometryBar = root.findViewById(R.id.inspector_command_bar);
        if (geometry(variant) && compact(p) && geometryBar != null) {
            final int one = Math.round(d);
            // by id: at 200% production has already regrouped the bar into two row containers during bind, so the bar's direct children are not the buttons (preview7 s01 applied it to the rows by mistake)
            for (int id : COMMANDS) {
                final View button = root.findViewById(id);
                if (button.getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.leftMargin = one; lp.rightMargin = one; button.setLayoutParams(lp); }
                button.setPaddingRelative(one, button.getPaddingTop(), one, button.getPaddingBottom());
            }
        }
        // PREVIEW8 r8 (200% text only, Clear's pinned bar, either width): the four columns are sized in proportion to their own label (layout_weight = measured label width + horizontal padding),
        // instead of equal weights, so a longer standard word keeps its whole-word line while shorter labels keep a column wider than they need. Order, ids, listeners, text and heights unchanged.
        if ((variant.equals("r8") || variant.equals("v8")) && scaled(p) && geometryBar != null) {
            for (int id : COMMANDS) {
                final TextView button = root.findViewById(id);
                if (button.getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.weight = needWidth(button) + button.getPaddingLeft() + button.getPaddingRight(); button.setLayoutParams(lp); }
            }
        }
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
        boolean complete = true, legacyComplete = true, whole = true, leq2 = true, targets = true, lin = true, noOverlap = true;
        final StringBuilder legacyDetail = new StringBuilder(), pixelInk = new StringBuilder();
        final List<int[]> inkBoxes = new ArrayList<>();
        final StringBuilder commands = new StringBuilder(), sizes = new StringBuilder(), dockLabels = new StringBuilder();
        final List<String> fails = new ArrayList<>();
        final StringBuilder completeDetail = new StringBuilder(), watched = new StringBuilder();
        final List<View> drawn = new ArrayList<>();
        final List<String> glyphLost = new ArrayList<>();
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
            // base: all characters laid out, the height fits. New failing metric: no ellipsis and the glyph extent (getLineMax, without a hanging trailing space) fits the text area.
            // Legacy preview7 metric: the same with getLineWidth (which includes a trailing space); recorded, not failing.
            final boolean base = l != null && l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
            boolean ok = base, legacyOk = base;
            final int room = Math.min(l == null ? 0 : l.getWidth(), b.getWidth() - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight()); // the layout width, and (stricter than preview7) the view's real text box
            for (int k = 0; base && k < l.getLineCount(); k++) {
                ok &= l.getEllipsisCount(k) == 0 && l.getLineMax(k) <= room + 0.5f;
                legacyOk &= l.getEllipsisCount(k) == 0 && l.getLineWidth(k) <= l.getWidth() + 0.5f;
            }
            complete &= ok;
            legacyComplete &= legacyOk;
            if (legacyOk != ok) legacyDetail.append(id).append(" legacy(getLineWidth)=").append(legacyOk ? "pass" : "FAIL").append(" new(getLineMax)=").append(ok ? "pass" : "FAIL").append(" ").append(ellipsisDetail(l)).append("; ");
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
            if (!zorro && !prompt && inBar && bar.getVisibility() == View.VISIBLE && l != null) {
                final int[] ink = inkProof(b);
                final Rect br = rect(root, b);
                inkBoxes.add(new int[] {br.left + ink[1], br.left + ink[2]});
                pixelInk.append(pixelInk.length() == 0 ? "" : " ; ").append(id).append(": viewInkPx=").append(ink[0]).append(" unclippedInkPx=").append(ink[3]).append(" inkX=").append(ink[1]).append("..").append(ink[2])
                        .append(" textBox=").append(b.getCompoundPaddingLeft()).append("..").append(b.getWidth() - b.getCompoundPaddingRight()).append(" layoutW=").append(l.getWidth()).append(ink[0] == ink[3] ? " noGlyphLost" : " GLYPH-LOST");
                if (ink[0] != ink[3]) glyphLost.add(id);
            }
            linesOut.append(String.join("\t", name, id, text, String.valueOf(l == null ? 0 : l.getLineCount()), ranges[0], ranges[1], String.valueOf(b.getWidth()), String.valueOf(b.getHeight()),
                    String.valueOf(b.getTextSize()), String.valueOf(b.isEnabled()), String.valueOf(b.getVisibility() == View.VISIBLE), spoken, dp(rect(root, b), d))).append('\n');
            commands.append(commands.length() == 0 ? "" : " ; ").append(id).append(":[").append(ranges[0]).append("] ").append(Math.round(b.getWidth() / d)).append('x')
                    .append(Math.round(b.getHeight() / d)).append("dp").append(cd == null ? "" : " a11y='" + cd + "'").append(split ? " SPLIT" : "").append(over2 ? " LINES>2" : "");
        }
        // smallest horizontal gap between neighbouring labels' ink (pinned bar), px -> dp; <= 0 would be touching/overlapping ink
        int minInkGap = Integer.MAX_VALUE;
        for (int i = 0; i + 1 < inkBoxes.size(); i++) minInkGap = Math.min(minInkGap, inkBoxes.get(i + 1)[0] - inkBoxes.get(i)[1]);
        if (!inkBoxes.isEmpty() && inkBoxes.size() == 4) { pixelInk.append(" ; minInkGap=").append(f1(minInkGap / d)).append("dp"); if (minInkGap <= 0) fails.add("labelInkTouches"); }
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
        // ---- host hit test (preview9): RECORDING listeners on the drawn commands, the dock Reload and the other dock items; a real DOWN/UP pair at the visible centre of each must reach exactly its own recorder.
        // This is hit-testing/overlap in the host layout only; the production listeners (WebActivity.onCreate) are not wired in this scene.
        final StringBuilder taps = new StringBuilder();
        {
            final List<String> hits = new ArrayList<>();
            final List<Integer> tapIds = new ArrayList<>();
            for (Object[] a : want) tapIds.add((int) a[0]);
            for (int id : new int[] {R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle}) tapIds.add(id);
            for (int id : tapIds) if (root.findViewById(id) instanceof View tv) { final String tn = host.getResources().getResourceEntryName(id); tv.setOnClickListener(x -> hits.add(tn)); }
            final int savedScroll = pane.getScrollY();
            for (int id : tapIds) {
                final View tv = root.findViewById(id);
                final String tn = host.getResources().getResourceEntryName(id);
                if (tv == null || tv.getVisibility() != View.VISIBLE || !ViewerPreview3LabelsHostTest.shown(tv)) { taps.append(taps.length() == 0 ? "" : " ; ").append(tn).append("=hidden"); continue; }
                final boolean inPane = ViewerCycle10HostTest.isIn(tv, paneContent);
                if (inPane) pane.scrollTo(0, Math.max(0, ViewerCycle10HostTest.within(paneContent, tv) - Math.round(24 * d)));
                final Rect r = rect(root, tv);
                r.intersect(0, 0, w, h);
                if (inPane) r.intersect(rect(root, pane));
                if (r.isEmpty()) { taps.append(taps.length() == 0 ? "" : " ; ").append(tn).append("=not-in-viewport"); continue; }
                hits.clear();
                final long t0 = android.os.SystemClock.uptimeMillis();
                root.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, r.centerX(), r.centerY(), 0));
                root.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 40, android.view.MotionEvent.ACTION_UP, r.centerX(), r.centerY(), 0));
                ShadowLooper.idleMainLooper();
                final boolean ok = hits.size() == 1 && hits.get(0).equals(tn);
                taps.append(taps.length() == 0 ? "" : " ; ").append(tn).append(ok ? "=ok" : "=WRONG[" + String.join("+", hits) + "]");
                if (!ok) fails.add("tapRoute:" + tn);
            }
            pane.scrollTo(0, savedScroll);
        }
        if (!complete) fails.add("commandsComplete");
        if (!glyphLost.isEmpty()) fails.add("glyphClipped:" + String.join("/", glyphLost));
        if (!legacyComplete && complete && legacyDetail.length() > 0) legacyFindings.add(name + "\tcommandsComplete(getLineWidth)\tpreview7 strict metric fails only through the hanging trailing space: " + legacyDetail + "|| pixelInk " + pixelInk);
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
        final String row = String.join("\t", name, skin, locale, PROFILE_NAMES[p], sceneName, variant, arrangement, bar == null ? "-" : String.valueOf(bar.getHeight()), String.valueOf(pane.getHeight()),
                String.valueOf(complete), String.valueOf(whole), String.valueOf(leq2), String.valueOf(targets), String.valueOf(lin), String.valueOf(noOverlap) + (alt || fails.stream().anyMatch(f -> f.startsWith("overlap") || f.startsWith("bounds") || f.equals("barOutOfWindow") || f.equals("dockOverlap")) ? "(" + String.join(",", fails) + ")" : ""),
                sizes.toString(), order.toString(), queueContext, commands.toString(), dockLabels.toString(), contextState, watched.toString(), String.join(",", fails), geometryDetail(root, d), String.valueOf(legacyComplete), pixelInk.length() == 0 ? "-" : pixelInk.toString(), taps.toString());
        return row;
    }

    /**
     * Pixel proof for one text button: {ink pixels of the view's own drawing (clipped to its box) in its text rows, ink x-min, ink x-max (exclusive) in view coordinates,
     * ink pixels of the same Layout drawn on a large unclipped canvas}. Equal counts = no glyph pixel was lost to clipping.
     */
    static int[] inkProof(TextView b) {
        final int white = 0xFFFFFFFF, w = b.getWidth(), h = b.getHeight();
        final Bitmap vb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        vb.eraseColor(white);
        b.draw(new Canvas(vb));
        final int top = Math.max(0, b.getCompoundPaddingTop()), bottom = Math.min(h, h - b.getCompoundPaddingBottom());
        int count = 0, x0 = Integer.MAX_VALUE, x1 = -1;
        for (int y = top; y < bottom; y++) for (int x = 0; x < w; x++) if (vb.getPixel(x, y) != white) { count++; x0 = Math.min(x0, x); x1 = Math.max(x1, x + 1); }
        vb.recycle();
        final android.text.Layout l = b.getLayout();
        final int pad = 400, lw = (int) Math.min(l.getWidth(), 4000), lh = l.getHeight();
        final Bitmap rb = Bitmap.createBitmap(lw + 2 * pad, lh + 2 * pad, Bitmap.Config.ARGB_8888);
        rb.eraseColor(white);
        final Canvas rc = new Canvas(rb);
        rc.translate(pad, pad);
        l.getPaint().setColor(b.getCurrentTextColor());
        l.draw(rc);
        int ref = 0;
        for (int y = 0; y < rb.getHeight(); y++) for (int x = 0; x < rb.getWidth(); x++) if (rb.getPixel(x, y) != white) ref++;
        rb.recycle();
        return new int[] {count, x0 == Integer.MAX_VALUE ? 0 : x0, x1 < 0 ? 0 : x1, ref};
    }

    /** Narrowest text width (px) at which the label takes at most two lines with whole words only (no hyphenation, balanced), as the widest of those lines: a single word is its own width. */
    static int needWidth(TextView b) {
        final CharSequence text = b.getText();
        int lo = 1, hi = (int) Math.ceil(android.text.Layout.getDesiredWidth(text, b.getPaint())) + 1;
        while (lo < hi) {
            final int mid = (lo + hi) >>> 1;
            if (twoLines(text, b, mid)) hi = mid; else lo = mid + 1;
        }
        final android.text.StaticLayout l = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), b.getPaint(), lo).setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build();
        float widest = 0;
        for (int k = 0; k < l.getLineCount(); k++) widest = Math.max(widest, l.getLineMax(k));
        return (int) Math.ceil(widest);
    }
    private static boolean twoLines(CharSequence text, TextView b, int width) {
        final android.text.StaticLayout l = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), b.getPaint(), width).setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build();
        if (l.getLineCount() > 2) return false;
        for (int k = 0; k < l.getLineCount(); k++) if (l.getLineMax(k) > width) return false; // a word wider than the width is broken by the layout: not whole
        final String t = text.toString();
        for (int k = 0; k + 1 < l.getLineCount(); k++) { final int e = l.getLineEnd(k); if (e < t.length() && !Character.isWhitespace(t.charAt(e - 1)) && !Character.isWhitespace(t.charAt(e))) return false; }
        return true;
    }

    static final String CONTROL_HEADER = "control\ttext\tlines\tlineRanges\twordSplit\tellipsisCount\tmaxLineWidthPx(getLineWidth)\tmaxLineMaxPx(getLineMax)\tlayoutWidthPx\ttextBoxPx\tlegacyStrictComplete\tnewComplete\tviewInkPx\tunclippedInkPx\tglyphLost\texpected\tresult";

    String controlRow(String label, TextView b, String expected, boolean expectFail) {
        final android.text.Layout l = b.getLayout();
        final String text = b.getText().toString();
        final String[] r = ranges(l, text);
        int ell = 0;
        float lw = 0, lm = 0;
        for (int k = 0; k < l.getLineCount(); k++) { ell += l.getEllipsisCount(k); lw = Math.max(lw, l.getLineWidth(k)); lm = Math.max(lm, l.getLineMax(k)); }
        final int box = b.getWidth() - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight(), room = Math.min(l.getWidth(), box);
        final boolean base = l.getLineEnd(l.getLineCount() - 1) == text.length() && l.getHeight() <= b.getHeight() - b.getCompoundPaddingTop() - b.getCompoundPaddingBottom() + 1;
        final boolean legacy = base && ell == 0 && lw <= l.getWidth() + 0.5f, now = base && ell == 0 && lm <= room + 0.5f;
        final int[] ink = inkProof(b);
        final boolean lost = ink[0] != ink[3];
        final boolean flagged = !now || r[1].equals("true") || lost;
        return String.join("\t", label, text, String.valueOf(l.getLineCount()), r[0], r[1], String.valueOf(ell), String.valueOf(Math.round(lw)), String.valueOf(Math.round(lm)), String.valueOf(l.getWidth()), String.valueOf(box),
                String.valueOf(legacy), String.valueOf(now), String.valueOf(ink[0]), String.valueOf(ink[3]), String.valueOf(lost), expected, flagged == expectFail ? "as expected" : "UNEXPECTED");
    }

    /** Negative controls and semantics on the REAL Reload button of the n7 compact-200 Clear cell: the new metric and the pixel proof must flag real loss and must not flag the hanging space. */
    void controls(View root, AppearanceActivity host, int w, int h, float d) throws Exception {
        final TextView b = root.findViewById(R.id.action_reload_command);
        final StringBuilder rows = new StringBuilder();
        final java.lang.Runnable relayout = () -> {
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
        };
        final android.text.TextPaint paint = b.getPaint();
        rows.append("semantics\tmeasureText('Nueva')=").append(paint.measureText("Nueva")).append(" measureText('Nueva ')=").append(paint.measureText("Nueva ")).append(" measureText('carga')=").append(paint.measureText("carga")).append(" measureText('Nueva carga')=")
                .append(paint.measureText("Nueva carga")).append(" textSizePx=").append(paint.getTextSize()).append('\n');
        rows.append(controlRow("C0 as in the cell (hanging space after 'Nueva')", b, "legacy fails, new passes, no split, no glyph lost", false)).append('\n');
        b.setSingleLine(true);
        b.setEllipsize(null);
        b.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL); // centred text in the huge single-line layout would be drawn off the canvas, which proves nothing
        relayout.run();
        rows.append(controlRow("C1 one line, no ellipsis (text runs past the box and is clipped)", b, "must be flagged", true)).append('\n');
        b.setHorizontallyScrolling(false);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        relayout.run();
        rows.append(controlRow("C2 one line, ellipsized", b, "must be flagged", true)).append('\n');
        b.setSingleLine(false);
        b.setHorizontallyScrolling(false);
        b.setTransformationMethod(null);
        b.setEllipsize(null);
        b.setMaxLines(3);
        b.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        if (b.getLayoutParams() instanceof LinearLayout.LayoutParams lp) { lp.weight = 0; lp.width = 120 + b.getCompoundPaddingLeft() + b.getCompoundPaddingRight(); b.setLayoutParams(lp); }
        relayout.run();
        rows.append(controlRow("C3 narrowed to a 120 px text box, hyphenation off (word broken)", b, "must be flagged", true)).append('\n');
        append("controls.tsv", CONTROL_HEADER, rows);
    }

    /** The ACTUAL laid-out geometry of the bar and of every shown command/prompt button: margins (dp), padding (dp), width (dp) and the text layout width (px), so "applies to the bar only" is measured, not assumed. */
    static String geometryDetail(View root, float d) {
        final StringBuilder g = new StringBuilder();
        final LinearLayout bar = root.findViewById(R.id.inspector_command_bar);
        g.append(bar == null ? "bar=none(E)" : bar.getVisibility() != View.VISIBLE ? "bar=hidden(barPad " + f1(bar.getPaddingLeft() / d) + "/" + f1(bar.getPaddingRight() / d) + ")" : "bar=shown(" + (bar.getOrientation() == LinearLayout.HORIZONTAL ? "one-row" : "2x2") + " w" + f1(bar.getWidth() / d) + " pad " + f1(bar.getPaddingLeft() / d) + "/" + f1(bar.getPaddingRight() / d) + ")");
        for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command, R.id.debug_prompt_keep, R.id.debug_prompt_step, R.id.debug_prompt_drop, R.id.debug_prompt_run}) {
            if (!(root.findViewById(id) instanceof TextView b) || !ViewerPreview3LabelsHostTest.shown(b)) continue;
            final int lm = b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m.leftMargin : 0, rm = b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m ? m.rightMargin : 0;
            g.append(" ; ").append(root.getResources().getResourceEntryName(id)).append(": margin ").append(f1(lm / d)).append('/').append(f1(rm / d)).append(" pad ").append(f1(b.getPaddingLeft() / d)).append('/').append(f1(b.getPaddingRight() / d))
                    .append(" w").append(f1(b.getWidth() / d)).append("dp textArea ").append(b.getLayout() == null ? -1 : b.getLayout().getWidth()).append("px inkMax ").append(inkMax(b)).append("px");
        }
        return g.toString();
    }
    /** The widest line without its hanging trailing space (Layout.getLineMax); the strict completeness check keeps counting that space (getLineWidth), this is a diagnostic beside it. */
    static int inkMax(TextView b) {
        float m = 0;
        for (int k = 0; b.getLayout() != null && k < b.getLayout().getLineCount(); k++) m = Math.max(m, b.getLayout().getLineMax(k));
        return Math.round(m);
    }
    static String f1(float v) { return String.valueOf(Math.round(v * 10) / 10f); }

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
        for (int k = 0; l != null && k < l.getLineCount(); k++) s.append(k == 0 ? "" : ",").append(l.getEllipsisCount(k)).append('@').append(Math.round(l.getLineWidth(k))).append("(ink ").append(Math.round(l.getLineMax(k))).append(")/").append(l.getWidth());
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
}
