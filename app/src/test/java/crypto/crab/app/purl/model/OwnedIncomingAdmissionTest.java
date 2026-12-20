package crypto.crab.app.purl.model;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;

import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/**
 * Focused A10 JVM regressions: streaming post-transfer classification and verified typed copy,
 * archive profiles (16/64/128 MiB), file-only bypass, 16 MiB post bound, malformed specialized
 * refusal, A04 write batching, overlapping disk-space checks, crash recovery, and cancellation
 * observable outside a busy serialized worker without late publication.
 */
public final class OwnedIncomingAdmissionTest {
    private static final int MIB = 1024 * 1024;
    private static final UUID BOOT = UUID.fromString("01234567-89ab-4cde-8123-456789abcdef");

    @Test public void ordinaryV12Preserves16MiBAdmissionPost16FileOnlyBypassAndMalformedRefusal() throws Exception {
        try (final var disk = new TestDisk()) {
            final var store = new OwnedContentStore(disk, ArchiveLimits.LEGACY);
            assertEquals(CONFIG_SERVICE, disk.current().version);

            // Reject future archive profile on an ordinary v12 store.
            final var emptyReceipt = stageBytes(store, new byte[0]);
            assertThrows(IllegalArgumentException.class,
                    () -> store.admitIncoming(emptyReceipt, false, ArchiveLimits.current(), () -> false));
            // Empty transfer is transport-valid opaque (never Raw or Selected post).
            final var emptyAdmitted = store.admitIncoming(emptyReceipt, false);
            assertEquals(emptyReceipt.allocationId(), emptyAdmitted.id);
            assertEquals(Kind.INBOUND_QUARANTINE, store.storedIdentity(emptyAdmitted, store.operation()).kind);
            discardAndClean(store, emptyAdmitted);

            // Misleading text / binary stay opaque without creating a typed copy.
            final var opaqueBytes = bytes("https://saved.invalid/fake.mht");
            final var opaqueReceipt = stageBytes(store, opaqueBytes);
            final var opaqueAdmitted = store.admitIncoming(opaqueReceipt, false);
            assertEquals(opaqueReceipt.allocationId(), opaqueAdmitted.id);
            assertEquals(Kind.INBOUND_QUARANTINE, store.storedIdentity(opaqueAdmitted, store.operation()).kind);
            assertFalse(store.usage(opaqueAdmitted).kept);
            assertFalse(store.usage(opaqueAdmitted).published);
            discardAndClean(store, opaqueAdmitted);

            // Valid v1 selected post copies to SELECTED_POST and removes quarantine, remaining unkept.
            final var postBytes = SelectedPostCodec.create("https://saved.invalid/post", "Author", "2026",
                    List.of(SelectedPostCodec.text("hello"), SelectedPostCodec.png(1, 1, png()))).getWireBytes();
            final var postReceipt = stageBytes(store, postBytes);
            final var postAdmitted = store.admitIncoming(postReceipt, false);
            assertNotEquals(postReceipt.allocationId(), postAdmitted.id);
            final var postId = store.storedIdentity(postAdmitted, store.operation());
            assertEquals(Kind.SELECTED_POST, postId.kind);
            assertEquals(postBytes.length, postId.length);
            assertArrayEquals(sha256().digest(postBytes), postId.digest());
            assertFalse(store.usage(postAdmitted).kept);
            assertFalse(store.usage(postAdmitted).published);
            assertEquals(1, store.allocations().length);
            discardAndClean(store, postAdmitted);

            // Valid multi-MiB MHT copies to RAW_PAGE with A04 1 MiB batching in v12.
            final int rawSize = 3 * MIB + 73;
            final var rawReceipt = stageStream(store, syntheticMhtStream(rawSize, "binary"), rawSize);
            final long seqBeforeCopy = disk.current().sequence;
            final var rawAdmitted = store.admitIncoming(rawReceipt, false);
            final long seqDelta = disk.current().sequence - seqBeforeCopy;
            final var rawId = store.storedIdentity(rawAdmitted, store.operation());
            assertEquals(Kind.RAW_PAGE, rawId.kind);
            assertEquals(rawSize, rawId.length);
            assertArrayEquals(rawReceipt.sha256(), rawId.digest());
            assertFalse(store.usage(rawAdmitted).kept);
            assertFalse(store.usage(rawAdmitted).published);
            assertEquals(1, store.allocations().length);
            // Unbatched 3 MiB in 32 KiB chunks would take >190 journal commits; batched takes <40.
            assertTrue("Expected batched Raw commits, saw delta " + seqDelta, seqDelta < 50);
            discardAndClean(store, rawAdmitted);

            // Malformed specialized payloads are refused (code -2), never relabeled opaque.
            for (final byte[] malformed : new byte[][]{
                    bytes("PURLPOSTmalformed"),
                    bytes("PURL"),
                    bytes("MIME-Version: 9.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x--"),
                    bytes("Content-Type bad\r\n")
            }) {
                final var badReceipt = stageBytes(store, malformed);
                final var phase = retiredPhase();
                final var published = new AtomicInteger();
                final var result = OwnedIncomingAdmission.admit(
                        store, badReceipt, false, ArchiveLimits.LEGACY, phase, () -> false, a -> published.incrementAndGet());
                assertEquals(OwnedIncomingAdmission.Outcome.REFUSED, result.outcome());
                assertEquals(-2L, result.receivedCode());
                assertNull(result.allocation());
                assertEquals(0, published.get());
                assertEquals(0, store.allocations().length);
                assertEquals(UI_CAPACITY, store.status().pendingBytes);
            }

            // Ordinary v12 preview refuses 16 MiB + 1, while explicit file-only bypass admits it as opaque.
            final int over16 = 16 * MIB + 1;
            final var overPreview = stageStream(store, syntheticMhtStream(over16, "binary"), over16);
            final var refusedOver = OwnedIncomingAdmission.admit(
                    store, overPreview, false, ArchiveLimits.LEGACY, retiredPhase(), () -> false, a -> fail("Must not publish"));
            assertEquals(OwnedIncomingAdmission.Outcome.REFUSED, refusedOver.outcome());
            assertEquals(-2L, refusedOver.receivedCode());
            assertEquals(0, store.allocations().length);

            final var overFileOnly = stageStream(store, prefixStream(bytes("PURLPOSTbad"), over16), over16);
            final var publishedFileOnly = new AtomicReference<Allocation>();
            final var fileOnlyResult = OwnedIncomingAdmission.admit(
                    store, overFileOnly, true, ArchiveLimits.LEGACY, retiredPhase(), () -> false, publishedFileOnly::set);
            assertEquals(OwnedIncomingAdmission.Outcome.ADMITTED, fileOnlyResult.outcome());
            assertEquals(overFileOnly.allocationId(), fileOnlyResult.receivedCode());
            assertSame(fileOnlyResult.allocation(), publishedFileOnly.get());
            assertEquals(Kind.INBOUND_QUARANTINE, store.storedIdentity(fileOnlyResult.allocation(), store.operation()).kind);
            discardAndClean(store, fileOnlyResult.allocation());
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }
    }

    @Test public void future64And128MiBProfilesStreamClassifyBatchCopyAndEnforcePost16Limit() throws Exception {
        final var cap64 = ArchiveLimits.current();
        final var cap128 = ArchiveLimits.future(128);

        // 64 MiB exact MHT under future(64): streaming scratch (8 MiB + 64 KiB), fixed copy workspace (128 KiB),
        // batched Raw writes, verified SHA-256, quarantine removed, RAW_PAGE unkept.
        try (final var disk = new TestDisk()) {
            final var store = new OwnedContentStore(disk, cap64);
            final int size64 = 64 * MIB;
            final var receipt64 = stageStream(store, syntheticMhtStream(size64, "binary"), size64);
            final var seqBefore = disk.current().sequence;
            final var admitted = store.admitIncoming(receipt64, false);
            final var seqDelta = disk.current().sequence - seqBefore;
            final var id = store.storedIdentity(admitted, store.operation());
            assertEquals(Kind.RAW_PAGE, id.kind);
            assertEquals(size64, id.length);
            assertArrayEquals(receipt64.sha256(), id.digest());
            assertFalse(store.usage(admitted).kept);
            assertFalse(store.usage(admitted).published);
            assertEquals(1, store.allocations().length);
            assertEquals(UI_CAPACITY + size64, store.status().pendingBytes);
            // 64 MiB batched in 1 MiB groups = 64 batch start/complete pairs (~130 commits), far below unbatched 4096.
            assertTrue("Expected 1 MiB batched commits for 64 MiB Raw copy, got " + seqDelta, seqDelta < 220);
            assertTrue("Overlapping archive space check must run", disk.archiveSpaceChecks.get() > 0);
            assertTrue("Overlapping space check must account for full 64 MiB target", disk.maxArchiveSpaceRequested.get() >= size64);
            discardAndClean(store, admitted);

            // 64 MiB + 1 refused under future(64).
            final int over64 = 64 * MIB + 1;
            final var over64Receipt = stageStream(store, syntheticMhtStream(over64, "binary"), over64);
            final var over64Refusal = assertThrows(ReceivedContentClassifier.Refused.class,
                    () -> store.admitIncoming(over64Receipt, false));
            assertEquals(ReceivedContentClassifier.Refusal.LIMIT, over64Refusal.reason);
            discardAndClean(store, store.find(over64Receipt.allocationId()));

            // store.classification(receipt).inspect() also streams >16 MiB using streamingWorkingBytes.
            final int size20 = 20 * MIB;
            final var receipt20 = stageStream(store, syntheticMhtStream(size20, "binary"), size20);
            final long beforeScratch = store.status().pendingBytes;
            final var classifier = store.classification(receipt20);
            assertEquals(beforeScratch + ReceivedContentClassifier.STREAMING_WORKING_BYTES, store.status().pendingBytes);
            final var inspected = classifier.inspect(() -> false);
            assertEquals(ReceivedContentClassifier.ContentClass.RAW_MHT, inspected.contentClass());
            assertEquals(size20, inspected.length());
            assertArrayEquals(receipt20.sha256(), inspected.sha256());
            assertEquals(0, disk.openHandles());
        }

        // future(128): admits >64 MiB Raw MHT, refuses 128 MiB + 1, and enforces 16 MiB ceiling on PURLPOST.
        try (final var disk = new TestDisk()) {
            final var store = new OwnedContentStore(disk, cap128);
            final int size65 = 65 * MIB;
            final var receipt65 = stageStream(store, syntheticMhtStream(size65, "binary"), size65);
            final var admitted65 = store.admitIncoming(receipt65, false);
            final var id65 = store.storedIdentity(admitted65, store.operation());
            assertEquals(Kind.RAW_PAGE, id65.kind);
            assertEquals(size65, id65.length);
            assertArrayEquals(receipt65.sha256(), id65.digest());
            discardAndClean(store, admitted65);

            // PURLPOST > 16 MiB is refused as INVALID_SELECTED_POST (never relabeled opaque).
            final int overPost = SelectedPostCodec.MAX_PACKAGE_BYTES + 1;
            final var overPostReceipt = stageStream(store, prefixStream(bytes("PURLPOST"), overPost), overPost);
            final var postRefusal = assertThrows(ReceivedContentClassifier.Refused.class,
                    () -> store.admitIncoming(overPostReceipt, false));
            assertEquals(ReceivedContentClassifier.Refusal.INVALID_SELECTED_POST, postRefusal.reason);
            discardAndClean(store, store.find(overPostReceipt.allocationId()));

            // 128 MiB + 1 refused in preview mode, admitted in file-only mode.
            final int over128 = 128 * MIB + 1;
            final var over128Receipt = stageStream(store, prefixStream(bytes("opaque"), over128), over128);
            final var limitRefusal = assertThrows(ReceivedContentClassifier.Refused.class,
                    () -> store.admitIncoming(over128Receipt, false));
            assertEquals(ReceivedContentClassifier.Refusal.LIMIT, limitRefusal.reason);
            final var fileOnly128 = store.admitIncoming(over128Receipt, true);
            assertEquals(over128Receipt.allocationId(), fileOnly128.id);
            discardAndClean(store, fileOnly128);
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }
    }

    @Test public void lowSpaceAfterReceiptRefusesBeforeReserveAndMidCopyWithoutDoublePublication() throws Exception {
        // Archive profile (v13): low space before target reservation and mid-copy before next 1 MiB batch.
        try (final var disk = new TestDisk()) {
            final var store = new OwnedContentStore(disk, ArchiveLimits.current());
            final int size = 3 * MIB;

            // Case 1: Low space immediately after receipt (before target reserve).
            final var first = stageStream(store, syntheticMhtStream(size, "binary"), size);
            disk.availableBytes = size - 1L;
            final var published = new AtomicInteger();
            final var res1 = OwnedIncomingAdmission.admit(
                    store, first, false, ArchiveLimits.current(), retiredPhase(), () -> false, a -> published.incrementAndGet());
            assertEquals(OwnedIncomingAdmission.Outcome.FAILED, res1.outcome());
            assertEquals(-1L, res1.receivedCode());
            assertEquals(0, published.get());
            assertFalse(store.status().recoveryBlocked);
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);

            // Case 2: Space drops mid-copy (during batch 1 -> batch 2 space check refuses).
            disk.availableBytes = Long.MAX_VALUE;
            final var second = stageStream(store, syntheticMhtStream(size, "binary"), size);
            final var copyWrites = new AtomicInteger();
            disk.onPayloadWrite = (id, count) -> {
                if (id != second.allocationId() && copyWrites.incrementAndGet() == 1) {
                    disk.availableBytes = 0L;
                }
            };
            final var res2 = OwnedIncomingAdmission.admit(
                    store, second, false, ArchiveLimits.current(), retiredPhase(), () -> false, a -> published.incrementAndGet());
            disk.onPayloadWrite = null;
            assertEquals(OwnedIncomingAdmission.Outcome.FAILED, res2.outcome());
            assertEquals(-1L, res2.receivedCode());
            assertEquals(0, published.get());
            assertFalse(store.status().recoveryBlocked);
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }

        // Ordinary v12 profile: low space via requireFileSpace refuses before target reserve.
        try (final var disk = new TestDisk()) {
            final var store = new OwnedContentStore(disk, ArchiveLimits.LEGACY);
            final var receipt = stageStream(store, syntheticMhtStream(MIB, "binary"), MIB);
            disk.failFileSpace = true;
            final var published = new AtomicInteger();
            final var res = OwnedIncomingAdmission.admit(
                    store, receipt, false, ArchiveLimits.LEGACY, retiredPhase(), () -> false, a -> published.incrementAndGet());
            assertEquals(OwnedIncomingAdmission.Outcome.FAILED, res.outcome());
            assertEquals(-1L, res.receivedCode());
            assertEquals(0, published.get());
            assertFalse(store.status().recoveryBlocked);
            assertEquals(0, store.allocations().length);
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }
    }

    @Test public void digestMismatchOnDiskFencesRecoveryAndNeverPublishes() throws Exception {
        for (final boolean mutateBeforeCopy : new boolean[]{false, true}) {
            try (final var disk = new TestDisk()) {
                final var store = new OwnedContentStore(disk, ArchiveLimits.current());
                final var mht = bytes("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n"
                        + "--x\r\nContent-Type: text/html\r\n\r\n<html>ok\r\n--x--\r\n");
                final var receipt = stageBytes(store, mht);
                final var reopens = new AtomicInteger();
                // For MHT: reopen 1 = pass-1 sniff, reopen 2 = pass-2 validate, reopen 3 = typed copy.
                final int targetReopen = mutateBeforeCopy ? 3 : 2;
                disk.onReopen = (id, path) -> {
                    if (id == receipt.allocationId() && reopens.incrementAndGet() == targetReopen) {
                        final var tampered = mht.clone();
                        tampered[tampered.length - 1] ^= 1;
                        Files.write(path, tampered);
                    }
                };
                final var published = new AtomicInteger();
                final var result = OwnedIncomingAdmission.admit(
                        store, receipt, false, ArchiveLimits.current(), retiredPhase(), () -> false, a -> published.incrementAndGet());
                assertEquals(OwnedIncomingAdmission.Outcome.FAILED, result.outcome());
                assertEquals(-1L, result.receivedCode());
                assertEquals(0, published.get());
                assertTrue("Digest/identity tampering must fence recovery", store.status().recoveryBlocked);
                assertTrue("Tampered bytes must remain conservatively charged", store.status().pendingBytes >= UI_CAPACITY + mht.length);
            }
        }
    }

    @Test public void interruptionDuringCopyRecoversCleanlyWithoutSealedPartialOrDoublePublication() throws Exception {
        try (final var disk = new TestDisk()) {
            final var cap64 = ArchiveLimits.current();
            final var store = new OwnedContentStore(disk, cap64);
            final int size = 2 * MIB + 512 * 1024;
            final var receipt = stageStream(store, syntheticMhtStream(size, "binary"), size);

            final var midCopyClone = new AtomicReference<TestDisk>();
            final var afterSealClone = new AtomicReference<TestDisk>();
            final var targetBytesWritten = new AtomicLong();
            final var targetIdRef = new AtomicLong();

            disk.onPayloadWrite = (id, count) -> {
                if (id != receipt.allocationId()) {
                    targetIdRef.set(id);
                    if (targetBytesWritten.addAndGet(count) >= MIB + 32768 && midCopyClone.get() == null) {
                        midCopyClone.set(disk.cloneSnapshot());
                    }
                }
            };
            disk.onBeforeRemove = id -> {
                if (id == receipt.allocationId() && afterSealClone.get() == null) {
                    afterSealClone.set(disk.cloneSnapshot());
                }
            };

            final var admitted = store.admitIncoming(receipt, false);
            assertEquals(Kind.RAW_PAGE, store.storedIdentity(admitted, store.operation()).kind);
            assertFalse(store.usage(admitted).kept);
            assertNotNull(midCopyClone.get());
            assertNotNull(afterSealClone.get());

            // Mid-copy crash recovery: partial RAW_PAGE is unsealed (flags & 2 == 0) and both pending files clean up.
            try (final var mid = midCopyClone.get()) {
                final var midJournal = mid.current();
                final var targetEntry = midJournal.state.entries.stream()
                        .filter(e -> e.id == targetIdRef.get()).findFirst().orElseThrow();
                assertEquals("Partial target must not be sealed mid-copy", 0, targetEntry.flags & 2);
                assertTrue("Pending batch maximum must cover unwritten bytes", targetEntry.pendingMaximum > 0);
                final var recovered = new OwnedContentStore(mid, cap64);
                assertFalse(recovered.status().recoveryBlocked);
                assertEquals(0, recovered.status().keptItems);
                assertEquals(0, recovered.allocations().length);
                assertEquals(UI_CAPACITY, recovered.status().pendingBytes);
                assertEquals(0, mid.payloadCount());
            }

            // Crash right after target seal before quarantine unlink: neither was Kept, no double publication.
            try (final var sealed = afterSealClone.get()) {
                final var recovered = new OwnedContentStore(sealed, cap64);
                assertFalse(recovered.status().recoveryBlocked);
                assertEquals(0, recovered.status().keptItems);
                assertEquals(0, recovered.allocations().length);
                assertEquals(UI_CAPACITY, recovered.status().pendingBytes);
                assertEquals(0, sealed.payloadCount());
            }
        }
    }

    @Test public void cancellationMidParseIsObservableOutsideBusySerializedWorkerWithBoundedStopAndCleanup() throws Exception {
        final var serializedWorker = Executors.newSingleThreadExecutor();
        try (final var disk = new TestDisk()) {
            final var cap64 = ArchiveLimits.current();
            final var store = new OwnedContentStore(disk, cap64);
            final int size = 4 * MIB;
            final var receipt = stageStream(store, syntheticMhtStream(size, "binary"), size);

            final var pass2Entered = new CountDownLatch(1);
            final var releaseRead = new CountDownLatch(1);
            final var reopens = new AtomicInteger();
            final var pass2Bytes = new AtomicLong();
            disk.onReopen = (id, path) -> {
                if (id == receipt.allocationId()) reopens.incrementAndGet();
            };
            disk.onPayloadRead = (id, count) -> {
                if (id == receipt.allocationId() && reopens.get() == 2) {
                    if (pass2Bytes.addAndGet(count) >= 65536 && pass2Entered.getCount() > 0) {
                        pass2Entered.countDown();
                        awaitLatch(releaseRead);
                    }
                }
            };

            final var phase = retiredPhase();
            final var published = new AtomicInteger();
            final var future = serializedWorker.submit(() -> OwnedIncomingAdmission.admit(
                    store, receipt, false, cap64, phase, () -> false, a -> published.incrementAndGet()));

            assertTrue("Worker should enter mid-parse read", pass2Entered.await(5, TimeUnit.SECONDS));

            // Prove serialized worker is busy: a queued task cannot run behind mid-parse work.
            final var canaryRan = new CountDownLatch(1);
            serializedWorker.execute(canaryRan::countDown);
            assertFalse("Serialized worker must be busy during parse", canaryRan.await(50, TimeUnit.MILLISECONDS));

            // Cancel from outside the serialized worker without waiting on it.
            assertTrue(phase.revoke(false, () -> { }));
            releaseRead.countDown();

            final var result = future.get(5, TimeUnit.SECONDS);
            assertEquals(OwnedIncomingAdmission.Outcome.CANCELLED, result.outcome());
            assertEquals(-1L, result.receivedCode());
            assertNull(result.allocation());
            assertEquals(0, published.get());
            assertTrue("Bounded stop: should stop well before reading all 4 MiB, read " + pass2Bytes.get(),
                    pass2Bytes.get() < size / 2);
            assertEquals(0, disk.openHandles());
            assertEquals(0, store.status().scopes);
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.payloadCount());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
            assertTrue("Serialized worker should drain queued canary after stop", canaryRan.await(5, TimeUnit.SECONDS));
        } finally {
            serializedWorker.shutdownNow();
        }
    }

    @Test public void cancellationMidCopyIsObservableOutsideBusySerializedWorkerWithBoundedStopAndCleanup() throws Exception {
        final var serializedWorker = Executors.newSingleThreadExecutor();
        try (final var disk = new TestDisk()) {
            final var cap64 = ArchiveLimits.current();
            final var store = new OwnedContentStore(disk, cap64);
            final int size = 4 * MIB;
            final var receipt = stageStream(store, syntheticMhtStream(size, "binary"), size);

            final var copyEntered = new CountDownLatch(1);
            final var releaseWrite = new CountDownLatch(1);
            final var copyBytes = new AtomicLong();
            final var targetId = new AtomicLong();
            final var targetEverSealed = new AtomicBoolean();
            disk.onPayloadWrite = (id, count) -> {
                if (id != receipt.allocationId()) {
                    targetId.set(id);
                    if (copyBytes.addAndGet(count) >= MIB + 32768 && copyEntered.getCount() > 0) {
                        copyEntered.countDown();
                        awaitLatch(releaseWrite);
                    }
                }
            };
            disk.onJournalReplace = () -> {
                final long tid = targetId.get();
                if (tid != 0) {
                    try {
                        for (final var e : disk.current().state.entries) {
                            if (e.id == tid && (e.flags & 2) != 0) targetEverSealed.set(true);
                        }
                    } catch (IOException ignored) { }
                }
            };

            final var phase = retiredPhase();
            final var published = new AtomicInteger();
            final var future = serializedWorker.submit(() -> OwnedIncomingAdmission.admit(
                    store, receipt, false, cap64, phase, () -> false, a -> published.incrementAndGet()));

            assertTrue("Worker should enter mid-copy write", copyEntered.await(5, TimeUnit.SECONDS));

            // Prove serialized worker is busy behind copy work.
            final var canaryRan = new CountDownLatch(1);
            serializedWorker.execute(canaryRan::countDown);
            assertFalse("Serialized worker must be busy during copy", canaryRan.await(50, TimeUnit.MILLISECONDS));

            // Cancel from outside the serialized worker.
            assertTrue(phase.revoke(false, () -> { }));
            releaseWrite.countDown();

            final var result = future.get(5, TimeUnit.SECONDS);
            assertEquals(OwnedIncomingAdmission.Outcome.CANCELLED, result.outcome());
            assertEquals(-1L, result.receivedCode());
            assertNull(result.allocation());
            assertEquals(0, published.get());
            assertFalse("Cancelled partial target must never be sealed", targetEverSealed.get());
            assertTrue("Bounded stop: should stop well before copying all 4 MiB, wrote " + copyBytes.get(),
                    copyBytes.get() < size / 2);
            assertEquals(0, disk.openHandles());
            assertEquals(0, store.status().scopes);
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.payloadCount());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
            assertTrue("Serialized worker should drain queued canary after stop", canaryRan.await(5, TimeUnit.SECONDS));
        } finally {
            serializedWorker.shutdownNow();
        }
    }

    @Test public void lateCancellationSuppressesPublicationAndPostRetirementExpiryDoesNotCancel() throws Exception {
        try (final var disk = new TestDisk()) {
            final var cap64 = ArchiveLimits.current();
            final var store = new OwnedContentStore(disk, cap64);

            // Part A: Late cancellation fires right after admitIncoming finishes (before publish).
            final var lateReceipt = stageStream(store, syntheticMhtStream(MIB, "binary"), MIB);
            final var latePhase = retiredPhase();
            final var publishedLate = new AtomicInteger();
            disk.onAfterRemove = id -> {
                if (id == lateReceipt.allocationId()) latePhase.revoke(false, () -> { });
            };
            final var lateResult = OwnedIncomingAdmission.admit(
                    store, lateReceipt, false, cap64, latePhase, () -> false, a -> publishedLate.incrementAndGet());
            disk.onAfterRemove = null;
            assertEquals(OwnedIncomingAdmission.Outcome.CANCELLED, lateResult.outcome());
            assertEquals(-1L, lateResult.receivedCode());
            assertNull(lateResult.allocation());
            assertEquals(0, publishedLate.get());
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.payloadCount());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);

            // Part B: Transport expiry after transport retirement does NOT cancel local admission.
            final var expiryReceipt = stageStream(store, syntheticMhtStream(MIB, "binary"), MIB);
            final var expiryPhase = retiredPhase();
            final var expiryRejected = new AtomicBoolean();
            disk.onPayloadWrite = (id, count) -> {
                if (id != expiryReceipt.allocationId() && !expiryRejected.get()) {
                    assertFalse(expiryPhase.revoke(true, () -> fail("Expiry after retirement must not fence")));
                    expiryRejected.set(true);
                }
            };
            final var publishedExpiry = new AtomicReference<Allocation>();
            final var expiryResult = OwnedIncomingAdmission.admit(
                    store, expiryReceipt, false, cap64, expiryPhase, () -> false, publishedExpiry::set);
            disk.onPayloadWrite = null;
            assertTrue(expiryRejected.get());
            assertEquals(OwnedIncomingAdmission.Outcome.ADMITTED, expiryResult.outcome());
            assertNotNull(expiryResult.allocation());
            assertSame(expiryResult.allocation(), publishedExpiry.get());
            assertEquals(Kind.RAW_PAGE, store.storedIdentity(expiryResult.allocation(), store.operation()).kind);
            assertFalse(store.usage(expiryResult.allocation()).kept);
            discardAndClean(store, expiryResult.allocation());
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }
    }

    @Test public void frozenTransferEnforcesLowerFileLimitFileOnlyAndProfileMismatch() throws Exception {
        try (final var disk = new TestDisk()) {
            final var cap64 = ArchiveLimits.current();
            final var store = new OwnedContentStore(disk, cap64);

            // Lower File limit (2 MiB) than archive allowance (64 MiB) caps preview receive to 2 MiB:
            // exact 2 MiB admits as RAW_PAGE, while 2 MiB + 1 refuses with -2 and discards quarantine.
            final var preview2MiB = cap64.transfer(2, false);
            assertEquals(2L * MIB, preview2MiB.receiveBytes);
            assertEquals(300_000L, preview2MiB.receiveMillis);

            final var exact2 = stageStream(store, syntheticMhtStream(2 * MIB, "binary"), 2 * MIB);
            final var published = new AtomicReference<Allocation>();
            final var ok = OwnedIncomingAdmission.admit(
                    store, exact2, preview2MiB, cap64, retiredPhase(), () -> false, published::set);
            assertEquals(OwnedIncomingAdmission.Outcome.ADMITTED, ok.outcome());
            assertSame(ok.allocation(), published.get());
            assertEquals(Kind.RAW_PAGE, store.storedIdentity(ok.allocation(), store.operation()).kind);
            discardAndClean(store, ok.allocation());

            final var over2 = stageStream(store, syntheticMhtStream(2 * MIB + 1, "binary"), 2 * MIB + 1);
            final var refused = OwnedIncomingAdmission.admit(
                    store, over2, preview2MiB, cap64, retiredPhase(), () -> false, a -> fail("Must not publish over File limit"));
            assertEquals(OwnedIncomingAdmission.Outcome.REFUSED, refused.outcome());
            assertEquals(-2L, refused.receivedCode());
            assertNull(refused.allocation());
            assertEquals(0, store.allocations().length);

            // File-only mode bypasses preview ceiling up to fileBytes (2h window) and refuses fileBytes + 1.
            final var fileOnly2 = cap64.transfer(2, true);
            assertEquals(7_200_000L, fileOnly2.receiveMillis);
            final var fileOnlyOkReceipt = stageStream(store, prefixStream(bytes("PURLPOSTbad"), 2 * MIB), 2 * MIB);
            final var fileOnlyOk = OwnedIncomingAdmission.admit(
                    store, fileOnlyOkReceipt, fileOnly2, cap64, retiredPhase(), () -> false, published::set);
            assertEquals(OwnedIncomingAdmission.Outcome.ADMITTED, fileOnlyOk.outcome());
            assertEquals(Kind.INBOUND_QUARANTINE, store.storedIdentity(fileOnlyOk.allocation(), store.operation()).kind);
            discardAndClean(store, fileOnlyOk.allocation());

            final var fileOnlyOverReceipt = stageStream(store, prefixStream(bytes("opaque"), 2 * MIB + 1), 2 * MIB + 1);
            final var fileOnlyRefused = OwnedIncomingAdmission.admit(
                    store, fileOnlyOverReceipt, fileOnly2, cap64, retiredPhase(), () -> false, a -> fail("Must not publish over file-only limit"));
            assertEquals(OwnedIncomingAdmission.Outcome.REFUSED, fileOnlyRefused.outcome());
            assertEquals(-2L, fileOnlyRefused.receivedCode());
            assertEquals(0, store.allocations().length);

            // Mismatched transfer profile (frozen against 128 MiB, evaluated against 64 MiB store) refuses and cleans quarantine.
            final var wrongProfile = ArchiveLimits.future(128).transfer(128, false);
            final var mismatchReceipt = stageStream(store, syntheticMhtStream(MIB, "binary"), MIB);
            assertThrows(IllegalArgumentException.class, () -> OwnedIncomingAdmission.admit(
                    store, mismatchReceipt, wrongProfile, cap64, retiredPhase(), () -> false, a -> fail("Must not publish")));
            assertEquals(0, store.allocations().length);
            assertEquals(0, disk.openHandles());
            assertEquals(UI_CAPACITY, store.status().pendingBytes);
        }
    }

    private static OwnedLiveTransportPhase retiredPhase() {
        final var phase = new OwnedLiveTransportPhase();
        assertTrue(phase.retired());
        return phase;
    }

    private static void discardAndClean(OwnedContentStore store, Allocation allocation) throws IOException {
        if (!store.usage(allocation).tombstone) store.discard(allocation);
        store.cleanup(allocation);
    }

    private static OwnedContentStore.InboundReceipt stageBytes(OwnedContentStore store, byte[] bytes) throws Exception {
        return stageStream(store, new ByteArrayInputStream(bytes), bytes.length);
    }

    private static OwnedContentStore.InboundReceipt stageStream(OwnedContentStore store, InputStream source, long length) throws Exception {
        final var action = store.operation();
        final var reservation = store.reserveInbound(action);
        store.registerWorker(reservation.worker);
        store.acceptInbound(reservation.worker, length);
        final var writer = store.inboundWriter(reservation.worker);
        final var digest = sha256();
        final var buf = new byte[INBOUND_WRITER_BYTES];
        long offset = 0;
        try (source) {
            while (offset < length) {
                final int want = (int) Math.min(buf.length, length - offset);
                final int n = source.read(buf, 0, want);
                if (n <= 0) throw new IOException("Truncated test stage source");
                writer.write(offset, buf, 0, n);
                digest.update(buf, 0, n);
                offset += n;
            }
        }
        final var receipt = writer.closeVerified(length, digest.digest());
        writer.retireArena();
        store.completeWorker(reservation.worker);
        store.discard(reservation.control);
        store.cleanup(reservation.control);
        return receipt;
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Test latch timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static InputStream syntheticMhtStream(int totalLength, String partEncoding) {
        final var head = bytes("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n"
                + "--x\r\nContent-Type: text/html\r\n\r\n<html>ok\r\n"
                + "--x\r\nContent-Type: application/octet-stream\r\nContent-Transfer-Encoding: " + partEncoding + "\r\n\r\n");
        final var tail = bytes("\r\n--x--\r\n");
        final int bodyLen = totalLength - head.length - tail.length;
        if (bodyLen < 0) throw new IllegalArgumentException("MHT length too small");
        return new InputStream() {
            int pos;
            @Override public int read() { final var one = new byte[1]; return read(one, 0, 1) == -1 ? -1 : (one[0] & 0xff); }
            @Override public int read(byte[] b, int off, int len) {
                if (len == 0) return 0;
                if (pos >= totalLength) return -1;
                int written = 0;
                while (written < len && pos < totalLength) {
                    if (pos < head.length) {
                        final int n = Math.min(len - written, head.length - pos);
                        System.arraycopy(head, pos, b, off + written, n);
                        pos += n; written += n;
                    } else if (pos < head.length + bodyLen) {
                        final int bodyPos = pos - head.length;
                        final int n = Math.min(len - written, head.length + bodyLen - pos);
                        Arrays.fill(b, off + written, off + written + n, (byte) 'A');
                        for (int i = 0; i < n; i++) {
                            final int bp = bodyPos + i;
                            if ((bp & 1023) == 1023 && bp < bodyLen - 1) b[off + written + i] = '\n';
                        }
                        pos += n; written += n;
                    } else {
                        final int tailPos = pos - head.length - bodyLen;
                        final int n = Math.min(len - written, tail.length - tailPos);
                        System.arraycopy(tail, tailPos, b, off + written, n);
                        pos += n; written += n;
                    }
                }
                return written;
            }
        };
    }

    private static InputStream prefixStream(byte[] prefix, long totalLength) {
        return new InputStream() {
            long pos;
            @Override public int read() { final var one = new byte[1]; return read(one, 0, 1) == -1 ? -1 : (one[0] & 0xff); }
            @Override public int read(byte[] b, int off, int len) {
                if (len == 0) return 0;
                if (pos >= totalLength) return -1;
                final int n = (int) Math.min(len, totalLength - pos);
                int out = 0;
                if (pos < prefix.length) {
                    final int take = (int) Math.min(n, prefix.length - pos);
                    System.arraycopy(prefix, (int) pos, b, off, take);
                    out += take; pos += take;
                }
                if (out < n) {
                    Arrays.fill(b, off + out, off + n, (byte) 'B');
                    pos += (n - out); out = n;
                }
                return out;
            }
        };
    }

    private static byte[] png() throws IOException {
        final var out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        final var header = new ByteArrayOutputStream();
        final var d = new DataOutputStream(header);
        d.writeInt(1); d.writeInt(1); d.write(new byte[]{8, 6, 0, 0, 0});
        chunk(out, "IHDR", header.toByteArray());
        chunk(out, "IDAT", new byte[]{1});
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String kind, byte[] value) throws IOException {
        final var d = new DataOutputStream(out);
        final var type = bytes(kind);
        d.writeInt(value.length); d.write(type); d.write(value);
        final var crc = new CRC32(); crc.update(type); crc.update(value);
        d.writeInt((int) crc.getValue());
    }

    private static final class TestDisk implements OwnedContentStore.Files, AutoCloseable {
        interface ReopenHook { void onReopen(long id, Path path) throws IOException; }
        interface IoHook { void onIo(long id, int count); }
        interface IdHook { void onId(long id); }

        final Path directory;
        final List<FileChannel> handles = new ArrayList<>();
        final AtomicInteger archiveSpaceChecks = new AtomicInteger();
        final AtomicInteger fileSpaceChecks = new AtomicInteger();
        final AtomicLong maxArchiveSpaceRequested = new AtomicLong();
        volatile long availableBytes = Long.MAX_VALUE;
        volatile boolean failFileSpace, failRemove;
        volatile ReopenHook onReopen;
        volatile IoHook onPayloadRead, onPayloadWrite;
        volatile IdHook onBeforeRemove, onAfterRemove;
        volatile Runnable onJournalReplace;
        private boolean initialized;

        TestDisk() throws IOException {
            this.directory = Files.createTempDirectory("purl-a10-admission-");
        }

        private TestDisk(Path directory, boolean initialized) {
            this.directory = directory;
            this.initialized = initialized;
        }

        TestDisk cloneSnapshot() {
            try {
                final var copyDir = Files.createTempDirectory("purl-a10-snapshot-");
                try (final var children = Files.list(directory)) {
                    for (final var p : children.toList()) {
                        if (Files.isRegularFile(p)) {
                            Files.copy(p, copyDir.resolve(p.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
                return new TestDisk(copyDir, initialized);
            } catch (IOException failure) {
                throw new AssertionError("Snapshot clone failed", failure);
            }
        }

        Path payload(long id) { return directory.resolve("payload-" + id); }

        int payloadCount() throws IOException {
            try (final var children = Files.list(directory)) {
                return (int) children.filter(p -> p.getFileName().toString().startsWith("payload-")).count();
            }
        }

        int openHandles() {
            synchronized (handles) {
                return (int) handles.stream().filter(FileChannel::isOpen).count();
            }
        }

        Generation current() throws IOException {
            return decode(Files.readAllBytes(directory.resolve("current")));
        }

        @Override public int ownershipVersion() { return CONFIG_SERVICE; }
        @Override public ProcessIdentity processIdentity() { return new ProcessIdentity(BOOT, 100, 200); }
        @Override public boolean initialize() { if (initialized) return false; initialized = true; return true; }
        @Override public byte[] readCurrent() throws IOException { return Files.readAllBytes(directory.resolve("current")); }

        @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
            try (final var children = Files.list(directory)) {
                for (final var p : children.toList()) {
                    final var name = p.getFileName().toString();
                    if (name.startsWith("payload-")) {
                        final long id = Long.parseLong(name.substring("payload-".length()));
                        if (!allocations.contains(id)) throw new IOException("Unknown payload " + name);
                    }
                }
            }
        }

        @Override public State reconcile(Generation old, ProcessIdentity current) throws IOException {
            final var observed = new HashMap<Long, OwnedContentRecovery.FileState>();
            final var buf = new byte[32768];
            try (final var children = Files.list(directory)) {
                for (final var p : children.toList()) {
                    final var name = p.getFileName().toString();
                    if (name.startsWith("payload-")) {
                        final long id = Long.parseLong(name.substring("payload-".length()));
                        final var digest = sha256();
                        long size = 0;
                        try (final var in = Files.newInputStream(p)) {
                            int n;
                            while ((n = in.read(buf)) != -1) { digest.update(buf, 0, n); size += n; }
                        }
                        observed.put(id, new OwnedContentRecovery.FileState(1L, id, size, digest.digest()));
                    }
                }
            }
            Files.deleteIfExists(directory.resolve("next"));
            return OwnedContentRecovery.plan(old, observed);
        }

        @Override public void requireFileSpace(long maximum) throws IOException {
            fileSpaceChecks.incrementAndGet();
            if (failFileSpace || maximum > availableBytes) throw new IOException("Insufficient file space");
        }

        @Override public void requireArchiveSpace(long outstanding) throws IOException {
            archiveSpaceChecks.incrementAndGet();
            maxArchiveSpaceRequested.accumulateAndGet(outstanding, Math::max);
            if (outstanding > availableBytes) throw new IOException("Insufficient archive disk space");
        }

        @Override public OwnedContentStore.Handle createNext() throws IOException {
            Files.deleteIfExists(directory.resolve("next"));
            return openWrite(directory.resolve("next"), 0, false);
        }

        @Override public void replaceCurrent() throws IOException {
            Files.move(directory.resolve("next"), directory.resolve("current"),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            final var hook = onJournalReplace;
            if (hook != null) hook.run();
        }

        @Override public void forceDirectory() throws IOException {
            try (final var d = FileChannel.open(directory, StandardOpenOption.READ)) { d.force(true); }
        }

        @Override public OwnedContentStore.Handle createPayload(long id) throws IOException {
            return openWrite(payload(id), id, true);
        }

        private OwnedContentStore.Handle openWrite(Path path, long id, boolean payload) throws IOException {
            final var channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            synchronized (handles) { handles.add(channel); }
            return new OwnedContentStore.Handle() {
                @Override public int write(byte[] bytes, int offset, int length) throws IOException {
                    final int n = channel.write(ByteBuffer.wrap(bytes, offset, length));
                    if (payload) {
                        final var hook = onPayloadWrite;
                        if (hook != null) hook.onIo(id, n);
                    }
                    return n;
                }
                @Override public long[] identity() { return new long[]{1L, id}; }
                @Override public void force() throws IOException { channel.force(true); }
                @Override public void close() throws IOException { channel.close(); }
            };
        }

        @Override public OwnedContentStore.ReadHandle openPayload(long id) throws IOException {
            final var path = payload(id);
            final var hook = onReopen;
            if (hook != null) hook.onReopen(id, path);
            final var channel = FileChannel.open(path, StandardOpenOption.READ);
            synchronized (handles) { handles.add(channel); }
            return new OwnedContentStore.ReadHandle() {
                @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                    final int n = Math.max(0, channel.read(ByteBuffer.wrap(bytes, offset, length)));
                    final var readHook = onPayloadRead;
                    if (readHook != null && n > 0) readHook.onIo(id, n);
                    return n;
                }
                @Override public long[] identity() throws IOException { return new long[]{1L, id, channel.size()}; }
                @Override public void close() throws IOException { channel.close(); }
            };
        }

        @Override public void removePayload(long id, long[] identity, long maximum) throws IOException {
            final var before = onBeforeRemove;
            if (before != null) before.onId(id);
            if (failRemove) throw new IOException("Simulated remove failure");
            final var path = payload(id);
            if (identity == null) {
                if (Files.exists(path)) throw new IOException("Unexpected payload file for scratch " + id);
                return;
            }
            if (identity.length != 2 || identity[0] != 1L || identity[1] != id || !Files.exists(path) || Files.size(path) > maximum)
                throw new IOException("Removal identity/length failure for " + id);
            Files.delete(path);
            final var after = onAfterRemove;
            if (after != null) after.onId(id);
        }

        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(Worker pending) throws IOException {
            final var durable = current().state.worker;
            if (durable == null || durable.id != pending.id || durable.inboundStage != InboundStage.CONTROL)
                throw new IOException("Inbound control not durable before auth");
            return new OwnedContentStore.WorkerIdentity(
                    pending.job, pending.boot, UUID.randomUUID(), pending.operation, pending.generation, 300, 400);
        }

        @Override public void proveWorkerRetirement(Worker worker, ProcessIdentity current) { }

        @Override public void close() throws IOException {
            synchronized (handles) {
                for (final var c : handles) if (c.isOpen()) c.close();
            }
            if (Files.exists(directory)) {
                try (final var children = Files.list(directory)) {
                    for (final var p : children.toList()) Files.deleteIfExists(p);
                }
                Files.deleteIfExists(directory);
            }
        }
    }
}
