package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Real owned files and streams; no mocked filesystem or Android lifecycle claims. */
public class ArchiveSnapshotSessionTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void rendererReleasePreservesCurrentBytesForAnotherRenderer() throws Exception {
        final var session = session("session");
        final var snapshot = publish(session, "one");
        final var first = session.acquireCurrent();
        assertSame(snapshot, first.snapshot());
        assertEquals(html("one"), Files.readString(snapshot.file.toPath()));
        first.close();
        assertTrue(snapshot.file.isFile());
        assertSame(snapshot, session.current());
        try (final var second = session.acquireCurrent()) {
            assertSame(snapshot.document, second.snapshot().document);
            assertEquals("one.html", second.snapshot().name);
            assertEquals(html("one"), Files.readString(second.snapshot().file.toPath()));
        }
        session.close();
        assertFalse(snapshot.file.exists());
        assertTrue(session.status().complete);
        assertFalse(root("session").exists());
    }

    @Test public void replacementRetainsOldExactBytesUntilEveryOldReaderReleases() throws Exception {
        final var deletes = new AtomicInteger();
        final var oldFile = new java.util.concurrent.atomic.AtomicReference<Path>();
        final var session = new ArchiveSnapshotSession(root("session"), path -> {
            if (path.equals(oldFile.get())) deletes.incrementAndGet();
            Files.delete(path);
        });
        final var old = publish(session, "old"); oldFile.set(old.file.toPath());
        final var first = session.acquireCurrent(); final var second = session.acquireCurrent();
        final var replacement = publish(session, "replacement");
        assertSame(replacement, session.current());
        assertTrue(old.file.exists());
        assertEquals(html("old"), Files.readString(first.snapshot().file.toPath()));
        first.close();
        assertTrue(old.file.exists()); assertEquals(0, deletes.get());
        second.close();
        assertFalse(old.file.exists()); assertEquals(1, deletes.get());
        assertTrue(replacement.file.exists());
        first.close(); second.close();
        assertEquals(1, deletes.get());
        session.close(); assertTrue(session.status().complete);
    }

    @Test public void sessionCloseRefusesNewAuthorityAndWaitsForReaderRelease() throws Exception {
        final var session = session("session");
        final var snapshot = publish(session, "one");
        final var reader = session.acquireCurrent();
        session.close();
        assertTrue(session.status().closed); assertFalse(session.status().complete);
        assertNull(session.current()); assertTrue(snapshot.file.exists());
        assertThrows(IOException.class, session::createStage);
        assertThrows(IOException.class, session::acquireCurrent);
        assertEquals(html("one"), Files.readString(reader.snapshot().file.toPath()));
        reader.close();
        assertTrue(session.status().complete); assertFalse(snapshot.file.exists());
    }

    @Test public void liveProducerRetainsStagingAcrossCloseAndCannotPublishLate() throws Exception {
        final var session = session("session");
        final var stage = session.createStage();
        Files.writeString(stage.file().toPath(), html("pending"));
        session.close();
        assertEquals(1, session.status().producers); assertFalse(session.status().complete);
        assertTrue(stage.file().exists());
        assertThrows(IOException.class, () -> session.adopt(stage, "late", document("pending")));
        assertTrue(stage.file().exists());
        stage.close(); stage.close();
        assertTrue(session.status().complete); assertFalse(stage.file().exists());
        assertEquals(0, session.status().producers);
    }

    @Test public void duplicateAdoptionAndLateHandleReleaseNeverRetirePublishedCurrent() throws Exception {
        final var session = session("session");
        final var stage = session.createStage();
        Files.writeString(stage.file().toPath(), html("one"));
        final var snapshot = session.adopt(stage, "one", document("one"));
        assertFalse(stage.file().exists());
        assertTrue(snapshot.file.getName().endsWith(".html"));
        assertThrows(IOException.class, () -> session.adopt(stage, "again", document("one")));
        stage.close(); stage.close();
        assertSame(snapshot, session.current()); assertTrue(snapshot.file.exists());
        final var reader = session.acquireCurrent(); reader.close(); reader.close();
        assertEquals(0, session.status().readers); assertTrue(snapshot.file.exists());
        session.close(); assertTrue(session.status().complete);
    }

    @Test public void existingBorrowedRootAndOutsideStageAreNeverAdoptedOrDeleted() throws Exception {
        final var borrowedRoot = temporary.newFolder("borrowed");
        final var borrowed = new File(borrowedRoot, "borrowed.html");
        Files.writeString(borrowed.toPath(), "borrowed bytes");
        assertThrows(IOException.class, () -> new ArchiveSnapshotSession(borrowedRoot));
        assertEquals("borrowed bytes", Files.readString(borrowed.toPath()));
        final var owner = session("owner"); final var other = session("other");
        final var outside = other.createStage(); Files.writeString(outside.file().toPath(), html("outside"));
        assertThrows(IOException.class, () -> owner.adopt(outside, "outside", document("outside")));
        assertEquals(html("outside"), Files.readString(outside.file().toPath()));
        assertEquals(0, owner.status().ownedFiles);
        owner.close();
        assertTrue(outside.file().exists()); assertTrue(borrowed.exists());
        outside.close(); other.close();
        assertTrue(owner.status().complete); assertTrue(other.status().complete);
    }

    @Test public void relativeDotAndSymlinkRootOrAncestorAreRejectedWithoutBorrowedChanges() throws Exception {
        assertThrows(IOException.class, () -> new ArchiveSnapshotSession(new File("relative-root")));
        assertThrows(IOException.class, () -> new ArchiveSnapshotSession(new File(temporary.getRoot(), "child/../session")));
        final var borrowed = temporary.newFolder("borrowed").toPath();
        final var data = Files.writeString(borrowed.resolve("keep"), "private borrowed data");
        final var link = temporary.getRoot().toPath().resolve("link"); Files.createSymbolicLink(link, borrowed);
        assertThrows(IOException.class, () -> new ArchiveSnapshotSession(link.toFile()));
        assertThrows(IOException.class, () -> new ArchiveSnapshotSession(link.resolve("new-child").toFile()));
        assertTrue(Files.isSymbolicLink(link)); assertFalse(Files.exists(borrowed.resolve("new-child")));
        assertEquals("private borrowed data", Files.readString(data));
    }

    @Test public void substitutedRegularFileCannotGainAdoptionOrCleanupAuthority() throws Exception {
        final var session = session("session");
        final var stage = session.createStage(); Files.writeString(stage.file().toPath(), html("owned"));
        final var kept = temporary.getRoot().toPath().resolve("owned-original");
        Files.move(stage.file().toPath(), kept);
        Files.writeString(stage.file().toPath(), "unowned replacement");
        assertThrows(IOException.class, () -> session.adopt(stage, "borrowed", document("owned")));
        stage.close(); session.close();
        assertFalse(session.status().complete); assertEquals(1, session.status().failedFiles);
        assertEquals("unowned replacement", Files.readString(stage.file().toPath()));
        assertEquals(html("owned"), Files.readString(kept));
        // Test owner restores the exact original inode; the session retries only its entry.
        Files.delete(stage.file().toPath()); Files.move(kept, stage.file().toPath());
        session.retryCleanup(); assertTrue(session.status().complete);
    }

    @Test public void substitutedSymlinkNeverDeletesBorrowedTargetOrTheUnknownLink() throws Exception {
        final var session = session("session"); final var stage = session.createStage();
        final var borrowed = Files.writeString(temporary.getRoot().toPath().resolve("borrowed"), "keep");
        Files.delete(stage.file().toPath()); Files.createSymbolicLink(stage.file().toPath(), borrowed);
        assertThrows(IOException.class, () -> session.adopt(stage, "linked", document("one")));
        stage.close(); session.close(); session.retryCleanup();
        assertEquals(1, session.status().failedFiles); assertFalse(session.status().complete);
        assertTrue(Files.isSymbolicLink(stage.file().toPath()));
        assertEquals("keep", Files.readString(borrowed));
    }

    @Test public void replacedRootCannotCauseUnknownFileDeletion() throws Exception {
        final var root = root("session"); final var session = new ArchiveSnapshotSession(root);
        final var stage = session.createStage(); Files.writeString(stage.file().toPath(), html("owned"));
        final var preserved = temporary.getRoot().toPath().resolve("preserved-root");
        Files.move(root.toPath(), preserved); Files.createDirectory(root.toPath());
        Files.writeString(stage.file().toPath(), "unknown new root bytes");
        stage.close(); session.close(); session.retryCleanup();
        assertEquals(1, session.status().failedFiles); assertFalse(session.status().complete);
        assertEquals("unknown new root bytes", Files.readString(stage.file().toPath()));
        assertEquals(html("owned"), Files.readString(preserved.resolve(stage.file().getName())));
    }

    @Test public void failedDeletionRemainsOwnedUntilExplicitRetryWithoutAutomaticReattempts() throws Exception {
        final var attempts = new AtomicInteger(); final var fail = new AtomicBoolean(true);
        final var session = new ArchiveSnapshotSession(root("session"), path -> {
            if (path.getFileName().toString().endsWith(".html")) {
                attempts.incrementAndGet(); if (fail.get()) throw new IOException("Owned synthetic delete failure");
            }
            Files.delete(path);
        });
        final var snapshot = publish(session, "one");
        session.close();
        assertEquals(1, attempts.get()); assertEquals(1, session.status().failedFiles);
        assertTrue(snapshot.file.exists()); assertFalse(session.status().complete);
        session.close(); session.status(); assertEquals(1, attempts.get());
        fail.set(false); session.retryCleanup();
        assertEquals(2, attempts.get()); assertFalse(snapshot.file.exists());
        assertTrue(session.status().complete);
    }

    @Test public void unknownRootChildIsPreservedAndEmptyRootFailureCanBeExplicitlyRetried() throws Exception {
        final var session = session("session"); final var snapshot = publish(session, "one");
        final var unknown = Files.writeString(root("session").toPath().resolve("unowned"), "keep unknown");
        session.close();
        assertFalse(snapshot.file.exists()); assertTrue(Files.exists(unknown));
        assertEquals("keep unknown", Files.readString(unknown));
        assertTrue(session.status().rootCleanupFailed); assertFalse(session.status().complete);
        Files.delete(unknown); session.retryCleanup();
        assertTrue(session.status().complete); assertFalse(root("session").exists());
    }

    @Test public void failedRenameNeverOverwritesUnknownDestinationOrReplacesCurrent() throws Exception {
        final var session = session("session"); final var current = publish(session, "old");
        final var stage = session.createStage(); Files.writeString(stage.file().toPath(), html("new"));
        final var collision = Path.of(stage.file().getPath() + ".html"); Files.writeString(collision, "unknown collision");
        assertThrows(IOException.class, () -> session.adopt(stage, "new", document("new")));
        assertSame(current, session.current()); assertTrue(current.file.exists());
        assertEquals(html("new"), Files.readString(stage.file().toPath()));
        assertEquals("unknown collision", Files.readString(collision));
        stage.close(); session.close();
        assertTrue(Files.exists(collision)); assertTrue(session.status().rootCleanupFailed);
        Files.delete(collision); session.retryCleanup(); assertTrue(session.status().complete);
    }

    @Test public void currentMutationRefusesNewReadersAndDoesNotPretendToRetainOriginalBytes() throws Exception {
        final var session = session("session"); final var snapshot = publish(session, "one");
        Files.writeString(snapshot.file.toPath(), "different bytes of different length");
        assertThrows(IOException.class, session::acquireCurrent);
        assertEquals(0, session.status().readers); assertTrue(snapshot.file.exists());
        session.close(); assertTrue(session.status().complete);
    }

    @Test public void ownershipAndReaderBoundsRefuseWithoutEvictingLiveFilesOrLeases() throws Exception {
        final var session = session("session");
        final var legacy = crypto.crab.app.purl.model.ArchiveLimitsTest.legacyAllowance();
        final var budget = new ArchiveDiskBudget();
        final var stages = new ArrayList<ArchiveSnapshotSession.Stage>();
        for (int i = 0; i < ArchiveSnapshotSession.FILE_LIMIT; i++) stages.add(session.createStage(legacy, budget));
        assertThrows(IOException.class, () -> session.createStage(legacy, budget));
        for (final var stage : stages) {
            assertTrue(stage.file().isFile());
            assertNotNull(Files.readAttributes(stage.file().toPath(), BasicFileAttributes.class).fileKey());
        }
        stages.remove(0).close();
        final var replacement = session.createStage(legacy, budget);
        Files.writeString(replacement.file().toPath(), html("one"));
        final var snapshot = session.adopt(replacement, "one", document("one"));
        final var readers = new ArrayList<ArchiveSnapshotSession.Lease>();
        for (int i = 0; i < ArchiveSnapshotSession.READER_LIMIT; i++) readers.add(session.acquireCurrent());
        assertThrows(IOException.class, session::acquireCurrent);
        assertEquals(html("one"), Files.readString(snapshot.file.toPath()));
        readers.remove(0).close();
        readers.add(session.acquireCurrent());
        session.close();
        assertTrue(snapshot.file.exists()); assertFalse(session.status().complete);
        for (final var reader : readers) reader.close();
        for (final var stage : stages) stage.close();
        assertTrue(session.status().complete);
    }

    @Test public void silentDeleteFailureKeepsExactOwnershipUntilVerifiedRemoval() throws Exception {
        final var silent = new AtomicBoolean(true);
        final var session = new ArchiveSnapshotSession(root("session"), path -> {
            if (!silent.get()) Files.delete(path);
        });
        final var snapshot = publish(session, "one");
        session.close();
        assertTrue(snapshot.file.exists()); assertEquals(1, session.status().failedFiles);
        assertFalse(session.status().complete);
        silent.set(false); session.retryCleanup();
        assertFalse(snapshot.file.exists()); assertTrue(session.status().complete);
    }

    @Test public void stagingInputLimitIsCheckedBeforePublicationWithoutDroppingProducer() throws Exception {
        final var session = session("session"); final var stage = session.createStage();
        try (final var file = new RandomAccessFile(stage.file(), "rw")) { file.setLength((long) ArchiveDocument.INPUT_LIMIT + 1); }
        assertThrows(IOException.class, () -> session.adopt(stage, "oversized", document("one")));
        assertNull(session.current()); assertTrue(stage.file().exists());
        assertEquals(1, session.status().producers);
        stage.close(); session.close(); assertTrue(session.status().complete);
    }

    @Test(timeout = 8000) public void blockedCleanupNeverHoldsStateLockOrStartsDuplicateDeletion() throws Exception {
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var attempts = new AtomicInteger(); final var blockPath = new java.util.concurrent.atomic.AtomicReference<Path>();
        final var session = new ArchiveSnapshotSession(root("session"), path -> {
            if (path.equals(blockPath.get())) {
                attempts.incrementAndGet(); entered.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new IOException("Fixture release timeout"); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
            }
            Files.delete(path);
        });
        final var old = publish(session, "old"); blockPath.set(old.file.toPath());
        final var pool = Executors.newFixedThreadPool(2);
        try {
            final var replace = pool.submit(() -> publish(session, "new"));
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            final var observe = pool.submit(() -> {
                assertEquals(1, session.status().cleaningFiles);
                try (final var reader = session.acquireCurrent()) {
                    assertEquals(html("new"), Files.readString(reader.snapshot().file.toPath()));
                }
                session.retryCleanup(); // Already-cleaning old bytes are not attempted twice.
                session.close();
                assertFalse(session.status().complete);
                return session.status().cleaningFiles;
            });
            assertEquals(Integer.valueOf(1), observe.get(2, TimeUnit.SECONDS));
            assertEquals(1, attempts.get()); assertTrue(old.file.exists());
            release.countDown(); replace.get(2, TimeUnit.SECONDS);
            assertFalse(old.file.exists()); assertEquals(1, attempts.get());
            assertTrue(session.status().complete);
        } finally {
            release.countDown(); pool.shutdownNow(); assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
            session.close(); session.retryCleanup();
        }
    }

    @Test public void mhtMetadataAndExtensionComeFromActualParsedBytes() throws Exception {
        final var bytes = ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=fixture\r\n\r\n"
                + "--fixture\r\nContent-Type: text/html; charset=UTF-8\r\n"
                + "Content-Location: https://saved.invalid/\r\n\r\n"
                + "<html><body><a href='/one'>One</a></body></html>\r\n--fixture--\r\n")
                .getBytes(StandardCharsets.UTF_8);
        final var session = session("session"); final var stage = session.createStage(); Files.write(stage.file().toPath(), bytes);
        final ArchiveDocument document;
        try (final var input = Files.newInputStream(stage.file().toPath())) { document = ArchiveDocument.read(input, () -> false); }
        final var snapshot = session.adopt(stage, "source.mhtml", document);
        assertEquals(ArchiveDocument.Format.MHT, snapshot.document.format);
        assertTrue(snapshot.file.getName().endsWith(".mht"));
        assertEquals("https://saved.invalid/one", snapshot.document.index.links.get(0).url);
        try (final var reader = session.acquireCurrent()) { assertArrayEquals(bytes, Files.readAllBytes(reader.snapshot().file.toPath())); }
        session.close(); assertTrue(session.status().complete);
    }

    @Test public void retainedPublicationMovesExactImmutableFileAfterLastReaderAndSurvivesClose() throws Exception {
        final var session = session("session"); final var snapshot = publish(session, "saved");
        final var identity = Files.readAttributes(snapshot.file.toPath(), BasicFileAttributes.class).fileKey();
        final var destination = new File(temporary.newFolder("saved"), "saved.html");
        final var reader = session.acquireCurrent();
        assertThrows(IOException.class, () -> session.publishCurrent(destination));
        assertFalse(destination.exists()); assertTrue(snapshot.file.isFile());
        assertEquals(html("saved"), Files.readString(reader.snapshot().file.toPath()));
        reader.close();
        assertEquals(destination, session.publishCurrent(destination));
        assertEquals(identity, Files.readAttributes(destination.toPath(), BasicFileAttributes.class).fileKey());
        assertEquals(html("saved"), Files.readString(destination.toPath()));
        assertFalse(snapshot.file.exists()); assertNull(session.current());
        assertThrows(IOException.class, session::acquireCurrent);
        assertEquals(0, session.status().ownedFiles);
        session.close(); assertTrue(session.status().complete);
        assertTrue(destination.isFile()); assertEquals(html("saved"), Files.readString(destination.toPath()));
    }

    @Test public void retainedPublicationRefusesLiveProducerExistingDestinationAndChangedBytes() throws Exception {
        final var session = session("session"); final var snapshot = publish(session, "saved");
        final var pending = session.createStage();
        final var saved = temporary.newFolder("saved"); final var destination = new File(saved, "saved.html");
        assertThrows(IOException.class, () -> session.publishCurrent(destination));
        assertFalse(destination.exists()); pending.close();
        Files.writeString(destination.toPath(), "existing unrelated saved file");
        assertThrows(IOException.class, () -> session.publishCurrent(destination));
        assertEquals("existing unrelated saved file", Files.readString(destination.toPath()));
        assertEquals(html("saved"), Files.readString(snapshot.file.toPath()));
        Files.writeString(snapshot.file.toPath(), "changed exact inode and different length");
        final var fresh = new File(saved, "fresh.html");
        assertThrows(IOException.class, () -> session.publishCurrent(fresh));
        assertFalse(fresh.exists()); session.close(); assertTrue(session.status().complete);
        assertEquals("existing unrelated saved file", Files.readString(destination.toPath()));
    }

    @Test public void heldSavedPublicationRefusesNewReadersProducersAndSecondPublication() throws Exception {
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var calls = new AtomicInteger();
        final var session = new ArchiveSnapshotSession(root("session"), Files::delete, (source, destination) -> {
            calls.incrementAndGet(); entered.countDown();
            try { if (!release.await(2, TimeUnit.SECONDS)) throw new IOException("Held publication not released"); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
            Files.move(source, destination, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        });
        final var snapshot = publish(session, "saved");
        final var saved = temporary.newFolder("saved"); final var destination = new File(saved, "saved.html");
        final var pool = Executors.newSingleThreadExecutor();
        try {
            final var publication = pool.submit(() -> session.publishCurrent(destination));
            assertTrue(entered.await(2, TimeUnit.SECONDS));
            assertThrows(IOException.class, session::acquireCurrent);
            assertThrows(IOException.class, session::createStage);
            assertThrows(IOException.class, () -> session.publishCurrent(new File(saved, "second.html")));
            assertEquals(html("saved"), Files.readString(snapshot.file.toPath())); assertFalse(destination.exists());
            release.countDown(); assertEquals(destination, publication.get(2, TimeUnit.SECONDS));
            assertEquals(1, calls.get()); assertFalse(snapshot.file.exists());
            assertEquals(html("saved"), Files.readString(destination.toPath()));
        } finally {
            release.countDown(); pool.shutdownNow(); assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS)); session.close();
        }
        assertTrue(session.status().complete); assertTrue(destination.isFile());
    }

    @Test public void retiredSnapshotCannotBecomeRetainedSavedContent() throws Exception {
        final var session = session("session"); publish(session, "saved");
        final var destination = new File(temporary.newFolder("saved"), "saved.html");
        session.close(); assertTrue(session.status().complete);
        assertThrows(IOException.class, () -> session.publishCurrent(destination));
        assertFalse(destination.exists());
    }

    private File root(final String name) { return new File(temporary.getRoot(), name).getAbsoluteFile(); }
    private ArchiveSnapshotSession session(final String name) throws IOException { return new ArchiveSnapshotSession(root(name)); }
    private static String html(final String name) { return "<!DOCTYPE html><html><body>" + name + "</body></html>"; }
    private static ArchiveDocument document(final String name) throws IOException {
        return ArchiveDocument.read(new ByteArrayInputStream(html(name).getBytes(StandardCharsets.UTF_8)), () -> false);
    }
    private static ArchiveSnapshotSession.Snapshot publish(final ArchiveSnapshotSession session, final String name) throws IOException {
        try (final var stage = session.createStage()) {
            Files.writeString(stage.file().toPath(), html(name));
            final ArchiveDocument document;
            try (final var input = Files.newInputStream(stage.file().toPath())) { document = ArchiveDocument.read(input, () -> false); }
            return session.adopt(stage, name + ".html", document);
        }
    }
}
