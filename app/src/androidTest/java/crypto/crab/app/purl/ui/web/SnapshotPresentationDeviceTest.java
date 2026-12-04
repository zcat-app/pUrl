package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Local snapshots only. The document picker is intercepted and canceled. */
@RunWith(AndroidJUnit4.class)
public final class SnapshotPresentationDeviceTest {
    @Test public void paintedPickerOpensWithTouchAndKeyboardAtBothTextSizes() throws Exception {
        final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context context = instrumentation.getTargetContext();
        final Appearance originalAppearance = SharedPreferencesUtils.getAppearance(context);
        final String expectedWide = InstrumentationRegistry.getArguments().getString("purlArchiveChooserWide");
        final String oldScale = fontCommand("settings get system font_scale");
        final AtomicInteger pickerCount = new AtomicInteger();
        final var picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())) return null;
                pickerCount.incrementAndGet();
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        instrumentation.addMonitor(picker);
        try {
            for (float scale : new float[]{1f, 2f}) {
                fontCommand("settings put system font_scale " + scale);
                for (Appearance.Skin skin : Appearance.Skin.values()) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context,
                            appearance -> appearance.select(skin).mode(Appearance.Mode.DARK)));
                    try (var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class));
                         var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                        awaitReachable(scenario, R.id.archive_choose_visual);
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            final var config = activity.getResources().getConfiguration();
                            assertEquals(scale, config.fontScale, 0.01f);
                            if (expectedWide != null) {
                                assertEquals("The test actually inflates the requested width qualifier",
                                        Boolean.parseBoolean(expectedWide), config.screenWidthDp >= 600);
                            }
                            assertEquals(skin == Appearance.Skin.ZORRO,
                                    crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity));
                            var choose = activity.findViewById(R.id.archive_choose_visual);
                            assertTrue("The painted target participates in accessibility", choose.isImportantForAccessibility());
                            assertEquals(android.widget.Button.class.getName(),
                                    choose.createAccessibilityNodeInfo().getClassName());
                            final View viewport = activity.findViewById(R.id.open_archive);
                            assertFalse(viewport.isClickable());
                            assertNull(viewport.getContentDescription());
                        });
                        final int before = pickerCount.get();
                        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.archive_choose_visual))
                                .perform(androidx.test.espresso.action.ViewActions.click());
                        await(() -> pickerCount.get() == before + 1, "Touch opens one document picker");
                        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_TAB);
                        BoundedActivityAction.onActivity(scenario, activity ->
                                assertTrue(activity.findViewById(R.id.archive_choose_visual).requestFocus()));
                        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_ENTER);
                        await(() -> pickerCount.get() == before + 2, "Keyboard opens one document picker after Cancel");
                    }
                }
            }
        } finally {
            instrumentation.removeMonitor(picker);
            SharedPreferencesUtils.updateAppearance(context, ignored -> originalAppearance);
            if ("null".equals(oldScale)) fontCommand("settings delete system font_scale");
            else fontCommand("settings put system font_scale " + Float.parseFloat(oldScale));
        }
    }

    private static String fontCommand(String command) throws Exception {
        try (var result = new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand(command))) {
            final var output = new ByteArrayOutputStream();
            final byte[] buffer = new byte[256];
            int count;
            while ((count = result.read(buffer)) != -1) output.write(buffer, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8).trim();
        }
    }

    @Test public void loadedSnapshotKeepsPageClearAndReplacementAccessibleAcrossRecreation() throws Exception {
        final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context context = instrumentation.getTargetContext();
        final Appearance originalAppearance = SharedPreferencesUtils.getAppearance(context);
        final String originalLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final File file = File.createTempFile("p054-snapshot-presentation-", ".html", context.getCacheDir());
        Files.write(file.toPath(), "<!doctype html><html><head><title>P054 local page</title></head><body>Local snapshot</body></html>".getBytes(StandardCharsets.UTF_8));
        final File replacement = File.createTempFile("p054-snapshot-replacement-", ".html", context.getCacheDir());
        Files.write(replacement.toPath(), "<!doctype html><html><head><title>P054 replacement page</title></head><body>Replacement snapshot</body></html>".getBytes(StandardCharsets.UTF_8));
        final AtomicInteger pickerCount = new AtomicInteger();
        final AtomicReference<Uri> nextSelection = new AtomicReference<>();
        final Instrumentation.ActivityMonitor picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())) return null;
                pickerCount.incrementAndGet();
                Uri selection = nextSelection.getAndSet(null);
                return selection == null ? new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
                        : new Instrumentation.ActivityResult(Activity.RESULT_OK, new Intent().setData(selection));
            }
        };
        instrumentation.addMonitor(picker);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
            assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
            for (Appearance.Skin skin : Appearance.Skin.values()) for (Appearance.Mode mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) for (String language : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin).mode(mode)));
                try (var scenario = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class));
                     var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertEquals(language, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.open_archive).getVisibility());
                        assertEquals(View.GONE, activity.findViewById(R.id.add_address).getVisibility());
                        activity.onArchiveSelected(Uri.fromFile(file));
                    });
                    awaitLoaded(scenario);
                    verifyLoadedControls(scenario);
                    awaitReachable(scenario, R.id.archive_snapshot_details);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertTrue(activity.findViewById(R.id.archive_snapshot_details).performClick());
                        final AlertDialog details = details(activity);
                        assertNotNull(details);
                        assertTrue(details.isShowing());
                        final TextView message = details.findViewById(android.R.id.message);
                        assertNotNull(message);
                        assertTrue(message.getText().toString().contains(activity.getString(R.string.archive_snapshot_notice)));
                        assertTrue(message.getText().toString().contains(((TextView) activity.findViewById(R.id.archive_links_status)).getText()));
                        details.dismiss();
                    });
                    awaitReachable(scenario, R.id.archive_links);
                    int before = pickerCount.get();
                    BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.add_address).performClick()));
                    await(() -> pickerCount.get() == before + 1, "one replacement picker");
                    awaitLoaded(scenario);
                    verifyLoadedControls(scenario);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertTrue(activity.findViewById(R.id.archive_snapshot_details).performClick());
                        assertNotNull(details(activity));
                    });
                    scenario.recreate();
                    awaitLoaded(scenario);
                    verifyLoadedControls(scenario);
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertNull("details dialog is not replayed", details(activity));
                        WebView web = activity.findViewById(R.id.activity_web_view);
                        assertFalse(web.getSettings().getJavaScriptEnabled());
                        assertTrue(web.getSettings().getBlockNetworkLoads());
                    });
                    nextSelection.set(Uri.fromFile(replacement));
                    int beforeReplacement = pickerCount.get();
                    BoundedActivityAction.onActivity(scenario, activity -> assertTrue(activity.findViewById(R.id.add_address).performClick()));
                    await(() -> pickerCount.get() == beforeReplacement + 1, "one replacement selection");
                    awaitLoaded(scenario, "P054 replacement page");
                    verifyLoadedControls(scenario);
                    android.util.Log.i("P054SnapshotTest", "skin=" + skin + " mode=" + mode + " locale=" + language + " passed");
                }
            }
        } finally {
            instrumentation.removeMonitor(picker);
            SharedPreferencesUtils.updateAppearance(context, ignored -> originalAppearance);
            SharedPreferencesUtils.setAppLanguage(context, originalLanguage);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            Files.deleteIfExists(file.toPath());
            Files.deleteIfExists(replacement.toPath());
        }
    }

    private static AlertDialog details(WebActivity activity) {
        try {
            var field = WebActivity.class.getDeclaredField("archiveDetailsDialog");
            field.setAccessible(true);
            return (AlertDialog) field.get(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void awaitLoaded(ActivityScenario<WebActivity> scenario) {
        awaitLoaded(scenario, "P054 local page");
    }

    private static void awaitLoaded(ActivityScenario<WebActivity> scenario, String title) {
        AtomicBoolean loaded = new AtomicBoolean();
        await(() -> {
            BoundedActivityAction.onActivity(scenario, activity -> {
                WebView page = activity.findViewById(R.id.activity_web_view);
                loaded.set(activity.archiveSnapshotForTests() != null && page != null && page.getVisibility() == View.VISIBLE
                        && title.equals(page.getTitle()) && page.getProgress() == 100);
            });
            return loaded.get();
        }, "local snapshot loaded");
    }

    private static void verifyLoadedControls(ActivityScenario<WebActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertEquals("import entry does not cover page", View.GONE, activity.findViewById(R.id.open_archive).getVisibility());
            final View open = activity.findViewById(R.id.add_address);
            assertEquals(View.VISIBLE, open.getVisibility());
            assertEquals(activity.getString(R.string.archive_choose_file), String.valueOf(open.getContentDescription()));
            assertEquals(activity.getString(R.string.onion_route_open), ((TextView) activity.findViewById(R.id.add_address_label)).getText().toString());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.archive_snapshot_details).getVisibility());
            TextView brief = activity.findViewById(R.id.archive_snapshot_brief);
            if (brief != null) {
                assertEquals(View.VISIBLE, brief.getVisibility());
                assertEquals(activity.getString(R.string.archive_snapshot_brief), brief.getText().toString());
            }
            assertEquals(View.GONE, activity.findViewById(R.id.archive_snapshot_notice).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.archive_links_status).getVisibility());
            final View links = activity.findViewById(R.id.archive_links);
            assertNull("loaded Links has no icon", ((com.google.android.material.button.MaterialButton) links).getIcon());
            assertNull("loaded Details has no icon", ((com.google.android.material.button.MaterialButton) activity.findViewById(R.id.archive_snapshot_details)).getIcon());
            assertEquals(activity.getString(R.string.archive_links), String.valueOf(links.getContentDescription()));
            assertEquals(((TextView) activity.findViewById(R.id.archive_links_status)).getText().toString(), String.valueOf(ViewCompat.getStateDescription(links)));
            assertButtonContrast(activity, (TextView) links);
        });
    }

    private static void awaitReachable(ActivityScenario<WebActivity> scenario, int id) {
        AtomicBoolean visible = new AtomicBoolean();
        await(() -> {
            BoundedActivityAction.onActivity(scenario, activity -> {
                View target = activity.findViewById(id);
                target.requestRectangleOnScreen(new Rect(0, 0, target.getWidth(), target.getHeight()), true);
                Rect clipped = new Rect();
                int minimum = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                visible.set(target.isShown() && target.getWidth() >= minimum && target.getHeight() >= minimum
                        && target.getGlobalVisibleRect(clipped)
                        && clipped.width() >= target.getWidth() && clipped.height() >= target.getHeight());
            });
            return visible.get();
        }, "full snapshot action reachable: " + id);
    }

    /** Check the drawn background, not only the declared tint: the disabled-to-enabled transition can change it. */
    private static void assertButtonContrast(Activity activity, TextView button) {
        assertTrue("enabled Links has measurable bounds", button.isEnabled() && button.getWidth() > 0 && button.getHeight() > 0);
        Drawable background = button.getBackground();
        assertNotNull(background);
        Bitmap bitmap = Bitmap.createBitmap(button.getWidth(), button.getHeight(), Bitmap.Config.ARGB_8888);
        Rect old = new Rect(background.getBounds());
        try {
            background.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
            background.draw(new Canvas(bitmap));
            int pixel = bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
            int surface = crypto.crab.app.purl.utils.AppearanceResources.color(activity, R.attr.purlSurface);
            int backgroundColor = ColorUtils.compositeColors(pixel, surface);
            int text = ColorUtils.compositeColors(button.getCurrentTextColor(), backgroundColor);
            assertTrue("enabled Links text contrast >= 7:1, text=" + Integer.toHexString(text)
                    + " background=" + Integer.toHexString(backgroundColor), ColorUtils.calculateContrast(text, backgroundColor) >= 7.0);
        } finally {
            background.setBounds(old);
            bitmap.recycle();
        }
    }

    private static void await(java.util.function.BooleanSupplier condition, String what) {
        long deadline = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(50);
        }
        fail(what);
    }
}
