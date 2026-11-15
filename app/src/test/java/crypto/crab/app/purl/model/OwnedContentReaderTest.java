package crypto.crab.app.purl.model;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Byte-backed adapter/journal failures. No Android descriptor, crash, decoder or scanner proof. */
public class OwnedContentReaderTest {
    @Test public void directIdentityChecksCoverShortReadsAndChangedInodeWithoutSnapshotArrays() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4});
        f.disk.directIdentity = true; f.disk.shortRead = 1;
        final var reader = f.store.reader(f.allocation, f.store.operation());
        final var buffer = new byte[4];
        assertEquals(4, reader.readFullyInto(0, buffer, 0, 4));
        assertArrayEquals(new byte[]{1, 2, 3, 4}, buffer);
        assertEquals(0, f.disk.identitySnapshots); assertTrue(f.disk.identityChecks >= 5);
        f.disk.node(f.allocation).inode++;
        assertThrows(IOException.class, reader::finish);
        assertEquals(0, f.disk.identitySnapshots); f.assertBlockedClosed();
    }
    @Test public void fullReplyCoalescesShortReadsWithoutPaddingOrAnEarlyEofReceipt() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4, 5}); f.disk.shortRead = 2;
        final var reader = f.store.reader(f.allocation, f.store.operation());
        final var buffer = new byte[]{99, 99, 99, 99, 99, 99};
        assertEquals(4, reader.readFullyInto(0, buffer, 1, 4));
        assertArrayEquals(new byte[]{99, 1, 2, 3, 4, 99}, buffer);
        assertEquals(2, f.disk.readCalls); assertEquals(4, reader.offset());
        assertEquals(1, reader.readFullyInto(4, buffer, 1, 4));
        assertArrayEquals(new byte[]{99, 5, 2, 3, 4, 99}, buffer);
        assertEquals(0, reader.readFullyInto(5, buffer, 1, 4));
        assertEquals(3, f.disk.readCalls); assertEquals(1, f.store.status().scopes);
        assertEquals(1, f.disk.node(f.allocation).handles);
        assertArrayEquals(OwnedContentJournal.sha256().digest(f.source), reader.finish().sha256());
        assertEquals(4, f.disk.readCalls); assertEquals(1, f.disk.closeCalls);
        assertEquals(0, f.store.status().scopes); assertEquals(f.source.length, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void fullRepliesHonorMaximumChunksAndArbitrarySmallerRequests() throws Exception {
        final var source = new byte[READ_LIMIT() + 17];
        for (int i = 0; i < source.length; i++) source[i] = (byte) i;
        final var f = new Fixture(source); f.disk.shortRead = 7;
        final var reader = f.store.reader(f.allocation, f.store.operation());
        final var buffer = new byte[READ_LIMIT() + 2]; Arrays.fill(buffer, (byte) 99);
        assertEquals(READ_LIMIT(), reader.readFullyInto(0, buffer, 1, READ_LIMIT()));
        assertArrayEquals(Arrays.copyOf(source, READ_LIMIT()), Arrays.copyOfRange(buffer, 1, READ_LIMIT() + 1));
        assertEquals(99, buffer[0]); assertEquals(99, buffer[buffer.length - 1]);
        assertEquals(READ_LIMIT(), f.disk.maximumRead);
        assertEquals(1, reader.readFullyInto(READ_LIMIT(), buffer, 1, 1));
        assertEquals(source[READ_LIMIT()], buffer[1]);
        assertEquals(3, reader.readFullyInto(READ_LIMIT() + 1, buffer, 1, 3));
        assertArrayEquals(Arrays.copyOfRange(source, READ_LIMIT() + 1, READ_LIMIT() + 4), Arrays.copyOfRange(buffer, 1, 4));
        assertEquals(13, reader.readFullyInto(READ_LIMIT() + 4, buffer, 1, READ_LIMIT()));
        assertArrayEquals(Arrays.copyOfRange(source, READ_LIMIT() + 4, source.length), Arrays.copyOfRange(buffer, 1, 14));
        assertEquals(0, reader.readFullyInto(source.length, buffer, 1, READ_LIMIT()));
        assertArrayEquals(OwnedContentJournal.sha256().digest(source), reader.finish().sha256());
    }
    @Test public void fullReplyValidatesBoundsAndThreadEvenAtLogicalEndBeforeIo() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        assertEquals(1, reader.readFullyInto(0, new byte[1], 0, 1));
        final var buffer = new byte[READ_LIMIT()]; final int calls = f.disk.readCalls;
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(0, buffer, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, null, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, buffer, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, buffer, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, buffer, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, buffer, 0, READ_LIMIT() + 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readFullyInto(1, buffer, buffer.length, 1));
        final var error = new AtomicReference<Throwable>();
        final var foreign = new Thread(() -> {
            try { assertThrows(IllegalStateException.class, () -> reader.readFullyInto(1, buffer, 0, 1)); }
            catch (Throwable failure) { error.set(failure); }
        });
        foreign.start(); foreign.join(5000); assertFalse(foreign.isAlive()); assertNull(error.get());
        assertEquals(calls, f.disk.readCalls); assertEquals(0, reader.readFullyInto(1, buffer, 0, 1));
        assertEquals(calls, f.disk.readCalls); reader.finish();
    }
    @Test public void fullReplyLaterPhysicalFailureKeepsActualProgressAndExactOwner() throws Exception {
        for (String failure : new String[]{"inode", "zero", "io", "count"}) {
            final var f = new Fixture(new byte[]{1, 2, 3, 4}); f.disk.shortRead = 2;
            final var reader = f.store.reader(f.allocation, f.store.operation());
            f.disk.onRead = () -> {
                if (failure.equals("inode")) f.disk.node(f.allocation).inode++;
                if (failure.equals("zero")) f.disk.prematureEof = true;
                if (failure.equals("io")) f.disk.ioFailure = true;
                if (failure.equals("count")) f.disk.invalidCount = true;
            };
            final var buffer = new byte[]{99, 99, 99, 99};
            assertThrows(IOException.class, () -> reader.readFullyInto(0, buffer, 0, 4));
            assertArrayEquals(new byte[]{1, 2, 99, 99}, buffer);
            assertEquals(2, reader.offset()); assertEquals(failure.equals("inode") ? 1 : 2, f.disk.readCalls);
            assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
            assertEquals(4, f.store.usage(f.allocation).chargedBytes); assertEquals(0, f.disk.closeCalls);
            final int calls = f.disk.readCalls;
            assertThrows(IOException.class, () -> reader.readFullyInto(2, buffer, 0, 2));
            assertEquals(calls, f.disk.readCalls); reader.close(); f.assertBlockedClosed();
        }
    }
    @Test public void fullReplyCancellationInsideLaterPhysicalReadCannotReturnItsPrefix() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4, 5, 6}); f.disk.shortRead = 2;
        final var action = f.store.operation(); final var reader = f.store.reader(f.allocation, action);
        f.disk.onRead = () -> { if (f.disk.readCalls == 2) f.store.cancel(action); };
        final var buffer = new byte[]{99, 99, 99, 99, 99, 99};
        refuse(Reason.STALE, () -> reader.readFullyInto(0, buffer, 0, 6));
        assertArrayEquals(new byte[]{1, 2, 3, 4, 99, 99}, buffer); // Private I/O facts, never a successful reply.
        assertEquals(4, reader.offset()); assertEquals(2, f.disk.readCalls);
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
        assertEquals(6, f.store.usage(f.allocation).chargedBytes); assertEquals(0, f.disk.closeCalls);
        refuse(Reason.STALE, () -> reader.readFullyInto(4, buffer, 0, 2)); assertEquals(2, f.disk.readCalls);
        reader.close(); assertEquals(1, f.disk.closeCalls); assertEquals(0, f.store.status().scopes);
        assertEquals(0, f.disk.node(f.allocation).handles); assertEquals(6, f.store.usage(f.allocation).chargedBytes);
        assertThrows(IOException.class, reader::finish);
    }
    @Test public void reusableBufferHandlesPartialReadsWithoutReturningNewPayloadArrays() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4, 5}); f.disk.shortRead = 2;
        final var reader = f.store.reader(f.allocation, f.store.operation());
        final var buffer = new byte[]{99, 99, 99, 99, 99, 99};
        assertEquals(2, reader.readInto(0, buffer, 1, 4));
        assertArrayEquals(new byte[]{99, 1, 2, 99, 99, 99}, buffer);
        assertEquals(2, reader.readInto(2, buffer, 1, 4));
        assertArrayEquals(new byte[]{99, 3, 4, 99, 99, 99}, buffer);
        assertEquals(1, reader.readInto(4, buffer, 1, 4));
        assertArrayEquals(new byte[]{99, 5, 4, 99, 99, 99}, buffer);
        assertEquals(0, reader.readInto(5, buffer, 1, 4));
        assertEquals(3, f.disk.readCalls); // readInto's empty result is not the actual EOF receipt.
        assertArrayEquals(OwnedContentJournal.sha256().digest(f.source), reader.finish().sha256());
        assertEquals(4, f.disk.readCalls); assertEquals(0, f.store.status().scopes);
        assertEquals(f.source.length, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void reusableBufferBoundsFailBeforeIoAndMutationDoesNotChangeHashedBytes() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        final var buffer = new byte[READ_LIMIT() + 1];
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(1, buffer, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(0, null, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(0, buffer, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(0, buffer, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(0, buffer, 0, READ_LIMIT() + 1));
        assertThrows(IllegalArgumentException.class, () -> reader.readInto(0, buffer, buffer.length, 1));
        assertEquals(0, f.disk.readCalls);
        assertEquals(2, reader.readInto(0, buffer, 1, READ_LIMIT())); buffer[1] = 88;
        assertArrayEquals(OwnedContentJournal.sha256().digest(f.source), reader.finish().sha256());
        assertEquals(1, f.disk.node(f.allocation).bytes[0]);
    }
    @Test public void reusableBufferIntegrityFailuresRemainPinnedUntilExplicitClose() throws Exception {
        for (String failure : new String[]{"inode", "zero", "io", "count"}) {
            final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
            if (failure.equals("inode")) f.disk.node(f.allocation).inode++;
            if (failure.equals("zero")) f.disk.prematureEof = true;
            if (failure.equals("io")) f.disk.ioFailure = true;
            if (failure.equals("count")) f.disk.invalidCount = true;
            assertThrows(IOException.class, () -> reader.readInto(0, new byte[2], 0, 2));
            assertEquals(0, reader.offset()); assertEquals(1, f.store.status().scopes);
            assertEquals(1, f.disk.node(f.allocation).handles); reader.close(); f.assertBlockedClosed();
        }
    }
    @Test public void reusableBufferReadAndVerifiedCloseStayOnTheirCreatingThread() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        final var error = new AtomicReference<Throwable>();
        final var foreign = new Thread(() -> {
            try {
                assertThrows(IllegalStateException.class, () -> reader.readInto(0, new byte[1], 0, 1));
                assertThrows(IllegalStateException.class, reader::finish);
            } catch (Throwable failure) { error.set(failure); }
        });
        foreign.start(); foreign.join(5000); assertFalse(foreign.isAlive()); assertNull(error.get());
        assertEquals(0, f.disk.readCalls); reader.close();
    }
    @Test public void reusableBufferCancelledReadRetainsSourceAndCanNeverVerify() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action); reader.readInto(0, new byte[2], 0, 1);
        f.store.cancel(action);
        refuse(Reason.STALE, () -> reader.readInto(1, new byte[1], 0, 1));
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
        refuse(Reason.STALE, reader::finish); assertEquals(0, f.store.status().scopes);
        assertEquals(2, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void reusableBufferCancellationInsideAdmittedReadFencesItsLateBytes() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action);
        f.disk.onRead = () -> f.store.cancel(action);
        final var buffer = new byte[2];
        refuse(Reason.STALE, () -> reader.readInto(0, buffer, 0, 2));
        assertArrayEquals(f.source, buffer); // Actual returned adapter bytes stay private and unauthorized.
        assertEquals(2, reader.offset()); assertEquals(1, f.store.status().scopes);
        assertEquals(1, f.disk.node(f.allocation).handles); assertEquals(2, f.store.usage(f.allocation).chargedBytes);
        reader.close(); assertEquals(0, f.store.status().scopes); assertFalse(f.store.status().recoveryBlocked);
    }
    @Test public void reusableBufferSameLengthMutationAndSurplusCannotVerify() throws Exception {
        for (boolean surplus : new boolean[]{false, true}) {
            final var f = new Fixture(new byte[]{1, 2});
            if (!surplus) f.disk.node(f.allocation).bytes[1] ^= 1;
            final var reader = f.store.reader(f.allocation, f.store.operation());
            assertEquals(2, reader.readInto(0, new byte[2], 0, 2)); f.disk.surplus = surplus;
            assertThrows(IOException.class, reader::finish); f.assertBlockedClosed();
        }
    }
    @Test public void reusableBufferFailedPhysicalCloseNeverMintsOrRetriesReceipt() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.readInto(0, new byte[2], 0, 2); f.disk.failClose = true;
        assertThrows(IOException.class, reader::finish); assertEquals(1, f.disk.closeCalls);
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
        assertEquals(2, f.store.usage(f.allocation).chargedBytes);
        assertThrows(IOException.class, reader::close); assertEquals(1, f.disk.closeCalls);
        refuse(Reason.RECOVERY_BLOCKED, f.store::operation);
    }
    @Test public void reusableBufferCancellationWhilePhysicalCloseIsHeldCannotVerify() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action); reader.readInto(0, new byte[2], 0, 2);
        f.disk.onClose = () -> {
            assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
            f.store.cancel(action);
        };
        refuse(Reason.STALE, reader::finish); assertEquals(0, f.store.status().scopes);
        assertEquals(0, f.disk.node(f.allocation).handles); assertEquals(2, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void writeSealReopenReturnsExactBytesAndClosedDigestIdentity() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4, 5});
        final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action);
        final var output = new ByteArrayOutputStream();
        while (reader.offset() < 5) output.write(reader.read(reader.offset(), 2));
        final var receipt = reader.finish();
        assertArrayEquals(f.source, output.toByteArray());
        assertArrayEquals(OwnedContentJournal.sha256().digest(f.source), receipt.sha256());
        assertEquals(5, receipt.length()); assertEquals(f.allocation.id, receipt.allocationId());
        assertEquals(f.sourceOperation.id, receipt.sourceOperation());
        assertEquals(f.sourceOperation.generation, receipt.sourceGeneration());
        assertEquals(action.id, receipt.actionId()); assertEquals(action.generation, receipt.actionGeneration());
        assertEquals(f.snapshot().owner, receipt.ownerEpoch()); receipt.checkCurrent();
        assertEquals(0, f.disk.node(f.allocation).handles); assertEquals(0, f.store.status().scopes);
        assertEquals(0, f.snapshot().state.actors.size());
        assertEquals(OwnedContentJournal.CAPACITY + 5, f.store.status().pendingBytes);
        try (final var reopened = f.store.reader(f.allocation, f.store.operation())) {
            assertArrayEquals(f.source, reopened.read(0, READ_LIMIT())); reopened.finish();
        }
    }
    @Test public void readerActorIsDurableBeforeOpenAndUntilPhysicalClose() throws Exception {
        final var f = new Fixture(new byte[]{4, 5});
        f.disk.onOpen = () -> assertEquals(1, f.snapshotUnchecked().state.actors.size());
        f.disk.onClose = () -> {
            assertEquals(1, f.store.status().scopes);
            assertEquals(1, f.snapshotUnchecked().state.actors.size());
            assertEquals(1, f.disk.node(f.allocation).handles);
        };
        final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 2); reader.finish();
        assertEquals(0, f.snapshot().state.actors.size());
    }
    @Test public void shortReadsAccumulateOneExactDigestWithoutChangingCharge() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3, 4, 5, 6, 7}); f.disk.shortRead = 2;
        final var reader = f.store.reader(f.allocation, f.store.operation());
        final var output = new ByteArrayOutputStream();
        while (reader.offset() < f.source.length) output.write(reader.read(reader.offset(), 7));
        assertArrayEquals(f.source, output.toByteArray());
        assertArrayEquals(OwnedContentJournal.sha256().digest(f.source), reader.finish().sha256());
        assertEquals(5, f.disk.readCalls); // four positive reads and an actual EOF probe
        assertEquals(f.source.length, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void maximumChunkIsBoundedAndReturnedArraysDoNotAliasPrivateData() throws Exception {
        final var bytes = new byte[READ_LIMIT() + 3]; Arrays.fill(bytes, (byte) 7);
        final var f = new Fixture(bytes); final var reader = f.store.reader(f.allocation, f.store.operation());
        final var first = reader.read(0, READ_LIMIT()); assertEquals(READ_LIMIT(), first.length); first[0] = 99;
        assertEquals(7, f.disk.node(f.allocation).bytes[0]);
        assertEquals(3, reader.read(reader.offset(), READ_LIMIT()).length);
        final var receipt = reader.finish(); final var hash = receipt.sha256(); hash[0] ^= 1;
        assertArrayEquals(OwnedContentJournal.sha256().digest(bytes), receipt.sha256());
        assertTrue(f.disk.maximumRead <= READ_LIMIT());
    }
    @Test public void repeatedOffsetsAndInvalidBoundsCannotIssueAnAdapterRead() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3}); final var reader = f.store.reader(f.allocation, f.store.operation());
        assertThrows(IllegalArgumentException.class, () -> reader.read(1, 1));
        assertThrows(IllegalArgumentException.class, () -> reader.read(0, 0));
        assertThrows(IllegalArgumentException.class, () -> reader.read(0, READ_LIMIT() + 1));
        assertEquals(0, f.disk.readCalls); reader.read(0, 1);
        assertThrows(IllegalArgumentException.class, () -> reader.read(0, 1)); assertEquals(1, f.disk.readCalls);
        reader.close(); assertFalse(f.store.status().recoveryBlocked);
    }
    @Test public void emptySealedFileStillRequiresActualEofAndSuccessfulClose() throws Exception {
        final var f = new Fixture(new byte[0]); final var reader = f.store.reader(f.allocation, f.store.operation());
        assertEquals(0, reader.read(0, 1).length); assertEquals(0, f.disk.readCalls);
        assertArrayEquals(OwnedContentJournal.sha256().digest(new byte[0]), reader.finish().sha256());
        assertEquals(1, f.disk.readCalls); assertEquals(1, f.disk.closeCalls);
    }
    @Test public void unsealedAllocationCannotOpenAReader() throws Exception {
        final var disk = new MemoryFiles(); final var store = new OwnedContentStore(disk); final var action = store.operation();
        final var allocation = store.reserve(action, Kind.SOURCE_RASTER, 9);
        refuse(Reason.STALE, () -> store.reader(allocation, action)); assertEquals(0, disk.openCalls);
        assertEquals(OwnedContentJournal.CAPACITY + 9, store.status().pendingBytes);
    }
    @Test public void changedInodeBeforeAdmissionClosesButConservativelyFencesStorage() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); f.disk.node(f.allocation).inode++;
        assertThrows(IOException.class, () -> f.store.reader(f.allocation, f.store.operation()));
        f.assertBlockedClosed(); assertEquals(0, f.disk.readCalls);
    }
    @Test public void changedDeviceBeforeAdmissionIsRefused() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); f.disk.node(f.allocation).device++;
        assertThrows(IOException.class, () -> f.store.reader(f.allocation, f.store.operation())); f.assertBlockedClosed();
    }
    @Test public void changedLengthBeforeAdmissionCannotBeAcceptedAsShorterContent() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); f.disk.node(f.allocation).bytes = new byte[]{1};
        assertThrows(IOException.class, () -> f.store.reader(f.allocation, f.store.operation())); f.assertBlockedClosed();
    }
    @Test public void changedIdentityBetweenChunksPinsUntilCloseAndRetainsCharge() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 1); f.disk.node(f.allocation).inode++;
        assertThrows(IOException.class, () -> reader.read(1, 1));
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
        assertEquals(3, f.store.usage(f.allocation).chargedBytes); reader.close(); f.assertBlockedClosed();
    }
    @Test public void finalRepeatedStatRefusesIdentityChangeDuringEofProbe() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 2); f.disk.onEof = () -> f.disk.node(f.allocation).inode++;
        assertThrows(IOException.class, reader::finish); f.assertBlockedClosed();
    }
    @Test public void sameLengthChangedBytesFailTheFullDigestAndNeverMintReceipt() throws Exception {
        final var f = new Fixture(new byte[]{1, 2, 3}); f.disk.node(f.allocation).bytes[1] = 99;
        final var reader = f.store.reader(f.allocation, f.store.operation()); reader.read(0, 3);
        assertThrows(IOException.class, reader::finish); f.assertBlockedClosed();
        assertEquals(3, f.disk.node(f.allocation).bytes.length);
    }
    @Test public void prematureEofNeverConfirmsAndSuccessfulCloseDoesNotUnblockRecovery() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        f.disk.prematureEof = true; assertThrows(IOException.class, () -> reader.read(0, 2));
        assertEquals(0, reader.offset()); assertEquals(1, f.store.status().scopes); reader.close(); f.assertBlockedClosed();
    }
    @Test public void surplusByteAtEofRefusesReceiptEvenWithExpectedStatAndHash() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 2); f.disk.surplus = true; assertThrows(IOException.class, reader::finish); f.assertBlockedClosed();
    }
    @Test public void incompleteFinishClosesAndAllowsASeparateCurrentRead() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 1); assertThrows(IOException.class, reader::finish);
        assertEquals(0, f.store.status().scopes); assertFalse(f.store.status().recoveryBlocked);
        try (final var replacement = f.store.reader(f.allocation, f.store.operation())) {
            assertArrayEquals(f.source, replacement.read(0, 2)); replacement.finish();
        }
    }
    @Test public void failedClosePinsTheExactActorAndNeverRetriesOrReleasesCharge() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 2); f.disk.failClose = true; assertThrows(IOException.class, reader::finish);
        assertEquals(1, f.disk.closeCalls); assertEquals(1, f.disk.node(f.allocation).handles);
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.snapshot().state.actors.size());
        assertEquals(2, f.store.usage(f.allocation).chargedBytes);
        assertThrows(IOException.class, reader::close); assertEquals(1, f.disk.closeCalls);
        refuse(Reason.RECOVERY_BLOCKED, () -> f.store.cleanup(f.allocation));
        refuse(Reason.RECOVERY_BLOCKED, f.store::operation); assertTrue(f.disk.payloads.containsKey(f.allocation.id));
    }
    @Test public void cancelWhileDescriptorIsHeldPreventsNewReadsAndCleanupUntilClose() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var reader = f.store.reader(f.allocation, f.sourceOperation);
        reader.read(0, 1); f.store.cancel(f.sourceOperation);
        refuse(Reason.STALE, () -> reader.read(1, 1)); refuse(Reason.BUSY, () -> f.store.cleanup(f.allocation));
        assertEquals(1, f.disk.node(f.allocation).handles); assertEquals(2, f.store.usage(f.allocation).chargedBytes);
        reader.close(); f.store.cleanup(f.allocation);
        assertFalse(f.disk.payloads.containsKey(f.allocation.id)); assertEquals(OwnedContentJournal.CAPACITY, f.store.status().pendingBytes);
    }
    @Test public void cancellationDuringHeldCloseCannotProduceALateReceipt() throws Exception {
        final var f = new Fixture(new byte[]{1, 2}); final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action); reader.read(0, 2);
        f.disk.onClose = () -> {
            assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
            f.store.discard(f.allocation); refuse(Reason.BUSY, () -> f.store.cleanup(f.allocation)); f.store.cancel(action);
        };
        refuse(Reason.STALE, reader::finish); assertEquals(0, f.store.status().scopes);
        assertEquals(0, f.disk.node(f.allocation).handles); assertFalse(f.store.status().recoveryBlocked);
        assertEquals(2, f.store.usage(f.allocation).chargedBytes); f.store.cleanup(f.allocation);
        assertEquals(OwnedContentJournal.CAPACITY, f.store.status().pendingBytes);
    }
    @Test public void completedReceiptIsFencedByActionCancellationAndSourceDeletion() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var action = f.store.operation();
        final var reader = f.store.reader(f.allocation, action); reader.read(0, 1); final var receipt = reader.finish();
        f.store.cancel(action); refuse(Reason.STALE, receipt::checkCurrent);
        final var other = f.store.reader(f.allocation, f.store.operation()); other.read(0, 1);
        final var second = other.finish(); f.store.discard(f.allocation); refuse(Reason.STALE, second::checkCurrent);
        f.store.cleanup(f.allocation); assertFalse(f.disk.payloads.containsKey(f.allocation.id));
    }
    @Test public void ownerLossAfterReadClosesButCannotConfirm() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 1); f.store.ownerLost(); refuse(Reason.RECOVERY_BLOCKED, reader::finish);
        f.assertBlockedClosed(); assertTrue(f.store.usage(f.allocation).tombstone);
    }
    @Test public void differentThreadCannotConsumeOrRetireTheRegisteredActor() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        final var error = new AtomicReference<Throwable>();
        final var foreign = new Thread(() -> {
            try {
                assertThrows(IllegalStateException.class, () -> reader.read(0, 1));
                assertThrows(IllegalStateException.class, reader::close);
            } catch (Throwable failure) { error.set(failure); }
        }); foreign.start(); foreign.join(5000); assertFalse(foreign.isAlive());
        assertNull(error.get()); assertEquals(0, f.disk.readCalls);
        assertEquals(1, f.store.status().scopes); reader.close(); assertEquals(0, f.store.status().scopes);
    }
    @Test public void unexpectedAdapterFailureFencesAndRequiresExplicitPhysicalClose() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        f.disk.readFailure = new IllegalStateException("synthetic adapter failure");
        assertThrows(IllegalStateException.class, () -> reader.read(0, 1)); assertTrue(f.store.status().recoveryBlocked);
        assertEquals(1, f.store.status().scopes); reader.close(); f.assertBlockedClosed();
    }
    @Test public void failedAdapterOpenRetainsActorWithoutGuessingDescriptorRetirement() throws Exception {
        final var f = new Fixture(new byte[]{1}); f.disk.failOpen = true;
        assertThrows(IOException.class, () -> f.store.reader(f.allocation, f.store.operation()));
        assertTrue(f.store.status().recoveryBlocked); assertEquals(1, f.store.status().scopes);
        assertEquals(1, f.snapshot().state.actors.size()); assertEquals(1, f.store.usage(f.allocation).chargedBytes);
        refuse(Reason.RECOVERY_BLOCKED, () -> f.store.cleanup(f.allocation));
    }
    @Test public void newActionGenerationFencesBothReaderAndCompletedReceipt() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var action = f.store.operation();
        final var first = f.store.reader(f.allocation, action); first.read(0, 1); final var receipt = first.finish();
        final var held = f.store.reader(f.allocation, action); final var next = f.store.nextGeneration(action);
        refuse(Reason.STALE, receipt::checkCurrent); refuse(Reason.STALE, () -> held.read(0, 1)); held.close();
        final var current = f.store.reader(f.allocation, next); current.read(0, 1); current.finish().checkCurrent();
        assertEquals(0, f.store.status().scopes); assertEquals(1, f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void ioFailureAfterAdmissionCannotReleaseTheLiveDescriptorOrCharges() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        f.disk.ioFailure = true; assertThrows(IOException.class, () -> reader.read(0, 1));
        assertEquals(1, f.store.status().scopes); assertEquals(1, f.disk.node(f.allocation).handles);
        assertEquals(1, f.store.usage(f.allocation).chargedBytes); reader.close(); f.assertBlockedClosed();
    }
    @Test public void impossibleAdapterCountIsRefusedWithoutAdvancingOffset() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        f.disk.invalidCount = true; assertThrows(IOException.class, () -> reader.read(0, 1));
        assertEquals(0, reader.offset()); reader.close(); f.assertBlockedClosed();
    }
    @Test public void closeCheckpointFailureCannotMintReceiptAfterPhysicalClose() throws Exception {
        final var f = new Fixture(new byte[]{1}); final var reader = f.store.reader(f.allocation, f.store.operation());
        reader.read(0, 1); f.disk.onClose = () -> f.disk.failDirectory = true;
        assertThrows(OwnedContentStore.Failed.class, reader::finish);
        assertEquals(0, f.disk.node(f.allocation).handles); assertEquals(0, f.store.status().scopes);
        assertTrue(f.store.status().recoveryBlocked); assertEquals(1, f.store.usage(f.allocation).chargedBytes);
        refuse(Reason.RECOVERY_BLOCKED, () -> f.store.cleanup(f.allocation));
    }
    private static OwnedContentStore.VerifiedReader publication(Fixture f,Operation action)throws Exception {
        return f.store.verifiedReader(f.allocation,action,new byte[OwnedContentStore.SOURCE_AUTH_CHUNK],new byte[OwnedContentStore.SOURCE_AUTH_CHUNK],new byte[OwnedContentStore.SOURCE_HASH_BYTES]);
    }
    @Test public void publicationWaitsForCompleteVerifiedClosedSourceAndStreamsShortReads()throws Exception {
        final var bytes=new byte[OwnedContentStore.SOURCE_VERIFY_STEP+17];for(int n=0;n<bytes.length;n++)bytes[n]=(byte)(n*31+7);
        final var f=new Fixture(bytes);f.disk.shortRead=997;
        final var reader=publication(f,f.store.operation());final var frame=new byte[OwnedContentStore.SOURCE_AUTH_CHUNK];
        assertThrows(IOException.class,()->reader.readFullyInto(0,frame,0,1));
        reader.verifyStep(0);assertFalse(reader.ready());assertEquals(1,f.disk.openCalls);assertEquals(0,f.disk.closeCalls);
        assertThrows(IOException.class,()->reader.readFullyInto(0,frame,0,1));
        reader.verifyStep(OwnedContentStore.SOURCE_VERIFY_STEP);assertTrue(reader.ready());
        assertEquals(2,f.disk.openCalls);assertEquals(1,f.disk.closeCalls);assertEquals(1,f.disk.node(f.allocation).handles);
        final var copied=new ByteArrayOutputStream();
        for(long offset=0;offset<bytes.length;){final int count=reader.readFullyInto(offset,frame,0,(int)Math.min(frame.length,bytes.length-offset));copied.write(frame,0,count);offset+=count;}
        assertArrayEquals(bytes,copied.toByteArray());assertArrayEquals(OwnedContentJournal.sha256().digest(bytes),reader.finish().sha256());
        assertFalse(reader.ready());assertEquals(2,f.disk.closeCalls);assertEquals(0,f.disk.node(f.allocation).handles);assertEquals(0,f.store.status().scopes);
    }
    @Test public void changedStoredBytesCannotAuthorizeAnyPublicationOrReplacementReader()throws Exception {
        final var f=new Fixture(new byte[]{1,2,3});f.disk.node(f.allocation).bytes[1]=99;
        final var reader=publication(f,f.store.operation());final var output=new byte[]{77,77,77};
        assertThrows(IOException.class,()->reader.verifyStep(0));assertFalse(reader.ready());
        assertThrows(IOException.class,()->reader.readFullyInto(0,output,0,3));assertArrayEquals(new byte[]{77,77,77},output);
        assertEquals(1,f.disk.openCalls);reader.close();f.assertBlockedClosed();
    }
    @Test public void uncertainPreflightCloseCannotReopenOrAuthorizeOutput()throws Exception {
        final var f=new Fixture(new byte[]{1,2,3});final var reader=publication(f,f.store.operation());f.disk.failClose=true;
        assertThrows(IOException.class,()->reader.verifyStep(0));assertFalse(reader.ready());assertEquals(1,f.disk.openCalls);
        assertEquals(1,f.disk.closeCalls);assertEquals(1,f.disk.node(f.allocation).handles);assertTrue(f.store.status().recoveryBlocked);
        assertThrows(IOException.class,reader::close);assertEquals(1,f.disk.closeCalls);assertEquals(3,f.store.usage(f.allocation).chargedBytes);
    }
    @Test public void mutationAfterVerifiedCloseIsRefusedBeforeCopyingItsFirstChunk()throws Exception {
        final var f=new Fixture(new byte[OwnedContentStore.SOURCE_AUTH_CHUNK+1]);final var reader=publication(f,f.store.operation());
        f.disk.onClose=()->{if(f.disk.closeCalls==1)f.disk.node(f.allocation).bytes[7]=99;};
        reader.verifyStep(0);assertTrue(reader.ready());final var output=new byte[OwnedContentStore.SOURCE_AUTH_CHUNK];Arrays.fill(output,(byte)77);
        assertThrows(IOException.class,()->reader.readFullyInto(0,output,0,output.length));
        for(byte value:output)assertEquals(77,value);reader.close();f.assertBlockedClosed();
    }
    @Test public void changedLaterChunkNeverEscapesAfterAnAuthenticatedPrefix()throws Exception {
        final var bytes=new byte[2*OwnedContentStore.SOURCE_AUTH_CHUNK];Arrays.fill(bytes,(byte)7);final var f=new Fixture(bytes);
        final var reader=publication(f,f.store.operation());reader.verifyStep(0);final var output=new byte[OwnedContentStore.SOURCE_AUTH_CHUNK];
        assertEquals(output.length,reader.readFullyInto(0,output,0,output.length));for(byte value:output)assertEquals(7,value);
        f.disk.node(f.allocation).bytes[OwnedContentStore.SOURCE_AUTH_CHUNK+11]=99;Arrays.fill(output,(byte)77);
        assertThrows(IOException.class,()->reader.readFullyInto(OwnedContentStore.SOURCE_AUTH_CHUNK,output,0,output.length));
        for(byte value:output)assertEquals(77,value);reader.close();f.assertBlockedClosed();
    }
    @Test public void cancelBetweenVerificationStepsCannotPublishOrReopen()throws Exception {
        final var f=new Fixture(new byte[OwnedContentStore.SOURCE_VERIFY_STEP+1]);final var action=f.store.operation();
        final var reader=publication(f,action);reader.verifyStep(0);f.store.cancel(action);
        assertThrows(Refused.class,()->reader.verifyStep(OwnedContentStore.SOURCE_VERIFY_STEP));assertFalse(reader.ready());
        assertEquals(1,f.disk.openCalls);reader.close();assertEquals(0,f.store.status().scopes);assertEquals(0,f.disk.node(f.allocation).handles);
    }
    private static int READ_LIMIT() { return OwnedContentStore.READ_CHUNK_LIMIT; }
    private static void refuse(Reason reason, Throwing action) {
        assertEquals(reason, assertThrows(Refused.class, action::run).reason);
    }
    private interface Throwing { void run() throws Exception; }
    private static final class Fixture {
        final MemoryFiles disk = new MemoryFiles(); final OwnedContentStore store;
        final Operation sourceOperation; final Allocation allocation; final byte[] source;
        Fixture(byte[] bytes) throws Exception {
            source = bytes.clone(); store = new OwnedContentStore(disk); sourceOperation = store.operation();
            allocation = store.reserve(sourceOperation, Kind.SOURCE_RASTER, Math.max(1, bytes.length));
            try (final var writer = store.writer(allocation)) { writer.write(bytes, 0, bytes.length); }
        }
        OwnedContentJournal.Generation snapshot() throws IOException { return OwnedContentJournal.decode(disk.current); }
        OwnedContentJournal.Generation snapshotUnchecked() {
            try { return snapshot(); } catch (IOException failure) { throw new AssertionError(failure); }
        }
        void assertBlockedClosed() throws Exception {
            assertTrue(store.status().recoveryBlocked); assertEquals(source.length, store.usage(allocation).chargedBytes);
            assertEquals(0, store.status().scopes); assertEquals(0, disk.node(allocation).handles);
            assertEquals(0, snapshot().state.actors.size());
            refuse(Reason.RECOVERY_BLOCKED, () -> store.cleanup(allocation)); assertTrue(disk.payloads.containsKey(allocation.id));
        }
    }
    /** Actual mutable byte arrays and persisted journal bytes, with private handle/cursor accounting. */
    private static final class MemoryFiles implements OwnedContentStore.Files {
        final HashMap<Long, Node> payloads = new HashMap<>(); byte[] current; Node next; long inode = 10;
        int openCalls, readCalls, closeCalls, maximumRead, shortRead = Integer.MAX_VALUE;
        int identitySnapshots, identityChecks; boolean directIdentity;
        boolean prematureEof, surplus, failClose, failOpen, ioFailure, invalidCount, failDirectory; RuntimeException readFailure;
        Runnable onOpen = () -> {}, onClose = () -> {}, onEof = () -> {}, onRead = () -> {};
        Node node(Allocation allocation) { return payloads.get(allocation.id); }
        @Override public OwnedContentJournal.ProcessIdentity processIdentity() { return new OwnedContentJournal.ProcessIdentity(new UUID(1, 2), 100, 200); }
        @Override public boolean initialize() { return current == null; }
        @Override public byte[] readCurrent() { return current.clone(); }
        @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
            if (!payloads.keySet().equals(allocations)) throw new IOException("synthetic inventory mismatch");
        }
        @Override public OwnedContentStore.Handle createNext() { next = new Node(++inode); return writable(next); }
        @Override public void replaceCurrent() { current = next.bytes.clone(); next = null; }
        @Override public void forceDirectory() throws IOException { if (failDirectory) throw new IOException("synthetic directory barrier failure"); }
        @Override public OwnedContentStore.Handle createPayload(long allocation) throws IOException {
            if (payloads.containsKey(allocation)) throw new IOException("existing synthetic payload");
            final var node = new Node(++inode); payloads.put(allocation, node); return writable(node);
        }
        private OwnedContentStore.Handle writable(Node node) {
            node.handles++;
            return new OwnedContentStore.Handle() {
                boolean closed;
                @Override public int write(byte[] bytes, int offset, int length) {
                    final int old = node.bytes.length; node.bytes = Arrays.copyOf(node.bytes, old + length);
                    System.arraycopy(bytes, offset, node.bytes, old, length); return length;
                }
                @Override public long[] identity() { return new long[]{node.device, node.inode}; }
                @Override public void force() { }
                @Override public void close() { if (!closed) { closed = true; node.handles--; } }
            };
        }
        @Override public OwnedContentStore.ReadHandle openPayload(long allocation) throws IOException {
            onOpen.run(); openCalls++; if (failOpen) throw new IOException("uncertain synthetic open"); final var node = payloads.get(allocation);
            if (node == null) throw new IOException("missing synthetic payload"); node.handles++;
            return new OwnedContentStore.ReadHandle() {
                int cursor; boolean closed;
                @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                    if (closed) throw new IOException("closed synthetic reader"); readCalls++; maximumRead = Math.max(maximumRead, length);
                    if (readFailure != null) throw readFailure;
                    if (ioFailure) throw new IOException("synthetic read I/O failure");
                    if (invalidCount) return length + 1;
                    if (prematureEof) return 0;
                    if (cursor == node.bytes.length) { onEof.run(); if (surplus) { bytes[offset] = 99; return 1; } return 0; }
                    final int count = Math.min(Math.min(shortRead, length), node.bytes.length - cursor);
                    System.arraycopy(node.bytes, cursor, bytes, offset, count); cursor += count; onRead.run(); return count;
                }
                @Override public long[] identity() throws IOException {
                    identitySnapshots++;
                    if (closed || payloads.get(allocation) != node) throw new IOException("synthetic pathname changed");
                    return new long[]{node.device, node.inode, node.bytes.length};
                }
                @Override public void checkIdentity(long device, long inode, long length) throws IOException {
                    identityChecks++;
                    if (!directIdentity) { OwnedContentStore.ReadHandle.super.checkIdentity(device, inode, length); return; }
                    if (closed || payloads.get(allocation) != node || node.device != device
                            || node.inode != inode || node.bytes.length != length)
                        throw new IOException("synthetic direct identity changed");
                }
                @Override public void close() throws IOException {
                    if (closed) return; closeCalls++; onClose.run();
                    if (failClose) throw new IOException("held synthetic close"); closed = true; node.handles--;
                }
            };
        }
        @Override public void removePayload(long allocation, long[] identity, long maximum) throws IOException {
            final var node = payloads.get(allocation);
            if (node == null || identity == null || node.device != identity[0] || node.inode != identity[1]
                    || node.bytes.length > maximum || node.handles != 0) throw new IOException("synthetic removal refused");
            payloads.remove(allocation);
        }
    }
    private static final class Node {
        byte[] bytes = new byte[0]; long device = 1, inode; int handles;
        Node(long inode) { this.inode = inode; }
    }
}
