package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Locale;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Exercise the real Settings header and Help button, with controlled preference failures. */
@RunWith(AndroidJUnit4.class)
public final class SettingsGeometryDeviceTest {
    @Test public void pendingAppearanceKeepsNavigationInPlace() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var original = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : Appearance.Skin.values()) {
                var active = original.select(skin).mode(Appearance.Mode.LIGHT);
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> active));
                try (var scenario = ActivityScenario.launch(SettingsActivity.class)) {
                    var before = new int[2];
                    scenario.onActivity(a -> a.findViewById(R.id.settings_sections_menu).getLocationOnScreen(before));
                    for (boolean pending : new boolean[]{true, false}) {
                        assertTrue(SharedPreferencesUtils.updateAppearance(context, a ->
                                pending ? active.mode(Appearance.Mode.DARK) : active));
                        scenario.onActivity(a -> AppearanceActivity.appearanceSaved());
                        instrumentation.waitForIdleSync();
                        scenario.onActivity(a -> {
                            var current = new int[2];
                            View menu = a.findViewById(R.id.settings_sections_menu);
                            menu.getLocationOnScreen(current);
                            assertArrayEquals(before, current);
                            assertTrue(menu.isShown() && menu.isClickable());
                            View notice = a.findViewById(R.id.appearance_pending_notice);
                            assertEquals(pending, notice.isShown());
                            if (pending) {
                                notice.getLocationOnScreen(current);
                                assertTrue(current[1] >= before[1] + menu.getHeight());
                            }
                        });
                    }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> original));
        }
    }

    @Test public void measureSettingsRoles() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var previous = SharedPreferencesUtils.getAppearance(context);
        var show = SettingsActivity.class.getDeclaredMethod("showPreferenceMessage", TextView.class, int.class);
        show.setAccessible(true);
        try {
            for (var skin : Appearance.Skin.values()) {
                for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin).mode(mode)));
                    try (var scenario = ActivityScenario.launch(SettingsActivity.class)) {
                        scenario.onActivity(a -> assertTrue(a.findViewById(R.id.settings_browsing_open).performClick()));
                        for (boolean warning : new boolean[]{true, false}) {
                            scenario.onActivity(a -> {
                                assertEquals(skin, a.presentation().skin());
                                assertEquals(mode == Appearance.Mode.DARK, a.presentation().dark());
                                try {
                                    show.invoke(a, a.findViewById(R.id.settings_browsing_error),
                                            warning ? R.string.preference_load_failed : R.string.preference_save_failed);
                                } catch (ReflectiveOperationException e) {
                                    throw new AssertionError(e);
                                }
                            });
                            instrumentation.waitForIdleSync();
                            scenario.onActivity(a -> measure(a, warning));
                        }
                    }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    private static String color(int value) { return String.format(Locale.ROOT, "%08X", value); }

    private static void measure(SettingsActivity a, boolean warning) {
        View back = a.findViewById(R.id.back_arrow);
        ViewGroup header = (ViewGroup) back.getParent();
        View title = header.getChildAt(1);
        assertTrue(title instanceof TextView && title.isAccessibilityHeading());
        boolean rtl = header.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        ImageButton help = a.getWindow().getDecorView().findViewWithTag("settings.help." + R.id.tor_switch);
        TextView message = a.findViewById(R.id.settings_browsing_error);
        for (View v : new View[]{back, title, help, message}) {
            assertNotNull(v);
            assertTrue(v.isShown() && v.isLaidOut() && v.getWidth() > 0 && v.getHeight() > 0);
        }
        assertTrue(help.isClickable() && back.isClickable());
        float density = a.getResources().getDisplayMetrics().density;
        int target = Math.round(48 * density);
        assertTrue(back.getWidth() >= target && back.getHeight() >= target);
        assertEquals(target, help.getWidth());
        assertEquals(target, help.getHeight());
        var face = ((InsetDrawable) help.getBackground()).getDrawable().getBounds();
        var glyph = new RectF(help.getDrawable().getBounds());
        help.getImageMatrix().mapRect(glyph);
        // Insets and padding are rounded independently before the image is centered.
        assertEquals(28 * density, face.width(), 1.5f);
        assertEquals(28 * density, face.height(), 1.5f);
        assertEquals(18 * density, glyph.width(), 1.5f);
        assertEquals(18 * density, glyph.height(), 1.5f);
        Drawable icon = message.getCompoundDrawablesRelative()[0];
        assertNotNull(icon);
        Bitmap pixels = Bitmap.createBitmap(message.getWidth(), message.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            message.getBackground().draw(new Canvas(pixels));
            int x = pixels.getWidth()/2;
            int y = pixels.getHeight()/2;
            int fill = pixels.getPixel(x,y);
            int edge = pixels.getPixel(x,0);
            assertFalse(fill == edge);
            Log.i("SettingsGeometry", String.format(Locale.ROOT,
                    "%s %s %s density=%s back=%dx%d inset=%d gap=%d help=%dx%d face=%dx%d glyph=%dx%d fill=%s ink=%s edge=%s iconGap=%d",
                    a.presentation().skin(), a.presentation().dark() ? "DARK" : "LIGHT",
                    warning ? "warning" : "error", density, back.getWidth(), back.getHeight(),
                    rtl ? header.getWidth()-back.getRight() : back.getLeft(),
                    rtl ? back.getLeft()-title.getRight() : title.getLeft()-back.getRight(),
                    help.getWidth(), help.getHeight(), face.width(), face.height(),
                    Math.round(glyph.width()), Math.round(glyph.height()), color(fill),
                    color(message.getCurrentTextColor()), color(edge), message.getCompoundDrawablePadding()));
        } finally {
            pixels.recycle();
        }
    }
}
