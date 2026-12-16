package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.DraftBackInput;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.SharingServersActivity;

/** Opt-in real executor/atomic-file lifetime experiment; production helpers remain unmodified. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class SharingServersSaveLifetimeDeviceTest {
    private Context context;
    @Before public void requireDisposableCell() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(context.getPackageName().endsWith(".sharingservers"));
        final var sdk = InstrumentationRegistry.getArguments().getString("purlSharingSdk", "");
        assertTrue("Only the API 30 minimum and the API 36 current cell are admitted", sdk.equals("30") || sdk.equals("36")); assertEquals(Integer.parseInt(sdk), Build.VERSION.SDK_INT);
        assertEquals("x86_64", Build.SUPPORTED_64_BIT_ABIS[0]); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
    }
    @Test public void explicitQueuedSaveCompletesAfterRecreationWithoutDestroyedCallbackOrReplay() throws Exception {
        exercise(true);
    }
    @Test public void explicitQueuedSaveCompletesAfterCloseWithoutDestroyedCallbackOrReplay() throws Exception {
        exercise(false);
    }
    @Test public void submissionRefusalReleasesSaveAuthorityForANewScreen() throws Exception {
        final var authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_SHARING_SERVERS);
        final byte[] previous = authority.exists() ? Files.readAllBytes(authority.toPath()) : null;
        final var language = SharedPreferencesUtils.getAppLanguage(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
            final var before = Files.readAllBytes(authority.toPath());
            try (ActivityScenario<Activity> first = profiledLaunch()) {
                await(() -> read(first, activity -> activity.findViewById(R.id.sharing_restore).isEnabled()), "Initial load");
                BoundedActivityAction.onActivity(first, activity -> {
                    executor((SharingServersActivity) activity).shutdown();
                    assertTrue(activity.findViewById(R.id.sharing_save).performClick());
                    assertEquals(activity.getString(R.string.sharing_save_failed), SharingServersDeviceTest.statusText(activity));
                    assertFalse(SharingServerSaveGate.isBusy());
                });
                assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
                BoundedActivityAction.finishBeforeClose(first).close();
            }
            try (ActivityScenario<Activity> next = profiledLaunch()) {
                await(() -> read(next, activity -> activity.findViewById(R.id.sharing_restore).isEnabled()), "New screen after refused submission");
                BoundedActivityAction.onActivity(next, activity -> {
                    ((CompoundButton) activity.findViewById(R.id.sharing_custom)).setChecked(true);
                    ((EditText) activity.findViewById(R.id.sharing_mailbox)).setText("wss://after-refusal.example/v1");
                    ((EditText) activity.findViewById(R.id.sharing_host)).setText("after-refusal.example");
                    ((EditText) activity.findViewById(R.id.sharing_port)).setText("5001");
                    assertTrue(activity.findViewById(R.id.sharing_save).performClick());
                });
                // Each skin shows its own Saved text: Zorro's saved composition, or Clear's short result under its Saved heading.
                await(() -> read(next, SharingServersDeviceTest::statusText).equals(SharingServersDeviceTest.displayedSavedText(read(next, Function.identity()))), "Actual successor save");
                assertEquals("after-refusal.example:5001", SharedPreferencesUtils.getSharingServerConfig(context).fileRelay().authority());
                final var savedScreen = read(next, activity -> (SharingServersActivity) activity);
                executor(savedScreen).submit(() -> { }).get(5, TimeUnit.SECONDS);
                BoundedActivityAction.finishBeforeClose(next).close();
                assertTrue(executor(savedScreen).awaitTermination(5, TimeUnit.SECONDS));
            }
        } finally {
            assertFalse("No writer at restoration", SharingServerSaveGate.isBusy());
            if (previous == null) Files.deleteIfExists(authority.toPath()); else Files.write(authority.toPath(), previous);
            Files.deleteIfExists(SharingServerStore.pending(authority).toPath());
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
        }
    }
    private enum SaveCase {
        CUSTOM, DEFAULT, RESTORE, REVERTED, RESTORE_REVERTED, FAILED, FAILED_REVERTED;

        boolean restore() { return this == RESTORE || this == RESTORE_REVERTED; }
        boolean reverted() { return this == REVERTED || this == RESTORE_REVERTED || this == FAILED_REVERTED; }
        boolean refused() { return this == FAILED || this == FAILED_REVERTED; }
    }

    @Test public void rotatedBackUsesOnlyConfirmedSaveOrRestoreWithoutReplacingLaterEdits() throws Exception {
        final var file = new File(context.getFilesDir(), SharedPreferencesUtils.APP_SHARING_SERVERS);
        final var previous = file.exists() ? Files.readAllBytes(file.toPath()) : null;
        final var language = SharedPreferencesUtils.getAppLanguage(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
            for (var test : SaveCase.values()) {
                // Keep the post-completion cases, and also exit before the queued install.
                rotatedBack(file, test, false);
                if (!test.refused()) rotatedBack(file, test, true);
            }
            for (boolean gesture : DraftBackInput.modes()) {
                final byte[] before = Files.readAllBytes(file.toPath());
                for (boolean dirty : new boolean[]{false, true}) {
                    try (var scenario = profiledLaunch()) {
                        await(() -> read(scenario, a -> a.findViewById(R.id.sharing_restore).isEnabled()), "Loaded for Back");
                        if (dirty) scenario.onActivity(a -> a.<EditText>findViewById(R.id.sharing_port).setText("5009"));
                        DraftBackInput.back(scenario, gesture);
                        if (dirty) DraftBackInput.discard();
                        DraftBackInput.finished(scenario);
                    }
                    assertArrayEquals(before, Files.readAllBytes(file.toPath()));
                }
            }
        } finally {
            assertFalse(SharingServerSaveGate.isBusy());
            if (previous == null) Files.deleteIfExists(file.toPath()); else Files.write(file.toPath(), previous);
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
        }
    }

    private void rotatedBack(File file, SaveCase test, boolean exitWhileHeld) throws Exception {
        final var original = SharingServerConfig.custom("wss://before.example/v1", "files.example", "5001");
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, original));
        final byte[] before = Files.readAllBytes(file.toPath());
        final var pending = SharingServerStore.pending(file).toPath();
        assertFalse(Files.exists(pending));
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var moves = new AtomicInteger();
        final var observer = new FileObserver(context.getFilesDir(), FileObserver.MOVED_TO) {
            @Override public void onEvent(int event, String path) {
                if ((event & MOVED_TO) != 0 && file.getName().equals(path)) moves.incrementAndGet();
            }
        };
        try (var scenario = profiledLaunch()) {
            await(() -> read(scenario, a -> a.findViewById(R.id.sharing_restore).isEnabled()), "Initial read");
            final var worker = executor(read(scenario, a -> (SharingServersActivity) a));
            observer.startWatching();
            final var holder = worker.submit(() -> {
                entered.countDown();
                assertTrue(release.await(15, TimeUnit.SECONDS));
                return null;
            });
            try {
                assertTrue(entered.await(3, TimeUnit.SECONDS));
                scenario.onActivity(a -> {
                    a.<EditText>findViewById(R.id.sharing_port).setText("05002");
                    if (test == SaveCase.DEFAULT) a.<CompoundButton>findViewById(R.id.sharing_official).setChecked(true);
                    var command = a.findViewById(test.restore() ? R.id.sharing_restore : R.id.sharing_save);
                    assertTrue(command.isEnabled() && command.performClick());
                });
                for (int pass = 0; pass < 2; pass++) {
                    scenario.recreate();
                    await(() -> read(scenario, a -> !(Boolean) field((SharingServersActivity) a, "loading")), "Read before install");
                    assertFalse(read(scenario, a -> a.findViewById(R.id.sharing_restore).isEnabled()));
                    if (pass == 0 && test.reverted())
                        scenario.onActivity(a -> a.<EditText>findViewById(R.id.sharing_port).setText("5001"));
                }
                assertArrayEquals(before, Files.readAllBytes(file.toPath()));
                assertEquals(0, moves.get());
                if (exitWhileHeld || test.reverted()) {
                    scenario.onActivity(a -> {
                        assertEquals(test.reverted() ? "5001" : "05002",
                                a.<EditText>findViewById(R.id.sharing_port).getText().toString());
                        assertTrue(a.findViewById(R.id.sharing_back).performClick());
                        assertEquals("Pending Back compares with the submitted fields", !test.reverted(), a.isFinishing());
                    });
                    if (test.reverted()) {
                        if (exitWhileHeld) DraftBackInput.discard();
                        else {
                            onView(withId(android.R.id.button1)).inRoot(isDialog())
                                    .check(matches(withText(R.string.draft_keep_editing))).perform(click());
                            scenario.onActivity(a -> {
                                assertFalse(a.isFinishing());
                                assertEquals("5001", a.<EditText>findViewById(R.id.sharing_port).getText().toString());
                            });
                        }
                    }
                    if (exitWhileHeld) DraftBackInput.finished(scenario);
                    assertTrue("Back does not cancel the original submission", SharingServerSaveGate.isBusy());
                    assertEquals(0, moves.get());
                    assertArrayEquals(before, Files.readAllBytes(file.toPath()));
                }
                if (test.refused()) Files.createDirectory(pending);
            } finally {
                release.countDown();
                holder.get(5, TimeUnit.SECONDS);
                assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
            }
            assertFalse(SharingServerSaveGate.isBusy());
            if (!exitWhileHeld)
                await(() -> read(scenario, a -> a.findViewById(R.id.sharing_restore).isEnabled()), "Retired write");
            var installed = SharedPreferencesUtils.getSharingServerConfig(context);
            if (test.refused()) {
                assertArrayEquals(before, Files.readAllBytes(file.toPath()));
                scenario.onActivity(a -> assertEquals(a.getString(R.string.sharing_save_failed),
                        SharingServersDeviceTest.statusText(a)));
            } else {
                await(() -> moves.get() > 0, "One actual install");
                var expected = test == SaveCase.DEFAULT || test.restore() ? SharingServerConfig.official()
                        : SharingServerConfig.custom(original.mailboxUrl(), original.fileRelay().host(), "5002");
                assertEquals(expected.mode(), installed.mode());
                assertEquals(expected.mailboxUrl(), installed.mailboxUrl());
                assertEquals(expected.fileRelay().authority(), installed.fileRelay().authority());
            }
            if (exitWhileHeld) {
                assertEquals("Only the original submission installs", 1, moves.get());
                return;
            }
            boolean dirty = test.refused() ? !test.reverted() : test.reverted();
            scenario.onActivity(a -> {
                if (test.reverted() || test.refused()) assertEquals(test.reverted() ? "5001" : "05002",
                        a.<EditText>findViewById(R.id.sharing_port).getText().toString());
                assertTrue(a.findViewById(R.id.sharing_back).performClick());
                assertEquals(!dirty, a.isFinishing());
            });
            if (dirty) DraftBackInput.discard();
            DraftBackInput.finished(scenario);
            assertEquals(test.refused() ? 0 : 1, moves.get());
        } finally {
            observer.stopWatching();
            if (test.refused()) Files.deleteIfExists(pending);
        }
    }

    private void exercise(boolean recreate) throws Exception {
        final var authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_SHARING_SERVERS);
        final byte[] previous = authority.exists() ? Files.readAllBytes(authority.toPath()) : null;
        final var language = SharedPreferencesUtils.getAppLanguage(context);
        final boolean tor = SharedPreferencesUtils.isAppUseTor(context);
        final var release = new CountDownLatch(1); final var entered = new CountDownLatch(1);
        final var moves = new AtomicInteger(); final var destroyedChanges = new AtomicInteger();
        final var old = new AtomicReference<SharingServersActivity>(); final var oldStatus = new AtomicReference<TextView>();
        ExecutorService executor = null, recreatedExecutor = null; Future<?> holder = null, completed = null;
        ActivityScenario<Activity> scenario = null, reopened = null;
        final var observer = new FileObserver(context.getFilesDir().getAbsolutePath(), FileObserver.MOVED_TO) {
            @Override public void onEvent(int event, String path) {
                if ((event & FileObserver.MOVED_TO) != 0 && authority.getName().equals(path)) moves.incrementAndGet();
            }
        };
        try {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
            final var before = Files.readAllBytes(authority.toPath());
            scenario = profiledLaunch();
            final var activeScenario = scenario;
            await(() -> read(activeScenario, activity -> activity.findViewById(R.id.sharing_restore).isEnabled()), "Initial actual load");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var screen = (SharingServersActivity) activity; old.set(screen);
                ((CompoundButton) screen.findViewById(R.id.sharing_custom)).setChecked(true);
                ((EditText) screen.findViewById(R.id.sharing_mailbox)).setText("WSS://QUEUED.Example.:08443/session");
                ((EditText) screen.findViewById(R.id.sharing_host)).setText("FILES.Example.");
                ((EditText) screen.findViewById(R.id.sharing_port)).setText("05001");
                assertTrue(screen.findViewById(R.id.sharing_save).isEnabled());
            });
            executor = executor(old.get()); observer.startWatching();
            holder = executor.submit(() -> {
                entered.countDown();
                try { assertTrue("Finite test holder released", release.await(15, TimeUnit.SECONDS)); }
                catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
            });
            assertTrue("Real Activity worker entered holder", entered.await(3, TimeUnit.SECONDS));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(activity.findViewById(R.id.sharing_save).performClick());
                assertFalse(activity.findViewById(R.id.sharing_restore).isEnabled());
                final TextView status = activity.findViewById(R.id.sharing_status); oldStatus.set(status);
                assertEquals(activity.getString(R.string.sharing_saving), status.getText().toString());
                status.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                    @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                        if (old.get().isDestroyed()) destroyedChanges.incrementAndGet();
                    }
                    @Override public void afterTextChanged(Editable text) { }
                });
            });
            completed = executor.submit(() -> { }); // Queued after the real production Save, before shutdown.
            assertArrayEquals("Save still genuinely queued", before, Files.readAllBytes(authority.toPath()));
            final ActivityScenario<Activity> successor;
            if (recreate) {
                scenario.recreate(); successor = scenario;
            } else {
                BoundedActivityAction.onActivity(scenario, Activity::finish);
                await(() -> main(old.get()::isDestroyed), "Old screen closed before reopening");
                reopened = profiledLaunch();
                successor = reopened;
            }
            await(() -> !read(successor, activity -> (Boolean) field((SharingServersActivity) activity, "loading")), "Successor actual load while A held");
            final var recreated = read(successor, activity -> (SharingServersActivity) activity);
            assertNotSame(old.get(), recreated); recreatedExecutor = executor(recreated);
            executor(recreated).submit(() -> { }).get(5, TimeUnit.SECONDS); main(() -> null);
            assertArrayEquals("New screen did not replay queued A", before, Files.readAllBytes(authority.toPath()));
            assertFalse("New screen has no replayed Save", main(() -> saving(recreated)));
            BoundedActivityAction.onActivity(successor, activity -> {
                assertFalse(activity.findViewById(R.id.sharing_save).isEnabled());
                assertFalse(activity.findViewById(R.id.sharing_restore).isEnabled());
                ((CompoundButton) activity.findViewById(R.id.sharing_custom)).setChecked(true);
                final EditText mailbox = activity.findViewById(R.id.sharing_mailbox);
                assertTrue("Unsaved successor editing allowed", mailbox.isEnabled());
                mailbox.setText("wss://newer.example/v1");
                ((EditText) activity.findViewById(R.id.sharing_host)).setText("newer-file.example");
                ((EditText) activity.findViewById(R.id.sharing_port)).setText("5002");
                // Invoke the actual listeners too: a disabled UI is not the only overlap fence.
                assertTrue(activity.findViewById(R.id.sharing_save).performClick());
                assertTrue(activity.findViewById(R.id.sharing_restore).performClick());
                assertEquals("Busy Restore must not replace the edited draft", "wss://newer.example/v1", mailbox.getText().toString());
                assertEquals(activity.getString(R.string.sharing_save_pending), SharingServersDeviceTest.statusText(activity));
            });
            assertArrayEquals("No B or Restore admitted while A is held", before, Files.readAllBytes(authority.toPath()));
            await(() -> main(old.get()::isDestroyed), "Actual old Activity destruction before release");
            assertTrue(executor.isShutdown()); assertFalse("Holder prevents premature completion", completed.isDone());
            assertEquals("No atomic install before release", 0, moves.get());
            release.countDown(); holder.get(5, TimeUnit.SECONDS); completed.get(5, TimeUnit.SECONDS);
            assertTrue("Destroyed Activity's actual worker retires", executor.awaitTermination(5, TimeUnit.SECONDS));
            main(() -> null); // Save posted its callback before the executor completion barrier.
            final var stored = SharedPreferencesUtils.getSharingServerConfig(context);
            assertEquals(SharingServerConfig.Mode.CUSTOM, stored.mode());
            assertEquals("wss://queued.example:8443/session", stored.mailboxUrl());
            assertEquals("files.example:5001", stored.fileRelay().authority());
            assertFalse(SharingServerStore.pending(authority).exists());
            executor(recreated).submit(() -> { }).get(5, TimeUnit.SECONDS); main(() -> null);
            assertFalse(main(() -> saving(recreated)));
            await(() -> read(successor, activity -> activity.findViewById(R.id.sharing_restore).isEnabled()), "Actual A retirement re-enables successor controls");
            assertEquals("A completion must preserve unsaved B", "wss://newer.example/v1",
                    read(successor, activity -> ((EditText) activity.findViewById(R.id.sharing_mailbox)).getText().toString()));
            await(() -> moves.get() > 0, "Actual atomic target move observed");
            assertEquals("One explicit Save, no replay across settled queues", 1, moves.get());
            assertEquals("Destroyed widget received no Save completion", 0, destroyedChanges.get());
            assertTrue("Destroyed callback did not clear pending UI state", main(() -> saving(old.get())));
            assertEquals(old.get().getString(R.string.sharing_saving), main(() -> oldStatus.get().getText().toString()));
            BoundedActivityAction.onActivity(successor, activity -> { assertTrue(activity.findViewById(R.id.sharing_save).performClick()); });
            executor(recreated).submit(() -> { }).get(5, TimeUnit.SECONDS);
            await(() -> read(successor, activity -> SharingServersDeviceTest.statusText(activity))
                    .equals(SharingServersDeviceTest.displayedSavedText(recreated)), "B actually completes only after A retires");
            final var newest = SharedPreferencesUtils.getSharingServerConfig(context);
            assertEquals("wss://newer.example:443/v1", newest.mailboxUrl());
            assertEquals("newer-file.example:5002", newest.fileRelay().authority());
            await(() -> moves.get() == 2, "Exactly A then B atomic installs");
            assertEquals(2, moves.get());
            assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context));
        } finally {
            release.countDown(); // Always release before lifecycle/file cleanup, even after a failing assertion.
            if (reopened != null) { BoundedActivityAction.finishBeforeClose(reopened).close(); reopened.close(); }
            if (scenario != null) {
                if (scenario.getState() != androidx.lifecycle.Lifecycle.State.DESTROYED) BoundedActivityAction.finishBeforeClose(scenario).close();
                scenario.close();
            }
            if (executor != null) assertTrue("No held writer during fixture restoration", executor.awaitTermination(5, TimeUnit.SECONDS));
            if (recreatedExecutor != null) assertTrue("No recreated worker during fixture restoration", recreatedExecutor.awaitTermination(5, TimeUnit.SECONDS));
            observer.stopWatching();
            if (previous == null) Files.deleteIfExists(authority.toPath()); else Files.write(authority.toPath(), previous);
            Files.deleteIfExists(SharingServerStore.pending(authority).toPath());
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
        }
    }
    private ActivityScenario<Activity> profiledLaunch() throws Exception {
        final var intent = SharingServersDeviceTest.profileIntent(context);
        final ActivityScenario<Activity> scenario = ActivityScenario.launch(intent);
        try {
            SharingServersDeviceTest.requestProfileOrientation(scenario, intent, intent.getStringExtra("purl.test.sharing.profile.receipt"));
            return scenario;
        } catch (Exception | AssertionError failure) { BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); throw failure; }
    }
    private static ExecutorService executor(SharingServersActivity activity) {
        return (ExecutorService) field(activity, "files");
    }
    private static boolean saving(SharingServersActivity activity) { return (Boolean) field(activity, "saving"); }
    private static Object field(SharingServersActivity activity, String name) {
        try { final Field field = SharingServersActivity.class.getDeclaredField(name); field.setAccessible(true); return field.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T> T read(ActivityScenario<Activity> scenario, Function<Activity,T> value) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> result.set(value.apply(activity))); return result.get();
    }
    private static <T> T main(Supplier<T> action) {
        final var task = new FutureTask<T>(action::get); final var handler = new Handler(Looper.getMainLooper());
        assertTrue(handler.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (Exception failure) { throw new AssertionError(failure); }
        finally { task.cancel(false); handler.removeCallbacks(task); }
    }
    private static void await(BooleanSupplier condition, String label) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(25); }
        fail(label);
    }
}
