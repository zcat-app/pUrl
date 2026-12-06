package crypto.crab.app.purl.nym;

import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.CleanupPreview;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class NymQualificationDeviceTest {
    private static final String URL = "https://example.org/";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void showsUnqualifiedPlatformAndKeepsDirectAndTorAvailable() {
        Assume.assumeTrue(selected("platform"));
        assertEquals(NymReleaseAdmission.Result.PLATFORM_UNQUALIFIED, NymReleaseAdmission.offerResult(context));
        forEachAppearance((skin, language) -> captureHome(skin, language));
    }

    @Test public void initializedViewerWithoutProxySupportExplainsRefusal() throws Exception {
        Assume.assumeTrue(selected("proxy"));
        assertEquals("Use the disposable release installation", "crypto.crab.app.purl.nymacceptance",
                context.getPackageName());
        assertEquals(NymReleaseAdmission.Result.AVAILABLE, NymReleaseAdmission.offerResult(context));

        // Change only the capability observation in this disposable instrumentation process.
        final Object proxy = field(NymReleaseAdmission.class, "WEBVIEW_PROXY").get(null);
        final var check = field(proxy.getClass(), "check");
        final var previous = check.get(proxy);
        final var cached = field(proxy.getClass(), "checkedProvider");
        try {
            check.set(proxy, (BooleanSupplier) () -> false);
            cached.set(proxy, null);
            forEachAppearance(this::captureViewer);
        } finally {
            check.set(proxy, previous);
            cached.set(proxy, null);
        }
    }

    private void captureHome(Appearance.Skin skin, String language) {
        try (final ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, home -> {
                home.<EditText>findViewById(R.id.home_field).setText(URL);
                assertTrue(home.findViewById(R.id.home_route_toggle).performClick());
                assertTrue(home.findViewById(R.id.visit_route_direct).isEnabled());
                assertTrue(home.findViewById(R.id.visit_route_tor).isEnabled());
                assertFalse(home.findViewById(R.id.visit_route_nym).isEnabled());
            });
            capture(scenario, R.id.home_route_reason, R.string.nym_platform_unqualified, skin, language, "platform");
        }
    }

    private void captureViewer(Appearance.Skin skin, String language) {
        try (final ActivityScenario<NymVisitActivity> scenario = ActivityScenario.launch(
                RequestUtils.nymViewerIntent(context, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            await(scenario, activity -> {
                final TextView message = activity.findViewById(R.id.viewer_route_reason);
                return message != null && message.isShown()
                        && activity.getText(R.string.nym_provider_proxy_unsupported).equals(message.getText());
            });
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(activity.findViewById(R.id.nym_visit_start).isShown());
                assertFalse(activity.findViewById(R.id.nym_visit_start).isEnabled());
                assertFalse(activity.findViewById(R.id.nym_visit_load).isShown());
                assertFalse(activity.findViewById(R.id.viewer_cancel_loading).isShown());
                assertTrue(activity.findViewById(R.id.back_arrow).isEnabled());
            });
            capture(scenario, R.id.viewer_route_reason, R.string.nym_provider_proxy_unsupported, skin, language, "proxy");
        }
    }

    private <A extends android.app.Activity> void capture(ActivityScenario<A> scenario, int viewId,
            @StringRes int reason, Appearance.Skin skin, String language, String state) {
        final var scene = new AtomicReference<View>();
        await(scenario, activity -> {
            final TextView message = activity.findViewById(viewId);
            if (!activity.hasWindowFocus() || message == null || !message.isShown() || message.getLayout() == null)
                return false;
            final var visible = new Rect();
            if (!message.getGlobalVisibleRect(visible) || visible.height() < message.getHeight()) return false;
            assertEquals(activity.getString(reason), message.getText().toString());
            for (int line = 0; line < message.getLineCount(); line++)
                assertEquals(0, message.getLayout().getEllipsisCount(line));
            scene.set(activity.getWindow().getDecorView());
            return true;
        });
        if (language.equals("en"))
            CleanupPreview.capture(context, (skin == Appearance.Skin.CLEAR ? "clear-" : "zorro-") + state, scene.get());
    }

    private void forEachAppearance(Preview preview) {
        final var appearance = SharedPreferencesUtils.getAppearance(context);
        final var originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final boolean protectedScreen = SharedPreferencesUtils.isAppProtectScreenContent(context);
        final String[] locales = "true".equals(InstrumentationRegistry.getArguments().getString("purlAllLocales"))
                ? new String[]{"en", "cs", "es", "ru"} : new String[]{"en"};
        try {
            if (CleanupPreview.enabled()) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
            for (final var language : locales) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                for (final var skin : Appearance.Skin.values()) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)
                            .mode(skin == Appearance.Skin.CLEAR ? Appearance.Mode.LIGHT : Appearance.Mode.DARK)));
                    preview.check(skin, language);
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> appearance));
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, originalLanguage));
            if (CleanupPreview.enabled()) assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, protectedScreen));
        }
    }

    private static boolean selected(String state) {
        return state.equals(InstrumentationRegistry.getArguments().getString("purlNymQualification"));
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        final var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <A extends android.app.Activity> void await(ActivityScenario<A> scenario, Predicate<A> ready) {
        final long deadline = SystemClock.elapsedRealtime() + 15_000;
        final var seen = new java.util.concurrent.atomic.AtomicBoolean();
        do {
            BoundedActivityAction.onActivity(scenario, activity -> seen.set(ready.test(activity)));
            if (seen.get()) return;
            SystemClock.sleep(40);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("The full refusal message did not become visible");
    }

    private interface Preview {
        void check(Appearance.Skin skin, String language);
    }
}
