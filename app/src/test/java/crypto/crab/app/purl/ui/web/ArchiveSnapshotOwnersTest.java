package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Controlled finite slots plus actual files, streams, blocked I/O and identities. */
public class ArchiveSnapshotOwnersTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void processCeilingIncludesReservationsAndNeverEvictsCurrent() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "kept-current");
            ready.reader.attach(); final var committed = ready.commit();
            List<ArchiveSnapshotOwners.Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < 15; i++) candidates.add(h.owners.reserve());
            assertThrows(IOException.class, h.owners::reserve);
            assertEquals(16, h.owners.status().owners);
            for (final var candidate : candidates) h.owners.cancel(candidate);
            assertEquals(16, h.owners.status().owners); // Logical cancellation does not forget ownership.
            assertTrue(committed.snapshot.file.isFile());
            assertArrayEquals(html("kept-current"), Files.readAllBytes(committed.snapshot.file.toPath()));
            h.drain(); assertEquals(1, h.owners.status().owners);
            final var admitted = h.owners.reserve(); assertNotNull(admitted); h.owners.cancel(admitted);
            h.owners.retire(committed); ready.reader.close(); h.drain();
            assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void busyPreparationHasNoQueueAndCanceledLateStageIsReclaimed() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var one = h.owners.reserve(); final var two = h.owners.reserve();
            assertTrue(h.owners.prepareStage(one));
            assertFalse(h.owners.prepareStage(two)); assertEquals(1, h.preparation.submissions);
            h.owners.cancel(one);
            assertThrows(IOException.class, () -> h.owners.awaitProducer(one));
            h.preparation.run(); h.drain();
            assertNull(h.owners.ready(one)); assertEquals(1, h.owners.status().owners);
            assertTrue(h.owners.prepareStage(two)); h.preparation.run(); h.drain();
            final var producer = h.owners.awaitProducer(two);
            assertTrue(producer.file().isFile()); producer.close(); h.drain();
            assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void cancelReadyWithoutAnyUiCallbackDeletesOnlyCandidateBytes() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var candidate = h.owners.reserve(); final var ready = h.publish(candidate, "orphan");
            Path file = ready.snapshot.file.toPath();
            h.owners.cancel(candidate); assertNull(h.owners.ready(candidate));
            assertFalse(ready.reader.attach()); assertThrows(IOException.class, ready::commit);
            h.drain(); assertFalse(Files.exists(file)); assertEquals(0, h.owners.status().owners);
            ready.close(); ready.reader.close(); h.drain(); assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void canceledReplacementCannotReplaceRetainedCommittedBytesOrIndex() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var a = h.owners.reserve(); final var readyA = h.publish(a, "old");
            assertTrue(readyA.reader.attach()); final var committed = readyA.commit();
            Object identity = Files.readAttributes(committed.snapshot.file.toPath(),
                    java.nio.file.attribute.BasicFileAttributes.class).fileKey();
            final var b = h.owners.reserve(); final var readyB = h.publish(b, "cancelled");
            h.owners.cancel(b); h.drain();
            assertFalse(readyB.snapshot.file.exists()); assertTrue(committed.snapshot.file.isFile());
            assertArrayEquals(html("old"), Files.readAllBytes(committed.snapshot.file.toPath()));
            assertEquals(identity, Files.readAttributes(committed.snapshot.file.toPath(),
                    java.nio.file.attribute.BasicFileAttributes.class).fileKey());
            readyA.reader.close(); h.drain(); // Renderer destruction preserves committed current.
            final var request = h.owners.prepareReader(committed); h.preparation.run(); h.drain();
            final var next = request.take(); assertNotNull(next); assertTrue(next.attach());
            assertSame(committed.snapshot.document, next.snapshot().document);
            assertEquals("https://owned.invalid/old", next.snapshot().document.index.links.get(0).url);
            assertArrayEquals(html("old"), Files.readAllBytes(next.snapshot().file.toPath()));
            h.owners.retire(committed); h.drain(); assertTrue(committed.snapshot.file.exists());
            next.close(); next.close(); h.drain(); assertFalse(committed.snapshot.file.exists());
        }
    }

    @Test public void attachedUncommittedRendererKeepsBytesUntilDestroyEvenAfterRefusal() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var candidate = h.owners.reserve(); final var ready = h.publish(candidate, "touched");
            assertTrue(ready.reader.attach());
            h.owners.cancel(candidate); ready.close(); h.drain();
            assertTrue(ready.snapshot.file.exists()); assertEquals(1, h.owners.status().readers);
            assertThrows(IOException.class, ready::commit);
            ready.reader.close(); h.drain(); assertFalse(ready.snapshot.file.exists());
        }
    }

    @Test public void providerFinallyIsOnlyStageReleaseAfterCancelAndStreamClosure() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var candidate = h.owners.reserve(); final var producer = h.producer(candidate);
            Path stage = producer.file().toPath();
            CountDownLatch writing = new CountDownLatch(1), unwind = new CountDownLatch(1);
            AtomicReference<Throwable> error = new AtomicReference<>();
            Thread provider = new Thread(() -> {
                try {
                    try (FileOutputStream output = new FileOutputStream(stage.toFile())) {
                        output.write(html("provider")); writing.countDown();
                        if (!unwind.await(5, TimeUnit.SECONDS)) throw new IOException("Fixture timeout");
                        assertTrue(Files.exists(stage));
                    }
                } catch (Throwable failure) { error.set(failure); }
                finally { producer.close(); }
            }, "owned-provider-fixture");
            provider.start();
            try {
                assertTrue(writing.await(5, TimeUnit.SECONDS));
                h.owners.cancel(candidate); h.drain();
                assertTrue(Files.exists(stage)); assertEquals(1, h.owners.status().producers);
                assertThrows(IOException.class, () -> h.owners.awaitProducer(candidate));
                assertFalse(producer.prepare("late.html", document("provider")));
            } finally { unwind.countDown(); provider.join(5000); }
            assertFalse(provider.isAlive()); assertNull(error.get());
            h.drain(); assertFalse(Files.exists(stage)); assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void blockedDeletionRetainsSlotAndDoesNotBlockIndependentPreparationOrStatus() throws Exception {
        CountDownLatch deleting = new CountDownLatch(1), unblock = new CountDownLatch(1);
        AtomicBoolean block = new AtomicBoolean();
        try (Harness h = harness(path -> {
            if (block.get()) {
                deleting.countDown();
                try { if (!unblock.await(5, TimeUnit.SECONDS)) throw new IOException("Fixture timeout"); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
            }
            Files.delete(path);
        })) {
            final var old = h.publish(h.owners.reserve(), "old"); block.set(true); old.close();
            AtomicReference<Throwable> error = new AtomicReference<>();
            Thread cleaning = new Thread(() -> { try { h.cleanup.run(); } catch (Throwable failure) { error.set(failure); } },
                    "owned-cleanup-fixture");
            cleaning.start();
            try {
                assertTrue(deleting.await(5, TimeUnit.SECONDS));
                assertTrue(h.owners.status().cleanupBusy); assertEquals(1, h.owners.status().owners);
                final var candidate = h.owners.reserve(); assertTrue(h.owners.prepareStage(candidate));
                h.preparation.run(); final var producer = h.owners.awaitProducer(candidate);
                assertTrue(producer.file().isFile());
                Files.write(producer.file().toPath(), html("local"));
                assertTrue(producer.prepare("local.html", document("local"))); producer.close(); h.preparation.run();
                final var local = h.owners.ready(candidate); assertNotNull(local);
                assertArrayEquals(html("local"), Files.readAllBytes(local.snapshot.file.toPath()));
                h.owners.cancel(candidate); assertEquals(2, h.owners.status().owners);
                assertEquals(1, h.cleanup.submissionsAfterLastRun()); // No replacement cleanup task while blocked.
            } finally { block.set(false); unblock.countDown(); cleaning.join(5000); }
            assertFalse(cleaning.isAlive()); assertNull(error.get()); h.drain();
            assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void failedDeletionCountsTowardProcessCapUntilExplicitRetry() throws Exception {
        AtomicBoolean fail = new AtomicBoolean(true);
        try (Harness h = harness(path -> { if (fail.get()) throw new IOException("Owned fixture failure"); Files.delete(path); })) {
            List<Path> files = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                final var ready = h.publish(h.owners.reserve(), "one-" + i);
                files.add(ready.snapshot.file.toPath()); ready.close(); h.drain();
            }
            assertEquals(16, h.owners.status().owners); assertEquals(16, h.owners.status().failures);
            assertThrows(IOException.class, h.owners::reserve);
            fail.set(false);
            h.owners.close(); h.drain(); // Does not silently retry prior failures.
            for (Path file : files) assertTrue(Files.exists(file));
            h.owners.retryCleanup(); h.drain();
            for (Path file : files) assertFalse(Files.exists(file));
            assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void staleOrOrphanReaderPreparationReleasesWithoutRendererCallback() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "current"); ready.reader.attach();
            final var committed = ready.commit(); ready.reader.close(); h.drain();
            final var orphan = h.owners.prepareReader(committed); orphan.close();
            h.preparation.run(); h.drain(); assertNull(orphan.take()); assertEquals(0, h.owners.status().readers);
            assertTrue(committed.snapshot.file.isFile());
            final var stale = h.owners.prepareReader(committed); h.owners.retire(committed);
            h.preparation.run(); h.drain(); assertNull(stale.take());
            assertFalse(committed.snapshot.file.exists()); assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void namespaceManifestIdentityFailureRemainsOwnedForExplicitRetry() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "current");
            Path manifest;
            try (final var entries = Files.newDirectoryStream(h.namespace.incarnation(), "*.owner")) {
                manifest = entries.iterator().next();
            }
            Path preserved = temporary.getRoot().toPath().resolve("manifest-inode");
            Files.move(manifest, preserved); Files.write(manifest, new byte[]{9});
            ready.close(); h.drain(); assertEquals(1, h.owners.status().owners);
            assertEquals(1, h.owners.status().failures); assertArrayEquals(new byte[]{9}, Files.readAllBytes(manifest));
            Files.delete(manifest); Files.move(preserved, manifest);
            h.owners.retryCleanup(); h.drain(); assertEquals(0, h.owners.status().owners);
            assertFalse(Files.exists(manifest));
        }
    }

    @Test public void borrowedStageIdentityRefusalNeverDeletesSubstituteOrSource() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var candidate = h.owners.reserve(); final var producer = h.producer(candidate);
            Path stage = producer.file().toPath(), original = temporary.getRoot().toPath().resolve("stage-inode");
            Files.move(stage, original); Files.write(stage, html("borrowed"));
            assertTrue(producer.prepare("borrowed.html", document("borrowed"))); producer.close();
            h.preparation.run(); h.drain();
            assertNull(h.owners.ready(candidate)); assertNotNull(h.owners.failure(candidate));
            assertArrayEquals(html("borrowed"), Files.readAllBytes(stage)); assertEquals(1, h.owners.status().owners);
            Files.delete(stage); Files.move(original, stage); h.owners.retryCleanup(); h.drain();
            assertEquals(0, h.owners.status().owners); assertFalse(Files.exists(stage));
        }
    }

    @Test public void rejectingSlotsRefuseWithoutQueueAndExposeCleanupForExplicitKick() throws Exception {
        final var namespace = namespace();
        final var preparation = new Slot();
        final var cleanup = new Slot();
        final var owners = new ArchiveSnapshotOwners(namespace, Files::delete, preparation, cleanup);
        final var candidate = owners.reserve(); preparation.reject = true;
        assertFalse(owners.prepareStage(candidate)); assertFalse(owners.status().preparationBusy);
        cleanup.run();
        cleanup.reject = true; owners.cancel(candidate);
        assertTrue(owners.status().cleanupRequested); assertFalse(owners.status().cleanupBusy);
        assertEquals(1, owners.status().owners); cleanup.reject = false;
        owners.retryCleanup(); cleanup.run(); owners.close(); cleanup.run(); owners.shutdownIfComplete();
    }

    @Test public void startupScanUsesSameCoalescedCleanupSlotAndRequiresMainIdentity() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage(); old.recordStage(entry, stage); old.close();
        try (Harness h = harness(Files::delete)) {
            assertThrows(IOException.class, () -> h.owners.requestAbandonedScan(false));
            assertEquals(0, h.cleanup.submissions);
            h.owners.requestAbandonedScan(true); h.owners.requestAbandonedScan(true);
            assertEquals(1, h.cleanup.submissions);
            assertNull(h.owners.lastScan()); h.drain();
            assertNull(h.owners.scanFailure()); assertEquals(1, h.owners.lastScan().removed);
            assertFalse(stage.file().exists());
        }
    }

    @Test public void closedRegistryRefusesAuthorityButWaitsForAttachedRendererAndProducer() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "current"); ready.reader.attach();
            final var current = ready.commit();
            final var candidate = h.owners.reserve(); final var producer = h.producer(candidate);
            Path stage = producer.file().toPath();
            h.owners.close(); assertThrows(IOException.class, h.owners::reserve); h.drain();
            assertThrows(IOException.class, () -> h.owners.prepareReader(current));
            assertThrows(IOException.class, h.owners::shutdownIfComplete);
            assertTrue(current.snapshot.file.exists()); assertTrue(Files.exists(stage));
            ready.reader.close(); producer.close(); h.drain();
            assertEquals(0, h.owners.status().owners);
        }
    }

    private Harness harness(ArchiveSnapshotSession.Deleter deleter) throws IOException { return new Harness(namespace(), deleter); }
    private ArchiveSnapshotNamespace namespace() throws IOException {
        return new ArchiveSnapshotNamespace(temporary.getRoot().getCanonicalFile(), true);
    }
    private static byte[] html(String label) {
        return ("<html><body><a href='https://owned.invalid/" + label + "'>" + label + " café</a></body></html>")
                .getBytes(StandardCharsets.UTF_8);
    }
    private static ArchiveDocument document(String label) throws IOException {
        return ArchiveDocument.read(new ByteArrayInputStream(html(label)), () -> false);
    }
    private static final class Slot implements Executor {
        private Runnable pending;
        int submissions, lastRunSubmission;
        boolean reject;
        @Override public synchronized void execute(Runnable command) {
            if (reject || pending != null) throw new RejectedExecutionException("Finite fixture slot");
            submissions++; pending = command;
        }
        synchronized boolean pending() { return pending != null; }
        void run() {
            final Runnable operation;
            synchronized (this) { operation = pending; pending = null; lastRunSubmission = submissions; }
            assertNotNull("Expected one finite task", operation); operation.run();
        }
        synchronized int submissionsAfterLastRun() { return submissions - lastRunSubmission + 1; }
    }
    private static final class Harness implements AutoCloseable {
        final ArchiveSnapshotNamespace namespace;
        final Slot preparation = new Slot(), cleanup = new Slot();
        final ArchiveSnapshotOwners owners;
        Harness(ArchiveSnapshotNamespace namespace, ArchiveSnapshotSession.Deleter deleter) {
            this.namespace = namespace; owners = new ArchiveSnapshotOwners(namespace, deleter, preparation, cleanup);
        }
        ArchiveSnapshotOwners.Producer producer(ArchiveSnapshotOwners.Candidate candidate) throws Exception {
            assertTrue(owners.prepareStage(candidate)); preparation.run(); drain(); return owners.awaitProducer(candidate);
        }
        ArchiveSnapshotOwners.Ready publish(ArchiveSnapshotOwners.Candidate candidate, String label) throws Exception {
            final var producer = producer(candidate);
            Files.write(producer.file().toPath(), html(label));
            assertTrue(producer.prepare(label + ".html", document(label))); producer.close();
            preparation.run(); drain();
            final var ready = owners.ready(candidate); assertNotNull(ready); return ready;
        }
        void drain() { while (cleanup.pending()) cleanup.run(); }
        @Override public void close() throws Exception {
            owners.close(); if (preparation.pending()) preparation.run(); drain(); owners.retryCleanup(); drain();
            owners.shutdownIfComplete();
        }
    }
}
