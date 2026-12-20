package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import crypto.crab.app.purl.model.ArchiveAdmissionException;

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

    @Test public void preflightFailureRetainsItsCauseAndNeverAdmitsAProducer() throws Exception {
        try (Harness h = harness(Files::delete)) {
            for (var reason : ArchiveAdmissionException.Reason.values()) {
                var candidate = h.owners.reserve();
                var refusal = new ArchiveAdmissionException(reason);
                assertTrue(h.owners.prepareStageForIntake(candidate, () -> { throw refusal; }));
                h.preparation.run();
                assertSame(refusal, assertThrows(ArchiveAdmissionException.class,
                        () -> h.owners.awaitProducer(candidate)));
                assertEquals(0, h.owners.status().producers);
                h.drain();
                assertEquals(0, h.owners.status().owners);
            }
        }
    }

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

    @Test public void exportSealsExactBytesWithoutAClaimedRendererOrSecondPublication() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var candidate = h.owners.reserve();
            final var ready = h.publish(candidate, "export");
            assertThrows(IOException.class, ready::commit); // No renderer load was issued.
            assertFalse(ready.reader.claimTransfer());
            final var exported = ready.sealForExport();
            assertSame(ready.snapshot, exported.snapshot);
            assertThrows(IOException.class, ready::sealForExport);
            assertThrows(IOException.class, ready::commit);
            assertFalse(ready.reader.attach());
            ready.close(); h.owners.cancel(candidate); h.drain();
            assertEquals(1, h.owners.status().owners);
            assertEquals(0, h.owners.status().readers);
            assertArrayEquals(html("export"), Files.readAllBytes(exported.snapshot.file.toPath()));
            assertEquals("https://owned.invalid/export", exported.snapshot.document.index.links.get(0).url);

            final var otherNamespace = new ArchiveSnapshotNamespace(temporary.newFolder().getCanonicalFile(), true);
            final var other = new ArchiveSnapshotOwners(otherNamespace, Files::delete, h.preparation, h.cleanup);
            try {
                assertThrows(IOException.class, () -> other.prepareTransferReader(exported));
                other.retire(exported); h.drain();
                assertTrue(exported.snapshot.file.exists());
            } finally { other.close(); h.drain(); other.shutdownIfComplete(); }

            h.owners.retire(exported); h.drain();
            assertFalse(exported.snapshot.file.exists()); assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void retiringExportWaitsForOriginalTransferStreamFinally() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "held-export");
            final var exported = ready.sealForExport(); h.drain();
            final var request = h.owners.prepareTransferReader(exported);
            assertNull(request.take()); h.preparation.run(); h.drain();
            final var reader = request.take(); assertNotNull(reader);
            assertFalse(reader.attach()); assertTrue(reader.claimTransfer()); assertFalse(reader.claimTransfer());
            final var reading = new CountDownLatch(1); final var unwind = new CountDownLatch(1);
            final var failure = new AtomicReference<Throwable>();
            final Thread provider = new Thread(() -> {
                try (final var input = new java.io.FileInputStream(reader.snapshot().file)) {
                    assertEquals('<', input.read()); reading.countDown();
                    if (!unwind.await(5, TimeUnit.SECONDS)) throw new IOException("Fixture timeout");
                    assertArrayEquals(java.util.Arrays.copyOfRange(html("held-export"), 1, html("held-export").length),
                            input.readAllBytes());
                } catch (Throwable error) { failure.set(error); }
                finally { reader.close(); }
            }, "owned-export-provider");
            provider.start();
            try {
                assertTrue(reading.await(5, TimeUnit.SECONDS));
                h.owners.retire(exported); h.drain();
                assertTrue(exported.snapshot.file.exists());
                assertEquals(1, h.owners.status().owners); assertEquals(1, h.owners.status().readers);
                assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
                assertThrows(IOException.class, h.owners::shutdownIfComplete);
            } finally { unwind.countDown(); provider.join(5000); }
            assertFalse(provider.isAlive()); assertNull(failure.get());
            h.drain(); assertFalse(exported.snapshot.file.exists());
            assertEquals(0, h.owners.status().owners);
        }
    }

    @Test public void cancelledLateExportReadAndSequentialRetryKeepOriginalCleanupCharged() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var exported = h.publish(h.owners.reserve(), "retry-export").sealForExport(); h.drain();
            final var cancelled = h.owners.prepareTransferReader(exported);
            cancelled.close(); assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
            h.preparation.run(); assertNull(cancelled.take());
            assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
            h.drain(); assertEquals(0, h.owners.status().readers);
            final var next = h.owners.prepareTransferReader(exported); h.preparation.run(); h.drain();
            final var reader = next.take(); assertNotNull(reader); assertNull(next.take());
            next.close(); assertTrue(reader.claimTransfer());
            assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
            try (final var input = new java.io.FileInputStream(reader.snapshot().file)) {
                assertArrayEquals(html("retry-export"), input.readAllBytes());
            } finally { reader.close(); }
            assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
            h.drain(); assertEquals(0, h.owners.status().readers); assertTrue(exported.snapshot.file.exists());
            final var last = h.owners.prepareTransferReader(exported); h.preparation.run();
            last.close(); h.owners.retire(exported); h.drain();
            assertNull(last.take()); assertFalse(exported.snapshot.file.exists());
        }
    }

    @Test public void rendererPublicationCannotBeSubstitutedWithExportAuthority() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var ready = h.publish(h.owners.reserve(), "renderer");
            assertTrue(ready.reader.attach());
            assertThrows(IOException.class, ready::sealForExport);
            assertFalse(ready.reader.claimTransfer());
            final var committed = ready.commit();
            assertThrows(IOException.class, ready::sealForExport);
            h.owners.retire(committed); h.drain(); assertTrue(committed.snapshot.file.exists());
            ready.reader.close(); h.drain(); assertFalse(committed.snapshot.file.exists());
        }
    }

    @Test public void cancelledWorkerAwaitRefusesBeforeLatePreparationAndReclaimsOriginalLease() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var exported = h.publish(h.owners.reserve(), "await").sealForExport(); h.drain();
            final var request = h.owners.prepareTransferReader(exported);
            final var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
            final var started = new CountDownLatch(1);
            try {
                final var waiting = pool.submit(() -> { started.countDown(); return request.await(); });
                assertTrue(started.await(2, TimeUnit.SECONDS));
                assertThrows(java.util.concurrent.TimeoutException.class, () -> waiting.get(100, TimeUnit.MILLISECONDS));
                request.close();
                final var refused = assertThrows(java.util.concurrent.ExecutionException.class,
                        () -> waiting.get(2, TimeUnit.SECONDS));
                assertTrue(refused.getCause() instanceof IOException);
                assertTrue("Original preparation still owns its finite slot", h.owners.status().preparationBusy);
                h.preparation.run(); h.drain();
                assertNull(request.take()); assertEquals(0, h.owners.status().readers);
                final var next = h.owners.prepareTransferReader(exported); h.preparation.run(); h.drain();
                final var reader = next.await(); assertTrue(reader.claimTransfer());
                assertNull(next.take()); assertThrows(IOException.class, next::await);
                try (final var input = new java.io.FileInputStream(reader.snapshot().file)) {
                    assertArrayEquals(html("await"), input.readAllBytes());
                } finally { reader.close(); }
                h.drain(); h.owners.retire(exported); h.drain();
            } finally {
                request.close(); h.owners.retire(exported);
                pool.shutdownNow(); assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
            }
        }
    }

    @Test public void retirementWakesWorkerAwaitWithoutGrantingThePendingReader() throws Exception {
        try (Harness h = harness(Files::delete)) {
            final var exported = h.publish(h.owners.reserve(), "await-stop").sealForExport(); h.drain();
            final var request = h.owners.prepareTransferReader(exported);
            final var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
            final var started = new CountDownLatch(1);
            try {
                final var waiting = pool.submit(() -> { started.countDown(); return request.await(); });
                assertTrue(started.await(2, TimeUnit.SECONDS)); h.owners.retire(exported);
                final var refused = assertThrows(java.util.concurrent.ExecutionException.class,
                        () -> waiting.get(2, TimeUnit.SECONDS));
                assertTrue(refused.getCause() instanceof IOException);
                assertTrue(exported.snapshot.file.exists());
                h.preparation.run(); h.drain(); assertNull(request.take());
                assertFalse(exported.snapshot.file.exists()); assertEquals(0, h.owners.status().owners);
            } finally {
                request.close(); h.owners.retire(exported);
                pool.shutdownNow(); assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
            }
        }
    }

    @Test public void exportsAndImportsShareTheOriginalReservationCeiling() throws Exception {
        try (Harness absent = harness(Files::delete)) {
            assertThrows(IOException.class, absent.owners::reserveExport);
            assertEquals(0, absent.owners.status().owners);
        }
        final var saved = temporary.newFolder("saved").getCanonicalFile();
        final var unrelated = saved.toPath().resolve("existing.mht"); Files.writeString(unrelated, "existing saved bytes");
        try (Harness h = new Harness(namespace(), new ArchiveSnapshotNamespace(saved, true), Files::delete)) {
            final var admitted = new ArrayList<ArchiveSnapshotOwners.Candidate>();
            for (int i = 0; i < ArchiveSnapshotOwners.OWNER_LIMIT; i++)
                admitted.add(i % 2 == 0 ? h.owners.reserve() : h.owners.reserveExport());
            assertEquals(16, h.owners.status().owners);
            assertThrows(IOException.class, h.owners::reserve);
            assertThrows(IOException.class, h.owners::reserveExport);
            for (final var owner : admitted) h.owners.cancel(owner);
            h.drain(); assertEquals(0, h.owners.status().owners);
        }
        assertEquals("existing saved bytes", Files.readString(unrelated));
    }

    @Test public void retainedPublicationWaitsForOriginalTransferCleanupAndPreservesExactSavedFile() throws Exception {
        final var saved = temporary.newFolder("saved").getCanonicalFile();
        final var result = new AtomicReference<java.io.File>();
        try (Harness h = new Harness(namespace(), new ArchiveSnapshotNamespace(saved, true), Files::delete)) {
            final var exported = h.publish(h.owners.reserveExport(), "saved").sealForExport(); h.drain();
            assertTrue(exported.snapshot.file.toPath().startsWith(saved.toPath()));
            final var identity = Files.readAttributes(exported.snapshot.file.toPath(),
                    java.nio.file.attribute.BasicFileAttributes.class).fileKey();
            final var request = h.owners.prepareTransferReader(exported); h.preparation.run(); h.drain();
            final var reader = request.take(); assertNotNull(reader); assertTrue(reader.claimTransfer());
            final var pool = java.util.concurrent.Executors.newSingleThreadExecutor();
            final var started = new CountDownLatch(1);
            try {
                final var publication = pool.submit(() -> { started.countDown(); return h.owners.publishRetained(exported); });
                assertTrue(started.await(2, TimeUnit.SECONDS));
                assertThrows(java.util.concurrent.TimeoutException.class, () -> publication.get(100, TimeUnit.MILLISECONDS));
                try (final var input = new java.io.FileInputStream(reader.snapshot().file)) {
                    assertArrayEquals(html("saved"), input.readAllBytes());
                }
                reader.close(); // Actual streams have closed, but the original lease is not cleaned yet.
                assertThrows(java.util.concurrent.TimeoutException.class, () -> publication.get(100, TimeUnit.MILLISECONDS));
                h.drain(); result.set(publication.get(2, TimeUnit.SECONDS)); h.drain();
                assertEquals(saved, result.get().getParentFile()); assertTrue(result.get().getName().endsWith(".html"));
                assertEquals(identity, Files.readAttributes(result.get().toPath(),
                        java.nio.file.attribute.BasicFileAttributes.class).fileKey());
                assertArrayEquals(html("saved"), Files.readAllBytes(result.get().toPath()));
                assertFalse(exported.snapshot.file.exists()); assertEquals(0, h.owners.status().owners);
                assertThrows(IOException.class, () -> h.owners.prepareTransferReader(exported));
                assertThrows(IOException.class, () -> h.owners.publishRetained(exported));
            } finally {
                reader.close(); h.owners.retire(exported); h.drain();
                pool.shutdownNow(); assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
            }
        }
        assertTrue(result.get().isFile()); assertArrayEquals(html("saved"), Files.readAllBytes(result.get().toPath()));
        try (final var recovery = new ArchiveSnapshotNamespace(saved, true)) {
            recovery.cleanAbandoned(true); // The saved file is outside every temporary incarnation.
            assertArrayEquals(html("saved"), Files.readAllBytes(result.get().toPath()));
        }
    }

    @Test public void cacheReceiptAndCancelledExportCannotPublishRetainedContent() throws Exception {
        final var saved = temporary.newFolder("saved").getCanonicalFile();
        try (Harness h = new Harness(namespace(), new ArchiveSnapshotNamespace(saved, true), Files::delete)) {
            final var cache = h.publish(h.owners.reserve(), "cache").sealForExport(); h.drain();
            assertThrows(IOException.class, () -> h.owners.publishRetained(cache));
            assertTrue(cache.snapshot.file.isFile()); h.owners.retire(cache); h.drain();
            final var cancelled = h.publish(h.owners.reserveExport(), "cancelled").sealForExport(); h.drain();
            h.owners.retire(cancelled);
            assertThrows(IOException.class, () -> h.owners.publishRetained(cancelled));
            h.drain(); assertFalse(cancelled.snapshot.file.exists());
            try (final var files = Files.list(saved.toPath())) {
                assertFalse(files.anyMatch(path -> path.getFileName().toString().startsWith("website-")));
            }
        }
    }

    @Test public void failedExportCleanupRetainsItsSharedAdmissionUntilExplicitRetry() throws Exception {
        final var saved = temporary.newFolder("saved").getCanonicalFile(); final var refuse = new AtomicBoolean(true);
        try (Harness h = new Harness(namespace(), new ArchiveSnapshotNamespace(saved, true), path -> {
            if (refuse.get() && path.getFileName().toString().endsWith(".html")) throw new IOException("Held original export deletion");
            Files.delete(path);
        })) {
            final var exported = h.publish(h.owners.reserveExport(), "held").sealForExport(); h.drain();
            h.owners.retire(exported); h.drain();
            assertTrue(exported.snapshot.file.isFile()); assertEquals(1, h.owners.status().owners);
            assertTrue(h.owners.status().failures > 0);
            final var others = new ArrayList<ArchiveSnapshotOwners.Candidate>();
            for (int i = 1; i < ArchiveSnapshotOwners.OWNER_LIMIT; i++) others.add(h.owners.reserve());
            assertThrows(IOException.class, h.owners::reserveExport);
            refuse.set(false); h.owners.retryCleanup(); h.drain();
            assertFalse(exported.snapshot.file.exists());
            final var newExport = h.owners.reserveExport(); h.owners.cancel(newExport);
            for (final var other : others) h.owners.cancel(other);
            h.drain(); assertEquals(0, h.owners.status().owners);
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
            this(namespace, null, deleter);
        }
        Harness(ArchiveSnapshotNamespace namespace, ArchiveSnapshotNamespace exports,
                ArchiveSnapshotSession.Deleter deleter) {
            this.namespace = namespace; owners = new ArchiveSnapshotOwners(namespace, exports, deleter, preparation, cleanup);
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
