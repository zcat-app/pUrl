package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.UiAutomation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Parcel;
import android.os.SystemClock;
import android.view.View;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.I2pNamesActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.ViewerNetworkDisplay;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Actual ViewRoot/IME/input over a throw-away naming namespace. No routing or network. */
@RunWith(AndroidJUnit4.class)
@crypto.crab.app.purl.tor.IsolatedTorProbe
public final class I2pPresentationDeviceTest {
    @Test public void checkedFirstIdentityDistinguishesNamingRefusalsOffline() throws Exception {
        final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("Only the disposable addresses package", "crypto.crab.app.purl.i2pnames", app.getPackageName());
        requireFocusedCell();
        assertTrue(android.os.Process.is64Bit());
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        assertEquals("1", shell("settings get global airplane_mode_on").trim());
        final var connectivity = app.getSystemService(ConnectivityManager.class);
        assertNotNull(connectivity);
        await(() -> connectivity.getActiveNetwork() == null, "No real default network on the disposable guest");
        I2pRunAdmission.requireAvailable();

        final var noBackup = app.getNoBackupFilesDir().toPath();
        final var routerRoot = noBackup.resolve("i2p-router-v1");
        final var namingRoot = noBackup.resolve("i2p-naming-v1");
        final var record = namingRoot.resolve("current");
        final var marker = namingRoot.resolve("lock");
        assertTrue("Require an absent disposable router namespace", Files.notExists(routerRoot, LinkOption.NOFOLLOW_LINKS));
        assertTrue("Require an absent disposable naming namespace", Files.notExists(namingRoot, LinkOption.NOFOLLOW_LINKS));
        assertEquals(I2pWriterOwnership.IdentityAdmission.CONSENT_REQUIRED, I2pWriterOwnership.identityAdmission(app, false));
        assertEquals(I2pWriterOwnership.IdentityAdmission.ADMITTED, I2pWriterOwnership.identityAdmission(app, true));
        final var session = AndroidI2pNamingSession.get(app);
        assertTrue(session.isUnused());
        final var controller = I2pLifetimeDeviceTest.main(I2pController::get);
        final var parent = (AndroidI2pParentAdmission) I2pBrowsingDeviceTest.field(controller, "parentFacts");
        assertNotNull(parent);
        final var callback = (ConnectivityManager.NetworkCallback) I2pBrowsingDeviceTest.field(parent, "network");
        final var facts = (I2pParentAdmissionFacts) I2pBrowsingDeviceTest.field(parent, "facts");
        final var handler = new Handler(((HandlerThread) I2pBrowsingDeviceTest.field(parent, "networkThread")).getLooper());
        final Network token;
        final Parcel parcel = Parcel.obtain();
        try {
            parcel.writeInt(Integer.MAX_VALUE); // A test token with no issued Android network.
            parcel.setDataPosition(0);
            token = Network.CREATOR.createFromParcel(parcel);
        } finally { parcel.recycle(); }
        assertNull(connectivity.getNetworkCapabilities(token));
        assertNoNamingProbeWorker(app);
        final var preferences = SharedPreferencesUtils.getSharedPreferences(app);
        final boolean hadScriptsPreference = preferences.contains("APP_USE_JS");
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(app);
        try {
            SharedPreferencesUtils.setAppUseJavascript(app, false);
            runNamingProbeCallback(handler, () -> {
                assertNull("No existing default-network observation", parent.snapshot().network.token);
                callback.onAvailable(token);
                final var registration = (I2pParentAdmissionFacts.Registration) parent.snapshot().registration;
                // Supply positive facts only inside this process. Android remains disconnected.
                final var yes = I2pParentAdmissionFacts.Signal.YES;
                facts.capabilities(registration, token, yes, yes, yes, yes);
                callback.onBlockedStatusChanged(token, false);
            });

            assertNamingRefusal(app, controller, parent, token, I2pNamingStore.Status.NEVER_INITIALIZED,
                    R.string.i2p_address_missing);
            assertTrue("Observation creates no accepted record", Files.notExists(record, LinkOption.NOFOLLOW_LINKS));
            assertArrayEquals(new byte[0], Files.readAllBytes(marker));
            assertBusyAndCancellation(app);
            assertTrue(Files.notExists(record, LinkOption.NOFOLLOW_LINKS));
            assertArrayEquals(new byte[0], Files.readAllBytes(marker));
            // Simulate a surviving router paired with a lost list. Even on this disposable
            // installation the original namespace must be positively absent before setup.
            Files.createDirectory(routerRoot);
            try {
                assertFullAddressPreflight(app, false);
                try (ActivityScenario<I2pNamesActivity> manual = ActivityScenario.launch(
                        new Intent(app, I2pNamesActivity.class));
                     var finish = BoundedActivityAction.finishBeforeClose(manual)) {
                    await(() -> {
                        final var blocked = new java.util.concurrent.atomic.AtomicBoolean();
                        BoundedActivityAction.onActivity(manual, a -> {
                            final TextView status = a.findViewById(R.id.i2p_names_status);
                            blocked.set(status.isShown() && a.getString(R.string.i2p_first_use_blocked).contentEquals(status.getText())
                                    && !a.findViewById(R.id.i2p_names_add_entry).isEnabled()
                                    && !a.findViewById(R.id.i2p_names_setup_empty).isShown());
                        });
                        return blocked.get();
                    }, "Surviving router blocks manual setup and Add before confirmation");
                }
                await(session::isUnused, "Manual refusal releases the writer");
                assertTrue(Files.notExists(record, LinkOption.NOFOLLOW_LINKS));
                assertArrayEquals(new byte[0], Files.readAllBytes(marker));
            } finally { Files.delete(routerRoot); }
            assertFullAddressPreflight(app, true);
            try (var store = AndroidI2pNamingFiles.open(app)) {
                final var empty = store.refresh().snapshot;
                assertEquals(1, empty.generation);
                assertTrue(empty.entries.isEmpty());
            }
            final byte[] acceptedRecord = Files.readAllBytes(record);
            final byte[] acceptedMarker = Files.readAllBytes(marker);
            assertArrayEquals(new byte[]{1}, acceptedMarker);
            assertFullAddressPreflight(app, true);
            assertArrayEquals(acceptedRecord, Files.readAllBytes(record));
            assertNamingRefusal(app, controller, parent, token, I2pNamingStore.Status.PRESENT,
                    R.string.i2p_address_missing);
            assertArrayEquals(acceptedRecord, Files.readAllBytes(record));
            assertArrayEquals(acceptedMarker, Files.readAllBytes(marker));

            final byte[] damagedRecord = {1, 2, 3};
            Files.write(record, damagedRecord, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            assertNamingRefusal(app, controller, parent, token, I2pNamingStore.Status.CORRUPT,
                    R.string.i2p_names_corrupt);
            assertArrayEquals(damagedRecord, Files.readAllBytes(record));
            assertArrayEquals(acceptedMarker, Files.readAllBytes(marker));
            assertTrue("No I2P identity or router state was created", Files.notExists(routerRoot, LinkOption.NOFOLLOW_LINKS));
            assertNoNamingProbeWorker(app);
        } finally {
            try {
                runNamingProbeCallback(handler, () -> callback.onLost(token));
                assertNull(parent.networkFor(parent.snapshot()));
                await(session::isUnused, "Naming reader released its real file owner");
                if (Files.isDirectory(namingRoot, LinkOption.NOFOLLOW_LINKS)) {
                    Files.deleteIfExists(record);
                    Files.deleteIfExists(marker);
                    Files.delete(namingRoot);
                }
            } finally {
                if (hadScriptsPreference) SharedPreferencesUtils.setAppUseJavascript(app, previousScripts);
                else assertTrue(preferences.edit().remove("APP_USE_JS").commit());
            }
        }
    }

    private static void assertBusyAndCancellation(Context app) {
        final var session = AndroidI2pNamingSession.get(app);
        final var held = session.tryOpen();
        assertNotNull(held);
        final var intent = new Intent(app, I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,
                "http://" + "a".repeat(52) + ".b32.i2p/");
        try (ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(intent);
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.await(scenario, a -> {
                final View cancel = a.findViewById(R.id.i2p_visit_cancel);
                return cancel != null && cancel.isShown() && cancel.isEnabled()
                        && I2pBrowsingDeviceTest.field(a, "namingCheck") != null;
            }, 5000, "Busy check is cancellable");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertTrue(a.findViewById(R.id.i2p_visit_cancel).performClick());
                assertNull(I2pBrowsingDeviceTest.field(a, "namingCheck"));
                assertNull(I2pBrowsingDeviceTest.field(a, "confirmation"));
            });
            scenario.recreate();
            I2pBrowsingDeviceTest.awaitAction(scenario, R.string.i2p_names_refresh);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.i2p_names_refresh),
                        a.<TextView>findViewById(R.id.i2p_visit_start).getText().toString());
                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
            });
            I2pBrowsingDeviceTest.await(scenario, a -> a.getString(R.string.i2p_addresses_busy)
                            .contentEquals(a.<TextView>findViewById(R.id.viewer_route_reason).getText()),
                    7000, "Bounded busy refusal without writer retirement");
            held.close();
            await(session::isUnused, "Only the held editor releases its writer");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertNull(I2pBrowsingDeviceTest.field(a, "confirmation"));
                assertNull(I2pBrowsingDeviceTest.preparation(a));
                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
            });
            I2pBrowsingDeviceTest.awaitAction(scenario, R.string.i2p_names_title);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertEquals(a.getString(R.string.i2p_names_title),
                        a.<TextView>findViewById(R.id.i2p_visit_start).getText().toString());
                assertFalse((Boolean) I2pBrowsingDeviceTest.field(a, "mayOfferInitialOpen"));
            });
        } finally { held.close(); }
    }

    private static void assertFullAddressPreflight(Context app, boolean freshOrPresent) {
        final String url = "http://" + "a".repeat(52) + ".b32.i2p/";
        final var intent = new Intent(app, I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
        try (ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(intent);
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, freshOrPresent ? R.string.i2p_visit_start : R.string.i2p_names_refresh);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(AndroidI2pNamingSession.get(app).isUnused());
                assertNull(I2pBrowsingDeviceTest.field(activity, "confirmation"));
                assertNull(I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
                final TextView start = activity.findViewById(R.id.i2p_visit_start);
                if (!freshOrPresent) {
                    assertEquals(activity.getString(R.string.i2p_names_refresh), start.getText().toString());
                    assertEquals(activity.getString(R.string.i2p_first_use_blocked),
                            activity.<TextView>findViewById(R.id.viewer_route_reason).getText().toString());
                    return;
                }
                assertEquals(activity.getString(R.string.i2p_visit_start), start.getText().toString());
                assertTrue(start.performClick());
            });
            if (!freshOrPresent) return;
            I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (AlertDialog) I2pBrowsingDeviceTest.field(activity, "confirmation");
                assertNotNull(dialog);
                assertNotNull(dialog.findViewById(R.id.viewer_connect_and_open));
                final CheckBox consent = dialog.findViewById(R.id.i2p_first_identity_consent);
                assertNotNull("No router identity exists in this disposable fixture", consent);
                assertFalse(consent.isChecked());
                assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
                assertFalse(dialog.findViewById(R.id.viewer_connect_and_open).isEnabled());
                assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
            });
        }
    }

    private static void assertNamingRefusal(Context app, I2pController controller, AndroidI2pParentAdmission parent,
                                            Network token, I2pNamingStore.Status status, int reason) {
        final String url = "http://first-use-probe.i2p/";
        final var intent = new Intent(app, I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
        try (ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(intent);
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, status == I2pNamingStore.Status.CORRUPT
                    ? R.string.i2p_names_refresh : R.string.i2p_address_add);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertNull(app.getSystemService(ConnectivityManager.class).getActiveNetwork());
                assertEquals(token, parent.networkFor(parent.snapshot()));
                assertEquals(I2pController.StartRefusal.NONE, controller.startRefusal(activity, I2pVisitDestination.parse(url)));
                assertNull(I2pBrowsingDeviceTest.field(activity, "confirmation"));
                assertEquals(status == I2pNamingStore.Status.CORRUPT ? ViewerNetworkDisplay.Stage.BLOCKED
                        : ViewerNetworkDisplay.Stage.NOT_STARTED, activity.i2pNetworkStage());
                assertEquals(activity.getString(status == I2pNamingStore.Status.CORRUPT
                                ? R.string.i2p_names_refresh : R.string.i2p_address_add),
                        activity.<TextView>findViewById(R.id.i2p_visit_start).getText().toString());
                final String expected = activity.getString(reason);
                for (int id : new int[]{R.id.viewer_route_reason, R.id.i2p_visit_load_reason}) {
                    assertEquals(expected, ((TextView) activity.findViewById(id)).getText().toString());
                }
                assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
                assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
                assertNull(I2pBrowsingDeviceTest.preparation(activity));
                assertNull(I2pBrowsingDeviceTest.field(controller, "active"));
                assertEquals(NativeFormProxyCoordinator.Availability.IDLE, NativeFormProxyCoordinator.getInstance(app).availability());
            });
        }
    }

    private static void runNamingProbeCallback(Handler handler, Runnable action) throws Exception {
        final var task = new FutureTask<Void>(action, null);
        assertTrue(handler.post(task));
        try { task.get(3, TimeUnit.SECONDS); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }

    private static void assertNoNamingProbeWorker(Context app) throws Exception {
        final String appProcess = app.getPackageName();
        final int pid = android.os.Process.myPid();
        final int uid = android.os.Process.myUid();
        assertEquals("Instrumentation uses the target application's main process", appProcess, Application.getProcessName());
        assertEquals("Instrumentation uses the target application's UID", app.getApplicationInfo().uid, uid);
        final String process = appProcess + I2pPreparationProtocol.PROCESS_SUFFIX;
        final var manager = app.getSystemService(ActivityManager.class);
        assertNotNull(manager);
        final var running = manager.getRunningAppProcesses();
        assertNotNull(running);
        assertTrue("ActivityManager sees the exact live app process", running.stream().anyMatch(
                entry -> entry.pid == pid && entry.uid == uid && appProcess.equals(entry.processName)));
        assertTrue(running.stream().noneMatch(entry -> process.equals(entry.processName)));

        // UiAutomation executes an argument string directly, so filter the logcat stream here.
        final String prefix = "ActivityManager: Start proc ";
        final String appStart = prefix + pid + ":" + appProcess + "/";
        final String workerRole = process + "/";
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        boolean observedAppStart = false;
        int characters = 0;
        try (var descriptor = automation.executeShellCommand("logcat -b main -b system -d -v threadtime -s ActivityManager:I");
             var reader = new BufferedReader(new InputStreamReader(new FileInputStream(descriptor.getFileDescriptor()),
                     StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                characters += line.length() + 1;
                assertTrue("Bounded ActivityManager log", characters <= 8 * 1024 * 1024);
                final int message = line.indexOf(prefix);
                if (message < 0) continue;
                if (line.startsWith(appStart, message)) observedAppStart = true;
                final int role = line.indexOf(':', message + prefix.length());
                assertFalse("No private preparation process started after the current app start",
                        observedAppStart && role >= 0 && line.startsWith(workerRole, role + 1));
            }
        }
        assertTrue("ActivityManager log covers the current disposable app start (PID " + pid
                + ", " + characters + " characters read)", observedAppStart);
    }

    @Test public void replacementReadingUsesTheNewFrameAndRealScrollInputs() throws Exception {
        requireFocusedCell();
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context app = instrumentation.getTargetContext();
        final Appearance appearance = SharedPreferencesUtils.getAppearance(app);
        final String language = SharedPreferencesUtils.getAppLanguage(app);
        final String scale = shell("settings get system font_scale").trim();
        final var holder = AndroidI2pNamingSession.class.getDeclaredField("instance");
        holder.setAccessible(true);
        final I2pNamingSession previous = (I2pNamingSession) holder.get(null);
        assertTrue("Never replace an active owner", previous == null || previous.isUnused());
        final File parent = Files.createTempDirectory(app.getNoBackupFilesDir().toPath(), "p058-ui-").toFile();
        final Context local = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public File getNoBackupFilesDir() { return parent; }
        };
        final var worker = Executors.newSingleThreadExecutor();
        final var session = new I2pNamingSession(() -> AndroidI2pNamingFiles.open(local), worker);
        ActivityScenario<Activity> screen = null;
        try {
            SharedPreferencesUtils.setAppLanguage(app, "en");
            try (var store = AndroidI2pNamingFiles.open(local)) {
                final var initial = store.refresh();
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(store.prepare(initial,
                        List.of(new I2pNamingCodec.Entry("synthetic.i2p", destination(1), "Synthetic source used to verify scrolling and input. ".repeat(8))))).status);
            }
            final File accepted = new File(parent, "i2p-naming-v1/current");
            final byte[] bytes = Files.readAllBytes(accepted.toPath());
            holder.set(null, session);
            for (float font : new float[]{1, 2}) for (var skin : Appearance.Skin.values()) {
                shell("settings put system font_scale " + font);
                SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
                screen = ActivityScenario.launch(new android.content.Intent(app, I2pNamesActivity.class));
                final var current = screen;
                await(() -> read(current, a -> Math.abs(a.getResources().getConfiguration().fontScale - font) < .01f
                        && a.findViewById(R.id.i2p_names_add_entry) != null
                        && a.findViewById(R.id.i2p_names_add_entry).isEnabled()), "Font and naming read settled");
                onView(withId(R.id.i2p_names_row_name)).perform(click());
                onView(withId(R.id.i2p_names_edit_selected)).perform(scrollTo(), click());
                BoundedActivityAction.onActivity(current, a -> {
                    ((EditText) a.findViewById(R.id.i2p_names_destination)).setText(destinationUnchecked(2));
                    // Cover keyboard reading with a real source note and its explicit
                    // empty marker; neither may require reading decorative padding.
                    if (font == 2) ((EditText) a.findViewById(R.id.i2p_names_provenance)).setText("");
                });
                BoundedActivityAction.onActivity(current, a -> {
                    final EditText field = a.findViewById(R.id.i2p_names_destination);
                    field.requestFocus(); field.setSelection(0); field.scrollTo(0, 0);
                });
                onView(withId(R.id.i2p_names_destination)).perform(scrollTo(), swipeUp());
                assertTrue("Touch scrolls the bounded Destination text", read(current,
                        a -> a.findViewById(R.id.i2p_names_destination).getScrollY() > 0));
                assertEquals("Touch preserves the complete Destination", destinationUnchecked(2), read(current,
                        a -> ((EditText) a.findViewById(R.id.i2p_names_destination)).getText().toString()));
                BoundedActivityAction.onActivity(current, a -> {
                    final EditText field = a.findViewById(R.id.i2p_names_destination);
                    field.requestFocus();
                    field.requestRectangleOnScreen(new Rect(0, 0, field.getWidth(), Math.min(field.getHeight(), 48)), true);
                    ((android.view.inputmethod.InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, 0);
                });
                await(() -> read(current, a -> {
                    final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(a.findViewById(R.id.i2p_names_root));
                    return insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                }), "Real IME shown");
                try {
                    tapReachable(R.id.i2p_names_replace, true);
                    await(() -> read(current, a -> a.findViewById(R.id.i2p_names_cancel).isShown()), "Review shown");
                } catch (AssertionError | RuntimeException failure) {
                    String detail = "unavailable";
                    try { detail = read(current, I2pPresentationDeviceTest::replaceState); }
                    catch (AssertionError | RuntimeException diagnostic) { failure.addSuppressed(diagnostic); }
                    throw new AssertionError("Replace with keyboard open, " + skin + "/" + font + " " + detail, failure);
                }
                await(() -> read(current, a -> {
                    final View heading = a.findViewById(R.id.i2p_names_review_title);
                    final var rect = new Rect();
                    final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(a.findViewById(R.id.i2p_names_root));
                    return heading.isFocused() && heading.getGlobalVisibleRect(rect) && rect.height() == heading.getHeight()
                            && insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                }), "Review begins at its heading with the editor keyboard closed");
                instrumentation.waitForIdleSync();
                assertEquals("Initial gate follows the skin", skin == Appearance.Skin.CLEAR,
                        read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
                if (skin == Appearance.Skin.ZORRO) {
                    for (int input = 0; input < 3; input++) {
                        if (input > 0) {
                            tapReachable(R.id.i2p_names_cancel);
                            await(() -> read(current, a -> a.findViewById(R.id.i2p_names_replace).isEnabled()), "Cancelled review owner is ready");
                            onView(withId(R.id.i2p_names_replace)).perform(scrollTo(), click());
                            instrumentation.waitForIdleSync();
                            assertFalse("Another candidate starts unread", read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
                        }
                        final int navigation = input;
                        // Follow the user's ordinary Tab traversal from the newly focused
                        // heading. ScrollView.requestFocus() instead focuses its first
                        // selectable identity, whose arrows are text-selection commands.
                        if (navigation == 1) assertTrue("Keyboard starts at the review heading", read(current,
                                a -> a.findViewById(R.id.i2p_names_review_title).isFocused()));
                        final var keyboardTrace = new java.util.ArrayList<String>();
                        for (int step = 0; step < (navigation == 1 ? 64 : 128) && !read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()); step++) {
                            if (input == 0) onView(withId(R.id.i2p_names_scroll)).perform(slowPageSwipe(true));
                            else if (navigation == 1) {
                                if (keyboardTrace.size() < 72) keyboardTrace.add("before " + read(current, I2pPresentationDeviceTest::keyboardGeometry));
                                // Ctrl+End explicitly reveals the end of a selectable value;
                                // PageDown may be a no-op when its caret already sits there.
                                if (read(current, a -> a.getCurrentFocus() instanceof TextView value && value.isTextSelectable()))
                                    controlEnd();
                                if (keyboardTrace.size() < 72) keyboardTrace.add("end " + read(current, I2pPresentationDeviceTest::keyboardGeometry));
                                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                            }
                            else BoundedActivityAction.onActivity(current, a -> assertTrue("Accessibility scroll handled",
                                    a.findViewById(R.id.i2p_names_scroll).performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null)));
                            SystemClock.sleep(navigation == 1 ? 35 : 350);
                        }
                        if (navigation == 1) android.util.Log.i("P058Keyboard", skin + "/" + font + " " + String.join(" | ", keyboardTrace));
                        assertTrue("Reading opens Accept: " + skin + "/" + font + "/input=" + input + " " + read(current, I2pPresentationDeviceTest::gateGeometry) + " trace=" + String.join(" | ", keyboardTrace), read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
                        onView(withId(R.id.i2p_names_scroll)).perform(slowPageSwipe(false));
                        assertTrue("Scroll-back retains reading", read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
                    }
                    current.recreate();
                    await(() -> read(current, a -> a.findViewById(R.id.i2p_names_cancel).isShown()), "Review survives recreation");
                    assertFalse("Recreated review starts unread", read(current, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
                }
                tapReachable(R.id.i2p_names_cancel);
                assertArrayEquals("Cancel never writes", bytes, Files.readAllBytes(accepted.toPath()));
                BoundedActivityAction.finishBeforeClose(current).close(); current.close(); screen = null;
                await(session::isUnused, "Editor retired");
            }
        } finally {
            if (screen != null) { BoundedActivityAction.finishBeforeClose(screen).close(); screen.close(); }
            await(session::isUnused, "Original test owner released");
            holder.set(null, previous);
            worker.shutdown(); assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
            SharedPreferencesUtils.updateAppearance(app, ignored -> appearance);
            SharedPreferencesUtils.setAppLanguage(app, language);
            if ("null".equals(scale)) shell("settings delete system font_scale");
            else { assertTrue(scale.matches("[0-9.]+")); shell("settings put system font_scale " + scale); }
            try (var files = Files.walk(parent.toPath())) {
                for (var path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    @Test public void compactCausesAndWaitingGuidanceStayReachableWithoutStartingI2p() throws Exception {
        requireFocusedCell();
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context app = instrumentation.getTargetContext();
        final Appearance appearance = SharedPreferencesUtils.getAppearance(app);
        final String language = SharedPreferencesUtils.getAppLanguage(app);
        final String scale = shell("settings get system font_scale").trim();
        try {
            for (float font : new float[]{1, 2}) for (var skin : Appearance.Skin.values()) {
                shell("settings put system font_scale " + font);
                SharedPreferencesUtils.setAppLanguage(app, "ru");
                SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT));
                final var intent = new android.content.Intent(app, I2pVisitActivity.class)
                        .putExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://synthetic.i2p:1/");
                try (ActivityScenario<Activity> screen = ActivityScenario.launch(intent)) {
                    await(() -> read(screen, a -> Math.abs(a.getResources().getConfiguration().fontScale - font) < .01f), "Font settled");
                    instrumentation.waitForIdleSync();
                    try { await(() -> read(screen, I2pPresentationDeviceTest::stateBarSettled), "Actual layout settled"); }
                    catch (AssertionError failure) { throw new AssertionError(skin + "/" + font + " " + read(screen, I2pPresentationDeviceTest::barGeometry), failure); }
                    assertFalse("Unsupported port cannot start", read(screen, a -> a.findViewById(R.id.i2p_visit_start).isEnabled()));
                    assertFalse("No route permits Load", read(screen, a -> a.findViewById(R.id.i2p_visit_load).isEnabled()));
                    BoundedActivityAction.onActivity(screen, a -> {
                        final TextView reason = a.findViewById(R.id.i2p_visit_load_reason);
                        assertEquals(a.getString(R.string.i2p_visit_destination_refused), reason.getText().toString());
                        assertLeadVisible(a, reason);
                        for (int id : new int[]{R.id.i2p_visit_start, R.id.i2p_visit_load}) {
                            final TextView button = a.findViewById(id);
                            assertEquals("Whole action word: " + skin + "/" + font + "/" + a.getResources().getResourceEntryName(id)
                                    + " text=" + button.getText() + " width=" + button.getWidth() + " padding=" + button.getCompoundPaddingLeft() + "," + button.getCompoundPaddingRight()
                                    + " desired=" + android.text.Layout.getDesiredWidth(button.getText(), button.getPaint())
                                    + " bar=" + ((android.widget.LinearLayout) a.findViewById(R.id.viewer_state_bar)).getOrientation(), 1, button.getLayout().getLineCount());
                            assertEquals(1, button.getText().toString().split("\\s+").length);
                        }
                        assertNotEquals(View.VISIBLE, a.findViewById(R.id.viewer_details_sheet).getVisibility());
                        // Controlled waiting input uses the production presenter, with every network action disabled.
                        I2pVisitPresentation.apply(a.findViewById(R.id.main), new I2pVisitPresentation.Panel(
                                a.getString(R.string.i2p_visit_connecting), a.getString(R.string.i2p_visit_load_unavailable),
                                "", a.getString(R.string.i2p_visit_one_minute), true, false, false, false, false, false, false));
                    });
                    instrumentation.waitForIdleSync();
                    final String full = read(screen, a -> ((TextView)a.findViewById(R.id.i2p_visit_load_reason)).getText().toString());
                    for (int step = 0; step < 48 && !read(screen, a -> fullyReached(a, R.id.i2p_visit_load_reason)); step++) {
                        BoundedActivityAction.onActivity(screen, a -> a.findViewById(R.id.viewer_notices).performAccessibilityAction(
                                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null));
                        SystemClock.sleep(250);
                    }
                    assertTrue("Waiting guidance end is reachable", read(screen, a -> fullyReached(a, R.id.i2p_visit_load_reason)));
                    assertEquals("No text is removed", full, read(screen, a -> ((TextView)a.findViewById(R.id.i2p_visit_load_reason)).getText().toString()));
                    assertFalse("Still no Start authority", read(screen, a -> a.findViewById(R.id.i2p_visit_start).isEnabled()));
                    BoundedActivityAction.finishBeforeClose(screen).close();
                }
            }
        } finally {
            SharedPreferencesUtils.updateAppearance(app, ignored -> appearance);
            SharedPreferencesUtils.setAppLanguage(app, language);
            if ("null".equals(scale)) shell("settings delete system font_scale");
            else { assertTrue(scale.matches("[0-9.]+")); shell("settings put system font_scale " + scale); }
        }
    }
    private static void controlEnd() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final long down = SystemClock.uptimeMillis();
        final int meta = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON;
        instrumentation.sendKeySync(new KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_CTRL_LEFT, 0, meta));
        try {
            instrumentation.sendKeySync(new KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MOVE_END, 0, meta));
            instrumentation.sendKeySync(new KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MOVE_END, 0, meta));
        } finally {
            instrumentation.sendKeySync(new KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CTRL_LEFT, 0, 0));
        }
    }
    private static String keyboardGeometry(Activity activity) {
        final View focus = activity.getCurrentFocus();
        final ScrollView scroll = activity.findViewById(R.id.i2p_names_scroll);
        final int[] origin = new int[2]; scroll.getLocationOnScreen(origin);
        final var out = new StringBuilder("window=").append(activity.hasWindowFocus()).append(" scroll=").append(scroll.getScrollY())
                .append(" viewport=").append(origin[1]).append("..").append(origin[1] + scroll.getHeight());
        if (focus != null) {
            out.append(" focus=").append(focus.getId());
            if (focus instanceof TextView value) out.append(" selection=").append(value.getSelectionStart()).append(':')
                    .append(value.getSelectionEnd()).append('/').append(value.length());
        }
        for (int id : new int[]{R.id.i2p_names_old_container, R.id.i2p_names_new_container}) {
            final View group = activity.findViewById(id); final int[] location = new int[2]; group.getLocationOnScreen(location);
            out.append(" mapBottom=").append(location[1] + group.getHeight());
        }
        return out.toString();
    }

    private static void assertLeadVisible(Activity activity, TextView reason) {
        final ScrollView scroll = activity.findViewById(R.id.viewer_notices);
        int end = reason.getText().toString().indexOf('.');
        if (end < 0) end = reason.length() - 1;
        final int[] location = new int[2]; reason.getLocationOnScreen(location);
        final Rect window = new Rect(); assertTrue(scroll.getGlobalVisibleRect(window));
        assertTrue("Specific lead starts in view", location[1] >= window.top);
        final var layout = reason.getLayout();
        final int lastLine = layout.getLineForOffset(end);
        final int baseline = location[1] + reason.getBaseline() - reason.getScrollY();
        int firstInk = Integer.MAX_VALUE, lastInk = Integer.MIN_VALUE;
        for (int line = 0; line <= lastLine; line++) {
            final var ink = new Rect();
            reason.getPaint().getTextBounds(reason.getText().toString(), layout.getLineStart(line),
                    Math.min(end + 1, layout.getLineEnd(line)), ink);
            final int lineBaseline = baseline + layout.getLineBaseline(line) - layout.getLineBaseline(0);
            firstInk = Math.min(firstInk, lineBaseline + ink.top);
            lastInk = Math.max(lastInk, lineBaseline + ink.bottom);
        }
        // Line boxes include blank font descent. Check every lead glyph instead of
        // rejecting fully visible text for unused space below its final baseline.
        assertTrue("Complete specific lead ink fits: zorro=" + crypto.crab.app.purl.ui.AppearanceActivity.isZorro(activity)
                + " font=" + activity.getResources().getConfiguration().fontScale + " ink=" + firstInk + ".." + lastInk
                + " viewport=" + window + " text=" + reason.getText() + " " + barGeometry(activity),
                firstInk >= window.top && lastInk <= window.bottom);
    }
    private static boolean fullyReached(Activity activity, int id) {
        final View text = activity.findViewById(id), scroll = activity.findViewById(R.id.viewer_notices);
        final Rect window = new Rect(); if (!scroll.getGlobalVisibleRect(window)) return false;
        final int[] location = new int[2]; text.getLocationOnScreen(location);
        return location[1] + text.getHeight() <= window.bottom && location[1] + text.getHeight() > window.top;
    }

    private static String gateGeometry(Activity activity) {
        final ScrollView scroll = activity.findViewById(R.id.i2p_names_scroll);
        final var out = new StringBuilder("scroll=").append(scroll.getScrollY()).append(" height=").append(scroll.getHeight())
                .append(" content=").append(scroll.getChildAt(0).getHeight()).append(" rootRequested=").append(activity.findViewById(R.id.i2p_names_root).isLayoutRequested());
        final View focus = activity.getCurrentFocus();
        out.append(" focus=").append(focus == null ? "none" : focus.getClass().getSimpleName() + "/" + focus.getId());
        for (String name : new String[]{"reviewPositionPending", "reviewRead", "gated"}) try {
            final var field = I2pNamesActivity.class.getDeclaredField(name); field.setAccessible(true);
            out.append(" ").append(name).append("=").append(field.get(activity));
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        return out.toString();
    }
    private static String barGeometry(Activity activity) {
        final var bar = (android.widget.LinearLayout)activity.findViewById(R.id.viewer_state_bar);
        final var out = new StringBuilder("rootRequested=").append(activity.findViewById(R.id.main).isLayoutRequested())
                .append(" bar=").append(bar.getWidth()).append("x").append(bar.getHeight()).append(" orientation=").append(bar.getOrientation())
                .append(" requested=").append(bar.isLayoutRequested()).append(" padding=").append(bar.getPaddingLeft()).append(",").append(bar.getPaddingRight());
        for (int i = 0; i < bar.getChildCount(); i++) {
            final View child = bar.getChildAt(i); if (child.getVisibility() != View.VISIBLE) continue;
            final var p = (android.widget.LinearLayout.LayoutParams)child.getLayoutParams();
            out.append(" child=").append(activity.getResources().getResourceEntryName(child.getId())).append(" size=").append(child.getWidth()).append("x").append(child.getHeight())
                    .append(" requested=").append(child.isLayoutRequested()).append(" lp=").append(p.width).append("/").append(p.weight)
                    .append(" margins=").append(p.leftMargin).append(",").append(p.rightMargin);
            if (child instanceof TextView text) out.append(" lines=").append(text.getLineCount()).append(" text=").append(text.getText());
        }
        return out.toString();
    }
    private static boolean stateBarSettled(Activity activity) {
        final View start = activity.findViewById(R.id.i2p_visit_start);
        final View load = activity.findViewById(R.id.i2p_visit_load);
        if (start == null || load == null || !start.isLaidOut() || !load.isLaidOut()) return false;
        final var bar = (android.widget.LinearLayout)activity.findViewById(R.id.viewer_state_bar);
        if (activity.findViewById(R.id.main).isLayoutRequested() || bar.isLayoutRequested() || bar.getWidth() == 0) return false;
        for (int i = 0; i < bar.getChildCount(); i++) {
            final View child = bar.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.isLayoutRequested() || child.getWidth() == 0) return false;
            if (bar.getOrientation() == android.widget.LinearLayout.VERTICAL) {
                final var params = (android.widget.LinearLayout.LayoutParams)child.getLayoutParams();
                if (child.getWidth() != bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight() - params.leftMargin - params.rightMargin) return false;
            }
        }
        return true;
    }
    private static androidx.test.espresso.ViewAction slowPageSwipe(boolean forward) {
        final androidx.test.espresso.action.CoordinatesProvider lower = view -> pagePoint(view, .8f);
        final androidx.test.espresso.action.CoordinatesProvider upper = view -> pagePoint(view, .2f);
        return new androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.SLOW,
                forward ? lower : upper, forward ? upper : lower, androidx.test.espresso.action.Press.FINGER);
    }
    private static float[] pagePoint(View view, float fraction) {
        final var visible = new Rect(); assertTrue("Scroll viewport is visible", view.getGlobalVisibleRect(visible));
        // Keep gestures inside content. A swipe from the raw bottom edge may be
        // Android's Overview gesture on edge-to-edge/gesture-navigation cells.
        return new float[]{visible.exactCenterX(), visible.top + visible.height() * fraction};
    }
    private static String replaceState(Activity activity) {
        final var editor = (I2pNamingSession.Editor) I2pBrowsingDeviceTest.field(activity, "editor");
        final View button = activity.findViewById(R.id.i2p_names_replace);
        final var bounds = new Rect();
        final boolean visible = button.getGlobalVisibleRect(bounds);
        final ScrollView page = activity.findViewById(R.id.i2p_names_scroll);
        final Rect viewport = new Rect();
        page.getGlobalVisibleRect(viewport);
        final TextView message = activity.findViewById(R.id.i2p_names_editor_message);
        return "scene=" + I2pBrowsingDeviceTest.field(activity, "scene")
                + " phase=" + (editor == null ? "none" : editor.view().phase)
                + " enabled=" + button.isEnabled() + " visible=" + visible + " bounds=" + bounds
                + " viewport=" + viewport + " scrollY=" + page.getScrollY()
                + " canScrollDown=" + page.canScrollVertically(1)
                + " imeBottom=" + visibleImeBottom(button)
                + " feedback=" + (message.isShown() ? message.getText() : "none");
    }

    private static int visibleImeBottom(View view) {
        final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(view);
        final int ime = androidx.core.view.WindowInsetsCompat.Type.ime();
        return insets != null && insets.isVisible(ime) ? insets.getInsets(ime).bottom : -1;
    }

    private static void tapReachable(int id) { tapReachable(id, false); }

    private static void settleTarget(androidx.test.espresso.UiController ui, View view, boolean requireIme) {
        final int[] previous = new int[2]; view.getLocationOnScreen(previous);
        int priorIme = requireIme ? visibleImeBottom(view) : -1;
        int stable = 0;
        for (int frame = 0; frame < 40 && stable < 3; frame++) {
            ui.loopMainThreadForAtLeast(50);
            final int[] position = new int[2]; view.getLocationOnScreen(position);
            final int ime = requireIme ? visibleImeBottom(view) : -1;
            if (!view.isLayoutRequested() && java.util.Arrays.equals(previous, position)
                    && (!requireIme || ime >= 0 && ime == priorIme && !view.getRootView().isLayoutRequested()))
                stable++;
            else stable = 0;
            priorIme = ime;
            System.arraycopy(position, 0, previous, 0, 2);
        }
        assertTrue("Target stops moving before touch", stable >= 3);
    }

    private static void revealReplace(androidx.test.espresso.UiController ui, View button) {
        final ScrollView page = button.getRootView().findViewById(R.id.i2p_names_scroll);
        final View field = page.findViewById(R.id.i2p_names_destination);
        final long deadline = SystemClock.elapsedRealtime() + 12000;
        for (int count = 0; ; count++) {
            settleTarget(ui, button, true);
            final Rect viewport = new Rect(), clipped = new Rect(), window = new Rect();
            page.getWindowVisibleDisplayFrame(window);
            assertTrue("Editor viewport above the keyboard", page.getGlobalVisibleRect(viewport)
                    && viewport.intersect(window));
            if (button.getGlobalVisibleRect(clipped) && viewport.contains(clipped)
                    && isDisplayingAtLeast(90).matches(button)) return;
            assertTrue("Bounded real scrolling to Replace", count < 10 && SystemClock.elapsedRealtime() < deadline);

            // The Destination and Source fields own vertical gestures within their bounds.
            // Swipe the surrounding page through the padding to the left of those fields.
            final int[] fieldLocation = new int[2], actionLocation = new int[2];
            field.getLocationOnScreen(fieldLocation);
            button.getLocationOnScreen(actionLocation);
            final float x = viewport.left + (fieldLocation[0] - viewport.left) * .75f;
            assertTrue("Page gutter outside nested inputs", x > viewport.left && x < fieldLocation[0]);
            final boolean down = actionLocation[1] + button.getHeight() > viewport.bottom;
            assertTrue("Editor can scroll toward Replace", page.canScrollVertically(down ? 1 : -1));
            final float upper = viewport.top + viewport.height() * .22f;
            final float lower = viewport.top + viewport.height() * .78f;
            new androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.SLOW,
                    v -> new float[]{x, down ? lower : upper}, v -> new float[]{x, down ? upper : lower},
                    androidx.test.espresso.action.Press.FINGER).perform(ui, page);
        }
    }

    private static void tapReachable(int id, boolean requireIme) {
        final var delivered = new java.util.concurrent.atomic.AtomicInteger();
        onView(withId(id)).perform(new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<View> getConstraints() { return withEffectiveVisibility(Visibility.VISIBLE); }
            @Override public String getDescription() { return "Reveal control and wait for stable target coordinates"; }
            @Override public void perform(androidx.test.espresso.UiController ui, View view) {
                if (requireIme) revealReplace(ui, view);
                else {
                    if (!isDisplayingAtLeast(90).matches(view)) scrollTo().perform(ui, view);
                    settleTarget(ui, view, false);
                }
                if (requireIme) {
                    assertTrue("IME is still open immediately before Replace", visibleImeBottom(view) >= 0);
                    assertTrue("Replace enabled before touch", view.isEnabled());
                    assertTrue("Replace visible after keyboard settles", isDisplayingAtLeast(90).matches(view));
                }
                view.setOnTouchListener((target, event) -> {
                    if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) delivered.getAndUpdate(v -> v | 1);
                    if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) delivered.getAndUpdate(v -> v | 2);
                    return false; // observe only; the production button retains its click handler
                });
            }
        }, click());
        assertEquals("The physical tap reached the actual control (DOWN and UP)", 3, delivered.get());
    }
    @Test public void installedTalkBackCanNavigateDetailsAndMenu() throws Exception {
        requireFocusedCell();
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var app = instrumentation.getTargetContext();
        assertTrue(app.getPackageName().endsWith(".i2pnames"));
        var accessibility = app.getSystemService(android.view.accessibility.AccessibilityManager.class);
        var component = new android.content.ComponentName("com.google.android.marvin.talkback",
                "com.google.android.marvin.talkback.TalkBackService");
        assertTrue("Installed TalkBack service", accessibility.getInstalledAccessibilityServiceList().stream()
                .anyMatch(info -> component.equals(android.content.ComponentName.unflattenFromString(info.getId()))));
        var automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        var resolver = app.getContentResolver();
        String servicesKey = android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        String enabledKey = android.provider.Settings.Secure.ACCESSIBILITY_ENABLED;
        String services = android.provider.Settings.Secure.getString(resolver, servicesKey);
        String enabled = android.provider.Settings.Secure.getString(resolver, enabledKey);
        var info = automation.getServiceInfo();
        int previousFlags = info.flags;
        String scale = shell(automation, "settings get system font_scale").strip();
        var appearance = SharedPreferencesUtils.getAppearance(app);
        var language = SharedPreferencesUtils.getAppLanguage(app);
        var temporary = Files.createTempDirectory(app.getNoBackupFilesDir().toPath(), "i2p-talkback-").toFile();
        Context local = new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public File getNoBackupFilesDir() { return temporary; }
        };
        var worker = Executors.newSingleThreadExecutor();
        var session = new I2pNamingSession(() -> AndroidI2pNamingFiles.open(local), worker);
        var priorOwner = AndroidI2pNamingSession.setForTests(app, session);
        String notices = android.Manifest.permission.POST_NOTIFICATIONS;
        boolean grantNotices = Build.VERSION.SDK_INT >= 33 && app.getPackageManager().checkPermission(notices,
                component.getPackageName()) != android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean granted = false;
        automation.adoptShellPermissionIdentity(android.Manifest.permission.WRITE_SECURE_SETTINGS);
        try {
            if (grantNotices) {
                automation.grantRuntimePermission(component.getPackageName(), notices);
                granted = true;
            }
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(info);
            if (services == null || java.util.Arrays.stream(services.split(":"))
                    .map(android.content.ComponentName::unflattenFromString).noneMatch(component::equals)) {
                assertTrue(android.provider.Settings.Secure.putString(resolver, servicesKey,
                        services == null || services.isEmpty() ? component.flattenToString() : services + ":" + component.flattenToString()));
            }
            assertTrue(android.provider.Settings.Secure.putInt(resolver, enabledKey, 1));
            BooleanSupplier running = () -> accessibility.isTouchExplorationEnabled()
                    && accessibility.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
                    .stream().anyMatch(service -> component.equals(android.content.ComponentName.unflattenFromString(service.getId())));
            await(running, "TalkBack touch exploration available");
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, "en"));
            assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(Appearance.Skin.ZORRO).mode(Appearance.Mode.LIGHT)));
            shell(automation, "settings put system font_scale 2.0");
            try (var store = AndroidI2pNamingFiles.open(local)) {
                var original = store.refresh();
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(store.prepare(original,
                        List.of(new I2pNamingCodec.Entry("test-address.i2p", destination(13), "Unverified test source")))).status);
            }
            try (ActivityScenario<Activity> screen = ActivityScenario.launch(new Intent(app, I2pNamesActivity.class));
                 var finish = BoundedActivityAction.finishBeforeClose(screen)) {
                await(() -> read(screen, a -> a.getResources().getConfiguration().fontScale == 2f), "200% Android text");
                String path = app.getPackageName() + ":id/";
                var search = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_search").equals(node.getViewIdResourceName()));
                try { assertTrue(search.isEditable()); } finally { search.recycle(); }
                var row = awaitTalkBackNode(automation, app, node -> isTalkBackAddressRow(node, "test-address.i2p"));
                clickTalkBackNode(row, running);
                await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_selected) != null
                        && a.findViewById(R.id.i2p_names_selected).isShown()), "Address details reached from accessible row");
                var address = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_selected").equals(node.getViewIdResourceName()));
                try { assertEquals(destination(13), String.valueOf(address.getText())); } finally { address.recycle(); }
                var back = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_back").equals(node.getViewIdResourceName()));
                clickTalkBackNode(back, running);
                var focused = awaitTalkBackNode(automation, app, node -> node.isAccessibilityFocused()
                        && isTalkBackAddressRow(node, "test-address.i2p"));
                focused.recycle();
                var menu = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_menu").equals(node.getViewIdResourceName()));
                clickTalkBackNode(menu, running);
                var refresh = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_refresh").equals(node.getViewIdResourceName()));
                try { assertTrue(refresh.isEnabled() && refresh.isClickable()); } finally { refresh.recycle(); }
                var close = awaitTalkBackNode(automation, app, node -> node.isClickable() && "Close".contentEquals(
                        node.getText() == null ? "" : node.getText()));
                clickTalkBackNode(close, running);
                var menuFocused = awaitTalkBackNode(automation, app, node -> (path + "i2p_names_menu").equals(node.getViewIdResourceName())
                        && node.isAccessibilityFocused());
                menuFocused.recycle();
            }
            await(() -> !session.isBusy(), "TalkBack test naming editor settled and retired");
            assertEquals(1, I2pNamingCodec.decode(Files.readAllBytes(new File(temporary, "i2p-naming-v1/current").toPath())).generation);
        } finally {
            try {
                SharedPreferencesUtils.setAppLanguage(app, language);
                SharedPreferencesUtils.updateAppearance(app, ignored -> appearance);
                shell(automation, scale.isEmpty() || scale.equals("null")
                        ? "settings delete system font_scale" : "settings put system font_scale " + scale);
                assertTrue(android.provider.Settings.Secure.putString(resolver, servicesKey, services));
                assertTrue(android.provider.Settings.Secure.putString(resolver, enabledKey, enabled));
                if (granted) automation.revokeRuntimePermission(component.getPackageName(), notices);
            } finally {
                info.flags = previousFlags;
                automation.setServiceInfo(info);
                automation.dropShellPermissionIdentity();
                await(() -> !session.isBusy(), "Dispose the test-only naming owner");
                AndroidI2pNamingSession.setForTests(app, priorOwner);
                worker.shutdown();
                try (var paths = Files.walk(temporary.toPath())) {
                    for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
                }
            }
        }
    }

    private static boolean isTalkBackAddressRow(AccessibilityNodeInfo node, String name) {
        if (!node.isClickable()) return false;
        var label = findTalkBackNode(node, item -> item.getText() != null && name.contentEquals(item.getText()));
        if (label == null) return false;
        label.recycle();
        return true;
    }

    private static AccessibilityNodeInfo awaitTalkBackNode(UiAutomation automation, Context app,
            java.util.function.Predicate<AccessibilityNodeInfo> condition) {
        var result = new java.util.concurrent.atomic.AtomicReference<AccessibilityNodeInfo>();
        await(() -> {
            if (Build.VERSION.SDK_INT >= 34) automation.clearCache();
            var root = automation.getRootInActiveWindow();
            if (root == null) return false;
            try {
                if (root.getPackageName() == null || !app.getPackageName().contentEquals(root.getPackageName())) return false;
                result.set(findTalkBackNode(root, condition));
                return result.get() != null;
            } finally {
                root.recycle();
            }
        }, "Expected control exposed in the active I2P window");
        return result.get();
    }

    private static AccessibilityNodeInfo findTalkBackNode(AccessibilityNodeInfo node,
            java.util.function.Predicate<AccessibilityNodeInfo> condition) {
        if (node.isVisibleToUser() && condition.test(node)) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            var child = node.getChild(i);
            if (child == null) continue;
            try {
                var found = findTalkBackNode(child, condition);
                if (found != null) return found;
            } finally {
                child.recycle();
            }
        }
        return null;
    }

    private static void clickTalkBackNode(AccessibilityNodeInfo node, BooleanSupplier running) {
        try {
            assertTrue("TalkBack stays enabled", running.getAsBoolean());
            assertTrue(node.isEnabled() && node.isClickable());
            if (!node.isAccessibilityFocused()) assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
            assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        } finally {
            node.recycle();
        }
    }

    private static void requireFocusedCell() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        assumeTrue("Focused presentation probe only", "true".equals(args.getString("purlPresentationProbe")));
        assertEquals("Owned emulator only", "ranchu", Build.HARDWARE);
        final int expected = Integer.parseInt(args.getString("purlExpectedSdk", "0"));
        assertTrue(expected == 30 || expected == 36);
        assertEquals(expected, Build.VERSION.SDK_INT);
        shell("cmd connectivity airplane-mode enable");
        shell("svc wifi disable");
        shell("svc data disable");
    }
    private static String destination(int seed) throws Exception {
        byte[] bytes = new byte[387]; new java.util.Random(seed).nextBytes(bytes);
        bytes[384] = bytes[385] = bytes[386] = 0;
        return new net.i2p.data.Destination(net.i2p.data.Base64.encode(bytes)).toBase64();
    }
    private static String destinationUnchecked(int seed) {
        try { return destination(seed); } catch (Exception e) { throw new AssertionError(e); }
    }
    private static <T> T read(ActivityScenario<Activity> screen, Function<Activity,T> action) {
        final var result = new java.util.concurrent.atomic.AtomicReference<T>();
        BoundedActivityAction.onActivity(screen, a -> result.set(action.apply(a))); return result.get();
    }
    private static void await(BooleanSupplier condition, String label) {
        final long end = SystemClock.elapsedRealtime() + 10000;
        while (!condition.getAsBoolean() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(100);
        assertTrue(label, condition.getAsBoolean());
    }
    private static String shell(String command) throws Exception {
        return shell(InstrumentationRegistry.getInstrumentation().getUiAutomation(), command);
    }
    private static String shell(UiAutomation automation, String command) throws Exception {
        try (var descriptor = automation.executeShellCommand(command);
                var stream = new java.io.FileInputStream(descriptor.getFileDescriptor())) {
            final var output = new java.io.ByteArrayOutputStream();
            final byte[] buffer = new byte[1024];
            for (int count; (count = stream.read(buffer)) != -1;) {
                if (count == 0 || output.size() + count > 16384) throw new java.io.IOException("Invalid or excessive fixture command output");
                output.write(buffer, 0, count);
            }
            return output.toString(java.nio.charset.StandardCharsets.UTF_8.name());
        }
    }
}
