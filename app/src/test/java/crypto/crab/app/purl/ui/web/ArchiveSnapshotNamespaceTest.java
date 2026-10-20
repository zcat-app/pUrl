package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Actual owned roots, NIO file locks, durable manifests and refusal preservation. */
public class ArchiveSnapshotNamespaceTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void requiresConfirmedMainProcessCanonicalCacheAndOwnedNamespace() throws Exception {
        assertThrows(IOException.class, () -> new ArchiveSnapshotNamespace(temporary.getRoot(), false));
        Path alias = temporary.getRoot().toPath().resolve("alias");
        Path actual = Files.createDirectory(temporary.getRoot().toPath().resolve("actual"));
        Files.createSymbolicLink(alias, actual);
        assertThrows(IOException.class, () -> new ArchiveSnapshotNamespace(alias.toFile(), true));
        Path borrowed = Files.createDirectory(actual.resolve(ArchiveSnapshotNamespace.VERSION));
        Path kept = Files.write(borrowed.resolve("kept.txt"), new byte[]{4, 5});
        assertThrows(IOException.class, () -> new ArchiveSnapshotNamespace(actual.toFile(), true));
        assertArrayEquals(new byte[]{4, 5}, Files.readAllBytes(kept));
        assertFalse(Files.exists(borrowed.resolve(".namespace")));
    }

    @Test public void savedPublicationSurvivesAbandonedExportStageCleanup() throws Exception {
        final var savedRoot = temporary.newFolder("SavedWebArchives").getCanonicalFile();
        final var old = new ArchiveSnapshotNamespace(savedRoot, true);
        final var complete = old.createSession(Files::delete);
        final var stage = complete.session.createStage(); final var bytes = bytes("<html>saved exact bytes</html>");
        Files.write(stage.file().toPath(), bytes); old.recordStage(complete, stage);
        complete.session.adopt(stage, "saved.html", ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false));
        final var saved = old.publishRetained(complete);
        assertEquals(savedRoot, saved.getParentFile()); assertArrayEquals(bytes, Files.readAllBytes(saved.toPath()));
        final var partial = old.createSession(Files::delete); final var unfinished = partial.session.createStage();
        Files.write(unfinished.file().toPath(), bytes("partial owned bytes")); old.recordStage(partial, unfinished);
        final var abandonedRoot = old.incarnation(); old.close(); // No original worker remains live.
        try (final var recovery = new ArchiveSnapshotNamespace(savedRoot, true)) {
            assertEquals(1, recovery.cleanAbandoned(true).removed);
            assertFalse(Files.exists(abandonedRoot)); assertFalse(unfinished.file().exists());
            assertArrayEquals(bytes, Files.readAllBytes(saved.toPath()));
        } finally { old.close(); }
    }

    @Test public void exclusiveLiveIncarnationPreservedThenAbandonedStageRemoved() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage();
        Files.write(stage.file().toPath(), bytes("provider bytes")); old.recordStage(entry, stage);
        Path oldRoot = old.incarnation();
        try (final var current = namespace()) {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(stage.file().isFile());
            old.close(); // Model an abandoned process lock; no live provider executes afterward.
            assertEquals(1, current.cleanAbandoned(true).removed);
            assertFalse(Files.exists(oldRoot));
            assertTrue(Files.isDirectory(current.incarnation()));
        } finally { old.close(); }
    }

    @Test public void adoptedExtensionKeepsRecordedInodeAndIsNarrowlyCleaned() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage();
        byte[] bytes = bytes("<html><body>archive</body></html>");
        Files.write(stage.file().toPath(), bytes); old.recordStage(entry, stage);
        final var doc = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false);
        final var snapshot = entry.session.adopt(stage, "a.html", doc);
        old.close();
        try (final var current = namespace()) {
            assertEquals(1, current.cleanAbandoned(true).removed);
            assertFalse(snapshot.file.exists());
        }
    }

    @Test public void unknownChildPreservesWholeIncarnationWithoutPartialDeletion() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage();
        old.recordStage(entry, stage);
        Path borrowed = Files.write(old.incarnation().resolve("borrowed.txt"), bytes("keep"));
        old.close();
        try (final var current = namespace()) {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(stage.file().isFile()); assertTrue(Files.exists(entry.manifest));
            assertArrayEquals(bytes("keep"), Files.readAllBytes(borrowed));
        }
    }

    @Test public void stageSymlinkOrReplacementIdentityPreservesBorrowedTarget() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage(); old.recordStage(entry, stage);
        Path original = stage.file().toPath(), saved = temporary.getRoot().toPath().resolve("original-inode");
        Files.move(original, saved);
        Path borrowed = Files.write(temporary.getRoot().toPath().resolve("source.html"), bytes("source"));
        Files.createSymbolicLink(original, borrowed);
        old.close();
        try (final var current = namespace()) {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(Files.isSymbolicLink(original)); assertArrayEquals(bytes("source"), Files.readAllBytes(borrowed));
            Files.delete(original); Files.write(original, bytes("substitute"));
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertArrayEquals(bytes("substitute"), Files.readAllBytes(original));
            Files.delete(original); Files.move(saved, original);
            assertEquals(1, current.cleanAbandoned(true).removed);
            assertArrayEquals(bytes("source"), Files.readAllBytes(borrowed));
        }
    }

    @Test public void unknownMatchingFileOrSymlinkSessionNeverBecomesOwned() throws Exception {
        final var old = namespace();
        Path root = Files.createDirectory(old.incarnation().resolve("session-" + UUID.randomUUID()));
        Path matching = Files.write(root.resolve("snapshot-123.pending"), bytes("borrowed"));
        old.close();
        try (final var current = namespace()) {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(Files.isRegularFile(matching));
            Path alias = current.incarnation().getParent().resolve("incarnation-" + UUID.randomUUID());
            Files.createSymbolicLink(alias, root);
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(Files.isSymbolicLink(alias)); assertTrue(Files.isRegularFile(matching));
        }
    }

    @Test public void malformedManifestAndBoundedEnumerationPreserveAllEntries() throws Exception {
        final var old = namespace();
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage(); old.recordStage(entry, stage);
        Files.write(entry.manifest, bytes("invalid")); old.close();
        try (final var current = namespace()) {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(stage.file().isFile());
            for (int i = 0; i < 65; i++) Files.write(old.incarnation().resolve("unknown-" + i), new byte[]{1});
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(stage.file().isFile()); assertTrue(Files.exists(old.incarnation().resolve("unknown-64")));
            assertThrows(IOException.class, () -> current.cleanAbandoned(false));
        }
    }

    @Test public void liveHelperCompletionRemovesOnlyItsRecordedManifest() throws Exception {
        try (final var namespace = namespace()) {
            final var entry = namespace.createSession(Files::delete);
            final var stage = entry.session.createStage(); namespace.recordStage(entry, stage);
            assertThrows(IOException.class, () -> namespace.removeManifest(entry));
            entry.session.close(); assertTrue(stage.file().exists());
            stage.close(); assertTrue(entry.session.status().complete);
            namespace.removeManifest(entry); namespace.removeManifest(entry);
            assertFalse(Files.exists(entry.manifest)); assertTrue(Files.isRegularFile(namespace.incarnation().resolve(".lock")));
        }
    }

    private ArchiveSnapshotNamespace namespace() throws IOException {
        return new ArchiveSnapshotNamespace(temporary.getRoot().getCanonicalFile(), true);
    }
    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
}
