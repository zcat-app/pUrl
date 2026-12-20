package crypto.crab.app.purl.model;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static crypto.crab.app.purl.model.OwnedContentLedger.Kind.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import static org.junit.Assert.*;

/** Storage-only cuts. A verified receipt here exercises atomic storage publication, not parser admission. */
public final class ArchiveStorageTest {
    private static final int MIB = 1024 * 1024;
    private static final ArchiveLimits LARGE = ArchiveLimits.future(128), SMALL = ArchiveLimits.current();

    /** Immutable file values permit cheap abrupt-stop clones at each physical and journal transition.
     * Each clone models a positively retired prior owner. Only current is authoritative. */
    private static final class Disk implements OwnedContentStore.Files {
        byte[] current, next;
        final Map<Long, byte[]> files = new HashMap<>();
        final ProcessIdentity kernel = new ProcessIdentity(UUID.randomUUID(), 100, 1);
        List<Disk> cuts;
        long available = Long.MAX_VALUE;
        boolean failWrite, failReplace, failRemove;
        int nextAttempt, failAt;
        String fault;
        void check(String point) throws IOException {
            if (nextAttempt == failAt && point.equals(fault)) throw new IOException(point);
        }

        Disk copy() {
            final var result = new Disk();
            result.current = current;
            result.next = next;
            result.files.putAll(files);
            return result;
        }
        void cut() { if (cuts != null) cuts.add(copy()); }
        Generation journal() throws IOException { return decode(current); }
        @Override public int ownershipVersion() { return CONFIG_SERVICE; }
        @Override public void requireArchiveSpace(long outstanding) throws IOException {
            if (outstanding > available) throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.SPACE);
        }
        @Override public ProcessIdentity processIdentity() { return kernel; }
        @Override public boolean initialize() { return current == null; }
        @Override public byte[] readCurrent() { return current; }
        @Override public void checkInventory(HashSet<Long> allocations) {
            assertTrue(allocations.containsAll(files.keySet()));
        }
        @Override public State reconcile(Generation old, ProcessIdentity ignored) throws IOException {
            final var observed = new HashMap<Long, OwnedContentRecovery.FileState>();
            files.forEach((id, bytes) -> observed.put(id,
                    new OwnedContentRecovery.FileState(1, id, bytes.length, sha256().digest(bytes))));
            final var state = OwnedContentRecovery.plan(old, observed);
            next = null;
            return state;
        }
        @Override public OwnedContentStore.Handle createNext() throws IOException {
            nextAttempt++;
            check("create");
            next = new byte[0];
            cut();
            return handle(0);
        }
        @Override public void replaceCurrent() throws IOException {
            check("rename");
            if (failReplace) throw new IOException("Atomic replacement failed");
            current = next;
            next = null;
            cut();
        }
        @Override public void forceDirectory() throws IOException { cut(); check("barrier"); }
        @Override public OwnedContentStore.Handle createPayload(long id) {
            assertNull(files.put(id, new byte[0]));
            cut();
            return handle(id);
        }
        private OwnedContentStore.Handle handle(long id) {
            return new OwnedContentStore.Handle() {
                @Override public int write(byte[] bytes, int offset, int count) throws IOException {
                    if (id == 0 && nextAttempt == failAt && "partial".equals(fault)) {
                        next = Arrays.copyOfRange(bytes, offset, offset + count / 2);
                        throw new IOException("Short journal write");
                    }
                    final var old = id == 0 ? next : files.get(id);
                    final var value = Arrays.copyOf(old, old.length + count);
                    System.arraycopy(bytes, offset, value, old.length, count);
                    if (id == 0) next = value;
                    else files.put(id, value);
                    cut();
                    if (id != 0 && failWrite) throw new IOException("Unknown physical count");
                    return count;
                }
                @Override public long[] identity() { return new long[]{1, id}; }
                @Override public void force() throws IOException { cut(); if (id == 0) check("force"); }
                @Override public void close() throws IOException { cut(); if (id == 0) check("close"); }
            };
        }
        @Override public OwnedContentStore.ReadHandle openPayload(long id) {
            final byte[] bytes = files.get(id);
            return new OwnedContentStore.ReadHandle() {
                int cursor;
                @Override public int read(byte[] out, int start, int count) {
                    count = Math.min(count, bytes.length - cursor);
                    System.arraycopy(bytes, cursor, out, start, count);
                    cursor += count;
                    return count;
                }
                @Override public long[] identity() { return new long[]{1,id,bytes.length}; }
                @Override public void close() { }
            };
        }
        @Override public void removePayload(long id, long[] identity, long maximum) throws IOException {
            if (failRemove) throw new IOException("Held file");
            if (identity == null) { assertFalse(files.containsKey(id)); return; }
            assertArrayEquals(new long[]{1, id}, identity);
            assertTrue(files.remove(id).length <= maximum);
            cut();
        }
    }

    private static Allocation keep(OwnedContentStore store, byte[] bytes, int reserved) throws IOException {
        final var a = store.reserve(store.operation(), RAW_PAGE, reserved);
        try (var writer = store.writer(a)) { writer.write(bytes, 0, bytes.length); }
        try (var reader = store.reader(a, store.operation())) {
            final var frame = new byte[65536];
            while (reader.readInto(reader.offset(), frame, 0, frame.length) > 0) { }
            store.publishLibraryItem(a, reader.finish());
        }
        return a;
    }

    @Test public void ordinaryFreshAndRecoveredOpenStayV12AndEveryMigrationCutPreservesOriginal() throws Exception {
        final var disk = new Disk();
        final var first = new OwnedContentStore(disk, ArchiveLimits.LEGACY);
        assertEquals(CONFIG_SERVICE, disk.journal().version);
        final var bytes = new byte[]{12, 3, 5};
        final long id = keep(first, bytes, 10).id;
        final var original = disk.copy();
        assertEquals(1, new OwnedContentStore(original, ArchiveLimits.LEGACY).status().keptItems);
        assertEquals(CONFIG_SERVICE, original.journal().version);
        original.cuts = new ArrayList<>();
        new OwnedContentStore(original);
        assertEquals(ARCHIVE_SERVICE, original.journal().version);
        final Set<Integer> versions = new HashSet<>();
        for (final var cut : original.cuts) {
            final var version = cut.journal().version;
            versions.add(version);
            final var before = cut.current;
            if (version == ARCHIVE_SERVICE) {
                assertThrows(IOException.class, () -> new OwnedContentStore(cut, ArchiveLimits.LEGACY));
                assertSame(before, cut.current);
                assertArrayEquals(bytes, cut.files.get(id));
            }
            assertEquals(1, new OwnedContentStore(cut, SMALL).status().keptItems);
            assertArrayEquals(bytes, cut.files.get(id));
            assertEquals(ARCHIVE_SERVICE, cut.journal().version);
        }
        assertEquals(Set.of(CONFIG_SERVICE, ARCHIVE_SERVICE), versions);
        final var experiment = disk.copy();
        new OwnedContentStore(experiment, ArchiveLimits.experiment512());
        assertEquals(EXPERIMENT_SERVICE, experiment.journal().version);
        assertThrows(IOException.class, () -> new OwnedContentStore(experiment, LARGE));
        assertArrayEquals(bytes, experiment.files.get(id));
        assertEquals(256L*MIB, keptLimit(ARCHIVE_SERVICE));
        assertEquals(512L*MIB, keptLimit(EXPERIMENT_SERVICE));
    }

    @Test public void interruptedRecoveryAndUpgradeNeverPromoteNextOrLoseKeptPayload() throws Exception {
        final var baseline = new Disk();
        final byte[] original = {3, 5, 8};
        final long id = keep(new OwnedContentStore(baseline, ArchiveLimits.LEGACY), original, original.length).id;
        for (int attempt : new int[]{1, 2}) {
            for (String fault : List.of("create", "partial", "force", "close", "rename", "barrier")) {
                final var disk = baseline.copy();
                disk.failAt = attempt;
                disk.fault = fault;
                assertThrows(OwnedContentStore.Failed.class, () -> new OwnedContentStore(disk));
                final boolean upgraded = attempt == 2 && fault.equals("barrier");
                assertEquals(upgraded ? ARCHIVE_SERVICE : CONFIG_SERVICE, disk.journal().version);
                assertArrayEquals(original, disk.files.get(id));
                final var retry = disk.copy();
                assertEquals(1, new OwnedContentStore(retry).status().keptItems);
                assertEquals(ARCHIVE_SERVICE, retry.journal().version);
                assertArrayEquals(original, retry.files.get(id));
            }
        }
    }

    @Test public void cancelledPartialBatchCannotAppendOrReleaseItsReservationEarly() throws Exception {
        checkCancellation(LARGE, ARCHIVE_SERVICE);
    }

    @Test public void ordinaryRawCancellationKeepsTheWholeChargeUntilCleanup() throws Exception {
        checkCancellation(ArchiveLimits.LEGACY, CONFIG_SERVICE);
    }

    private static void checkCancellation(ArchiveLimits limits, int version) throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, limits);
        final var action = store.operation();
        final var a = store.reserve(action, RAW_PAGE, MIB);
        try (var writer = store.writer(a)) {
            writer.write(new byte[11], 0, 11);
            store.cancel(action);
            assertThrows(Refused.class, () -> writer.write(new byte[1], 0, 1));
            assertEquals(11, disk.files.get(a.id).length);
            assertThrows(Refused.class, () -> store.cleanup(a));
            assertEquals(MIB, store.usage(a).chargedBytes);
        }
        assertFalse(store.usage(a).sealed);
        assertEquals(MIB, store.usage(a).chargedBytes);
        store.cleanup(a);
        assertEquals(capacity(version), store.status().pendingBytes);
    }

    @Test public void fullAndPartialBatchesSealPublishAndDeleteSurviveAllCuts() throws Exception {
        checkCuts(LARGE, SMALL, ARCHIVE_SERVICE);
    }

    @Test public void ordinaryRawFullAndPartialBatchesSurviveAllV12Cuts() throws Exception {
        checkCuts(ArchiveLimits.LEGACY, ArchiveLimits.LEGACY, CONFIG_SERVICE);
    }

    private static void checkCuts(ArchiveLimits intake, ArchiveLimits reopen, int version) throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, intake);
        final var bytes = new byte[MIB + 73];
        new Random(7).nextBytes(bytes);
        disk.cuts = new ArrayList<>();
        final var a = keep(store, bytes, 2 * MIB);
        assertEquals(bytes.length, store.status().keptBytes);
        store.discard(a);
        assertEquals(bytes.length, store.status().keptBytes);
        store.cleanup(a);
        assertTrue(disk.files.isEmpty());
        boolean full = false, partial = false, sealed = false, kept = false, deleting = false;
        final var batchStarts = new HashSet<Long>();
        for (final var cut : disk.cuts) {
            final var journal = cut.journal();
            assertEquals(version, journal.version);
            final var e = journal.state.entries.stream().filter(x -> x.id == a.id).findFirst().orElse(null);
            final boolean visible = e != null && (e.flags & (2048 | 8)) == 2048;
            if (e != null) {
                final byte[] file = cut.files.get(a.id);
                if (e.pendingMaximum != 0) {
                    batchStarts.add(journal.sequence);
                    assertEquals(2L * MIB, e.charged);
                    assertEquals(MIB, e.pendingMaximum);
                    assertTrue(file.length >= e.actual && file.length <= e.actual + e.pendingMaximum);
                    full |= e.actual == 0 && file.length == MIB;
                    partial |= e.actual == MIB && file.length == bytes.length;
                }
                sealed |= (e.flags & 2) != 0 && (e.flags & 4) == 0;
                kept |= visible;
                deleting |= (e.flags & 12) == 12 && file == null && e.charged == bytes.length;
            }
            final var recovered = new OwnedContentStore(cut, reopen);
            assertEquals(version, cut.journal().version);
            assertEquals(visible ? 1 : 0, recovered.status().keptItems);
            assertEquals(visible ? bytes.length : 0, recovered.status().keptBytes);
            assertEquals(capacity(version), recovered.status().pendingBytes);
            if (visible) assertArrayEquals(bytes, cut.files.get(a.id));
            else assertTrue(cut.files.isEmpty());
        }
        assertEquals(2, batchStarts.size());
        assertTrue(full && partial && sealed && kept && deleting);
    }

    @Test public void ordinaryRawFramesCheckpointPerMiBAndSettleTheExactTailBeforeSeal() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, ArchiveLimits.LEGACY);
        final var a = store.reserve(store.operation(), RAW_PAGE, 16L * MIB);
        final var bytes = new byte[MIB + 73];
        new Random(11).nextBytes(bytes);
        try (var writer = store.writer(a)) {
            long start = disk.journal().sequence;
            for (int i = 0; i < 32; i++) {
                writer.write(bytes, i * 32768, 32768);
                var journal = disk.journal();
                var entry = journal.state.entries.stream().filter(e -> e.id == a.id).findFirst().orElseThrow();
                assertEquals(CONFIG_SERVICE, journal.version);
                assertEquals(start + (i == 31 ? 2 : 1), journal.sequence);
                assertEquals(i == 31 ? MIB : 0, entry.actual);
                assertEquals(i == 31 ? 0 : MIB, entry.pendingMaximum);
                assertEquals(16L * MIB, entry.charged);
                assertEquals((i + 1) * 32768, disk.files.get(a.id).length);
            }
            writer.write(bytes, MIB, 73);
            assertEquals(start + 3, disk.journal().sequence);
            assertFalse(store.usage(a).actualKnown);
            assertEquals(16L * MIB, store.usage(a).chargedBytes);
        }
        var exact = store.storedIdentity(a, store.operation());
        assertEquals(bytes.length, exact.length);
        assertEquals(bytes.length, store.usage(a).chargedBytes);
        assertArrayEquals(sha256().digest(bytes), exact.digest());
        assertArrayEquals(bytes, disk.files.get(a.id));
        assertEquals(CONFIG_SERVICE, disk.journal().version);
    }

    @Test public void earlierRawAndOrdinarySelectedPostWritesRetainTheirOwnCheckpointPolicy() {
        for (int version = LEGACY_MAIN; version <= CONFIG_SERVICE; version++) {
            var ledger = new OwnedContentLedger();
            ledger.configureProfile(version);
            var operation = ledger.operation(ledger.epoch());
            assertEquals(version == CONFIG_SERVICE, ledger.batchFileWrites(ledger.reserve(operation, RAW_PAGE, MIB)));
            assertFalse(ledger.batchFileWrites(ledger.reserve(operation, SELECTED_POST, MIB)));
        }
    }

    @Test public void lowSpaceAndUnknownWriteRefuseWithoutRefundOrReplacement() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, LARGE);
        final var a = store.reserve(store.operation(), RAW_PAGE, 2 * MIB);
        disk.available = 3L * MIB - 1;
        var failure = assertThrows(OwnedContentStore.Failed.class,
                () -> store.reserve(store.operation(), ARCHIVE_TEMPORARY, MIB));
        assertEquals(ArchiveAdmissionException.Reason.SPACE, ((ArchiveAdmissionException) failure.getCause()).reason);
        assertEquals(1, store.allocations().length);
        try (var writer = store.writer(a)) {
            writer.write(new byte[MIB], 0, MIB);
            disk.available = MIB - 1;
            assertEquals(ArchiveAdmissionException.Reason.SPACE, assertThrows(ArchiveAdmissionException.class,
                    () -> writer.write(new byte[1], 0, 1)).reason);
        }
        assertTrue(store.usage(a).tombstone);
        assertEquals(2L * MIB, store.usage(a).chargedBytes);
        disk.available = Long.MAX_VALUE;
        final var b = store.reserve(store.operation(), RAW_PAGE, 3 * MIB);
        try (var writer = store.writer(b)) {
            disk.failWrite = true;
            assertThrows(IOException.class, () -> writer.write(new byte[17], 0, 17));
        }
        assertTrue(store.usage(b).tombstone);
        assertEquals(3L * MIB, store.usage(b).chargedBytes);
        disk.failRemove = true;
        assertThrows(IOException.class, () -> store.cleanup(b));
        assertEquals(capacity(ARCHIVE_SERVICE) + 5L * MIB, store.status().pendingBytes);
        assertEquals(capacity(ARCHIVE_SERVICE), new OwnedContentStore(disk.copy(), SMALL).status().pendingBytes);
    }

    @Test public void defaultOpenUsesAggregateSpaceForGenericFilesAndArchiveInputs() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk);
        assertEquals(ARCHIVE_SERVICE, disk.journal().version);
        assertEquals(64 * MIB, store.admissionLimits().inputBytes);
        disk.available = 128L * MIB;
        final var action = store.operation();
        store.reserve(action, GENERIC_FILE, 96L * MIB);
        final var refused = assertThrows(OwnedContentStore.Failed.class,
                () -> store.reserve(action, RAW_PAGE, 32L * MIB + 1));
        assertTrue(refused.getCause() instanceof ArchiveAdmissionException);
        store.reserve(action, RAW_PAGE, 32L * MIB);
        assertEquals(2, store.allocations().length);
    }

    @Test public void aggregateOverlapAndMemoryRemainIndependentAndOperationsRetainTheirOwnLimit() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, SMALL);
        final var old = store.operation(LARGE);
        final var next = store.operation();
        assertThrows(Refused.class, () -> store.reserve(next, RAW_PAGE, 64L * MIB + 1));
        assertThrows(Refused.class, () -> store.reserve(old, RAW_PAGE, 128L * MIB + 1));
        assertThrows(Refused.class, () -> store.reserve(old, SELECTED_POST, 16L * MIB + 1));
        store.reserve(old, RAW_PAGE, 128L * MIB);
        final var temp = store.reserve(next, ARCHIVE_TEMPORARY, 128L * MIB);
        assertThrows(Refused.class, () -> store.reserve(next, RAW_PAGE, 1));
        store.reserve(next, SELECTED_POST, 16L * MIB);
        store.reserve(next, PIXEL_WORKSPACE, 48L * MIB - capacity(ARCHIVE_SERVICE));
        assertThrows(Refused.class, () -> store.reserve(next, PIXEL_WORKSPACE, 1));
        assertEquals(320L * MIB, store.status().pendingBytes);
        store.discard(temp);
        assertThrows(Refused.class, () -> store.reserve(next, RAW_PAGE, 1));
        store.cleanup(temp);
        store.reserve(next, RAW_PAGE, 64L * MIB);
        assertEquals(capacity(ARCHIVE_SERVICE), new OwnedContentStore(disk.copy(), LARGE).status().pendingBytes);
    }

    @Test public void temporaryBytesCannotBePublishedAndCorruptKeptBytesBlockRecovery() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, LARGE);
        final var temp = store.reserve(store.operation(), ARCHIVE_TEMPORARY, 1);
        try (var writer = store.writer(temp)) { writer.write(new byte[1], 0, 1); }
        try (var reader = store.reader(temp, store.operation())) {
            reader.readInto(0, new byte[1], 0, 1);
            final var receipt = reader.finish();
            assertThrows(Refused.class, () -> store.publishLibraryItem(temp, receipt));
        }
        final var a = keep(store, new byte[]{7}, 1);
        disk.files.put(a.id, new byte[]{8});
        final var before = disk.current;
        assertThrows(IOException.class, () -> new OwnedContentStore(disk, SMALL));
        assertSame(before, disk.current);
        assertEquals(2, disk.files.size());
    }

    @Test public void fullItemCountSurvivesReopenAndCannotEvictAnExistingItem() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, LARGE);
        for (int i = 0; i < 128; i++) keep(store, new byte[]{(byte)i}, 1);
        assertThrows(Refused.class, () -> keep(store, new byte[]{99}, 1));
        final var reopened = new OwnedContentStore(disk, SMALL);
        assertEquals(128, reopened.status().keptItems);
        assertEquals(128, disk.files.size());
        assertEquals(128, new OwnedLibrary(reopened).list().length);
    }

    @Test public void formatAndQuotaAreEnforcedByBothLedgerAndDurableCodec() throws Exception {
        for (final var limits : List.of(LARGE, ArchiveLimits.experiment512())) {
            final var ledger = new OwnedContentLedger();
            ledger.configureProfile(limits.version);
            ledger.infrastructure(capacity(limits.version));
            final long n = 128L * MIB;
            for (int i = 0; i < keptLimit(limits.version) / n; i++) {
                final var a = ledger.reserve(ledger.operation(ledger.epoch(), limits), RAW_PAGE, n);
                try (var writer = ledger.writer(a)) {
                    for (int batch = 0; batch < 128; batch++)
                        ledger.beginWrite(writer, MIB).completed(MIB);
                }
                ledger.sealAccounting(a);
                ledger.publishLibraryItem(a);
            }
            final var extra = ledger.reserve(ledger.operation(ledger.epoch(), limits), RAW_PAGE, 1);
            try (var writer = ledger.writer(extra)) { ledger.beginWrite(writer, 1).completed(1); }
            ledger.sealAccounting(extra);
            assertThrows(Refused.class, () -> ledger.publishLibraryItem(extra));
            assertEquals(keptLimit(limits.version), ledger.status().keptBytes);
            assertEquals(1, ledger.usage(extra).chargedBytes);
        }
        // Codec-only boundary records. Physical integrity is checked independently by recovery.
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, LARGE);
        for (int i = 0; i < 4; i++) keep(store, new byte[]{(byte)i}, 1);
        final var g = disk.journal();
        final var entries = new ArrayList<Entry>();
        for (final var e : g.state.entries) {
            if ((e.flags & 256) != 0) entries.add(e);
            else entries.add(new Entry(e.id, e.operation, e.generation, e.kind, e.flags,
                    128L*MIB, 128L*MIB, e.group, e.device, e.inode, e.digest, 0));
        }
        final var full = new State(g.state.nextIdentity, g.state.flags, entries, g.state.actors);
        assertEquals(EXPERIMENT_SERVICE, decode(encode(new Generation(EXPERIMENT_SERVICE,
                g.owner, g.process, g.kernel, g.sequence, full))).version);
        assertThrows(IOException.class, () -> encode(new Generation(ARCHIVE_SERVICE,
                g.owner, g.process, g.kernel, g.sequence, full)));
        final var half = new State(g.state.nextIdentity, g.state.flags, entries.subList(0, 3), g.state.actors);
        assertEquals(ARCHIVE_SERVICE, decode(encode(new Generation(ARCHIVE_SERVICE,
                g.owner, g.process, g.kernel, g.sequence, half))).version);
        assertThrows(IOException.class, () -> encode(new Generation(CONFIG_SERVICE,
                g.owner, g.process, g.kernel, g.sequence, half)));
    }

    @Test public void failedReplacementCannotAdvanceJournalOrPublishAPartialWrite() throws Exception {
        final var disk = new Disk();
        final var store = new OwnedContentStore(disk, LARGE);
        final var a = store.reserve(store.operation(), RAW_PAGE, MIB);
        final var writer = store.writer(a);
        final var before = disk.current;
        disk.failReplace = true;
        assertThrows(OwnedContentStore.Failed.class, () -> writer.write(new byte[1], 0, 1));
        assertSame(before, disk.current);
        assertEquals(0, disk.files.get(a.id).length);
        assertTrue(store.status().recoveryBlocked);
        assertTrue(new OwnedContentStore(disk.copy(), SMALL).allocations().length == 0);
    }
}
