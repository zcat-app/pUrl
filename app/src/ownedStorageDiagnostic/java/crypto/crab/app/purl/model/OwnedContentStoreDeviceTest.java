package crypto.crab.app.purl.model;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Build;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Opt-in, synthetic noBackup fixtures only. The runner must own the new test-package data. */
@RunWith(AndroidJUnit4.class)
public class OwnedContentStoreDeviceTest {
    @Test public void durableCommitHeldDescriptorAndCompleteGroupDeletion() throws Exception {
        cell(); final var fixture = fixture();
        final var store = AndroidOwnedContentFiles.open(fixture);
        final var op = store.operation();
        final var a = store.reserve(op, Kind.RAW_PAGE, 8192);
        final var writer = store.writer(a);
        try {
            writer.write(new byte[]{1,2,3,4}, 0, 4);
            assertEquals(1, payloadDescriptors(fixture));
            assertEquals(OwnedContentJournal.CAPACITY + 8192, store.status().pendingBytes);
        } finally { writer.close(); }
        assertEquals(0, payloadDescriptors(fixture));
        final var b = store.reserve(op, Kind.METADATA, 32);
        try (final var index = store.writer(b)) { index.write(new byte[]{5,6}, 0, 2); }
        final var retention = store.accountRetainedGroup(a, b);
        assertSame(retention, store.accountRetainedGroup(b, a));
        assertEquals(1, store.status().keptItems); assertEquals(6, store.status().keptBytes);
        final var current = current(fixture);
        assertEquals(Process.myPid(), current.kernel.pid); assertTrue(current.kernel.startTicks > 0);
        assertEquals(2, current.state.entries.stream().filter(e -> e.group != 0).count());
        assertFalse(new File(namespace(fixture), "next").exists());
        store.discard(a); assertEquals(2, store.status().tombstones); assertEquals(6, store.status().keptBytes);
        store.cleanup(a);
        assertEquals(0, payloadDescriptors(fixture)); assertEquals(0, store.status().keptItems);
        assertEquals(OwnedContentJournal.CAPACITY, store.status().pendingBytes);
        assertEquals(1, current(fixture).state.entries.size());
        store.ownerLost(); // No later actor may acquire byte authority in this fixture.
        Log.i("PurlOwnedStorage", "ownedStoreCommit=true; heldPayloadDescriptor=true; closedPayloadDescriptor=true; groupedAccounting=true; chargedDelete=true; restartProof=false; publication=false");
        // Process-lifetime metadata mutex remains owned. Root must retire the exact instrumentation/app
        // process before removing its proven-new package data; do not unlink this live mutex as cleanup.
    }
    @Test public void ownerLossFencesHeldWriterAndRefusesReplacement() throws Exception {
        cell(); final var fixture = fixture(); final var store = AndroidOwnedContentFiles.open(fixture);
        final var op = store.operation(); final var a = store.reserve(op, Kind.TRANSFER_COPY, 8192);
        final var writer = store.writer(a);
        try {
            writer.write(new byte[]{9,8,7}, 0, 3); assertEquals(1, payloadDescriptors(fixture));
            store.ownerLost();
            assertEquals(Reason.RECOVERY_BLOCKED, assertThrows(Refused.class, () -> writer.write(new byte[]{1}, 0, 1)).reason);
            assertEquals(Reason.RECOVERY_BLOCKED, assertThrows(Refused.class, () -> store.cleanup(a)).reason);
            assertEquals(1, current(fixture).state.actors.size());
            assertEquals(OwnedContentJournal.CAPACITY + 8192, store.status().pendingBytes);
            assertThrows(IOException.class, () -> AndroidOwnedContentFiles.open(fixture));
        } finally { writer.close(); }
        assertEquals(0, payloadDescriptors(fixture)); assertEquals(0, store.status().scopes);
        assertEquals(OwnedContentJournal.CAPACITY + 8192, store.status().pendingBytes);
        final var restored = OwnedContentLedger.restoreBlocked(current(fixture).state);
        assertTrue(restored.status().recoveryBlocked);
        assertEquals(store.status().pendingBytes, restored.status().pendingBytes);
        assertEquals(Reason.RECOVERY_BLOCKED, assertThrows(Refused.class, store::operation).reason);
        Log.i("PurlOwnedStorage", "ownedStoreOwnerLossFenced=true; exactHeldDescriptorRetired=true; replacementRefused=true; chargeRetained=true; actualProcessDeathTest=false; publication=false");
    }
    private static void cell() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        final String expected = args.getString("purlOwnedStoreSdk");
        assertTrue("Explicit selected API26/36 cell required", "26".equals(expected) || "36".equals(expected));
        assertEquals(Integer.parseInt(expected), Build.VERSION.SDK_INT);
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]);
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
    }
    private static Context fixture() throws IOException {
        final var application = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        final var parent = application.getNoBackupFilesDir().getCanonicalFile();
        final var own = Files.createTempDirectory(parent.toPath(), "owned-store-fixture-").toFile();
        return new ContextWrapper(application) {
            @Override public Context getApplicationContext() { return this; }
            @Override public File getNoBackupFilesDir() { return own; }
        };
    }
    private static File namespace(Context fixture) { return new File(fixture.getNoBackupFilesDir(), "owned-content-v1"); }
    private static OwnedContentJournal.Generation current(Context fixture) throws IOException {
        return OwnedContentJournal.decode(Files.readAllBytes(new File(namespace(fixture), "current").toPath()));
    }
    private static int payloadDescriptors(Context fixture) throws Exception {
        final String prefix = namespace(fixture).getCanonicalPath() + "/p-";
        final var entries = new File("/proc/self/fd").list(); assertNotNull(entries);
        assertTrue("Bounded diagnostic FD inventory", entries.length < 4096);
        int count = 0;
        for (final var entry : entries) {
            try { if (Os.readlink("/proc/self/fd/" + entry).startsWith(prefix)) count++; }
            catch (android.system.ErrnoException changed) {
                if (changed.errno != OsConstants.ENOENT) throw changed;
            }
        }
        return count;
    }
}
