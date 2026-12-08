package crypto.crab.app.purl.model;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Base64;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Opt-in two-invocation experiment. Arm intentionally dies; only observe may naturally pass. */
@RunWith(AndroidJUnit4.class)
public class OwnedContentRestartDeviceTest {
    private static final String TARGET = "crypto.crab.app.purl", TAG = "PurlOwnedRestart";
    private static final int BASE64 = Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING;
    private static final long RESERVATION = 8192;
    // Retain the actual writer/store through the self-kill, without a graceful close or finally block.
    private static OwnedContentStore.Writer heldWriter;

    @Test public void armOpenWriterAndDie() throws Exception {
        final var app = cell(); final String nonce = nonce();
        assertNull(InstrumentationRegistry.getArguments().getString("purlRestartArmed"));
        final var fixture = fixture(app, nonce, true);
        final var store = AndroidOwnedContentFiles.open(fixture);
        final var allocation = store.reserve(store.operation(), Kind.RECEIVED_BYTES, RESERVATION);
        heldWriter = store.writer(allocation);
        heldWriter.write(new byte[]{9, 8, 7, 6}, 0, 4);
        final byte[] bytes = bounded(new File(namespace(fixture), "current"), OwnedContentJournal.MAX_BYTES);
        final var generation = OwnedContentJournal.decode(bytes);
        final var entry = payload(generation);
        final var actor = generation.state.actors.get(0);
        assertEquals(allocation.id, entry.id); assertEquals(RESERVATION, entry.charged);
        assertEquals(4, entry.actual); assertEquals(0, entry.pendingMaximum);
        assertEquals(Kind.RECEIVED_BYTES.ordinal(), entry.kind);
        assertEquals(1 | 512, entry.flags); // Claimed/open, still unsealed, not cancelled or lost.
        assertEquals(Role.WRITER.ordinal(), actor.role); assertEquals(entry.id, actor.allocation);
        assertEquals(1, generation.state.flags); assertEquals(1, payloadDescriptors(fixture));
        assertEquals(OwnedContentJournal.CAPACITY + RESERVATION, store.status().pendingBytes);
        assertEquals(1, store.status().scopes); assertFalse(store.status().recoveryBlocked);
        final var identity = identity();
        assertEquals(identity.getString("boot"), generation.kernel.boot.toString());
        assertEquals(identity.getLong("pid"), generation.kernel.pid);
        assertEquals(identity.getLong("ticks"), generation.kernel.startTicks);
        final var file = member(fixture, entry.id); final var stat = Os.lstat(file.getPath());
        regular(stat.st_mode, stat.st_uid, stat.st_nlink);
        assertEquals(entry.device, stat.st_dev); assertEquals(entry.inode, stat.st_ino);
        assertEquals(4, stat.st_size);
        final var receipt = new JSONObject();
        receipt.put("version", 1); receipt.put("nonce", nonce); receipt.put("package", TARGET);
        receipt.put("main", app.getApplicationInfo().processName); receipt.put("uid", Process.myUid());
        receipt.put("identity", identity); receipt.put("journal", Base64.encodeToString(bytes, BASE64));
        receipt.put("journalSha256", hex(OwnedContentJournal.sha256().digest(bytes)));
        receipt.put("payloadSha256", hex(OwnedContentJournal.sha256().digest(bounded(file, 4))));
        receipt.put("payloadBytes", stat.st_size); receipt.put("device", stat.st_dev); receipt.put("inode", stat.st_ino);
        receipt.put("allocation", entry.id); receipt.put("pendingBytes", store.status().pendingBytes);
        receipt.put("keptBytes", 0); receipt.put("keptItems", 0); receipt.put("actors", 1);
        receipt.put("heldPayloadDescriptors", payloadDescriptors(fixture));
        // Signal zero observes this positively identified live process; it does not request death.
        Os.kill(Process.myPid(), 0); receipt.put("liveSignal0", true);
        final byte[] encoded = receipt.toString().getBytes(StandardCharsets.UTF_8);
        assertTrue(encoded.length <= 2048);
        final String arm = Base64.encodeToString(encoded, BASE64);
        Log.i(TAG, "ARMED " + arm);
        final var status = new Bundle(); status.putString("purlOwnedRestartArmed", arm);
        InstrumentationRegistry.getInstrumentation().sendStatus(7, status);
        Process.killProcess(Process.myPid()); // Own current process only. Deliberately no close.
        new CountDownLatch(1).await(); // If killing failed, the host deadline refuses the experiment.
    }

    @Test public void observeDeadOwnerAndBlockedRestore() throws Exception {
        final var app = cell(); final String nonce = nonce();
        final String arm = InstrumentationRegistry.getArguments().getString("purlRestartArmed");
        assertNotNull(arm); assertTrue(arm.matches("[A-Za-z0-9_-]{1,3000}"));
        final byte[] receiptBytes = Base64.decode(arm, BASE64); assertTrue(receiptBytes.length <= 2048);
        final var receipt = new JSONObject(new String(receiptBytes, StandardCharsets.UTF_8));
        assertEquals(1, receipt.getInt("version")); assertEquals(nonce, receipt.getString("nonce"));
        assertEquals(TARGET, receipt.getString("package")); assertEquals(TARGET, receipt.getString("main"));
        assertEquals(Process.myUid(), receipt.getInt("uid")); assertTrue(receipt.getBoolean("liveSignal0"));
        final var old = receipt.getJSONObject("identity"); final var now = identity();
        assertEquals(old.getString("boot"), now.getString("boot"));
        final long oldPid = old.getLong("pid"); assertTrue(oldPid > 0 && oldPid <= Integer.MAX_VALUE);
        assertTrue(old.getLong("ticks") > 0);
        String observation = "present";
        try { Os.kill((int) oldPid, 0); }
        catch (ErrnoException result) { observation = "errno:" + result.errno; }
        Log.i(TAG, "SIGNAL0 " + nonce + " oldPid=" + oldPid + " result=" + observation);
        assertEquals("Actual public ESRCH required; other errors/reuse/timeouts never authorize recovery",
                "errno:" + OsConstants.ESRCH, observation);
        final var fixture = fixture(app, nonce, false);
        final byte[] expected = Base64.decode(receipt.getString("journal"), BASE64);
        assertTrue(expected.length <= OwnedContentJournal.MAX_BYTES);
        final var generation = OwnedContentJournal.decode(expected); final var entry = payload(generation);
        assertEquals(oldPid, generation.kernel.pid); assertEquals(old.getLong("ticks"), generation.kernel.startTicks);
        assertEquals(old.getString("boot"), generation.kernel.boot.toString());
        assertEquals(receipt.getLong("allocation"), entry.id); assertEquals(RESERVATION, entry.charged);
        assertEquals(1, generation.state.actors.size()); assertEquals(1 | 512, entry.flags);
        assertEquals(receipt.getString("journalSha256"), hex(OwnedContentJournal.sha256().digest(expected)));
        unchanged(fixture, receipt, expected);
        assertEquals(0, payloadDescriptors(fixture));
        final var store = AndroidOwnedContentFiles.open(fixture);
        assertTrue(store.status().recoveryBlocked); assertTrue(store.status().ownerLost);
        assertEquals(receipt.getLong("pendingBytes"), store.status().pendingBytes);
        assertEquals(OwnedContentJournal.CAPACITY + RESERVATION, store.status().pendingBytes);
        assertEquals(0, store.status().keptBytes); assertEquals(0, store.status().keptItems);
        assertEquals(2, store.status().allocations); assertEquals(1, store.status().scopes);
        assertEquals(1, store.status().tombstones);
        assertEquals(Reason.RECOVERY_BLOCKED, assertThrows(Refused.class, store::operation).reason);
        final var restored = restoredAllocationForCleanupAssertion(store, generation);
        assertEquals(Reason.RECOVERY_BLOCKED, assertThrows(Refused.class, () -> store.cleanup(restored)).reason);
        assertThrows(IOException.class, () -> AndroidOwnedContentFiles.open(fixture));
        assertEquals(1, store.status().scopes); assertEquals(OwnedContentJournal.CAPACITY + RESERVATION, store.status().pendingBytes);
        assertEquals(0, payloadDescriptors(fixture)); unchanged(fixture, receipt, expected);
        final var observed = new JSONObject(); observed.put("nonce", nonce); observed.put("oldPid", oldPid);
        observed.put("newIdentity", now); observed.put("errno", OsConstants.ESRCH);
        observed.put("pendingBytes", store.status().pendingBytes); observed.put("actors", store.status().scopes);
        observed.put("journalSha256", receipt.getString("journalSha256"));
        observed.put("payloadSha256", receipt.getString("payloadSha256"));
        observed.put("recoveryBlocked", true); observed.put("quotaReleased", false);
        observed.put("delegationProved", false); observed.put("publication", false);
        Log.i(TAG, "OBSERVED " + Base64.encodeToString(observed.toString().getBytes(StandardCharsets.UTF_8), BASE64));
        // Process-lifetime mutex remains live. Host owns package cleanup only after exact retirement.
    }

    /** Test-only reads of our own fields; no writes, platform reflection or production accessor. */
    private static Allocation restoredAllocationForCleanupAssertion(OwnedContentStore store, OwnedContentJournal.Generation expected) throws Exception {
        final var ledgerField = OwnedContentStore.class.getDeclaredField("ledger"); ledgerField.setAccessible(true);
        final var ledger = (OwnedContentLedger) ledgerField.get(store);
        final var state = ledger.durableState();
        assertEquals(expected.state.entries.size(), state.entries.size());
        for (final var original : expected.state.entries) {
            OwnedContentJournal.Entry match = null;
            for (final var entry : state.entries) if (entry.id == original.id) { assertNull(match); match = entry; }
            assertNotNull(match);
            assertArrayEquals(new long[]{original.id, original.operation, original.generation, original.charged, original.actual,
                    original.group, original.device, original.inode}, new long[]{match.id, match.operation, match.generation,
                    match.charged, match.actual, match.group, match.device, match.inode});
            assertEquals(original.kind, match.kind); assertArrayEquals(original.digest, match.digest);
        }
        assertEquals(1, state.actors.size());
        final var oldActor = expected.state.actors.get(0); final var actor = state.actors.get(0);
        assertArrayEquals(new long[]{oldActor.id, oldActor.allocation, oldActor.operation, oldActor.generation, oldActor.thread},
                new long[]{actor.id, actor.allocation, actor.operation, actor.generation, actor.thread});
        assertEquals(oldActor.role, actor.role); assertEquals(oldActor.cancelled, actor.cancelled);
        final long id = payload(expected).id;
        final var allocationsField = OwnedContentLedger.class.getDeclaredField("allocations"); allocationsField.setAccessible(true);
        final var allocations = (Iterable<?>) allocationsField.get(ledger);
        Allocation found = null; int count = 0;
        for (final var value : allocations) {
            count++; final var candidate = (Allocation) value;
            if (candidate.id == id) { assertNull(found); found = candidate; }
        }
        assertEquals(2, count); assertNotNull(found); return found;
    }
    private static void unchanged(Context fixture, JSONObject receipt, byte[] expected) throws Exception {
        assertArrayEquals(expected, bounded(new File(namespace(fixture), "current"), OwnedContentJournal.MAX_BYTES));
        assertFalse(new File(namespace(fixture), "next").exists());
        final var file = member(fixture, receipt.getLong("allocation")); final var stat = Os.lstat(file.getPath());
        regular(stat.st_mode, stat.st_uid, stat.st_nlink);
        assertEquals(receipt.getLong("device"), stat.st_dev); assertEquals(receipt.getLong("inode"), stat.st_ino);
        assertEquals(receipt.getLong("payloadBytes"), stat.st_size);
        assertEquals(receipt.getString("payloadSha256"), hex(OwnedContentJournal.sha256().digest(bounded(file, 4))));
    }
    private static OwnedContentJournal.Entry payload(OwnedContentJournal.Generation generation) {
        assertEquals(2, generation.state.entries.size()); assertEquals(1, generation.state.actors.size());
        OwnedContentJournal.Entry found = null;
        for (final var entry : generation.state.entries) if ((entry.flags & 256) == 0) { assertNull(found); found = entry; }
        assertNotNull(found); return found;
    }
    private static Context cell() throws Exception {
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlOwnedStoreSdk"));
        assertEquals(36, Build.VERSION.SDK_INT); assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        final var app = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        assertEquals(TARGET, app.getPackageName()); assertEquals(TARGET, app.getApplicationInfo().processName);
        assertEquals(Process.myUid(), app.getApplicationInfo().uid);
        final byte[] command = bounded(new File("/proc/self/cmdline"), 1024);
        int end = 0; while (end < command.length && command[end] != 0) end++;
        assertEquals(TARGET, new String(command, 0, end, StandardCharsets.UTF_8)); return app;
    }
    private static String nonce() {
        final String value = InstrumentationRegistry.getArguments().getString("purlRestartNonce");
        assertNotNull(value); assertTrue(value.matches("[a-f0-9]{32}")); return value;
    }
    private static Context fixture(Context app, String nonce, boolean create) throws Exception {
        final var parent = app.getNoBackupFilesDir().getCanonicalFile();
        final var own = new File(parent, "owned-restart-" + nonce);
        if (create) Os.mkdir(own.getPath(), 0700);
        final var stat = Os.lstat(own.getPath()); assertTrue(OsConstants.S_ISDIR(stat.st_mode));
        assertEquals(Process.myUid(), stat.st_uid); assertEquals(own, own.getCanonicalFile());
        return new ContextWrapper(app) {
            @Override public Context getApplicationContext() { return this; }
            @Override public File getNoBackupFilesDir() { return own; }
        };
    }
    private static JSONObject identity() throws Exception {
        final String boot = new String(bounded(new File("/proc/sys/kernel/random/boot_id"), 64), StandardCharsets.US_ASCII).trim();
        assertEquals(UUID.fromString(boot).toString(), boot);
        final String stat = new String(bounded(new File("/proc/self/stat"), 8192), StandardCharsets.US_ASCII).trim();
        final int start = stat.indexOf('('), end = stat.lastIndexOf(") ");
        assertTrue(start >= 2 && end > start); assertEquals(Process.myPid(), Integer.parseInt(stat.substring(0, start).trim()));
        final long ticks = Long.parseLong(stat.substring(end + 2).split(" +")[19]); assertTrue(ticks > 0);
        final var identity = new JSONObject(); identity.put("boot", boot); identity.put("pid", Process.myPid()); identity.put("ticks", ticks); return identity;
    }
    private static File namespace(Context fixture) { return new File(fixture.getNoBackupFilesDir(), "owned-content-v1"); }
    private static File member(Context fixture, long id) { return new File(namespace(fixture), "p-" + String.format(java.util.Locale.ROOT, "%016x", id)); }
    private static void regular(int mode, int uid, long links) { assertTrue(OsConstants.S_ISREG(mode)); assertEquals(Process.myUid(), uid); assertEquals(1, links); }
    private static byte[] bounded(File file, int maximum) throws IOException {
        try (final var in = new FileInputStream(file)) {
            final byte[] bytes = new byte[maximum + 1]; int total = 0;
            while (total < bytes.length) { final int n = in.read(bytes, total, bytes.length - total); if (n < 0) break; if (n == 0) throw new IOException("Uncertain read"); total += n; }
            if (total <= 0 || total > maximum) throw new IOException("Read bound"); return java.util.Arrays.copyOf(bytes, total);
        }
    }
    private static String hex(byte[] bytes) { final var value = new StringBuilder(); for (byte b : bytes) value.append(String.format(java.util.Locale.ROOT, "%02x", b & 255)); return value.toString(); }
    private static int payloadDescriptors(Context fixture) throws Exception {
        final String prefix = namespace(fixture).getCanonicalPath() + "/p-";
        final var entries = new File("/proc/self/fd").list(); assertNotNull(entries); assertTrue(entries.length < 4096);
        int count = 0;
        for (final var entry : entries) {
            try { if (Os.readlink("/proc/self/fd/" + entry).startsWith(prefix)) count++; }
            catch (ErrnoException changed) { if (changed.errno != OsConstants.ENOENT) throw changed; }
        }
        return count;
    }
}
