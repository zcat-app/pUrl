package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Targeted actual canonical cache, durable NIO identity and FileLock/slot checks on
 * API26/36. Fresh UUID fixture roots only; no Activity, network, startup-hook or
 * process-kill claims. Explicit lock close models abandonment without surviving work.
 */
@RunWith(AndroidJUnit4.class)
public class ArchiveSnapshotNamespaceDeviceTest {
    @Test public void actualCacheLiveLockAndAbandonedIdentityRefusalPreserveBorrowedBytes() throws Exception {
        final var cache = freshCache();
        final var old = new ArchiveSnapshotNamespace(cache, true);
        final var entry = old.createSession(Files::delete);
        final var stage = entry.session.createStage();
        write(stage.file(), html("owned")); old.recordStage(entry, stage);
        final var current = new ArchiveSnapshotNamespace(cache, true);
        Path saved = cache.toPath().resolve("saved-inode"), source = cache.toPath().resolve("source.html");
        try {
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertArrayEquals(html("owned"), bytes(stage.file()));
            Files.move(stage.file().toPath(), saved); write(source.toFile(), html("source"));
            Files.createSymbolicLink(stage.file().toPath(), source);
            old.close(); // No provider/renderer remains active in this controlled fixture.
            assertEquals(0, current.cleanAbandoned(true).removed);
            assertTrue(Files.isSymbolicLink(stage.file().toPath()));
            assertArrayEquals(html("source"), bytes(source.toFile()));
            Files.delete(stage.file().toPath()); Files.move(saved, stage.file().toPath());
            assertEquals(1, current.cleanAbandoned(true).removed);
            assertFalse(stage.file().exists()); assertArrayEquals(html("source"), bytes(source.toFile()));
            Files.delete(source);
            Log.i("PurlArchiveNamespaceTest", "sdk=" + Build.VERSION.SDK_INT + "; durableIdentity=true; exclusiveLock=true; symlinkRefused=true");
        } finally { old.close(); current.close(); }
        deleteEmptyFixture(cache, current);
    }

    @Test public void fixedWorkersKeepPreparationResponsiveDuringBlockedCleanupAndRetainReaders() throws Exception {
        final var cache = freshCache();
        final var namespace = new ArchiveSnapshotNamespace(cache, true);
        CountDownLatch deleting = new CountDownLatch(1), unblock = new CountDownLatch(1);
        AtomicBoolean block = new AtomicBoolean();
        // Controlled slots are JVM-tested. This test exercises real production workers.
        final var owners = new ArchiveSnapshotOwners(namespace, path -> {
            if (block.get()) {
                deleting.countDown();
                try { if (!unblock.await(5, TimeUnit.SECONDS)) throw new IOException("Fixture deletion timeout"); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
            }
            Files.delete(path);
        });
        ArchiveSnapshotOwners.Reader oldReader = null, nextReader = null;
        try {
            final var old = owners.reserve(); assertTrue(owners.prepareStage(old));
            await(() -> !owners.status().preparationBusy);
            final var producer = owners.awaitProducer(old);
            write(producer.file(), html("first"));
            assertTrue(producer.prepare("first.html", document("first"))); producer.close();
            await(() -> owners.ready(old) != null);
            final var ready = owners.ready(old); oldReader = ready.reader; assertTrue(oldReader.attach());
            final var retained = ready.commit();
            owners.retire(retained); await(() -> !owners.status().cleanupBusy);
            assertTrue(retained.snapshot.file.exists()); assertArrayEquals(html("first"), bytes(retained.snapshot.file));
            block.set(true); oldReader.close(); oldReader = null;
            assertTrue(deleting.await(5, TimeUnit.SECONDS));
            assertTrue(owners.status().cleanupBusy); assertTrue(retained.snapshot.file.exists());
            final var local = owners.reserve(); assertTrue(owners.prepareStage(local));
            await(() -> !owners.status().preparationBusy);
            final var localProducer = owners.awaitProducer(local); write(localProducer.file(), html("local"));
            assertTrue(localProducer.prepare("local.html", document("local"))); localProducer.close();
            await(() -> owners.ready(local) != null);
            final var localReady = owners.ready(local); nextReader = localReady.reader; assertTrue(nextReader.attach());
            final var localCommitted = localReady.commit();
            assertArrayEquals(html("local"), bytes(localCommitted.snapshot.file));
            owners.retire(localCommitted); nextReader.close(); nextReader = null;
            block.set(false); unblock.countDown();
            await(() -> owners.status().owners == 0 && !owners.status().cleanupBusy);
            // Repeated handoff checks the worker final-return race, with no replacement thread.
            for (int i = 0; i < 4; i++) {
                final var candidate = owners.reserve(); assertTrue(owners.prepareStage(candidate));
                await(() -> !owners.status().preparationBusy);
                final var next = owners.awaitProducer(candidate); write(next.file(), html("next"));
                assertTrue(next.prepare("next.html", document("next"))); next.close();
                await(() -> owners.ready(candidate) != null);
                final var result = owners.ready(candidate); nextReader = result.reader; assertTrue(nextReader.attach());
                final var committed = result.commit();
                assertArrayEquals(html("next"), bytes(committed.snapshot.file));
                owners.retire(committed); nextReader.close(); nextReader = null;
                await(() -> owners.status().owners == 0 && !owners.status().cleanupBusy);
            }
            Log.i("PurlArchiveNamespaceTest", "sdk=" + Build.VERSION.SDK_INT + "; fixedSlotHandoff=true; blockedCleanupPreparation=true; readerRetention=true");
        } finally {
            block.set(false); unblock.countDown();
            if (oldReader != null) oldReader.close(); if (nextReader != null) nextReader.close();
            owners.close(); await(() -> owners.status().owners == 0 && !owners.status().cleanupBusy);
            owners.shutdownIfComplete();
        }
        deleteEmptyFixture(cache, namespace);
    }

    private static File freshCache() throws IOException {
        assertTrue(Build.VERSION.SDK_INT >= 26);
        String selected = InstrumentationRegistry.getArguments().getString("purlArchiveOwnershipExpectedSdk");
        if (selected != null) assertEquals(Integer.parseInt(selected), Build.VERSION.SDK_INT);
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir().getCanonicalFile();
        assertTrue(cache.isDirectory());
        File fixture = new File(cache, "archive-namespace-test-" + UUID.randomUUID());
        Files.createDirectory(fixture.toPath()); return fixture;
    }
    private static void deleteEmptyFixture(File fixture, ArchiveSnapshotNamespace namespace) throws IOException {
        // Exact fixture-owned nodes, no recursive or unknown-entry deletion.
        Files.delete(namespace.incarnation().resolve(".lock")); Files.delete(namespace.incarnation());
        Path root = fixture.toPath().resolve(ArchiveSnapshotNamespace.VERSION);
        Files.delete(root.resolve(".namespace")); Files.delete(root); Files.delete(fixture.toPath());
    }
    private static void await(BooleanSupplier condition) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (!condition.getAsBoolean()) {
            assertTrue("Bounded ownership completion", SystemClock.elapsedRealtime() < deadline);
            SystemClock.sleep(10);
        }
    }
    private static byte[] html(String value) { return ("<html><body>" + value + " café</body></html>").getBytes(StandardCharsets.UTF_8); }
    private static ArchiveDocument document(String value) throws IOException {
        return ArchiveDocument.read(new ByteArrayInputStream(html(value)), () -> false);
    }
    private static void write(File file, byte[] bytes) throws IOException {
        try (FileOutputStream output = new FileOutputStream(file)) { output.write(bytes); }
    }
    private static byte[] bytes(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }
}
