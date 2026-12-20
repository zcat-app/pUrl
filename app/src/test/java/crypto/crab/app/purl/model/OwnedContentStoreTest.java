package crypto.crab.app.purl.model;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Deterministic file-operation failures and persisted recovery. No OS death/durability claims. */
public class OwnedContentStoreTest {
    @Test public void failedFinalBatchCheckpointStillClosesOriginalGenericHandle()throws Exception {
        for(String fault:new String[]{"next.force","rename","directory.force"}) {
            final var disk=new Disk(OwnedContentJournal.CONFIG_SERVICE);final var store=new OwnedContentStore(disk,ArchiveLimits.LEGACY);
            final var file=store.reserve(store.operation(),Kind.GENERIC_FILE,1024*1024);final var writer=store.writer(file);
            writer.write(new byte[32768],0,32768);final long charged=store.status().pendingBytes;disk.fail=fault;
            assertThrows(OwnedContentStore.Failed.class,writer::close);
            assertEquals("Original payload closes even when its final journal checkpoint fails",0,disk.openPayloads());
            assertTrue(store.status().recoveryBlocked);assertEquals(charged,store.status().pendingBytes);assertFalse(store.usage(file).sealed);
            final long closes=disk.events.stream().filter("payload.close"::equals).count();assertEquals(1,closes);
            writer.close();assertEquals(closes,disk.events.stream().filter("payload.close"::equals).count());
        }
    }
    @Test public void firstAuthorityPrechargesBothMetadataGenerations() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        assertEquals(41096, OwnedContentJournal.MAX_BYTES);
        assertEquals(82192, store.status().pendingBytes);
        assertEquals(1, store.status().allocations);
        assertEquals(Arrays.asList("initialize", "next.create", "next.write", "next.force", "next.close", "rename", "directory.force"), disk.events);
        assertTrue(disk.files.get("current").bytes.length <= OwnedContentJournal.MAX_BYTES);
        assertFalse(disk.files.containsKey("next"));
        assertEquals(OwnedContentJournal.CAPACITY, snapshot(disk).state.entries.get(0).charged);
    }
    @Test public void reservationFailureNeverGrantsPayloadAuthorityOrRetriesUncertainCommit() throws Exception {
        for (final var failure : new String[]{"next.create", "next.write", "next.force", "next.close", "rename", "renamed", "directory.force"}) {
            final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
            disk.fail = failure;
            assertThrows(OwnedContentStore.Failed.class, () -> store.reserve(op, Kind.RECEIVED_BYTES, 20));
            assertTrue(store.status().recoveryBlocked); assertTrue(store.status().ownerLost);
            assertEquals(OwnedContentJournal.CAPACITY + 20, store.status().pendingBytes);
            assertEquals(0, disk.payloads());
            final int events = disk.events.size();
            refuse(Reason.RECOVERY_BLOCKED, () -> store.reserve(op, Kind.RECEIVED_BYTES, 1));
            assertEquals(events, disk.events.size());
        }
    }
    @Test public void crashAfterRenameCannotLeaveTheLiveLedgerAdmittingFurtherWork() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
        disk.crashAfterRename = true;
        assertThrows(Crash.class, () -> store.reserve(op, Kind.RAW_PAGE, 31));
        assertTrue(store.status().recoveryBlocked);
        assertEquals(OwnedContentJournal.CAPACITY + 31, snapshot(disk).state.entries.stream().mapToLong(e -> e.charged).sum());
        final var restarted = new OwnedContentStore(disk.restarted());
        assertTrue(restarted.status().recoveryBlocked); assertEquals(OwnedContentJournal.CAPACITY + 31, restarted.status().pendingBytes);
    }
    @Test public void shortWritesProduceTheExactImmutableDigestWithoutDoubleCharging() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = store.reserve(store.operation(), Kind.SELECTED_POST, 100);
        disk.shortWrites = 3;
        final byte[] source = {1, 2, 3, 4, 5, 6, 7};
        try (final var writer = store.writer(a)) { writer.write(source, 0, source.length); }
        source[0] = 99;
        final var e = entry(disk, a.id);
        assertEquals(7, e.actual); assertEquals(7, e.charged);
        assertArrayEquals(OwnedContentJournal.sha256().digest(new byte[]{1,2,3,4,5,6,7}), e.digest);
        assertArrayEquals(new byte[]{1,2,3,4,5,6,7}, disk.files.get(name(a.id)).bytes);
        assertEquals(OwnedContentJournal.CAPACITY + 7, store.status().pendingBytes);
        assertEquals(0, store.status().scopes); assertEquals(0, disk.openPayloads());
        refuse(Reason.STALE, () -> store.writer(a));
    }
    @Test public void writerScopeAndFileIdentityAreJournaledBeforeFirstPayloadByte() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = store.reserve(store.operation(), Kind.RECEIVED_BYTES, 10);
        disk.observeWrites = () -> {
            try {
                final var current = snapshot(disk); final var e = entry(disk, a.id);
                assertTrue((e.flags & 512) != 0); assertEquals(10, e.charged);
                assertEquals(1, current.state.actors.size()); assertTrue(e.pendingMaximum > 0);
            } catch (IOException error) { throw new AssertionError(error); }
        };
        try (final var writer = store.writer(a)) { writer.write(new byte[]{8}, 0, 1); }
    }
    @Test public void partialIoFailureAndFailedCloseNeverReleaseReservationOrActor() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = store.reserve(store.operation(), Kind.RECEIVED_BYTES, 100);
        final var writer = store.writer(a); disk.partialPayloadFailure = true;
        assertThrows(IOException.class, () -> writer.write(new byte[10], 0, 10));
        assertEquals(100, store.usage(a).chargedBytes); assertFalse(store.usage(a).actualKnown);
        assertTrue(store.usage(a).tombstone); assertEquals(3, disk.files.get(name(a.id)).bytes.length);
        disk.fail = "payload.close";
        assertThrows(IOException.class, writer::close);
        assertTrue(store.status().recoveryBlocked); assertEquals(1, store.status().scopes);
        assertEquals(100, store.usage(a).chargedBytes);
        refuse(Reason.RECOVERY_BLOCKED, () -> store.cleanup(a));
        assertEquals(1, disk.openPayloads());
    }
    @Test public void forceFailureMakesBytesDiscardOnlyAndKeepsTheirFullCapacity() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = store.reserve(store.operation(), Kind.RAW_PAGE, 100);
        final var writer = store.writer(a); writer.write(new byte[3], 0, 3); disk.fail = "payload.force";
        assertThrows(IOException.class, writer::close);
        assertEquals(0, store.status().scopes); assertEquals(100, store.usage(a).chargedBytes);
        assertTrue(store.usage(a).tombstone); assertFalse(store.usage(a).sealed);
        store.cleanup(a); assertEquals(OwnedContentJournal.CAPACITY, store.status().pendingBytes);
    }
    @Test public void cancellationWithAHeldHandleFencesLateWritesAndBlocksCleanup() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
        final var a = store.reserve(op, Kind.RAW_PAGE, 40); final var writer = store.writer(a);
        writer.write(new byte[3], 0, 3); store.cancel(op);
        refuse(Reason.STALE, () -> writer.write(new byte[1], 0, 1));
        refuse(Reason.BUSY, () -> store.cleanup(a)); assertEquals(1, disk.openPayloads());
        writer.close(); assertEquals(0, store.status().scopes); assertFalse(store.usage(a).sealed);
        assertEquals(40, store.usage(a).chargedBytes); store.cleanup(a);
        assertEquals(OwnedContentJournal.CAPACITY, store.status().pendingBytes);
    }
    @Test public void commonCapIncludesInfrastructureAndAllKindsAtTheExactBoundary() throws Exception {
        final var disk = new Disk(OwnedContentJournal.PIXEL_SERVICE); final var store = new OwnedContentStore(disk);
        assertEquals(OwnedContentJournal.PIXEL_SERVICE, snapshot(disk).version);
        final var genericKinds = java.util.Arrays.stream(Kind.values())
                .filter(kind -> kind != Kind.ARCHIVE_TEMPORARY
                        && kind != Kind.TRANSFER_SCRATCH && kind != Kind.INBOUND_WORKSPACE
                        && kind != Kind.INBOUND_QUARANTINE && kind != Kind.GENERIC_FILE).toList();
        refuse(Reason.INVALID, () -> store.reserve(store.operation(), Kind.TRANSFER_SCRATCH, 1));
        refuse(Reason.INVALID, () -> store.reserve(store.operation(), Kind.INBOUND_WORKSPACE, 1));
        refuse(Reason.INVALID, () -> store.reserve(store.operation(), Kind.INBOUND_QUARANTINE, 1));
        refuse(Reason.INVALID, () -> store.reserve(store.operation(), Kind.ARCHIVE_TEMPORARY, 1));
        final byte[] original=OwnedContentJournal.encode(snapshot(disk));
        assertThrows(IllegalArgumentException.class,()->store.reserve(store.operation(),Kind.GENERIC_FILE,1));
        assertArrayEquals(original,OwnedContentJournal.encode(snapshot(disk)));
        long remaining = PENDING_LIMIT - OwnedContentJournal.PIXEL_CAPACITY;
        for (final var kind : genericKinds) { store.reserve(store.operation(), kind, 1); remaining--; }
        store.reserve(store.operation(), Kind.SCANNER_SCRATCH, remaining);
        assertEquals(PENDING_LIMIT, store.status().pendingBytes);
        for (final var kind : genericKinds) refuse(Reason.LIMIT, () -> store.reserve(store.operation(), kind, 1));
        refuse(Reason.INVALID, () -> store.reserve(store.operation(), Kind.TRANSFER_SCRATCH, 1));
        refuse(Reason.LIMIT, () -> store.reserve(store.operation(), Kind.RAW_PAGE, Long.MAX_VALUE));
        assertEquals(PENDING_LIMIT, snapshot(disk).state.entries.stream().mapToLong(e -> e.charged).sum());
    }
    @Test public void legacyVersionOneRefusesPixelKindsWithoutPayloadAuthorityOrDurableJournalChange() throws Exception {
        for(final var kind:new Kind[]{Kind.RASTER_WORKSPACE,Kind.PIXEL_WORKSPACE,Kind.PIXEL_PLANE}) {
            final var disk=new Disk();final var store=new OwnedContentStore(disk);
            final var durable=disk.files.get("current").bytes.clone();final int events=disk.events.size();
            assertThrows(OwnedContentStore.Failed.class,()->store.reserve(store.operation(),kind,1));
            assertArrayEquals(durable,disk.files.get("current").bytes);assertEquals(events,disk.events.size());
            assertEquals(OwnedContentJournal.LEGACY_MAIN,snapshot(disk).version);
            assertEquals(1,snapshot(disk).state.entries.size());assertEquals(0,disk.payloads());assertEquals(0,disk.openPayloads());
            assertEquals(OwnedContentJournal.CAPACITY+1,store.status().pendingBytes);
            assertEquals(0,store.status().scopes);assertEquals(0,store.status().externalWorkers);
            assertTrue(store.status().ownerLost);assertTrue(store.status().recoveryBlocked);
            refuse(Reason.RECOVERY_BLOCKED,store::operation);
        }
    }
    @Test public void completeGroupAccountingIsOneItemIdempotentAndNeverPartiallyTransferred() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
        final var root = sealed(store, op, Kind.SELECTED_POST, 7);
        final var index = store.reserve(op, Kind.METADATA, 6);
        refuse(Reason.STALE, () -> store.accountRetainedGroup(root, index));
        assertEquals(0, store.status().keptItems); assertEquals(0, store.status().keptBytes);
        try (final var writer = store.writer(index)) { writer.write(new byte[4], 0, 4); }
        final var receipt = store.accountRetainedGroup(root, index);
        final long sequence = snapshot(disk).sequence;
        assertSame(receipt, store.accountRetainedGroup(index, root)); assertEquals(sequence, snapshot(disk).sequence);
        assertEquals(1, store.status().keptItems); assertEquals(11, store.status().keptBytes);
        assertEquals(OwnedContentJournal.CAPACITY, store.status().pendingBytes);
        refuse(Reason.STALE, () -> store.accountRetainedGroup(root));
        assertEquals(entry(disk, root.id).group, entry(disk, index.id).group);
    }
    @Test public void retainedGroupCrashResolvesOneCompleteGroupAndNeverReplaysKeep() throws Exception {
        for (final String cut : new String[]{"next.force", "renamed"}) {
            final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
            final var a = sealed(store, op, Kind.RAW_PAGE, 3); final var b = sealed(store, op, Kind.METADATA, 4);
            disk.fail = cut;
            assertThrows(OwnedContentStore.Failed.class, () -> store.accountRetainedGroup(a, b));
            final var reopened = new OwnedContentStore(disk.restarted());
            assertTrue(reopened.status().recoveryBlocked);
            assertEquals(cut.equals("renamed") ? 1 : 0, reopened.status().keptItems);
            assertEquals(cut.equals("renamed") ? 7 : 0, reopened.status().keptBytes);
            assertEquals(cut.equals("renamed") ? OwnedContentJournal.CAPACITY : OwnedContentJournal.CAPACITY + 7,
                    reopened.status().pendingBytes);
            refuse(Reason.RECOVERY_BLOCKED, reopened::operation);
        }
    }
    @Test public void groupedDeleteIsHiddenBeforeUnlinkAndKeepsItemSlotUntilAllMembersAreRemoved() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
        final var a = sealed(store, op, Kind.RAW_PAGE, 3); final var b = sealed(store, op, Kind.DERIVATIVE, 4);
        store.accountRetainedGroup(a, b); store.discard(a);
        assertEquals(2, store.status().tombstones); assertEquals(7, store.status().keptBytes);
        disk.beforeRemove = id -> {
            try {
                assertTrue((entry(disk, id).flags & 8) != 0);
                assertEquals(1, store.status().keptItems);
            } catch (IOException error) { throw new AssertionError(error); }
        };
        store.cleanup(a);
        assertEquals(0, store.status().keptItems); assertEquals(0, store.status().keptBytes); assertEquals(0, disk.payloads());
    }
    @Test public void unlinkOrDirectoryBarrierFailureKeepsHiddenBytesCharged() throws Exception {
        for (final String cut : new String[]{"payload.remove", "remove.directory.force"}) {
            final var disk = new Disk(); final var store = new OwnedContentStore(disk);
            final var a = sealed(store, store.operation(), Kind.RAW_PAGE, 9);
            store.accountRetainedGroup(a); store.discard(a); disk.fail = cut;
            assertThrows(IOException.class, () -> store.cleanup(a));
            assertTrue(store.status().recoveryBlocked); assertEquals(9, store.status().keptBytes); assertEquals(1, store.status().tombstones);
            final var reopened = new OwnedContentStore(disk.restarted());
            assertEquals(9, reopened.status().keptBytes); assertTrue(reopened.status().recoveryBlocked);
        }
    }
    @Test public void releaseCommitFailureAfterRemovalRetainsUncertainOwnerAndConservativeDiskState() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = sealed(store, store.operation(), Kind.RECEIVED_BYTES, 11); store.discard(a);
        disk.failReleaseCommit = true;
        assertThrows(OwnedContentStore.Failed.class, () -> store.cleanup(a));
        assertTrue(store.status().recoveryBlocked); assertEquals(0, disk.payloads());
        final var reopened = new OwnedContentStore(disk.restarted());
        assertEquals(OwnedContentJournal.CAPACITY + 11, reopened.status().pendingBytes);
        assertTrue(reopened.status().recoveryBlocked);
    }
    @Test public void ownerLossAndReopenPreserveRegisteredOldActorsWithoutUnblockingThem() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        final var a = store.reserve(store.operation(), Kind.TRANSFER_COPY, 77); final var writer = store.writer(a);
        writer.write(new byte[3], 0, 3); store.ownerLost();
        final var restored = new OwnedContentStore(disk.restarted());
        assertEquals(1, restored.status().scopes); assertEquals(OwnedContentJournal.CAPACITY + 77, restored.status().pendingBytes);
        refuse(Reason.RECOVERY_BLOCKED, restored::operation);
        writer.close(); assertEquals(77, store.usage(a).chargedBytes); assertEquals(0, store.status().scopes);
        refuse(Reason.RECOVERY_BLOCKED, () -> store.cleanup(a));
    }
    @Test public void missingOrCorruptCurrentNeverUsesAnOrphanNextOrAnEmptyDefault() throws Exception {
        final var disk = new Disk(); new OwnedContentStore(disk);
        final byte[] valid = disk.files.get("current").bytes.clone();
        disk.files.put("next", new Node(500, valid)); disk.files.remove("current");
        assertThrows(IOException.class, () -> new OwnedContentStore(disk.restarted()));
        disk.files.put("current", new Node(501, valid.clone())); disk.files.get("current").bytes[0] ^= 1;
        assertThrows(IOException.class, () -> new OwnedContentStore(disk.restarted()));
        assertArrayEquals(valid, disk.files.get("next").bytes);
    }
    @Test public void oversizedCountsDuplicateIdentitiesAndUnknownMembersFailBeforeRestoration() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        store.reserve(store.operation(), Kind.RECEIVED_BYTES, 1);
        final var generation = snapshot(disk); final var state = generation.state;
        final var duplicate = new ArrayList<>(state.entries); duplicate.add(duplicate.get(1));
        assertThrows(IOException.class, () -> OwnedContentJournal.encode(new OwnedContentJournal.Generation(
                generation.owner, generation.process, generation.kernel, generation.sequence,
                new OwnedContentJournal.State(state.nextIdentity, state.flags, duplicate, state.actors))));
        byte[] corrupt = disk.files.get("current").bytes.clone();
        ByteBuffer.wrap(corrupt).putInt(96, Integer.MAX_VALUE); resign(corrupt);
        assertThrows(IOException.class, () -> OwnedContentJournal.decode(corrupt));
        disk.files.put("unknown", new Node(999, new byte[0]));
        assertThrows(IOException.class, () -> new OwnedContentStore(disk.restarted()));
    }
    @Test public void maximalLegalMetadataUsesTheDerivedEnvelopeWithoutUnboundedFields() throws Exception {
        final var ledger = new OwnedContentLedger(); ledger.infrastructure(OwnedContentJournal.CAPACITY);
        final var op = ledger.operation(ledger.epoch()); Allocation first = null;
        for (int i = 1; i < ALLOCATION_LIMIT; i++) {
            final var a = ledger.reserve(op, Kind.RECEIVED_BYTES, 1); if (first == null) first = a;
        }
        final var writer = ledger.writer(first);
        for (int i = 1; i < SCOPE_LIMIT; i++) ledger.callback(writer);
        final var id = new OwnedContentJournal.ProcessIdentity(UUID.randomUUID(), 123, 456);
        final var bytes = OwnedContentJournal.encode(new OwnedContentJournal.Generation(UUID.randomUUID(), UUID.randomUUID(), id, 1, ledger.durableState()));
        assertEquals(OwnedContentJournal.MAX_BYTES, bytes.length);
        final var restored = OwnedContentLedger.restoreBlocked(OwnedContentJournal.decode(bytes).state);
        assertEquals(ALLOCATION_LIMIT, restored.status().allocations); assertEquals(SCOPE_LIMIT, restored.status().scopes);
        assertEquals(OwnedContentJournal.CAPACITY + ALLOCATION_LIMIT - 1, restored.status().pendingBytes);
        assertTrue(restored.status().recoveryBlocked);
    }
    @Test public void forgedImpossibleGroupedOrQuotaStateIsRejectedEvenWithAValidChecksum() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk);
        store.reserve(store.operation(), Kind.RECEIVED_BYTES, 1);
        final var bytes = disk.files.get("current").bytes.clone();
        // Second entry's charged field is at header + entry + id/op/generation/kind/flags (32 bytes).
        ByteBuffer.wrap(bytes).putLong(OwnedContentJournal.HEADER_BYTES + OwnedContentJournal.ENTRY_BYTES + 32, Long.MAX_VALUE);
        resign(bytes); assertThrows(IOException.class, () -> OwnedContentJournal.decode(bytes));
    }
    @Test public void staleGenerationAndForeignAllocationCannotTouchFiles() throws Exception {
        final var disk = new Disk(); final var store = new OwnedContentStore(disk); final var op = store.operation();
        final var a = store.reserve(op, Kind.RAW_PAGE, 4); store.nextGeneration(op);
        refuse(Reason.STALE, () -> store.writer(a));
        final var other = new OwnedContentStore(new Disk());
        final int count = disk.events.size();
        refuse(Reason.STALE, () -> store.writer(other.reserve(other.operation(), Kind.RAW_PAGE, 4)));
        assertEquals(count, disk.events.size()); assertEquals(0, disk.payloads());
    }
    private static Allocation sealed(OwnedContentStore store, Operation op, Kind kind, int length) throws Exception {
        final var a = store.reserve(op, kind, Math.max(1, length));
        try (final var writer = store.writer(a)) { writer.write(new byte[length], 0, length); }
        return a;
    }
    private static OwnedContentJournal.Generation snapshot(Disk disk) throws IOException {
        return OwnedContentJournal.decode(disk.files.get("current").bytes);
    }
    private static OwnedContentJournal.Entry entry(Disk disk, long id) throws IOException {
        for (final var e : snapshot(disk).state.entries) if (e.id == id) return e;
        throw new AssertionError("Missing entry");
    }
    private static void resign(byte[] bytes) {
        final int length = bytes.length - 32;
        System.arraycopy(OwnedContentJournal.sha256().digest(Arrays.copyOf(bytes, length)), 0, bytes, length, 32);
    }
    private interface Checked { void run() throws Exception; }
    private static void refuse(Reason reason, Checked action) { assertEquals(reason, assertThrows(Refused.class, action::run).reason); }
    private static String name(long id) { return "p-" + Long.toHexString(id); }
    private static final class Crash extends Error { }
    private static final class Node {
        final long inode; byte[] bytes; int handles;
        Node(long inode, byte[] bytes) { this.inode = inode; this.bytes = bytes; }
    }
    private static final class Disk implements OwnedContentStore.Files {
        final int ownership;
        Disk() { this(OwnedContentJournal.LEGACY_MAIN); }
        Disk(int ownership) { this.ownership=ownership; }
        @Override public int ownershipVersion() { return ownership; }
        final Map<String, Node> files = new HashMap<>();
        final ArrayList<String> events = new ArrayList<>();
        boolean initialized, partialPayloadFailure, crashAfterRename, failReleaseCommit, removed;
        int shortWrites = Integer.MAX_VALUE;
        long nextInode = 1;
        String fail;
        Runnable observeWrites;
        java.util.function.LongConsumer beforeRemove;
        void point(String event) throws IOException {
            events.add(event);
            if (event.equals(fail)) { fail = null; throw new IOException("Injected " + event); }
        }
        Disk restarted() {
            final var copy = new Disk(ownership); copy.initialized = initialized; copy.nextInode = nextInode;
            for (final var e : files.entrySet()) copy.files.put(e.getKey(), new Node(e.getValue().inode, e.getValue().bytes.clone()));
            return copy; // Abstract crash image only: no assertion that actual workers/descriptors died.
        }
        int payloads() { return (int) files.keySet().stream().filter(n -> n.startsWith("p-")).count(); }
        int openPayloads() { return files.entrySet().stream().filter(e -> e.getKey().startsWith("p-")).mapToInt(e -> e.getValue().handles).sum(); }
        @Override public OwnedContentJournal.ProcessIdentity processIdentity() {
            return new OwnedContentJournal.ProcessIdentity(ownership==OwnedContentJournal.LEGACY_MAIN?new UUID(1,2)
                    :UUID.fromString("01234567-89ab-4cde-8123-456789abcdef"),100,200);
        }
        @Override public boolean initialize() throws IOException { point("initialize"); boolean fresh = !initialized; initialized = true; return fresh; }
        @Override public byte[] readCurrent() throws IOException {
            point("read.current"); if (!files.containsKey("current")) throw new IOException("Missing current");
            return files.get("current").bytes.clone();
        }
        @Override public void checkInventory(HashSet<Long> allocations) throws IOException {
            for (final var name : files.keySet()) if (!name.equals("current") && !name.equals("next")) {
                boolean known = false; for (long id : allocations) if (name(id).equals(name)) known = true;
                if (!known) throw new IOException("Unknown member");
            }
        }
        @Override public OwnedContentStore.Handle createNext() throws IOException {
            if (removed && failReleaseCommit) { failReleaseCommit = false; throw new IOException("Release commit failed"); }
            return create("next", "next");
        }
        @Override public void replaceCurrent() throws IOException {
            point("rename"); final var next = files.remove("next"); if (next == null) throw new IOException("Missing next");
            files.put("current", next);
            if (crashAfterRename) { crashAfterRename = false; throw new Crash(); }
            if ("renamed".equals(fail)) { fail = null; throw new IOException("Renamed then failed"); }
        }
        @Override public void forceDirectory() throws IOException {
            if (removed && "remove.directory.force".equals(fail)) { fail = null; throw new IOException("Remove barrier failed"); }
            point("directory.force");
        }
        @Override public OwnedContentStore.Handle createPayload(long id) throws IOException { return create(name(id), "payload"); }
        @Override public void removePayload(long id, long[] identity, long maximum) throws IOException {
            if (beforeRemove != null) beforeRemove.accept(id);
            point("payload.remove"); final var node = files.get(name(id));
            if (identity == null && node == null) return;
            if (node == null || identity == null || identity[0] != 1 || identity[1] != node.inode || node.bytes.length > maximum || node.handles != 0)
                throw new IOException("Removal identity/retirement failure");
            files.remove(name(id)); removed = true;
        }
        OwnedContentStore.Handle create(String name, String type) throws IOException {
            point(type + ".create"); if (files.containsKey(name)) throw new IOException("Exclusive create failed");
            final var node = new Node(nextInode++, new byte[0]); files.put(name, node); node.handles++;
            return new OwnedContentStore.Handle() {
                boolean closed, attempted;
                @Override public int write(byte[] bytes, int offset, int length) throws IOException {
                    if (closed || attempted) throw new IOException("Closed");
                    point(type + ".write");
                    if (type.equals("payload") && observeWrites != null) observeWrites.run();
                    int count = type.equals("payload") ? Math.min(shortWrites, length) : length;
                    if (type.equals("payload") && partialPayloadFailure) count = Math.min(3, length);
                    final var out = new ByteArrayOutputStream(); out.write(node.bytes); out.write(bytes, offset, count); node.bytes = out.toByteArray();
                    if (type.equals("payload") && partialPayloadFailure) { partialPayloadFailure = false; throw new IOException("Partial/ENOSPC"); }
                    return count;
                }
                @Override public long[] identity() { return new long[]{1, node.inode}; }
                @Override public void force() throws IOException { if (attempted) throw new IOException("Close uncertain"); point(type + ".force"); }
                @Override public void close() throws IOException {
                    if (closed) return; if (attempted) throw new IOException("Close uncertain");
                    attempted = true; point(type + ".close"); closed = true; node.handles--;
                }
            };
        }
    }
}
