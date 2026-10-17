package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;

/**
 * Actual app-private NIO/fileKey and snapshot ownership on API26/API36 targets.
 * No Activity, WebView, route, network, startup cleanup or recreation is exercised.
 * Each test mints unique exact paths in canonical Context.getCacheDir(); it never
 * lists or removes another session, a provider source or saved library data.
 */
@RunWith(AndroidJUnit4.class)
public class ArchiveSnapshotOwnershipDeviceTest {
    private static final String TAG = "PurlArchiveOwnershipTest";

    @Test public void canonicalCacheNioIdentityAndReaderReplacementRetainExactBytes() throws Exception {
        final var cache = actualCache();
        final var root = fresh(cache, "session");
        final var session = new ArchiveSnapshotSession(root);
        ArchiveSnapshotSession.Lease first = null, second = null, replacementReader = null, currentReader = null;
        try {
            final var rootAttributes = Files.readAttributes(root.toPath(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            assertTrue(rootAttributes.isDirectory()); assertFalse(rootAttributes.isSymbolicLink());
            assertNotNull("Actual cache filesystem must supply root fileKey", rootAttributes.fileKey());
            final var one = publish(session, "one");
            final var firstKey = identity(one.file);
            first = session.acquireCurrent(); second = session.acquireCurrent();
            assertSame(one, first.snapshot()); assertSame(one, second.snapshot());
            final var two = publish(session, "two");
            replacementReader = session.acquireCurrent();
            final var three = publish(session, "three");
            currentReader = session.acquireCurrent();
            assertEquals(firstKey, identity(one.file));
            assertArrayEquals(html("one"), bytes(first.snapshot().file));
            assertArrayEquals(html("one"), bytes(second.snapshot().file));
            assertArrayEquals(html("two"), bytes(replacementReader.snapshot().file));
            assertArrayEquals(html("three"), bytes(currentReader.snapshot().file));
            assertSame(three, session.current());
            assertEquals("three.html", three.name);
            assertEquals(ArchiveDocument.Format.HTML, three.document.format);
            assertEquals("https://owned.invalid/three", three.document.index.links.get(0).url);
            assertEquals(3, session.status().ownedFiles);
            first.close(); first.close();
            assertTrue(one.file.exists());
            second.close(); second.close();
            assertFalse(one.file.exists()); assertTrue(two.file.exists()); assertTrue(three.file.exists());
            replacementReader.close(); replacementReader.close();
            assertFalse(two.file.exists()); assertTrue(three.file.exists());
            currentReader.close(); currentReader.close();
            assertTrue("Renderer release preserves the current snapshot", three.file.exists());
            currentReader = session.acquireCurrent();
            session.close();
            assertTrue(session.status().closed); assertFalse(session.status().complete);
            assertNull(session.current()); assertTrue(three.file.exists());
            try { session.acquireCurrent(); fail("Closed session cannot admit another reader"); }
            catch (IOException expected) { }
            assertArrayEquals(html("three"), bytes(currentReader.snapshot().file));
            currentReader.close();
            assertTrue(session.status().complete); assertFalse(three.file.exists()); assertFalse(root.exists());
            Log.i(TAG, "sdk=" + Build.VERSION.SDK_INT + "; canonicalCache=true; fileKey=true; readerReplacement=true");
        } finally {
            if (first != null) first.close();
            if (second != null) second.close();
            if (replacementReader != null) replacementReader.close();
            if (currentReader != null) currentReader.close();
            session.close(); session.retryCleanup();
        }
        assertTrue("Owned test session fully cleaned", session.status().complete);
    }

    @Test public void actualPrivateSymlinkAliasesRefuseWithoutBorrowedDeletion() throws Exception {
        final var cache = actualCache();
        final var root = fresh(cache, "session");
        final var alias = fresh(cache, "alias").toPath();
        final var borrowed = fresh(cache, "borrowed.html");
        write(borrowed, html("borrowed"));
        ArchiveSnapshotSession session = null;
        ArchiveSnapshotSession.Stage stage = null;
        Path savedOriginal = null;
        boolean aliasCreated = false, substituted = false;
        try {
            final var borrowedKey = identity(borrowed);
            session = new ArchiveSnapshotSession(root);
            Files.createSymbolicLink(alias, root.toPath()); aliasCreated = true;
            assertTrue(Files.isSymbolicLink(alias));
            try { new ArchiveSnapshotSession(alias.toFile()); fail("Existing root alias cannot be adopted"); }
            catch (IOException expected) { }
            try { new ArchiveSnapshotSession(alias.resolve("child").toFile()); fail("Symlink ancestor cannot authorize a root"); }
            catch (IOException expected) { }
            assertFalse(Files.exists(root.toPath().resolve("child"), LinkOption.NOFOLLOW_LINKS));
            stage = session.createStage(); write(stage.file(), html("owned"));
            savedOriginal = root.toPath().resolve("test-preserved-" + UUID.randomUUID() + ".pending");
            Files.move(stage.file().toPath(), savedOriginal);
            Files.createSymbolicLink(stage.file().toPath(), borrowed.toPath()); substituted = true;
            try { session.adopt(stage, "borrowed", document(borrowed)); fail("Symlink is not an owned regular stage"); }
            catch (IOException expected) { }
            stage.close(); session.close(); session.retryCleanup();
            assertEquals(1, session.status().failedFiles); assertFalse(session.status().complete);
            assertTrue("Unknown link itself is preserved", Files.isSymbolicLink(stage.file().toPath()));
            assertEquals(borrowedKey, identity(borrowed));
            assertArrayEquals(html("borrowed"), bytes(borrowed));
            assertArrayEquals(html("owned"), bytes(savedOriginal.toFile()));
            // Only the test creator removes its exact alias and restores its original
            // minted inode, so production cleanup can safely retry the known file.
            Files.delete(stage.file().toPath()); substituted = false;
            Files.move(savedOriginal, stage.file().toPath()); savedOriginal = null;
            session.retryCleanup();
            assertTrue(session.status().complete); assertFalse(root.exists());
            assertArrayEquals(html("borrowed"), bytes(borrowed));
            Log.i(TAG, "sdk=" + Build.VERSION.SDK_INT + "; privateSymlink=true; borrowedPreserved=true");
        } finally {
            if (stage != null && substituted) {
                final var path = stage.file().toPath();
                if (Files.isSymbolicLink(path)) Files.delete(path);
            }
            if (stage != null && savedOriginal != null && Files.exists(savedOriginal, LinkOption.NOFOLLOW_LINKS)
                    && !Files.exists(stage.file().toPath(), LinkOption.NOFOLLOW_LINKS)) {
                Files.move(savedOriginal, stage.file().toPath());
            }
            if (stage != null) stage.close();
            if (session != null) { session.close(); session.retryCleanup(); }
            if (aliasCreated && Files.isSymbolicLink(alias)) Files.delete(alias);
            Files.deleteIfExists(borrowed.toPath()); // Unique fixture created by this test only.
        }
        assertTrue("Owned symlink-test session fully cleaned", session.status().complete);
    }

    private static File actualCache() throws Exception {
        assertTrue("Minimum supported device API", Build.VERSION.SDK_INT >= 26);
        final var arguments = InstrumentationRegistry.getArguments();
        final var expected = arguments.getString("purlArchiveOwnershipExpectedSdk");
        if (expected != null) assertEquals("Requested ownership device cell", Integer.parseInt(expected), Build.VERSION.SDK_INT);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var cache = context.getCacheDir().getCanonicalFile();
        assertTrue(cache.isDirectory()); assertEquals(cache, cache.getCanonicalFile());
        return cache;
    }
    private static File fresh(final File cache, final String kind) {
        return new File(cache, "purl-archive-ownership-test-" + UUID.randomUUID() + "-" + kind);
    }
    private static Object identity(final File file) throws IOException {
        final var attributes = Files.readAttributes(file.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        assertTrue(attributes.isRegularFile()); assertFalse(attributes.isSymbolicLink());
        assertNotNull("Actual owned regular file must supply fileKey", attributes.fileKey());
        return attributes.fileKey();
    }
    private static byte[] html(final String name) {
        return ("<!doctype html><html><body>" + name + " žluťoučký 🦀"
                + "<a href='https://owned.invalid/" + name + "'>Link</a></body></html>")
                .getBytes(StandardCharsets.UTF_8);
    }
    private static void write(final File file, final byte[] bytes) throws IOException {
        try (final var output = new FileOutputStream(file)) { output.write(bytes); }
    }
    private static byte[] bytes(final File file) throws IOException {
        try (final var input = new FileInputStream(file); final var output = new ByteArrayOutputStream()) {
            final var buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > ArchiveDocument.INPUT_LIMIT) throw new IOException("Owned test read bound");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }
    private static ArchiveDocument document(final File file) throws IOException {
        try (final var input = new FileInputStream(file)) { return ArchiveDocument.read(input, () -> false); }
    }
    private static ArchiveSnapshotSession.Snapshot publish(final ArchiveSnapshotSession session,
                                                          final String name) throws IOException {
        try (final var stage = session.createStage()) {
            write(stage.file(), html(name));
            return session.adopt(stage, name + ".html", document(stage.file()));
        }
    }
}
