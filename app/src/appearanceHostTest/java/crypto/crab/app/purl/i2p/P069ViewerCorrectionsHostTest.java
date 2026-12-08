package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.TorBrowserContainment;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.util.ReflectionHelpers;

/**
 * Android widgets and real activity/viewer callbacks with controlled transport, provider and page observations.
 * The shadowed controller and lease never create a worker, broker or request.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class,
        instrumentedPackages = {"crypto.crab.app.purl.i2p.I2pController",
                "crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator",
                "crypto.crab.app.purl.ui.web.TorBrowserContainment"},
        shadows = {P069ViewerCorrectionsHostTest.ControlledContainment.class,
                P069ViewerCorrectionsHostTest.ControlledController.class,
                P069ViewerCorrectionsHostTest.ControlledRoute.class,
                P069ViewerCorrectionsHostTest.ControlledProxy.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class P069ViewerCorrectionsHostTest {
    private static final int WIDTH = 822, HEIGHT = 1782;
    private static final String I2P = "http://demo.i2p/exact?x=1&x=2#raw";
    private static final InetSocketAddress ENDPOINT = new InetSocketAddress(InetAddress.getLoopbackAddress(), 11401);
    private static Fixture input;
    private static boolean supportsScripts;
    private Object providerStartup;
    private Object previousProviderState;

    @Before public void useReadyProviderFixture() {
        // This suite controls the renderer capabilities and route. The real provider startup is device-tested.
        final Class<?> startup = ReflectionHelpers.loadClass(WebActivity.class.getClassLoader(),
                "crypto.crab.app.purl.ui.web.ViewerProviderStartup");
        providerStartup = ReflectionHelpers.getStaticField(startup, "PROCESS");
        previousProviderState = ReflectionHelpers.getField(providerStartup, "state");
        for (Object state : previousProviderState.getClass().getEnumConstants()) {
            if ("READY".equals(state.toString())) ReflectionHelpers.setField(providerStartup, "state", state);
        }
    }

    @After public void restoreProviderFixture() {
        if (providerStartup != null) ReflectionHelpers.setField(providerStartup, "state", previousProviderState);
    }

    @Test public void rendererInvalidationRefreshesTheOpenFormsSheet() throws Exception {
        forEachProfile(profile -> {
            try (var visit = openI2p(true, false)) {
                final I2pVisitActivity activity = visit.get();
                Dialog sheet = openScriptOptions(activity);
                click(sheet.findViewById(R.id.i2p_connection_forms_action));
                click(((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE));
                input.prepare(activity);
                input.grant();

                sheet = openScriptOptions(activity);
                assertText(activity, R.string.native_forms_enabled, sheet.findViewById(R.id.i2p_connection_forms_state));
                final View oldAction = sheet.findViewById(R.id.i2p_connection_forms_action);
                assertTrue(label(oldAction).contains(activity.getString(R.string.native_forms_disable)));
                capture(profile, "forms-enabled", activity, sheet);
                input.retire(I2pGenerationOwner.Retirement.STOPPING);
                input.callback.refused(NativeFormProxyCoordinator.Failure.STALE);
                assertSame(sheet, ShadowDialog.getLatestDialog());
                assertTrue(sheet.isShowing());
                assertNull(activity.findViewById(R.id.activity_web_view));
                assertText(activity, R.string.native_forms_connection_unavailable, sheet.findViewById(R.id.i2p_connection_forms_state));
                assertNull(oldAction.getParent());
                oldAction.performClick();
                final View action = sheet.findViewById(R.id.i2p_connection_forms_action);
                assertTrue(label(action).contains(activity.getString(R.string.native_forms_retry)));
                assertFalse(action.isEnabled());
                assertNoLoad(activity);
                capture(profile, "forms-route-lost", activity, sheet);
            }
        });
    }

    @Test public void unsupportedScriptsExplainRefusalFromOptionsAndStrip() throws Exception {
        forEachProfile(profile -> {
            try (var visit = openI2p(false, true)) {
                final I2pVisitActivity activity = visit.get();
                final Dialog options = openScriptOptions(activity);
                assertUnavailable(activity, options);
                capture(profile, "scripts-unavailable", activity, options);
                click(options.findViewById(R.id.i2p_connection_close));
                final RecyclerView strip = activity.findViewById(R.id.private_viewer_status_strip);
                strip.scrollBy(WIDTH, 0);
                layout(screen(activity));
                final View status = strip.findViewById(R.id.private_viewer_scripts_status);
                assertActionLabel(status, activity.getString(R.string.enable_javascript));
                click(status);
                final Dialog fromStrip = ShadowDialog.getLatestDialog();
                assertUnavailable(activity, fromStrip);
                activity.findViewById(R.id.native_forms_javascript).performClick();
                assertSame(fromStrip, ShadowDialog.getLatestDialog());
                assertNull(ShadowToast.getTextOfLatestToast());
                click(fromStrip.findViewById(R.id.i2p_connection_forms_action));
                final var consent = (AlertDialog) ShadowDialog.getLatestDialog();
                assertTrue(consent.isShowing());
                click(consent.getButton(AlertDialog.BUTTON_NEGATIVE));
                assertNoLoad(activity);
            }
        });
    }

    @Test public void leaseGrantUpdatesOptionsAndPrivacyInPlace() throws Exception {
        forEachProfile(profile -> {
            for (boolean privacy : new boolean[]{false, true}) {
                try (var visit = openI2p(true, true)) {
                    final I2pVisitActivity activity = visit.get();
                    input.prepare(activity);
                    final String prefix;
                    final Dialog sheet;
                    if (privacy) {
                        prefix = "privacy";
                        click(activity.findViewById(R.id.i2p_connection_privacy));
                        sheet = ShadowDialog.getLatestDialog();
                        assertText(activity, R.string.i2p_javascript_next_document,
                                sheet.findViewById(R.id.i2p_connection_script_notice));
                    } else {
                        prefix = "options";
                        click(activity.findViewById(R.id.i2p_connection_options));
                        sheet = ShadowDialog.getLatestDialog();
                        assertTrue(label(sheet.findViewById(R.id.i2p_connection_scripts))
                                .contains(activity.getString(R.string.viewer_scripts_off)));
                    }
                    capture(profile, prefix + "-awaiting-lease", activity, sheet);
                    input.grant();
                    assertSame(sheet, ShadowDialog.getLatestDialog());
                    assertTrue(sheet.isShowing());
                    assertTrue(activity.<WebView>findViewById(R.id.activity_web_view).getSettings().getJavaScriptEnabled());
                    if (privacy) {
                        final TextView notice = sheet.findViewById(R.id.i2p_connection_script_notice);
                        assertText(activity, R.string.i2p_javascript_reduced_protection, notice);
                        assertEquals(notice.getText().toString(), notice.createAccessibilityNodeInfo().getText().toString());
                    } else {
                        assertTrue(label(sheet.findViewById(R.id.i2p_connection_scripts))
                                .contains(activity.getString(R.string.viewer_scripts_on)));
                    }
                    assertNoLoad(activity);
                    capture(profile, prefix + "-lease-granted", activity, sheet);
                }
            }
        });
    }

    @Test public void retirementUsesAmberUntilVerifiedOff() throws Exception {
        forEachProfile(profile -> {
            try (var visit = openI2p(true, false)) {
                final I2pVisitActivity activity = visit.get();
                input.prepare(activity);
                for (var state : new I2pGenerationOwner.Retirement[]{I2pGenerationOwner.Retirement.STOPPING,
                        I2pGenerationOwner.Retirement.BLOCKED, I2pGenerationOwner.Retirement.COMPLETE}) {
                    input.retire(state);
                    input.display();
                    layout(screen(activity));
                    final var route = activity.<TextView>findViewById(R.id.private_viewer_route_status);
                    final int caption = switch (state) {
                        case STOPPING -> R.string.i2p_visit_stopping;
                        case BLOCKED -> R.string.i2p_visit_recovery_blocked;
                        case COMPLETE -> R.string.i2p_visit_off;
                        default -> throw new AssertionError(state);
                    };
                    assertEquals(activity.getString(caption).substring(2), route.getText().toString());
                    assertEquals(route.getText().toString(), route.getContentDescription());
                    final int color = state == I2pGenerationOwner.Retirement.COMPLETE
                            ? profile.zorro() ? R.color.e_route_blocked : R.color.b_error
                            : profile.zorro() ? R.color.e_route_pending : R.color.b_warn;
                    assertDot(activity.getColor(color), route.getCompoundDrawablesRelative()[0]);
                    capture(profile, "retirement-" + state.name().toLowerCase(Locale.ROOT), activity, null);
                }
                assertNoLoad(activity);
            }
        });
    }

    @Test public void explicitFirstLoadUsesCurrentScriptSettingAndShowsReadyQualification() throws Exception {
        forEachProfile(profile -> {
            for (boolean scripts : new boolean[]{false, true}) {
                try (var visit = openI2p(true, scripts)) {
                    final I2pVisitActivity activity = visit.get();
                    input.prepare(activity);
                    input.grant();
                    assertNoLoad(activity);
                    final View notice = activity.findViewById(R.id.request_body_inspection_notice);
                    assertFalse(notice.isShown());
                    assertText(activity, R.string.i2p_visit_ready_load, activity.findViewById(R.id.i2p_connection_guide));
                    if (!scripts) capture(profile, "ready-before-load", activity, null);
                    click(activity.findViewById(R.id.i2p_visit_load));
                    assertEquals(1, input.loads);
                    assertEquals(I2P, Shadows.shadowOf(activity.<WebView>findViewById(R.id.activity_web_view)).getLastLoadedUrl());
                    assertTrue(text(activity.findViewById(R.id.viewer_page_summary))
                            .contains(activity.getString(R.string.viewer_page_loading).substring(2)));
                    assertEquals(!scripts, notice.isShown());
                    final String prefix = scripts ? "scripts-on" : "scripts-off";
                    capture(profile, prefix + "-loading", activity, null);
                    input.observePageLoaded();
                    assertEquals(!scripts, notice.isShown());
                    assertTrue(text(activity.findViewById(R.id.viewer_page_summary))
                            .contains(activity.getString(R.string.viewer_page_loaded).substring(2)));
                    assertEquals(1, input.loads);
                    capture(profile, prefix + "-loaded", activity, null);
                }
            }
        });
    }

    @Test public void torDetailsActionTracksTheExpandedState() throws Exception {
        forEachProfile(profile -> {
            final Application app = ApplicationProvider.getApplicationContext();
            SharedPreferencesUtils.setAppUseTor(app, true);
            SharedPreferencesUtils.setAppUseJavascript(app, false);
            final var intent = new Intent(app, OfflineTorViewer.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "https://example.invalid/exact");
            try (var visit = Robolectric.buildActivity(OfflineTorViewer.class, intent).setup()) {
                final WebActivity activity = visit.get();
                final boolean shortcut = profile.zorro() && profile.scale == 200;
                final int actionId = shortcut ? R.id.private_viewer_route_status : R.id.viewer_network_details_toggle;
                for (boolean expanded : new boolean[]{false, true, false}) {
                    layout(screen(activity));
                    final View action = activity.findViewById(actionId);
                    final String description = activity.getString(expanded
                            ? R.string.viewer_network_details_hide : R.string.viewer_network_details);
                    if (shortcut) assertActionLabel(action, description);
                    else assertEquals(description, action.getContentDescription());
                    assertEquals(expanded, activity.findViewById(R.id.viewer_network_details).isShown());
                    assertNoLoad(activity);
                    if (expanded) capture(profile, "tor-details-open", activity, null);
                    else capture(profile, "tor-details-closed", activity, null);
                    click(action);
                }
            }
        });
    }

    public static final class OfflineTorViewer extends WebActivity {
        @Override protected boolean initialNavigationAllowed() { return false; }
        @Override protected boolean shouldStartTor() { return false; }
    }

    @Implements(value = TorBrowserContainment.class, isInAndroidSdk = false)
    public static class ControlledContainment {
        @Implementation protected static boolean install(WebView view) { return supportsScripts; }
    }

    @Implements(value = I2pController.class, isInAndroidSdk = false)
    public static class ControlledController {
        @Implementation protected NativeRouteIdentity readyIdentity(I2pController.Preparation value,
                I2pPreparationAdmission.Owner owner, Activity activity) {
            assertSame(input.preparation, value);
            return input.identity;
        }
        @Implementation protected I2pController.RendererRoute acquireRenderer(I2pController.Preparation value,
                I2pPreparationAdmission.Owner owner, Activity activity, WebView view, String initialUrl,
                I2pController.RendererCallback callback) {
            assertSame(input.preparation, value);
            assertNull(initialUrl);
            assertNull(input.callback);
            input.callback = callback;
            input.route = ReflectionHelpers.callConstructor(I2pController.RendererRoute.class,
                    from(I2pController.Preparation.class, value), from(WebView.class, view),
                    from(I2pGenerationOwner.Session.class, value.owner.initialSession()),
                    from(I2pController.RendererCallback.class, callback),
                    from(I2pPreparationAdmission.Owner.class, owner), from(Object.class, activity));
            return input.route;
        }
        @Implementation protected I2pGenerationOwner.Snapshot preparationSnapshot(I2pController.Preparation value) {
            return value == null ? null : input.snapshot;
        }
        @Implementation protected boolean releaseRendererAfterDestroy(I2pController.RendererRoute route) {
            assertSame(input.route, route);
            input.current = false;
            return true;
        }
        @Implementation protected String consumeLoad(I2pController.RendererRoute route, String exactUrl) {
            assertSame(input.route, route);
            assertTrue(input.current);
            assertEquals(I2P, exactUrl);
            input.loads++;
            return exactUrl;
        }
    }

    @Implements(value = I2pController.RendererRoute.class, isInAndroidSdk = false)
    public static class ControlledRoute {
        @Implementation protected boolean isCurrent() { return input.current; }
        @Implementation protected boolean admits(String exactUrl) { return input.current && I2P.equals(exactUrl); }
    }

    @Implements(value = NativeFormProxyCoordinator.class, isInAndroidSdk = false)
    public static class ControlledProxy {
        @Implementation protected boolean isRouteReady(Object owner, NativeFormProxyCoordinator.RouteLease lease) {
            return lease == input.lease && lease.isCurrent();
        }
    }

    private static final class Fixture {
        final NativeRouteIdentity identity = NativeRouteIdentity.i2p(new Object(), 1, ENDPOINT);
        I2pVisitActivity activity;
        I2pController.Preparation preparation;
        I2pController.RendererCallback callback;
        I2pController.RendererRoute route;
        I2pGenerationOwner.Snapshot snapshot;
        NativeFormProxyCoordinator.RouteLease lease;
        boolean current;
        int loads;

        void prepare(I2pVisitActivity activity) {
            this.activity = activity;
            final var facts = new I2pParentAdmissionFacts();
            final var registration = facts.start(true, true);
            final var network = new Object();
            final var yes = I2pParentAdmissionFacts.Signal.YES;
            facts.created(registration, activity);
            facts.started(registration, activity);
            facts.device(registration, yes, yes);
            facts.available(registration, network);
            facts.capabilities(registration, network, yes, yes, yes, yes);
            facts.blocked(registration, network, false);
            preparation = new I2pController.Preparation(activity, SystemClock.elapsedRealtime(),
                    new I2pRoutePolicy(1, Map.of()), facts.snapshot(), null, state -> { });
            preparation.observedStage = "engine-route-ready";
            snapshot = preparation.owner.snapshot();
            ReflectionHelpers.setField(activity, "preparation", preparation);
            ReflectionHelpers.setField(activity, "ownership", preparation.admission.initialOwner());
            ReflectionHelpers.callInstanceMethod(activity, "refreshI2pRoute");
            assertNotNull(callback);
        }

        void grant() throws Exception {
            current = true;
            final Class<?> tokenType = Class.forName("crypto.crab.app.purl.ui.web.NativeRouteRuntime$Token");
            final Object token = ReflectionHelpers.callConstructor(tokenType,
                    from(NativeRouteIdentity.class, identity), from(BooleanSupplier.class, () -> current));
            ReflectionHelpers.setField(token, "endpoint", ENDPOINT);
            final var constructor = NativeFormProxyCoordinator.RouteLease.class.getDeclaredConstructor(tokenType);
            constructor.setAccessible(true);
            lease = constructor.newInstance(token);
            ReflectionHelpers.setField(route, "lease", lease);
            callback.ready(route);
            settle();
        }

        void retire(I2pGenerationOwner.Retirement state) {
            current = false;
            snapshot = ReflectionHelpers.callConstructor(I2pGenerationOwner.Snapshot.class,
                    from(I2pGenerationOwner.Cause.class, I2pGenerationOwner.Cause.NETWORK_CHANGED),
                    from(I2pGenerationOwner.Retirement.class, state),
                    from(I2pGenerationDeadlines.Snapshot.class, snapshot.deadlines),
                    from(I2pGenerationOwner.FirstReady.class, snapshot.firstReady),
                    from(I2pWireTerminalRecord.Reason.class, null),
                    from(I2pGenerationOwner.WireObservation.class, null));
        }

        void display() {
            ReflectionHelpers.callInstanceMethod(activity, "render", from(I2pGenerationOwner.Snapshot.class, snapshot));
        }

        void observePageLoaded() {
            final Object navigation = ReflectionHelpers.getField(activity, "redirectCookieNotices");
            final Object token = ReflectionHelpers.callInstanceMethod(navigation, "requestStarted",
                    from(String.class, I2P), from(boolean.class, true), from(boolean.class, false));
            final Object page = ReflectionHelpers.getField(activity, "displayedPage");
            @SuppressWarnings("unchecked") final Class<Object> tokenType = (Class<Object>) token.getClass();
            ReflectionHelpers.callInstanceMethod(page, "request", from(tokenType, token), from(String.class, I2P));
            ReflectionHelpers.callInstanceMethod(page, "response", from(tokenType, token), from(int.class, 200));
            ReflectionHelpers.callInstanceMethod(page, "finished", from(String.class, I2P));
            ReflectionHelpers.callInstanceMethod(activity, "updatePageDisplay");
        }
    }

    private static ActivityController<I2pVisitActivity> openI2p(boolean supported, boolean scripts) {
        final Application app = ApplicationProvider.getApplicationContext();
        supportsScripts = supported;
        input = new Fixture();
        SharedPreferencesUtils.setAppUseTor(app, false);
        SharedPreferencesUtils.setAppUseJavascript(app, scripts);
        final var visit = Robolectric.buildActivity(I2pVisitActivity.class, new Intent(app, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, I2P)).setup();
        if (visit.get().findViewById(R.id.i2p_visit_start) == null) {
            // The host fixture has no Android swap chain. Drive the same completed shell turn.
            visit.get().onWindowFocusChanged(true);
            final long epoch = ReflectionHelpers.getField(visit.get(), "preparationFrameEpoch");
            ReflectionHelpers.callInstanceMethod(visit.get(), "mountPreparationControls", from(long.class, epoch));
        }
        if (supported && scripts) {
            final AlertDialog choice = ReflectionHelpers.getField(visit.get(), "torJavaScriptDialog");
            assertNotNull(choice);
            click(choice.getButton(AlertDialog.BUTTON_NEGATIVE));
        }
        layout(screen(visit.get()));
        return visit;
    }

    private static Dialog openScriptOptions(I2pVisitActivity activity) {
        click(activity.findViewById(R.id.i2p_connection_options));
        final Dialog sheet = ShadowDialog.getLatestDialog();
        click(sheet.findViewById(R.id.i2p_connection_scripts));
        return sheet;
    }

    private static void assertUnavailable(I2pVisitActivity activity, Dialog sheet) {
        assertTrue(sheet.isShowing());
        assertNull(sheet.findViewById(R.id.i2p_connection_script_action));
        assertText(activity, R.string.i2p_javascript_unavailable, sheet.findViewById(R.id.i2p_connection_script_notice));
        final View forms = sheet.findViewById(R.id.i2p_connection_forms_action);
        assertTrue(forms.isShown());
        assertTrue(forms.isEnabled());
        assertFalse(activity.<WebView>findViewById(R.id.activity_web_view).getSettings().getJavaScriptEnabled());
    }

    private static void assertNoLoad(Activity activity) {
        assertEquals(0, input.loads);
        assertEquals("0", text(activity.findViewById(R.id.request_counter_value)));
    }

    private static void assertText(Activity activity, int expected, TextView view) {
        assertNotNull(view);
        assertTrue(view.isShown());
        assertEquals(activity.getString(expected), text(view));
    }

    private static void assertActionLabel(View node, String expected) {
        assertNotNull(node);
        assertTrue(node.createAccessibilityNodeInfo().getActionList().stream()
                .anyMatch(action -> action.getId() == AccessibilityNodeInfo.ACTION_CLICK
                        && expected.contentEquals(action.getLabel())));
    }

    private static void assertDot(int color, Drawable dot) {
        final var image = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        dot.setBounds(0, 0, 24, 24);
        dot.draw(new Canvas(image));
        assertEquals(color, image.getPixel(12, 12));
        dot.setBounds(0, 0, dot.getIntrinsicWidth(), dot.getIntrinsicHeight());
        image.recycle();
    }

    private static String label(View row) {
        if (row instanceof TextView line) return text(line);
        if (!(row instanceof ViewGroup group)) return "";
        final var result = new StringBuilder();
        for (int i = 0; i < group.getChildCount(); i++) result.append(label(group.getChildAt(i))).append(' ');
        return result.toString();
    }

    private static String text(TextView view) { return view.getText().toString(); }

    private static void click(View view) {
        assertNotNull(view);
        assertTrue(view.isEnabled());
        assertTrue(view.performClick());
        settle();
    }

    private static void settle() { ShadowLooper.idleMainLooper(80, TimeUnit.MILLISECONDS); }
    private static View screen(Activity activity) { return activity.findViewById(android.R.id.content); }

    private record Profile(Appearance.Skin skin, int scale) {
        boolean zorro() { return skin == Appearance.Skin.ZORRO; }
        String name() { return skin.name().toLowerCase(Locale.ROOT) + "-" + scale; }
    }
    @FunctionalInterface private interface ProfileCheck { void run(Profile profile) throws Exception; }

    private static void forEachProfile(ProfileCheck check) throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        ReflectionHelpers.setStaticField(I2pController.class, "instance", null);
        I2pController.install(app);
        SharedPreferencesUtils.setAppLanguage(app, "cs");
        SharedPreferencesUtils.setAppProtectScreenContent(app, false);
        for (var skin : Appearance.Skin.values()) for (int size : new int[]{100, 200}) {
            final var profile = new Profile(skin, size);
            RuntimeEnvironment.setQualifiers("cs-w411dp-h891dp-port-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(profile.scale / 100f);
            SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin)
                    .mode(profile.zorro() ? Appearance.Mode.DARK : Appearance.Mode.LIGHT));
            input = new Fixture();
            check.run(profile);
        }
    }

    private static void layout(View view) {
        for (int pass = 0; pass < 4; pass++) {
            view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
            view.layout(0, 0, WIDTH, HEIGHT);
            settle();
        }
    }

    private static void capture(Profile profile, String state, Activity activity, Dialog sheet) throws IOException {
        final String directory = System.getProperty("purl.saved.preview.output");
        if (directory == null || directory.isEmpty()) return;
        final View root = screen(activity);
        layout(root);
        final var bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        try {
            final Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
            root.draw(canvas);
            if (sheet != null) {
                canvas.drawColor(0x99000000);
                final View decor = sheet.getWindow().getDecorView();
                layout(decor);
                final View frame = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                final View close = sheet.findViewById(R.id.i2p_connection_close);
                assertTrue(frame.getHeight() > 0);
                final var bounds = new android.graphics.Rect();
                assertTrue(close.getGlobalVisibleRect(bounds));
                assertEquals(close.getHeight(), bounds.height());
                decor.draw(canvas);
            }
            final var output = new File(directory, profile.name() + "-" + state + ".png");
            try (var stream = new FileOutputStream(output)) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
        } finally {
            bitmap.recycle();
        }
    }
}
