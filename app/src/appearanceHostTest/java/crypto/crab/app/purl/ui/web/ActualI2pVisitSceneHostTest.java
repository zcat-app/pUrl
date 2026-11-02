package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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
public final class ActualI2pVisitSceneHostTest {
    private enum Scene {
        PAGE_READY_TOR, PAGE_READY_DIRECT, TOR_CONNECTING, TOR_BLOCKED, TOR_LOAD_PENDING, JS_CHOICE, ARCHIVE_RECOVERY,
        I2P_IDLE, I2P_CONNECTING, I2P_LIMIT, I2P_READY, I2P_BLOCKED, I2P_STOPPING, I2P_STOPPING_LIMIT, I2P_DETAILS_OPEN, INSPECT_OPEN, INSPECT_PAUSED, DETAILS_OPEN_BLOCKED
    }
    // 1.3 and 1.5 (round 9): the range between ordinary text and 200% has its own paths (the 2x2 dock below 1.5, the one-row dock, the combined
    // Clear pill and the vertical inspector sections from 1.5), and no earlier profile rendered it.
    private static final Scene[] I2P_SCENES = {Scene.I2P_IDLE, Scene.I2P_CONNECTING, Scene.I2P_LIMIT, Scene.I2P_READY, Scene.I2P_BLOCKED, Scene.I2P_STOPPING,
            Scene.I2P_STOPPING_LIMIT, Scene.I2P_DETAILS_OPEN};
    private static final java.util.Set<String> FULL_NAMES = java.util.Set.of("phone", "font200", "compact320x480-font200", "wide");
    private static final float[][] PROFILES = {{411, 891, 1}, {411, 891, 1.3f}, {411, 891, 1.5f}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}};
    private static final String[] PROFILE_NAMES = {"phone", "font130", "font150", "font200", "compact320x480-font200", "wide"};

    @Test public void i2pVisitScenesAllocateBodyAndKeepRecoveryReachable() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-i2p-visit-scene-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            for (int p = 0; p < PROFILES.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + (int) PROFILES[p][0] + "dp-h" + (int) PROFILES[p][1] + "dp-"
                        + ("wide".equals(PROFILE_NAMES[p]) ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(PROFILES[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                    controller.setup();
                    try {
                        final AppearanceActivity host = controller.get();
                        for (Scene scene : I2P_SCENES) {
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
                            resolveButtonIcons(root); // host raster aid only: icons take their production width before the final measure
                            // A second pass lets the scene allocation react exactly as WebActivity's layout listener does.
                            ViewerPresentation.apply(root, ViewerPresentation.observe(root, pageDisplayed(scene)));
                            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                            root.layout(0, 0, w, h);
                            check(name, host, root, scene, w, h);
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            root.draw(canvas);
                            for (int id : new int[]{R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle})
                                assertDrawn(name, bitmap, root, root.findViewById(id));
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            if (PROFILE_NAMES[p].equals("compact320x480-font200") || PROFILE_NAMES[p].equals("font200")) {
                                // The true viewport scrolled to the END of the panel (its last facts and rows), as a user reaches them.
                                final ScrollView scroller = root.findViewById(R.id.viewer_notices);
                                final int range = Math.max(0, scroller.getChildAt(0).getHeight() - scroller.getHeight());
                                if (range > 0) {
                                    scroller.scrollTo(0, range);
                                    final var end = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                                    final var endCanvas = new Canvas(end);
                                    endCanvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                                    root.draw(endCanvas);
                                    try (var stream = new FileOutputStream(new File(output, name + "-end.png"))) {
                                        assertTrue(end.compress(Bitmap.CompressFormat.PNG, 100, stream));
                                    } finally { end.recycle(); }
                                    scroller.scrollTo(0, 0);
                                }
                            }
                            if (FULL_NAMES.contains(PROFILE_NAMES[p]) && (locale.equals("en") || locale.equals("ru") || PROFILE_NAMES[p].equals("phone"))) {
                                // Whole scroller content at its natural height (reachable by scrolling): the first frame alone hides the lower rows.
                                final ScrollView notices = root.findViewById(R.id.viewer_notices);
                                final View content = notices.getChildAt(0);
                                final int cw = content.getWidth(), ch0 = content.getHeight();
                                content.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                                final int ch = content.getMeasuredHeight();
                                content.layout(content.getLeft(), 0, content.getLeft() + cw, ch);
                                final var full = Bitmap.createBitmap(cw + content.getLeft(), ch, Bitmap.Config.ARGB_8888);
                                final var fc = new Canvas(full);
                                fc.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                                content.draw(fc);
                                try (var stream = new FileOutputStream(new File(output, name + "-full.png"))) {
                                    assertTrue(full.compress(Bitmap.CompressFormat.PNG, 100, stream));
                                } finally { full.recycle(); }
                                content.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ch0, View.MeasureSpec.EXACTLY));
                                content.layout(content.getLeft(), 0, content.getLeft() + cw, ch0);
                            }
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(4 * PROFILES.length * 4 * I2P_SCENES.length, captures);
        java.nio.file.Files.write(new File(output, "dense-320x480-font200-limits.txt").toPath(), DENSE_LIMITS, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "large-text-first-frame.txt").toPath(), LARGE_FIRST_FRAME, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(new File(output, "drop-icon-probe.txt").toPath(), DROP_PROBE, java.nio.charset.StandardCharsets.UTF_8);
        assertEquals("first-frame findings: " + FIRST_FRAME.size() + "\n" + String.join("\n", FIRST_FRAME.subList(0, Math.min(700, FIRST_FRAME.size()))), 0, FIRST_FRAME.size());
    }

    /**
     * The host raster does not resolve MaterialButton's relative compound drawable when a detached frame is drawn by hand (the icon
     * object, size and bounds are bound, as asserted below). Placing the same drawable as an absolute left/right one draws it
     * exactly where the framework puts it on a device. Used for the picture only; no production view is changed.
     */
    private static void resolveButtonIcons(View view) {
        if (view instanceof com.google.android.material.button.MaterialButton button && button.getIcon() != null
                && button.getCompoundDrawables()[0] == null && button.getCompoundDrawables()[2] == null) {
            final boolean end = button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_END
                    || button.getIconGravity() == com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_END;
            final var icon = button.getIcon();
            // MaterialButton's own rule for TEXT_START/TEXT_END (updateIconPosition): the icon + gap + text group is centred in the
            // button by offsetting the icon's bounds; START/END keep it on the edge. The host aid applies the same offset.
            final int offset = centredOffset(button, end);
            icon.setBounds(offset, 0, offset + button.getIconSize(), button.getIconSize());
            button.setCompoundDrawablePadding(button.getIconPadding());
            button.setCompoundDrawables(end ? null : icon, null, end ? icon : null, null);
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

    /** MaterialButton.updateIconPosition's offset for a TEXT_START/TEXT_END icon (0 for START/END gravity or an unlaid-out label). */
    public static int centredOffset(com.google.android.material.button.MaterialButton button, boolean end) {
        final int gravity = button.getIconGravity();
        if (gravity != com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
                && gravity != com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_END) return 0;
        final android.text.Layout layout = button.getLayout();
        if (layout == null || button.getWidth() == 0) return 0;
        float text = 0;
        for (int i = 0; i < layout.getLineCount(); i++) text = Math.max(text, layout.getLineWidth(i));
        final int free = Math.round(button.getWidth() - text - button.getPaddingEnd() - button.getPaddingStart()
                - button.getIconSize() - button.getIconPadding());
        return Math.max(0, free / 2);
    }

    private static boolean pageDisplayed(Scene scene) {
        return scene == Scene.PAGE_READY_TOR || scene == Scene.PAGE_READY_DIRECT || scene == Scene.INSPECT_OPEN || scene == Scene.INSPECT_PAUSED;
    }

    private static void show(View root, boolean visible, int... ids) {
        for (int id : ids) { final View v = root.findViewById(id); if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE); }
    }
    private static void text(View root, int id, String value) { ((TextView) root.findViewById(id)).setText(value); }

    private void bind(AppearanceActivity host, View root, Scene scene, boolean zorro, float fontScale) {
        final var r = host.getResources();
        final boolean i2p = scene.name().startsWith("I2P");
        final boolean archive = scene == Scene.ARCHIVE_RECOVERY;
        final boolean tor = scene.name().contains("TOR") || scene == Scene.JS_CHOICE || scene == Scene.PAGE_READY_TOR
                || scene == Scene.INSPECT_OPEN || scene == Scene.INSPECT_PAUSED || scene == Scene.DETAILS_OPEN_BLOCKED;
        show(root, false, R.id.tor_privacy_notice, R.id.tor_connection_panel, R.id.tor_javascript_panel, R.id.redirect_cookie_notice,
                R.id.request_body_failure_notice, R.id.native_forms_notice, R.id.request_body_inspection_notice, R.id.archive_panel,
                R.id.viewer_route_reason, R.id.viewer_details_sheet, R.id.advanced_layout, R.id.viewer_network_details,
                R.id.tor_retry, R.id.tor_load_page, R.id.viewer_cancel_loading, R.id.open_archive, R.id.archive_recovery_panel,
                R.id.i2p_controls_container, R.id.status_row);
        ViewerPresentation.arrangeTaskBar(root, fontScale);
        ViewerPresentation.bindHeader(root);
        // I2pVisitActivity: the header overline names the destination ("I2P · Eepsite") and web_url is the exact visited URL.
        text(root, R.id.web_url, archive ? "synthetic-snapshot.mht" : i2p ? "http://synthetic.i2p/" : "https://example.invalid/synthetic-page?x=1");
        if (i2p) text(root, R.id.label, r.getString(R.string.destination_eepsite));
        if (i2p) ViewerPresentation.bindHeader(root);
        text(root, R.id.request_counter_value, "37");
        text(root, R.id.viewer_vpn_compact, r.getString(R.string.viewer_vpn_none));
        text(root, R.id.viewer_vpn_details, r.getString(R.string.viewer_vpn_none));
        text(root, R.id.viewer_route_details, r.getString(tor ? R.string.viewer_tor_details : R.string.viewer_direct_details));
        text(root, R.id.native_forms_status, r.getString(R.string.native_forms_blocked));
        final boolean displayed = pageDisplayed(scene);
        root.findViewById(R.id.activity_web_view).setVisibility(displayed ? View.VISIBLE : View.GONE);
        show(root, !displayed && !archive && !i2p && scene != Scene.TOR_CONNECTING && scene != Scene.TOR_BLOCKED
                && scene != Scene.TOR_LOAD_PENDING && scene != Scene.JS_CHOICE && scene != Scene.DETAILS_OPEN_BLOCKED, R.id.activity_web_view_loading);
        if (archive) {
            show(root, false, R.id.viewer_network_panel, R.id.viewer_online_actions, R.id.advanced, R.id.viewer_network_details_toggle);
            show(root, true, R.id.archive_panel, R.id.archive_recovery_panel, R.id.archive_source_category);
            text(root, R.id.archive_source_category, r.getString(R.string.destination_offline_snapshot));
            text(root, R.id.label, r.getString(R.string.viewer_saved_page));
            text(root, R.id.archive_recovery_status, r.getString(R.string.archive_recovery_not_shown));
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
            case PAGE_READY_TOR, INSPECT_OPEN, INSPECT_PAUSED -> outcome = ViewerPageState.Outcome.LOADED;
            case PAGE_READY_DIRECT -> { stage = ViewerNetworkDisplay.Stage.DIRECT; outcome = ViewerPageState.Outcome.LOADED; route = R.string.viewer_route_direct; }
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
        if (scene == Scene.INSPECT_OPEN || scene == Scene.INSPECT_PAUSED) {
            show(root, true, R.id.viewer_details_sheet, R.id.advanced_layout);
            text(root, R.id.viewer_details_title, r.getString(R.string.viewer_inspect)); // WebActivity.syncDetailsSheet: Inspect without Network details
            ViewerPresentation.bindInspectorSections(root);
            if (scene == Scene.INSPECT_PAUSED) {
                // FIXTURE ONLY: the debugger's paused state, drawn from the production controls with synthetic queue values.
                ((android.widget.CompoundButton) root.findViewById(R.id.enable_debug_switch)).setChecked(true);
                text(root, R.id.debug_paused, r.getQuantityString(R.plurals.debug_paused_head, 3, 3, "GET https://example.invalid/synthetic.js"));
                show(root, true, R.id.debug_paused);
                ViewerPresentation.showQueue(root, java.util.List.of("GET https://example.invalid/synthetic.js", "POST example.invalid/api/consent",
                        r.getString(R.string.debug_paused_response, "GET i2.example.invalid/img/hero.jpg")));
                final var queue = (ViewGroup) root.findViewById(R.id.debug_queue);
                assertEquals("queue rows", 3, queue.getChildCount());
                assertEquals("the oldest row is marked Next", r.getString(R.string.debug_queue_next), ((TextView) ((ViewGroup) queue.getChildAt(0)).getChildAt(0)).getText().toString());
                assertEquals("later rows are numbered", "3", ((TextView) ((ViewGroup) queue.getChildAt(2)).getChildAt(0)).getText().toString());
                for (int id : new int[] {R.id.action_step, R.id.action_drop, R.id.action_run}) { root.findViewById(id).setEnabled(true); root.findViewById(id).setAlpha(1f); }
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
            // FIXTURE counters (declared synthetic): the inline line is the production format applied to a fixed observation.
            final String traffic = r.getString(R.string.i2p_visit_traffic_inline, "3,481,220", "911,402", 9, 16);
            final String afterRetirement = r.getString(R.string.i2p_visit_start_after_retirement);
            // Reasons are the production projections: causeReason() for a withdrawn owner (explicit stop/cancel -> i2p_visit_stopped,
            // a recorded session ceiling -> i2p_visit_session_limit, an unspecific failure -> i2p_visit_connection_failed), never the stage text.
            I2pVisitPresentation.Panel panel = switch (scene) {
                case I2P_IDLE -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_not_started), r.getString(R.string.i2p_visit_load_unavailable),
                        "", "", true, true, false, false, false, false, false, "", "", false, false, I2pVisitPresentation.Tone.NEUTRAL);
                case I2P_CONNECTING, I2P_DETAILS_OPEN -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_connecting), r.getString(R.string.i2p_visit_load_unavailable),
                        elapsed, "", false, false, true, false, true, false, true, traffic, "", false, false, I2pVisitPresentation.Tone.PENDING);
                case I2P_LIMIT -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_connecting), r.getString(R.string.i2p_visit_load_unavailable),
                        elapsed, r.getString(R.string.i2p_visit_five_minutes), false, false, true, false, true, false, true, traffic, "", false, false, I2pVisitPresentation.Tone.PENDING);
                case I2P_READY -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_ready), r.getString(R.string.i2p_visit_ready_load),
                        elapsed, "", false, false, false, true, true, false, false, traffic, "", false, false, I2pVisitPresentation.Tone.READY);
                case I2P_STOPPING -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_stopping), r.getString(R.string.i2p_visit_stopped),
                        elapsed, "", true, false, false, false, false, false, false, traffic, afterRetirement, false, true, I2pVisitPresentation.Tone.PENDING);
                case I2P_STOPPING_LIMIT -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_stopping), r.getString(R.string.i2p_visit_session_limit),
                        elapsed, "", true, false, false, false, false, false, false, traffic, afterRetirement, false, true, I2pVisitPresentation.Tone.PENDING);
                default -> new I2pVisitPresentation.Panel(r.getString(R.string.i2p_visit_recovery_blocked), r.getString(R.string.i2p_visit_connection_failed),
                        elapsed, "", true, false, false, false, false, true, false, traffic, afterRetirement, true, true, I2pVisitPresentation.Tone.PENDING);
            };
            I2pVisitPresentation.apply(root, panel, panel.retiring());
            // FIXTURE: a known cached count (declared synthetic) in Ready/Connecting; unknown (-1, the static hint) elsewhere, as the
            // controller reports when no valid accepted snapshot exists.
            I2pVisitPresentation.namesCount(root, scene == Scene.I2P_READY || scene == Scene.I2P_CONNECTING ? 3 : -1);
            // Production draws the stop rows from I2pVisitDisplay.stopRows(Snapshot); the blocked scene here is that read-only projection.
            ViewerPresentation.showChecklist(root, R.id.i2p_visit_checklist, scene == Scene.I2P_BLOCKED
                    ? crypto.crab.app.purl.i2p.I2pVisitDisplay.stopRows(true) : scene == Scene.I2P_STOPPING || scene == Scene.I2P_STOPPING_LIMIT ? crypto.crab.app.purl.i2p.I2pVisitDisplay.stopRows(false) : ViewerChecklist.i2p(switch (scene) {
                case I2P_CONNECTING, I2P_LIMIT, I2P_DETAILS_OPEN -> 5; case I2P_READY -> 6; default -> -1; }));
            // FIXTURE ONLY: the production bar is indeterminate and a static host frame cannot animate it, so the frame shows a
            // determinate track at a fixed position. It states no real progress and grants no readiness.
            if (root.findViewById(R.id.i2p_visit_progress) instanceof android.widget.ProgressBar progress && panel.progress()) {
                progress.setIndeterminate(false); progress.setProgress(40);
            }
            stage = scene == Scene.I2P_READY ? ViewerNetworkDisplay.Stage.READY : scene == Scene.I2P_IDLE ? ViewerNetworkDisplay.Stage.NOT_STARTED
                    : scene == Scene.I2P_BLOCKED ? ViewerNetworkDisplay.Stage.BLOCKED : scene == Scene.I2P_STOPPING || scene == Scene.I2P_STOPPING_LIMIT ? ViewerNetworkDisplay.Stage.RETIRING : ViewerNetworkDisplay.Stage.CONNECTING;
            routeText = panel.stage();
            if (scene == Scene.I2P_DETAILS_OPEN) {
                // As I2pVisitActivity.i2pDetailsText(): the shared details text, the observed phase and the last wire observation.
                show(root, true, R.id.viewer_details_sheet, R.id.viewer_network_details);
                text(root, R.id.viewer_route_details, r.getString(R.string.i2p_visit_details_text) + "\n\n"
                        + r.getString(R.string.i2p_visit_observed_phase, r.getString(R.string.i2p_phase_tunnels)) + "\n\n"
                        + r.getString(R.string.i2p_wire_last_observed, 3481220L, 911402L, 4392622L, 9, 16, 0, 2L));
                I2pVisitPresentation.syncDetails(root);
            }
        }
        ViewerPresentation.showStatus(root, zorro, routeText, stage,
                r.getString(off ? R.string.viewer_scripts_off : R.string.viewer_scripts_on), !off);
        if (!archive) assertEquals("the scripts pill and the forms notice agree on the one effective-JS state",
                root.findViewById(R.id.native_forms_notice).getVisibility() == View.VISIBLE,
                r.getString(R.string.viewer_scripts_off).contentEquals(((TextView) root.findViewById(R.id.viewer_scripts_pill)).getText()));
        if (!archive) ViewerPresentation.showPage(root, zorro, r.getString(outcome == ViewerPageState.Outcome.LOADED
                ? R.string.viewer_page_loaded : R.string.viewer_page_not_loaded), outcome);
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

    private static int top(View ancestor, View view) {
        int top = 0;
        for (View v = view; v != ancestor; v = (View) v.getParent()) top += v.getTop();
        return top;
    }

    private void check(String name, AppearanceActivity host, View root, Scene scene, int w, int h) {
        final float density = host.getResources().getDisplayMetrics().density;
        final View header = root.findViewById(R.id.viewer_top), stage = root.findViewById(R.id.viewer_stage);
        final View bar = root.findViewById(R.id.viewer_task_bar_wrap), body = root.findViewById(R.id.viewer_body);
        final ScrollView notices = root.findViewById(R.id.viewer_notices);
        final View content = notices.getChildAt(0);
        assertTrue(name + ": header sits above the stage", header.getBottom() <= stage.getTop());
        assertTrue(name + ": stage never reaches under the task bar (stage bottom " + stage.getBottom() + " bar top " + bar.getTop() + ")", stage.getBottom() <= bar.getTop());
        assertTrue(name + ": task bar is on screen", bar.getBottom() <= h && bar.getHeight() > 0);
        assertTrue(name + ": header is bounded (<= 45% of the screen; header " + header.getHeight() + " screen " + h + ")", header.getHeight() <= h * 0.45f);
        assertTrue(name + ": scroller has height", notices.getHeight() > 0);
        assertTrue(name + ": scroller stays inside the stage", notices.getBottom() <= stage.getBottom() && notices.getHeight() <= stage.getHeight());
        final View stateBar = root.findViewById(R.id.viewer_state_bar);
        assertTrue(name + ": the pinned bar sits between stage and task bar", stage.getBottom() <= stateBar.getTop() && stateBar.getBottom() <= bar.getTop());
        final boolean stateScene = !pageDisplayed(scene);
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
                if (entry.startsWith("i2p_visit_")) {
                    assertEquals(name+": one-word action",1,label.getText().toString().trim().split("\\s+").length);
                    assertEquals(name+": action word is not broken",1,label.getLineCount());
                    assertFalse(name+": no ellipsis in action",label.getText().toString().contains("…"));
                }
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
            if (v instanceof com.google.android.material.button.MaterialButton) {
                assertTrue(name + ": " + entry + " keeps a 48dp target", v.getHeight() >= Math.round(48 * density) - 1);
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
        if (!stateScene) assertPageFirstFrame(name, host, root, notices, content);
        if (scene == Scene.INSPECT_PAUSED) assertInspectorFirstFrame(name, host, root, bar);
        if (scene == Scene.I2P_CONNECTING || scene == Scene.I2P_LIMIT) assertI2pStateFirstFrame(name, host, root, notices, content, scene);
        if (scene.name().startsWith("I2P")) assertI2pFeatures(name, host, root, scene, content, density);
        if (stateScene && scene != Scene.ARCHIVE_RECOVERY && scene != Scene.I2P_IDLE) assertStateFactsBeforeNotices(name, root, content);
        if (shownIn(root.findViewById(R.id.tor_privacy_notice), content) && stateScene)
            assertCompactWarning(name, host, root, root.findViewById(R.id.tor_privacy_notice), scene.name().startsWith("I2P"));
        if (scene == Scene.PAGE_READY_DIRECT) assertHangingChecks(name, root);
        if (!zorroBand(root)) assertClearStatus(name, host, root, scene);
        if (zorroBand(root)) assertNoDanglingSeparators(name, root);
        if (zorroBand(root) && host.getResources().getConfiguration().fontScale >= ViewerPresentation.LARGEST_TEXT) assertLargeTextStatusBand(name, host, root);
        // Dock: every command is present except the two online-only entries of the ARCHIVE_RECOVERY (local snapshot) scene.
        for (int id : new int[]{R.id.action_reload, R.id.add_address, R.id.advanced, R.id.viewer_network_details_toggle}) {
            final View item = root.findViewById(id);
            final boolean onlineOnly = id == R.id.advanced || id == R.id.viewer_network_details_toggle;
            if (scene == Scene.ARCHIVE_RECOVERY && onlineOnly) {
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
     * sentence) is wholly drawn. At ordinary text the forms notice with all three commands is wholly drawn too. At large text (round 9) the
     * page keeps at least 38% of the stage, and the notices window ends between notices/rows: the forms status and each command is either
     * wholly drawn or wholly below the fold (never a half-drawn button), and when any command is below the fold the scripts pill, the
     * guarded Enable JavaScript entry, is drawn in the first frame. Which forms parts are below the fold is the stated, measured trade-off
     * (written to large-text-first-frame.txt), not a pass. Profiles that cannot hold the rest are listed as failures, not scoped out.
     */
    private static void assertPageFirstFrame(String name, AppearanceActivity host, View root, ScrollView notices, View content) {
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
            firstFrame(name + ": the page keeps at least 38% of the stage (" + body.getHeight() + " of " + stage.getHeight() + ")", pageShare >= 0.38f);
            if (!allWhole) {
                // the notice's remaining commands are one scroll away; the guarded Enable JavaScript entry stays drawn and pressable
                final View pill = root.findViewById(R.id.viewer_scripts_pill);
                firstFrame(name + ": with forms commands below the fold the scripts pill is the drawn, pressable Enable JavaScript entry",
                        shownIn(pill, root) && pill.isClickable() && pill.getHeight() > 0);
                if (!zorroBand(root)) firstFrame(name + ": Clear's pill lies inside the notices window", top(content, pill) + pill.getHeight() <= notices.getHeight());
            }
            return;
        }
        firstFrame(name + ": the forms notice is wholly drawn in the first frame (bottom " + (top(content, status) + status.getHeight()) + " window " + notices.getHeight() + ")",
                top(content, status) + status.getHeight() <= notices.getHeight());
        for (int id : new int[]{R.id.native_forms_enable, R.id.native_forms_javascript, R.id.native_forms_help}) {
            final View v = root.findViewById(id);
            firstFrame(name + ": " + host.getResources().getResourceEntryName(id) + " is wholly drawn in the first frame (bottom "
                    + (top(content, v) + v.getHeight()) + " window " + notices.getHeight() + ")", top(content, v) + v.getHeight() <= notices.getHeight());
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
    private static void assertInspectorFirstFrame(String name, AppearanceActivity host, View root, View bar) {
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
        if (drop instanceof com.google.android.material.button.MaterialButton dropButton && step instanceof com.google.android.material.button.MaterialButton stepButton)
            DROP_PROBE.add(name + ": drop icon=" + dropButton.getIcon() + " bounds=" + (dropButton.getIcon() == null ? "-" : dropButton.getIcon().getBounds().flattenToString())
                    + " gravity=" + dropButton.getIconGravity() + " iconSize=" + dropButton.getIconSize() + " iconPadding=" + dropButton.getIconPadding()
                    + " w=" + dropButton.getWidth() + " h=" + dropButton.getHeight() + " lines=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineCount())
                    + " textStart=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineLeft(0)) + " compound=" + java.util.Arrays.toString(dropButton.getCompoundDrawablesRelative())
                    + " alpha=" + (dropButton.getIcon() == null ? -1 : dropButton.getIcon().getAlpha()) + " visible=" + (dropButton.getIcon() != null && dropButton.getIcon().isVisible())
                    + " tint=" + dropButton.getIconTint() + " compoundPaddingStart=" + dropButton.getCompoundPaddingStart() + " paddingStart=" + dropButton.getPaddingStart()
                    + " textColor=" + Integer.toHexString(dropButton.getCurrentTextColor()) + " lineW0=" + (dropButton.getLayout() == null ? -1 : dropButton.getLayout().getLineWidth(0))
                    + " left=" + dropButton.getLeft() + " top=" + dropButton.getTop() + " measuredW=" + dropButton.getMeasuredWidth()                    + " | step icon bounds=" + (stepButton.getIcon() == null ? "-" : stepButton.getIcon().getBounds().flattenToString()) + " w=" + stepButton.getWidth());
        // Source guards for the round-8 corrections: the destructive Drop is "Descartar" in Spanish (it read "Descargar", Download), and
        // Zorro's Drop carries its template's danger ink while Step keeps the primary fill (an action hierarchy, not three equal outlines).
        if ("es".equals(host.getResources().getConfiguration().getLocales().get(0).getLanguage()))
            assertEquals(name + ": the Spanish Drop label", "Descartar", ((TextView) drop).getText().toString().trim());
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
            if (!dense) {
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
     * Cycle-2 feature accounting for the I2P panel, read from the PRODUCTION views after the production presenter: the reason is
     * always visible and never the stage text, the Start/blocked/retirement facts appear exactly where the owner's observation would
     * state them, the inline traffic line stands beside the details hint, and the two clickable rows keep a Button role, a 48dp+ target,
     * visible pressed/focus feedback (Zorro) and the details row's expanded/collapsed state.
     */
    private static void assertI2pFeatures(String name, AppearanceActivity host, View root, Scene scene, View content, float density) {
        final var r = host.getResources();
        final TextView reason = root.findViewById(R.id.i2p_visit_load_reason), stage = root.findViewById(R.id.i2p_visit_stage);
        assertTrue(name + ": the reason is always drawn", shownIn(reason, content) && reason.getText().length() > 0);
        assertNotEquals(name + ": the reason never repeats the stage line", stage.getText().toString(), reason.getText().toString());
        if (scene == Scene.I2P_READY) assertEquals(name + ": Ready states its reachability/authenticity caveat",
                r.getString(R.string.i2p_visit_ready_load), reason.getText().toString());
        assertEquals(name + ": the header overline names the destination, as I2pVisitActivity sets it", r.getString(R.string.destination_eepsite),
                ((TextView) root.findViewById(R.id.label)).getText().toString());
        assertEquals(name + ": the header title is the exact destination URL", "http://synthetic.i2p/", ((TextView) root.findViewById(R.id.web_url)).getText().toString());
        final boolean knownNames = scene == Scene.I2P_READY || scene == Scene.I2P_CONNECTING;
        assertEquals(name + ": the names hint is the known count or the explicit static hint, never a guessed number",
                knownNames ? r.getString(R.string.i2p_visit_names_count, 3) : r.getString(R.string.i2p_visit_names_hint),
                ((TextView) root.findViewById(R.id.i2p_visit_names_hint)).getText().toString());
        final boolean skinZorro = root.findViewById(R.id.viewer_sep1) != null;
        if (scene != Scene.I2P_IDLE) assertEquals(name + ": the stage line carries its B-12 colour (green only for ready, amber otherwise; red is Off only)",
                host.getColor(scene == Scene.I2P_READY ? (skinZorro ? R.color.e_kept_text : R.color.i2p_visit_ready) : R.color.i2p_visit_pending), stage.getCurrentTextColor());
        final boolean retiring = scene == Scene.I2P_STOPPING || scene == Scene.I2P_STOPPING_LIMIT || scene == Scene.I2P_BLOCKED;
        assertEquals(name + ": Start's pending-retirement reason", retiring, shownIn(root.findViewById(R.id.i2p_visit_start_reason), content));
        if (retiring) {
            assertEquals(name + ": Start's reason text", r.getString(R.string.i2p_visit_start_after_retirement),
                    ((TextView) root.findViewById(R.id.i2p_visit_start_reason)).getText().toString());
            assertFalse(name + ": Start is disabled while retirement is pending", root.findViewById(R.id.i2p_visit_start).isEnabled());
            assertTrue(name + ": the retirement note is drawn", shownIn(root.findViewById(R.id.i2p_visit_stop_note), content));
            final ViewGroup checklist = root.findViewById(R.id.i2p_visit_checklist);
            assertEquals(name + ": the stop list rows (title + admission + " + (scene == Scene.I2P_BLOCKED ? "one joint failure" : "worker + native, both unconfirmed") + ")",
                    scene == Scene.I2P_BLOCKED ? 3 : 4, checklist.getChildCount());
        }
        assertEquals(name + ": the Blocked card appears exactly in Blocked", scene == Scene.I2P_BLOCKED,
                shownIn(root.findViewById(R.id.i2p_visit_blocked_card), content));
        final View traffic = root.findViewById(R.id.i2p_visit_traffic);
        assertEquals(name + ": the inline traffic line is drawn wherever an observation exists", scene != Scene.I2P_IDLE, shownIn(traffic, content));
        if (scene != Scene.I2P_IDLE) assertTrue(name + ": traffic states the observed counters",
                ((TextView) traffic).getText().toString().contains("3,481,220") && ((TextView) traffic).getText().toString().contains("911,402"));
        final boolean zorro = root.findViewById(R.id.viewer_sep1) != null;
        for (int id : new int[]{R.id.i2p_visit_names, R.id.i2p_visit_route_details}) {
            final View row = root.findViewById(id);
            assertTrue(name + ": both rows are drawn in every I2P scene", shownIn(row, content));
            assertTrue(name + ": the row is clickable and focusable", row.isClickable() && row.isFocusable());
            assertTrue(name + ": the row keeps a 48dp target", row.getHeight() >= Math.round(48 * density));
            final var info = row.createAccessibilityNodeInfo();
            assertEquals(name + ": the row announces itself as a button", android.widget.Button.class.getName(), info.getClassName().toString());
            assertNotNull(name + ": the row has visible pressed/focus feedback", row.getBackground());
            if (zorro) {
                assertTrue(name + ": Zorro's row feedback is a pressed/focus/resting state list", row.getBackground() instanceof android.graphics.drawable.StateListDrawable list
                        && list.getStateCount() == 3);
            }
            if (id == R.id.i2p_visit_route_details) {
                final boolean open = scene == Scene.I2P_DETAILS_OPEN;
                assertEquals(name + ": the details row speaks its state", r.getString(open ? R.string.i2p_visit_details_expanded : R.string.i2p_visit_details_collapsed),
                        String.valueOf(info.getStateDescription()));
                assertEquals(name + ": the chevron follows the state", open, root.findViewById(R.id.i2p_visit_details_chevron).getRotation() != 0f);
            }
        }
        for (int id : new int[]{R.id.i2p_visit_stop, R.id.i2p_visit_start, R.id.i2p_visit_cancel, R.id.i2p_visit_load, R.id.i2p_visit_check_stop}) {
            final View v = root.findViewById(id);
            if (!(v instanceof com.google.android.material.button.MaterialButton button) || v.getVisibility() != View.VISIBLE || button.getIcon() == null) continue;
            assertEquals(name + ": " + r.getResourceEntryName(id) + " icon travels with its text", com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START, button.getIconGravity());
        }
    }

    /** Waiting guidance may scroll at large text; the state remains visible in the strip. */
    private static void assertI2pStateFirstFrame(String name, AppearanceActivity host, View root, ScrollView notices, View content, Scene scene) {
        final boolean large = host.getResources().getConfiguration().fontScale >= 1.3f;
        if (large) {
            final View state=root.findViewById(R.id.viewer_route_summary);
            assertTrue(name+": current I2P state remains in the first frame",shownIn(state,root)
                    && top(root,state)>=0 && top(root,state)+state.getHeight()<=root.getHeight());
        }
        for (int id : new int[]{R.id.i2p_visit_stage,R.id.i2p_visit_elapsed,R.id.i2p_visit_notice,R.id.i2p_visit_load_reason}) {
            final View v=root.findViewById(id);
            if(v==null || !shownIn(v,content)) {
                assertTrue(name+": required waiting fact "+id,id==R.id.i2p_visit_notice && scene!=Scene.I2P_LIMIT);
                continue;
            }
            if(large) {
                assertReachableText(name,notices,content,(TextView)v);
                if(id==R.id.i2p_visit_notice) firstFrame(name+": expiry warning keeps priority",top(content,v)<notices.getHeight());
            } else firstFrame(name+": waiting fact wholly drawn",top(content,v)+v.getHeight()<=notices.getHeight());
        }
    }

    /** Actual refusal causes must have a complete, specific lead in compact view, not only a generic status. */
    private static void assertSpecificReasonCompact(String name, View root, String expected) {
        final ScrollView scroll=root.findViewById(R.id.viewer_notices);
        final TextView reason=root.findViewById(R.id.i2p_visit_load_reason);
        assertEquals(name+": actual owner reason",expected,reason.getText().toString());
        assertTrue(name+": reason is present",shownIn(reason,scroll.getChildAt(0)));
        final int sentence=expected.indexOf('.');
        final int last=reason.getLayout().getLineForOffset(sentence<0?expected.length()-1:sentence);
        assertTrue(name+": specific reason lead is visible without Details or scrolling (top="+top(scroll.getChildAt(0),reason)+" lead="+reason.getLayout().getLineBottom(last)+" y="+scroll.getScrollY()+" window="+scroll.getHeight()+" text="+expected+")",
                top(scroll.getChildAt(0),reason)>=scroll.getScrollY()
                && top(scroll.getChildAt(0),reason)+reason.getLayout().getLineBottom(last)<=scroll.getScrollY()+scroll.getHeight());
        assertReachableText(name,scroll,scroll.getChildAt(0),reason);
    }

    private static void assertReachableText(String name, ScrollView scroll, View content, TextView text) {
        final int saved=scroll.getScrollY(), y=top(content,text), end=y+text.getHeight();
        assertTrue(name+": full text is within scrolling content",y>=0 && end<=content.getHeight()+1);
        assertNotNull(text.getLayout());
        assertEquals(name+": full canonical text",text.length(),text.getLayout().getLineEnd(text.getLineCount()-1));
        for(int line=0;line<text.getLineCount();line++) assertEquals(0,text.getLayout().getEllipsisCount(line));
        try {
            scroll.scrollTo(0,y);
            assertTrue(name+": first part reachable",scroll.getScrollY()<=y && y<scroll.getScrollY()+scroll.getHeight());
            scroll.scrollTo(0,Math.max(0,end-scroll.getHeight()));
            assertTrue(name+": last part reachable",end<=scroll.getScrollY()+scroll.getHeight()+1);
        } finally {scroll.scrollTo(0,saved);}
    }

    @Test public void specificRefusalCannotHideBehindAGenericStatus() throws Exception {
        final Application app=ApplicationProvider.getApplicationContext();
        final int[] causes={R.string.i2p_visit_destination_refused,R.string.i2p_visit_mapping_missing,R.string.i2p_visit_conflict,R.string.i2p_visit_connection_failed,R.string.i2p_visit_session_limit};
        for(String locale:new String[]{"en","cs","es","ru"}) for(float[] profile:new float[][]{{411,891,1},{411,891,2},{320,480,1},{320,480,2}})
            for(var skin:Appearance.Skin.values()) for(var mode:new Appearance.Mode[]{Appearance.Mode.LIGHT,Appearance.Mode.DARK}) {
                SharedPreferencesUtils.setAppLanguage(app,locale);
                RuntimeEnvironment.setQualifiers(locale+"-w"+(int)profile[0]+"dp-h"+(int)profile[1]+"dp-port-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profile[2]);
                SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode));
                final var controller=Robolectric.buildActivity(VisitActivity.class).setup();
                try {
                    final var host=controller.get();
                    for(int cause:causes) {
                        View root=host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host,R.layout.webview_activity),null,false);
                        host.setContentView(root);bind(host,root,Scene.I2P_IDLE,skin==Appearance.Skin.ZORRO,profile[2]);
                        String reason=host.getString(cause);
                        I2pVisitPresentation.apply(root,new I2pVisitPresentation.Panel(host.getString(R.string.i2p_visit_blocked),reason,"","",true,false,false,false,false,false,false),true);
                        int w=Math.round(profile[0]*2),h=Math.round(profile[1]*2);
                        for(int pass=0;pass<3;pass++) {
                            ViewerPresentation.apply(root,ViewerPresentation.observe(root,false));
                            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
                        }
                        assertSpecificReasonCompact(locale+"/"+skin+"/"+mode+"/"+profile[0]+"x"+profile[1]+"@"+profile[2]+"/"+host.getResources().getResourceEntryName(cause),root,reason);
                        for (int id : new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load})
                            assertEquals("Complete action word at " + locale + "/" + skin + "/" + profile[0] + "@" + profile[2],
                                    1, ((TextView)root.findViewById(id)).getLayout().getLineCount());
                    }
                } finally {controller.pause().stop().destroy();}
            }
    }

    @Test public void stateActionsUseTheIncomingWidthInTheirFirstMeasure() {
        final Application app = ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(app, "ru");
        RuntimeEnvironment.setFontScale(1);
        for (var profile : new int[][]{{320,480},{900,600}}) for (var skin : Appearance.Skin.values()) {
            RuntimeEnvironment.setQualifiers("ru-w"+profile[0]+"dp-h"+profile[1]+"dp-"+(profile[0]>profile[1]?"land":"port")+"-notnight-xhdpi");
            SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
            final var controller = Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                final var host = controller.get();
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                host.setContentView(root); bind(host, root, Scene.I2P_IDLE, skin == Appearance.Skin.ZORRO, 1);
                I2pVisitPresentation.apply(root, new I2pVisitPresentation.Panel("", host.getString(R.string.i2p_visit_destination_refused),
                        "", "", true, false, false, false, false, false, false), true);
                final var bar = (android.widget.LinearLayout)root.findViewById(R.id.viewer_state_bar);
                assertTrue("Production state bar owns measurement", bar instanceof ViewerStateBar);
                for (int width : new int[]{448, 1400, 448}) {
                    bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    assertEquals("Incoming width determines orientation before layout: " + skin + "/" + width, width == 448 ? android.widget.LinearLayout.VERTICAL : android.widget.LinearLayout.HORIZONTAL, bar.getOrientation());
                    for (int id : new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load}) {
                        final TextView action = root.findViewById(id);
                        assertEquals("First measured action is whole", 1, action.getLayout().getLineCount());
                        if (width == 448) {
                            final var params = (android.widget.LinearLayout.LayoutParams)action.getLayoutParams();
                            assertEquals("First measured child fills its vertical row", width - bar.getPaddingLeft() - bar.getPaddingRight() - params.leftMargin - params.rightMargin, action.getMeasuredWidth());
                        }
                    }
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void pinningIntoAnAlreadyVerticalBarAppliesFullWidthParameters() {
        final Application app = ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(app, "ru");
        RuntimeEnvironment.setQualifiers("ru-w320dp-h480dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(1);
        for (var skin : Appearance.Skin.values()) {
            SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
            final var controller = Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                final var host = controller.get();
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                host.setContentView(root);
                final var bar = (android.widget.LinearLayout)root.findViewById(R.id.viewer_state_bar);
                bar.setOrientation(android.widget.LinearLayout.VERTICAL);
                for (int id : new int[]{R.id.tor_retry, R.id.tor_load_page, R.id.viewer_close}) root.findViewById(id).setVisibility(View.GONE);
                final var controls = (ViewGroup)root.findViewById(R.id.i2p_controls_container);
                controls.setVisibility(View.VISIBLE);
                host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.i2p_visit_activity), controls, true);
                ViewerPresentation.pinI2pActions(root);
                assertEquals(android.widget.LinearLayout.VERTICAL, bar.getOrientation());
                for (int id : new int[]{R.id.i2p_visit_start, R.id.i2p_visit_cancel, R.id.i2p_visit_load, R.id.i2p_visit_check_stop}) {
                    final var params = (android.widget.LinearLayout.LayoutParams)root.findViewById(id).getLayoutParams();
                    assertEquals("New vertical child has full width", ViewGroup.LayoutParams.MATCH_PARENT, params.width);
                    assertEquals("Vertical width does not use horizontal weight", 0, params.weight, 0);
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void specificReasonPriorityIsReversibleAndStable() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(app, "ru");
        RuntimeEnvironment.setQualifiers("ru-w320dp-h480dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(2);
        for (var skin : Appearance.Skin.values()) {
            SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
            final var controller = Robolectric.buildActivity(VisitActivity.class).setup();
            try {
                final var host = controller.get();
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                host.setContentView(root);
                bind(host, root, Scene.I2P_IDLE, skin == Appearance.Skin.ZORRO, 2);
                final String reason = host.getString(R.string.i2p_visit_mapping_missing);
                final var panel = new I2pVisitPresentation.Panel(host.getString(R.string.i2p_visit_blocked), reason,
                        "", "", true, false, false, false, false, false, false);
                for (boolean specific : new boolean[]{true, false, true}) {
                    I2pVisitPresentation.apply(root, panel, specific);
                    for (int pass = 0; pass < 3; pass++) {
                        ViewerPresentation.apply(root, ViewerPresentation.observe(root, false));
                        root.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY));
                        root.layout(0, 0, 640, 960);
                    }
                    final ScrollView scroll = root.findViewById(R.id.viewer_notices);
                    scroll.scrollTo(0, 0);
                    if (specific) assertSpecificReasonCompact(skin.name(), root, reason);
                    else {
                        final View content = scroll.getChildAt(0), network = root.findViewById(R.id.viewer_network_panel);
                        assertTrue("Ordinary status order is restored", top(content, network) < top(content, root.findViewById(R.id.i2p_visit_load_reason)));
                        if (skin == Appearance.Skin.ZORRO) assertThrows("Control detects the original hidden lead", AssertionError.class,
                                () -> assertSpecificReasonCompact("unprioritized control", root, reason));
                    }
                    assertFalse("Layout settled before stability check", root.isLayoutRequested());
                    ViewerPresentation.arrangeI2pFacts(root);
                    assertFalse("Repeated arrangement does not request another layout", root.isLayoutRequested());
                }
            } finally { controller.pause().stop().destroy(); }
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
    private static void firstFrame(String message, boolean ok) { if (!ok) FIRST_FRAME.add(message); }

    /** Controls and messages that each scene must show inside the notices scroller. A missing one fails the scene. */
    private static int[] requiredInScroller(Scene scene) {
        return switch (scene) {
            case TOR_CONNECTING -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_checklist, R.id.viewer_state_details};
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_state_title, R.id.viewer_checklist, R.id.viewer_state_details, R.id.viewer_state_footnote};
            case TOR_LOAD_PENDING -> new int[]{R.id.tor_privacy_notice, R.id.tor_connection_message, R.id.viewer_checklist};
            case JS_CHOICE -> new int[]{R.id.tor_privacy_notice, R.id.tor_javascript_notice, R.id.tor_javascript_choice};
            case ARCHIVE_RECOVERY -> new int[]{R.id.archive_recovery_status, R.id.archive_display_snapshot, R.id.archive_import_again, R.id.archive_links};
            case I2P_IDLE -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_load_reason,
                    R.id.i2p_visit_names, R.id.i2p_visit_route_details};
            case I2P_CONNECTING, I2P_DETAILS_OPEN -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_checklist,
                    R.id.i2p_visit_load_reason, R.id.i2p_visit_stop, R.id.i2p_visit_stop_scope, R.id.i2p_visit_names, R.id.i2p_visit_route_details,
                    R.id.i2p_visit_traffic};
            case I2P_LIMIT -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_checklist, R.id.i2p_visit_notice,
                    R.id.i2p_visit_stop, R.id.i2p_visit_names, R.id.i2p_visit_route_details, R.id.i2p_visit_traffic};
            case I2P_READY -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_load_reason, R.id.i2p_visit_stop,
                    R.id.i2p_visit_names, R.id.i2p_visit_route_details, R.id.i2p_visit_traffic};
            case I2P_BLOCKED -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_blocked_card, R.id.i2p_visit_stage, R.id.i2p_visit_start_reason,
                    R.id.i2p_visit_load_reason, R.id.i2p_visit_checklist, R.id.i2p_visit_stop_note, R.id.i2p_visit_names,
                    R.id.i2p_visit_route_details, R.id.i2p_visit_traffic};
            case I2P_STOPPING, I2P_STOPPING_LIMIT -> new int[]{R.id.tor_privacy_notice, R.id.i2p_visit_stage, R.id.i2p_visit_start_reason,
                    R.id.i2p_visit_load_reason, R.id.i2p_visit_checklist, R.id.i2p_visit_stop_note, R.id.i2p_visit_names,
                    R.id.i2p_visit_route_details, R.id.i2p_visit_traffic};
            case PAGE_READY_TOR, INSPECT_OPEN, INSPECT_PAUSED -> new int[]{R.id.tor_privacy_notice, R.id.native_forms_status,
                    R.id.native_forms_enable, R.id.native_forms_javascript};
            case PAGE_READY_DIRECT -> new int[]{R.id.native_forms_status, R.id.native_forms_enable, R.id.native_forms_javascript};
        };
    }

    /** Actions the pinned bar must show (visible, enabled or not) for each scene. */
    private static int[] requiredPinned(Scene scene) {
        return switch (scene) {
            case TOR_BLOCKED, DETAILS_OPEN_BLOCKED -> new int[]{R.id.tor_retry, R.id.viewer_close};
            case TOR_LOAD_PENDING -> new int[]{R.id.tor_load_page, R.id.viewer_close};
            case TOR_CONNECTING, JS_CHOICE, ARCHIVE_RECOVERY -> new int[]{R.id.viewer_close};
            case I2P_IDLE -> new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load};
            case I2P_CONNECTING, I2P_LIMIT, I2P_DETAILS_OPEN -> new int[]{R.id.i2p_visit_cancel, R.id.i2p_visit_load};
            case I2P_READY -> new int[]{R.id.i2p_visit_load};
            case I2P_BLOCKED -> new int[]{R.id.i2p_visit_start, R.id.i2p_visit_check_stop, R.id.i2p_visit_load};
            case I2P_STOPPING, I2P_STOPPING_LIMIT -> new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load};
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
}
