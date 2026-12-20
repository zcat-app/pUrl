package crypto.crab.app.purl.model;

import org.junit.Test;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Pure accounting/ownership fixtures. No filesystem, scanner or process-retirement proof. */
public class OwnedContentLedgerTest {
    private static final long MIB = 1024L * 1024;

    @Test public void reservationPrecedesWriteAndActualPlusUnusedIsChargedOnce() {
        final var ledger = new OwnedContentLedger();
        final var allocation = ledger.reserve(operation(ledger), Kind.RECEIVED_BYTES, 16 * MIB);
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        final var writer = ledger.writer(allocation);
        final var write = ledger.beginWrite(writer, 8 * MIB);
        assertFalse(ledger.usage(allocation).actualKnown);
        refuse(Reason.BUSY, () -> ledger.beginWrite(writer, 1));
        write.completed(3 * MIB); write.close();
        assertTrue(ledger.usage(allocation).actualKnown);
        assertEquals(3 * MIB, ledger.usage(allocation).actualBytes);
        assertEquals(13 * MIB, ledger.usage(allocation).remainingCapacity);
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        refuse(Reason.BUSY, () -> ledger.sealAccounting(allocation));
        writer.close(); ledger.sealAccounting(allocation); ledger.sealAccounting(allocation);
        assertEquals(3 * MIB, ledger.status().pendingBytes);
        assertEquals(0, ledger.usage(allocation).remainingCapacity);
        refuse(Reason.STALE, () -> ledger.writer(allocation));
        refuse(Reason.INVALID, () -> ledger.accountRetained(allocation));
    }

    @Test public void everyContentClassUsesTheSamePendingCapWithoutEviction() {
        final var ledger = new OwnedContentLedger();
        final var genericKinds = java.util.Arrays.stream(Kind.values())
                .filter(kind -> kind != Kind.ARCHIVE_TEMPORARY
                        && kind != Kind.TRANSFER_SCRATCH && kind != Kind.INBOUND_WORKSPACE
                        && kind != Kind.INBOUND_QUARANTINE).toList();
        refuse(Reason.INVALID, () -> ledger.reserve(operation(ledger), Kind.TRANSFER_SCRATCH, 1));
        refuse(Reason.INVALID, () -> ledger.reserve(operation(ledger), Kind.INBOUND_WORKSPACE, 1));
        refuse(Reason.INVALID, () -> ledger.reserve(operation(ledger), Kind.INBOUND_QUARANTINE, 1));
        refuse(Reason.INVALID, () -> ledger.reserve(operation(ledger), Kind.ARCHIVE_TEMPORARY, 1));
        final var all = new ArrayList<Allocation>();
        for (final var kind : genericKinds) all.add(ledger.reserve(operation(ledger), kind, MIB));
        final long initial = genericKinds.size() * MIB;
        assertEquals(initial, ledger.status().pendingBytes);
        final var remainder = ledger.reserve(operation(ledger), Kind.SCANNER_SCRATCH, 64 * MIB - initial);
        assertEquals(64 * MIB, ledger.status().pendingBytes);
        for (final var kind : genericKinds) refuse(Reason.LIMIT, () -> ledger.reserve(operation(ledger), kind, 1));
        refuse(Reason.INVALID, () -> ledger.reserve(operation(ledger), Kind.TRANSFER_SCRATCH, 1));
        assertEquals(all.size() + 1, ledger.status().allocations);
        assertEquals(64 * MIB - initial, ledger.usage(remainder).chargedBytes);
        assertEquals(MIB, ledger.status().thumbnailBytes);
    }

    @Test public void itemAndArithmeticBoundsRefuseBeforeChangingAnyCharge() {
        for (final var kind : new Kind[]{Kind.SELECTED_POST, Kind.RAW_PAGE, Kind.RECEIVED_BYTES,
                Kind.EXPORT_COPY, Kind.TRANSFER_COPY}) {
            final var ledger = new OwnedContentLedger(); final var op = operation(ledger);
            ledger.reserve(op, kind, 16 * MIB);
            refuse(Reason.LIMIT, () -> ledger.reserve(op, kind, payloadLimit(kind) + 1));
            refuse(Reason.LIMIT, () -> ledger.reserve(op, kind, Long.MAX_VALUE));
            refuse(Reason.INVALID, () -> ledger.reserve(op, kind, Long.MIN_VALUE));
            refuse(Reason.INVALID, () -> ledger.reserve(op, kind, 0));
            refuse(Reason.INVALID, () -> ledger.reserve(op, null, 1));
            assertEquals(16 * MIB, ledger.status().pendingBytes);
            assertEquals(1, ledger.status().allocations);
        }
        final var ledger = new OwnedContentLedger();
        final var allocation = ledger.reserve(operation(ledger), Kind.METADATA, 7);
        final var writer = ledger.writer(allocation);
        refuse(Reason.LIMIT, () -> ledger.beginWrite(writer, Long.MAX_VALUE));
        final var write = ledger.beginWrite(writer, 7);
        refuse(Reason.INVALID, () -> write.completed(Long.MAX_VALUE));
        refuse(Reason.INVALID, () -> write.completed(-1));
        assertEquals(0, ledger.usage(allocation).actualBytes);
        write.completed(7);
        refuse(Reason.STALE, () -> write.completed(7));
        refuse(Reason.LIMIT, () -> ledger.beginWrite(writer, 1));
        writer.close(); ledger.sealAccounting(allocation);
        assertEquals(7, ledger.status().pendingBytes);
    }

    @Test public void thumbnailSubcapIsAlsoPartOfCommonPendingAccounting() {
        final var ledger = new OwnedContentLedger();
        ledger.reserve(operation(ledger), Kind.SCANNER_SCRATCH, 56 * MIB);
        final var thumb = ledger.reserve(operation(ledger), Kind.THUMBNAIL, 8 * MIB);
        assertEquals(64 * MIB, ledger.status().pendingBytes);
        assertEquals(8 * MIB, ledger.status().thumbnailBytes);
        refuse(Reason.LIMIT, () -> ledger.reserve(operation(ledger), Kind.THUMBNAIL, 1));
        final var writer = ledger.writer(thumb);
        ledger.beginWrite(writer, MIB).completed(MIB); writer.close(); ledger.sealAccounting(thumb);
        assertEquals(57 * MIB, ledger.status().pendingBytes);
        assertEquals(MIB, ledger.status().thumbnailBytes);
        refuse(Reason.INVALID, () -> ledger.accountRetained(thumb));
        ledger.discard(thumb);
        try (final var failed = ledger.beginCleanup(thumb)) { /* Simulated failed physical cleanup. */ }
        assertEquals(MIB, ledger.status().thumbnailBytes);
        ledger.beginCleanup(thumb).removed();
        assertEquals(0, ledger.status().thumbnailBytes);
        assertEquals(56 * MIB, ledger.status().pendingBytes);
    }

    @Test public void cancelledInFlightWriteAccountsLateBytesButCannotAdvanceOrReleaseEarly() {
        final var ledger = new OwnedContentLedger(); final var op = operation(ledger);
        final var allocation = ledger.reserve(op, Kind.SELECTED_POST, 16 * MIB);
        final var writer = ledger.writer(allocation); final var write = ledger.beginWrite(writer, 12 * MIB);
        ledger.cancel(op); ledger.cancel(op);
        refuse(Reason.STALE, writer::checkCurrent);
        refuse(Reason.STALE, () -> ledger.beginWrite(writer, 1));
        refuse(Reason.BUSY, writer::close);
        refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
        write.completed(9 * MIB); writer.close(); writer.close();
        assertEquals(9 * MIB, ledger.usage(allocation).actualBytes);
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        refuse(Reason.STALE, () -> ledger.sealAccounting(allocation));
        refuse(Reason.STALE, () -> ledger.accountRetained(allocation));
        final var failed = ledger.beginCleanup(allocation); failed.close();
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        assertEquals(1, ledger.status().failedCleanups);
        ledger.beginCleanup(allocation).removed();
        assertEquals(0, ledger.status().pendingBytes);
        assertEquals(0, ledger.status().allocations);
    }

    @Test public void unknownPartialWriteKeepsMaximumUntilAllScopesAndCleanupFinish() {
        final var ledger = new OwnedContentLedger();
        final var allocation = ledger.reserve(operation(ledger), Kind.RAW_PAGE, 100);
        final var writer = ledger.writer(allocation);
        final var callback = ledger.callback(writer);
        final var write = ledger.beginWrite(writer, 100);
        write.close(); write.close(); // Actual write may have partially failed; count is unknown.
        assertFalse(ledger.usage(allocation).actualKnown);
        assertEquals(100, ledger.status().pendingBytes);
        refuse(Reason.STALE, () -> ledger.sealAccounting(allocation));
        writer.close();
        refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
        callback.close();
        ledger.beginCleanup(allocation).removed();
        assertEquals(0, ledger.status().pendingBytes);
    }

    @Test public void enteredCallbackOutlivesParentScopeAndReadDeleteWaitsForBoth() {
        final var ledger = new OwnedContentLedger(); final var produce = operation(ledger);
        final var allocation = ledger.reserve(produce, Kind.SELECTED_POST, 20);
        final var writer = ledger.writer(allocation); final var callback = ledger.callback(writer);
        ledger.beginWrite(writer, 20).completed(20); writer.close();
        refuse(Reason.BUSY, () -> ledger.sealAccounting(allocation));
        callback.close(); ledger.sealAccounting(allocation); ledger.accountRetained(allocation);
        final var reader = ledger.reader(allocation, operation(ledger));
        final var readingCallback = ledger.callback(reader);
        ledger.discard(allocation); ledger.discard(allocation);
        refuse(Reason.STALE, reader::checkCurrent);
        reader.close();
        assertEquals(20, ledger.status().keptBytes);
        assertEquals(1, ledger.status().keptItems);
        refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
        readingCallback.close();
        ledger.beginCleanup(allocation).removed();
        assertEquals(0, ledger.status().keptItems);
    }

    @Test public void accountingTransferIsAtomicAndIdempotentForOneDecision() {
        final var ledger = new OwnedContentLedger();
        final var allocation = sealed(ledger, Kind.SELECTED_POST, 100, 73);
        final var reader = ledger.reader(allocation, operation(ledger));
        refuse(Reason.BUSY, () -> ledger.accountRetained(allocation));
        assertEquals(73, ledger.status().pendingBytes); assertEquals(0, ledger.status().keptBytes);
        reader.close();
        final var identity = ledger.accountRetained(allocation);
        assertSame(identity, ledger.accountRetained(allocation));
        assertEquals(0, ledger.status().pendingBytes); assertEquals(73, ledger.status().keptBytes);
        assertEquals(1, ledger.status().keptItems);
        ledger.discard(allocation);
        refuse(Reason.STALE, () -> ledger.accountRetained(allocation));
        assertEquals(73, ledger.status().keptBytes);
    }

    @Test public void fullKeptBytesRefuseWithoutEvictionAndTombstoneKeepsCapacityCharged() {
        final var ledger = new OwnedContentLedger(); final var kept = new ArrayList<Allocation>();
        for (int i = 0; i < 16; i++) {
            final var allocation = sealed(ledger, Kind.RAW_PAGE, 16 * MIB, 16 * MIB);
            ledger.accountRetained(allocation); kept.add(allocation);
        }
        final var waiting = sealed(ledger, Kind.SELECTED_POST, 16 * MIB, 16 * MIB);
        refuse(Reason.LIMIT, () -> ledger.accountRetained(waiting));
        assertEquals(256 * MIB, ledger.status().keptBytes);
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        ledger.discard(kept.get(0));
        final var failed = ledger.beginCleanup(kept.get(0)); failed.close();
        refuse(Reason.LIMIT, () -> ledger.accountRetained(waiting));
        assertEquals(16, ledger.status().keptItems);
        ledger.beginCleanup(kept.get(0)).removed(); ledger.accountRetained(waiting);
        assertEquals(256 * MIB, ledger.status().keptBytes);
        assertEquals(0, ledger.status().pendingBytes);
        assertEquals(16, ledger.status().keptItems);
    }

    @Test public void keptCountLimitIsIndependentFromBytesAndRepeatedCallsNeverDuplicate() {
        final var ledger = new OwnedContentLedger();
        for (int i = 0; i < 128; i++) {
            final var item = sealed(ledger, Kind.SELECTED_POST, 1, 1);
            final var receipt = ledger.accountRetained(item);
            assertSame(receipt, ledger.accountRetained(item));
        }
        final var excess = sealed(ledger, Kind.SELECTED_POST, 1, 1);
        refuse(Reason.LIMIT, () -> ledger.accountRetained(excess));
        assertEquals(128, ledger.status().keptItems);
        assertEquals(128, ledger.status().keptBytes);
        assertEquals(1, ledger.status().pendingBytes);
    }

    @Test public void tokensFromAnotherLedgerAndClosedScopesNeverGrantAuthority() {
        final var one = new OwnedContentLedger(); final var two = new OwnedContentLedger();
        final var op = operation(one); final var allocation = one.reserve(op, Kind.METADATA, 4);
        final var writer = one.writer(allocation);
        refuse(Reason.STALE, () -> two.operation(one.epoch()));
        refuse(Reason.STALE, () -> two.reserve(op, Kind.METADATA, 1));
        refuse(Reason.STALE, () -> two.writer(allocation));
        refuse(Reason.STALE, () -> two.beginWrite(writer, 1));
        refuse(Reason.STALE, () -> two.cancel(op));
        refuse(Reason.STALE, () -> two.ownerLost(one.epoch()));
        writer.close(); one.sealAccounting(allocation);
        refuse(Reason.STALE, () -> one.reader(allocation, operation(two)));
        refuse(Reason.STALE, () -> one.callback(writer));
        refuse(Reason.STALE, () -> one.beginWrite(writer, 1));
        assertEquals(0, two.status().pendingBytes);
        assertEquals(0, one.status().pendingBytes);
    }

    @Test public void scopeRolesDoNotPermitReadingUnsealedBytesOrWritingThroughAReader() {
        final var ledger = new OwnedContentLedger(); final var op = operation(ledger);
        final var item = ledger.reserve(op, Kind.RAW_PAGE, 8);
        refuse(Reason.STALE, () -> ledger.reader(item, op));
        final var writer = ledger.writer(item); final var callback = ledger.callback(writer);
        refuse(Reason.INVALID, () -> ledger.beginWrite(callback, 1));
        refuse(Reason.INVALID, () -> ledger.callback(callback));
        ledger.beginWrite(writer, 8).completed(8); writer.close(); callback.close();
        ledger.sealAccounting(item);
        final var reader = ledger.reader(item, operation(ledger));
        refuse(Reason.INVALID, () -> ledger.beginWrite(reader, 1));
        reader.close();
        assertEquals(8, ledger.status().pendingBytes);
    }

    @Test public void newGenerationFencesOldCallbacksWithoutDroppingOldReservation() {
        final var ledger = new OwnedContentLedger(); final var old = operation(ledger);
        final var allocation = ledger.reserve(old, Kind.DERIVATIVE, 32);
        final var writer = ledger.writer(allocation); final var callback = ledger.callback(writer);
        final var write = ledger.beginWrite(writer, 32);
        final var next = ledger.nextGeneration(old);
        assertEquals(2, next.generation);
        refuse(Reason.STALE, () -> ledger.nextGeneration(old));
        refuse(Reason.STALE, () -> ledger.reserve(old, Kind.DERIVATIVE, 1));
        refuse(Reason.STALE, callback::checkCurrent);
        ledger.reserve(next, Kind.DERIVATIVE, 16);
        write.completed(31); writer.close();
        assertEquals(48, ledger.status().pendingBytes);
        refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
        callback.close(); ledger.beginCleanup(allocation).removed();
        assertEquals(16, ledger.status().pendingBytes);
    }

    @Test public void cancellingAReaderActionDoesNotDiscardAKeptItem() {
        final var ledger = new OwnedContentLedger();
        final var item = sealed(ledger, Kind.RAW_PAGE, 17, 17); ledger.accountRetained(item);
        final var action = operation(ledger); final var reader = ledger.reader(item, action);
        ledger.cancel(action);
        refuse(Reason.STALE, reader::checkCurrent);
        assertFalse(ledger.usage(item).tombstone);
        reader.close();
        final var newReader = ledger.reader(item, operation(ledger)); newReader.checkCurrent(); newReader.close();
        assertEquals(17, ledger.status().keptBytes);
    }

    @Test public void ownerLossRetainsBothPoolsEvenAfterScopeOrCleanupCallbacksReturn() {
        final var ledger = new OwnedContentLedger();
        final var kept = sealed(ledger, Kind.RAW_PAGE, 13, 13); ledger.accountRetained(kept);
        final var pending = ledger.reserve(operation(ledger), Kind.RECEIVED_BYTES, 31);
        final var writer = ledger.writer(pending); final var write = ledger.beginWrite(writer, 10);
        final var retiring = ledger.reserve(operation(ledger), Kind.METADATA, 7);
        ledger.discard(retiring); final var cleanup = ledger.beginCleanup(retiring);
        ledger.ownerLost(ledger.epoch()); ledger.ownerLost(ledger.epoch());
        write.completed(9); writer.close();
        refuse(Reason.RECOVERY_BLOCKED, cleanup::removed); cleanup.close();
        refuse(Reason.RECOVERY_BLOCKED, () -> ledger.beginCleanup(pending));
        refuse(Reason.RECOVERY_BLOCKED, () -> ledger.operation(ledger.epoch()));
        assertEquals(38, ledger.status().pendingBytes); assertEquals(13, ledger.status().keptBytes);
        assertTrue(ledger.status().ownerLost); assertTrue(ledger.status().recoveryBlocked);
        assertFalse(ledger.usage(kept).tombstone);
    }

    @Test public void unknownRetirementCannotBeConvertedToFreeQuotaByClosingKnownScopes() {
        final var ledger = new OwnedContentLedger(); final var op = operation(ledger);
        final var allocation = ledger.reserve(op, Kind.SCANNER_SCRATCH, 64 * MIB);
        final var writer = ledger.writer(allocation);
        ledger.unknownRetirement(allocation); ledger.cancel(op); writer.close();
        refuse(Reason.RECOVERY_BLOCKED, () -> ledger.beginCleanup(allocation));
        refuse(Reason.RECOVERY_BLOCKED, () -> ledger.reserve(op, Kind.METADATA, 1));
        assertEquals(64 * MIB, ledger.status().pendingBytes);
        assertTrue(ledger.usage(allocation).recoveryBlocked);
    }

    @Test public void concurrentReservationsAdmitExactlyCapacityAndNoOvercommit() throws Exception {
        final var ledger = new OwnedContentLedger();
        final var ready = new CountDownLatch(8); final var start = new CountDownLatch(1);
        final var admitted = new AtomicInteger(); final var limited = new AtomicInteger();
        final var failure = new AtomicReference<Throwable>(); final var workers = new ArrayList<Thread>();
        for (int i = 0; i < 8; i++) {
            final var worker = new Thread(() -> {
                try {
                    final var op = operation(ledger); ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    try { ledger.reserve(op, Kind.RECEIVED_BYTES, 16 * MIB); admitted.incrementAndGet(); }
                    catch (Refused refused) { assertEquals(Reason.LIMIT, refused.reason); limited.incrementAndGet(); }
                } catch (Throwable problem) { failure.compareAndSet(null, problem); }
            }, "content-reservation-fixture");
            workers.add(worker); worker.start();
        }
        try { assertTrue(ready.await(5, TimeUnit.SECONDS)); }
        finally { start.countDown(); for (final var worker : workers) worker.join(5000); }
        for (final var worker : workers) assertFalse(worker.isAlive());
        assertNull(failure.get()); assertEquals(4, admitted.get()); assertEquals(4, limited.get());
        assertEquals(64 * MIB, ledger.status().pendingBytes); assertEquals(4, ledger.status().allocations);
    }

    @Test public void heldCooperativeActorMustExitBeforeCleanupCanReleaseQuota() throws Exception {
        final var ledger = new OwnedContentLedger(); final var op = operation(ledger);
        final var allocation = ledger.reserve(op, Kind.RECEIVED_BYTES, 16 * MIB);
        final var writer = ledger.writer(allocation);
        final var callback = ledger.callback(writer);
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var failure = new AtomicReference<Throwable>();
        final var worker = new Thread(() -> {
            try {
                entered.countDown();
                assertTrue(release.await(5, TimeUnit.SECONDS));
                refuse(Reason.STALE, callback::checkCurrent);
            } catch (Throwable problem) { failure.compareAndSet(null, problem); }
            finally { callback.close(); }
        }, "content-held-callback-fixture");
        worker.start();
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            ledger.cancel(op); writer.close();
            assertTrue(worker.isAlive());
            assertEquals(1, ledger.status().scopes);
            refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
            assertEquals(16 * MIB, ledger.status().pendingBytes);
        } finally { release.countDown(); worker.join(5000); }
        assertFalse(worker.isAlive()); assertNull(failure.get());
        assertEquals(0, ledger.status().scopes);
        assertEquals(16 * MIB, ledger.status().pendingBytes);
        ledger.beginCleanup(allocation).removed();
        assertEquals(0, ledger.status().pendingBytes);
    }

    @Test public void zeroByteSealsAndReaderTokensStillHaveFiniteMetadataAdmission() {
        final var ledger = new OwnedContentLedger(); Allocation first = null;
        for (int i = 0; i < ALLOCATION_LIMIT; i++) {
            final var item = sealed(ledger, Kind.RECEIVED_BYTES, 1, 0);
            if (first == null) first = item;
        }
        assertEquals(0, ledger.status().pendingBytes);
        refuse(Reason.LIMIT, () -> ledger.reserve(operation(ledger), Kind.RECEIVED_BYTES, 1));
        final Allocation source = first;
        final var scopes = new ArrayList<Scope>();
        for (int i = 0; i < SCOPE_LIMIT; i++) scopes.add(ledger.reader(source, operation(ledger)));
        refuse(Reason.LIMIT, () -> ledger.reader(source, operation(ledger)));
        scopes.get(0).close(); scopes.get(0).close();
        final var replacement = ledger.reader(source, operation(ledger));
        assertEquals(SCOPE_LIMIT, ledger.status().scopes);
        replacement.close(); for (final var scope : scopes) scope.close();
        assertEquals(0, ledger.status().scopes);
    }

    @Test public void failedAndStaleCleanupTicketsCannotDoubleReleaseCharges() {
        final var ledger = new OwnedContentLedger();
        final var allocation = ledger.reserve(operation(ledger), Kind.METADATA, 19);
        ledger.discard(allocation);
        final var first = ledger.beginCleanup(allocation);
        refuse(Reason.BUSY, () -> ledger.beginCleanup(allocation));
        first.close(); first.close();
        final var second = ledger.beginCleanup(allocation);
        refuse(Reason.STALE, first::removed);
        assertEquals(19, ledger.status().pendingBytes);
        second.removed(); second.close();
        refuse(Reason.STALE, second::removed);
        refuse(Reason.STALE, () -> ledger.usage(allocation));
        assertEquals(0, ledger.status().pendingBytes);
    }

    private static Operation operation(OwnedContentLedger ledger) { return ledger.operation(ledger.epoch()); }
    private static Allocation sealed(OwnedContentLedger ledger, Kind kind, long maximum, long actual) {
        final var allocation = ledger.reserve(operation(ledger), kind, maximum);
        final var writer = ledger.writer(allocation);
        if (actual > 0) ledger.beginWrite(writer, actual).completed(actual);
        writer.close(); ledger.sealAccounting(allocation);
        return allocation;
    }
    private static void refuse(Reason reason, Runnable action) {
        assertEquals(reason, assertThrows(Refused.class, action::run).reason);
    }
}
