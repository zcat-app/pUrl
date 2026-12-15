package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class BrowsingStoreTest {
    @Rule public final TemporaryFolder directory = new TemporaryFolder();
    private static final BrowsingStore.Choices LEGACY = new BrowsingStore.Choices(true, false, true, "cs");

    private File file() { return new File(directory.getRoot(), "browsing-v1"); }
    private BrowsingStore fresh() { return new BrowsingStore(file(), () -> LEGACY, "en"); }
    private BrowsingStore restart() {
        return new BrowsingStore(file(), () -> { throw new AssertionError("Unexpected legacy read"); }, "en");
    }

    @Test public void rejectedMigrationAndEditCannotLeakIntoNextSuccessfulWrite() throws Exception {
        final var pending = directory.newFolder("browsing-v1.new").toPath();
        final var blocker = Files.createFile(pending.resolve("block"));
        final var store = fresh();
        assertFalse(store.update(current -> current));
        assertEquals(LEGACY, store.get());
        assertFalse(file().exists());
        Files.delete(blocker);
        Files.delete(pending);
        assertTrue(store.update(current -> current));
        assertEquals(LEGACY, restart().get());
        final byte[] original = Files.readAllBytes(file().toPath());
        Files.createDirectory(pending);
        Files.createFile(blocker);
        assertFalse(store.update(c -> new BrowsingStore.Choices(false, true, false, "ru")));
        assertEquals(LEGACY, store.get());
        assertArrayEquals(original, Files.readAllBytes(file().toPath()));
        assertEquals(LEGACY, restart().get());
        Files.delete(blocker);
        Files.delete(pending);
        assertTrue(store.update(c -> new BrowsingStore.Choices(c.tor(), c.scripts(), c.safe(), "es")));
        assertEquals(new BrowsingStore.Choices(true, false, true, "es"), restart().get());
    }

    @Test public void corruptRecordIsPreservedAndDoesNotTriggerLegacyFallback() throws Exception {
        for (byte[] bytes : new byte[][]{{}, {1,7,'e','n'}, {1,7,'z','z',(byte)248},
                {1,7,'e','n',0}, {1,7,'e','n',(byte)248,0}}) {
            Files.write(file().toPath(), bytes);
            final var store = restart();
            assertTrue(store.unreadable());
            assertEquals(new BrowsingStore.Choices(true, false, true, "en"), store.get());
            assertFalse(store.update(c -> { throw new AssertionError("Edit evaluated"); }));
            assertArrayEquals(bytes, Files.readAllBytes(file().toPath()));
        }
    }

    @Test public void overlappingEditsComposeOnLastConfirmedChoice() throws Exception {
        final var store = fresh();
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var first = new FutureTask<>(() -> store.update(c -> {
            entered.countDown();
            try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
            catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
            return new BrowsingStore.Choices(false, c.scripts(), c.safe(), c.language());
        }));
        final var second = new FutureTask<>(() -> store.update(c ->
                new BrowsingStore.Choices(c.tor(), c.scripts(), c.safe(), "ru")));
        new Thread(first).start();
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            new Thread(second).start();
            assertEquals(LEGACY, store.get());
        } finally { release.countDown(); }
        assertTrue(first.get(5, TimeUnit.SECONDS));
        assertTrue(second.get(5, TimeUnit.SECONDS));
        assertEquals(new BrowsingStore.Choices(false, false, true, "ru"), restart().get());
    }
}
