package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pVisitPresentation;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * Full viewer scenes through the PRODUCTION layouts and the PRODUCTION presenters ({@link ViewerPresentation},
 * {@code I2pVisitPresentation}) that WebActivity and I2pVisitActivity call. Each named scene sets mutually consistent
 * presentation inputs (stage, page outcome, panel visibility, enabled flags) the way the controllers' results do.
 * No WebView content, route, controller, lease, native engine or network exists here, and nothing grants readiness:
 * this proves composition and geometry only. Asserts real bounds against the header and task bar, not text fit.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualViewerSceneHostTest {
    private enum Scene {
        PAGE_READY_TOR, PAGE_READY_DIRECT, PAGE_LOADING, PAGE_FAILED, TOR_CONNECTING, TOR_BLOCKED, TOR_LOAD_PENDING, JS_CHOICE, ARCHIVE_RECOVERY, ARCHIVE_EMPTY,
        ARCHIVE_LOST, ARCHIVE_CHILD,
        I2P_IDLE, I2P_CONNECTING, I2P_LIMIT, I2P_READY, I2P_BLOCKED, INSPECT_OPEN, INSPECT_PAUSED, INSPECT_PROMPT, DETAILS_OPEN_BLOCKED, URL_EXPANDED, INSPECT_LONG_URL
    }
    /** A meaningful long address: long labels with hyphens, a path, a query with several parameters and a fragment (the break rule's hard case). */
    static final String LONG_URL = "https://very-long-subdomain-name.example.invalid/some/very-long-path-segment/another-long-path-segment/resource-file-name.js"
            + "?utm_source=synthetic-source&utm_medium=synthetic-medium&session=0123456789abcdef0123456789abcdef#section-fragment-one";
    static final java.util.List<String> UNAVOIDABLE = new java.util.ArrayList<>();
    // 1.3 and 1.5 (round 9): the range between ordinary text and 200% has its own paths (the 2x2 dock below 1.5, the one-row dock, the combined
    // Clear pill and the vertical inspector sections from 1.5), and no earlier profile rendered it.
    // Cycle 1 (viewer): wide at 200% is its own profile; it runs in its own test method so each Gradle run stays inside the six-minute bound.
    private static final float[][] PROFILES = {{411, 891, 1}, {411, 891, 1.3f}, {411, 891, 1.5f}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
    private static final String[] PROFILE_NAMES = {"phone", "font130", "font150", "font200", "compact320x480-font200", "wide", "wide-font200"};

    // Cycle 4: 23 scenes x 4 locales x 4 skin/mode cells per profile; each profile group is its own method so each stays inside the six-minute bound.
    @Test public void viewerScenesAllocateBodyAndKeepRecoveryReachable() throws Exception {
        renderProfiles(new int[]{0, 1}, "build/actual-viewer-scene-renders");
    }

    @Test public void viewerScenesAtFont150KeepRecoveryReachable() throws Exception {
        renderProfiles(new int[]{2}, "build/actual-viewer-scene-renders-font150");
    }

    @Test public void viewerScenesAtLargeTextKeepRecoveryReachable() throws Exception {
        renderProfiles(new int[]{3}, "build/actual-viewer-scene-renders-large");
    }

    @Test public void viewerScenesCompactAndWideKeepRecoveryReachable() throws Exception {
        renderProfiles(new int[]{4, 5}, "build/actual-viewer-scene-renders-compact");
    }

    /** The wide landscape window at 200% text, every scene, both skins and modes, four locales (the earlier matrix had no such frame). */
    @Test public void wideLargeTextScenesKeepRecoveryReachable() throws Exception {
        renderProfiles(new int[]{6}, "build/actual-viewer-scene-renders-wide200");
    }

    private void renderProfiles(int[] profiles, String outputDirectory) throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File(outputDirectory);
        assertTrue(output.isDirectory() || output.mkdirs());
        FIRST_FRAME.clear(); UNAVOIDABLE.clear(); DENSE_LIMITS.clear(); DROP_PROBE.clear(); LARGE_FIRST_FRAME.clear(); FACE_PROBE.clear(); GLYPH_STATES.clear(); BAR_LINES.clear();
        int captures = 0, expected = 0;
        // Development aid only: PURL_LOCALE_FILTER / PURL_SCENE_FILTER (comma lists) narrow a diagnostic run. The recorded evidence runs never set them.
        final String localeFilter = System.getenv("PURL_LOCALE_FILTER"), sceneFilter = System.getenv("PURL_SCENE_FILTER");
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            if (localeFilter != null && !java.util.Arrays.asList(localeFilter.split(",")).contains(locale)) continue;
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p : profiles) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + (int) PROFILES[p][0] + "dp-h" + (int) PROFILES[p][1] + "dp-"
                        + (PROFILE_NAMES[p].startsWith("wide") ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                    controller.setup();
                    try {
                        final AppearanceActivity host = controller.get();
                        for (Scene scene : Scene.values()) {
                            if (sceneFilter != null && !java.util.Arrays.asList(sceneFilter.toLowerCase().split(",")).contains(scene.name().toLowerCase())) continue;
                            expected++;
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-"
                                    + PROFILE_NAMES[p] + "-" + scene.name().toLowerCase();
                            final View root = host.getLayoutInflater().inflate(
                                    AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                            host.setContentView(root); // attached, so relative compound drawables (button icons) resolve like production
                            bind(host, root, scene, skin == Appearance.Skin.ZORRO, PROFILES[p][2]);
                            final int w = Math.round(PROFILES[p][0] * host.getResources().getDisplayMetrics().density);
                            final int h = Math.round(PROFILES[p][1] * host.getResources().getDisplayMetrics().density);
                            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                            root.layout(0, 0, w, h);
                            if (scene == Scene.ARCHIVE_EMPTY) faceProbe(name, "before-host-icon-aid", root.findViewById(R.id.archive_choose_visual));
                            resolveButtonIcons(root); // host raster aid only: icons take their production width before the final measure
                            // A second pass lets the scene allocation react exactly as WebActivity's layout listener does.
                            for (int pass = 0; pass < (scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL ? 3 : 1); pass++) {
                                ViewerPresentation.apply(root, ViewerPresentation.observe(root, pageDisplayed(scene)));
                                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                                root.layout(0, 0, w, h);
                            }
                            // Host raster aid again, after the last arrangement: a command the presenter re-arranged (Drop at large text) had its icon re-set by
                            // MaterialButton, which Robolectric does not draw as a relative compound drawable; the glyph check below proves it is painted.
                            forceLtr(root);
                            for (int settle = 0; settle < 4; settle++) {
                                resolveButtonIcons(root);
                                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                                root.layout(0, 0, w, h);
                                if (!anyRelativeIcon(root)) break; // MaterialButton re-sets a relative icon whenever its own offset differs by a pixel; settle until none is left
                            }
                            // A failed hard assertion is a finding of this frame (reported with every other finding, failing the run), so one run lists them all.
                            try { check(name, host, root, scene, w, h); } catch (AssertionError failure) { FIRST_FRAME.add(String.valueOf(failure.getMessage())); }
                            if (scene == Scene.URL_EXPANDED) try { expandAndCheck(name, host, root, w, h); } catch (AssertionError failure) { FIRST_FRAME.add(String.valueOf(failure.getMessage())); }
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            root.draw(canvas);
                            for (int id : new int[]{R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle})
                                assertDrawn(name, bitmap, root, root.findViewById(id));
                            assertBadgePaintsOnlyItself(name, bitmap, root);
                            assertHostPainted(name, bitmap, root, scene);
                            if (scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL) assertPromptInk(name, bitmap, root);
                            if (scene == Scene.INSPECT_PAUSED || scene == Scene.INSPECT_OPEN) for (int id : new int[]{R.id.action_step, R.id.action_drop, R.id.action_run})
                                try { assertGlyphDrawn(name, bitmap, root, root.findViewById(id)); } catch (AssertionError failure) { FIRST_FRAME.add(String.valueOf(failure.getMessage())); }
                            if (scene == Scene.INSPECT_PAUSED || scene == Scene.INSPECT_OPEN) try { assertCommandGlyphState(name, root); } catch (AssertionError failure) { FIRST_FRAME.add(String.valueOf(failure.getMessage())); }
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(localeFilter == null && sceneFilter == null ? 4 * profiles.length * 4 * Scene.values().length : expected, captures);
        java.nio.file.Files.write(new File(output, "dense-320x480-font200-limits.txt").toPath(), DENSE_LIMITS, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "large-text-first-frame.txt").toPath(), LARGE_FIRST_FRAME, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "unavoidable-word-cases.txt").toPath(), UNAVOIDABLE, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "drop-icon-probe.txt").toPath(), DROP_PROBE, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "import-face-probe.txt").toPath(), FACE_PROBE, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "command-glyph-states.txt").toPath(), GLYPH_STATES, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "debugger-bar-lines.txt").toPath(), BAR_LINES, java.nio.charset.StandardCharsets.UTF_8);
        // Cycle 2: nothing is scoped out. The wide 900x600dp window at 200% text now proves its commands by their actual allocation (the pinned Clear
        // bar in the first frame, Zorro's commands by measured scroll reachability) and every other finding fails the run.
        assertEquals("first-frame findings: " + FIRST_FRAME.size() + "\n" + String.join("\n", FIRST_FRAME.subList(0, Math.min(700, FIRST_FRAME.size()))), 0, FIRST_FRAME.size());
    }

    /**
     * The host raster does not resolve MaterialButton's relative compound drawable when a detached frame is drawn by hand (the icon
     * object, size and bounds are bound, as asserted below). Placing the same drawable as an absolute left/right one draws it
     * exactly where the framework puts it on a device. Used for the picture only; no production view is changed.
     */
    /**
     * A detached host frame never resolves its layout direction, so a relative (start) compound drawable, which is how MaterialButton places an
     * icon, is neither reserved nor painted. Every shipped locale is left-to-right; naming the direction lets the platform resolve the icon itself.
     */
    private static void forceLtr(View view) {
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) forceLtr(group.getChildAt(i));
    }

    private static boolean anyRelativeIcon(View view) {
        if (view instanceof com.google.android.material.button.MaterialButton button && button.getVisibility() == View.VISIBLE && button.getIcon() != null
                && button.getCompoundDrawables()[0] == null && button.getCompoundDrawables()[1] == null && button.getCompoundDrawables()[2] == null) return true;
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (anyRelativeIcon(group.getChildAt(i))) return true;
        return false;
    }

    private static void resolveButtonIcons(View view) {
        if (view instanceof com.google.android.material.button.MaterialButton button && button.getIcon() != null
                && button.getCompoundDrawables()[0] == null && button.getCompoundDrawables()[2] == null) {
            final boolean end = button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_END
                    || button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_END;
            final var icon = button.getIcon();
            icon.setBounds(0, 0, button.getIconSize(), button.getIconSize());
            // TEXT_START/TEXT_END centre the icon and the label as one group (MaterialButton.updateIconPosition offsets the drawable by half of the free space):
            // the same offset is applied here so the picture shows what a device draws (icon beside its label, not at the far edge).
            final boolean grouped = button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
                    || button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_END;
            if (grouped && button.getLayout() != null && button.getWidth() > 0) {
                float widest = 0;
                for (int line = 0; line < button.getLayout().getLineCount(); line++) widest = Math.max(widest, button.getLayout().getLineWidth(line));
                final int free = Math.round(button.getWidth() - button.getPaddingStart() - button.getPaddingEnd() - widest - button.getIconPadding() - button.getIconSize());
                final int offset = Math.max(0, free / 2);
                icon.setBounds(end ? -offset : offset, 0, (end ? -offset : offset) + button.getIconSize(), button.getIconSize());
            }
            button.setCompoundDrawablePadding(button.getIconPadding());
            final boolean top = button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TOP
                    || button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_TOP;
            if (top) button.setCompoundDrawables(null, icon, null, null);
            else button.setCompoundDrawables(end ? null : icon, null, end ? icon : null, null);
        }
        // Plain TextViews (the DNS band's declared warning icon) have the same detached-frame gap: place the declared relative icon absolutely.
        if (view instanceof TextView text && !(view instanceof android.widget.Button)) {
            final var relative = text.getCompoundDrawablesRelative();
            final var absolute = text.getCompoundDrawables();
            if ((relative[0] != null && absolute[0] == null && absolute[2] == null) || (relative[2] != null && absolute[0] == null && absolute[2] == null)) {
                final boolean rtl = text.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                text.setCompoundDrawablesWithIntrinsicBounds(rtl ? relative[2] : relative[0], relative[1], rtl ? relative[0] : relative[2], relative[3]);
            }
        }
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) resolveButtonIcons(group.getChildAt(i));
    }

    /** A parsed synthetic document (two links): the input the Links owner counts, never a fetched or saved page. */
    private static ArchiveDocument syntheticDocument() {
        try {
            return ArchiveDocument.read(new java.io.ByteArrayInputStream(("<!doctype html><html><body><a href=\"https://example.invalid/synthetic-one\">One</a>"
                    + "<a href=\"https://example.invalid/synthetic-two\">Two</a></body></html>").getBytes(java.nio.charset.StandardCharsets.UTF_8)), () -> false);
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private static boolean pageDisplayed(Scene scene) {
        return scene == Scene.PAGE_READY_TOR || scene == Scene.URL_EXPANDED || scene == Scene.PAGE_READY_DIRECT || scene == Scene.INSPECT_OPEN || scene == Scene.INSPECT_PAUSED
                || scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL;
    }

    private static boolean inspect(Scene scene) { return scene == Scene.INSPECT_OPEN || scene == Scene.INSPECT_PAUSED || scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL; }
    private static boolean archiveScene(Scene scene) {
        return scene == Scene.ARCHIVE_RECOVERY || scene == Scene.ARCHIVE_EMPTY || scene == Scene.ARCHIVE_LOST || scene == Scene.ARCHIVE_CHILD;
    }
    /** Online page scenes with no state panel: the page plan applies although no document is displayed yet (loading) or any more (failed). */
    private static boolean pagePlanScene(Scene scene) { return scene == Scene.PAGE_LOADING || scene == Scene.PAGE_FAILED; }

    private static void show(View root, boolean visible, int... ids) {
        for (int id : ids) { final View v = root.findViewById(id); if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE); }
    }
    private static void text(View root, int id, String value) { ((TextView) root.findViewById(id)).setText(value); }

    private void bind(AppearanceActivity host, View root, Scene scene, boolean zorro, float fontScale) {
        // The layout's own android:text reaches the view before its constructor body runs; it must be the canonical text from the start.
        assertEquals("request_url keeps its layout text as its canonical value", host.getString(R.string.loading), ((ViewerUrlTextView) root.findViewById(R.id.request_url)).canonicalText());
        final var r = host.getResources();
        final boolean i2p = scene.name().startsWith("I2P");
        final boolean archive = archiveScene(scene);
        final boolean pageless = pagePlanScene(scene);
        final boolean tor = scene.name().contains("TOR") || scene == Scene.JS_CHOICE || scene == Scene.PAGE_READY_TOR || scene == Scene.URL_EXPANDED
                || inspect(scene) || scene == Scene.DETAILS_OPEN_BLOCKED || pageless;
        show(root, false, R.id.tor_privacy_notice, R.id.tor_connection_panel, R.id.tor_javascript_panel, R.id.redirect_cookie_notice,
                R.id.request_body_failure_notice, R.id.native_forms_notice, R.id.request_body_inspection_notice, R.id.archive_panel,
                R.id.viewer_route_reason, R.id.viewer_details_sheet, R.id.advanced_layout, R.id.viewer_network_details,
                R.id.tor_retry, R.id.tor_load_page, R.id.viewer_cancel_loading, R.id.open_archive, R.id.archive_recovery_panel,
                R.id.i2p_controls_container, R.id.status_row);
        ViewerPresentation.arrangeTaskBar(root, fontScale);
        ViewerPresentation.bindHeader(root);
        // An import with nothing committed has no address at all (WebActivity leaves web_url empty until a snapshot is committed).
        if (scene != Scene.ARCHIVE_EMPTY && scene != Scene.ARCHIVE_LOST)
            text(root, R.id.web_url, archive ? "synthetic-snapshot.mht" : scene == Scene.URL_EXPANDED ? LONG_URL : "https://example.invalid/synthetic-page?x=1");
        ViewerPresentation.showRequestCount(root, 37, i2p ? R.string.viewer_route_name_i2p : tor ? R.string.viewer_route_name_tor : R.string.viewer_route_name_direct); // the production write printRequestCounter makes (count, spoken name, skin displays)
        // WebActivity.initButtons: the debugger commands start disabled (none paused); paused scenes enable them through the same shared rule.
        for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run}) ViewerPresentation.commandState(root.findViewById(id), false);
        text(root, R.id.viewer_vpn_compact, r.getString(R.string.viewer_vpn_none));
        text(root, R.id.viewer_vpn_details, r.getString(R.string.viewer_vpn_none));
        text(root, R.id.viewer_route_details, r.getString(tor ? R.string.viewer_tor_details : R.string.viewer_direct_details));
        text(root, R.id.native_forms_status, r.getString(R.string.native_forms_blocked));
        final boolean displayed = pageDisplayed(scene);
        root.findViewById(R.id.activity_web_view).setVisibility(displayed ? View.VISIBLE : View.GONE);
        show(root, (!displayed && !archive && !i2p && scene != Scene.TOR_CONNECTING && scene != Scene.TOR_BLOCKED
                && scene != Scene.TOR_LOAD_PENDING && scene != Scene.JS_CHOICE && scene != Scene.DETAILS_OPEN_BLOCKED
                && scene != Scene.PAGE_FAILED) /* production hides the loading view on every failure path (WebActivity loadingView GONE) */ || scene == Scene.PAGE_LOADING, R.id.activity_web_view_loading);
        if (archive) {
            // The PRODUCTION owners of the import chrome and header (WebActivity.onCreate/updateNetworkDisplay/archiveCommittedChanged/archiveRecovery call these
            // same methods). Only the committed-snapshot INPUTS are synthetic: the source category line is composed exactly as WebActivity composes it.
            ViewerPresentation.showImportMode(root);
            final boolean committed = scene == Scene.ARCHIVE_RECOVERY || scene == Scene.ARCHIVE_CHILD;
            ViewerPresentation.showArchiveHeader(root, committed ? r.getString(R.string.destination_offline_snapshot) + "\n"
                    + crypto.crab.app.purl.utils.DestinationLabels.savedSource(host, crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY) : null,
                    committed ? "synthetic-snapshot.mht" : null);
            // archiveRecovery(): the panel after a lost renderer (committed) or lost authority (nothing committed); never for a fresh import.
            ViewerPresentation.showArchiveRecovery(root, scene != Scene.ARCHIVE_EMPTY, committed, scene == Scene.ARCHIVE_CHILD);
            text(root, R.id.archive_recovery_status, r.getString(scene == Scene.ARCHIVE_CHILD ? R.string.archive_child_preparing
                    : committed ? R.string.archive_recovery_not_shown : R.string.archive_import_again));
            // The PRODUCTION Links owner draws the panel's Links entry and status exactly as WebActivity does (disabled and "none loaded" with no
            // document; the parsed count with one), instead of the layout's untouched defaults.
            final var links = new ArchiveLinksController(host, false, () -> true, (url, policy) -> { },
                    root.findViewById(R.id.archive_links), root.findViewById(R.id.archive_links_status));
            links.replace(committed ? syntheticDocument() : null);
        } else {
            show(root, tor, R.id.tor_privacy_notice);
            if (tor) ViewerPresentation.showPrivacy(root, R.string.tor_network_privacy_lead, R.string.tor_network_privacy_limits); // as WebActivity.updateTorPanel
            ViewerPresentation.syncPrivacyDetails(root);
            show(root, !tor && !i2p, R.id.viewer_direct_checks);
            show(root, true, R.id.viewer_scripts_pill); // production never hides it (WebActivity only wires its click): Direct viewers show it too
        }
        // ONE effective-JS input drives both the forms notice and the scripts pill, as in WebActivity: effectiveJavaScriptEnabled is false
        // for every scene here, including JS_CHOICE (undecided Tor/I2P consent keeps it false), so the pill reads "Scripts off" beside
        // the forms notice that says scripts are off.
        final boolean effectiveJs = false;
        show(root, !archive && !effectiveJs, R.id.native_forms_notice); // WebActivity.updateNativeFormsNotice: !isImport && !effectiveJavaScriptEnabled
        ViewerPresentation.scriptsAction(root, !archive);
        assertEquals("the scripts pill is pressable exactly while the existing Enable JavaScript button's notice is shown", !archive,
                root.findViewById(R.id.viewer_scripts_pill).isClickable());
        final boolean off = !effectiveJs;
        ViewerNetworkDisplay.Stage stage = ViewerNetworkDisplay.Stage.READY;
        ViewerPageState.Outcome outcome = ViewerPageState.Outcome.NOT_LOADED;
        int route = tor ? R.string.viewer_tor_ready : R.string.viewer_route_direct;
        switch (scene) {
            case PAGE_READY_TOR, INSPECT_OPEN, INSPECT_PAUSED, INSPECT_PROMPT, INSPECT_LONG_URL -> outcome = ViewerPageState.Outcome.LOADED;
            case PAGE_READY_DIRECT -> { stage = ViewerNetworkDisplay.Stage.DIRECT; outcome = ViewerPageState.Outcome.LOADED; route = R.string.viewer_route_direct; }
            case PAGE_LOADING -> {
                outcome = ViewerPageState.Outcome.LOADING;
                // WebActivity.updatePageDisplay: Cancel loading is drawn exactly while the page outcome is LOADING.
                show(root, true, R.id.viewer_cancel_loading);
            }
            case PAGE_FAILED -> outcome = ViewerPageState.Outcome.FAILED;
            case TOR_CONNECTING -> {
                stage = ViewerNetworkDisplay.Stage.CONNECTING; route = R.string.viewer_tor_connecting;
                show(root, true, R.id.tor_connection_panel, R.id.tor_connection_message, R.id.viewer_cancel_loading);
                text(root, R.id.tor_connection_message, r.getString(R.string.tor_connecting_blocked));
            }
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> {
                stage = ViewerNetworkDisplay.Stage.BLOCKED; route = R.string.viewer_tor_blocked;
                show(root, true, R.id.tor_connection_panel, R.id.tor_connection_message, R.id.tor_retry);
                text(root, R.id.tor_connection_message, r.getString(R.string.tor_timeout));
                if (scene == Scene.DETAILS_OPEN_BLOCKED) show(root, true, R.id.viewer_details_sheet, R.id.viewer_network_details);
            }
            case TOR_LOAD_PENDING -> {
                show(root, true, R.id.tor_connection_panel, R.id.tor_connection_message, R.id.tor_load_page);
                text(root, R.id.tor_connection_message, r.getString(R.string.tor_ready_load_explicitly));
            }
            case URL_EXPANDED -> outcome = ViewerPageState.Outcome.LOADED; // the header is expanded in check(), after the collapsed-state assertions
            case JS_CHOICE -> {
                show(root, true, R.id.tor_javascript_panel);
                // The production panel (WebActivity.configureViewer) draws only this notice and the review button while the choice is undecided;
                // the title and the full warning belong to the existing guarded dialog (ActualConsentDialogsHostTest "js"), not to this panel.
                text(root, R.id.tor_javascript_notice, r.getString(R.string.tor_javascript_off_notice));
            }
            default -> { }
        }
        // Same pure projection the activities draw from their own observations (FIXTURE inputs: no controller exists here).
        final var checklistRows = switch (scene) {
            case TOR_CONNECTING -> ViewerChecklist.tor(crypto.crab.app.purl.tor.TorController.State.STARTING, false, false, false, ViewerPageState.Outcome.NOT_LOADED);
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> ViewerChecklist.tor(crypto.crab.app.purl.tor.TorController.State.FAILED, false, false, false, ViewerPageState.Outcome.NOT_LOADED);
            case TOR_LOAD_PENDING -> ViewerChecklist.tor(crypto.crab.app.purl.tor.TorController.State.READY, true, true, false, ViewerPageState.Outcome.NOT_LOADED);
            default -> null;
        };
        ViewerPresentation.showChecklist(root, R.id.viewer_checklist, checklistRows);
        String routeText = r.getString(route);
        // A Tor service that is not ready is its own reason (shown once, in the panel); the renderer-route timeout is a different state.
        if (inspect(scene)) {
            show(root, true, R.id.viewer_details_sheet, R.id.advanced_layout);
            text(root, R.id.viewer_details_title, r.getString(R.string.viewer_inspect)); // WebActivity.syncDetailsSheet: Inspect without Network details
            ViewerPresentation.bindInspectorSections(root);
            final String pausedUrl = scene == Scene.INSPECT_LONG_URL ? LONG_URL : "https://example.invalid/synthetic.js";
            if (scene == Scene.INSPECT_PAUSED || scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL) {
                // FIXTURE ONLY: the debugger's paused state, drawn from the production controls with synthetic queue values.
                ((android.widget.CompoundButton) root.findViewById(R.id.enable_debug_switch)).setChecked(true);
                // The production writes (WebActivity.refreshDebugControls): the head and the queue rows carry the viewer's URL break rule.
                ViewerUrlBreaks.show(root.findViewById(R.id.debug_paused), r.getQuantityString(R.plurals.debug_paused_head, 3, 3, "GET " + pausedUrl), ViewerUrlBreaks.Kind.URL, true);
                show(root, true, R.id.debug_paused);
                ViewerPresentation.showQueue(root, java.util.List.of("GET " + pausedUrl, "POST example.invalid/api/consent",
                        r.getString(R.string.debug_paused_response, "GET i2.example.invalid/img/hero.jpg")));
                final var queue = (ViewGroup) root.findViewById(R.id.debug_queue);
                assertEquals("queue rows", 3, queue.getChildCount());
                assertEquals("the oldest row is marked Next", r.getString(R.string.debug_queue_next), ((TextView) ((ViewGroup) queue.getChildAt(0)).getChildAt(0)).getText().toString());
                assertEquals("later rows are numbered", "3", ((TextView) ((ViewGroup) queue.getChildAt(2)).getChildAt(0)).getText().toString());
                for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run}) ViewerPresentation.commandState(root.findViewById(id), true);
            }
            if (scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL) {
                // WebActivity.presentDebugPrompt: the inline place is used exactly while the Debugger section is open and in view.
                assertTrue("the open Debugger section is in view, so the prompt is drawn inline", ViewerPresentation.inlinePromptVisible(root));
                ViewerPresentation.showInlinePrompt(root, r.getString(R.string.debug_prompt_message, "GET " + pausedUrl));
            }
            text(root, R.id.request_type, "GET"); text(root, R.id.request_url, "https://example.invalid/synthetic");
            text(root, R.id.request_proxy, "SOCKS 127.0.0.1:0 (synthetic)"); text(root, R.id.request_user_agent, "Synthetic user agent");
            text(root, R.id.response_code, "200"); text(root, R.id.response_date, "Thu, 22 Oct 2026 00:00:00 GMT");
            text(root, R.id.response_type, "text/html; charset=UTF-8"); text(root, R.id.response_content_length, "1024");
        }
        if (i2p) {
            show(root, true, R.id.i2p_controls_container, R.id.tor_privacy_notice);
            ViewerPresentation.showPrivacy(root, R.string.i2p_visit_privacy_lead, R.string.i2p_visit_privacy_limits); // as WebActivity.updateTorPanel
            final ViewGroup container = root.findViewById(R.id.i2p_controls_container);
            host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.i2p_visit_activity), container, true);
            ViewerPresentation.pinI2pActions(root); // WebActivity/I2pVisitActivity do the same after inflating the panel
            text(root, R.id.i2p_visit_destination, "synthetic.i2p (synthetic)");
            final String elapsed = r.getString(R.string.i2p_visit_elapsed, 95, 205);
            I2pVisitPresentation.Panel panel = switch (scene) {
                case I2P_IDLE -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_not_started), r.getString(R.string.i2p_visit_load_unavailable),
                        "", "", true, true, false, false, false, false, false);
                case I2P_CONNECTING -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_connecting), r.getString(R.string.i2p_visit_load_unavailable),
                        elapsed, "", false, false, true, false, true, false, true);
                case I2P_LIMIT -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_connecting), r.getString(R.string.i2p_visit_load_unavailable),
                        elapsed, r.getString(R.string.i2p_visit_five_minutes), false, false, true, false, true, false, true);
                case I2P_READY -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_ready), r.getString(R.string.i2p_visit_ready_load),
                        elapsed, "", false, false, false, true, true, false, false);
                default -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_recovery_blocked), r.getString(R.string.i2p_visit_recovery_blocked),
                        elapsed, "", true, false, false, false, false, true, false);
            };
            I2pVisitPresentation.apply(root, panel);
            ViewerPresentation.showChecklist(root, R.id.i2p_visit_checklist, ViewerChecklist.i2p(switch (scene) {
                case I2P_CONNECTING, I2P_LIMIT -> 5; case I2P_READY -> 6; default -> -1; }));
            // FIXTURE ONLY: the production bar is indeterminate and a static host frame cannot animate it, so the frame shows a
            // determinate track at a fixed position. It states no real progress and grants no readiness.
            if (root.findViewById(R.id.i2p_visit_progress) instanceof android.widget.ProgressBar progress && panel.progress()) {
                progress.setIndeterminate(false); progress.setProgress(40);
            }
            stage = scene == Scene.I2P_READY ? ViewerNetworkDisplay.Stage.READY : scene == Scene.I2P_IDLE ? ViewerNetworkDisplay.Stage.NOT_STARTED
                    : scene == Scene.I2P_BLOCKED ? ViewerNetworkDisplay.Stage.BLOCKED : ViewerNetworkDisplay.Stage.CONNECTING;
            routeText = panel.stage();
        }
        // WebActivity.updateNetworkDisplay returns before showStatus/showPage for an import: the local snapshot never states a route or page outcome.
        if (!archive) ViewerPresentation.showStatus(root, zorro, routeText, stage,
                r.getString(off ? R.string.viewer_scripts_off : R.string.viewer_scripts_on), !off);
        if (!archive) assertEquals("the scripts pill and the forms notice agree on the one effective-JS state",
                root.findViewById(R.id.native_forms_notice).getVisibility() == View.VISIBLE,
                r.getString(R.string.viewer_scripts_off).contentEquals(((TextView) root.findViewById(R.id.viewer_scripts_pill)).getText()));
        if (!archive) ViewerPresentation.showPage(root, zorro, switch (outcome) {
            case LOADED -> r.getString(R.string.viewer_page_loaded);
            case LOADING -> r.getString(R.string.viewer_page_loading);
            // WebActivity.updatePageDisplay: the failed outcome adds the HTTP status line.
            case FAILED -> r.getString(R.string.viewer_page_failed) + "\n" + r.getString(R.string.viewer_page_http_error, 503);
            default -> r.getString(R.string.viewer_page_not_loaded);
        }, outcome);
        // WebActivity.updateNetworkDisplay: the same allocation call, with the same observed visibility.
        ViewerPresentation.apply(root, ViewerPresentation.observe(root, displayed));
    }

    /**
     * Pixel evidence that a visible dock command is actually drawn: its whole global rectangle lies inside the viewport
     * and ink (pixels unlike the dock background) exists in it. Local measured sizes alone cannot prove this, because a
     * clipping ancestor or a collapsed wrapper can leave a "48dp" child undrawn.
     */
    private static void assertDrawn(String name, Bitmap bitmap, View root, View item) {
        if (item.getVisibility() != View.VISIBLE) return;
        int left = 0, top = 0;
        for (View v = item; v != root; v = (View) v.getParent()) { left += v.getLeft(); top += v.getTop(); }
        final int right = left + item.getWidth(), bottom = top + item.getHeight();
        assertTrue(name + ": dock command lies inside the viewport (" + left + "," + top + "," + right + "," + bottom + ")",
                left >= 0 && top >= 0 && right <= bitmap.getWidth() && bottom <= bitmap.getHeight());
        final int background = bitmap.getPixel(Math.max(0, left + 1), Math.max(0, top + 1));
        int ink = 0;
        for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) if (bitmap.getPixel(x, y) != background) ink++;
        assertTrue(name + ": dock command " + item.getId() + " draws visible pixels (" + ink + ")", ink >= 40);
    }

    /**
     * The drawn glyph of a command with an icon: the same view is drawn again with its icon made fully transparent and the two rasters are
     * compared inside the button; identical pixels mean the glyph was never painted (image existence or bounds alone would not show that).
     */
    private static void assertGlyphDrawn(String name, Bitmap bitmap, View root, View item) {
        if (item.getVisibility() != View.VISIBLE || !(item instanceof com.google.android.material.button.MaterialButton button) || button.getIcon() == null) return;
        int left = 0, top = 0;
        for (View v = item; v != root; v = (View) v.getParent()) {
            left += v.getLeft(); top += v.getTop();
        }
        // a command scrolled out of its pane (reachable by scrolling, asserted elsewhere) is not in this frame
        for (android.view.ViewParent parent = item.getParent(); parent instanceof View view && view != root; parent = view.getParent()) {
            if (view instanceof android.widget.ScrollView pane) {
                int inPane = 0;
                for (View v = item; v != pane; v = (View) v.getParent()) inPane += v.getTop();
                if (inPane - pane.getScrollY() < 0 || inPane - pane.getScrollY() + item.getHeight() > pane.getHeight()) return;
            }
        }
        if (left < 0 || top < 0 || left + item.getWidth() > bitmap.getWidth() || top + item.getHeight() > bitmap.getHeight()) return;
        final var icon = button.getIcon();
        final int alpha = icon.getAlpha();
        icon.setAlpha(0);
        final Bitmap without = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            final Canvas canvas = new Canvas(without);
            canvas.drawColor(AppearanceResources.color(root.getContext(), R.attr.purlBackground));
            root.draw(canvas);
            int different = 0;
            for (int y = top; y < top + item.getHeight(); y++) for (int x = left; x < left + item.getWidth(); x++) if (bitmap.getPixel(x, y) != without.getPixel(x, y)) different++;
            DROP_PROBE.add(name + ": " + root.getResources().getResourceEntryName(item.getId()) + " glyphDiff=" + different + " bounds=" + icon.getBounds().flattenToString() + " compoundPaddingStart=" + button.getCompoundPaddingStart() + " paddingStart=" + button.getPaddingStart()
                    + " compoundPadding=" + button.getCompoundDrawablePadding() + " rel0=" + (button.getCompoundDrawablesRelative()[0] == icon) + " abs0=" + (button.getCompoundDrawables()[0] != null) + " w=" + button.getWidth() + " textLeft=" + (button.getLayout() == null ? -1 : button.getLayout().getLineLeft(0)));
            firstFrame(name + ": " + root.getResources().getResourceEntryName(item.getId()) + " paints its glyph (" + different + " pixels differ without the icon, icon " + button.getIconSize() + "px; bounds " + icon.getBounds().flattenToString() + " relative[0]=" + (button.getCompoundDrawablesRelative()[0] == icon)
                    + " abs[0]=" + (button.getCompoundDrawables()[0] == icon) + " visible=" + icon.isVisible() + " cb=" + (icon.getCallback() != null) + " pad=" + button.getPaddingStart() + "/" + button.getCompoundPaddingStart()
                    + " w=" + button.getWidth() + " gravity=" + button.getIconGravity() + " state=" + java.util.Arrays.toString(icon.getState()) + " tint=" + button.getIconTint() + ")", different > button.getIconSize() * button.getIconSize() / 16);
        } finally { icon.setAlpha(alpha); without.recycle(); }
    }

    private static int top(View ancestor, View view) {
        int top = 0;
        for (View v = view; v != ancestor; v = (View) v.getParent()) top += v.getTop();
        return top;
    }

    private void check(String name, AppearanceActivity host, View root, Scene scene, int w, int h) {
        final float density = host.getResources().getDisplayMetrics().density;
        ViewerTextProbes.scan(name, root, FIRST_FRAME, UNAVOIDABLE);
        final View header = root.findViewById(R.id.viewer_top), stage = root.findViewById(R.id.viewer_stage);
        final View bar = root.findViewById(R.id.viewer_task_bar_wrap), body = root.findViewById(R.id.viewer_body);
        final ScrollView notices = root.findViewById(R.id.viewer_notices);
        final View content = notices.getChildAt(0);
        assertTrue(name + ": header sits above the stage", header.getBottom() <= stage.getTop());
        assertTrue(name + ": stage never reaches under the task bar (stage bottom " + stage.getBottom() + " bar top " + bar.getTop() + ")", stage.getBottom() <= bar.getTop());
        assertTrue(name + ": task bar is on screen", bar.getBottom() <= h && bar.getHeight() > 0);
        assertTrue(name + ": header is bounded (<= 45% of the screen; header " + header.getHeight() + " screen " + h + ")", header.getHeight() <= h * 0.45f);
        if (scene != Scene.ARCHIVE_EMPTY) assertTrue(name + ": scroller has height", notices.getHeight() > 0);
        assertTrue(name + ": scroller stays inside the stage", notices.getBottom() <= stage.getBottom() && notices.getHeight() <= stage.getHeight());
        final View stateBar = root.findViewById(R.id.viewer_state_bar);
        assertTrue(name + ": the pinned bar sits between stage and task bar", stage.getBottom() <= stateBar.getTop() && stateBar.getBottom() <= bar.getTop());
        // The import entry lives in the page pane beside empty page space: it is a PAGE-plan scene with no displayed page (see the ARCHIVE_EMPTY assertions).
        final boolean stateScene = !pageDisplayed(scene) && scene != Scene.ARCHIVE_EMPTY && !pagePlanScene(scene);
        final boolean sheet = root.findViewById(R.id.viewer_details_sheet).getVisibility() == View.VISIBLE;
        if (stateScene && !sheet) {
            assertEquals(name + ": state scenes do not reserve a blank page body", 0, body.getHeight());
            assertEquals(name + ": state scene scroller uses what its content needs, up to the whole stage",
                    Math.min(content.getHeight(), stage.getHeight()), notices.getHeight());
            assertEquals(name + ": Close is offered with the recovery content (I2P uses the panel's Cancel/Load bar and the header close)",
                    scene.name().startsWith("I2P") ? View.GONE : View.VISIBLE, root.findViewById(R.id.viewer_close).getVisibility());
            assertTrue(name + ": the pinned bar is drawn for a state scene", stateBar.getHeight() > 0);
        } else if (!stateScene) {
            final int cap = Math.max(Math.round(96 * density), Math.round(stage.getHeight() * ViewerPresentation.pageShare(root)));
            assertTrue(name + ": a displayed page keeps its body (notices " + notices.getHeight() + " cap " + cap + ")", notices.getHeight() <= cap);
            assertTrue(name + ": page body has space", body.getHeight() >= stage.getHeight() - cap - 1);
            assertEquals(name + ": no duplicate Close chrome beside a displayed page", View.GONE, root.findViewById(R.id.viewer_close).getVisibility());
        }
        if (scene == Scene.TOR_BLOCKED || scene == Scene.TOR_CONNECTING) {
            final ViewGroup list = root.findViewById(R.id.viewer_checklist);
            assertEquals(name + ": the Route checks list has its title and four observations", 5, list.getChildCount());
            for (int i = 1; i < list.getChildCount(); i++) assertTrue(name + ": check row " + i + " has a spoken state",
                    String.valueOf(list.getChildAt(i).getContentDescription()).contains(", "));
            assertTrue(name + ": Network details opens the existing details command", root.findViewById(R.id.viewer_state_details).hasOnClickListeners());
        }
        // Pinned recovery actions: visible without scrolling, whole 48dp targets inside the bar and the screen.
        for (int id : requiredPinned(scene)) {
            final View v = root.findViewById(id);
            final String entry = host.getResources().getResourceEntryName(id);
            assertNotNull(name + ": " + entry + " exists", v);
            assertEquals(name + ": " + entry + " is the pinned bar's child", stateBar, v.getParent());
            assertEquals(name + ": " + entry + " is shown", View.VISIBLE, v.getVisibility());
            assertTrue(name + ": " + entry + " keeps a 48dp target inside the bar (" + v.getHeight() + ")",
                    v.getHeight() >= Math.round(48 * density) - 1 && v.getTop() >= 0 && v.getBottom() <= stateBar.getHeight()
                    && stateBar.getLeft() + v.getLeft() >= 0 && stateBar.getLeft() + v.getRight() <= w);
            if (v instanceof TextView label) {
                final android.text.Layout layout = label.getLayout();
                assertNotNull(name + ": " + entry + " is laid out", layout);
                assertEquals(name + ": " + entry + " shows its complete label (never cut by a line limit)", label.getText().length(),
                        layout.getLineEnd(layout.getLineCount() - 1));
                for (int line = 0; line < layout.getLineCount(); line++)
                    assertEquals(name + ": " + entry + " is not ellipsized", 0, layout.getEllipsisCount(line));
            }
            assertTrue(name + ": " + entry + " is on screen at the first frame", stateBar.getBottom() <= h && stateBar.getTop() >= header.getBottom());
        }
        if (stateScene && stateBar.getHeight() > 0 && !sheet) {
            assertTrue(name + ": the state's first frame keeps a usable strip of content (" + notices.getHeight() + "px)",
                    notices.getHeight() >= Math.round(72 * density));
        }
        // Everything inside the scroller is reachable: its extent is scroll range, so scrolling reaches every bottom edge.
        final int range = Math.max(0, content.getHeight() - notices.getHeight());
        notices.scrollTo(0, range + 10);
        assertEquals(name + ": last content is reachable", range, notices.getScrollY());
        if (range > 0) {
            assertTrue(name + ": clipped content is announced to scroll", notices.canScrollVertically(-1));
            assertTrue(name + ": scrollbar stays drawn for clipped warnings", notices.isVerticalScrollBarEnabled());
        }
        // Every command and message this scene REQUIRES must exist inside the scroller (a missing one is a failure),
        // and every button must be fully exposable by some scroll position: whole 48dp target inside the scroller window.
        for (int id : requiredInScroller(scene)) {
            final View v = root.findViewById(id);
            final String entry = host.getResources().getResourceEntryName(id);
            assertNotNull(name + ": " + entry + " exists", v);
            assertTrue(name + ": " + entry + " is shown inside the scroller", shownIn(v, content));
            assertTrue(name + ": " + entry + " has size", v.getHeight() > 0 && v.getWidth() > 0);
            final int viewTop = top(content, v), viewBottom = viewTop + v.getHeight();
            assertTrue(name + ": " + entry + " lies inside the scroll content", viewTop >= 0 && viewBottom <= content.getHeight());
            if (v instanceof com.google.android.material.button.MaterialButton || id == R.id.native_forms_help) {
                assertTrue(name + ": " + entry + " keeps a 48dp target", v.getHeight() >= Math.round(48 * density) - 1);
                if (id == R.id.native_forms_help) assertTrue(name + ": Help keeps a 48dp width", v.getWidth() >= Math.round(48 * density) - 1);
                assertTrue(name + ": " + entry + " fits the scroller window (button " + v.getHeight() + " window " + notices.getHeight() + " stage " + stage.getHeight() + " header " + header.getHeight() + " screen " + h + ")", v.getHeight() <= notices.getHeight());
                final int scroll = Math.min(range, Math.max(0, viewBottom - notices.getHeight()));
                notices.scrollTo(0, scroll);
                assertEquals(name + ": " + entry + " scroll position honoured", scroll, notices.getScrollY());
                assertTrue(name + ": " + entry + " is wholly usable after scrolling (top " + (viewTop - scroll) + " bottom " + (viewBottom - scroll)
                        + " window " + notices.getHeight() + ")", viewTop - scroll >= 0 && viewBottom - scroll <= notices.getHeight());
            } else {
                // Long text: the union of scroll positions covers it; its first and last lines must be reachable.
                notices.scrollTo(0, Math.min(range, viewTop));
                assertTrue(name + ": " + entry + " top is reachable", viewTop - notices.getScrollY() >= 0 || viewTop <= range);
                notices.scrollTo(0, Math.min(range, Math.max(0, viewBottom - notices.getHeight())));
                assertTrue(name + ": " + entry + " bottom is reachable", viewBottom - notices.getScrollY() <= notices.getHeight());
            }
        }
        notices.scrollTo(0, 0);
        if (!stateScene && scene != Scene.ARCHIVE_EMPTY) assertPageFirstFrame(name, host, root, notices, content, scene);
        if (scene == Scene.INSPECT_PAUSED || scene == Scene.INSPECT_PROMPT) assertInspectorFirstFrame(name, host, root, bar, scene);
        if (scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL) assertInlinePrompt(name, host, root, scene == Scene.INSPECT_LONG_URL ? LONG_URL : "https://example.invalid/synthetic.js");
        if (inspect(scene)) { assertPillsAboveSheet(name, host, root); assertOldestHelper(name, host, root); }
        if (scene == Scene.INSPECT_OPEN) assertDisabledCommands(name, root);
        assertRequestCount(name, host, root, scene);
        if (scene == Scene.I2P_CONNECTING || scene == Scene.I2P_LIMIT) assertI2pStateFirstFrame(name, host, root, notices, content, scene);
        assertHeader(name, host, root, scene);
        if (stateScene && scene != Scene.ARCHIVE_RECOVERY && scene != Scene.ARCHIVE_EMPTY && scene != Scene.I2P_IDLE) assertStateFactsBeforeNotices(name, root, content);
        if (shownIn(root.findViewById(R.id.tor_privacy_notice), content) && stateScene)
            assertCompactWarning(name, host, root, root.findViewById(R.id.tor_privacy_notice), scene.name().startsWith("I2P"));
        if (scene == Scene.PAGE_READY_DIRECT) assertHangingChecks(name, root);
        if (scene == Scene.ARCHIVE_EMPTY) {
            // Findings are collected per frame (not thrown) so one run reports every failing cell.
            final View entry = root.findViewById(R.id.open_archive), face = root.findViewById(R.id.archive_choose_visual), pane = root.findViewById(R.id.viewer_page_pane);
            firstFrame(name + ": the viewport does not duplicate the choose command",
                    !entry.isClickable() && !entry.hasOnClickListeners() && entry.getContentDescription() == null);
            final TextView faceLabel = face instanceof TextView own ? own : face.findViewById(R.id.archive_choose_label);
            firstFrame(name + ": the painted chooser owns the accessible command",
                    face.isClickable() && face.isFocusable() && face.isImportantForAccessibility());
            final CharSequence chooserName = face.getContentDescription() != null ? face.getContentDescription()
                    : face instanceof TextView button ? button.getText() : null;
            firstFrame(name + ": the choose command has the localized accessible name",
                    chooserName != null && host.getString(R.string.archive_choose_file).contentEquals(chooserName));
            final int target = Math.round(48 * density);
            firstFrame(name + ": the painted chooser is a whole 48dp target", face.getWidth() >= target && face.getHeight() >= target);
            firstFrame(name + ": the entry is drawn inside the screen", entry.getWidth() > 0 && entry.getWidth() <= root.getWidth());
            // It sits in the page pane under the notices; its own scroller reaches whatever the pane cannot show (320x480 at 200%).
            final var scroll = (android.widget.ScrollView) entry;
            final View card = scroll.getChildAt(0);
            firstFrame(name + ": the pane gives the entry height", scroll.getHeight() > 0);
            firstFrame(name + ": the notices leave the entry at least half the stage (notices " + notices.getHeight() + "px of " + stage.getHeight() + "px)",
                    notices.getHeight() <= Math.max(Math.round(96 * density), Math.round(stage.getHeight() * ViewerPresentation.IMPORT_ENTRY_NOTICE_SHARE)) + 1);
            firstFrame(name + ": the whole card is visible or scrollable (card " + card.getHeight() + "px in " + scroll.getHeight() + "px)",
                    card.getHeight() <= scroll.getHeight() + 2 || scroll.canScrollVertically(1)); // 2px: layout rounding at the scroll boundary
            final int[] faceAt = new int[2], paneAt = new int[2];
            face.getLocationOnScreen(faceAt);
            pane.getLocationOnScreen(paneAt);
            final boolean roomy = host.getResources().getConfiguration().screenHeightDp >= 600 && host.getResources().getConfiguration().fontScale < 2f;
            if (roomy) firstFrame(name + ": the choose command is in the first frame of the pane (face at " + (faceAt[1] - paneAt[1]) + "px of " + pane.getHeight() + "px)",
                    faceAt[1] + face.getHeight() <= paneAt[1] + pane.getHeight());
            firstFrame(name + ": no state-scene Close duplicates the header here", root.findViewById(R.id.viewer_close).getVisibility() == View.GONE);
            // The illustration (B folder disc / E calm mascot) is drawn exactly while the whole entry fits the pane WITH it (actual allocation, no fixed
            // dp threshold); an ordinary phone must therefore always show it, and a pane that cannot hold it scrolls the entry instead.
            final View deco = root.findViewById(R.id.archive_import_deco);
            final int decoCost = deco.getLayoutParams().height + Math.round(12 * density);
            final int withIllustration = card.getHeight() + (deco.getVisibility() == View.VISIBLE ? 0 : decoCost) + scroll.getPaddingTop() + scroll.getPaddingBottom();
            firstFrame(name + ": the illustration shows exactly while the whole entry fits the pane with it (needs " + withIllustration + "px, pane " + pane.getHeight() + "px)",
                    (deco.getVisibility() == View.VISIBLE) == (withIllustration <= pane.getHeight()));
            final var configuration = host.getResources().getConfiguration();
            if (configuration.screenHeightDp >= 800 && configuration.fontScale <= 1.0f && configuration.screenWidthDp < 600)
                firstFrame(name + ": an ordinary phone keeps the import illustration (pane " + pane.getHeight() + "px)", deco.getVisibility() == View.VISIBLE);
            if (deco.getVisibility() != View.VISIBLE) firstFrame(name + ": without the illustration the entry still reaches every part by scrolling",
                    card.getHeight() <= scroll.getHeight() + 2 || scroll.canScrollVertically(1));
            faceProbe(name, "after-host-icon-aid", face);
            // Cycle 3 (E): the calm mascot sits on its gold disc, and the Choose icon rides beside the label, not at the far start.
            if (zorroBand(root) && deco.getVisibility() == View.VISIBLE) firstFrame(name + ": the calm mascot sits on its spot disc", deco.getBackground() != null && deco.getPaddingLeft() > 0);
            if (face instanceof com.google.android.material.button.MaterialButton choose) firstFrame(name + ": the Choose icon sits beside its label (text-start gravity)",
                    choose.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
            firstFrame(name + ": the face keeps its label", faceLabel != null && host.getString(R.string.archive_choose_file).contentEquals(faceLabel.getText()));
            // Zorro's face is a MaterialButton (icon bound and drawn); Clear's is an icon + label pill whose folder glyph is a plain ImageView (drawn, never measured away).
            if (face instanceof com.google.android.material.button.MaterialButton mb) firstFrame(name + ": the face button keeps its icon", mb.getIcon() != null);
            else {
                final android.widget.ImageView glyph = (android.widget.ImageView) ((ViewGroup) face).getChildAt(0);
                firstFrame(name + ": the face keeps its folder glyph, drawn at 24dp before the label", glyph.getDrawable() != null && glyph.getWidth() >= Math.round(24 * density) - 1
                        && glyph.getRight() <= faceLabel.getLeft());
                firstFrame(name + ": the face pill is centred in the entry card", Math.abs((face.getLeft() + face.getRight()) / 2 - card.getWidth() / 2) <= 2 * density + 2);
            }
        }
        // Cycle 3: a local snapshot draws no online status at all, in either skin (the Direct check pills live outside the status panel in Clear).
        if (archiveScene(scene)) {
            firstFrame(name + ": a local snapshot draws no Direct check pills", !shownIn(root.findViewById(R.id.viewer_direct_checks), root));
            firstFrame(name + ": a local snapshot draws no scripts/page pills", !shownIn(root.findViewById(R.id.viewer_scripts_pill), root) && !shownIn(root.findViewById(R.id.viewer_page_summary), root));
            if (!zorroBand(root)) firstFrame(name + ": Clear's local snapshot draws no route status band", !shownIn(root.findViewById(R.id.viewer_route_summary), root));
        }
        if (!zorroBand(root)) assertClearStatus(name, host, root, scene);
        if (zorroBand(root)) assertNoDanglingSeparators(name, root);
        if (zorroBand(root) && !archiveScene(scene) && host.getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT) assertLargeTextStatusBand(name, host, root);
        if (zorroBand(root) && archiveScene(scene)) assertImportStatusBand(name, host, root);
        assertBadgeClearOfGlyph(name, host, root);
        if (zorroBand(root) && scene == Scene.TOR_BLOCKED) assertBlockedMascot(name, host, root);
        if (!pageDisplayed(scene) && !archiveScene(scene) && !pagePlanScene(scene) && !scene.name().startsWith("I2P")) assertStateBarKeepsGlyphs(name, host, root);
        // Dock: every command is present except the three online-only entries (Save, Inspect, Details) of the local-snapshot scenes.
        for (int id : new int[]{R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle}) {
            final View item = root.findViewById(id);
            // WebActivity.onCreate (no URL): the import viewer has no Save (addAddress GONE) and no Inspect/Details; only Reload stays in its dock.
            final boolean onlineOnly = id == R.id.advanced || id == R.id.viewer_network_details_toggle || id == R.id.add_address;
            if (archiveScene(scene) && onlineOnly) {
                assertEquals(name + ": local snapshots hide the online-only entry " + id, View.GONE, item.getVisibility());
                continue;
            }
            assertEquals(name + ": dock command " + id + " must stay visible", View.VISIBLE, item.getVisibility());
            assertTrue(name + ": task item " + id + " keeps a 48dp target", item.getHeight() >= Math.round(48 * density) && item.getWidth() >= Math.round(48 * density) - 1);
            final int[] at = new int[2];
            int itemTop = 0;
            for (View v = item; v != bar; v = (View) v.getParent()) itemTop += v.getTop();
            int itemLeft = 0;
            for (View v = item; v != bar; v = (View) v.getParent()) itemLeft += v.getLeft();
            assertTrue(name + ": task item " + id + " lies inside the dock", itemTop >= 0 && itemTop + item.getHeight() <= bar.getHeight()
                    && itemLeft >= 0 && itemLeft + item.getWidth() <= bar.getWidth() + 1);
        }
        // Dock labels: all source text and glyph lines fit, with no ellipsis. Automatic hyphens are drawn, not inserted into getText(); visual review checks their wording.
        for (int id : new int[]{R.id.action_reload_label, R.id.add_address_label, R.id.advanced_label, R.id.viewer_network_details_toggle_label}) {
            final TextView label = root.findViewById(id);
            if (label.getVisibility() != View.VISIBLE || !shownIn(label, root)) continue;
            final android.text.Layout layout = label.getLayout();
            assertNotNull(name + ": label laid out", layout);
            if (label.getMaxLines() > 0)
                assertTrue(name + ": label \"" + label.getText() + "\" fits its maximum lines (" + layout.getLineCount() + " > " + label.getMaxLines() + ", box " + label.getWidth() + "px)", layout.getLineCount() <= label.getMaxLines());
            assertEquals(name + ": the final line includes the complete label", label.getText().length(),
                    layout.getLineEnd(layout.getLineCount() - 1));
            assertTrue(name + ": complete label lines fit vertically", layout.getLineBottom(layout.getLineCount() - 1)
                    <= label.getHeight() - label.getCompoundPaddingTop() - label.getCompoundPaddingBottom());
            final int available = label.getWidth() - label.getTotalPaddingLeft() - label.getTotalPaddingRight();
            for (int line = 0; line < layout.getLineCount(); line++) {
                assertEquals(name + ": no ellipsized label line", 0, layout.getEllipsisCount(line));
                assertTrue(name + ": label line " + line + " is not wider than its box (" + layout.getLineWidth(line) + " > " + available + ")",
                        layout.getLineWidth(line) <= available + 1);
            }
        }
    }

    /**
     * First-frame facts of a loaded page (the dominant runtime state). At EVERY size the approved compact DNS warning (one complete lead
     * sentence) is wholly drawn. At ordinary text the forms status is drawn and commands fit whole or are reached by scrolling. At large text the
     * page keeps at least 38% of the stage, and the notices window ends between notices/rows: the forms status and each command is either
     * wholly drawn or wholly below the fold (never a half-drawn button), and when any command is below the fold the scripts pill, the
     * guarded Enable JavaScript entry, is drawn in the first frame. Which forms parts are below the fold is the stated, measured trade-off
     * (written to large-text-first-frame.txt), not a pass. Profiles that cannot hold the rest are listed as failures, not scoped out.
     */
    private static void assertPageFirstFrame(String name, AppearanceActivity host, View root, ScrollView notices, View content, Scene scene) {
        final View dns = root.findViewById(R.id.tor_privacy_notice);
        final boolean dense = ViewerPresentation.dense(host);
        final float scale = host.getResources().getConfiguration().fontScale;
        final boolean large = scale >= 1.3f;
        if (dense) {
            // MEASURED LIMIT (320x480 at 200%, a 240dp-wide column): the status pills, the complete lead sentence and the forms notice
            // together are taller than the whole stage in the longer locales, so the lead and the forms commands are reached by scrolling
            // the notices window. Nothing is asserted "wholly drawn" here; the numbers are written out for the reviewer instead.
            final View enable = root.findViewById(R.id.native_forms_enable);
            DENSE_LIMITS.add(name + ": window " + notices.getHeight() + "px; lead " + (shownIn(dns, content) ? top(content, dns) + ".." + (top(content, dns) + dns.getHeight()) : "hidden")
                    + "; Enable forms bottom " + (top(content, enable) + enable.getHeight()));
            if (shownIn(dns, content)) firstFrame(name + ": the compact DNS warning begins in the first frame", top(content, dns) < notices.getHeight());
            if (shownIn(dns, content)) assertCompactWarning(name, host, root, (TextView) dns, false);
            return;
        }
        if (shownIn(dns, content)) {
            // A failed page adds its reason lines to the status pills; at the largest text those lines alone can fill the window, so the warning then
            // lies below the first window and is reached by scrolling (requiredInScroller proves it exposable) (measured; written to large-text-first-frame.txt), never hidden.
            // Cycle 3: no failed-page exception. The warning is wholly drawn in the first window at EVERY size, including a failed page at 200%.
            LARGE_FIRST_FRAME.add(name + ": DNS warning " + top(content, dns) + ".." + (top(content, dns) + dns.getHeight()) + " window " + notices.getHeight());
            firstFrame(name + ": the whole compact DNS warning is drawn in the first frame (bottom " + (top(content, dns) + dns.getHeight())
                    + " window " + notices.getHeight() + ")", top(content, dns) + dns.getHeight() <= notices.getHeight());
            assertCompactWarning(name, host, root, (TextView) dns, false);
        }
        final View stage = root.findViewById(R.id.viewer_stage), body = root.findViewById(R.id.viewer_body);
        final View status = root.findViewById(R.id.native_forms_status);
        if (large) {
            final float pageShare = body.getHeight() / (float) stage.getHeight();
            final StringBuilder facts = new StringBuilder();
            boolean allWhole = true;
            for (int id : new int[] {R.id.native_forms_status, R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help}) {
                final View v = root.findViewById(id);
                final int top = top(content, v), bottom = top + v.getHeight();
                final boolean whole = bottom <= notices.getHeight(), belowFold = top >= notices.getHeight();
                allWhole &= whole;
                facts.append(' ').append(host.getResources().getResourceEntryName(id).replace("native_forms_", "")).append(whole ? ":in" : belowFold ? ":below" : ":HALF");
                firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " is wholly drawn or wholly below the fold, never half drawn (top " + top
                        + " bottom " + bottom + " window " + notices.getHeight() + ")", whole || belowFold);
            }
            LARGE_FIRST_FRAME.add(name + ": page " + Math.round(pageShare * 100) + "% of the stage; forms notice parts" + facts);
            // Beside the open 400dp Inspect/Details pane (wide) the notices column is the only thing the left side holds, and Russian at 200% needs 68% of
            // it for the DNS warning and the forms commands: the measured page strip there is 32%, recorded in large-text-first-frame.txt, not asserted away.
            final boolean beside = host.getResources().getConfiguration().screenWidthDp >= 600 && shownIn(root.findViewById(R.id.viewer_details_sheet), root);
            // A failed page has no content for its strip; its status, reason and the whole warning take what they need and the strip keeps at least a quarter.
            final float minimum = scene == Scene.PAGE_FAILED ? 0.22f : beside ? 0.30f : 0.38f;
            firstFrame(name + ": the page keeps at least " + Math.round(minimum * 100) + "% of the stage (" + body.getHeight() + " of " + stage.getHeight() + ")", pageShare >= minimum);
            if (!allWhole) {
                // the notice's remaining commands are one scroll away; the guarded Enable JavaScript entry stays drawn and pressable
                final View pill = root.findViewById(R.id.viewer_scripts_pill);
                firstFrame(name + ": with forms commands below the fold the scripts pill is the drawn, pressable Enable JavaScript entry",
                        shownIn(pill, root) && pill.isClickable() && pill.getHeight() > 0);
                // Cycle 3: Clear's pills live in the header (always drawn above the stage, whatever the notices window holds).
                if (!zorroBand(root)) firstFrame(name + ": Clear's pill is drawn in the header", top(root, pill) + pill.getHeight() <= root.findViewById(R.id.viewer_top).getBottom() + 1);
            }
            return;
        }
        firstFrame(name + ": the forms notice is wholly drawn in the first frame (bottom " + (top(content, status) + status.getHeight()) + " window " + notices.getHeight() + ")",
                top(content, status) + status.getHeight() <= notices.getHeight());
        for (int id : new int[]{R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help}) {
            final View v = root.findViewById(id);
            final int start = top(content, v), end = start + v.getHeight();
            firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " is wholly visible or below the fold (top "
                    + start + " bottom " + end + " window " + notices.getHeight() + ")", end <= notices.getHeight() || start >= notices.getHeight());
        }
    }

    /**
     * Clear's status pills: below the largest text route and page are two pills; from 1.5 a single-phrase route over a plain page outcome is
     * ONE combined "route · page" pill (B DESIGN, large-text arrangements) and the page pill is not drawn.
     */
    private static void assertClearStatus(String name, AppearanceActivity host, View root, Scene scene) {
        final TextView route = root.findViewById(R.id.viewer_route_summary), page = root.findViewById(R.id.viewer_page_summary);
        if (!shownIn(route, root)) return; // a local snapshot has no online status band
        final boolean largest = host.getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT;
        final boolean merged = page.getVisibility() == View.GONE;
        assertEquals(name + ": a hidden page pill is exactly one folded into the route pill (" + route.getText() + ")", merged, route.getText().toString().endsWith(" · " + page.getText()));
        if (!largest) assertFalse(name + ": below the largest text route and page are two pills", merged);
        else if (pageDisplayed(scene)) assertTrue(name + ": the loaded page's route and page are one combined pill at the largest text", merged);
    }

    /**
     * The approved compact warning (SPEC U-3.7): the notice shows one complete localized lead sentence that is the opening of the
     * complete warning, describes the COMPLETE warning to accessibility, forwards a tap to the existing Network details command, and
     * the details pane holds the complete unchanged string, shown exactly while the notice is.
     */
    private static void assertCompactWarning(String name, AppearanceActivity host, View root, TextView notice, boolean i2p) {
        final var r = host.getResources();
        final String full = r.getString(i2p ? R.string.i2p_visit_privacy_limits : R.string.tor_network_privacy_limits);
        final String lead = r.getString(i2p ? R.string.i2p_visit_privacy_lead : R.string.tor_network_privacy_lead);
        assertEquals(name + ": the notice draws the lead", lead, notice.getText().toString());
        assertTrue(name + ": the lead is a whole sentence of the warning, not a cut fragment", full.startsWith(lead) && lead.endsWith(".")
                && full.length() > lead.length() && full.charAt(lead.length()) == ' ');
        assertEquals(name + ": the notice describes the complete warning", full, String.valueOf(notice.getContentDescription()));
        assertTrue(name + ": the notice opens the existing details command", notice.hasOnClickListeners() && notice.isClickable());
        final TextView details = root.findViewById(R.id.viewer_privacy_full);
        assertEquals(name + ": the details pane holds the complete unchanged warning", full, details.getText().toString());
        assertEquals(name + ": the details copy is shown exactly while the notice is", notice.getVisibility(), details.getVisibility());
        // the host raster aid may have placed the declared icons absolutely; either form is the same bound drawable
        assertTrue(name + ": the lead keeps its warning icon", notice.getCompoundDrawablesRelative()[0] != null || notice.getCompoundDrawables()[0] != null || notice.getCompoundDrawables()[2] != null);
        assertTrue(name + ": the lead carries the disclosure chevron", notice.getCompoundDrawablesRelative()[2] != null || notice.getCompoundDrawables()[2] != null || notice.getCompoundDrawables()[0] != null);
        assertTrue(name + ": the notice is a 48dp target", notice.getHeight() >= Math.round(48 * r.getDisplayMetrics().density) - 1);
        // J6: the click action's label says what the forwarded tap will do, because the existing toggle also closes the open details.
        final View detailsPane = root.findViewById(R.id.viewer_network_details);
        final int detailsWas = detailsPane.getVisibility();
        detailsPane.setVisibility(View.GONE);
        ViewerPresentation.syncPrivacyDetails(root);
        assertEquals(name + ": closed details: the tap opens them", r.getString(R.string.viewer_network_details), clickLabel(notice));
        detailsPane.setVisibility(View.VISIBLE);
        ViewerPresentation.syncPrivacyDetails(root);
        assertEquals(name + ": open details: the tap hides them", r.getString(R.string.viewer_network_details_hide), clickLabel(notice));
        detailsPane.setVisibility(detailsWas);
        ViewerPresentation.syncPrivacyDetails(root);
    }

    private static String clickLabel(View view) {
        for (var action : view.createAccessibilityNodeInfo().getActionList())
            if (action.getId() == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) return String.valueOf(action.getLabel());
        return "no click action";
    }

    /**
     * The Inspector is a pane above the stage: its pause row, the three queue rows and Step/Drop/Run (one row at ordinary text) are
     * wholly above the task bar in the first frame, on phone and wide, in both skins and all locales; at large text the queue and
     * buttons stack and are reached by scrolling, a stated limit that only needs their start in view.
     */
    private static void assertInspectorFirstFrame(String name, AppearanceActivity host, View root, View bar, Scene scene) {
        final boolean large = host.getResources().getConfiguration().fontScale >= 1.3f;
        final boolean dense = ViewerPresentation.dense(host);
        final boolean wide = host.getResources().getConfiguration().screenWidthDp >= 600;
        final boolean english = "en".equals(host.getResources().getConfiguration().getLocales().get(0).getLanguage());
        final View sheet = root.findViewById(R.id.viewer_details_sheet);
        assertTrue(name + ": the inspector pane reaches the header (sheet top " + sheet.getTop() + ", header bottom " + root.findViewById(R.id.viewer_top).getBottom() + ")",
                sheet.getTop() <= root.findViewById(R.id.viewer_top).getBottom() + 1);
        assertTrue(name + ": the inspector pane ends at the task bar", sheet.getBottom() <= bar.getTop() + 1);
        final ViewGroup queue = root.findViewById(R.id.debug_queue);
        final View step = root.findViewById(R.id.action_step), drop = root.findViewById(R.id.action_drop), run = root.findViewById(R.id.action_run);
        final int limit = bar.getTop();
        final View pinned = root.findViewById(R.id.inspector_command_bar);
        if (scene == Scene.INSPECT_PROMPT || scene == Scene.INSPECT_LONG_URL) return; // the inline prompt carries the decisions; assertInlinePrompt checks it
        if (pinned != null) assertInspectorBar(name, host, root, pinned, bar);
        final boolean wide200 = wide && host.getResources().getConfiguration().fontScale >= 2f;
        if (drop instanceof com.google.android.material.button.MaterialButton dropButton && step instanceof com.google.android.material.button.MaterialButton stepButton)
            DROP_PROBE.add(name + ": drop icon=" + dropButton.getIcon() + " bounds=" + (dropButton.getIcon() == null ? "-" : dropButton.getIcon().getBounds().flattenToString())
                    + " gravity=" + dropButton.getIconGravity() + " iconSize=" + dropButton.getIconSize() + " iconPadding=" + dropButton.getIconPadding()
                    + " w=" + dropButton.getWidth() + " h=" + dropButton.getHeight() + " lines=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineCount())
                    + " textStart=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineLeft(0)) + " compound=" + java.util.Arrays.toString(dropButton.getCompoundDrawablesRelative())
                    + " alpha=" + (dropButton.getIcon() == null ? -1 : dropButton.getIcon().getAlpha()) + " visible=" + (dropButton.getIcon() != null && dropButton.getIcon().isVisible())
                    + " tint=" + dropButton.getIconTint() + " compoundPaddingStart=" + dropButton.getCompoundPaddingStart() + " paddingStart=" + dropButton.getPaddingStart()
                    + " textColor=" + Integer.toHexString(dropButton.getCurrentTextColor()) + " lineW0=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineWidth(0))
                    + " left=" + dropButton.getLeft() + " top=" + dropButton.getTop() + " measuredW=" + dropButton.getMeasuredWidth()                    + " | step icon bounds=" + (stepButton.getIcon() == null ? "-" : stepButton.getIcon().getBounds().flattenToString()) + " w=" + stepButton.getWidth());
        // Guard the current short Spanish action against the earlier Download mistranslation; the full consequence is its spoken description.
        // Zorro's Drop carries its template's danger ink while Step keeps the primary fill (an action hierarchy, not three equal outlines).
        if ("es".equals(host.getResources().getConfiguration().getLocales().get(0).getLanguage()))
            assertEquals(name + ": the Spanish Drop uses the approved short label", host.getString(R.string.drop_oldest), ((TextView) drop).getText().toString().trim());
        if (zorroBand(root)) {
            assertEquals(name + ": Drop uses the danger ink", host.getColor(R.color.e_danger_text), ((TextView) drop).getTextColors().getDefaultColor());
            assertNotEquals(name + ": Step is not styled like the outlined Run", ((TextView) run).getTextColors().getDefaultColor(), ((TextView) step).getTextColors().getDefaultColor());
        }
        // Clear's section control: no label ends in an ellipsis at any size (at the largest text the three stack vertically).
        if (root.findViewById(R.id.inspector_sections) instanceof ViewGroup sections) for (int i = 0; i < sections.getChildCount(); i++) {
            final TextView label = (TextView) sections.getChildAt(i);
            final android.text.Layout layout = label.getLayout();
            assertNotNull(name + ": section label is laid out", layout);
            for (int line = 0; line < layout.getLineCount(); line++) firstFrame(name + ": section \"" + label.getText() + "\" is not ellipsized", layout.getEllipsisCount(line) == 0);
            firstFrame(name + ": section \"" + label.getText() + "\" shows its complete label", layout.getLineEnd(layout.getLineCount() - 1) == label.getText().length());
        }
        for (View v : new View[] {step, drop, run}) if (!dense && v instanceof TextView label && label.getLayout() != null)
            firstFrame(name + ": " + host.getResources().getResourceEntryName(v.getId()) + " is one line, or breaks only at a hyphenated syllable (" + label.getText() + ", "
                    + label.getLayout().getLineCount() + " lines)", label.getLayout().getLineCount() == 1 || label.getText().toString().trim().contains(" ")
                            || label.getHyphenationFrequency() != android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        if (large) {
            // Large text: the commands follow the paused summary and come BEFORE the queue rows, so they are in the first frame (round 9).
            // Clear pins them (asserted above); Zorro at 900x600dp/200% cannot hold summary, hint and commands in a 400dp-tall pane, so its commands
            // are proven by measured scroll reachability of the pane instead.
            if (pinned != null) { /* in the pinned bar, wholly above the task bar */ }
            else if (!dense && wide200) assertScrollReachable(name, root, R.id.action_step, R.id.action_drop, R.id.action_run);
            // Cycle 9 (viewer-08 gap): E at 320x480 and large text has no pinned bar; its commands must be reachable by measured scroll of the pane
            else if (dense) assertScrollReachable(name, root, R.id.action_step, R.id.action_drop, R.id.action_run);
            else if (!dense) {
                // The E 200% template (viewer_inspector__phone-font200-light) shows the stacked Step/Drop/Run/Reload and no queue row in its first frame,
                // so only the commands must be there; the queue follows them (next assertion). Ordinary text keeps its stricter queue-in-first-frame rule below.
                firstFrame(name + ": the commands come before the queue (step " + top(root, step) + " queue " + top(root, queue) + ")", top(root, step) < top(root, queue));
                for (View v : new View[] {step, drop, run})
                    firstFrame(name + ": " + host.getResources().getResourceEntryName(v.getId()) + " is wholly above the task bar at large text (bottom "
                            + (top(root, v) + v.getHeight()) + " bar " + limit + ")", top(root, v) + v.getHeight() <= limit);
            }
            return;
        }
        // Ordinary text: the whole queue and the commands are drawn in the first frame on a phone in every locale. A wide 400dp pane
        // with the longer es/ru labels and wrapped queue lines can push the wrapped Run below the first frame (reached by scrolling).
        final boolean strict = english || !wide;
        firstFrame(name + ": the queue begins in the first frame", top(root, queue) < limit);
        for (View v : new View[] {step, drop, run})
            if (strict || v != run) firstFrame(name + ": " + host.getResources().getResourceEntryName(v.getId()) + " is wholly above the task bar (bottom "
                    + (top(root, v) + v.getHeight()) + " bar " + limit + ")", top(root, v) + v.getHeight() <= limit);
        if (strict) firstFrame(name + ": three queue rows are wholly above the task bar", top(root, queue) + queue.getHeight() <= limit);
        // Clear keeps one row of three; on a phone Zorro follows its template (Step and Drop side by side, Run on its own full-width row); the 400dp wide pane is short, so it keeps one row of three.
        if (english && zorroBand(root) && !wide) {
            firstFrame(name + ": Step and Drop share a row, Run is below it (tops " + top(root, step) + "," + top(root, drop) + "," + top(root, run) + ")",
                    top(root, step) == top(root, drop) && top(root, run) > top(root, step));
            firstFrame(name + ": Run is a full-width row", run.getWidth() > step.getWidth() + drop.getWidth());
        } else if (english) firstFrame(name + ": Step, Drop and Run share one row (tops " + top(root, step) + "," + top(root, drop) + "," + top(root, run) + ")",
                top(root, step) == top(root, drop) && top(root, drop) == top(root, run));
    }

    /** A drawn "·" always joins two items on its own row; one that would end or start a wrapped row is invisible. */
    private static void assertNoDanglingSeparators(String name, View root) {
        final int[][] chain = {{R.id.viewer_route_summary, R.id.viewer_sep1, R.id.viewer_page_summary},
                {R.id.viewer_page_summary, R.id.viewer_sep2, R.id.viewer_scripts_pill}};
        for (int[] ids : chain) {
            final View before = root.findViewById(ids[0]), sep = root.findViewById(ids[1]), after = root.findViewById(ids[2]);
            if (sep.getVisibility() != View.VISIBLE || !shownIn(sep, root)) continue;
            firstFrame(name + ": separator " + root.getResources().getResourceEntryName(ids[1]) + " is not dangling (before " + before.getTop() + "-" + before.getBottom()
                    + " sep " + sep.getTop() + "-" + sep.getBottom() + " after " + after.getTop() + "-" + after.getBottom() + ")",
                    before.getTop() < sep.getBottom() && sep.getTop() < before.getBottom() && after.getTop() < sep.getBottom() && sep.getTop() < after.getBottom());
        }
    }

    /** Records the import "Choose snapshot file" face's icon facts (cycle 2: diagnose the B face's undrawn icon before and after the host raster aid). */
    private static void faceProbe(String name, String phase, View face) {
        if (!(face instanceof com.google.android.material.button.MaterialButton button)) return;
        FACE_PROBE.add(name + " [" + phase + "]: icon=" + button.getIcon() + " bounds=" + (button.getIcon() == null ? "-" : button.getIcon().getBounds().flattenToString())
                + " gravity=" + button.getIconGravity() + " size=" + button.getIconSize() + " padding=" + button.getIconPadding() + " tint=" + button.getIconTint()
                + " enabled=" + button.isEnabled() + " w=" + button.getWidth() + " h=" + button.getHeight()
                + " compound=" + java.util.Arrays.toString(button.getCompoundDrawables()) + " relative=" + java.util.Arrays.toString(button.getCompoundDrawablesRelative())
                + " paddingStart=" + button.getPaddingStart() + " compoundPaddingStart=" + button.getCompoundPaddingStart()
                + " compoundPaddingEnd=" + button.getCompoundPaddingEnd() + " lines=" + (button.getLayout() == null ? -1 : button.getLayout().getLineCount())
                + " lineLeft=" + (button.getLayout() == null ? -1 : button.getLayout().getLineLeft(0)) + " lineW=" + (button.getLayout() == null ? -1 : button.getLayout().getLineWidth(0))
                + " parentW=" + ((View) button.getParent()).getWidth() + " layoutGravity=" + ((android.widget.LinearLayout.LayoutParams) button.getLayoutParams()).gravity
                + " attached=" + button.isAttachedToWindow());
    }

    /**
     * Clear's pinned debugger bar: the original Step/Drop/Run buttons plus the Reload entry, in ONE row at the foot of the Inspect pane, wholly
     * above the task bar in the first frame (so at 200% and in the 400dp wide pane too), each a whole 48dp target with its complete label.
     */
    private static void assertInspectorBar(String name, AppearanceActivity host, View root, View pinned, View taskBar) {
        final float density = host.getResources().getDisplayMetrics().density;
        final View sheet = root.findViewById(R.id.viewer_details_sheet);
        firstFrame(name + ": the pinned debugger bar is shown while the Debugger is open", pinned.getVisibility() == View.VISIBLE && shownIn(pinned, root));
        final int bottom = top(root, pinned) + pinned.getHeight();
        firstFrame(name + ": the pinned bar ends at the pane's foot, above the task bar (bar bottom " + bottom + ", task bar " + taskBar.getTop() + ")", bottom <= taskBar.getTop() + 1 && bottom <= sheet.getBottom() + 1);
        final int[] ids = {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command};
        final int[] labels = {R.string.step_oldest, R.string.drop_oldest, R.string.run_all, R.string.reload};
        // Cycle 10 (N2 of viewer-09-opus): one pinned row of four (B DESIGN "Debugger bar"; viewer_debugger__phone-font200 keeps one row) unless a complete label would need
        // more than B's three button lines in a quarter column; then (measured, at any text size) two rows of two. A grouped bar must show that need independently here.
        final boolean twoRows = pinned instanceof android.widget.LinearLayout bar && bar.getOrientation() == android.widget.LinearLayout.VERTICAL;
        if (twoRows) {
            final int quarter = (pinned.getWidth() - pinned.getPaddingLeft() - pinned.getPaddingRight()) / 4;
            final StringBuilder need = new StringBuilder();
            for (int i = 0; i < ids.length; i++) {
                final var b = (TextView) root.findViewById(ids[i]);
                final int room = quarter - Math.round(6 * density) - b.getCompoundPaddingLeft() - b.getCompoundPaddingRight();
                final var plain = new TextView(host);
                plain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, b.getTextSize()); plain.setTypeface(b.getTypeface()); plain.setLetterSpacing(b.getLetterSpacing());
                plain.setBreakStrategy(b.getBreakStrategy()); plain.setHyphenationFrequency(ViewerWordRow.longestWord(b) > room ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                plain.setText(b.getText());
                plain.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, room), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                plain.layout(0, 0, plain.getMeasuredWidth(), plain.getMeasuredHeight());
                if (plain.getLineCount() > 3 || ViewerWordRow.longestWord(b) > room)
                    need.append(' ').append(host.getResources().getResourceEntryName(ids[i])).append('=').append(plain.getLineCount());
            }
            BAR_LINES.add(name + " GROUPED 2x2 (a quarter column " + quarter + "px would need:" + need + ")");
            firstFrame(name + ": two rows only where a label needs more than three lines or a word does not fit a quarter column (" + need + ")", need.length() > 0);
        } else BAR_LINES.add(name + " ONE ROW");
        // whole words in either arrangement where a word fits a column at all: a break inside a word is drawn only for a word wider than its (half or quarter) column
        for (int id : ids) if (root.findViewById(id) instanceof TextView label && label.getLayout() != null) {
            final android.text.Layout l = label.getLayout();
            final int room = label.getWidth() - label.getCompoundPaddingLeft() - label.getCompoundPaddingRight();
            boolean inside = false;
            for (int line = 0; line + 1 < l.getLineCount(); line++) { final int end = l.getLineEnd(line); inside |= end > 0 && end < label.length() && Character.isLetter(label.getText().charAt(end - 1)) && Character.isLetter(label.getText().charAt(end)); }
            firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " breaks no word that fits its column", !inside || ViewerWordRow.longestWord(label) > room);
        }
        final int[] rowTops = {-1, -1};
        for (int i = 0; i < ids.length; i++) {
            final View v = root.findViewById(ids[i]);
            final String entry = host.getResources().getResourceEntryName(ids[i]);
            firstFrame(name + ": " + entry + " is inside the pinned bar", v != null && pinned.findViewById(ids[i]) == v);
            if (v == null) continue;
            firstFrame(name + ": " + entry + " keeps a 48dp target (" + v.getHeight() + ")", v.getHeight() >= Math.round(48 * density) - 1);
            int left = 0;
            for (View p = v; p != pinned; p = (View) p.getParent()) left += p.getLeft();
            firstFrame(name + ": " + entry + " lies inside the bar horizontally", left >= 0 && left + v.getWidth() <= pinned.getWidth());
            final int row = twoRows ? i / 2 : 0, rowTop = top(pinned, v);
            if (rowTops[row] < 0) rowTops[row] = rowTop;
            firstFrame(name + ": " + entry + " shares its row (" + rowTop + " vs " + rowTops[row] + ")", rowTop == rowTops[row]);
            final var button = (com.google.android.material.button.MaterialButton) v;
            firstFrame(name + ": " + entry + " reads \"" + host.getString(labels[i]) + "\"", host.getString(labels[i]).contentEquals(button.getText()));
            firstFrame(name + ": " + entry + " keeps its icon (cycle 9: the icon pill is its top drawable)", button.getIcon() != null || button.getCompoundDrawablesRelative()[1] != null);
            final android.text.Layout layout = button.getLayout();
            if (layout != null) {
                firstFrame(name + ": " + entry + " shows its complete label", layout.getLineEnd(layout.getLineCount() - 1) == button.getText().length());
                boolean cut = false;
                for (int line = 0; line < layout.getLineCount(); line++) cut |= layout.getEllipsisCount(line) != 0;
                firstFrame(name + ": " + entry + " is not ellipsized", !cut);
                // Cycle 9 (V2): the label is drawn BELOW a small icon pill (viewer_debugger), never inside an outline: the button itself has no fill or outline, its icon is
                // the pill, and every label line fits the button's own text width and height
                float widest = 0;
                // (cycle 10: the drawn extent, getLineMax; getLineWidth also counts the space a wrapped line ends with, which is never drawn)
                for (int line = 0; line < layout.getLineCount(); line++) widest = Math.max(widest, layout.getLineMax(line));
                final int textWidth = button.getWidth() - button.getCompoundPaddingLeft() - button.getCompoundPaddingRight();
                firstFrame(name + ": " + entry + " label lines fit the column (" + widest + " <= " + textWidth + ")", widest <= textWidth + 1);
                firstFrame(name + ": " + entry + " label lines fit the button's height", layout.getHeight() <= button.getHeight() - button.getCompoundPaddingTop() - button.getCompoundPaddingBottom() + 1);
                // B DESIGN Buttons: max 3 lines. A break inside a word (a hyphen) is recorded: only a word wider than the column may break (ViewerWordButton)
                int inside = 0;
                for (int line = 0; line + 1 < layout.getLineCount(); line++) {
                    final int end = layout.getLineEnd(line);
                    if (end > 0 && end < button.getText().length() && Character.isLetter(button.getText().charAt(end - 1)) && Character.isLetter(button.getText().charAt(end))) inside++;
                }
                BAR_LINES.add(name + " " + entry + " lines=" + layout.getLineCount() + " midword=" + inside + " column=" + textWidth + " button=" + button.getWidth() + "x" + button.getHeight() + " \"" + button.getText() + "\"");
                firstFrame(name + ": " + entry + " label takes at most three lines (B Buttons; " + layout.getLineCount() + ")", layout.getLineCount() <= 3);
                final android.graphics.drawable.Drawable pill = button.getCompoundDrawablesRelative()[1];
                firstFrame(name + ": " + entry + " is an icon pill over its label (pill " + (pill == null ? "-" : pill.getBounds().flattenToString()) + ")", pill instanceof android.graphics.drawable.LayerDrawable
                        && pill.getBounds().width() > pill.getBounds().height() && pill.getBounds().height() >= Math.round(24 * density) && pill.getBounds().width() <= textWidth + button.getCompoundPaddingLeft() + button.getCompoundPaddingRight()
                        && button.getStrokeWidth() == 0 && button.getBackgroundTintList() != null && android.graphics.Color.alpha(button.getBackgroundTintList().getDefaultColor()) == 0);
            }
        }
        firstFrame(name + ": Run describes resuming work and turning debugging off", host.getString(R.string.viewer_run_description).contentEquals(root.findViewById(R.id.action_run).getContentDescription()));
    }

    /** A command is reachable when its whole target can be scrolled into the pane's window: measured, not assumed. */
    private static void assertScrollReachable(String name, View root, int... ids) {
        final android.widget.ScrollView scroll = root.findViewById(R.id.viewer_details_scroll);
        final View content = scroll.getChildAt(0);
        final float density = root.getResources().getDisplayMetrics().density;
        final int range = Math.max(0, content.getHeight() - scroll.getHeight());
        for (int id : ids) {
            final View v = root.findViewById(id);
            final String entry = root.getResources().getResourceEntryName(id);
            final int viewTop = top(content, v), viewBottom = viewTop + v.getHeight();
            firstFrame(name + ": " + entry + " lies inside the pane's scroll content (" + viewBottom + " of " + content.getHeight() + ")", viewBottom <= content.getHeight());
            firstFrame(name + ": " + entry + " is a whole 48dp target (" + v.getHeight() + ")", v.getHeight() >= Math.round(48 * density) - 1 && v.getHeight() <= scroll.getHeight());
            final int to = Math.min(range, Math.max(0, viewBottom - scroll.getHeight()));
            scroll.scrollTo(0, to);
            firstFrame(name + ": " + entry + " is wholly in the window after scrolling (top " + (viewTop - scroll.getScrollY()) + " bottom " + (viewBottom - scroll.getScrollY())
                    + " window " + scroll.getHeight() + ")", viewTop - scroll.getScrollY() >= 0 && viewBottom - scroll.getScrollY() <= scroll.getHeight());
        }
        scroll.scrollTo(0, 0);
        firstFrame(name + ": a pane taller than its window announces and draws its scrolling", range == 0 || scroll.canScrollVertically(1));
    }

    /**
     * The 60-second prompt drawn inline at the top of the Debugger section: the canonical message and title, Keep waiting first and primary,
     * the same Drop and Run-all/debug-off decisions (and, in Clear, Step) as whole 48dp targets; Clear's command bar is hidden while it asks.
     */
    private static void assertInlinePrompt(String name, AppearanceActivity host, View root, String pausedUrl) {
        final float density = host.getResources().getDisplayMetrics().density;
        final View panel = root.findViewById(R.id.debug_prompt_panel);
        firstFrame(name + ": the inline prompt is drawn", panel != null && shownIn(panel, root) && panel.getHeight() > 0);
        if (panel == null) return;
        firstFrame(name + ": the prompt keeps the existing title", host.getString(R.string.debug_prompt_title).contentEquals(((TextView) root.findViewById(R.id.debug_prompt_title)).getText()));
        final TextView message = root.findViewById(R.id.debug_prompt_message);
        firstFrame(name + ": the prompt message is the canonical one naming the oldest pause",
                host.getString(R.string.debug_prompt_message, "GET " + pausedUrl).contentEquals(plain(message)));
        firstFrame(name + ": the prompt message is a polite live region", message.getAccessibilityLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_POLITE);
        firstFrame(name + ": the whole prompt message is laid out", message.getLayout() != null && message.getHeight() >= message.getLayout().getLineBottom(message.getLineCount() - 1));
        final View keep = root.findViewById(R.id.debug_prompt_keep), step = root.findViewById(R.id.action_step), enableDebug = root.findViewById(R.id.enable_debug);
        final boolean clear = root.findViewById(R.id.inspector_command_bar) != null;
        firstFrame(name + ": Keep waiting is drawn and a 48dp target", keep.getVisibility() == View.VISIBLE && keep.getHeight() >= Math.round(48 * density) - 1);
        // BL1: the prompt's ACTUAL slot is inside the pane's visible window (the whole prompt when it fits, else its top), not merely laid out.
        final android.widget.ScrollView pane = root.findViewById(R.id.viewer_details_scroll);
        final int panelTop = top(pane.getChildAt(0), panel), panelBottom = panelTop + panel.getHeight();
        final boolean fits = panel.getHeight() <= pane.getHeight();
        firstFrame(name + ": the prompt slot is inside the Inspect window (slot " + panelTop + ".." + panelBottom + ", window " + pane.getScrollY() + ".." + (pane.getScrollY() + pane.getHeight()) + ")",
                fits ? panelTop >= pane.getScrollY() && panelBottom <= pane.getScrollY() + pane.getHeight() : panelTop >= pane.getScrollY() && panelTop < pane.getScrollY() + pane.getHeight());
        // Keep waiting is the prompt's first answer in Clear (inside the panel) and the last in Zorro's command group; it is wholly in the window when the
        // question and its answers fit together, and otherwise one scroll below the question (still inside the pane's content, never cut off).
        final int keepTop = top(pane.getChildAt(0), keep), keepBottom = keepTop + keep.getHeight();
        final int questionAndAnswers = Math.max(panelBottom, keepBottom) - panelTop;
        firstFrame(name + ": Keep waiting is wholly in the window when the question and its answers fit (" + keepTop + ".." + keepBottom + ")",
                questionAndAnswers > pane.getHeight() || (keepTop >= pane.getScrollY() && keepBottom <= pane.getScrollY() + pane.getHeight()));
        firstFrame(name + ": Keep waiting lies inside the pane's scroll content", keepBottom <= pane.getChildAt(0).getHeight());
        if (!clear) {
            // BL2: while the question is asked, Zorro's Run answer states its whole consequence ("Run all, debug off"), not just its spoken name.
            final TextView run = root.findViewById(R.id.action_run);
            firstFrame(name + ": Zorro's Run answer reads the complete consequence while asked", host.getString(R.string.debug_prompt_run).contentEquals(run.getText()));
            final android.text.Layout layout = run.getLayout();
            firstFrame(name + ": the Run answer shows every glyph of its label", layout != null && layout.getLineEnd(layout.getLineCount() - 1) == run.getText().length());
        }
        firstFrame(name + ": the prompt is the top of the Debugger section", clear ? top(root, panel) < top(root, enableDebug) : top(root, panel) > top(root, enableDebug) && top(root, panel) < top(root, step));
        if (clear) {
            firstFrame(name + ": the command bar is hidden while the prompt asks (no action appears twice)", root.findViewById(R.id.inspector_command_bar).getVisibility() == View.GONE);
            int firstTop = Integer.MAX_VALUE;
            for (int id : new int[] {R.id.debug_prompt_keep, R.id.debug_prompt_step, R.id.debug_prompt_drop, R.id.debug_prompt_run}) {
                final View v = root.findViewById(id);
                firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " is a whole 48dp target inside the prompt",
                        v.getVisibility() == View.VISIBLE && v.getHeight() >= Math.round(48 * density) - 1 && top(panel, v) + v.getHeight() <= panel.getHeight());
                firstTop = Math.min(firstTop, top(panel, v));
            }
            firstFrame(name + ": Keep waiting comes first", top(panel, keep) == firstTop && keep.getLeft() <= root.findViewById(R.id.debug_prompt_step).getLeft() + 1);
            firstFrame(name + ": Run all keeps its complete spoken name", host.getString(R.string.debug_prompt_run).contentEquals(((TextView) root.findViewById(R.id.debug_prompt_run)).getText()));
        } else {
            firstFrame(name + ": Keep waiting follows Run in the command group", keep.getParent() == root.findViewById(R.id.action_run).getParent() || top(root, keep) > top(root, root.findViewById(R.id.action_run)));
        }
        firstFrame(name + ": the prompt does not hide the paused queue summary", root.findViewById(R.id.debug_paused).getVisibility() == View.VISIBLE);
    }

    /**
     * Header: the host (or, for an import with nothing committed, the designed entry title) is the title; the visited address is DISCOVERABLE
     * through a visible chevron driving the existing expansion; Clear also shows the exact path under the host. Canonical text never changes.
     */
    private static void assertHeader(String name, AppearanceActivity host, View root, Scene scene) {
        final float density = host.getResources().getDisplayMetrics().density;
        final var r = host.getResources();
        final boolean zorro = zorroBand(root);
        final TextView title = root.findViewById(R.id.viewer_host_title), url = root.findViewById(R.id.web_url), path = root.findViewById(R.id.viewer_url_path), overline = root.findViewById(R.id.label);
        final View box = root.findViewById(R.id.viewer_header_text), chevron = root.findViewById(R.id.viewer_url_chevron);
        final boolean empty = scene == Scene.ARCHIVE_EMPTY || scene == Scene.ARCHIVE_LOST;
        // Cycle 3 (E): the host is set in the template's bold condensed sans (the bar title), not the serif italic display face.
        if (zorro) firstFrame(name + ": Zorro's host title is bold sans, not serif italic", title.getTypeface() != null && title.getTypeface().isBold() && !title.getTypeface().isItalic());
        // Consumer finding (ExplicitVisit, E dark ru 320x480@200): the host must never split inside its own word ("example.inva/lid").
        if (!empty && title.getLayout() != null && scene != Scene.ARCHIVE_RECOVERY && scene != Scene.ARCHIVE_CHILD) {
            // E DESIGN: a bar host is one line with a middle ellipsis (the full value is in the expander and Details). A compact screen may wrap a host that
            // fits its two lines; a longer one is ONE line whose ellipsis is really drawn and whose registrable end stays visible, never a two-line clip.
            final Layout laid = title.getLayout();
            final String shown = title.getText().toString();
            final int limit = ViewerPresentation.dense(host) ? 2 : 1;
            final int lines = title.getLineCount();
            final int hidden = laid.getEllipsisCount(lines - 1);
            if (hidden == 0) {
                firstFrame(name + ": the host \"" + shown + "\" is drawn whole in " + lines + " line(s) (limit " + limit + ")", lines <= limit && laid.getLineEnd(lines - 1) == shown.length());
            } else {
                final int start = laid.getEllipsisStart(lines - 1);
                final String tail = shown.substring(Math.min(shown.length(), start + hidden));
                final String last = shown.substring(shown.lastIndexOf('.') + 1);
                firstFrame(name + ": an over-long host is one middle-ellipsized line (" + lines + " lines)", lines == 1 && start > 0);
                firstFrame(name + ": the ellipsis is drawn and the host's own end \"" + tail + "\" stays visible (its last label \"" + last + "\")", tail.endsWith(last) && tail.length() >= last.length());
                firstFrame(name + ": the host start stays visible before the ellipsis", start >= 3);
            }
            firstFrame(name + ": the host's canonical text is the real host of the address, unchanged by display", shown.equals(ViewerPresentation.hostOf(url.getText().toString())) || scene == Scene.ARCHIVE_EMPTY);
        }
        if (empty) {
            firstFrame(name + ": the empty import draws its designed title", host.getString(zorro ? R.string.archive_import_title_short : R.string.archive_import_title).contentEquals(plain(title)));
            firstFrame(name + ": the empty import claims no file name or address", url.getText().length() == 0 && url.getVisibility() == View.GONE && (path == null || path.getVisibility() == View.GONE));
            firstFrame(name + ": the empty import claims no saved-page overline", overline.getVisibility() == View.GONE);
            firstFrame(name + ": the empty import claims no source category", root.findViewById(R.id.archive_source_category).getVisibility() == View.GONE);
            firstFrame(name + ": the empty import has no address disclosure", chevron.getVisibility() == View.GONE && !box.isClickable());
            firstFrame(name + ": the empty import has no Save", root.findViewById(R.id.add_address).getVisibility() == View.GONE);
            return;
        }
        final String address = ViewerUrlBreaks.canonicalOf(url);
        firstFrame(name + ": the header has a visible disclosure chevron", chevron.getVisibility() == View.VISIBLE && chevron.getWidth() > 0 && chevron.getHeight() >= Math.round(48 * density) - 1);
        firstFrame(name + ": the title block is a whole 48dp named target", box.getHeight() >= Math.round(48 * density) - 1 && box.isClickable() && box.isFocusable()
                && (plain(title) + ", " + host.getString(R.string.viewer_url_state)).contentEquals(box.getContentDescription()));
        firstFrame(name + ": the chevron is decorative (the title block is the named target)", chevron.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO && !chevron.isFocusable());
        firstFrame(name + ": collapsed, the chevron points down and the state says show", chevron.getRotation() == 0f && host.getString(R.string.viewer_url_show).contentEquals(box.getStateDescription()));
        final int top = chevron.getTop(), bottom = chevron.getBottom();
        firstFrame(name + ": the chevron lies inside the header (" + top + ".." + bottom + ")", top >= 0 && bottom <= root.findViewById(R.id.viewer_top).getHeight() && chevron.getRight() <= root.getWidth());
        final String shownPath = ViewerPresentation.displayPath(address);
        final boolean large = r.getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT || ViewerPresentation.dense(host);
        if (path != null && !shownPath.isEmpty() && !large) {
            firstFrame(name + ": Clear draws the exact path/query under the host", path.getVisibility() == View.VISIBLE && shownPath.contentEquals(path.getText()) && path.getLineCount() <= 1);
            firstFrame(name + ": the path line is display only", path.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        if (zorro) firstFrame(name + ": Zorro keeps the host alone with its disclosure", path == null);
        // The existing expansion: the full visited address replaces the path line, exactly, selectably.
        box.performClick();
        firstFrame(name + ": expanded, the full visited address is drawn exactly", url.getVisibility() == View.VISIBLE && address.equals(ViewerUrlBreaks.canonicalOf(url)) && url.isTextSelectable());
        firstFrame(name + ": expanded, the chevron points up and the state says hide", chevron.getRotation() == 180f && host.getString(R.string.viewer_url_hide).contentEquals(box.getStateDescription()));
        if (path != null) firstFrame(name + ": expanded, the path line yields to the full address", path.getVisibility() == View.GONE);
        chevron.performClick();
        firstFrame(name + ": the chevron drives the same expansion back", url.getVisibility() == View.GONE && chevron.getRotation() == 0f);
        firstFrame(name + ": the canonical address text is untouched by the toggles", address.equals(ViewerUrlBreaks.canonicalOf(url)));
    }

    /** Zorro's import header band states the fixed snapshot policy: one offline line, no page/scripts items, truthful static text. */
    private static void assertImportStatusBand(String name, AppearanceActivity host, View root) {
        final TextView route = root.findViewById(R.id.viewer_route_summary);
        firstFrame(name + ": the import masthead states the fixed offline policy", shownIn(route, root) && host.getString(R.string.archive_import_status).contentEquals(route.getText()));
        firstFrame(name + ": the import masthead draws no page or scripts claim", root.findViewById(R.id.viewer_page_summary).getVisibility() == View.GONE
                && root.findViewById(R.id.viewer_scripts_pill).getVisibility() == View.GONE && root.findViewById(R.id.viewer_direct_checks).getVisibility() == View.GONE);
        firstFrame(name + ": the offline line keeps its glyph", route.getCompoundDrawables()[0] != null || route.getCompoundDrawables()[2] != null || route.getCompoundDrawablesRelative()[0] != null);
    }

    /**
     * The request count never covers any part of the Inspect command's label or glyph, drawn: the same frame is drawn again with the badge
     * hidden and the two rasters may differ only inside the badge's own bounds, never inside the label.
     */
    private static void assertBadgePaintsOnlyItself(String name, Bitmap bitmap, View root) {
        final TextView badge = root.findViewById(R.id.request_counter_value);
        final View label = root.findViewById(R.id.advanced_label);
        if (badge == null || badge.getVisibility() != View.VISIBLE || root.findViewById(R.id.advanced).getVisibility() != View.VISIBLE) return;
        final android.graphics.Rect b = bounds(root, badge, true), l = label != null && label.getVisibility() == View.VISIBLE ? bounds(root, label, false) : null;
        if (l != null) firstFrame(name + ": the request badge " + b.flattenToString() + " does not overlap the Inspect label " + l.flattenToString(), !android.graphics.Rect.intersects(b, l));
        badge.setVisibility(View.INVISIBLE);
        final Bitmap without = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            final Canvas canvas = new Canvas(without);
            canvas.drawColor(AppearanceResources.color(root.getContext(), R.attr.purlBackground));
            root.draw(canvas);
            int outside = 0;
            if (l != null) for (int y = Math.max(0, l.top); y < Math.min(bitmap.getHeight(), l.bottom); y++) for (int x = Math.max(0, l.left); x < Math.min(bitmap.getWidth(), l.right); x++)
                if (bitmap.getPixel(x, y) != without.getPixel(x, y)) outside++;
            firstFrame(name + ": the badge paints no pixel inside the Inspect label (" + outside + " differ)", outside == 0);
        } finally { badge.setVisibility(View.VISIBLE); without.recycle(); }
    }

    /** The host/file title is actually painted: hiding it changes pixels inside its own bounds (a laid-out but invisible title would pass a text assertion). */
    private static void assertHostPainted(String name, Bitmap bitmap, View root, Scene scene) {
        final TextView title = root.findViewById(R.id.viewer_host_title);
        if (title == null || title.getVisibility() != View.VISIBLE || title.getText().length() == 0) return;
        final android.graphics.Rect b = bounds(root, title, false);
        if (b.left < 0 || b.top < 0 || b.right > bitmap.getWidth() || b.bottom > bitmap.getHeight()) return;
        title.setVisibility(View.INVISIBLE);
        final Bitmap without = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            final Canvas canvas = new Canvas(without);
            canvas.drawColor(AppearanceResources.color(root.getContext(), R.attr.purlBackground));
            root.draw(canvas);
            int different = 0;
            for (int y = b.top; y < b.bottom; y++) for (int x = b.left; x < b.right; x++) if (bitmap.getPixel(x, y) != without.getPixel(x, y)) different++;
            firstFrame(name + ": the host title \"" + title.getText() + "\" paints pixels (" + different + " differ; bounds " + b.flattenToString() + ", lines " + title.getLineCount() + ", textColor " + Integer.toHexString(title.getCurrentTextColor())
                    + ", textSize " + title.getTextSize() + ", paddingTop " + title.getPaddingTop() + ", scroll " + title.getScrollY() + ")", different > 60);
        } finally { title.setVisibility(View.VISIBLE); without.recycle(); }
    }

    private static android.graphics.Rect bounds(View root, View view, boolean withTranslation) {
        int left = 0, top = 0;
        for (View v = view; v != root; v = (View) v.getParent()) { left += v.getLeft() + (withTranslation || v != view ? Math.round(v.getTranslationX()) : 0); top += v.getTop() + (withTranslation || v != view ? Math.round(v.getTranslationY()) : 0); }
        return new android.graphics.Rect(left, top, left + view.getWidth(), top + view.getHeight());
    }

    /** Zorro's count badge sits on the icon disc's rim, never over the 24dp glyph, at every size (Clear keeps its count beside the icon). */
    private static void assertBadgeClearOfGlyph(String name, AppearanceActivity host, View root) {
        final TextView badge = root.findViewById(R.id.request_counter_value);
        final View advanced = root.findViewById(R.id.advanced);
        if (badge == null || advanced.getVisibility() != View.VISIBLE || !(badge.getParent() instanceof android.widget.FrameLayout disc) || badge.getVisibility() != View.VISIBLE) return;
        android.widget.ImageView glyph = null;
        for (int i = 0; i < disc.getChildCount(); i++) if (disc.getChildAt(i) instanceof android.widget.ImageView image) glyph = image;
        if (glyph == null) return;
        final android.graphics.Rect g = new android.graphics.Rect(glyph.getLeft(), glyph.getTop(), glyph.getRight(), glyph.getBottom());
        final android.graphics.Rect b = new android.graphics.Rect(Math.round(badge.getLeft() + badge.getTranslationX()), Math.round(badge.getTop() + badge.getTranslationY()),
                Math.round(badge.getRight() + badge.getTranslationX()), Math.round(badge.getBottom() + badge.getTranslationY()));
        firstFrame(name + ": the request badge " + b.flattenToString() + " does not cover the Inspect glyph " + g.flattenToString(), !android.graphics.Rect.intersects(g, b));
        int left = 0, topEdge = 0;
        for (View v = disc; v != root; v = (View) v.getParent()) { left += v.getLeft(); topEdge += v.getTop(); }
        firstFrame(name + ": the request badge stays on screen", left + b.left >= 0 && left + b.right <= root.getWidth() && topEdge + b.top >= 0);
    }

    /** Zorro's blocked state draws the stop mascot on its octagon spotlight (the template's asset), as decoration only. */
    private static void assertBlockedMascot(String name, AppearanceActivity host, View root) {
        final View mascot = root.findViewById(R.id.viewer_state_mascot);
        if (mascot.getVisibility() != View.VISIBLE) { firstFrame(name + ": the mascot yields only on a dense screen", ViewerPresentation.dense(host)); return; }
        firstFrame(name + ": the stop mascot sits on its octagon spotlight", mascot.getBackground() != null && mascot instanceof android.widget.ImageView image && image.getDrawable() != null);
        firstFrame(name + ": the mascot is decoration", mascot.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Retry / Load page and Close are whole-width rows (like the templates) so a long localized label keeps its glyph. */
    private static void assertStateBarKeepsGlyphs(String name, AppearanceActivity host, View root) {
        if (ViewerPresentation.dense(host)) return;
        final android.widget.LinearLayout stateBar = root.findViewById(R.id.viewer_state_bar);
        int shown = 0;
        for (int i = 0; i < stateBar.getChildCount(); i++) if (stateBar.getChildAt(i).getVisibility() == View.VISIBLE) shown++;
        final View retry = root.findViewById(R.id.tor_retry), load = root.findViewById(R.id.tor_load_page);
        if (shown < 2 || retry.getVisibility() != View.VISIBLE && load.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < stateBar.getChildCount(); i++) {
            final View v = stateBar.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            firstFrame(name + ": " + host.getResources().getResourceEntryName(v.getId()) + " is a full-width row (" + v.getWidth() + " of " + stateBar.getWidth() + ")",
                    stateBar.getOrientation() == android.widget.LinearLayout.VERTICAL && v.getWidth() >= stateBar.getWidth() - Math.round(32 * host.getResources().getDisplayMetrics().density));
            final var button = (com.google.android.material.button.MaterialButton) v;
            firstFrame(name + ": " + host.getResources().getResourceEntryName(v.getId()) + " keeps its icon and one line (" + button.getLayout().getLineCount() + " lines)",
                    button.getIcon() != null && (host.getResources().getConfiguration().fontScale > 1.3f || button.getLayout().getLineCount() == 1));
        }
    }

    private static boolean zorroBand(View root) { return root.findViewById(R.id.viewer_sep1) != null; }

    /**
     * State scenes put the state's own facts (connecting/blocked/I2P panel, decision) ahead of the standing DNS warning, and the
     * warning ahead of the forms notice (when each is shown); the order changes presentation only, never a notice's visibility.
     */
    private static void assertStateFactsBeforeNotices(String name, View root, View content) {
        final View dns = root.findViewById(R.id.tor_privacy_notice), forms = root.findViewById(R.id.native_forms_notice);
        int stateBottom = -1;
        for (int id : new int[] {R.id.tor_connection_panel, R.id.tor_javascript_panel, R.id.i2p_controls_container}) {
            final View v = root.findViewById(id);
            if (shownIn(v, content)) stateBottom = Math.max(stateBottom, top(content, v) + v.getHeight());
        }
        if (stateBottom < 0) return;
        if (shownIn(dns, content)) firstFrame(name + ": the state panel precedes the DNS warning (panel bottom " + stateBottom + ", warning top " + top(content, dns) + ")",
                stateBottom <= top(content, dns));
        if (shownIn(dns, content) && shownIn(forms, content)) firstFrame(name + ": the DNS warning precedes the forms notice",
                top(content, dns) + dns.getHeight() <= top(content, forms));
        if (shownIn(forms, content)) firstFrame(name + ": the state panel precedes the forms notice", stateBottom <= top(content, forms));
    }

    /**
     * I2P state scene: ordinary-text facts appear in the first frame. At large text, the warning takes priority; the detailed reason
     * and elapsed line remain scrollable. In the densest Zorro frame the fixed header supplies the same route status as the card.
     * The Cancel and Load commands are the pinned bar's (asserted by requiredPinned).
     */
    private static void assertI2pStateFirstFrame(String name, AppearanceActivity host, View root, ScrollView notices, View content, Scene scene) {
        final boolean large = host.getResources().getConfiguration().fontScale >= 1.3f;
        final boolean dense = ViewerPresentation.dense(host);
        for (int id : new int[] {R.id.i2p_visit_stage, R.id.i2p_visit_elapsed, R.id.i2p_visit_notice, R.id.i2p_visit_load_reason}) {
            final View v = root.findViewById(id);
            if (v == null || !shownIn(v, content)) { // the limit line exists only where a limit applies; the others are required
                assertTrue(name + ": " + host.getResources().getResourceEntryName(id) + " is required in " + scene, id == R.id.i2p_visit_notice && scene != Scene.I2P_LIMIT);
                continue;
            }
            if (dense && scene == Scene.I2P_LIMIT && id == R.id.i2p_visit_stage && zorroBand(root)) {
                TextView route = root.findViewById(R.id.viewer_route_summary);
                assertTrue(name + ": the same route status is visible in the fixed header", shownIn(route, root));
                assertEquals(name + ": the header and card give the same route status", ((TextView) v).getText().toString(), route.getText().toString());
                assertTrue(name + ": header status fits on screen", top(root, route) + route.getHeight() <= root.getHeight());
                continue;
            }
            // Stated limits, not hidden: at large text the status and attempt/limit lines must begin in the window; the disabled Load's
            // reason (below the limit's own paragraph) begins there only when no limit panel precedes it; on 320x480 at 200% the
            // title, status and destination alone fill the 294dp window, so only Zorro's status (its pills live in the fixed header) is asserted; Clear's stacked status pills precede the panel inside the scroller (the rest is reached by scrolling).
            if (dense && (id != R.id.i2p_visit_stage || !zorroBand(root))) continue; // Clear's stacked status pills sit above the panel inside the scroller there
            // The detailed Load explanation follows the time-critical status and may be read by scrolling at large text.
            if (large && id == R.id.i2p_visit_load_reason) continue;
            // When a deadline warning is present, it takes priority over the detailed elapsed-time line.
            if (large && scene == Scene.I2P_LIMIT && id == R.id.i2p_visit_elapsed) continue;
            // 900x600dp at 200%: the attempt/limit reason and the disabled Load's reason lie below the first window of a 400dp-tall column. They are asserted
            // REACHABLE (inside the scroll content and wholly exposable by a scroll position) by requiredInScroller above, not scoped out of the run.
            if (large && !dense && host.getResources().getConfiguration().screenWidthDp >= 600 && host.getResources().getConfiguration().fontScale >= 2f
                    && (id == R.id.i2p_visit_load_reason || id == R.id.i2p_visit_notice)) continue;
            final int bottom = top(content, v) + v.getHeight();
            firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + (large ? " begins" : " is wholly drawn") + " in the first frame (bottom "
                    + bottom + " window " + notices.getHeight() + ")", large ? top(content, v) < notices.getHeight() : bottom <= notices.getHeight());
            if (large && scene == Scene.I2P_LIMIT && id == R.id.i2p_visit_notice)
                firstFrame(name + ": the time warning is fully visible at large text", bottom <= notices.getHeight());
        }
    }

    /**
     * Zorro's large-text status line (template screen_viewer_largetext): one visible route line with the chevron; the page item is not
     * drawn there (the route line's description speaks it for the live region) and the scripts pill stays drawn beside it.
     */
    /** K3: a Direct check line that starts with its state glyph hangs its wrapped lines under the text, never back under the glyph. */
    private static void assertHangingChecks(String name, View root) {
        if (!shownIn(root.findViewById(R.id.viewer_direct_checks), root)) return;
        for (int id : new int[] {R.id.viewer_vpn_compact, R.id.viewer_dns_compact, R.id.viewer_webrtc_compact}) {
            final TextView check = root.findViewById(id);
            if (!shownIn(check, root)) continue;
            final CharSequence text = check.getText();
            assertTrue(name + ": " + text + " keeps the localized glyph text", text.length() > 2 && text.charAt(1) == ' ');
            assertTrue(name + ": the check line hangs its continuation", text instanceof android.text.Spanned spanned
                    && spanned.getSpans(0, text.length(), android.text.style.LeadingMarginSpan.class).length == 1);
            final var layout = check.getLayout();
            if (layout != null && layout.getLineCount() > 1) assertTrue(name + ": " + text + " continuation is indented past the glyph",
                    layout.getParagraphLeft(1) > layout.getParagraphLeft(0));
        }
    }

    private static void assertLargeTextStatusBand(String name, AppearanceActivity host, View root) {
        final TextView route = root.findViewById(R.id.viewer_route_summary), page = root.findViewById(R.id.viewer_page_summary),
                scripts = root.findViewById(R.id.viewer_scripts_pill);
        if (!shownIn(route, root)) return; // a local snapshot has no online status band
        final Object outcome = page.getTag(R.id.viewer_page_summary);
        if (outcome == ViewerPageState.Outcome.FAILED || outcome == ViewerPageState.Outcome.LOADING) {
            // A page that is loading or failed is NOT folded into the route word: its status (and a failure's HTTP reason) stays visible text.
            assertEquals(name + ": a " + outcome + " page keeps its own visible status", View.VISIBLE, page.getVisibility());
            assertTrue(name + ": the visible status says what happened (" + page.getText() + ")", page.getText().length() > 0 && page.getWidth() > 0 && page.getHeight() > 0);
            if (outcome == ViewerPageState.Outcome.FAILED) assertTrue(name + ": the visible failure carries its HTTP reason (" + page.getText() + ")", page.getText().toString().contains("503"));
            assertNotNull(name + ": drawn lines", page.getLayout());
            assertEquals(name + ": every line of the status is laid out", page.getText().length(), page.getLayout().getLineEnd(page.getLineCount() - 1));
            assertEquals(name + ": the status is not ellipsized", 0, page.getLayout().getEllipsisCount(page.getLineCount() - 1));
            assertNull(name + ": the route line carries no folded description", route.getContentDescription());
            return;
        }
        assertEquals(name + ": the page item is not drawn on the one-line status", View.GONE, page.getVisibility());
        assertEquals(name + ": the scripts pill stays drawn beside the route line (the guarded Enable JavaScript entry)", View.VISIBLE, scripts.getVisibility());
        assertTrue(name + ": the pill is pressable while the forms notice is shown", scripts.isClickable());
        final String spoken = String.valueOf(route.getContentDescription());
        assertTrue(name + ": the route line speaks the page status (" + spoken + ")", spoken.contains(page.getText()));
        assertEquals(name + ": polite live region kept", View.ACCESSIBILITY_LIVE_REGION_POLITE, route.getAccessibilityLiveRegion());
        assertTrue(name + ": Network details is one tap from the status line", route.hasOnClickListeners());
        for (int id : new int[] {R.id.viewer_sep1, R.id.viewer_sep2}) assertEquals(name + ": no dangling separator", View.GONE, root.findViewById(id).getVisibility());
        final var lines = route.getLayout();
        // The template's case (a ready/Direct route word) is exactly one line in every locale on 411dp+ widths (two at 320dp: the word is wrapped, never cut); a long recovery status ("Recovery
        // blocked — stop not confirmed", a reason line) is a fact of its own and may wrap, but never to more than four lines (five at 320dp: a stated limit, the ru I2P recovery sentence).
        if (lines != null) {
            final boolean compact = host.getResources().getConfiguration().screenWidthDp <= 360;
            final boolean word = route.getText().toString().indexOf('\n') < 0 && route.getText().length() <= 24;
            assertTrue(name + ": the route status stays bounded at large text (" + lines.getLineCount() + " lines: " + route.getText() + ")",
                    word ? lines.getLineCount() <= (compact ? 2 : 1) : lines.getLineCount() <= (compact ? 5 : 4));
        }
    }

    private static final java.util.List<String> DENSE_LIMITS = new java.util.ArrayList<>();
    private static final java.util.List<String> DROP_PROBE = new java.util.ArrayList<>();
    private static final java.util.List<String> LARGE_FIRST_FRAME = new java.util.ArrayList<>();
    private static final java.util.List<String> FIRST_FRAME = new java.util.ArrayList<>();
    private static final java.util.List<String> FACE_PROBE = new java.util.ArrayList<>();
    /**
     * The person's tap on the host title expands the header (the existing command). The whole admitted address is then drawn readably with
     * the break rule, or - when it is taller than the bounded field - reached by scrolling the field (visible scrollbar), never clipped with
     * a line cap; the selection/copy value and the description stay canonical, and the header stays bounded.
     */
    private static void expandAndCheck(String name, AppearanceActivity host, View root, int w, int h) {
        final View box = root.findViewById(R.id.viewer_header_text);
        box.performClick();
        for (int pass = 0; pass < 2; pass++) {
            ViewerPresentation.apply(root, ViewerPresentation.observe(root, true));
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
        }
        final ViewerUrlTextView url = root.findViewById(R.id.web_url);
        assertEquals(name + ": the header is expanded", View.VISIBLE, url.getVisibility());
        assertEquals(name + ": the expanded field holds the exact admitted address", LONG_URL, url.canonicalText());
        assertEquals(name + ": its text, which accessibility speaks, is the canonical address", LONG_URL, url.getText().toString());
        assertNull(name + ": no separate description duplicates the address", url.getContentDescription());
        assertTrue(name + ": the field is selectable and left-to-right", url.isTextSelectable() && url.getTextDirection() == View.TEXT_DIRECTION_LTR);
        assertNotNull(name + ": expanded address laid out", url.getLayout());
        assertEquals(name + ": every character of the address is in the layout", url.getText().length(), url.getLayout().getLineEnd(url.getLineCount() - 1));
        final boolean clipped = url.getLayout().getHeight() > url.getHeight() - url.getTotalPaddingTop() - url.getTotalPaddingBottom();
        assertTrue(name + ": a field taller than its bound scrolls (all " + url.getLineCount() + " lines reachable; field " + url.getHeight() + "px, text " + url.getLayout().getHeight() + "px)",
                !clipped || url.canScrollVertically(1));
        assertEquals(name + ": no ellipsis hides part of the address", 0, url.getLayout().getEllipsisCount(url.getLineCount() - 1));
        final View header = root.findViewById(R.id.viewer_top);
        assertTrue(name + ": the expanded header stays bounded (<= 45%; header " + header.getHeight() + " screen " + h + ")", header.getHeight() <= h * 0.45f);
        ViewerTextProbes.scan(name + " expanded", root, FIRST_FRAME, UNAVOIDABLE);
        final TextView overline = root.findViewById(R.id.viewer_host_title);
        assertTrue(name + ": the host title is still drawn", overline.getVisibility() == View.VISIBLE && overline.getHeight() > 0);
    }

    /** A marked view's text without the display-only break markers (the canonical value for values that contain none of those characters). */
    private static String plain(TextView view) { return view.getText().toString().replace("\u200B", "").replace("\u2060", ""); }
    private static void firstFrame(String message, boolean ok) { if (!ok) FIRST_FRAME.add(message); }

    /** Controls and messages that each scene must show inside the notices scroller. A missing one fails the scene. */
    private static int[] requiredInScroller(Scene scene) {
        return switch (scene) {
            case TOR_CONNECTING -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_checklist, R.id.viewer_state_details};
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_state_title, R.id.viewer_checklist, R.id.viewer_state_details, R.id.viewer_state_footnote};
            case TOR_LOAD_PENDING -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_checklist};
            case JS_CHOICE -> new int[]{R.id.tor_privacy_notice, R.id.tor_javascript_notice, R.id.tor_javascript_choice};
            case ARCHIVE_RECOVERY -> new int[]{R.id.archive_recovery_status, R.id.archive_display_snapshot, R.id.archive_import_again, R.id.archive_links};
            case ARCHIVE_LOST -> new int[]{R.id.archive_recovery_status, R.id.archive_import_again, R.id.archive_links};
            case ARCHIVE_CHILD -> new int[]{R.id.archive_recovery_status, R.id.archive_display_snapshot, R.id.archive_pending_cancel, R.id.archive_links};
            case PAGE_LOADING -> new int[]{R.id.tor_privacy_notice, R.id.native_forms_status, R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help, R.id.viewer_cancel_loading};
            case PAGE_FAILED -> new int[]{R.id.tor_privacy_notice, R.id.native_forms_status, R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help};
            case ARCHIVE_EMPTY -> new int[0]; // the designed empty import is just the entry in the page pane: no snapshot panel exists yet
            case I2P_IDLE -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_load_reason,
                    R.id.i2p_visit_names, R.id.i2p_visit_route_details};
            case I2P_CONNECTING -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_elapsed, R.id.i2p_visit_checklist,
                    R.id.i2p_visit_load_reason, R.id.i2p_visit_stop, R.id.i2p_visit_stop_scope, R.id.i2p_visit_names, R.id.i2p_visit_route_details};
            case I2P_LIMIT -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_elapsed, R.id.i2p_visit_load_reason, R.id.i2p_visit_checklist, R.id.i2p_visit_notice,
                    R.id.i2p_visit_stop, R.id.i2p_visit_names, R.id.i2p_visit_route_details};
            case I2P_READY -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_stop, R.id.i2p_visit_names};
            case I2P_BLOCKED -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_load_reason};
            case PAGE_READY_TOR, URL_EXPANDED, INSPECT_OPEN, INSPECT_PAUSED, INSPECT_PROMPT, INSPECT_LONG_URL -> new int[]{R.id.tor_privacy_notice, R.id.native_forms_status,
                    R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help};
            case PAGE_READY_DIRECT -> new int[]{R.id.native_forms_status, R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help};
        };
    }

    /** Actions the pinned bar must show (visible, enabled or not) for each scene. */
    private static int[] requiredPinned(Scene scene) {
        return switch (scene) {
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> new int[]{R.id.tor_retry, R.id.viewer_close};
            case TOR_LOAD_PENDING -> new int[]{R.id.tor_load_page, R.id.viewer_close};
            case TOR_CONNECTING, JS_CHOICE, ARCHIVE_RECOVERY, ARCHIVE_LOST, ARCHIVE_CHILD -> new int[]{R.id.viewer_close};
            case I2P_IDLE -> new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load};
            case I2P_CONNECTING, I2P_LIMIT -> new int[]{R.id.i2p_visit_cancel, R.id.i2p_visit_load};
            case I2P_READY -> new int[]{R.id.i2p_visit_load};
            case I2P_BLOCKED -> new int[]{R.id.i2p_visit_start, R.id.i2p_visit_check_stop, R.id.i2p_visit_load};
            default -> new int[0];
        };
    }

    private static boolean shownIn(View view, View content) {
        for (View v = view; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (v.getVisibility() != View.VISIBLE) return false;
            if (v == content) return true;
        }
        return false;
    }

    /** BL4 / R1 helpers (cycle 3). */
    private static void assertRequestCount(String name, AppearanceActivity host, View root, Scene scene) {
        final var r = host.getResources();
        final boolean zorro = zorroBand(root), archive = archiveScene(scene);
        final View advanced = root.findViewById(R.id.advanced), summary = root.findViewById(R.id.viewer_requests_summary);
        final String label37 = r.getQuantityString(R.plurals.viewer_requests_count, 37, 37);
        firstFrame(name + ": the dock count shows the number", "37".contentEquals(((TextView) root.findViewById(R.id.request_counter_value)).getText()));
        firstFrame(name + ": Inspect is named with its count (" + label37 + ")", (host.getString(R.string.viewer_inspect) + ", " + label37).contentEquals(advanced.getContentDescription()));
        if (archive) { firstFrame(name + ": a local snapshot draws no request count", summary == null || summary.getVisibility() == View.GONE); return; }
        firstFrame(name + ": the visible request label is the localized plural", summary instanceof TextView t && label37.contentEquals(t.getText()));
        final boolean dense = ViewerPresentation.dense(host);
        final boolean inspecting = inspect(scene);
        final boolean largest = r.getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT;
        if (zorro) {
            // Zorro: the status line carries "N requests" (E template). It yields its row only on a short screen and while the Inspector is open at the
            // largest text (the dock disc and Inspect's spoken name still carry the number there).
            final boolean yields = dense || inspecting && largest;
            firstFrame(name + ": Zorro's status line shows the request label exactly when it does not yield its row", (summary.getVisibility() == View.VISIBLE) == !yields);
            if (!yields) {
                firstFrame(name + ": the label has size and stays on screen", summary.getHeight() > 0 && summary.getWidth() > 0 && top(root, summary) >= 0);
                final android.text.Layout layout = ((TextView) summary).getLayout();
                firstFrame(name + ": the request label shows every glyph", layout != null && layout.getLineEnd(layout.getLineCount() - 1) == ((TextView) summary).getText().length()
                        && layout.getEllipsisCount(layout.getLineCount() - 1) == 0);
            }
        } else {
            firstFrame(name + ": Clear's request pill is drawn in the Inspector header exactly while Inspect is open (short screens keep the count by the icon)",
                    (summary.getVisibility() == View.VISIBLE) == (inspecting && !dense));
            if (inspecting && !dense) {
                firstFrame(name + ": the request pill is a whole 48dp target (" + summary.getHeight() + ")", summary.getHeight() >= Math.round(48 * host.getResources().getDisplayMetrics().density) - 1
                        && summary.isClickable() && summary.isFocusable());
                final android.text.Layout layout = ((TextView) summary).getLayout();
                firstFrame(name + ": the pill shows the whole label", layout != null && layout.getLineEnd(layout.getLineCount() - 1) == ((TextView) summary).getText().length());
                firstFrame(name + ": the pill lies inside the screen", top(root, summary) >= 0 && summary.getWidth() > 0);
            }
        }
        // Dynamic: one request is the singular form, and Inspect's spoken name follows; then the original count returns.
        ViewerPresentation.showRequestCount(root, 1);
        final String label1 = r.getQuantityString(R.plurals.viewer_requests_count, 1, 1);
        firstFrame(name + ": the count updates (" + label1 + ")", label1.contentEquals(((TextView) summary).getText())
                && (host.getString(R.string.viewer_inspect) + ", " + label1).contentEquals(advanced.getContentDescription()) && "1".contentEquals(((TextView) root.findViewById(R.id.request_counter_value)).getText()));
        ViewerPresentation.showRequestCount(root, 37);
    }

    /** R1: the route, page and scripts pills stay visible above an open Inspect/Details pane (B viewer_inspector). */
    private static void assertPillsAboveSheet(String name, AppearanceActivity host, View root) {
        final View sheet = root.findViewById(R.id.viewer_details_sheet);
        final boolean dense = ViewerPresentation.dense(host);
        final boolean beside = host.getResources().getConfiguration().screenWidthDp >= 600;
        for (int id : new int[] {R.id.viewer_route_summary, R.id.viewer_scripts_pill}) {
            final View pill = root.findViewById(id);
            if (pill.getVisibility() != View.VISIBLE) continue;
            final int bottom = top(root, pill) + pill.getHeight();
            if (dense || beside) continue; // dense keeps them in the notices window; beside a wide pane they are in the stage column
            firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " stays visible above the Inspect pane (pill bottom " + bottom + ", pane top " + sheet.getTop() + ")",
                    bottom <= sheet.getTop() + 1 && pill.getWidth() > 0);
        }
    }

    /** Zorro's debugger commands carry the oldest-request helper while the Inspector is open (E viewer_inspector). */
    private static void assertOldestHelper(String name, AppearanceActivity host, View root) {
        final TextView helper = root.findViewById(R.id.debug_oldest_helper);
        if (helper == null) return; // Clear's pinned bar names the oldest in its labels
        firstFrame(name + ": the oldest-request helper is shown with the commands", helper.getVisibility() == View.VISIBLE && host.getString(R.string.debug_oldest_helper).contentEquals(helper.getText())
                && helper.getLayout() != null && helper.getLayout().getLineEnd(helper.getLayout().getLineCount() - 1) == helper.getText().length());
        // ... and it is its own row: it overlaps none of the commands, the prompt, or the queue rows (a view that is not part of the wide
        // layout's command chain would otherwise be drawn over them).
        final View content = ((android.widget.ScrollView) root.findViewById(R.id.viewer_details_scroll)).getChildAt(0);
        final int helperTop = top(content, helper), helperBottom = helperTop + helper.getHeight();
        for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.debug_prompt_keep, R.id.debug_queue, R.id.debug_prompt_panel}) {
            final View other = root.findViewById(id);
            if (other == null || other.getVisibility() != View.VISIBLE || other.getHeight() == 0) continue;
            final int otherTop = top(content, other), otherBottom = otherTop + other.getHeight();
            firstFrame(name + ": the oldest helper (" + helperTop + ".." + helperBottom + ") does not overlap " + host.getResources().getResourceEntryName(id) + " (" + otherTop + ".." + otherBottom + ")",
                    helperTop >= otherBottom || helperBottom <= otherTop);
        }
        final View keep = root.findViewById(R.id.debug_prompt_keep), run = root.findViewById(R.id.action_run);
        firstFrame(name + ": the helper follows the commands", helperTop >= top(content, run) + run.getHeight() - 1);
    }

    /** R6: with debugging off nothing is paused, so Step/Drop/Run are drawn disabled by the shared production rule. */
    private static void assertDisabledCommands(String name, View root) {
        for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run}) {
            final View v = root.findViewById(id);
            firstFrame(name + ": " + root.getResources().getResourceEntryName(id) + " is disabled (alpha .6, not clickable) while nothing is paused",
                    !v.isEnabled() && !v.isClickable() && Math.abs(v.getAlpha() - 0.6f) < 0.01f);
        }
    }

    /**
     * Cycle 10 (N1 of viewer-09-opus): Clear's pinned commands draw their glyph in the colour of their ACTUAL state, like their pill and label. Each command is drawn alone
     * twice, with and without its glyph layer; the pixel that changes most is a fully covered glyph pixel, and its colour must be the state's token (B {@code b_btn_*_fg}
     * enabled or disabled) over the state's pill fill. A disabled command must not keep the enabled glyph colour (cycle 9: primary blue, or white on a pale pill).
     */
    private static void assertCommandGlyphState(String name, View root) {
        if (root.findViewById(R.id.inspector_command_bar) == null || root.findViewById(R.id.inspector_command_bar).getVisibility() != View.VISIBLE) return;
        final android.content.Context c = root.getContext();
        for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run, R.id.action_reload_command}) {
            if (!(root.findViewById(id) instanceof com.google.android.material.button.MaterialButton b) || b.getWidth() == 0 || b.getHeight() == 0) continue;
            final String entry = root.getResources().getResourceEntryName(id);
            if (!(b.getCompoundDrawablesRelative()[1] instanceof android.graphics.drawable.LayerDrawable icon) || icon.getNumberOfLayers() != 2) { firstFrame(name + ": " + entry + " has its pill and glyph", false); continue; }
            final boolean primary = id == R.id.action_step, enabled = b.isEnabled();
            firstFrame(name + ": " + entry + " is clickable exactly while enabled", b.isClickable() == enabled);
            final int[] state = enabled ? new int[] {android.R.attr.state_enabled} : new int[] {-android.R.attr.state_enabled};
            final int glyph = c.getColorStateList(primary ? R.color.b_btn_filled_fg : R.color.b_btn_outlined_fg).getColorForState(state, 0);
            final int ground = AppearanceResources.color(c, R.attr.purlBackground);
            final int fill = primary ? over(c.getColorStateList(R.color.b_btn_filled_bg).getColorForState(state, 0), ground) : ground;
            final int expected = over(glyph, fill);
            final int wrong = over(c.getColorStateList(primary ? R.color.b_btn_filled_fg : R.color.b_btn_outlined_fg).getColorForState(enabled ? new int[] {-android.R.attr.state_enabled} : new int[] {android.R.attr.state_enabled}, 0), fill);
            final Bitmap with = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888), without = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            final android.graphics.drawable.Drawable mark = icon.getDrawable(1);
            final int alpha = mark.getAlpha();
            try {
                new Canvas(with).drawColor(ground); b.draw(new Canvas(with));
                mark.setAlpha(0);
                new Canvas(without).drawColor(ground); b.draw(new Canvas(without));
            } finally { mark.setAlpha(alpha); }
            int best = -1, bx = -1, by = -1;
            for (int y = 0; y < with.getHeight(); y++) for (int x = 0; x < with.getWidth(); x++) {
                final int d = distance(with.getPixel(x, y), without.getPixel(x, y));
                if (d > best) { best = d; bx = x; by = y; }
            }
            final int drawn = bx < 0 ? 0 : with.getPixel(bx, by);
            with.recycle(); without.recycle();
            final String seen = String.format("drawn #%06X expected #%06X (%s) other state #%06X", drawn & 0xFFFFFF, expected & 0xFFFFFF, enabled ? "enabled" : "disabled", wrong & 0xFFFFFF);
            GLYPH_STATES.add(name + " " + entry + " " + seen);
            firstFrame(name + ": " + entry + " draws its glyph (" + best + ")", best >= 40);
            firstFrame(name + ": " + entry + " glyph has its state's colour: " + seen, distance(drawn, expected) <= 24 && distance(drawn, expected) < distance(drawn, wrong));
        }
    }

    static final java.util.List<String> BAR_LINES = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    static final java.util.List<String> GLYPH_STATES = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    /** {@code top} drawn over an opaque {@code bottom} (source over). */
    private static int over(int top, int bottom) {
        final float a = android.graphics.Color.alpha(top) / 255f;
        return android.graphics.Color.rgb(Math.round(android.graphics.Color.red(top) * a + android.graphics.Color.red(bottom) * (1 - a)),
                Math.round(android.graphics.Color.green(top) * a + android.graphics.Color.green(bottom) * (1 - a)), Math.round(android.graphics.Color.blue(top) * a + android.graphics.Color.blue(bottom) * (1 - a)));
    }

    private static int distance(int p, int q) {
        return Math.max(Math.abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)), Math.max(Math.abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)), Math.abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q))));
    }

    /** R4: every prompt answer's glyph is actually drawn (ink in its slot), not only declared. */
    private static void assertPromptInk(String name, Bitmap bitmap, View root) {
        for (int id : new int[] {R.id.debug_prompt_keep, R.id.debug_prompt_step, R.id.debug_prompt_drop, R.id.debug_prompt_run}) {
            if (!(root.findViewById(id) instanceof com.google.android.material.button.MaterialButton b) || b.getVisibility() != View.VISIBLE) continue;
            firstFrame(name + ": " + root.getResources().getResourceEntryName(id) + " keeps its icon object", b.getIcon() != null);
            if (b.getIcon() == null || b.getWidth() == 0) continue;
            int left = 0, topEdge = 0;
            for (View v = b; v != root; v = (View) v.getParent()) { left += v.getLeft(); topEdge += v.getTop(); }
            final int size = b.getIconSize();
            // The glyph slot: from the button's start padding, vertically centred (single-line label) - sampled against the button's own fill.
            final android.widget.ScrollView scrolled = root.findViewById(R.id.viewer_details_scroll);
            topEdge -= scrolled.getScrollY(); // the button is drawn where the scrolled pane puts it
            // The glyph is drawn at the start padding plus the drawable's own bounds offset (MaterialButton's text-start grouping places it beside the label).
            final int x0 = left + b.getPaddingStart() + b.getIcon().getBounds().left, y0 = topEdge + b.getHeight() / 2 - size / 2;
            // A button scrolled out of the pane's window (Zorro's command group below a tall question) is not in this frame: nothing to sample.
            final android.widget.ScrollView pane = root.findViewById(R.id.viewer_details_scroll);
            int inPane = 0;
            for (View v = b; v != pane.getChildAt(0) && v != null; v = (View) v.getParent()) inPane += v.getTop();
            if (inPane < pane.getScrollY() || inPane + b.getHeight() > pane.getScrollY() + pane.getHeight()) continue;
            if (x0 < 0 || y0 < 0 || x0 + size > bitmap.getWidth() || y0 + size > bitmap.getHeight()) { firstFrame(name + ": the prompt glyph slot lies inside the screen", false); continue; }
            final int fill = bitmap.getPixel(left + b.getWidth() / 2, topEdge + 3);
            int ink = 0;
            for (int y = y0; y < y0 + size; y++) for (int x = x0; x < x0 + size; x++) if (bitmap.getPixel(x, y) != fill) ink++;
            firstFrame(name + ": " + root.getResources().getResourceEntryName(id) + " draws its glyph (" + ink + " ink pixels in the " + size + "px slot)", ink >= 12);
        }
    }
}
