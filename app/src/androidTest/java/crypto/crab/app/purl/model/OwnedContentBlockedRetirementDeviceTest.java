package crypto.crab.app.purl.model;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Disposable guest only: intentionally leaves :owned_content fenced under blocked recovery.
 * Exercises actual Coordinator.retire under blocked recovery with no production test hooks,
 * proving service survival, exact best-effort closures, retained charges and replacement refusal. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public final class OwnedContentBlockedRetirementDeviceTest {
    private static final long EXTRA_UI_BYTES = 128L * 1024;
    private static final long OPEN_WRITER_CAPACITY = 65536L;
    private static final int DOOMED_BYTES = 4096;
    private static final long DESCRIPTION_BYTES = 1024L * 1024;

    @Test public void blockedRecoveryRetirementSurvivesFencesAndRetainsCharges() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var dir = new File(context.getNoBackupFilesDir(), "owned-content-v1");
        final var currentFile = new File(dir, "current");

        File heldOriginal = null;
        File heldBackup = null;
        final long storagePid;
        final long extraUiId;
        final long postId;
        final long metadataId;
        final long doomedId;
        final long openWriterId;
        final long sequenceBeforeRetire;
        final long pendingBeforeRetire;

        try {
            final var client = new OwnedLibraryClient(context);
            try {
                assertTrue("Storage client must connect cleanly", client.isAlive());
                storagePid = client.storagePid();
                assertTrue("Positive storage PID required", storagePid > 0 && storagePid <= Integer.MAX_VALUE);
                assertEquals("Observed :owned_content PID must match client status",
                        storagePid, ownedContentPid(context));
                assertFalse("Disposable guest must start unblocked", client.refresh().recoveryBlocked());

                // Reserve extra UI memory that OwnedLibraryClient.close() does not explicitly release.
                final var beforeUi = readJournal(currentFile);
                client.reserveMemory(EXTRA_UI_BYTES);
                final var afterUi = readJournal(currentFile);
                extraUiId = singleAddedEntryId(beforeUi, afterUi,
                        OwnedContentLedger.Kind.PIXEL_WORKSPACE.ordinal(), EXTRA_UI_BYTES);
                assertEquals("Extra UI reservation must hold one live UI_SERVICE actor",
                        1, countActors(afterUi, extraUiId, OwnedContentLedger.Role.CALLBACK.ordinal(),
                                OwnedContentJournal.UI_SERVICE));

                // Open a Selected-post review so OwnedLibrary holds an active decision + metadata actor.
                final var postWire = SelectedPostCodec.create("", "", "",
                        List.of(SelectedPostCodec.text("Blocked retirement fixture"))).getWireBytes();
                final OwnedLibraryClient.Item postItem;
                try {
                    postItem = client.store(OwnedLibraryClient.Kind.SELECTED_POST, postWire);
                } finally {
                    Arrays.fill(postWire, (byte) 0);
                }
                postId = postItem.id();
                final var beforeReview = readJournal(currentFile);
                client.review(postItem, 1);
                final var afterReview = readJournal(currentFile);
                metadataId = singleAddedEntryId(beforeReview, afterReview,
                        OwnedContentLedger.Kind.PIXEL_WORKSPACE.ordinal(), DESCRIPTION_BYTES);
                assertEquals("Reviewed post decision must hold one live metadata actor",
                        1, countActors(afterReview, metadataId, OwnedContentLedger.Role.CALLBACK.ordinal(), 0));

                // Store one sealed pending item whose physical removal will fail to block recovery.
                final var doomedPayload = new byte[DOOMED_BYTES];
                Arrays.fill(doomedPayload, (byte) 0x5a);
                final var doomed = client.store(OwnedLibraryClient.Kind.RAW_PAGE, doomedPayload);
                doomedId = doomed.id();

                // Open an unsealed Writer to prove retire still closes exact owned handles under blocked recovery.
                openWriterId = client.begin(OwnedLibraryClient.Kind.RAW_PAGE, OPEN_WRITER_CAPACITY);
                client.write(openWriterId, new byte[]{1, 2, 3, 4}, 0, 4);
                final var beforeFault = readJournal(currentFile);
                assertEquals("Open writer must hold one live WRITER actor before fault",
                        1, countActors(beforeFault, openWriterId, OwnedContentLedger.Role.WRITER.ordinal(), 0));

                // Inject real removePayload ENOENT on LIBRARY_ABANDON to enter recoveryBlocked with ownerAlive=1.
                heldOriginal = new File(dir, String.format(Locale.ROOT, "p-%016x", doomedId));
                assertTrue("Missing target payload before fault injection", heldOriginal.isFile());
                heldBackup = new File(dir.getParentFile(), "u1-held-payload");
                if (heldBackup.exists()) assertTrue(heldBackup.delete());
                Os.rename(heldOriginal.getPath(), heldBackup.getPath());

                final var refused = assertThrows(OwnedLibraryClient.Refused.class, () -> client.discard(doomedId));
                assertEquals("Failed physical removal must return storage error code 1", 1L, refused.code);
                assertTrue("Storage binding remains alive after blocked cleanup refusal", client.isAlive());
                assertNotNull(client.status());
                assertTrue("Client status must report recoveryBlocked", client.status().recoveryBlocked());

                final var beforeRetire = readJournal(currentFile);
                assertEquals("Before retirement, journal must report ownerAlive|recoveryBlocked (flags=3)",
                        3, beforeRetire.state.flags);
                assertEquals("Open writer actor must still be live before retirement",
                        1, countActors(beforeRetire, openWriterId, OwnedContentLedger.Role.WRITER.ordinal(), 0));
                assertEquals("Metadata actor must still be live before retirement",
                        1, countActors(beforeRetire, metadataId, OwnedContentLedger.Role.CALLBACK.ordinal(), 0));
                assertEquals("Extra UI actor must still be live before retirement",
                        1, countActors(beforeRetire, extraUiId, OwnedContentLedger.Role.CALLBACK.ordinal(),
                                OwnedContentJournal.UI_SERVICE));
                sequenceBeforeRetire = beforeRetire.sequence;
                pendingBeforeRetire = totalPending(beforeRetire);
            } finally {
                // Closing unbinds the sole client, triggering OwnedContentService.onDestroy -> detach -> binderDied -> retire.
                client.close();
            }

            // Wait deterministically for Coordinator.retire to run and durably commit ownerLost (flags bit 1 cleared).
            final var afterRetire = awaitOwnerLostCommit(currentFile, sequenceBeforeRetire);
            assertEquals("Retirement under blocked recovery must commit !ownerAlive|recoveryBlocked (flags=2)",
                    2, afterRetire.state.flags);

            // Allow any post-commit work on the owned-content worker to finish, then prove the process survived.
            SystemClock.sleep(250);
            Os.kill((int) storagePid, 0);
            assertEquals("Storage service process must remain alive with the exact same PID after retirement",
                    storagePid, ownedContentPid(context));

            // Prove best-effort exact closures ran rather than being skipped after pruneRemovedAllocations failed.
            assertEquals("Open writer handle/scope must close during blocked retirement",
                    0, countActors(afterRetire, openWriterId, OwnedContentLedger.Role.WRITER.ordinal(), 0));
            final var writerEntry = requireEntry(afterRetire, openWriterId);
            assertEquals("Unsealed writer must retain full reserved capacity", OPEN_WRITER_CAPACITY, writerEntry.charged);
            assertEquals("Unsealed writer must not be sealed under blocked recovery", 0, writerEntry.flags & 2);
            assertNotEquals("Unsealed writer must be tombstoned", 0, writerEntry.flags & 8);
            assertNotEquals("Unsealed writer must be marked blocked", 0, writerEntry.flags & 32);

            assertEquals("Reviewed post metadata actor must close during blocked retirement",
                    0, countActors(afterRetire, metadataId, OwnedContentLedger.Role.CALLBACK.ordinal(), 0));
            final var metadataEntry = requireEntry(afterRetire, metadataId);
            assertEquals("Reviewed post metadata must retain its full charge", DESCRIPTION_BYTES, metadataEntry.charged);
            assertNotEquals("Reviewed post metadata must be tombstoned", 0, metadataEntry.flags & 8);
            assertNotEquals("Reviewed post metadata must be marked blocked", 0, metadataEntry.flags & 32);

            // Prove live-client UI ownership was NOT dropped while the client process remains alive.
            assertEquals("Live client's unclosed UI_SERVICE actor must remain retained",
                    1, countActors(afterRetire, extraUiId, OwnedContentLedger.Role.CALLBACK.ordinal(),
                            OwnedContentJournal.UI_SERVICE));
            final var extraUiEntry = requireEntry(afterRetire, extraUiId);
            assertEquals("Extra UI reservation must retain its full charge", EXTRA_UI_BYTES, extraUiEntry.charged);

            // Prove failed-cleanup item and unkept post retain exact charges and durable flags.
            final var doomedEntry = requireEntry(afterRetire, doomedId);
            assertEquals(DOOMED_BYTES, doomedEntry.charged);
            assertEquals(DOOMED_BYTES, doomedEntry.actual);
            assertEquals("Failed-cleanup item must never be kept or published", 0, doomedEntry.flags & (4 | 2048));
            assertEquals("Failed-cleanup item must retain tombstone|blocked|cleanupFailed",
                    8 | 32 | 64, doomedEntry.flags & (8 | 32 | 64));

            final var postEntry = requireEntry(afterRetire, postId);
            assertEquals("Unkept reviewed post must not be kept or published", 0, postEntry.flags & (4 | 2048));
            assertNotEquals("Unkept reviewed post must be tombstoned", 0, postEntry.flags & 8);
            assertNotEquals("Unkept reviewed post must be marked blocked", 0, postEntry.flags & 32);

            assertEquals("Retirement under blocked recovery must release zero pending bytes",
                    pendingBeforeRetire, totalPending(afterRetire));

            // Prove the live service stays fenced against replacement clients and survives repeated retire calls.
            assertThrows("Replacement client must be refused while fenced", IOException.class,
                    () -> new OwnedLibraryClient(context));
            SystemClock.sleep(200);
            Os.kill((int) storagePid, 0);
            assertEquals("Storage service must survive refused replacement OPEN with the same PID",
                    storagePid, ownedContentPid(context));

            final var afterReplacementAttempt = readJournal(currentFile);
            assertEquals("Journal must stay fenced after refused replacement attempt",
                    2, afterReplacementAttempt.state.flags);
            assertEquals("Refused replacement attempt must release zero pending bytes",
                    pendingBeforeRetire, totalPending(afterReplacementAttempt));
        } finally {
            if (heldOriginal != null && heldBackup != null && heldBackup.exists()) {
                try {
                    Os.rename(heldBackup.getPath(), heldOriginal.getPath());
                } catch (Throwable ignored) {
                    heldBackup.delete();
                }
            }
        }
    }

    private static OwnedContentJournal.Generation readJournal(File currentFile) throws IOException {
        return OwnedContentJournal.decode(Files.readAllBytes(currentFile.toPath()));
    }

    private static OwnedContentJournal.Generation awaitOwnerLostCommit(File currentFile, long previousSequence)
            throws IOException {
        final long deadline = SystemClock.elapsedRealtime() + 15_000L;
        OwnedContentJournal.Generation last = null;
        while (SystemClock.elapsedRealtime() < deadline) {
            last = readJournal(currentFile);
            if (last.sequence > previousSequence && (last.state.flags & 1) == 0) {
                return last;
            }
            SystemClock.sleep(50);
        }
        fail("Timed out awaiting Coordinator.retire ownerLost commit; last="
                + (last == null ? "null" : ("seq=" + last.sequence + " flags=" + last.state.flags)));
        return null;
    }

    private static long singleAddedEntryId(OwnedContentJournal.Generation before,
            OwnedContentJournal.Generation after, int kind, long charged) {
        final var prior = new HashSet<Long>();
        for (final var entry : before.state.entries) prior.add(entry.id);
        long found = -1;
        for (final var entry : after.state.entries) {
            if (!prior.contains(entry.id) && entry.kind == kind && entry.charged == charged) {
                assertEquals("Expected exactly one matching new journal entry", -1L, found);
                found = entry.id;
            }
        }
        assertTrue("Missing expected journal entry kind=" + kind + " charged=" + charged, found > 0);
        return found;
    }

    private static OwnedContentJournal.Entry requireEntry(OwnedContentJournal.Generation generation, long id) {
        for (final var entry : generation.state.entries) {
            if (entry.id == id) return entry;
        }
        fail("Missing durable journal entry id=" + id);
        return null;
    }

    private static int countActors(OwnedContentJournal.Generation generation, long allocationId,
            int role, long holderPolicy) {
        int count = 0;
        for (final var actor : generation.state.actors) {
            if (actor.allocation != allocationId || actor.role != role) continue;
            if (holderPolicy == 0) {
                if (actor.holder == null) count++;
            } else if (actor.holder != null && actor.holder.policy == holderPolicy) {
                count++;
            }
        }
        return count;
    }

    private static long totalPending(OwnedContentJournal.Generation generation) {
        long sum = 0;
        for (final var entry : generation.state.entries) {
            if ((entry.flags & 4) == 0) sum += entry.charged;
        }
        return sum;
    }

    private static int ownedContentPid(Context context) {
        final var manager = context.getSystemService(ActivityManager.class);
        assertNotNull("ActivityManager unavailable", manager);
        final var processes = manager.getRunningAppProcesses();
        assertNotNull("Running app processes unavailable", processes);
        final String expected = context.getPackageName() + ":owned_content";
        int pid = 0;
        for (final var process : processes) {
            if (process.uid == Process.myUid() && expected.equals(process.processName)) {
                assertEquals("Multiple :owned_content processes observed", 0, pid);
                pid = process.pid;
            }
        }
        return pid;
    }
}
