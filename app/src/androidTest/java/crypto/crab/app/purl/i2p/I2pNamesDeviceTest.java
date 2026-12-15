package crypto.crab.app.purl.i2p;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import org.hamcrest.Matcher;
import static org.hamcrest.CoreMatchers.any;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import net.i2p.data.Base64;
import net.i2p.data.Destination;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.I2pNamesActivity;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Exact disposable local UI/file checks; no router/network/real process-retirement claim. */
@RunWith(AndroidJUnit4.class) @IsolatedTorProbe
public final class I2pNamesDeviceTest {
    private Context context; private File root, current; private String language;
    private I2pNamingSession previous, session; private HeldExecutor jobs;
    private final ArrayList<ActivityScenario<Activity>> scenarios = new ArrayList<>();
    private ClipData previousClip; private boolean clipboardChanged, prepared;
    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Disposable naming package only", context.getPackageName().endsWith(".i2pnames"));
        final var sdk = InstrumentationRegistry.getArguments().getString("purlNamingSdk", "");
        assertTrue(sdk.equals("30") || sdk.equals("36")); assertEquals(Integer.parseInt(sdk), Build.VERSION.SDK_INT);
        assertEquals("x86_64", Build.SUPPORTED_64_BIT_ABIS[0]); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        root = new File(context.getNoBackupFilesDir(), "i2p-naming-v1"); current = new File(root, "current");
        assertFalse("Fresh disposable namespace, never delete an unknown baseline", root.exists());
        language = SharedPreferencesUtils.getAppLanguage(context); assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
        jobs = new HeldExecutor(); session = new I2pNamingSession(() -> AndroidI2pNamingFiles.open(context), jobs);
        previous = AndroidI2pNamingSession.setForTests(context, session); prepared = true;
    }
    @After public void after() throws Exception {
        if (jobs != null) jobs.release.countDown();
        for (int i = scenarios.size() - 1; i >= 0; i--) {
            final var scenario = scenarios.get(i); BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close();
        }
        if (!prepared) return;
        await(() -> !session.isBusy(), "Actual worker descriptor-close finally"); assertFalse(session.isWriterBlocked());
        AndroidI2pNamingSession.setForTests(context, previous);
        jobs.worker.shutdown(); assertTrue(jobs.worker.awaitTermination(5, TimeUnit.SECONDS));
        assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
        if (clipboardChanged) {
            // Restore the original clip before diagnostic observation can refuse admission.
            onMain(() -> {
                final var clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(previousClip == null ? ClipData.newPlainText("", "") : previousClip);
            });
            try (final var admission = new ClipboardOverlayAdmission(false)) { admission.dismissAndAdmit(null); }
        }
        if (root.exists()) {
            final var members = root.list(); assertNotNull(members);
            for (final var member : members) {
                assertTrue("Only exact disposable test-created namespace members", member.equals("lock") || member.equals("current") || member.equals("next"));
                final var file = new File(root, member); final var stat = Os.lstat(file.getPath());
                assertTrue(OsConstants.S_ISREG(stat.st_mode)); assertEquals(android.os.Process.myUid(), stat.st_uid);
                Files.delete(file.toPath());
            }
            Files.delete(root.toPath());
        }
    }
    @Test public void settingsPhysicalEntryIsNonExportedAndAllFourLocalesKeepFullLocalControls() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(I2pNamesActivity.class.getName(), null, false);
        Activity child = null;
        final var parent = launch(SettingsActivity.class);
        try {
            onView(withId(R.id.i2p_names_open)).perform(scrollTo(), click());
            child = monitor.waitForActivityWithTimeout(5000); assertNotNull(child);
            final var opened = child;
            onMain(() -> {
                final var selector = opened.findViewById(R.id.i2p_names_entries);
                assertTrue("Inline selector belongs to protected Activity content", selector instanceof androidx.recyclerview.widget.RecyclerView);
                assertSame(opened.getWindow().getDecorView(), selector.getRootView());
            });
            assertFalse(context.getPackageManager().getActivityInfo(new ComponentName(context, I2pNamesActivity.class), 0).exported);
            assertFalse(current.exists());
        } finally {
            instrumentation.removeMonitor(monitor);
            if (child != null) { final var owned = child; onMain(owned::finish); }
        }
        await(() -> !session.isBusy(), "Unaccepted Settings child closed its file owner");
        assertSame(awaitResumed(SettingsActivity.class), read(parent, a -> a));
        BoundedActivityAction.finishBeforeClose(parent).close(); parent.close(); scenarios.remove(parent);
        for (final var locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale));
            final var screen = launch(I2pNamesActivity.class); ready(screen);
            assertEquals(text(screen, R.id.i2p_names_heading), read(screen, a -> a.getString(R.string.i2p_names_title)));
            draft(screen, "locale-" + locale + ".i2p", target(1), "provenance\nčesky 😀");
            final var keyboard = read(screen, KeyboardReadiness::new);
            try (final var evidence = new NamesEvidence(screen, locale)) {
              try {
                final long inputDeadline = SystemClock.elapsedRealtime() + 5000;
                onView(withId(R.id.i2p_names_provenance)).perform(scrollTo(), click());
                BoundedActivityAction.onActivity(screen, a -> {
                    final EditText field = a.findViewById(R.id.i2p_names_provenance); assertTrue(field.hasFocus());
                    ((android.view.inputmethod.InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE))
                            .showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                });
                keyboard.await(screen, inputDeadline, 0);
                evidence.capture("input-ready");
                keyboard.observeTarget(screen, inputDeadline, R.id.i2p_names_add);
                onView(withId(R.id.i2p_names_add)).perform(scrollTo());
                keyboard.await(screen, inputDeadline, R.id.i2p_names_add);
                onView(withId(R.id.i2p_names_add)).perform(evidence.physicalClick()); review(screen);
                evidence.capture("confirmation-ready");
                assertTrue(wells(screen).contains(target(1)));
                assertTrue(wells(screen).contains(new Destination(target(1)).toBase32()));
                assertFalse("Local preview did not add this entry", current.exists() && stored().entries.stream().anyMatch(e -> e.name.equals("locale-" + locale + ".i2p")));
                await(() -> read(screen, a -> {
                    View page = a.findViewById(R.id.i2p_names_scroll);
                    var insets = androidx.core.view.ViewCompat.getRootWindowInsets(page);
                    return insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                            && !page.isLayoutRequested();
                }), "The separate review closes the keyboard and lays out its controls");
                swipeActionIntoView(screen, R.id.i2p_names_confirm);
                onView(withId(R.id.i2p_names_confirm)).perform(settledReviewTarget(), observePhysicalTarget(), click());
                committed(screen);
                assertTrue(stored().entries.stream().anyMatch(e -> e.name.equals("locale-" + locale + ".i2p")));
              } catch (Exception | AssertionError failure) {
                try { evidence.capture("failed-before-cleanup"); }
                catch (Exception | AssertionError captureFailure) { failure.addSuppressed(captureFailure); }
                throw failure;
              }
            } finally { BoundedActivityAction.onActivity(screen, a -> keyboard.close()); }
            BoundedActivityAction.finishBeforeClose(screen).close(); screen.close(); scenarios.remove(screen);
            await(() -> !session.isBusy(), "Locale editor closes");
        }
    }

    @Test public void existingOverviewAcceptsOnlyPrefilledHostAndReturnsToFreshOneUseStart() throws Exception {
        assertNull("Offline guest only", context.getSystemService(ConnectivityManager.class).getActiveNetwork());
        final var legacy = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        final var parent = launch(SettingsActivity.class);
        final Activity settings = read(parent, a -> a);
        final int task = settings.getTaskId();
        final String host = "prefill.i2p", address = "https://" + host + "/a?q=%2f#part";
        final String destination = target(2), source = "Checked synthetic source";
        try {
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
            onView(withId(R.id.i2p_names_open)).perform(scrollTo(), click());
            final var original = awaitResumed(I2pNamesActivity.class);
            await(() -> onUi(() -> readyForChange(original)), "Original overview ready");
            onMain(() -> original.startActivity(new Intent(original, I2pVisitActivity.class)
                    .putExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW, address)));
            final var viewer = awaitResumed(I2pVisitActivity.class);
            await(() -> onUi(() -> I2pBrowsingDeviceTest.offers(viewer, R.string.i2p_address_add)), "Unmapped Add");
            onMain(() -> {
                assertViewerUndispatched(viewer, address);
                assertTrue(viewer.findViewById(R.id.i2p_visit_start).performClick());
            });
            assertSame(original, awaitResumed(I2pNamesActivity.class));
            await(() -> onUi(() -> {
                final TextView name = original.findViewById(R.id.i2p_names_name);
                return name.isShown() && host.contentEquals(name.getText());
            }), "Reordered editor receives exact host");
            onMain(() -> {
                final EditText full = original.findViewById(R.id.i2p_names_destination);
                final EditText provenance = original.findViewById(R.id.i2p_names_provenance);
                assertEquals("", full.getText().toString());
                assertEquals("", provenance.getText().toString());
                full.setText(destination);
                provenance.setText(source);
            });
            physical(R.id.i2p_names_add);
            await(() -> onUi(() -> original.findViewById(R.id.i2p_names_confirm).isShown()), "Review before acceptance");
            for (int n = 0; n < 12 && onUi(() -> !original.findViewById(R.id.i2p_names_confirm).isEnabled()); n++)
                onView(withId(R.id.i2p_names_scroll)).perform(swipeUp());
            assertFalse(current.exists());
            physical(R.id.i2p_names_confirm);
            await(() -> onUi(() -> readyForChange(original) && visibleStatus(original, R.string.i2p_names_saved)), "Committed Add");
            final var saved = stored();
            assertEquals(1, saved.generation);
            assertEquals(1, saved.entries.size());
            assertEquals(host, saved.entries.get(0).name);
            assertEquals(destination, saved.entries.get(0).destination);
            assertEquals(source, saved.entries.get(0).provenance);
            pressBack();
            assertSame(viewer, awaitResumed(I2pVisitActivity.class));
            await(() -> onUi(() -> I2pBrowsingDeviceTest.canStart(viewer)), "Writer released and exact mapping read");
            onMain(() -> {
                assertTrue(session.isUnused());
                assertViewerUndispatched(viewer, address);
                assertNull(I2pBrowsingDeviceTest.field(viewer, "confirmation"));
                assertEquals(I2pController.StartRefusal.NETWORK, I2pController.get().startRefusal(viewer));
                assertTrue(viewer.findViewById(R.id.i2p_visit_start).performClick());
            });
            await(() -> onUi(() -> StartChoiceChecks.ready(I2pBrowsingDeviceTest.field(viewer, "confirmation"))), "Identity observation");
            onMain(() -> {
                final var dialog = (androidx.appcompat.app.AlertDialog) I2pBrowsingDeviceTest.field(viewer, "confirmation");
                assertNotNull(dialog);
                I2pBrowsingDeviceTest.consent(dialog, true);
                StartChoiceChecks.eligible(dialog);
                assertTrue(dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
            });
            await(() -> onUi(() -> I2pBrowsingDeviceTest.field(viewer, "confirmation") == null
                    && viewer.getString(R.string.i2p_visit_network_required).contentEquals(
                    viewer.<TextView>findViewById(R.id.viewer_route_reason).getText())), "Offline refusal consumes the offer");
            onMain(() -> {
                assertViewerUndispatched(viewer, address);
                assertTrue(I2pBrowsingDeviceTest.canStart(viewer));
                assertTrue(viewer.findViewById(R.id.i2p_visit_start).performClick());
            });
            await(() -> onUi(() -> StartChoiceChecks.ready(I2pBrowsingDeviceTest.field(viewer, "confirmation"))), "Identity observation");
            onMain(() -> {
                final var retry = (androidx.appcompat.app.AlertDialog) I2pBrowsingDeviceTest.field(viewer, "confirmation");
                assertNotNull(retry);
                StartChoiceChecks.plain(retry, R.string.i2p_visit_start_confirm);
                retry.dismiss();
            });
            assertNoPreparationProcess();
            // The viewer is the last child. Do not finish the Settings scenario while
            // ActivityScenario still sees the transient RESTARTED callback.
            await(() -> onUi(() -> viewer.hasWindowFocus()
                    && I2pBrowsingDeviceTest.field(viewer, "confirmation") == null), "Retry dialog dismissed");
            pressBack();
            assertSame(settings, awaitResumed(SettingsActivity.class));
        } finally {
            onMain(() -> {
                final var monitor = ActivityLifecycleMonitorRegistry.getInstance();
                for (final var stage : new Stage[]{Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.STOPPED})
                    for (final Activity activity : monitor.getActivitiesInStage(stage))
                        if (activity.getTaskId() == task && (activity instanceof I2pNamesActivity
                                || activity instanceof I2pVisitActivity)) activity.finish();
            });
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, previousScripts));
            assertEquals(previousScripts, SharedPreferencesUtils.isAppUseJavascript(context));
            assertEquals(legacy, SharedPreferencesUtils.getSharedPreferences(context).getAll());
            await(() -> onUi(() -> settings.hasWindowFocus()
                    && ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(settings) == Stage.RESUMED),
                    "Exact Settings parent resumed before scenario cleanup");
        }
    }

    @Test public void viewerOptionsReusesExistingSameTaskEditorAndPreservesOriginalDraft() throws Exception {
        assertEquals("Private emulator", "ranchu", Build.HARDWARE);
        final var connectivity = context.getSystemService(ConnectivityManager.class);
        assertNotNull(connectivity);
        assertNull("Offline guest only", connectivity.getActiveNetwork());
        final var routerRoot = new File(context.getNoBackupFilesDir(), "i2p-router-v1").toPath();
        assertTrue(Files.notExists(routerRoot, java.nio.file.LinkOption.NOFOLLOW_LINKS));
        assertNoPreparationProcess();

        final var acceptedEntry = new I2pNamingCodec.Entry("accepted.i2p", target(1), "Synthetic accepted source");
        final byte[] accepted = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, java.util.List.of(acceptedEntry)));
        try (final var store = AndroidI2pNamingFiles.open(context)) {
            final var empty = store.refresh();
            assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, empty.status);
            assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                    store.commitAccepted(store.prepare(empty, java.util.List.of(acceptedEntry))).status);
        }
        assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));

        final var legacy = new java.util.HashMap<>(SharedPreferencesUtils.getSharedPreferences(context).getAll());
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, false));
        int fixtureTask = -1;
        final var extraNamesCreated = new AtomicInteger();
        final var watcherRef = new AtomicReference<ActivityLifecycleCallback>();
        try {
            final var parent = launch(SettingsActivity.class);
            final var settings = read(parent, a -> a);
            fixtureTask = settings.getTaskId();
            onView(withId(R.id.i2p_names_open)).perform(scrollTo(), click());
            final var original = awaitResumed(I2pNamesActivity.class);
            await(() -> onUi(() -> readyForChange(original)), "Original editor has loaded the local snapshot");
            assertEquals(settings.getTaskId(), original.getTaskId());

            final var destination = target(2);
            physical(R.id.i2p_names_add_entry);
            final Object editor = onUi(() -> {
                final EditText name = original.findViewById(R.id.i2p_names_name);
                name.setText("draft.i2p");
                original.<EditText>findViewById(R.id.i2p_names_destination).setText(destination);
                original.<EditText>findViewById(R.id.i2p_names_provenance).setText("Unaccepted source");
                name.setSelection(2, 5);
                final var owner = I2pBrowsingDeviceTest.field(original, "editor");
                assertNotNull(owner);
                assertEquals(I2pNamingSession.Phase.READY, ((I2pNamingSession.Editor) owner).view().phase);
                assertSame(owner, currentNamingEditor());
                return owner;
            });

            final ActivityLifecycleCallback watcher = (activity, stage) -> {
                if (stage == Stage.CREATED && activity instanceof I2pNamesActivity && activity != original) {
                    extraNamesCreated.incrementAndGet();
                }
            };
            watcherRef.set(watcher);
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(watcher);

            onMain(() -> original.startActivity(new Intent(original, VisitActivity.class)));
            final var visit = awaitResumed(VisitActivity.class);
            assertEquals(settings.getTaskId(), visit.getTaskId());
            final String address = "http://disposable-stack.i2p/exact";
            onMain(() -> visit.<EditText>findViewById(R.id.visit_url).setText(address));
            physical(R.id.visit_open);
            final var viewer = awaitResumed(I2pVisitActivity.class);
            assertEquals(settings.getTaskId(), viewer.getTaskId());
            onMain(() -> assertViewerUndispatched(viewer, address));
            physical(R.id.i2p_connection_options);
            final String namesTitle = viewer.getString(R.string.i2p_names_title);
            onView(withText(namesTitle)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());

            final var resumed = awaitResumed(I2pNamesActivity.class);
            assertSame("Reopening I2P addresses reuses the original same-task editor", original, resumed);
            assertEquals("No duplicate I2pNamesActivity was created", 0, extraNamesCreated.get());
            assertEquals(settings.getTaskId(), resumed.getTaskId());
            onMain(() -> {
                assertFalse(viewer.isFinishing());
                assertFalse(viewer.isDestroyed());
                assertFalse(visit.isFinishing());
                assertFalse(visit.isDestroyed());
                assertFalse(visibleStatus(original, R.string.i2p_names_busy));
                final EditText name = original.findViewById(R.id.i2p_names_name);
                assertTrue(name.isShown());
                assertEquals("draft.i2p", name.getText().toString());
                assertEquals(2, name.getSelectionStart());
                assertEquals(5, name.getSelectionEnd());
                assertEquals(destination, original.<EditText>findViewById(R.id.i2p_names_destination).getText().toString());
                assertEquals("Unaccepted source", original.<EditText>findViewById(R.id.i2p_names_provenance).getText().toString());
                assertSame(editor, I2pBrowsingDeviceTest.field(original, "editor"));
                assertSame(editor, currentNamingEditor());
                assertViewerUndispatched(viewer, address);
            });
            assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));

            pressBack();
            await(() -> onUi(() -> readyForChange(original)), "Original editor returned to its overview");
            pressBack();
            assertSame("Back from reused editor resumes the exact Viewer", viewer, awaitResumed(I2pVisitActivity.class));
            await(() -> !session.isBusy(), "Original editor actually released its file owner");
            onMain(() -> assertViewerUndispatched(viewer, address));
            pressBack();
            assertSame("Viewer Back resumes the exact Visit", visit, awaitResumed(VisitActivity.class));
            onMain(() -> assertEquals(address, visit.<EditText>findViewById(R.id.visit_url).getText().toString()));
            pressBack();
            assertSame(settings, awaitResumed(SettingsActivity.class));
            assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));
            assertNull("The guest remained offline", connectivity.getActiveNetwork());
            assertTrue("No I2P identity or router was created", Files.notExists(routerRoot, java.nio.file.LinkOption.NOFOLLOW_LINKS));
            assertNoPreparationProcess();
            final var receipt = new android.os.Bundle();
            receipt.putString("purlP073AddressesStack", "REUSED_EXISTING_EDITOR_PRESERVED_DRAFT_AND_BACK");
            receipt.putInt("purlP073Requests", 0);
            receipt.putString("purlP073Preparation", "absent_with_live_activity_manager_anchor");
            InstrumentationRegistry.getInstrumentation().sendStatus(2, receipt);
        } finally {
            final var watcher = watcherRef.get();
            if (watcher != null) ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(watcher);
            assertTrue(SharedPreferencesUtils.setAppUseJavascript(context, previousScripts));
            assertEquals(previousScripts, SharedPreferencesUtils.isAppUseJavascript(context));
            assertEquals(legacy, SharedPreferencesUtils.getSharedPreferences(context).getAll());
            final int ownedTask = fixtureTask;
            onMain(() -> {
                final var monitor = ActivityLifecycleMonitorRegistry.getInstance();
                for (final var stage : new Stage[]{Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.STOPPED}) {
                    for (final Activity activity : monitor.getActivitiesInStage(stage)) {
                        if (activity.getTaskId() == ownedTask && (activity instanceof I2pNamesActivity
                                || activity instanceof I2pVisitActivity || activity instanceof VisitActivity)) activity.finish();
                    }
                }
            });
        }
    }

    private Object currentNamingEditor() {
        synchronized (session) {
            return I2pBrowsingDeviceTest.field(session, "active");
        }
    }

    private static void assertViewerUndispatched(I2pVisitActivity viewer, String address) {
        assertEquals(address, viewer.<TextView>findViewById(R.id.i2p_visit_destination).getText().toString());
        assertFalse(viewer.findViewById(R.id.i2p_visit_load).isEnabled());
        assertEquals("0", viewer.<TextView>findViewById(R.id.request_counter_value).getText().toString());
        assertNull(I2pBrowsingDeviceTest.preparation(viewer));
        final var controller = I2pBrowsingDeviceTest.field(viewer, "controller");
        assertNull(I2pBrowsingDeviceTest.field(controller, "active"));
        final var webView = (android.webkit.WebView) I2pBrowsingDeviceTest.field(viewer, "webView");
        if (webView != null) {
            assertFalse(webView.getSettings().getJavaScriptEnabled());
            assertNull(viewer.i2pRendererRoute(webView));
        }
    }

    private static <T extends Activity> T awaitResumed(Class<T> expected) throws Exception {
        final var resumed = new AtomicReference<T>();
        await(() -> {
            resumed.set(onUi(() -> {
                final var monitor = ActivityLifecycleMonitorRegistry.getInstance();
                return monitor.getActivitiesInStage(Stage.RESUMED).stream().filter(expected::isInstance)
                        .filter(a -> !a.isFinishing() && !a.isDestroyed()).map(expected::cast).findFirst().orElse(null);
            }));
            return resumed.get() != null;
        }, "Expected native resumed Activity: " + expected.getSimpleName());
        return resumed.get();
    }

    private static <T> T onUi(java.util.function.Supplier<T> query) {
        final var result = new AtomicReference<T>();
        try { onMain(() -> result.set(query.get())); }
        catch (Exception failure) { throw new AssertionError(failure); }
        return result.get();
    }

    private void assertNoPreparationProcess() throws Exception {
        final String appProcess = context.getPackageName();
        final int pid = android.os.Process.myPid();
        final int uid = android.os.Process.myUid();
        assertEquals(appProcess, Application.getProcessName());
        assertEquals(context.getApplicationInfo().uid, uid);
        final String workerRole = appProcess + I2pPreparationProtocol.PROCESS_SUFFIX;
        final var manager = context.getSystemService(ActivityManager.class);
        assertNotNull(manager);
        final var running = manager.getRunningAppProcesses();
        assertNotNull(running);
        assertTrue("ActivityManager sees the exact live app process", running.stream().anyMatch(
                entry -> entry.pid == pid && entry.uid == uid && appProcess.equals(entry.processName)));
        assertTrue(running.stream().noneMatch(entry -> workerRole.equals(entry.processName)));

        final String prefix = "ActivityManager: Start proc ";
        final String appStart = prefix + pid + ":" + appProcess + "/";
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
                assertFalse("No preparation process started after the current app start",
                        observedAppStart && role >= 0 && line.startsWith(workerRole + "/", role + 1));
            }
        }
        assertTrue("ActivityManager log covers the current disposable app start (PID " + pid
                + ", " + characters + " characters read)", observedAppStart);
    }
    @Test public void explicitAddReplaceCancelDeletePersistExactCompleteGenerations() throws Exception {
        final var screen = launch(I2pNamesActivity.class); ready(screen);
        draft(screen, "a.i2p", target(1), "first source"); physical(R.id.i2p_names_add); review(screen);
        assertFalse(current.exists()); physical(R.id.i2p_names_confirm); committed(screen);
        assertEquals(1, stored().generation); assertEquals("first source", stored().entries.get(0).provenance);
        ready(screen);
        editAddress(screen, "a.i2p");
        draft(screen, "a.i2p", target(2), "replacement"); physical(R.id.i2p_names_replace); review(screen);
        final var shown = wells(screen); assertTrue(shown.contains(target(1))); assertTrue(shown.contains(target(2)));
        physical(R.id.i2p_names_cancel); assertEquals(1, stored().generation);
        physical(R.id.i2p_names_replace); review(screen); physical(R.id.i2p_names_confirm); committed(screen);
        assertEquals(2, stored().generation); assertEquals(target(2), stored().entries.get(0).destination);
        ready(screen); chooseAddress(screen, "a.i2p"); physical(R.id.i2p_names_delete); review(screen);
        assertTrue(wells(screen).contains(target(2)));
        physical(R.id.i2p_names_confirm); committed(screen); assertEquals(3, stored().generation); assertTrue(stored().entries.isEmpty());
        screen.recreate(); assertEquals(3, stored().generation); assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown()));
    }
    @Test public void localB32SearchAndPullRereadPreserveTheQueryWithoutWriting() throws Exception {
        var address = new I2pNamingCodec.Entry("a.i2p", target(1), "before");
        try (var store = AndroidI2pNamingFiles.open(context)) {
            var empty = store.refresh();
            assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                    store.commitAccepted(store.prepare(empty, java.util.List.of(address))).status);
        }
        var screen = launch(I2pNamesActivity.class);
        ready(screen);
        String query = address.standardB32.substring(0, 10);
        BoundedActivityAction.onActivity(screen, activity -> ((EditText) activity.findViewById(R.id.i2p_names_search)).setText(query));
        onView(withId(R.id.i2p_names_row_name)).perform(click());
        assertEquals(address.destination, text(screen, R.id.i2p_names_selected));
        physical(R.id.i2p_names_back);
        assertEquals(query, text(screen, R.id.i2p_names_search));
        byte[] replacement = I2pNamingCodec.encode(I2pNamingCodec.snapshot(2,
                java.util.List.of(new I2pNamingCodec.Entry(address.name, address.destination, "after reread"))));
        // Synthetic intervening bytes exercise the read path without granting a second writer.
        Files.write(current.toPath(), replacement);
        onView(withId(R.id.i2p_names_entries)).perform(androidx.test.espresso.action.ViewActions.swipeDown());
        await(() -> read(screen, activity -> {
            final TextView version = activity.findViewById(R.id.i2p_names_generation);
            return readyForChange(activity) && version != null
                    && activity.getString(R.string.i2p_names_generation, 2L).contentEquals(version.getText());
        }), "The physical pull rereads the stored generation");
        assertEquals(query, text(screen, R.id.i2p_names_search));
        onView(withId(R.id.i2p_names_row_name)).perform(click());
        assertEquals("after reread", text(screen, R.id.i2p_names_detail_provenance));
        assertArrayEquals(replacement, Files.readAllBytes(current.toPath()));
    }

    @Test public void fullListWideDeleteCancelRestoresTheSameAddressAndFilteredRow() throws Exception {
        assertEquals("Owned emulator", "ranchu", Build.HARDWARE);
        var full = new ArrayList<I2pNamingCodec.Entry>();
        for (int i = 0; i < I2pNamingCodec.MAX_MAPPINGS; i++) {
            var name = String.format(Locale.ROOT, "entry-%04d.i2p", i);
            full.add(new I2pNamingCodec.Entry(name, target(i + 1), "Synthetic test record"));
        }
        try (var store = AndroidI2pNamingFiles.open(context)) {
            var empty = store.refresh();
            assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, empty.status);
            assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(store.prepare(empty, full)).status);
        }
        byte[] accepted = Files.readAllBytes(current.toPath());
        var first = full.get(0);
        var last = full.get(full.size() - 1);
        var query = "entry-1023";
        var appearance = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context,
                        old -> Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT)));
                var screen = launch(I2pNamesActivity.class);
                BoundedActivityAction.onActivity(screen, activity -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
                await(() -> read(screen, a -> a.getResources().getConfiguration().screenWidthDp >= 600), "Actual wide window");
                ready(screen);
                assertEquals(full.size() + 2, read(screen, a -> ((RecyclerView) a.findViewById(R.id.i2p_names_entries))
                        .getAdapter().getItemCount()).intValue());
                revealFirstAddress(screen, full.size() + 2);
                onView(org.hamcrest.Matchers.allOf(withId(R.id.i2p_names_row_name),
                        androidx.test.espresso.matcher.ViewMatchers.withText(first.name))).perform(click());
                awaitAddress(screen, first);

                onView(withId(R.id.i2p_names_entries)).perform(swipeUp());
                await(() -> read(screen, a -> ((LinearLayoutManager) ((RecyclerView) a.findViewById(R.id.i2p_names_entries))
                        .getLayoutManager()).findFirstVisibleItemPosition() > 0), "Physical scroll advances the full address list");
                await(() -> settledList(screen, full.size() + 2), "The physical fling has settled");
                onView(withId(R.id.i2p_names_search)).perform(replaceText(query));
                await(() -> settledList(screen, 3), "The filtered row has replaced the full list and settled");
                onView(org.hamcrest.Matchers.allOf(withId(R.id.i2p_names_row_name),
                        androidx.test.espresso.matcher.ViewMatchers.withText(last.name))).perform(click());
                awaitAddress(screen, last);
                physical(R.id.i2p_names_delete);
                await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_cancel).isShown()), "Wide Delete review");
                assertTrue(wells(screen).contains(last.destination));

                Activity wide = read(screen, a -> a);
                BoundedActivityAction.onActivity(screen, a -> a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
                await(() -> read(screen, a -> a != wide && a.getResources().getConfiguration().screenWidthDp < 600
                        && a.findViewById(R.id.i2p_names_cancel).isShown()), "Recreated compact Delete review");
                assertTrue(wells(screen).contains(last.destination));
                swipeActionIntoView(screen, R.id.i2p_names_cancel);
                // Recreated review layout and the reveal swipe can still move a visible Cancel.
                onView(withId(R.id.i2p_names_cancel)).perform(settledReviewTarget(), observePhysicalTarget(), click());
                awaitAddress(screen, last);
                physical(R.id.i2p_names_back);
                await(() -> read(screen, a -> {
                    var entries = (RecyclerView) a.findViewById(R.id.i2p_names_entries);
                    var row = entries.findViewHolderForAdapterPosition(1);
                    return row != null && row.itemView.isFocused();
                }), "Focus returns to the same filtered address row");
                assertEquals(query, text(screen, R.id.i2p_names_search));
                assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));
                BoundedActivityAction.finishBeforeClose(screen).close();
                screen.close();
                scenarios.remove(screen);
                await(() -> !session.isBusy(), "Capacity case naming owner retired");
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> appearance));
        }
    }

    private static void revealFirstAddress(ActivityScenario<Activity> screen, int count) throws Exception {
        for (int swipes = 0; ; swipes++) {
            if (read(screen, a -> {
                RecyclerView rows = a.findViewById(R.id.i2p_names_entries);
                var first = rows.findViewHolderForAdapterPosition(1);
                return first != null && androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast(90)
                        .matches(first.itemView.findViewById(R.id.i2p_names_row_name));
            })) return;
            assertTrue("Three short swipes expose the first address beneath the trust header", swipes < 3);
            onView(withId(R.id.i2p_names_entries)).perform(new androidx.test.espresso.action.GeneralSwipeAction(
                    androidx.test.espresso.action.Swipe.SLOW,
                    view -> listPoint(view, 0.67f), view -> listPoint(view, 0.40f),
                    androidx.test.espresso.action.Press.FINGER));
            await(() -> settledList(screen, count), "The first-address scroll has settled");
        }
    }

    private static float[] listPoint(View view, float heightFraction) {
        int[] origin = new int[2];
        view.getLocationOnScreen(origin);
        return new float[]{origin[0] + view.getWidth() / 2f, origin[1] + heightFraction * view.getHeight()};
    }

    private static boolean settledList(ActivityScenario<Activity> screen, int count) {
        return read(screen, a -> {
            RecyclerView rows = a.findViewById(R.id.i2p_names_entries);
            return rows.getAdapter().getItemCount() == count && rows.getScrollState() == RecyclerView.SCROLL_STATE_IDLE
                    && !rows.isLayoutRequested() && !rows.hasPendingAdapterUpdates();
        });
    }

    private static void awaitAddress(ActivityScenario<Activity> screen, I2pNamingCodec.Entry entry) throws Exception {
        await(() -> read(screen, a -> {
            TextView address = a.findViewById(R.id.i2p_names_selected);
            return address != null && address.isShown() && entry.destination.contentEquals(address.getText());
        }), "The selected address is shown for " + entry.name);
    }

    @Test public void populatedLongIdentitiesAndReviewStayExactWithoutAcceptance() throws Exception {
        final String name = "alpha-beta-gamma-delta-epsilon-zeta-synthetic.i2p";
        final var values = java.util.List.of(
                new I2pNamingCodec.Entry("aaa.i2p", target(1), "Synthetic first"),
                new I2pNamingCodec.Entry(name, target(2), "Synthetic selected source"),
                new I2pNamingCodec.Entry("zzz.i2p", target(3), "Synthetic last"));
        final byte[] accepted = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, values));
        // Seed through the real local store so its enrollment marker and inventory
        // match accepted mappings; no route or router is created by this fixture.
        try (final var store = AndroidI2pNamingFiles.open(context)) {
            final var empty = store.refresh();
            assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, empty.status);
            assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                    store.commitAccepted(store.prepare(empty, values)).status);
        }
        assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));
        final var screen = launch(I2pNamesActivity.class); ready(screen);
        chooseAddress(screen, name);
        assertEquals(name, text(screen, R.id.i2p_names_detail_name));
        assertEquals(target(2), text(screen, R.id.i2p_names_selected));
        try (final var admission = new ClipboardOverlayAdmission()) {
            BoundedActivityAction.onActivity(screen, activity -> {
                final TextView identity = activity.findViewById(R.id.i2p_names_detail_name);
                final String exact = identity.getText().toString();
                final int start = exact.indexOf(name) + 2, end = exact.indexOf(name) + name.indexOf('-') + 3;
                final var clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (!clipboardChanged) { previousClip = clipboard.getPrimaryClip(); clipboardChanged = true; }
                identity.requestFocus();
                android.text.Selection.setSelection((android.text.Spannable) identity.getText(), start, end);
                assertTrue(identity.onTextContextMenuItem(android.R.id.copy));
                assertEquals(exact.substring(start, end), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
            });
            admission.dismissAndAdmit(screen);
        }
        physical(R.id.i2p_names_edit_selected);
        draft(screen, name, target(4), "Synthetic replacement source");
        try { physical(R.id.i2p_names_replace); review(screen); }
        catch (AssertionError | RuntimeException failure) {
            read(screen, a -> {
                View action=a.findViewById(R.id.i2p_names_replace), page=a.findViewById(R.id.i2p_names_root);
                int[] xy=new int[2];action.getLocationOnScreen(xy);android.graphics.Rect visible=new android.graphics.Rect();action.getGlobalVisibleRect(visible);
                var insets=androidx.core.view.ViewCompat.getRootWindowInsets(page);
                android.util.Log.i("P054NamesInput","FAILED replace xy="+xy[0]+","+xy[1]+" visible="+visible+" root="+page.getWidth()+"x"+page.getHeight()+" padding="+page.getPaddingTop()+","+page.getPaddingBottom()+" insets="+(insets==null?"unknown":insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.ime()))+" status="+((TextView)a.findViewById(R.id.i2p_names_editor_message)).getText());
                return true;
            });
            if (Build.HARDWARE.equals("ranchu")) {
                try(var descriptor=InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand("dumpsys input");var stream=new java.io.FileInputStream(descriptor.getFileDescriptor())) {
                    byte[] raw=stream.readNBytes(131072);String dump=new String(raw,java.nio.charset.StandardCharsets.UTF_8);
                    for(int offset=0;offset<dump.length();offset+=2500)android.util.Log.i("P054NamesWindows",dump.substring(offset,Math.min(offset+2500,dump.length())));
                }catch(Exception unavailable){android.util.Log.i("P054NamesWindows","unavailable "+unavailable);}
            }
            throw failure;
        }
        assertTrue(wells(screen).contains(target(2))); assertTrue(wells(screen).contains(target(4)));
        physical(R.id.i2p_names_cancel); assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));
        physical(R.id.i2p_names_replace);
        await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown()), "Review shown before recreation");
        screen.recreate();
        await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_cancel).isShown()), "Review Cancel restored");
        assertTrue(read(screen, a -> a.findViewById(R.id.i2p_names_cancel).isEnabled()));
        assertTrue(wells(screen).contains(target(2))); assertTrue(wells(screen).contains(target(4)));
        physical(R.id.i2p_names_cancel); assertArrayEquals(accepted, Files.readAllBytes(current.toPath()));
    }
    @Test public void actualPasteCannotTurnAnOversizeOrInvalidPrefixIntoTrust() throws Exception {
        final var screen = launch(I2pNamesActivity.class); ready(screen);
        draft(screen, "a.i2p", target(1), "");
        for (final var payload : new String[]{"a".repeat(8193), "a".repeat(100000), target(1) + "\n"}) {
            paste(screen, R.id.i2p_names_destination, payload); physical(R.id.i2p_names_add);
            await(() -> text(screen, R.id.i2p_names_editor_message).startsWith(context.getString(R.string.i2p_names_invalid)), "Visible exact paste refusal");
            assertFalse(current.exists()); assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown()));
        }
        draft(screen, "a.i2p", target(1), ""); paste(screen, R.id.i2p_names_provenance, "a".repeat(4097) + "😀");
        physical(R.id.i2p_names_add);
        await(() -> text(screen, R.id.i2p_names_editor_message).startsWith(context.getString(R.string.i2p_names_invalid)), "Surrogate-boundary oversize refusal");
        assertFalse(current.exists());
        screen.recreate(); assertTrue(read(screen, a -> ((EditText) a.findViewById(R.id.i2p_names_provenance)).length()) > 4096);
        assertFalse(current.exists());
    }
    @Test public void actualStaleAndCorruptRecordsAreVisiblePreservedAndNotAutomaticallyRepaired() throws Exception {
        final var screen = launch(I2pNamesActivity.class); ready(screen);
        draft(screen, "a.i2p", target(1), "source"); physical(R.id.i2p_names_add); review(screen); physical(R.id.i2p_names_confirm); committed(screen);
        ready(screen); editAddress(screen, "a.i2p"); draft(screen, "a.i2p", target(2), "new");
        try (final var evidence = new NamesEvidence(screen, "stale-replace", R.id.i2p_names_replace)) {
            try {
                evidence.capture("replace-before-physical");
                onView(withId(R.id.i2p_names_replace)).perform(closeSoftKeyboard());
                swipeActionIntoView(screen, R.id.i2p_names_replace);
                onView(withId(R.id.i2p_names_replace)).perform(evidence.physicalClick()); review(screen);
                evidence.capture("replace-confirmation-ready");
            } catch (Exception | AssertionError failure) {
                try { evidence.capture("replace-failed-before-cleanup"); }
                catch (Exception | AssertionError captureFailure) { failure.addSuppressed(captureFailure); }
                throw failure;
            }
        }
        final var corrupt = new byte[]{1, 2, 3}; Files.write(current.toPath(), corrupt);
        physical(R.id.i2p_names_confirm);
        await(() -> text(screen, R.id.i2p_names_status).startsWith(context.getString(R.string.i2p_names_stale)), "Exact stale decision refused before write");
        assertArrayEquals(corrupt, Files.readAllBytes(current.toPath()));
        refresh();
        await(() -> text(screen, R.id.i2p_names_status).startsWith(context.getString(R.string.i2p_names_corrupt)), "Actual corrupted storage visible");
        assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_add_entry).isEnabled())); assertArrayEquals(corrupt, Files.readAllBytes(current.toPath()));
    }
    @Test public void heldRealFileCommitSurvivesRecreationFinishAndRejectsSecondScreenUntilFinally() throws Exception {
        final var first = launch(I2pNamesActivity.class); ready(first);
        draft(first, "a.i2p", target(1), "held A"); physical(R.id.i2p_names_add); review(first);
        jobs.hold = true; physical(R.id.i2p_names_confirm); assertTrue(jobs.entered.await(5, TimeUnit.SECONDS));
        first.recreate(); assertTrue(session.isBusy()); assertFalse(current.exists());
        assertTrue(text(first, R.id.i2p_names_saving_status).startsWith(context.getString(R.string.i2p_names_saving)));
        BoundedActivityAction.finishBeforeClose(first).close(); first.close(); scenarios.remove(first);
        final var second = launch(I2pNamesActivity.class);
        assertFalse(read(second, a -> a.findViewById(R.id.i2p_names_add_entry).isEnabled())); assertFalse(current.exists());
        jobs.release.countDown(); await(() -> !session.isBusy(), "Actual A file write and close completed");
        assertEquals("a.i2p", stored().entries.get(0).name); assertEquals("held A", stored().entries.get(0).provenance);
        refresh(); ready(second);
        draft(second, "b.i2p", target(2), "unsaved B");
        physical(R.id.i2p_names_editor_cancel);
        physical(R.id.i2p_names_resume_draft);
        assertEquals("b.i2p", text(second, R.id.i2p_names_name));
        assertEquals("unsaved B", text(second, R.id.i2p_names_provenance));
        assertEquals(1, stored().generation); assertEquals(1, stored().entries.size());
    }
    @Test public void emptyFirstUseConsentIsLocalLocalizedCancelableAndPersistsOnlyAfterAcceptance() throws Exception {
        for (final var locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale));
            final var screen = launch(I2pNamesActivity.class); ready(screen);
            assertEquals(text(screen, R.id.i2p_names_setup_empty), read(screen, a -> a.getString(R.string.i2p_names_setup)));
            physical(R.id.i2p_names_setup_empty); review(screen);
            assertEquals(text(screen, R.id.i2p_names_confirmation), read(screen, a -> a.getString(R.string.i2p_names_empty_consent)));
            assertEquals(text(screen, R.id.i2p_names_confirm), read(screen, a -> a.getString(R.string.i2p_names_empty_accept)));
            BoundedActivityAction.onActivity(screen, a -> {
                assertSame(a.getWindow().getDecorView(), a.findViewById(R.id.i2p_names_confirmation).getRootView());
                assertEquals(SharedPreferencesUtils.isAppProtectScreenContent(a),
                        (a.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0);
            });
            assertUnenrolled(); screen.recreate(); review(screen); assertUnenrolled();
            assertEquals(text(screen, R.id.i2p_names_confirmation), read(screen, a -> a.getString(R.string.i2p_names_empty_consent)));
            physical(R.id.i2p_names_cancel); ready(screen); assertUnenrolled();
            physical(R.id.i2p_names_setup_empty); review(screen); physical(R.id.i2p_names_back);
            assertTrue(read(screen, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
            physical(R.id.i2p_names_back);
            screen.close(); scenarios.remove(screen); await(() -> !session.isBusy(), "Unaccepted empty decision closed its file owner");
            assertUnenrolled();
        }
        final var accepted = launch(I2pNamesActivity.class); ready(accepted);
        assertFalse(read(accepted, a -> a.findViewById(R.id.i2p_names_confirm).isShown()));
        physical(R.id.i2p_names_setup_empty); review(accepted); physical(R.id.i2p_names_confirm); emptyCommitted(accepted);
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(new File(root, "lock").toPath()));
        assertEquals(1, stored().generation); assertTrue(stored().entries.isEmpty());
        final var exact = Files.readAllBytes(current.toPath());
        accepted.recreate(); emptyCommitted(accepted); assertArrayEquals(exact, Files.readAllBytes(current.toPath()));
        BoundedActivityAction.finishBeforeClose(accepted).close(); accepted.close(); scenarios.remove(accepted);
        await(() -> !session.isBusy(), "Accepted empty editor actually released");
        // Discard process-local session state and reopen real storage. This is NOT an OS death experiment.
        session = new I2pNamingSession(() -> AndroidI2pNamingFiles.open(context), jobs);
        AndroidI2pNamingSession.setForTests(context, session);
        final var reopened = launch(I2pNamesActivity.class); ready(reopened);
        assertFalse(read(reopened, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
        assertFalse(read(reopened, a -> a.findViewById(R.id.i2p_names_confirm).isShown()));
        refresh(); ready(reopened); assertArrayEquals(exact, Files.readAllBytes(current.toPath()));
        assertEquals(1, stored().generation); assertTrue(stored().entries.isEmpty());
    }
    @Test public void heldEmptyAcceptanceSurvivesRecreationFinishAndRetainsWriterUntilActualClose() throws Exception {
        final var first = launch(I2pNamesActivity.class); ready(first);
        physical(R.id.i2p_names_setup_empty); review(first);
        jobs.hold = true; physical(R.id.i2p_names_confirm); assertTrue(jobs.entered.await(5, TimeUnit.SECONDS));
        first.recreate(); assertTrue(session.isBusy()); assertUnenrolled();
        assertFalse(read(first, a -> a.findViewById(R.id.i2p_names_confirm).isEnabled()));
        BoundedActivityAction.finishBeforeClose(first).close(); first.close(); scenarios.remove(first);
        final var second = launch(I2pNamesActivity.class);
        assertFalse(read(second, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
        assertFalse(read(second, I2pNamesDeviceTest::readyForChange)); assertUnenrolled();
        jobs.release.countDown(); await(() -> !session.isBusy(), "Accepted empty write and actual file-owner finally");
        assertEquals(1, stored().generation); assertTrue(stored().entries.isEmpty());
        final var exact = Files.readAllBytes(current.toPath());
        refresh(); ready(second);
        assertFalse(read(second, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
        assertArrayEquals(exact, Files.readAllBytes(current.toPath()));
    }
    @Test public void staleEmptyConsentCannotReplaceAnInterveningRecordOrResetDamage() throws Exception {
        final var screen = launch(I2pNamesActivity.class); ready(screen);
        physical(R.id.i2p_names_setup_empty); review(screen);
        // Controlled hostile storage substitution, not a claim that a second writer is admitted.
        final var entry = new I2pNamingCodec.Entry("intervening.i2p", target(2), "synthetic intervening accepted record");
        final var exact = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, java.util.Collections.singletonList(entry)));
        Files.write(current.toPath(), exact); Os.chmod(current.getPath(), 0600);
        Files.write(new File(root, "lock").toPath(), new byte[]{1});
        physical(R.id.i2p_names_confirm);
        await(() -> !session.isBusy() && text(screen, R.id.i2p_names_status).startsWith(context.getString(R.string.i2p_names_stale)), "Empty first-use base became stale");
        assertArrayEquals(exact, Files.readAllBytes(current.toPath()));
        assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown()));
        refresh(); ready(screen);
        assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
        final var corrupt = new byte[]{7, 8, 9}; Files.write(current.toPath(), corrupt);
        refresh();
        await(() -> text(screen, R.id.i2p_names_status).startsWith(context.getString(R.string.i2p_names_corrupt)), "Damaged record remains blocked");
        assertFalse(read(screen, a -> a.findViewById(R.id.i2p_names_setup_empty).isShown()));
        assertFalse(read(screen, I2pNamesDeviceTest::readyForChange));
        assertArrayEquals(corrupt, Files.readAllBytes(current.toPath()));
    }
    private void assertUnenrolled() throws Exception {
        assertFalse(current.exists()); assertFalse(new File(root, "next").exists());
        assertArrayEquals("Opening or previewing may create a lock but never enroll", new byte[0], Files.readAllBytes(new File(root, "lock").toPath()));
    }
    private void emptyCommitted(ActivityScenario<Activity> screen) throws Exception {
        await(() -> read(screen, a -> readyForChange(a) && visibleStatus(a, R.string.i2p_names_empty_saved)), "Empty setup committed once and file owner released");
    }
    private ActivityScenario<Activity> launch(Class<?> cls) throws Exception {
        final var receipt = java.util.UUID.randomUUID().toString();
        final var intent = new Intent(context, cls).putExtra("purl.test.names.profile.receipt", receipt);
        final ActivityScenario<Activity> scenario = ActivityScenario.launch(intent); scenarios.add(scenario);
        if (cls == I2pNamesActivity.class) requestProfileOrientation(scenario, intent, receipt);
        return scenario;
    }
    /** Complete visible text of the separate Old/New mapping wells (their real TextViews; no combined confirmation view exists). */
    private static String wells(ActivityScenario<Activity> screen) {
        return read(screen, a -> {
            final var out = new StringBuilder();
            for (int id : new int[]{R.id.i2p_names_old_container, R.id.i2p_names_new_container}) collectText(a.findViewById(id), out);
            return out.toString();
        });
    }
    private static void collectText(View view, StringBuilder out) {
        if (view instanceof TextView text) out.append(text.getText()).append('\n');
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectText(group.getChildAt(i), out);
    }
    private void ready(ActivityScenario<Activity> screen) throws Exception {
        await(() -> read(screen, I2pNamesDeviceTest::readyForChange), "Actual local read settled");
    }
    private static boolean readyForChange(Activity activity) {
        View add = activity.findViewById(R.id.i2p_names_add_entry);
        return add != null && add.isShown() && add.isEnabled();
    }
    private static boolean visibleStatus(Activity activity, int message) {
        TextView status = activity.findViewById(R.id.i2p_names_status);
        return status != null && status.isShown() && activity.getString(message).contentEquals(status.getText());
    }
    private static void refresh() {
        physical(R.id.i2p_names_menu);
        onView(withId(R.id.i2p_names_refresh))
                .inRoot(androidx.test.espresso.matcher.RootMatchers.withDecorView(
                        androidx.test.espresso.matcher.ViewMatchers.hasDescendant(withId(R.id.i2p_names_refresh))))
                .perform(click());
    }
    private static void chooseAddress(ActivityScenario<Activity> screen, String name) {
        BoundedActivityAction.onActivity(screen, a -> ((EditText) a.findViewById(R.id.i2p_names_search)).setText(name));
        onView(org.hamcrest.Matchers.allOf(withId(R.id.i2p_names_row_name),
                androidx.test.espresso.matcher.ViewMatchers.withText(name))).perform(click());
    }
    private static void editAddress(ActivityScenario<Activity> screen, String name) {
        chooseAddress(screen, name);
        physical(R.id.i2p_names_edit_selected);
    }
    private void review(ActivityScenario<Activity> screen) throws Exception {
        await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown()), "Exact full confirmation shown");
        // Zorro offers Accept only after the review was scrolled through: read it with real swipes on the real page (the gate is never bypassed). Clear has no gate and no hint.
        for (int swipes = 0; swipes < 12 && read(screen, a -> !a.findViewById(R.id.i2p_names_confirm).isEnabled() && a.findViewById(R.id.i2p_names_dock_hint) != null
                && a.findViewById(R.id.i2p_names_dock_hint).isShown()); swipes++) onView(withId(R.id.i2p_names_scroll)).perform(swipeUp());
        await(() -> read(screen, a -> a.findViewById(R.id.i2p_names_confirm).isShown() && a.findViewById(R.id.i2p_names_confirm).isEnabled()), "Exact full confirmation ready");
    }
    private void committed(ActivityScenario<Activity> screen) throws Exception {
        await(() -> read(screen, a -> readyForChange(a) && visibleStatus(a, R.string.i2p_names_saved)),
                "Actual commit, file-owner finally and automatic reread");
    }
    private void draft(ActivityScenario<Activity> screen, String name, String destination, String provenance) {
        if (!read(screen, a -> a.findViewById(R.id.i2p_names_name).isShown())) physical(R.id.i2p_names_add_entry);
        BoundedActivityAction.onActivity(screen, a -> {
            ((EditText) a.findViewById(R.id.i2p_names_name)).setText(name); ((EditText) a.findViewById(R.id.i2p_names_destination)).setText(destination);
            ((EditText) a.findViewById(R.id.i2p_names_provenance)).setText(provenance);
        });
    }
    private void swipeActionIntoView(ActivityScenario<Activity> screen, int action) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        for (int swipes = 0; ; swipes++) {
            final boolean visible = read(screen, a -> {
                final View target = a.findViewById(action);
                final var clipped = new android.graphics.Rect(); final var frame = new android.graphics.Rect();
                a.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
                return target.isShown() && target.isEnabled() && target.getGlobalVisibleRect(clipped)
                        && androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast(90).matches(target)
                        && frame.contains(clipped);
            });
            assertTrue("Bounded real-scroll preparation", SystemClock.elapsedRealtime() <= deadline);
            if (visible) return;
            assertTrue("Action " + action + " reachable by at most three real upward swipes", swipes < 3);
            onView(withId(R.id.i2p_names_scroll)).perform(androidx.test.espresso.action.ViewActions.swipeUp());
        }
    }
    private static void physical(int id) { onView(withId(id)).perform(closeKeyboardAndSettle(), scrollWhenScrollable(), observePhysicalTarget(), click()); }
    private static ViewAction closeKeyboardAndSettle() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return any(View.class); }
            @Override public String getDescription() { return "Hide the IME and observe settled window insets before revealing the action"; }
            @Override public void perform(UiController controller, View view) {
                final var ime = androidx.core.view.ViewCompat.getWindowInsetsController(view);
                if (ime == null) { closeSoftKeyboard().perform(controller, view); return; }
                // Avoid the legacy result callback, which can time out for an already
                // hidden API36 IME. An unconditional hide also cancels a pending show.
                ime.hide(androidx.core.view.WindowInsetsCompat.Type.ime());
                final long end = SystemClock.elapsedRealtime()+3000; int stable=0;
                while(SystemClock.elapsedRealtime()<end && stable<3) {
                    controller.loopMainThreadForAtLeast(60);
                    final var insets=androidx.core.view.ViewCompat.getRootWindowInsets(view);
                    stable=insets!=null&&!insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())&&!view.getRootView().isLayoutRequested()?stable+1:0;
                }
                assertTrue("IME hidden and window settled before physical input",stable>=3);
            }
        };
    }
    /** Visibility during a swipe does not mean a ScrollView will deliver the
     * next touch to its child. Wait for the final position, then tap only once. */
    private static ViewAction settledReviewTarget() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return any(View.class); }
            @Override public String getDescription() { return "Wait for a stationary, visible review action"; }
            @Override public void perform(UiController controller, View view) {
                final long deadline = SystemClock.elapsedRealtime() + 3000;
                final View scroll = view.getRootView().findViewById(R.id.i2p_names_scroll);
                final var previous = new android.graphics.Rect();
                final var clipped = new android.graphics.Rect();
                final var frame = new android.graphics.Rect();
                int previousY = -1, stable = 0;
                while (SystemClock.elapsedRealtime() < deadline) {
                    controller.loopMainThreadForAtLeast(60);
                    view.getWindowVisibleDisplayFrame(frame);
                    final int y = scroll.getScrollY();
                    final boolean visible = view.hasWindowFocus() && view.isShown() && view.isEnabled()
                            && !scroll.isLayoutRequested() && !view.isLayoutRequested()
                            && view.getGlobalVisibleRect(clipped) && frame.contains(clipped)
                            && androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast(90).matches(view);
                    stable = visible && y == previousY && clipped.equals(previous) ? stable + 1 : 0;
                    previous.set(clipped);
                    previousY = y;
                    if (stable >= 5) return;
                }
                fail("Review action did not settle in the visible frame");
            }
        };
    }
    private static ViewAction observePhysicalTarget() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints(){return any(View.class);}
            @Override public String getDescription(){return "Record actual touch delivery without changing the click owner";}
            @Override public void perform(UiController controller,View view){
                view.setOnTouchListener((target,event)->{android.util.Log.i("P054NamesInput","target="+target.getId()+" action="+event.getActionMasked()+" raw="+event.getRawX()+","+event.getRawY());return false;});
                int[] at=new int[2];view.getLocationOnScreen(at);android.util.Log.i("P054NamesInput","before target="+view.getId()+" xy="+at[0]+","+at[1]+" size="+view.getWidth()+"x"+view.getHeight()+" enabled="+view.isEnabled());
            }
        };
    }
    /** Scrolls a control inside the page into view; Zorro's sticky dock sits outside the ScrollView and is already on screen. */
    private static ViewAction scrollWhenScrollable() {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return any(View.class); }
            @Override public String getDescription() { return "scroll into view when inside the page's ScrollView; a docked control is acted on in place"; }
            @Override public void perform(UiController controller, View view) {
                for (var parent = view.getParent(); parent != null; parent = parent.getParent()) if (parent instanceof ScrollView) { scrollTo().perform(controller, view); return; }
            }
        };
    }
    private void paste(ActivityScenario<Activity> screen, int id, String text) throws Exception {
      try (final var admission = new ClipboardOverlayAdmission()) {
        onMain(() -> {
            final var clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (!clipboardChanged) { previousClip = clipboard.getPrimaryClip(); clipboardChanged = true; }
            clipboard.setPrimaryClip(ClipData.newPlainText("test", text));
        });
        BoundedActivityAction.onActivity(screen, a -> {
            final EditText field = a.findViewById(id); field.setText(""); field.requestFocus(); assertTrue(field.onTextContextMenuItem(android.R.id.paste));
            final int envelope = id == R.id.i2p_names_destination ? 8194 : 4098;
            final int expectedLength = text.length() <= envelope ? text.length() : id == R.id.i2p_names_destination ? 8194 : 4097;
            final String actual = field.getText().toString(); assertEquals("Actual bounded public paste length", expectedLength, actual.length());
            assertEquals("Exact supplied text or the fixture's still-oversize prefix", text.substring(0, expectedLength), actual);
            if (text.length() > envelope) assertTrue("Clipping did not make an admissible prefix", actual.length() > (id == R.id.i2p_names_destination ? 8192 : 4096));
            final var item = new org.json.JSONObject(); NamesEvidence.put(item, "stage", "actual-public-paste");
            NamesEvidence.put(item, "field_id", id); NamesEvidence.put(item, "utf16", actual.length());
            final var bytes = actual.getBytes(java.nio.charset.StandardCharsets.UTF_8); NamesEvidence.put(item, "utf8", bytes.length);
            try { NamesEvidence.put(item, "sha256_base64", android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(bytes), android.util.Base64.NO_WRAP)); }
            catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
            NamesEvidence.emit(item);
        });
        admission.dismissAndAdmit(screen);
      }
    }
    private I2pNamingCodec.Snapshot stored() throws Exception { return I2pNamingCodec.decode(Files.readAllBytes(current.toPath())); }
    private static String target(int identity) throws Exception {
        final var bytes = new byte[387];
        bytes[0] = (byte) identity;
        bytes[1] = (byte) (identity >>> 8);
        return new Destination(Base64.encode(bytes)).toBase64();
    }
    private static String text(ActivityScenario<Activity> screen, int id) { return read(screen, a -> ((TextView) a.findViewById(id)).getText().toString()); }
    private static <T> T read(ActivityScenario<Activity> screen, Function<Activity, T> action) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(screen, a -> result.set(action.apply(a))); return result.get();
    }
    private static void await(BooleanSupplier condition, String label) throws Exception {
        final long end = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < end) { if (condition.getAsBoolean()) return; Thread.sleep(20); }
        assertTrue(label, condition.getAsBoolean());
    }
    private static void onMain(Runnable work) throws Exception {
        final var future = new FutureTask<Void>(() -> { work.run(); return null; }); new Handler(Looper.getMainLooper()).post(future);
        try { future.get(5, TimeUnit.SECONDS); } finally { future.cancel(false); }
    }
    private static final class KeyboardReadiness {
        private final Activity activity;
        private final View root, scroll;
        private CountDownLatch settled;
        private final java.util.Set<Object> animations = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private boolean animationObserved, animationEnded, sampling, closed;
        private int stableFrames, layoutGeneration;
        private String previousGeometry;
        private long deadline;
        private int targetId, scrollEvents, preparationScrollEvents, targetScrollEvents;
        private final android.view.ViewTreeObserver scrollObserver;
        private final android.view.ViewTreeObserver.OnScrollChangedListener scrolled = this::observedScroll;
        private final View.OnLayoutChangeListener layout = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> layoutGeneration++;
        private final Runnable frame = this::sample;
        KeyboardReadiness(Activity activity) {
            this.activity = activity; root = activity.findViewById(R.id.i2p_names_root); scroll = activity.findViewById(R.id.i2p_names_scroll);
            root.addOnLayoutChangeListener(layout); scroll.addOnLayoutChangeListener(layout);
            scrollObserver = scroll.getViewTreeObserver(); scrollObserver.addOnScrollChangedListener(scrolled);
            if (Build.VERSION.SDK_INT >= 30) Api30Keyboard.observe(root, this);
        }
        void observeTarget(ActivityScenario<Activity> scenario, long originalDeadline, int requestedTarget) throws Exception {
            final long remaining = originalDeadline - SystemClock.elapsedRealtime(); assertTrue("Original input deadline remains", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, current -> {
                assertSame(activity, current); targetId = requestedTarget;
            }, remaining);
        }
        void await(ActivityScenario<Activity> scenario, long originalDeadline, int requestedTarget) throws Exception {
            settled = new CountDownLatch(1);
            deadline = originalDeadline; targetId = requestedTarget;
            long remaining = deadline - SystemClock.elapsedRealtime(); assertTrue("Original keyboard deadline", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, current -> {
                assertSame(activity, current); sampling = true; stableFrames = 0; previousGeometry = null; root.postOnAnimation(frame);
            }, remaining);
            remaining = deadline - SystemClock.elapsedRealtime();
            assertTrue("Actual non-fullscreen keyboard animation/layout settles within original five seconds", remaining > 0 && settled.await(remaining, TimeUnit.MILLISECONDS));
            remaining = deadline - SystemClock.elapsedRealtime(); assertTrue("Original keyboard deadline", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, current -> {
                assertSame(activity, current); assertFalse(closed); assertTrue(ready());
            }, remaining);
        }
        private boolean ready() {
            final var inputMethod = (android.view.inputmethod.InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (inputMethod == null || inputMethod.isFullscreenMode()) return false;
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
            if (activity.isFinishing() || activity.isDestroyed() || !activity.getWindow().getDecorView().hasWindowFocus()
                    || androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                        != androidx.test.runner.lifecycle.Stage.RESUMED
                    || insets == null || !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                    || root.isLayoutRequested() || scroll.isLayoutRequested() || root.getHeight() <= 0 || scroll.getHeight() <= 0) return false;
            final var ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
            final var bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            // Visibility can be reported while the IME still covers only the navigation bar.
            if (ime.bottom <= bars.bottom) return false;
            if (!animations.isEmpty() || (animationObserved && !animationEnded)) return false;
            // Android may resize the decor itself or deliver window insets to the Activity.
            // In either case the visible editor must end at the actual IME boundary.
            final var visibleFrame = new android.graphics.Rect();
            activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(visibleFrame);
            final int[] scrollAt = new int[2];
            scroll.getLocationOnScreen(scrollAt);
            if (scrollAt[1] < visibleFrame.top || scrollAt[1] + scroll.getHeight() != visibleFrame.bottom) return false;
            if (targetId != 0) {
                final View target = activity.findViewById(targetId); final var visible = new android.graphics.Rect();
                if (activity.getCurrentFocus() == null || activity.getCurrentFocus().getId() != R.id.i2p_names_provenance
                        || target == null || target.isLayoutRequested() || !target.isEnabled() || !target.getGlobalVisibleRect(visible)
                        || !androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast(90).matches(target)) return false;
            }
            return stableFrames >= 2;
        }
        private String targetGeometry() {
            final View target = activity.findViewById(targetId == 0 ? R.id.i2p_names_add : targetId); final int[] location = new int[2]; target.getLocationOnScreen(location);
            final var visible = new android.graphics.Rect(); final boolean shown = target.getGlobalVisibleRect(visible);
            return location[0]+","+location[1]+","+target.getWidth()+","+target.getHeight()+","+shown+","+visible.toShortString();
        }
        private void observedScroll() {
            if (closed) return; scrollEvents++;
            if (targetId == 0 ? preparationScrollEvents++ >= 4 : targetScrollEvents++ >= 16) return;
            final var item = new org.json.JSONObject();
            NamesEvidence.put(item, "stage", "public-scroll-callback"); NamesEvidence.put(item, "elapsed", SystemClock.elapsedRealtime());
            NamesEvidence.put(item, "scroll_y", scroll.getScrollY()); NamesEvidence.put(item, "target", targetGeometry());
            NamesEvidence.put(item, "scroll_event", scrollEvents); NamesEvidence.put(item, "action_target", targetId);
            NamesEvidence.put(item, "focused_id", activity.getCurrentFocus() == null ? View.NO_ID : activity.getCurrentFocus().getId());
            final var stack = new StringBuilder(); int frames = 0;
            for (final var entry : Thread.currentThread().getStackTrace()) {
                if (entry.getClassName().startsWith("android.widget.") || entry.getClassName().startsWith("android.view.")) {
                    if (frames++ == 8) break; stack.append(entry.getClassName()).append('.').append(entry.getMethodName()).append(':').append(entry.getLineNumber()).append(';');
                }
            }
            NamesEvidence.put(item, "callback_stack_not_initiator_proof", stack.toString()); NamesEvidence.emit(item);
        }
        private void sample() {
            if (closed || !sampling || SystemClock.elapsedRealtime() >= deadline) return;
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
            final String geometry = root.getWidth()+":"+root.getHeight()+":"+root.getPaddingLeft()+":"+root.getPaddingTop()+":"+root.getPaddingRight()+":"+root.getPaddingBottom()+":"+scroll.getWidth()+":"+scroll.getHeight()+":"+scroll.getScrollY()+":"+targetGeometry()+":"+layoutGeneration+":"+(insets == null ? "missing" : insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())+":"+insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()));
            stableFrames = geometry.equals(previousGeometry) ? stableFrames + 1 : 1; previousGeometry = geometry;
            if (ready()) { sampling = false; settled.countDown(); }
            else root.postOnAnimation(frame);
        }
        void close() {
            closed = true; sampling = false; root.removeCallbacks(frame);
            root.removeOnLayoutChangeListener(layout); scroll.removeOnLayoutChangeListener(layout);
            if (scrollObserver.isAlive()) scrollObserver.removeOnScrollChangedListener(scrolled);
            if (Build.VERSION.SDK_INT >= 30) Api30Keyboard.clear(root);
        }
    }
    @androidx.annotation.RequiresApi(30)
    private static final class Api30Keyboard {
        static void observe(View root, KeyboardReadiness state) {
            root.setWindowInsetsAnimationCallback(new android.view.WindowInsetsAnimation.Callback(android.view.WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                @Override public void onPrepare(android.view.WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & (android.view.WindowInsets.Type.ime() | android.view.WindowInsets.Type.systemBars())) != 0) {
                        assertTrue("Bounded actual animation identities", state.animations.size() < 16);
                        state.animations.add(animation);
                        if ((animation.getTypeMask() & android.view.WindowInsets.Type.ime()) != 0) state.animationObserved = true;
                    }
                }
                @Override public android.view.WindowInsets onProgress(android.view.WindowInsets insets, java.util.List<android.view.WindowInsetsAnimation> running) { return insets; }
                @Override public void onEnd(android.view.WindowInsetsAnimation animation) {
                    if (state.animations.remove(animation) && (animation.getTypeMask() & android.view.WindowInsets.Type.ime()) != 0) state.animationEnded = true;
                }
            });
        }
        static void clear(View root) { root.setWindowInsetsAnimationCallback(null); }
    }

    static void requestProfileOrientation(ActivityScenario<Activity> scenario,
            android.content.Intent intent, String receipt) throws Exception {
        final var profile = InstrumentationRegistry.getArguments().getString("purlNamingProfile", "baseline");
        assertTrue(profile.equals("baseline") || profile.equals("large-portrait") || profile.equals("large-landscape")
                || profile.equals("font200-portrait") || profile.equals("font200-landscape"));
        final int requested = profile.endsWith("-landscape") ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        final int orientation = profile.endsWith("-landscape") ? android.content.res.Configuration.ORIENTATION_LANDSCAPE
                : android.content.res.Configuration.ORIENTATION_PORTRAIT;
        final var resumed = new CountDownLatch(1);
        final var observed = new AtomicReference<Activity>();
        final var ambiguous = new java.util.concurrent.atomic.AtomicBoolean();
        final var monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance();
        final androidx.test.runner.lifecycle.ActivityLifecycleCallback observer = (changed, stage) -> {
            if (stage != androidx.test.runner.lifecycle.Stage.RESUMED || !(changed instanceof I2pNamesActivity)
                    || changed.isFinishing() || changed.isDestroyed() || changed.getIntent() == null
                    || !intent.getComponent().equals(changed.getIntent().getComponent())
                    || !receipt.equals(changed.getIntent().getStringExtra("purl.test.names.profile.receipt"))
                    || changed.getResources().getConfiguration().orientation != orientation
                    || changed.getRequestedOrientation() != requested) return;
            if (!observed.compareAndSet(null, changed) && observed.get() != changed) ambiguous.set(true);
            resumed.countDown();
        };
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        try {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.names.profile.receipt"));
                monitor.addLifecycleCallback(observer);
                activity.setRequestedOrientation(requested); // One request for this unique locale launch.
                observer.onActivityLifecycleChanged(activity, monitor.getLifecycleStageOf(activity));
            });
            final long remaining = deadline - SystemClock.elapsedRealtime();
            assertTrue("Matching orientation must arrive within five seconds", remaining > 0 && resumed.await(remaining, TimeUnit.MILLISECONDS));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse("Ambiguous matching profile Activity", ambiguous.get());
                assertSame("Exact resumed instance remains owned by Scenario", observed.get(), activity);
                assertFalse(activity.isFinishing()); assertFalse(activity.isDestroyed());
                assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.names.profile.receipt"));
                assertEquals(androidx.test.runner.lifecycle.Stage.RESUMED, monitor.getLifecycleStageOf(activity));
                assertEquals(requested, activity.getRequestedOrientation());
                assertEquals(orientation, activity.getResources().getConfiguration().orientation);
                assertEquals(profile.startsWith("font200-") ? 2.0f : profile.equals("baseline") ? 1.0f : 1.5f, activity.getResources().getConfiguration().fontScale, 0.02f);
            });
        } finally { onMain(() -> monitor.removeLifecycleCallback(observer)); }
    }

    /** Same physical Espresso delegation/status/snapshot pattern as SharingServers SaveEvidence. */
    private static final class NamesEvidence implements AutoCloseable {
        private final ActivityScenario<Activity> scenario;
        private final String locale;
        private final int actionTarget;
        private final AtomicReference<Activity> exact = new AtomicReference<>();
        private TextView status;
        private int snapshots, transitions, dropped;
        private final android.text.TextWatcher observer = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (transitions++ < 16) {
                    final var item = item("status-transition"); put(item, "text", s.toString());
                    model(exact.get(), item); emit(item);
                } else dropped++;
            }
            @Override public void afterTextChanged(android.text.Editable s) { }
        };
        NamesEvidence(ActivityScenario<Activity> scenario, String locale) { this(scenario, locale, R.id.i2p_names_add); }
        NamesEvidence(ActivityScenario<Activity> scenario, String locale, int actionTarget) {
            this.scenario = scenario; this.locale = locale; this.actionTarget = actionTarget;
            BoundedActivityAction.onActivity(scenario, activity -> {
                exact.set(activity); status = activity.findViewById(R.id.i2p_names_editor_message);
                status.addTextChangedListener(observer);
            });
        }
        androidx.test.espresso.ViewAction physicalClick() {
            final var delegate = click();
            return new androidx.test.espresso.ViewAction() {
                @Override public org.hamcrest.Matcher<View> getConstraints() { return delegate.getConstraints(); }
                @Override public String getDescription() { return delegate.getDescription(); }
                @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                    final var activity = exact.get(); assertSame(activity.findViewById(actionTarget), view);
                    snapshot(activity, "tap-before");
                    delegate.perform(controller, view); // Exactly one original physical click; listener untouched.
                    snapshot(activity, "tap-returned");
                }
            };
        }
        void capture(String stage) { BoundedActivityAction.onActivity(scenario, a -> snapshot(a, stage)); }
        private void snapshot(Activity a, String stage) {
            assertTrue("Bounded naming evidence", snapshots++ < 6);
            final var item = item(stage); put(item, "same_instance", a == exact.get());
            put(item, "receipt", a.getIntent().getStringExtra("purl.test.names.profile.receipt"));
            put(item, "lifecycle", androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(a).name());
            put(item, "finishing", a.isFinishing()); put(item, "destroyed", a.isDestroyed());
            put(item, "window_focus", a.getWindow().getDecorView().hasWindowFocus());
            put(item, "focused_id", a.getCurrentFocus() == null ? View.NO_ID : a.getCurrentFocus().getId());
            put(item, "orientation", a.getResources().getConfiguration().orientation);
            put(item, "font", a.getResources().getConfiguration().fontScale);
            for (final int id : new int[]{R.id.i2p_names_name, R.id.i2p_names_destination, R.id.i2p_names_provenance}) {
                final EditText field = a.findViewById(id); final String value = field.getText().toString();
                final var data = new org.json.JSONObject(); put(data, "length", value.length());
                try { put(data, "sha256_base64", android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)), android.util.Base64.NO_WRAP)); }
                catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
                put(data, "focused", field.hasFocus()); put(data, "selection", field.getSelectionStart()+":"+field.getSelectionEnd());
                put(item, Integer.toString(id), data);
            }
            final View button = a.findViewById(actionTarget); final var rect = new android.graphics.Rect();
            put(item, "action_target", actionTarget);
            final int[] location = new int[2]; button.getLocationOnScreen(location);
            final var center = androidx.test.espresso.action.GeneralLocation.CENTER.calculateCoordinates(button);
            put(item, "button_enabled", button.isEnabled()); put(item, "button_listener", button.hasOnClickListeners());
            put(item, "button_global_visible", button.getGlobalVisibleRect(rect)); put(item, "button_visible_rect", rect.toShortString());
            put(item, "button_bounds", location[0]+","+location[1]+","+button.getWidth()+","+button.getHeight());
            put(item, "button_center", center[0]+","+center[1]);
            final View root = a.findViewById(R.id.i2p_names_root), scroll = a.findViewById(R.id.i2p_names_scroll);
            put(item, "root_size", root.getWidth()+","+root.getHeight());
            put(item, "root_padding", root.getPaddingLeft()+","+root.getPaddingTop()+","+root.getPaddingRight()+","+root.getPaddingBottom());
            put(item, "scroll", scroll.getHeight()+","+scroll.getScrollY());
            final View decor = a.getWindow().getDecorView(); final var visibleFrame = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(visibleFrame);
            final int[] rootLocation = new int[2], decorLocation = new int[2];
            root.getLocationOnScreen(rootLocation); decor.getLocationOnScreen(decorLocation);
            put(item, "root_location", rootLocation[0]+","+rootLocation[1]);
            put(item, "decor_location", decorLocation[0]+","+decorLocation[1]);
            put(item, "decor_size", decor.getWidth()+","+decor.getHeight());
            put(item, "decor_visible_frame", visibleFrame.toShortString());
            put(item, "soft_input_mode", a.getWindow().getAttributes().softInputMode);
            put(item, "window_flags", a.getWindow().getAttributes().flags);
            put(item, "system_ui_visibility", decor.getSystemUiVisibility());
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
            put(item, "ime_visible", insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()));
            put(item, "ime_insets", insets == null ? "unavailable" : insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).toString());
            put(item, "system_bar_insets", insets == null ? "unavailable" : insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).toString());
            put(item, "status", status.getText().toString()); put(item, "transitions", transitions); put(item, "dropped", dropped);
            final View confirm = a.findViewById(R.id.i2p_names_confirm);
            put(item, "confirm_shown", confirm.isShown()); put(item, "confirm_enabled", confirm.isEnabled());
            model(a, item); emit(item);
        }
        private static void model(Activity a, org.json.JSONObject item) {
            try {
                for (final String key : new String[]{"draftVersion", "previewVersion"}) {
                    final var field = I2pNamesActivity.class.getDeclaredField(key); field.setAccessible(true); put(item, key, field.getLong(a));
                }
                final var accepted = I2pNamesActivity.class.getDeclaredField("acceptedReview");
                accepted.setAccessible(true);
                put(item, "accepted_review_retained", accepted.get(a) != null);
                final var selection = I2pNamesActivity.class.getDeclaredField("selectedName"); selection.setAccessible(true);
                final String selectedName = (String) selection.get(a);
                put(item, "selected_name", selectedName == null ? org.json.JSONObject.NULL : selectedName);
                final var field = I2pNamesActivity.class.getDeclaredField("editor"); field.setAccessible(true);
                final var editor = (I2pNamingSession.Editor) field.get(a);
                put(item, "phase", editor == null ? "no-editor" : editor.view().phase.name());
                put(item, "working", editor != null && editor.isWorking());
                put(item, "store_status", editor == null ? "no-editor" : editor.view().status.name());
                put(item, "confirmation_present", editor != null && editor.view().confirmation != null);
            } catch (ReflectiveOperationException failure) { throw new AssertionError("Exact test-only naming metadata", failure); }
        }
        private org.json.JSONObject item(String stage) {
            final var item = new org.json.JSONObject(); put(item, "stage", stage); put(item, "locale", locale);
            put(item, "elapsed", SystemClock.elapsedRealtime()); return item;
        }
        private static void put(org.json.JSONObject item, String key, Object value) {
            try { item.put(key, value); } catch (org.json.JSONException failure) { throw new AssertionError(failure); }
        }
        private static void emit(org.json.JSONObject item) {
            final String text = item.toString(); assertTrue("Bounded naming metadata log", text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 3900);
            android.util.Log.i("NamesUiEvidence", text);
        }
        @Override public void close() throws Exception { onMain(() -> status.removeTextChangedListener(observer)); }
    }
    /** Own clipboard mutations only; actual rooted identity, never WM/accessibility title guesses. */
    private static final class ClipboardOverlayAdmission implements AutoCloseable {
        private final android.app.UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        private final int originalFlags, selectedFlags;
        private final long deadline = SystemClock.elapsedRealtime() + 5000;
        private int readinessEvents, readinessSamples, missingDismissSamples;
        private int lastObservedFlags = Integer.MIN_VALUE, lastObservedWindows = Integer.MIN_VALUE;
        private boolean pendingUnknownSystemRoot;
        private int lastUnknownSystemWindow = -1, unknownRootEvents;
        ClipboardOverlayAdmission() throws InterruptedException { this(true); }
        ClipboardOverlayAdmission(boolean requireCleanBaseline) throws InterruptedException {
            final var info = automation.getServiceInfo(); assertNotNull("Actual UiAutomation service", info);
            originalFlags = info.flags;
            selectedFlags = originalFlags | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            info.flags = selectedFlags; automation.setServiceInfo(info);
            try {
                final var baseline = observe(false);
                if (requireCleanBaseline) assertEquals("No foreign baseline clipboard root", 0, baseline[0]);
            } catch (InterruptedException | RuntimeException | Error failure) {
                try { close(); } catch (RuntimeException | Error cleanupFailure) { failure.addSuppressed(cleanupFailure); }
                throw failure;
            }
        }
        /** Returns actual clipboard roots and whether one supported dismiss action was dispatched. */
        private void remaining() {
            assertTrue(pendingUnknownSystemRoot
                    ? "Unknown system root cannot prove clipboard absence; last window=" + lastUnknownSystemWindow
                    : "Original clipboard observation deadline", SystemClock.elapsedRealtime() < deadline);
        }
        private java.util.List<android.view.accessibility.AccessibilityWindowInfo> readyWindows() throws InterruptedException {
            while (SystemClock.elapsedRealtime() < deadline) {
                final var info = automation.getServiceInfo(); remaining();
                final int flags = info == null ? -1 : info.flags;
                if (flags == selectedFlags) {
                    final var windows = automation.getWindows(); remaining();
                    recordReadiness(flags, windows.size());
                    assertTrue("Bounded actual window inventory", windows.size() <= 32);
                    if (!windows.isEmpty()) return windows;
                } else recordReadiness(flags, -1); // Windows not queried without selected service flags.
                Thread.sleep(Math.min(20, Math.max(1, deadline - SystemClock.elapsedRealtime())));
            }
            fail("Actual UiAutomation flags and nonempty window inventory within original five seconds; flags="
                    + lastObservedFlags + " windows=" + lastObservedWindows + " samples=" + readinessSamples);
            throw new AssertionError("Unreachable after failed observation readiness");
        }
        private void recordReadiness(int flags, int windows) {
            readinessSamples++;
            if (readinessEvents < 12 && (flags != lastObservedFlags || windows != lastObservedWindows)) {
                readinessEvents++;
                android.util.Log.i("NamesClipboardAdmission", "observation readiness elapsed=" + SystemClock.elapsedRealtime()
                        + " actual_flags=" + flags + " selected_flags=" + selectedFlags + " windows=" + windows
                        + " samples=" + readinessSamples + " remaining_ms=" + (deadline - SystemClock.elapsedRealtime()));
            }
            lastObservedFlags = flags; lastObservedWindows = windows;
        }
        private int[] observe(boolean mayDismiss) throws InterruptedException {
            while (SystemClock.elapsedRealtime() < deadline) {
                final var windows = readyWindows();
                pendingUnknownSystemRoot = false;
                int overlays = 0, dispatched = 0;
                android.view.accessibility.AccessibilityNodeInfo selectedDismiss = null;
                int selectedWindow = -1, selectedPreview = 0, selectedMinimized = 0;
                android.graphics.Rect selectedBounds = null;
                try {
                    for (final var window : windows) {
                        remaining(); final var root = window.getRoot(); remaining();
                        if (root == null) {
                            if (window.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM) {
                                pendingUnknownSystemRoot = true;
                                if (unknownRootEvents < 12 && window.getId() != lastUnknownSystemWindow) {
                                    unknownRootEvents++;
                                    final var bounds = new android.graphics.Rect(); window.getBoundsInScreen(bounds);
                                    android.util.Log.i("NamesClipboardAdmission", "unavailable system root window=" + window.getId()
                                            + " type=" + window.getType() + " layer=" + window.getLayer()
                                            + " focused=" + window.isFocused() + " active=" + window.isActive()
                                            + " bounds=" + bounds.toShortString() + " remaining_ms=" + (deadline - SystemClock.elapsedRealtime()));
                                }
                                lastUnknownSystemWindow = window.getId();
                            }
                            continue;
                        }
                        final var owned = new ArrayList<android.view.accessibility.AccessibilityNodeInfo>(); owned.add(root);
                        try {
                            if (!"com.android.systemui".equals(String.valueOf(root.getPackageName()))) continue;
                            assertEquals("Actual SysUI root window owner", window.getId(), root.getWindowId());
                            final var preview = root.findAccessibilityNodeInfosByViewId("com.android.systemui:id/clipboard_preview"); owned.addAll(preview); remaining();
                            final var minimized = root.findAccessibilityNodeInfosByViewId("com.android.systemui:id/minimized_preview"); owned.addAll(minimized); remaining();
                            final var dismiss = root.findAccessibilityNodeInfosByViewId("com.android.systemui:id/dismiss_button"); owned.addAll(dismiss); remaining();
                            assertTrue("Unique bounded clipboard anchors", preview.size() <= 1 && minimized.size() <= 1 && dismiss.size() <= 1);
                            if (preview.isEmpty() && minimized.isEmpty()) {
                                assertTrue("Unknown SysUI dismiss root refuses admission", dismiss.isEmpty());
                                continue;
                            }
                            assertEquals("Clipboard root has actual system type", android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM, window.getType());
                            assertEquals("Unique actual clipboard root", 1, ++overlays);
                            for (final var node : owned) {
                                assertEquals("Exact clipboard node package", "com.android.systemui", String.valueOf(node.getPackageName()));
                                assertEquals("Node belongs to exact observed window", window.getId(), node.getWindowId());
                            }
                            // System UI can publish the preview before the dismiss node, or
                            // retain it during dismissal. This still counts as a present overlay:
                            // a clean baseline fails, and dismissAndAdmit must observe again
                            // under its original deadline. Never click the preview itself.
                            if (dismiss.isEmpty()) {
                                if (missingDismissSamples++ == 0)
                                    android.util.Log.i("NamesClipboardAdmission", "clipboard present without dismiss node window="
                                            + window.getId() + " remaining_ms=" + (deadline - SystemClock.elapsedRealtime()));
                                continue;
                            }
                            assertEquals("Real clipboard dismiss node", 1, dismiss.size());
                            final var button = dismiss.get(0); final var bounds = new android.graphics.Rect(); button.getBoundsInScreen(bounds);
                            if (mayDismiss && button.isVisibleToUser()) {
                                assertTrue(button.isEnabled() && button.isClickable()); assertFalse(bounds.isEmpty());
                                assertTrue(button.getActionList().contains(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK));
                                // Retain one exact observed node; do not mutate an inventory still being inspected.
                                assertNull(selectedDismiss); assertTrue(owned.remove(button)); selectedDismiss = button;
                                selectedWindow = window.getId(); selectedPreview = preview.size(); selectedMinimized = minimized.size();
                                selectedBounds = bounds;
                            }
                        } finally { for (final var node : owned) node.recycle(); }
                    }
                    if (pendingUnknownSystemRoot) {
                        Thread.sleep(Math.min(20, Math.max(1, deadline - SystemClock.elapsedRealtime())));
                        continue; // No action or absence/admission from an incomplete system-root inventory.
                    }
                    remaining();
                    if (selectedDismiss != null) {
                        android.util.Log.i("NamesClipboardAdmission", "actual clipboard root window="+selectedWindow+" preview="+selectedPreview+" minimized="+selectedMinimized+" dismiss_bounds="+selectedBounds.toShortString());
                        assertTrue("Actual owned clipboard dismissal accepted once", selectedDismiss.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));
                        dispatched++;
                    }
                    return new int[]{overlays, dispatched};
                } finally { if (selectedDismiss != null) selectedDismiss.recycle(); }
            }
            remaining();
            throw new AssertionError("Unreachable after expired complete-root observation");
        }
        void dismissAndAdmit(ActivityScenario<Activity> screen) throws Exception {
            final long end = deadline;
            boolean observed = false, dispatched = false;
            while (SystemClock.elapsedRealtime() < end) {
                final var observation = observe(!dispatched); observed |= observation[0] != 0; dispatched |= observation[1] != 0;
                if (observation[0] == 0) {
                    if (screen != null) {
                        final long remaining = end - SystemClock.elapsedRealtime(); assertTrue("Original clipboard admission deadline", remaining > 0);
                        crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(screen, a -> {
                            assertTrue(a instanceof I2pNamesActivity);
                            assertEquals(androidx.test.runner.lifecycle.Stage.RESUMED, androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(a));
                            assertFalse(a.isFinishing()); assertFalse(a.isDestroyed()); assertTrue(a.getWindow().getDecorView().hasWindowFocus());
                        }, remaining);
                        // Recheck actual roots after Main admission; a title mismatch is never absence.
                        if (observe(false)[0] != 0) continue;
                    }
                    assertTrue("Conditional clipboard admission within five seconds", SystemClock.elapsedRealtime() < end);
                    android.util.Log.i("NamesClipboardAdmission", "actual rooted clipboard absence; observed="+observed+" dispatched="+dispatched+" app_required="+(screen != null));
                    return;
                }
                Thread.sleep(20); // Existing bounded polling cadence, no fixed settling delay.
            }
            fail("Actual rooted clipboard dismissal/admission within five seconds; observed="+observed+" dispatched="+dispatched
                    +" missingDismissSamples="+missingDismissSamples);
        }
        @Override public void close() {
            final var info = automation.getServiceInfo(); assertNotNull(info); assertEquals("Owned observation flags unchanged", selectedFlags, info.flags);
            info.flags = originalFlags; automation.setServiceInfo(info); assertEquals("UiAutomation flags restored", originalFlags, automation.getServiceInfo().flags);
        }
    }

    private static final class HeldExecutor implements Executor {
        final ExecutorService worker = Executors.newSingleThreadExecutor(); volatile boolean hold;
        final CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        @Override public void execute(Runnable job) { worker.execute(() -> {
            if (hold) { entered.countDown(); try { assertTrue("Held operation must be explicitly released", release.await(20, TimeUnit.SECONDS)); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); } }
            job.run();
        }); }
    }
}
