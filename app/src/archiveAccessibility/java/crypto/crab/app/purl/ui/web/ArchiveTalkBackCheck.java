package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.file.Files;
import java.util.function.BooleanSupplier;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;

/** Opt-in, installed-TalkBack check. Restores device settings; never part of the ordinary suite. */
@RunWith(AndroidJUnit4.class)
public class ArchiveTalkBackCheck {
    private static final String PACKAGE = "com.google.android.marvin.talkback";
    private static final String TALKBACK = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService";
    private UiAutomation automation;
    private Context context;

    @Test public void talkBackDoubleTapOpensOnlyAfterConfirmation() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        context = instrumentation.getTargetContext();
        automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        String services = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        int enabled = Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
        boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        boolean notifications = context.getPackageManager().checkPermission(android.Manifest.permission.POST_NOTIFICATIONS, PACKAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
        var field = TorUtils.class.getDeclaredField("httpClientNoTor");field.setAccessible(true);
        Object previous = field.get(null);
        File source = File.createTempFile("p035-talkback-", ".mht", context.getCacheDir());
        WebActivity child = null;
        var monitor = instrumentation.addMonitor(ArchiveOnlineActivity.class.getName(), null, false);
        automation.adoptShellPermissionIdentity(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try (var fixture = new ArchivePolicyFixture()) {
            // First-run notification permission can cover the app and invalidate its foreground import.
            // Temporarily prepare this emulator prerequisite, restoring the original grant below.
            if (!notifications) automation.grantRuntimePermission(PACKAGE, android.Manifest.permission.POST_NOTIFICATIONS);
            field.set(null, fixture.client);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            Settings.Secure.putString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    services == null || services.isEmpty() ? TALKBACK : services + ":" + TALKBACK);
            Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            await(() -> talkBackRunning() && ((AccessibilityManager)context.getSystemService(Context.ACCESSIBILITY_SERVICE))
                    .isTouchExplorationEnabled(), "TalkBack touch exploration ready alongside UI automation");
            fixture.html("/confirmed", "<!doctype html><title>CONFIRMED</title><link rel='icon' href='data:,'><p>Confirmed</p>");
            String destination = fixture.url("/confirmed");
            Files.write(source.toPath(), ArchiveLinksCorpus.archive("<html><title>TALKBACK</title><a href='" + destination
                    + "'>Visit</a></html>", fixture.url("/saved")));
            try (var archive = ActivityScenario.<WebActivity>launch(new Intent(context, WebActivity.class))) {
                BoundedActivityAction.onActivity(archive, a -> a.onArchiveSelected(Uri.fromFile(source)));
                activate(context.getString(R.string.archive_links));
                activate("Visit\n" + destination);
                assertEquals(0, fixture.connections.get());
                activate(context.getString(android.R.string.cancel));
                SystemClock.sleep(300);
                assertEquals(0, fixture.connections.get());
                activate(context.getString(R.string.archive_links));
                activate("Visit\n" + destination);
                activate(context.getString(R.string.archive_open_online));
                child = (WebActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull(child);
                await(() -> fixture.receipts().contains("GET /confirmed"), "TalkBack-confirmed request reached endpoint");
                assertTrue("TalkBack stayed enabled for the actual gesture path", talkBackRunning());
                assertEquals(1, fixture.receipts().stream().filter("GET /confirmed"::equals).count());
                WebActivity close = child;
                instrumentation.runOnMainSync(close::finish);
                await(close::isDestroyed, "Child destroyed"); child = null;
                fixture.healthy();
            }
        } finally {
            if (child != null) { WebActivity close = child; instrumentation.runOnMainSync(close::finish); }
            instrumentation.removeMonitor(monitor);
            Settings.Secure.putString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, services);
            Settings.Secure.putInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, enabled);
            if (!notifications) automation.revokeRuntimePermission(PACKAGE, android.Manifest.permission.POST_NOTIFICATIONS);
            automation.dropShellPermissionIdentity();
            instrumentation.getUiAutomation();
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            field.set(null, previous);
            Files.deleteIfExists(source.toPath());
        }
    }
    private boolean talkBackRunning() {
        var manager = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).stream()
                .anyMatch(info -> info.getId().contains("com.google.android.marvin.talkback"));
    }
    private void activate(String label) {
        AccessibilityNodeInfo node = null;
        long until = SystemClock.elapsedRealtime() + 10000;
        while (node == null && SystemClock.elapsedRealtime() < until) {
            if (android.os.Build.VERSION.SDK_INT >= 34) automation.clearCache();
            var root = automation.getRootInActiveWindow();
            if (root != null) { try { node = find(root, label, 0); } finally { root.recycle(); } }
            if (node == null) SystemClock.sleep(60);
        }
        assertNotNull("TalkBack control: " + label, node);
        try {
            assertTrue(talkBackRunning());
            if (!node.isAccessibilityFocused())
                assertTrue("Focus TalkBack control: " + label, node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
            SystemClock.sleep(350);
            Rect bounds = new Rect();node.getBoundsInScreen(bounds);
            for (int tap = 0; tap < 2; tap++) {
                long down = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.centerX(), bounds.centerY(), 0);
                    event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    try { assertTrue(automation.injectInputEvent(event, true)); } finally { event.recycle(); }
                    SystemClock.sleep(40);
                }
            }
        } finally { node.recycle(); }
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, int depth) {
        if (depth > 24) return null;
        if ((label.equalsIgnoreCase(String.valueOf(node.getText())) || label.equals(String.valueOf(node.getContentDescription())))
                && node.isVisibleToUser() && node.isClickable() && node.isEnabled()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) { var child = node.getChild(i);if (child == null) continue;
            try { var found = find(child, label, depth + 1);if (found != null) return found; } finally { child.recycle(); } }
        return null;
    }
    private static void await(BooleanSupplier condition, String description) {
        long until = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < until) { if (condition.getAsBoolean()) return;SystemClock.sleep(50); }
        fail(description);
    }
}
