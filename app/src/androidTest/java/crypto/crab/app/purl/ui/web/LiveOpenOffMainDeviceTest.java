package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Deterministic offline checks that PrivateLibrarySession.openLive() reads settings off-main. */
@RunWith(AndroidJUnit4.class)
public final class LiveOpenOffMainDeviceTest {
    private Context context;
    private boolean oldTor;
    private File limitFile;
    private boolean hadLimitFile;
    private int oldLimitMiB;
    private File serversFile;
    private boolean hadServersFile;
    private SharingServerConfig oldServers;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        awaitOwnerRetired();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        limitFile = new File(context.getFilesDir(), "live-file-limit-v1");
        hadLimitFile = limitFile.exists();
        oldLimitMiB = hadLimitFile ? LiveFileSettings.read(context) : LiveFilePolicy.RECOMMENDED_MIB;
        serversFile = new File(context.getFilesDir(), "sharing-servers-v1");
        hadServersFile = serversFile.exists();
        oldServers = hadServersFile ? SharedPreferencesUtils.getSharingServerConfig(context) : null;
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
    }

    @After public void tearDown() throws Exception {
        try {
            awaitOwnerRetired();
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            if (hadLimitFile) LiveFileSettings.save(context, oldLimitMiB);
            else Files.deleteIfExists(limitFile.toPath());
            if (hadServersFile && oldServers != null) {
                SharedPreferencesUtils.setSharingServerConfig(context, oldServers);
            } else {
                synchronized (sharingServersLock()) {
                    Files.deleteIfExists(serversFile.toPath());
                }
            }
        }
    }

    private interface Check { boolean get() throws Exception; }

    private static void await(Check check, long timeoutMs, String label) throws Exception {
        final long end = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < end) {
            if (check.get()) return;
            SystemClock.sleep(25);
        }
        fail(label);
    }

    private static void awaitOwnerRetired() throws Exception {
        final Field active = PrivateLibrarySession.class.getDeclaredField("active");
        active.setAccessible(true);
        await(() -> {
            synchronized (PrivateLibrarySession.class) {
                return active.get(null) == null;
            }
        }, 30_000L, "Library owner retired");
    }

    private static Object sharingServersLock() throws Exception {
        final Field lock = SharedPreferencesUtils.class.getDeclaredField("SHARING_SERVERS_LOCK");
        lock.setAccessible(true);
        return lock.get(null);
    }

    private static PrivateLibrarySession session(PrivateLibraryActivity activity) {
        try {
            final Field f = PrivateLibraryActivity.class.getDeclaredField("session");
            f.setAccessible(true);
            return (PrivateLibrarySession) f.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static <T> T read(ActivityScenario<PrivateLibraryActivity> screen,
                              Function<PrivateLibrarySession, T> query) {
        final var result = new AtomicReference<T>();
        BoundedActivityAction.onActivity(screen, a -> result.set(query.apply(session(a))), 2000);
        return result.get();
    }

    private static Thread ownerThread(PrivateLibrarySession owner) throws Exception {
        final Field f = PrivateLibrarySession.class.getDeclaredField("ownerThread");
        f.setAccessible(true);
        return (Thread) f.get(owner);
    }

    private static ExecutorService executor(PrivateLibrarySession owner, String name) throws Exception {
        final Field f = PrivateLibrarySession.class.getDeclaredField(name);
        f.setAccessible(true);
        return (ExecutorService) f.get(owner);
    }

    private static final class HeldLock implements AutoCloseable {
        private final CountDownLatch release = new CountDownLatch(1);
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private final Thread thread;

        HeldLock(Object lock, String name) throws Exception {
            final var held = new CountDownLatch(1);
            thread = new Thread(() -> {
                try {
                    synchronized (lock) {
                        held.countDown();
                        assertTrue(release.await(30, TimeUnit.SECONDS));
                    }
                } catch (Throwable problem) {
                    failure.set(problem);
                }
            }, name);
            thread.setDaemon(true);
            thread.start();
            assertTrue("Test lock thread acquired settings lock", held.await(5, TimeUnit.SECONDS));
        }

        @Override public void close() throws Exception {
            release.countDown();
            thread.join(5000);
            assertFalse("Test lock thread exited", thread.isAlive());
            if (failure.get() != null) throw new AssertionError(failure.get());
        }
    }

    @Test public void openLiveReceiveAndSendStayResponsiveUnderSettingsLockAndDropLateResultAfterBack() throws Exception {
        final var custom = SharingServerConfig.custom("wss://mail.example/v1", "relay.example", "4001");
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, custom));
        LiveFileSettings.save(context, 42);
        final boolean[] torStartedBeforeBox = new boolean[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                torStartedBeforeBox[0] = TorController.get(context).hasStarted());
        final boolean torStartedBefore = torStartedBeforeBox[0];

        try (var screen = ActivityScenario.launch(PrivateLibraryActivity.class);
             var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                    30_000L, "Library ready");
            final var owner = read(screen, s -> s);
            final Thread workerThread = ownerThread(owner);
            assertNotNull(workerThread);

            // 1. Receive openLive(true) under SHARING_SERVERS_LOCK: main stays responsive, double-open ignored, Back drops late result.
            try (var ignored = new HeldLock(sharingServersLock(), "held-sharing-lock-receive")) {
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = session(a);
                    assertSame(owner, s);
                    s.openLive(true);
                    assertTrue(s.busy);
                    assertEquals(PrivateLibrarySession.State.WORKING, s.state);
                    assertNull(s.liveServers);
                }, 2000);

                await(() -> workerThread.getState() == Thread.State.BLOCKED, 5000,
                        "Worker blocked on SHARING_SERVERS_LOCK for Receive");

                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = session(a);
                    final long gen = s.actionGeneration();
                    s.openLive(true);
                    s.openLive(false);
                    assertEquals("Double open ignored while loading", gen, s.actionGeneration());
                    assertTrue(s.busy);
                    assertEquals(PrivateLibrarySession.State.WORKING, s.state);
                    a.getOnBackPressedDispatcher().onBackPressed();
                    assertTrue(s.cancelling());
                    assertEquals(PrivateLibrarySession.State.CLOSING, s.state);
                }, 2000);
            }

            await(() -> read(screen, s -> !s.busy), 10_000L, "Cancelled Receive open settled");
            executor(owner, "worker").submit(() -> {}).get(5, TimeUnit.SECONDS);
            BoundedActivityAction.onActivity(screen, a -> {
                final var s = session(a);
                assertSame(owner, s);
                assertEquals(PrivateLibrarySession.State.LIBRARY, s.state);
                assertEquals(PrivateLibrarySession.Notice.CANCELLED, s.notice);
                assertNull("Late server result dropped after Back", s.liveServers);
                assertFalse(s.liveRunning || s.liveDone || s.liveConsent);
                assertTrue(s.liveCode.isEmpty());
                assertEquals(torStartedBefore, TorController.get(a).hasStarted());
            }, 2000);

            // 2. Send openLive(false) from OPAQUE under SHARING_SERVERS_LOCK: rotation preserves owner, Back drops late result & keeps file.
            BoundedActivityAction.onActivity(screen, a ->
                    session(a).importFile(ArchiveTransferProvider.uri("generic-empty")), 2000);
            await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIVE),
                    30_000L, "Imported file opened Send setup");
            BoundedActivityAction.onActivity(screen, a -> session(a).leaveLive(), 2000);
            await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.OPAQUE),
                    10_000L, "Returned to OPAQUE file review");
            final OwnedLibraryClient.Item sealed = read(screen, s -> s.item);
            assertNotNull(sealed);
            assertTrue(read(screen, PrivateLibrarySession::localFile));

            try (var ignored = new HeldLock(sharingServersLock(), "held-sharing-lock-send")) {
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = session(a);
                    assertSame(owner, s);
                    s.openLive(false);
                    assertTrue(s.busy);
                    assertEquals(PrivateLibrarySession.State.WORKING, s.state);
                    assertNull(s.liveServers);
                }, 2000);

                await(() -> workerThread.getState() == Thread.State.BLOCKED, 5000,
                        "Worker blocked on SHARING_SERVERS_LOCK for Send");

                screen.recreate();
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = session(a);
                    assertSame("Rotation retains exact owner while openLive loads", owner, s);
                    final long gen = s.actionGeneration();
                    s.openLive(false);
                    assertEquals("Double Send open ignored while loading", gen, s.actionGeneration());
                    assertTrue(s.busy);
                    assertEquals(PrivateLibrarySession.State.WORKING, s.state);
                    a.getOnBackPressedDispatcher().onBackPressed();
                    assertTrue(s.cancelling());
                    assertEquals(PrivateLibrarySession.State.CLOSING, s.state);
                }, 2000);
            }

            await(() -> read(screen, s -> !s.busy), 10_000L, "Cancelled Send open settled");
            executor(owner, "worker").submit(() -> {}).get(5, TimeUnit.SECONDS);
            BoundedActivityAction.onActivity(screen, a -> {
                final var s = session(a);
                assertSame(owner, s);
                assertEquals(PrivateLibrarySession.State.OPAQUE, s.state);
                assertEquals(PrivateLibrarySession.Notice.CANCELLED, s.notice);
                assertSame("Pending file preserved after Back", sealed, s.item);
                assertNull("Late Send server result dropped after Back", s.liveServers);
                assertFalse(s.liveRunning || s.liveDone || s.liveConsent);
                assertTrue(s.liveCode.isEmpty());
            }, 2000);

            BoundedActivityAction.onActivity(screen, a -> session(a).delete(), 2000);
            await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                    15_000L, "Deleted pending file");

            // 3. openLive does not block on a slow limitIo refresh and reads exact servers + Tor + File limit without connecting.
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, true));
            final var refreshEntered = new CountDownLatch(1);
            final var refreshRelease = new CountDownLatch(1);
            final var heldRefresh = executor(owner, "limitIo").submit(() -> {
                refreshEntered.countDown();
                assertTrue(refreshRelease.await(30, TimeUnit.SECONDS));
                return null;
            });
            try {
                assertTrue(refreshEntered.await(5, TimeUnit.SECONDS));
                BoundedActivityAction.onActivity(screen, a -> session(a).openLive(true), 2000);
                await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIVE),
                        10_000L, "openLive completed without blocking on limitIo refresh");
                BoundedActivityAction.onActivity(screen, a -> {
                    final var s = session(a);
                    assertSame(owner, s);
                    assertTrue(s.liveReceive);
                    assertTrue(s.liveTor);
                    assertEquals(42, s.liveLimitMiB);
                    assertTrue(s.liveLimitAvailable);
                    assertNotNull(s.liveServers);
                    assertTrue(LiveSetupRoute.sameServers(custom, s.liveServers));
                    assertFalse(s.liveRunning || s.liveDone || s.liveConsent);
                    assertTrue(s.liveCode.isEmpty());
                    assertEquals(torStartedBefore, TorController.get(a).hasStarted());
                }, 2000);
            } finally {
                refreshRelease.countDown();
                heldRefresh.get(5, TimeUnit.SECONDS);
            }

            BoundedActivityAction.onActivity(screen, a -> session(a).leaveLive(), 2000);
            await(() -> read(screen, s -> !s.busy && s.state == PrivateLibrarySession.State.LIBRARY),
                    10_000L, "Returned to Library");

            // 4. Unreadable sharing-servers-v1 reports Notice.STORAGE with no stale or default fallback.
            synchronized (sharingServersLock()) {
                Files.writeString(serversFile.toPath(), "corrupt\n", StandardCharsets.UTF_8);
            }
            BoundedActivityAction.onActivity(screen, a -> session(a).openLive(true), 2000);
            await(() -> read(screen, s -> !s.busy), 10_000L, "Corrupt server read settled");
            BoundedActivityAction.onActivity(screen, a -> {
                final var s = session(a);
                assertSame(owner, s);
                assertEquals(PrivateLibrarySession.State.LIBRARY, s.state);
                assertEquals(PrivateLibrarySession.Notice.STORAGE, s.notice);
                assertNull("No stale or default server fallback on storage failure", s.liveServers);
                assertFalse(s.liveRunning || s.liveDone);
                assertTrue(s.liveCode.isEmpty());
            }, 2000);
        }
    }
}
