package crypto.crab.app.purl.utils;

import org.junit.Test;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Explicit Settings request ownership and real atomic pair writes; no Android/network proof. */
public class SharingServerSaveGateTest {
    @Test public void heldAcceptedARejectsBThenActualRetirementAllowsBWithoutStaleOverwrite() throws Exception {
        final var directory = Files.createTempDirectory("sharing-save-gate");
        final var file = directory.resolve("servers").toFile();
        final var first = SharingServerConfig.custom("wss://a.example/v1", "a-file.example", "5001");
        final var second = SharingServerConfig.custom("wss://b.example/v1", "b-file.example", "5002");
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var worker = Executors.newSingleThreadExecutor();
        final var a = SharingServerSaveGate.tryAcquire(); assertNotNull(a);
        try {
            final var complete = worker.submit(() -> {
                try {
                    entered.countDown();
                    assertTrue(release.await(3, TimeUnit.SECONDS));
                    assertTrue(SharingServerStore.write(file, first));
                } catch (InterruptedException failure) { throw new AssertionError(failure); }
                finally { a.close(); }
            });
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            assertNull("New screen cannot admit B or Restore while A is held", SharingServerSaveGate.tryAcquire());
            assertFalse(file.exists()); release.countDown(); complete.get(3, TimeUnit.SECONDS);
            assertEquals(first.mailboxUrl(), SharingServerStore.read(file).mailboxUrl());
            assertEquals(first.fileRelay().authority(), SharingServerStore.read(file).fileRelay().authority());
            try (final var b = SharingServerSaveGate.tryAcquire()) {
                assertNotNull(b); a.close(); assertTrue("Stale close cannot release successor", SharingServerSaveGate.isBusy());
                assertTrue(SharingServerStore.write(file, second));
            }
            assertEquals(second.mailboxUrl(), SharingServerStore.read(file).mailboxUrl());
            assertEquals(second.fileRelay().authority(), SharingServerStore.read(file).fileRelay().authority());
        } finally {
            release.countDown(); worker.shutdown(); assertTrue(worker.awaitTermination(3, TimeUnit.SECONDS)); a.close();
            Files.deleteIfExists(file.toPath()); Files.deleteIfExists(SharingServerStore.pending(file).toPath()); Files.delete(directory);
        }
    }
    @Test public void closeIsIdempotentAndCannotRetireAnotherOwner() {
        final var first = SharingServerSaveGate.tryAcquire(); assertNotNull(first);
        first.close(); first.close();
        try (final var second = SharingServerSaveGate.tryAcquire()) {
            assertNotNull(second); first.close(); assertTrue(SharingServerSaveGate.isBusy());
        }
        assertFalse(SharingServerSaveGate.isBusy());
    }
    @Test public void removedAndBrokenObserversDoNotRetainOrChangeAuthority() {
        final var calls = new AtomicInteger(); final Runnable observer = calls::incrementAndGet;
        final Runnable broken = () -> { throw new IllegalStateException("UI observation failure"); };
        try (final var watch = SharingServerSaveGate.observe(observer); final var failure = SharingServerSaveGate.observe(broken)) {
            final var lease = SharingServerSaveGate.tryAcquire(); assertNotNull(lease); assertEquals(1, calls.get());
            watch.close(); watch.close(); lease.close(); assertEquals(1, calls.get());
            assertFalse(SharingServerSaveGate.isBusy());
            java.lang.ref.Reference.reachabilityFence(observer); java.lang.ref.Reference.reachabilityFence(broken);
        }
    }
    @Test public void ioRefusalFinallyReleasesButNeverReplacesPriorPair() throws Exception {
        final var directory = Files.createTempDirectory("sharing-save-refusal"); final var file = directory.resolve("servers").toFile();
        final var pending = SharingServerStore.pending(file);
        try {
            assertTrue(SharingServerStore.write(file, SharingServerConfig.official()));
            final var before = Files.readAllBytes(file.toPath()); assertTrue(pending.mkdir());
            Files.write(pending.toPath().resolve("blocker"), new byte[]{1});
            try (final var lease = SharingServerSaveGate.tryAcquire()) {
                assertNotNull(lease); assertFalse(SharingServerStore.write(file, SharingServerConfig.custom("wss://a.example/v1", "a.example", "5001")));
            }
            assertFalse(SharingServerSaveGate.isBusy()); assertArrayEquals(before, Files.readAllBytes(file.toPath()));
        } finally {
            Files.deleteIfExists(pending.toPath().resolve("blocker")); Files.deleteIfExists(pending.toPath());
            Files.deleteIfExists(file.toPath()); Files.delete(directory);
        }
    }
    @Test public void refusedSubmissionReleasesOnlyItsLease() {
        final var executor = Executors.newSingleThreadExecutor(); executor.shutdown();
        final var lease = SharingServerSaveGate.tryAcquire(); assertNotNull(lease);
        try { assertThrows(java.util.concurrent.RejectedExecutionException.class, () -> executor.execute(() -> { })); }
        finally { lease.close(); }
        assertFalse(SharingServerSaveGate.isBusy());
    }
}
