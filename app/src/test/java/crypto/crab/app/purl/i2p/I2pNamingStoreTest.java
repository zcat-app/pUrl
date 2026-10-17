package crypto.crab.app.purl.i2p;

import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.entry;
import static crypto.crab.app.purl.i2p.I2pNamingCodecTest.refuses;
import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Transaction fault model only. This does not establish Android rename/fsync/crash semantics. */
public final class I2pNamingStoreTest {
    @Test public void preparationDoesNotWriteAndExplicitEmptyCommitIsPersistentAuthority() throws Exception {
        final var disk = new MemoryFiles(); final var store = new I2pNamingStore(disk);
        final var initial = store.refresh(); assertEquals(I2pNamingStore.Status.NEVER_INITIALIZED, initial.status);
        disk.events.clear();
        final var candidate = store.prepare(initial, Collections.emptyList());
        assertTrue(disk.events.isEmpty()); assertFalse(disk.enrolled); assertNull(disk.current);
        final var accepted = store.commitAccepted(candidate);
        assertEquals(I2pNamingStore.CommitStatus.COMMITTED, accepted.status);
        assertEquals(I2pNamingStore.Status.PRESENT, accepted.state.status);
        assertEquals(1, accepted.state.snapshot.generation); assertTrue(accepted.state.snapshot.entries.isEmpty());
        assertEquals(Arrays.asList("read", "enroll+fsync", "stage+fsync", "replace", "directory-fsync", "read"), disk.events);
        assertEquals(I2pNamingStore.Status.PRESENT, new I2pNamingStore(disk).refresh().status);
        refuses(() -> store.prepare(accepted.state, Collections.emptyList()));
    }

    @Test public void duplicateAndInvalidPreparationCannotChangeAcceptedAuthority() throws Exception {
        final var disk = initialized(); final var store = new I2pNamingStore(disk); final var state = store.refresh();
        final var original = disk.current.clone(); disk.events.clear();
        refuses(() -> store.prepare(state, Arrays.asList(entry("a.i2p", 1, "x"), entry("a.i2p", 2, "y"))));
        refuses(() -> store.prepare(state, Collections.singletonList(entry("A.i2p", 2, "y"))));
        assertTrue(disk.events.isEmpty()); assertArrayEquals(original, disk.current);
    }

    @Test public void commitsAreMonotonicAndCandidatesAreSingleUseStaleAndOwnerBound() throws Exception {
        final var disk = initialized(); final var store = new I2pNamingStore(disk); final var state = store.refresh();
        final var first = store.prepare(state, Collections.singletonList(entry("a.i2p", 2, "replace")));
        final var stale = store.prepare(state, Collections.emptyList());
        assertEquals(I2pNamingStore.CommitStatus.COMMITTED, store.commitAccepted(first).status);
        assertEquals(2, store.refresh().snapshot.generation);
        disk.events.clear();
        assertEquals(I2pNamingStore.CommitStatus.STALE, store.commitAccepted(stale).status);
        assertEquals(Collections.singletonList("read"), disk.events);
        disk.events.clear(); assertEquals(I2pNamingStore.CommitStatus.STALE, store.commitAccepted(first).status);
        assertTrue(disk.events.isEmpty());
        final var foreign = new I2pNamingStore(new MemoryFiles());
        assertEquals(I2pNamingStore.CommitStatus.STALE, foreign.commitAccepted(first).status);
        refuses(() -> foreign.prepare(state, Collections.emptyList()));
        final var delete = store.prepare(store.refresh(), Collections.emptyList());
        assertEquals(3, store.commitAccepted(delete).state.snapshot.generation);
    }

    @Test public void sameGenerationSubstitutionOrDifferentInodeRefusesBeforeWrites() throws Exception {
        for (final boolean replaceIdentity : new boolean[]{true, false}) {
            final var disk = initialized(); final var store = new I2pNamingStore(disk); final var state = store.refresh();
            final var candidate = store.prepare(state, Collections.emptyList());
            if (replaceIdentity) disk.inode++;
            else disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("b.i2p", 2, "other"))));
            disk.events.clear();
            assertEquals(I2pNamingStore.CommitStatus.STALE, store.commitAccepted(candidate).status);
            assertEquals(Collections.singletonList("read"), disk.events);
        }
    }

    @Test public void corruptionMissingAuthorityAndInterruptedStageNeverBecomeEmpty() throws Exception {
        final var disk = initialized(); final var store = new I2pNamingStore(disk);
        disk.current[0] ^= 1;
        final var corrupt = store.refresh(); assertEquals(I2pNamingStore.Status.CORRUPT, corrupt.status); assertNull(corrupt.snapshot);
        refuses(() -> store.prepare(corrupt, Collections.emptyList()));
        disk.current = null;
        assertEquals(I2pNamingStore.Status.AMBIGUOUS, store.refresh().status);
        disk.enrolled = false; disk.next = new byte[]{1};
        assertEquals(I2pNamingStore.Status.AMBIGUOUS, store.refresh().status);
        disk.next = null; disk.ambiguous = true;
        assertEquals(I2pNamingStore.Status.AMBIGUOUS, store.refresh().status);
        assertFalse(disk.events.contains("replace"));
    }

    @Test public void enrollmentAndStageCrashesRemainBlockedWithoutDeletingEvidence() throws Exception {
        for (final String fault : new String[]{"enroll-after", "stage-after", "replace-before"}) {
            final var disk = new MemoryFiles(); final var store = new I2pNamingStore(disk);
            final var candidate = store.prepare(store.refresh(), Collections.singletonList(entry("a.i2p", 1, "source")));
            disk.fault = fault;
            assertEquals(I2pNamingStore.CommitStatus.UNCERTAIN, store.commitAccepted(candidate).status);
            refuses(() -> store.prepare(candidate.previous, Collections.emptyList()));
            disk.fault = null;
            assertEquals(I2pNamingStore.Status.AMBIGUOUS, store.refresh().status);
            assertEquals(I2pNamingStore.Status.AMBIGUOUS, new I2pNamingStore(disk).refresh().status);
            assertNull(disk.current); assertTrue(disk.enrolled);
            if (!fault.equals("enroll-after")) assertNotNull(disk.next);
        }
    }

    @Test public void preRenameFailureRetainsOldBytesButDoesNotSilentlyPromoteOrRemoveNext() throws Exception {
        final var disk = initialized(); final var store = new I2pNamingStore(disk); final var original = disk.current.clone();
        final var candidate = store.prepare(store.refresh(), Collections.singletonList(entry("a.i2p", 2, "replace")));
        disk.fault = "replace-before";
        assertEquals(I2pNamingStore.CommitStatus.UNCERTAIN, store.commitAccepted(candidate).status);
        assertArrayEquals(original, disk.current); assertNotNull(disk.next);
        disk.fault = null;
        assertEquals(I2pNamingStore.Status.AMBIGUOUS, store.refresh().status);
        assertArrayEquals(original, disk.current); assertNotNull(disk.next);
    }

    @Test public void possibleRenameAndParentFsyncFailureRequireExplicitDurableReread() throws Exception {
        for (final String fault : new String[]{"replace-after", "directory-fsync", "read-after-replace"}) {
            final var disk = initialized(); final var store = new I2pNamingStore(disk); final var state = store.refresh();
            final var candidate = store.prepare(state, Collections.singletonList(entry("a.i2p", 2, "replace")));
            disk.fault = fault;
            final var result = store.commitAccepted(candidate);
            assertEquals(I2pNamingStore.CommitStatus.UNCERTAIN, result.status); assertNull(result.state.snapshot);
            assertEquals(2, I2pNamingCodec.decode(disk.current).generation); assertNull(disk.next);
            refuses(() -> store.prepare(state, Collections.emptyList()));
            disk.fault = null; disk.events.clear();
            final var resolved = store.refresh();
            assertEquals(Arrays.asList("read", "directory-fsync", "read"), disk.events);
            assertEquals(I2pNamingStore.Status.PRESENT, resolved.status); assertEquals(2, resolved.snapshot.generation);
            assertEquals(I2pNamingStore.CommitStatus.STALE, store.commitAccepted(candidate).status);
            final var later = store.prepare(resolved, Collections.emptyList());
            assertEquals(3, store.commitAccepted(later).state.snapshot.generation);
        }
    }

    @Test public void refreshMustNotPublishChangesAcrossItsDurabilityBarrier() throws Exception {
        final var disk = initialized(); final var store = new I2pNamingStore(disk);
        disk.changeOnSync = true;
        final var state = store.refresh();
        assertEquals(I2pNamingStore.Status.AMBIGUOUS, state.status); assertNull(state.snapshot);
        refuses(() -> store.prepare(state, Collections.emptyList()));
    }

    @Test public void generationExhaustionAndClosedOwnerCannotMutate() throws Exception {
        final var disk = initialized(); disk.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(Long.MAX_VALUE, Collections.emptyList()));
        final var store = new I2pNamingStore(disk); final var state = store.refresh(); disk.events.clear();
        refuses(() -> store.prepare(state, Collections.singletonList(entry("a.i2p", 1, "source"))));
        assertTrue(disk.events.isEmpty());
        store.close(); assertEquals(I2pNamingStore.Status.UNAVAILABLE, store.refresh().status);
        refuses(() -> store.prepare(state, Collections.emptyList()));
    }

    private static MemoryFiles initialized() throws Exception {
        final var files = new MemoryFiles(); files.enrolled = true; files.inode = 10;
        files.current = I2pNamingCodec.encode(I2pNamingCodec.snapshot(1, Collections.singletonList(entry("a.i2p", 1, "source"))));
        return files;
    }
    private static final class MemoryFiles implements I2pNamingStore.Files {
        boolean enrolled, ambiguous, renamed, changeOnSync;
        byte[] current, next;
        long inode;
        String fault;
        final List<String> events = new ArrayList<>();
        private void failAt(final String point) throws IOException { if (point.equals(fault)) throw new IOException("Injected " + point); }
        @Override public I2pNamingStore.Disk read() throws IOException {
            events.add("read"); if (renamed) failAt("read-after-replace");
            return new I2pNamingStore.Disk(enrolled, next != null, ambiguous, current, current == null ? 0 : 1, current == null ? 0 : inode);
        }
        @Override public void enroll() throws IOException {
            events.add("enroll+fsync"); enrolled = true; failAt("enroll-after");
        }
        @Override public void stage(final byte[] bytes) throws IOException {
            events.add("stage+fsync"); if (next != null) throw new IOException("Exclusive stage exists");
            next = bytes.clone(); failAt("stage-after");
        }
        @Override public void replace(final I2pNamingStore.Disk expected) throws IOException {
            events.add("replace"); failAt("replace-before");
            if (!Arrays.equals(current, expected.current) || (current != null && inode != expected.inode)) throw new IOException("Base changed");
            current = next; next = null; inode++; renamed = true; failAt("replace-after");
        }
        @Override public void syncDirectory() throws IOException {
            events.add("directory-fsync"); failAt("directory-fsync"); if (changeOnSync) { inode++; changeOnSync = false; }
        }
        @Override public void close() { events.add("close"); }
    }
}
