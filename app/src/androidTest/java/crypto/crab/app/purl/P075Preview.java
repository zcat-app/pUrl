package crypto.crab.app.purl;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.system.Os;
import android.system.OsConstants;
import android.util.DisplayMetrics;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.Appearance;
import org.junit.rules.TestRule;
import org.junit.runners.model.Statement;

import static org.junit.Assert.*;

/** Opt-in capture transport for the small disposable Android 11 viewer comparisons. */
public final class P075Preview {
    private static final String SCALE_ARG = "purlP075Scale";

    private P075Preview() { }

    /** Rules run before the existing classes change their app-local test preferences. */
    public static TestRule guard(String method) {
        return (base, description) -> new Statement() {
            @Override public void evaluate() throws Throwable {
                if (method.equals(description.getMethodName())) {
                    final var args = InstrumentationRegistry.getArguments();
                    assertEquals(description.getClassName() + "#" + method, args.getString("class"));
                    assertEquals("owned-api30-read-only", args.getString("purlP075Baseline"));
                    assertTrue("PNG capture must be explicitly enabled", CleanupPreview.enabled());
                    assertNull("Take the full capture set", args.getString("purlCleanupCaptureOnly"));
                    assertEquals("The approved comparisons use Czech", "cs", args.getString("purlFidelityLocale"));
                    assertEquals(30, Build.VERSION.SDK_INT);
                    assertEquals("ranchu", Build.HARDWARE);
                    assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
                    assertTrue(android.os.Process.is64Bit());
                    assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));

                    final var app = InstrumentationRegistry.getInstrumentation().getTargetContext();
                    assertEquals("crypto.crab.app.purl", app.getPackageName());
                    final var display = new DisplayMetrics();
                    app.getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(display);
                    assertEquals(width(), display.widthPixels);
                    assertEquals(640, display.heightPixels);
                    assertEquals(160, display.densityDpi);
                    assertEquals(scale(), Settings.System.getFloat(app.getContentResolver(),
                            Settings.System.FONT_SCALE, Float.NaN), 0.001f);
                    assertProfile(app.getResources().getConfiguration());
                }
                base.evaluate();
            }
        };
    }

    private static float scale() {
        return switch (InstrumentationRegistry.getArguments().getString(SCALE_ARG, "")) {
            case "100" -> 1f;
            case "115" -> 1.15f;
            case "200" -> 2f;
            default -> throw new AssertionError(SCALE_ARG + " must be 100, 115 or 200");
        };
    }

    private static int width() {
        return scale() == 1.15f ? 360 : 320;
    }

    public static void assertProfile(Configuration configuration) {
        assertEquals(scale(), configuration.fontScale, 0.001f);
        assertEquals(Configuration.ORIENTATION_PORTRAIT, configuration.orientation);
    }

    public static void assertAppearance(Context context, Appearance.Skin skin) {
        final var configuration = context.getResources().getConfiguration();
        assertProfile(configuration);
        assertEquals("cs", configuration.getLocales().get(0).getLanguage());
        final boolean zorro = skin == Appearance.Skin.ZORRO;
        assertEquals(zorro, AppearanceActivity.isZorro(context));
        assertEquals(zorro ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO,
                configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK);
    }

    public static void capture(String name, View scene) {
        assertNotNull("Capture window", scene);
        assertTrue("Capture window has focus", scene.hasWindowFocus());
        assertProfile(scene.getResources().getConfiguration());
        final var bitmap = CleanupPreview.takeSettledScreenshot(scene);
        try {
            assertEquals(width(), bitmap.getWidth());
            assertEquals(640, bitmap.getHeight());
            CleanupPreview.streamScreenshot(bitmap, "purl-cleanup-previews",
                    "p075-" + name + "-" + Math.round(scale() * 100) + ".png");
        } finally {
            bitmap.recycle();
        }
    }

    public static void tap(Rect bounds) {
        assertFalse("Nonempty physical touch target", bounds.isEmpty());
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                    bounds.exactCenterX(), bounds.exactCenterY(), 0);
            try {
                event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                assertTrue("Physical touch delivered", automation.injectInputEvent(event, true));
            } finally {
                event.recycle();
            }
        }
    }
}
