package crypto.crab.app.purl.ui;

import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

/** Checks native text, scrolling and the actual pager in the disposable local emulator. */
@RunWith(AndroidJUnit4.class)
public final class UserGuideDeviceTest {
    @Test public void approvedPagesAndInstructionsAreReachableAtBothTextSizes() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        var originalAppearance = SharedPreferencesUtils.getAppearance(context);
        var originalScale = Settings.System.getString(context.getContentResolver(), Settings.System.FONT_SCALE);
        try {
            for (float scale : new float[]{1f, 2f}) {
                setFontScale(scale);
                for (String locale : new String[]{"en", "cs", "es", "ru"}) {
                    assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale));
                    for (var skin : Appearance.Skin.values()) {
                        boolean zorro = skin == Appearance.Skin.ZORRO;
                        var mode = zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
                        assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin).mode(mode)));
                        try (var scenario = ActivityScenario.launch(UserGuideActivity.class)) {
                            visitPages(scenario, zorro, locale, scale);
                        }
                    }
                }
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(context, a -> originalAppearance);
            SharedPreferencesUtils.setAppLanguage(context, originalLanguage);
            if (originalScale == null) shell("settings delete system font_scale");
            else setFontScale(Float.parseFloat(originalScale));
        }
    }

    private static void visitPages(ActivityScenario<UserGuideActivity> scenario, boolean zorro, String locale, float scale) {
        int[] firstInstructions = zorro
                ? new int[]{R.id.guide_cleanup_details, R.id.guide_nym_body, R.id.guide_scan_warning_body, R.id.guide_received_body}
                : new int[]{R.id.guide_cleanup_details, R.id.guide_nym_body, R.id.guide_received_body};
        for (int i = 0; i < firstInstructions.length; i++) {
            final int page = i + 1;
            final int bodyId = firstInstructions[i];
            scenario.onActivity(screen -> {
                String cell = "zorro=" + zorro + ", locale=" + locale + ", font=" + scale + ", page=" + page;
                assertEquals(cell, scale, screen.getResources().getConfiguration().fontScale, 0.01f);
                assertEquals(cell, locale, screen.getResources().getConfiguration().getLocales().get(0).getLanguage());
                assertEquals(cell, zorro, AppearanceActivity.isZorro(screen));
                TextView position = screen.findViewById(R.id.guide_page_position);
                assertTrue(cell, position.getText().toString().startsWith(
                        screen.getString(R.string.guide_page_position, page, firstInstructions.length)));
                TextView body = screen.findViewById(bodyId);
                assertNotNull(cell, body);
                assertLastLineReachable(body, cell);
                if (zorro) {
                    View dots = screen.findViewById(R.id.guide_dots);
                    android.view.ViewGroup content = (android.view.ViewGroup) dots.getParent();
                    assertSame(cell, dots, content.getChildAt(content.getChildCount() - 1));
                    assertSame(cell, content, ((android.view.ViewGroup) screen.findViewById(
                            R.id.dynamic_guide_layout)).getChildAt(0));
                }
                if (bodyId == R.id.guide_received_body) {
                    String instructions = body.getText().toString();
                    assertTrue(cell, instructions.contains(screen.getString(R.string.library_keep)));
                    assertTrue(cell, instructions.contains(screen.getString(R.string.library_delete_pending_short)));
                }
            });
            if (page < firstInstructions.length) tap(scenario, R.id.next);
        }
        tap(scenario, R.id.back);
        tap(scenario, R.id.next);
        tap(scenario, R.id.next);
    }

    private static void tap(ActivityScenario<UserGuideActivity> scenario, int id) {
        scenario.onActivity(screen -> {
            final View button = screen.findViewById(id);
            button.requestRectangleOnScreen(new Rect(0, 0, button.getWidth(), button.getHeight()), true);
        });
        onView(withId(id)).perform(click());
    }

    private static void assertLastLineReachable(TextView body, String cell) {
        var text = body.getLayout();
        assertNotNull(cell, text);
        int lastLine = text.getLineCount() - 1;
        assertEquals(cell, body.length(), text.getLineEnd(lastLine));
        assertEquals(cell, 0, text.getEllipsisCount(lastLine));
        int top = body.getTotalPaddingTop() + text.getLineTop(lastLine);
        int bottom = body.getTotalPaddingTop() + text.getLineBottom(lastLine);
        body.requestRectangleOnScreen(new Rect(0, top, body.getWidth(), bottom), true);
        var visible = new Rect();
        assertTrue(cell, body.getLocalVisibleRect(visible));
        assertTrue(cell + " final line within " + visible, visible.top <= top && visible.bottom >= bottom);
    }

    private static void setFontScale(float scale) throws Exception {
        shell("settings put system font_scale " + scale);
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        long deadline = android.os.SystemClock.elapsedRealtime() + 5000;
        while (instrumentation.getTargetContext().getResources().getConfiguration().fontScale != scale
                && android.os.SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync();
            android.os.SystemClock.sleep(50);
        }
    }

    private static void shell(String command) throws Exception {
        var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        try (var output = new ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))) {
            byte[] buffer = new byte[256];
            while (output.read(buffer) != -1) { /* Drain the shell command. */ }
        }
    }
}
