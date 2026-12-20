package crypto.crab.app.purl.model;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.OwnedTransferFaultObservation;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.utils.SharingServerConfig;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Ordinary storage and transfer services in a disposable emulator. Neither case starts transport. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class OwnedLiveRecoveryDeviceTest {
    private static final String ROLE = ":live_transfer";
    private static final long ONE_MIB = 1024L * 1024;
    private static final long OWNED_CLIENT_BASE_MEMORY = 512L * 1024;
    private static final long STORAGE_LIBRARY_POOL = 512L * 1024;
    private static final long SELECTED_POST_DESCRIPTION_MEMORY = ONE_MIB;
    private static final long ROUTE_MEMORY = 65536;
    private static final long IDLE = OwnedContentJournal.capacity(OwnedContentJournal.ARCHIVE_SERVICE)
            + STORAGE_LIBRARY_POOL + OWNED_CLIENT_BASE_MEMORY;
    private static final long IDLE_WITH_SOURCE = IDLE + OwnedContentService.SOURCE_POOL_RESERVATION;

    /** A previous send in this storage process can leave its one reusable source pool.
     * Identify it from the committed idle journal independently of the status under test. */
    private static long idleCharge(Context context) throws IOException {
        final var current = context.getNoBackupFilesDir().toPath().resolve("owned-content-v1/current");
        final var journal = OwnedContentJournal.decode(java.nio.file.Files.readAllBytes(current));
        assertEquals(OwnedContentJournal.ARCHIVE_SERVICE, journal.version);
        assertNull("No worker in idle journal", journal.state.worker);
        boolean pooled = false;
        for (var entry : journal.state.entries) {
            if (entry.kind != OwnedContentLedger.Kind.TRANSFER_COPY.ordinal()) continue;
            assertFalse("At most one idle source pool", pooled);
            assertEquals(OwnedContentService.SOURCE_POOL_RESERVATION, entry.charged);
            pooled = true;
        }
        return pooled ? IDLE_WITH_SOURCE : IDLE;
    }


    @Test public void exactOverLimitRefusalLeavesOriginalClientReadyForNewReservation() throws Exception {
        final var context = disposableContext();
        try (final var client = new OwnedLibraryClient(context)) {
            assertTrue("Empty fixture catalog", client.list().isEmpty());
            assertEquals("No previous transfer worker", 0, transferPid(context));
            final long idle = idleCharge(context);
            assertEquals(idle, client.refresh().pending());
            final long source = client.begin(OwnedLibraryClient.Kind.OPAQUE, ONE_MIB + 1);
            try {
                final byte[] frame = new byte[32768];
                for (long offset = 0; offset < ONE_MIB; offset += frame.length) {
                    client.write(source, frame, 0, frame.length);
                }
                client.write(source, frame, 0, 1);
                final var exact = client.finish(source);
                assertEquals(ONE_MIB + 1, exact.length());
                final var baseline = client.refresh();
                assertEquals("Only the sealed source was added", idle + exact.length(), baseline.pending());
                final var servers = SharingServerConfig.official();

                final var sequence = OwnedLibraryClient.class.getDeclaredField("sequence");
                sequence.setAccessible(true);
                final long before = sequence.getLong(client);
                final var local = assertThrows(IOException.class, () ->
                        client.reserveLive(null, exact, "shared-file.bin", false, false, servers, ONE_MIB));
                assertEquals(IOException.class, local.getClass());
                assertEquals("Rejected before IPC", before, sequence.getLong(client));
                assertEquals(0, transferPid(context));
                assertEquals(baseline, client.refresh());

                final long next = sequence.getLong(client) + 1;
                final var rejected = assertThrows(OwnedLibraryClient.Refused.class,
                        () -> submitOverLimitSource(client, exact, servers));
                assertEquals("Storage answered the original request", next, sequence.getLong(client));
                assertEquals("Original storage payload limit", 2L + OwnedContentLedger.Reason.LIMIT.ordinal(), rejected.code);
                assertEquals("No original transfer worker was admitted", 0, transferPid(context));
                assertEquals("No extra reservation or tombstone remains", baseline, client.refresh());
                assertTrue("Library still lists on the same client", client.list().isEmpty());

                final var retry = client.reserveLive(null, exact, "shared-file.bin", false, false, servers, 2 * ONE_MIB);
                final int pid = registeredWorker(context, client, retry);
                final var terminal = client.liveControl(5, "");
                assertTerminalFailure(terminal);
                client.finishLive();
                awaitProcessAbsence(pid);
                assertEquals("Exactly one process-owned source pool", IDLE_WITH_SOURCE, idleCharge(context));
                assertEquals("Only idle resources and the sealed file remain charged",
                        IDLE_WITH_SOURCE + exact.length(), client.refresh().pending());
            } finally {
                client.discard(source);
            }
            assertEquals("Discard released the entire sealed file", IDLE_WITH_SOURCE, client.refresh().pending());
        }
    }

    /** Exercise the independent service guard with the real client's token, sequence and
     * response decoder. The request names the exact sealed file and a smaller file limit. */
    private static void submitOverLimitSource(OwnedLibraryClient client, OwnedLibraryClient.Item item,
                                              SharingServerConfig servers) throws Throwable {
        final var body = Class.forName(OwnedLibraryClient.class.getName() + "$Body");
        final var rpc = OwnedLibraryClient.class.getDeclaredMethod("rpc", body);
        rpc.setAccessible(true);
        final var request = java.lang.reflect.Proxy.newProxyInstance(body.getClassLoader(), new Class<?>[]{body},
                (proxy, method, args) -> {
                    assertEquals("write", method.getName());
                    final var out = (java.io.DataOutputStream) args[0];
                    out.writeInt(OwnedContentService.LIVE_RESERVE);
                    out.writeByte(2); // Generic file send
                    out.writeBoolean(false);
                    out.writeLong(ONE_MIB);
                    out.writeUTF(servers.mailboxUrl());
                    out.writeUTF(servers.fileRelay().host());
                    out.writeUTF(Integer.toString(servers.fileRelay().port()));
                    out.writeLong(item.id());
                    out.writeLong(item.length());
                    out.write(item.digest());
                    out.writeUTF("shared-file.bin");
                    return null;
                });
        try { rpc.invoke(client, request); }
        catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
    }

    @Test public void registeredWorkerExitAllowsFreshClientAfterOriginalRetirement() throws Exception {
        final var context = disposableContext();
        final int mainPid = Process.myPid();
        final long storagePid;
        final OwnedLibraryClient.Item kept;

        try (final var client = new OwnedLibraryClient(context)) {
            assertTrue("Empty fixture catalog", client.list().isEmpty());
            assertEquals("No previous transfer worker", 0, transferPid(context));
            final var wire = SelectedPostCodec.create("", "", "", List.of(SelectedPostCodec.text("Synthetic post"))).getWireBytes();
            try {
                kept = client.store(OwnedLibraryClient.Kind.SELECTED_POST, wire);
            } finally {
                Arrays.fill(wire, (byte) 0);
            }
            final var firstReview = client.review(kept, 1);
            assertEquals(kept.id(), client.keep(firstReview));
            client.invalidate(firstReview);
            final var idle = client.refresh();
            assertEquals("Idle client and process-owned pools", idleCharge(context), idle.pending());
            assertEquals("Only the exact kept item is charged as kept", kept.length(), idle.kept());

            final var review = client.review(kept, 2);
            final var baseline = client.refresh();
            assertEquals("The second review charges its own Selected-post description",
                    idle.pending() + SELECTED_POST_DESCRIPTION_MEMORY, baseline.pending());
            assertEquals(0, baseline.tombstones());
            final var reservation = client.reserveLive(review, false, SharingServerConfig.official());
            final int pid = registeredWorker(context, client, reservation);
            storagePid = client.storagePid();
            final long reviewedPendingWithSourcePool = IDLE_WITH_SOURCE + SELECTED_POST_DESCRIPTION_MEMORY;
            final long pendingWithTransfer = reviewedPendingWithSourcePool + ROUTE_MEMORY
                    + LiveFilePolicy.WORKING_BYTES + 2 * kept.length();

            final var awaitingBind = client.liveControl(4, "");
            assertFalse("No PREPARE was dispatched", awaitingBind.prepared());
            assertFalse("Original worker is live", awaitingBind.retired());
            assertTrue("No code before Start", awaitingBind.code().isEmpty());
            assertEquals(0, awaitingBind.received());
            assertEquals("The original charge is retained while its worker is alive",
                    pendingWithTransfer, client.status().pending());

            // Same UID and exact role on an opted-in guest. Recheck the same process immediately before the fault.
            final long birth = OwnedTransferFaultObservation.observe(context, pid, reservation.job().boot);
            assertTrue("Positive original process birth", birth > 0);
            assertEquals("The only transfer worker is the registered one", pid, transferPid(context));
            assertEquals(birth, OwnedTransferFaultObservation.observe(context, pid, reservation.job().boot));
            Os.kill(pid, OsConstants.SIGKILL);
            awaitProcessAbsence(pid);
            android.util.Log.i("PurlRecovery071", "registered worker absent before preparation");
            client.cancelLive();
            final OwnedLibraryClient.LiveFacts terminal = cancellationReceipt(client, pendingWithTransfer);
            if (terminal != null) {
                assertTerminalFailure(terminal);
                assertTrue("The storage cancellation fences the transfer", terminal.fenced());
                assertFalse("Process retirement does not return a native retirement receipt", terminal.retired());
                assertEquals("The dead worker supplied no native outcome", 0, terminal.outcome());
                client.finishLive();
                assertEquals("The original review remains charged after transfer cleanup",
                        reviewedPendingWithSourcePool, client.refresh().pending());
            }
        }

        try (final var next = reopen(context)) {
            assertEquals("The main process was not reset", mainPid, Process.myPid());
            assertEquals("The storage process was not reset", storagePid, next.storagePid());
            final var status = next.refresh();
            assertFalse("Retired original transfer does not block Library", status.recoveryBlocked());
            assertEquals("Only the idle binding and storage source pool remain charged", IDLE_WITH_SOURCE, status.pending());
            assertEquals("The exact kept bytes remain charged as kept", kept.length(), status.kept());
            assertEquals("No transfer cleanup is outstanding", 0, status.tombstones());
            final var listed = next.list();
            assertEquals(1, listed.size());
            final var exact = listed.get(0);
            assertEquals(kept.id(), exact.id());
            assertEquals(kept.length(), exact.length());
            assertArrayEquals(kept.digest(), exact.digest());
            try (final var memory = next.reserveMemory(128L * 1024)) {
                final byte[] reopened = next.read(exact, memory);
                try {
                    assertArrayEquals(kept.digest(), MessageDigest.getInstance("SHA-256").digest(reopened));
                } finally {
                    Arrays.fill(reopened, (byte) 0);
                }
            }
            next.delete(exact);
            assertTrue(next.list().isEmpty());
        }
    }

    private static Context disposableContext() throws Exception {
        final var arguments = InstrumentationRegistry.getArguments();
        assertEquals("true", arguments.getString("purlLiveRecoveryProbe"));
        assertEquals(Integer.toString(Build.VERSION.SDK_INT), arguments.getString("purlLiveRecoveryExpectedSdk"));
        assertTrue(Build.VERSION.SDK_INT == 30 || Build.VERSION.SDK_INT == 36);
        assertEquals("ranchu", Build.HARDWARE);
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertTrue(Process.is64Bit());
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private static int registeredWorker(Context context, OwnedLibraryClient client,
            OwnedLibraryClient.LiveReservation reservation) throws Exception {
        assertTrue("Storage returned the current original registration", reservation.current());
        assertFalse("Original Send job", reservation.job().incoming);
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        int pid;
        do {
            pid = transferPid(context);
            if (pid != 0) break;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Exactly one registered transfer role is visible", pid > 0);
        assertTrue("Only a distinct worker may receive the injected fault", pid != Process.myPid() && pid != client.storagePid());
        return pid;
    }

    private static int transferPid(Context context) {
        final var processes = context.getSystemService(ActivityManager.class).getRunningAppProcesses();
        assertNotNull("Framework process observation unavailable", processes);
        int pid = 0;
        for (final var process : processes) {
            if (!(context.getPackageName() + ROLE).equals(process.processName)) continue;
            assertEquals(Process.myUid(), process.uid);
            assertEquals("More than one transfer role", 0, pid);
            pid = process.pid;
        }
        return pid;
    }

    private static void awaitProcessAbsence(int pid) throws Exception {
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            try {
                Os.kill(pid, 0);
            } catch (ErrnoException absent) {
                if (absent.errno == OsConstants.ESRCH) return;
                throw absent;
            }
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("The original transfer PID did not retire");
    }

    private static OwnedLibraryClient.LiveFacts cancellationReceipt(OwnedLibraryClient client, long pendingWithTransfer) {
        try {
            return client.liveControl(5, "");
        } catch (IOException refusal) {
            // An unanswered cancellation must not have released the original reservation.
            assertEquals(pendingWithTransfer, client.status().pending());
            android.util.Log.i("PurlRecovery071", "original live control refused after worker exit");
            return null;
        }
    }

    private static void assertTerminalFailure(OwnedLibraryClient.LiveFacts terminal) {
        assertEquals("Original terminal receipt without successful payload", -1, terminal.received());
        assertNotEquals("No transport ACK", 1, terminal.outcome());
        assertTrue("No code before Start", terminal.code().isEmpty());
    }

    private static OwnedLibraryClient reopen(Context context) throws IOException {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            try {
                return new OwnedLibraryClient(context);
            } catch (IOException refusal) {
                // Allow Service.onDestroy to finish detaching the previous binding.
                SystemClock.sleep(100);
            }
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new IOException("Library could not reopen after exact worker retirement and original client closure");
    }
}
