package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.SharingServersActivity;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Installed service and real touch exploration in the disposable P-065 API 36 guest. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class SettingsTalkBackDeviceTest {
    private static final String TALKBACK_PACKAGE = "com.google.android.marvin.talkback";
    private static final ComponentName TALKBACK = new ComponentName(TALKBACK_PACKAGE, TALKBACK_PACKAGE + ".TalkBackService");
    private Context context;
    private Context strings;
    private UiAutomation automation;
    private AccessibilityManager accessibility;
    private Rect touchDisplay;
    private String inputNonce;
    private int inputSequence;
    private final AtomicInteger backClicks = new AtomicInteger();

    @Test public void settingsControlsAndLiveStatusWithInstalledTalkBack() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        context = instrumentation.getTargetContext();
        assertTrue("Only the disposable sharing package", context.getPackageName().endsWith(".sharingservers"));
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlSharingSdk"));
        assertEquals(36, Build.VERSION.SDK_INT);
        inputNonce = InstrumentationRegistry.getArguments().getString("purlTalkBackInputNonce", "");
        assertTrue("Owned emulator input handshake", inputNonce.matches("[0-9a-f]{32}"));
        final Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        assertNotNull("The owned default touchscreen display", display);
        final var size = new Point();
        display.getRealSize(size);
        assertTrue("The owned touchscreen display has a positive size", size.x > 0 && size.y > 0);
        touchDisplay = new Rect(0, 0, size.x, size.y);
        final var english = new Configuration(context.getResources().getConfiguration());
        english.setLocale(Locale.ENGLISH);
        strings = context.createConfigurationContext(english);
        assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, false));
        accessibility = context.getSystemService(AccessibilityManager.class);
        assertTrue("TalkBack must be installed", accessibility.getInstalledAccessibilityServiceList().stream().anyMatch(this::talkBack));
        automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        final var resolver = context.getContentResolver();
        final String servicesKey = android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        final String enabledKey = android.provider.Settings.Secure.ACCESSIBILITY_ENABLED;
        final String services = android.provider.Settings.Secure.getString(resolver, servicesKey);
        final String enabled = android.provider.Settings.Secure.getString(resolver, enabledKey);
        final var observer = automation.getServiceInfo();
        assertNotNull(observer);
        final int originalFlags = observer.flags;
        final String notifications = android.Manifest.permission.POST_NOTIFICATIONS;
        final boolean grantNotifications = context.getPackageManager().checkPermission(notifications, TALKBACK_PACKAGE)
                != PackageManager.PERMISSION_GRANTED;
        boolean notificationsGranted = false;
        automation.adoptShellPermissionIdentity(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try {
            if (grantNotifications) {
                automation.grantRuntimePermission(TALKBACK_PACKAGE, notifications);
                notificationsGranted = true;
            }
            observer.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(observer);
            final boolean alreadyEnabled = services != null && Arrays.stream(services.split(":"))
                    .map(ComponentName::unflattenFromString).anyMatch(TALKBACK::equals);
            if (!alreadyEnabled) {
                final String component = TALKBACK.flattenToString();
                assertTrue(android.provider.Settings.Secure.putString(resolver, servicesKey,
                        services == null || services.isEmpty() ? component : services + ":" + component));
            }
            assertTrue(android.provider.Settings.Secure.putInt(resolver, enabledKey, 1));
            final long deadline = SystemClock.elapsedRealtime() + 10000;
            while (!talkBackRunning() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50);
            assertTrue("TalkBack is the enabled spoken service with touch exploration", talkBackRunning());
            observeActivationEvents();
            checkSettings();
            assertEquals("One hardware double tap activated the original Back control once", 1, backClicks.get());
            checkSharingSelector();
            assertTrue("TalkBack stayed enabled throughout the path", talkBackRunning());
        } finally {
            try {
                final boolean restoredServices = android.provider.Settings.Secure.putString(resolver, servicesKey, services);
                final boolean restoredEnabled = android.provider.Settings.Secure.putString(resolver, enabledKey, enabled);
                assertTrue("Restore the original accessibility services and enabled setting", restoredServices && restoredEnabled);
            } finally {
                try {
                    if (notificationsGranted) automation.revokeRuntimePermission(TALKBACK_PACKAGE, notifications);
                } finally {
                    try {
                        automation.setOnAccessibilityEventListener(null);
                        observer.flags = originalFlags;
                        automation.setServiceInfo(observer);
                    } finally { automation.dropShellPermissionIdentity(); }
                }
            }
        }
    }

    private void checkSettings() throws Exception {
        try (var settings = ActivityScenario.<SettingsActivity>launch(new Intent(context, SettingsActivity.class));
             var finish = BoundedActivityAction.finishBeforeClose(settings)) {
            activate(id(R.id.settings_browsing_open), "Browsing");
            requireHeading(R.string.settings_section_browsing);
            final int[] labels = {R.string.settings_tor_title, R.string.enable_javascript, R.string.settings_section_web_checks};
            final int[] headings = {R.string.settings_tor_title, R.string.enable_javascript, R.string.settings_section_safe_title};
            for (int i = 0; i < labels.length; i++) {
                final String name = strings.getString(R.string.settings_section_info_for, strings.getString(labels[i]));
                activate(node -> name.contentEquals(node.getContentDescription() == null ? "" : node.getContentDescription()), name);
                requireHeading(headings[i]);
                closeSheet("Close contextual Info", R.string.settings_section_browsing);
            }
            activate(id(R.id.back_arrow), "Settings Back");
            requireHeading(R.string.purl_settings);
            activate(id(R.id.settings_sections_menu), "Settings Menu");
            for (int row : new int[]{R.id.guide, R.id.about, R.id.exit}) {
                final var item = awaitNode(id(row).and(AccessibilityNodeInfo::isClickable), "actionable Menu row " + row);
                item.recycle();
            }
            closeSheet("Close Menu", R.string.purl_settings);
            activate(id(R.id.settings_language_open), "Language");
            for (int row : new int[]{R.id.czech, R.id.english, R.id.spanish, R.id.russian}) {
                final var item = awaitNode(id(row).and(AccessibilityNodeInfo::isCheckable), "checkable language " + row);
                try { assertEquals(row == R.id.english, item.isChecked()); } finally { item.recycle(); }
            }
            closeSheet("Close Language", R.string.purl_settings);
            assertEquals("Dismissing Language preserves the current preference", "en", SharedPreferencesUtils.getAppLanguage(context));
            BoundedActivityAction.onActivity(settings, activity -> assertTrue("Original English Settings regains focus", activity.hasWindowFocus()));
            activate(id(R.id.settings_protection_open), "Screen protection");
            verifyProtectionStatus(settings);
        }
    }

    private void requireHeading(int resource) {
        final var node = awaitNode(text(resource).and(AccessibilityNodeInfo::isHeading), "heading " + strings.getString(resource));
        node.recycle();
    }

    private void closeSheet(String description, int parentHeading) {
        final var label = text(R.string.close).and(AccessibilityNodeInfo::isClickable);
        final var close = awaitNode(label, description);
        final int originalWindow = close.getWindowId();
        try {
            activate(close, description);
            if (!waitForWindowToClose(originalWindow, 2000)) {
                if (close.refresh() && label.test(close) && isActiveOwnedWindow(originalWindow)) {
                    android.util.Log.i("PurlSettingsTalkBack", "Retry Close in original modal window=" + originalWindow);
                    activate(close, description);
                }
                assertTrue("Original modal window did not close: " + description, waitForWindowToClose(originalWindow, 4000));
            }
        } finally { close.recycle(); }
        requireHeading(parentHeading);
    }

    private boolean waitForWindowToClose(int windowId, long timeoutMs) {
        final long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        while (SystemClock.elapsedRealtime() < deadline) {
            boolean open = false;
            for (var window : automation.getWindows()) {
                try { open |= window.getId() == windowId; } finally { window.recycle(); }
            }
            if (!open) return true;
            SystemClock.sleep(40);
        }
        return false;
    }

    private void observeActivationEvents() {
        final AtomicInteger count = new AtomicInteger();
        final AtomicInteger explorationEvents = new AtomicInteger();
        automation.setOnAccessibilityEventListener(event -> {
            final int type = event.getEventType();
            if (type == AccessibilityEvent.TYPE_TOUCH_EXPLORATION_GESTURE_START
                    || type == AccessibilityEvent.TYPE_TOUCH_EXPLORATION_GESTURE_END) {
                if (explorationEvents.incrementAndGet() <= 96) {
                    android.util.Log.i("PurlSettingsTalkBack", AccessibilityEvent.eventTypeToString(type));
                }
                return;
            }
            if (type != AccessibilityEvent.TYPE_VIEW_CLICKED && type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    && type != AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) return;
            if (!context.getPackageName().equals(String.valueOf(event.getPackageName())) || count.incrementAndGet() > 96) return;
            final var source = event.getSource();
            try {
                if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED && source != null && id(R.id.back_arrow).test(source)) {
                    backClicks.incrementAndGet();
                }
                android.util.Log.i("PurlSettingsTalkBack", AccessibilityEvent.eventTypeToString(event.getEventType())
                        + " window=" + event.getWindowId() + " source=" + (source == null ? null : source.getViewIdResourceName())
                        + " text=" + event.getText());
            } finally { if (source != null) source.recycle(); }
        });
    }

    private void verifyProtectionStatus(ActivityScenario<SettingsActivity> settings) throws Exception {
        final File authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
        final byte[] accepted = Files.readAllBytes(authority.toPath());
        final File pending = ScreenCaptureStore.pending(authority);
        assertTrue(pending.mkdir());
        final File blocker = new File(pending, "blocker");
        try {
            Files.write(blocker.toPath(), new byte[]{1});
            final String expected = strings.getString(R.string.screen_capture_save_failed);
            final var event = automation.executeAndWaitForEvent(
                    () -> activate(id(R.id.screen_capture_switch), "Protect screen content"),
                    e -> e.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                            && context.getPackageName().equals(String.valueOf(e.getPackageName()))
                            && exposesStatus(e, expected), 10000);
            event.recycle();
            BoundedActivityAction.onActivity(settings, activity -> {
                assertTrue(ScreenCapturePolicy.didSaveFail());
                assertFalse(ScreenCapturePolicy.isPending());
            });
            assertArrayEquals(accepted, Files.readAllBytes(authority.toPath()));
            android.util.Log.i("PurlSettingsTalkBack", "Real TalkBack gesture published the polite protection failure event.");
        } finally {
            Files.deleteIfExists(blocker.toPath());
            Files.deleteIfExists(pending.toPath());
        }
    }

    private boolean exposesStatus(AccessibilityEvent event, String expected) {
        final var source = event.getSource();
        if (source == null) return false;
        try {
            final var status = find(source, id(R.id.screen_capture_status).and(node ->
                    node.getLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_POLITE && expected.equals(String.valueOf(node.getText()))));
            if (status == null) return false;
            status.recycle();
            return true;
        } finally { source.recycle(); }
    }

    private void checkSharingSelector() {
        try (var sharing = ActivityScenario.<SharingServersActivity>launch(new Intent(context, SharingServersActivity.class));
             var finish = BoundedActivityAction.finishBeforeClose(sharing)) {
            activate(id(R.id.sharing_selector), "Transfer server selector");
            final var official = awaitNode(text(R.string.settings_section_official).and(AccessibilityNodeInfo::isCheckable), "Official choice");
            try {
                assertTrue(official.isChecked());
                final var custom = awaitNode(text(R.string.settings_section_custom).and(AccessibilityNodeInfo::isCheckable), "Custom choice");
                final var group = official.getParent();
                final var customParent = custom.getParent();
                try {
                    assertFalse(custom.isChecked());
                    assertNotNull(group);
                    assertEquals(group, customParent);
                    final var collection = group.getCollectionInfo();
                    assertNotNull(collection);
                    assertEquals(2, collection.getRowCount());
                    assertEquals(1, collection.getColumnCount());
                    assertEquals(AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE, collection.getSelectionMode());
                } finally {
                    if (group != null) group.recycle();
                    if (customParent != null) customParent.recycle();
                    custom.recycle();
                }
            } finally { official.recycle(); }
            activate(text(R.string.settings_section_custom).and(AccessibilityNodeInfo::isCheckable), "Choose Custom");
            activate(id(R.id.sharing_selector), "Reopen selector");
            final var checked = awaitNode(text(R.string.settings_section_custom).and(AccessibilityNodeInfo::isChecked), "Custom is selected");
            checked.recycle();
            activate(text(R.string.close), "Close server selector");
        }
    }

    private boolean talkBack(AccessibilityServiceInfo service) {
        return TALKBACK.equals(ComponentName.unflattenFromString(service.getId()));
    }

    private boolean talkBackRunning() {
        return accessibility.isTouchExplorationEnabled() && accessibility
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).stream().anyMatch(this::talkBack);
    }

    private Predicate<AccessibilityNodeInfo> id(int resource) {
        final String suffix = ":id/" + context.getResources().getResourceEntryName(resource);
        return node -> node.getViewIdResourceName() != null && node.getViewIdResourceName().endsWith(suffix);
    }

    private Predicate<AccessibilityNodeInfo> text(int resource) {
        final String expected = strings.getString(resource);
        return node -> expected.equals(String.valueOf(node.getText())) || expected.equals(String.valueOf(node.getContentDescription()));
    }

    private AccessibilityNodeInfo awaitNode(Predicate<AccessibilityNodeInfo> predicate, String description) {
        final long deadline = SystemClock.elapsedRealtime() + 6000;
        long scrollAfter = SystemClock.elapsedRealtime() + 400;
        while (SystemClock.elapsedRealtime() < deadline) {
            automation.clearCache();
            final var root = automation.getRootInActiveWindow();
            if (root != null) {
                try {
                    final var result = find(root, predicate);
                    if (result != null) return result;
                    if (SystemClock.elapsedRealtime() >= scrollAfter) {
                        final var scroller = find(root, AccessibilityNodeInfo::isScrollable);
                        if (scroller != null) {
                            try { scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); }
                            finally { scroller.recycle(); }
                        }
                        scrollAfter = SystemClock.elapsedRealtime() + 450;
                    }
                } finally { root.recycle(); }
            }
            SystemClock.sleep(60);
        }
        throw new AssertionError("Accessible control unavailable: " + description);
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo node, Predicate<AccessibilityNodeInfo> predicate) {
        if (node.isVisibleToUser() && context.getPackageName().equals(String.valueOf(node.getPackageName())) && predicate.test(node)) {
            return AccessibilityNodeInfo.obtain(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            final var child = node.getChild(i);
            if (child == null) continue;
            try {
                final var result = find(child, predicate);
                if (result != null) return result;
            } finally { child.recycle(); }
        }
        return null;
    }

    private void activate(Predicate<AccessibilityNodeInfo> predicate, String description) {
        final var node = awaitNode(predicate.and(AccessibilityNodeInfo::isClickable).and(AccessibilityNodeInfo::isEnabled), description);
        try { activate(node, description); } finally { node.recycle(); }
    }

    private void activate(AccessibilityNodeInfo node, String description) {
        assertTrue(talkBackRunning());
        final long deadline = SystemClock.elapsedRealtime() + 6000;
        long focusedSince = 0;
        long nextFocusRequest = 0;
        final var bounds = new Rect();
        final var stableBounds = new Rect();
        while (SystemClock.elapsedRealtime() < deadline) {
            final long now = SystemClock.elapsedRealtime();
            final boolean current = node.refresh() && isActiveOwnedWindow(node.getWindowId());
            if (current && node.isAccessibilityFocused()) {
                node.getBoundsInScreen(bounds);
                // A focused sheet child can still be moving into the touchscreen's viewport.
                if (!node.isVisibleToUser() || bounds.isEmpty() || !touchDisplay.contains(bounds.centerX(), bounds.centerY())) {
                    stableBounds.setEmpty();
                } else if (!stableBounds.equals(bounds)) {
                    stableBounds.set(bounds);
                    focusedSince = now;
                } else if (now - focusedSince >= 350) {
                    hardwareDoubleTap(stableBounds, description);
                    return;
                }
            } else {
                stableBounds.setEmpty();
                if (current && now >= nextFocusRequest) {
                    node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
                    nextFocusRequest = now + 500;
                }
            }
            SystemClock.sleep(40);
        }
        final var actual = automation.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
        try {
            final var actualBounds = new Rect();
            if (actual != null) actual.getBoundsInScreen(actualBounds);
            android.util.Log.i("PurlSettingsTalkBack", "Missing hardware focus: target window=" + node.getWindowId()
                    + " target bounds=" + bounds + " display=" + touchDisplay
                    + " actual window=" + (actual == null ? null : actual.getWindowId())
                    + " actual owned ID=" + (actual != null && context.getPackageName().equals(String.valueOf(actual.getPackageName()))
                            ? actual.getViewIdResourceName() : null) + " actual bounds=" + actualBounds);
        } finally { if (actual != null) actual.recycle(); }
        fail("The exact accessibility focus and visible touch bounds did not settle for " + description);
    }

    private boolean isActiveOwnedWindow(int windowId) {
        final var root = automation.getRootInActiveWindow();
        if (root == null) return false;
        try { return root.getWindowId() == windowId && context.getPackageName().equals(String.valueOf(root.getPackageName())); }
        finally { root.recycle(); }
    }

    private void hardwareDoubleTap(Rect bounds, String description) {
        final String sequence = Integer.toString(++inputSequence);
        android.util.Log.i("P065HardwareTap", inputNonce + " " + sequence + " " + bounds.centerX() + " " + bounds.centerY() + " 2");
        final File receipt = new File(context.getCacheDir(), "p065-touch-receipt");
        final long deadline = SystemClock.elapsedRealtime() + 6000;
        while (SystemClock.elapsedRealtime() < deadline) {
            try {
                if (receipt.isFile() && Files.readString(receipt.toPath()).trim().equals(sequence)) return;
            } catch (java.io.IOException updating) {
                // The host can still be delivering the receipt for this sequence.
            }
            SystemClock.sleep(30);
        }
        fail("No hardware gesture receipt for " + description);
    }
}
