package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

public class NativeRouteRuntimeTest {
    private static final NativeRouteIdentity DIRECT = NativeRouteIdentity.direct();
    private static final NativeRouteIdentity TOR = NativeRouteIdentity.tor(1, new InetSocketAddress("127.0.0.1", 9050));
    private static final InetSocketAddress ENDPOINT = new InetSocketAddress("127.0.0.1", 12345);

    @Test public void nymIdentityCannotBecomeDirectOrTorThroughOrdinaryPreparation() {
        final var h = new Harness();
        final var epoch = new Object();
        final var identity = NativeRouteIdentity.nym(epoch, 1, ENDPOINT);
        assertEquals(NativeRouteIdentity.Policy.NYM_HTTPS, identity.policy());
        assertEquals(identity, NativeRouteIdentity.nym(epoch, 1, ENDPOINT));
        assertNotEquals(identity, NativeRouteIdentity.nym(new Object(), 1, ENDPOINT));
        assertNotEquals(identity, NativeRouteIdentity.nym(epoch, 2, ENDPOINT));
        assertNotEquals(identity, NativeRouteIdentity.tor(1, ENDPOINT));
        assertFalse(h.runtime.prepare(identity, () -> true));
        assertTrue(h.worker.tasks.isEmpty());
        assertTrue(h.brokers.isEmpty());
        assertNull(h.runtime.token());
        assertThrows(IllegalArgumentException.class, () -> NativeRouteIdentity.nym(null, 1, ENDPOINT));
        assertThrows(IllegalArgumentException.class, () -> NativeRouteIdentity.nym(epoch, 0, ENDPOINT));
    }

    @Test public void privateI2pAdoptionCannotUseFactoryAndRequiresActualControllerRetirement() {
        final var h = new Harness();
        final var identity = NativeRouteIdentity.i2p(new Object(), 1, ENDPOINT);
        assertFalse(h.runtime.prepare(identity, () -> true));
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.brokers.isEmpty());
        final var current = new AtomicBoolean(true); final var retired = new AtomicBoolean();
        assertTrue(h.runtime.adoptPrivate(identity, current::get, retired::get));
        final var token = h.runtime.token(); assertEquals(ENDPOINT, token.endpoint());
        current.set(false); assertFalse(token.isCurrent()); current.set(true); assertFalse(token.isCurrent());
        h.runtime.retire(); h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.BLOCKED, h.runtime.state());
        assertFalse(h.runtime.prepare(DIRECT, () -> true));
        retired.set(true); h.runtime.checkRetirement(); h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state()); assertTrue(h.brokers.isEmpty());
    }

    @Test public void startHasOneReservedSlotAndOnlyDeferredCompletionPublishesEndpoint() {
        final var h = new Harness();
        assertTrue(h.runtime.prepare(DIRECT, () -> true));
        for (int i = 0; i < 100; i++) assertFalse(h.runtime.prepare(i % 2 == 0 ? DIRECT : TOR, () -> true));
        assertEquals(1, h.worker.tasks.size());
        assertEquals(0, h.brokers.size());
        assertEquals(NativeRouteRuntime.State.STARTING, h.runtime.state());
        h.worker.run();
        assertEquals(NativeRouteRuntime.State.STARTING, h.runtime.state());
        h.main.flush();
        assertEquals(NativeRouteRuntime.State.LIVE, h.runtime.state());
        assertEquals(ENDPOINT, h.runtime.token().endpoint());
        assertEquals(1, h.brokers.size());
        h.stop();
    }

    @Test public void canceledQueuedCreationNeverInvokesFactoryAndCannotResurrect() {
        final var h = new Harness();
        h.runtime.prepare(DIRECT, () -> true);
        final var old = h.runtime.token();
        h.runtime.retire();
        assertFalse(old.isCurrent());
        assertFalse(h.runtime.prepare(TOR, () -> true));
        h.worker.run(); h.main.flush();
        assertEquals(0, h.brokers.size());
        assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state());
        assertTrue(h.runtime.prepare(DIRECT, () -> true));
        h.worker.run(); h.main.flush();
        assertFalse(old.isCurrent());
        assertNotSame(old, h.runtime.token());
        h.stop();
    }

    @Test public void falseTerminationRetainsEveryPolicyBarrierAndRetryChecksCoalesce() {
        final var h = new Harness();
        h.start();
        final var broker = h.brokers.get(0);
        broker.stopped = false;
        final var old = h.runtime.token();
        h.runtime.retire(); h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.BLOCKED, h.runtime.state());
        assertFalse(old.isCurrent());
        for (int i = 0; i < 100; i++) {
            assertFalse(h.runtime.prepare(i % 2 == 0 ? DIRECT : TOR, () -> true));
            h.runtime.retire(); // Repeated retirement is not a hidden retry loop.
        }
        assertTrue(h.worker.tasks.isEmpty());
        for (int i = 0; i < 100; i++) h.runtime.checkRetirement();
        assertEquals(1, h.worker.tasks.size());
        h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.BLOCKED, h.runtime.state());
        assertEquals(1, h.brokers.size());
        broker.stopped = true;
        h.runtime.checkRetirement(); h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state());
        assertEquals(1, h.brokers.size()); // A stop receipt never invokes a replacement factory.
        assertTrue(h.runtime.prepare(TOR, () -> true));
        h.worker.run(); h.main.flush();
        assertEquals(2, h.brokers.size());
        assertFalse(old.isCurrent());
        h.stop();
    }

    @Test public void transportRefusalPermanentlyRevokesTokenEvenIfSupplierRecovers() {
        final var h = new Harness();
        final var available = new AtomicBoolean(true);
        h.runtime.prepare(TOR, available::get); h.worker.run(); h.main.flush();
        final var old = h.runtime.token();
        available.set(false);
        assertFalse(old.isCurrent());
        available.set(true);
        assertFalse(old.isCurrent());
        h.stop();
    }

    @Test public void brokerTerminalSignalRevokesBeforeMainNotificationAndRetainsStopReceipt() {
        final var h = new Harness();
        h.start();
        final var old = h.runtime.token();
        h.brokers.get(0).close();
        assertFalse(old.isCurrent());
        assertEquals(NativeRouteRuntime.State.LIVE, h.runtime.state()); // Main has not run yet.
        h.main.flush();
        assertEquals(NativeRouteRuntime.State.RETIRING, h.runtime.state());
        assertFalse(h.runtime.prepare(DIRECT, () -> true));
        h.worker.run(); h.main.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state());
        assertTrue(h.worker.tasks.isEmpty());
    }

    @Test public void invalidReturnedEndpointStillOwnsAndClosesTheActualBroker() {
        for (final var endpoint : new InetSocketAddress[]{null,
                InetSocketAddress.createUnresolved("localhost", 1), new InetSocketAddress("0.0.0.0", 1),
                new InetSocketAddress("192.0.2.1", 1), new InetSocketAddress("127.0.0.1", 0)}) {
            final var h = new Harness(); h.endpoint = endpoint;
            h.runtime.prepare(DIRECT, () -> true); h.worker.run(); h.main.flush();
            assertEquals(NativeRouteRuntime.State.RETIRING, h.runtime.state());
            assertEquals(NativeRouteRuntime.Failure.START, h.runtime.failure());
            assertFalse(h.runtime.prepare(TOR, () -> true));
            h.worker.run(); h.main.flush();
            assertTrue(h.brokers.get(0).closed);
            assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state());
        }
    }

    @Test public void numericEndpointConstructionDropsResolvedLabelsAndPreservesIpv6() throws Exception {
        final var address = InetAddress.getByAddress("not-a-numeric-host.invalid", new byte[]{127, 0, 0, 1});
        assertEquals("127.0.0.1", NativeRouteRuntime.numericLoopback(new InetSocketAddress(address, 2)).getHostString());
        final var ipv6 = new byte[16]; ipv6[15] = 1;
        final var endpoint = NativeRouteRuntime.numericLoopback(new InetSocketAddress(InetAddress.getByAddress(ipv6), 2));
        assertEquals(16, endpoint.getAddress().getAddress().length);
        assertTrue(endpoint.getAddress().isLoopbackAddress());
        assertFalse(endpoint.isUnresolved());
    }

    @Test public void rejectedCreationAndFailedFactoryDoNotHideAnOwnedBrokerOrRetry() {
        final var main = new Main();
        final var calls = new AtomicInteger();
        final var rejected = new NativeRouteRuntime(main, action -> {
            throw new java.util.concurrent.RejectedExecutionException("Synthetic worker rejection");
        }, (identity, current, closed) -> { calls.incrementAndGet(); throw new IOException("Unexpected"); }, 20);
        rejected.prepare(DIRECT, () -> true); main.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, rejected.state());
        assertEquals(NativeRouteRuntime.Failure.START, rejected.failure());
        assertEquals(0, calls.get());
        final var worker = new Worker();
        final var failed = new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
            calls.incrementAndGet(); throw new IOException("Synthetic constructor refusal before resource transfer");
        }, 20);
        failed.prepare(DIRECT, () -> true); worker.run(); main.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, failed.state());
        assertEquals(NativeRouteRuntime.Failure.START, failed.failure());
        assertEquals(1, calls.get()); assertTrue(worker.tasks.isEmpty());
    }

    @Test public void lateFactoryResultAfterCancellationIsClosedBeforeAnySecondFactory() throws Exception {
        final var main = new Main();
        final var worker = Executors.newSingleThreadExecutor();
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var calls = new AtomicInteger();
        final var created = new CompletableFuture<FakeBroker>();
        final var runtime = new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
            calls.incrementAndGet();
            entered.countDown();
            awaitUninterruptibly(release);
            final var broker = new FakeBroker(ENDPOINT, closed);
            created.complete(broker);
            return broker;
        }, 20);
        try {
            assertTrue(runtime.prepare(DIRECT, () -> true));
            assertTrue(entered.await(1, TimeUnit.SECONDS));
            runtime.retire();
            for (int i = 0; i < 100; i++) assertFalse(runtime.prepare(TOR, () -> true));
            assertEquals(1, calls.get());
            release.countDown();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.EMPTY);
            assertTrue(created.get(1, TimeUnit.SECONDS).closed);
            assertEquals(1, calls.get());
        } finally {
            release.countDown();
            runtime.retire();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.EMPTY);
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS));
        }
    }

    @Test public void realBlockedConnectorRetainsProcessSlotClosesSocketsAndNeverDialsLate() throws Exception {
        final var main = new Main();
        final var worker = Executors.newSingleThreadExecutor();
        final var release = new CountDownLatch(1);
        final var registered = new CompletableFuture<Socket>();
        final var lateRejected = new CompletableFuture<Boolean>();
        final var brokers = new ArrayList<NativeRouteBroker>();
        final var calls = new AtomicInteger();
        final var runtime = new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
            calls.incrementAndGet();
            final var broker = new NativeRouteBroker(false, current, (host, port, owner) -> {
                final var upstream = new Socket();
                if (!owner.own(upstream)) throw new IOException("Retired");
                registered.complete(upstream);
                awaitUninterruptibly(release); // Controlled stand-in for an uninterruptible resolver.
                final var late = new Socket();
                lateRejected.complete(!owner.own(late) && late.isClosed());
                return upstream; // Closed socket cannot become a successful connected return.
            }, closed);
            synchronized (brokers) { brokers.add(broker); }
            return broker;
        }, 20);
        Socket client = null;
        try {
            runtime.prepare(DIRECT, () -> true);
            until(main, () -> runtime.state() == NativeRouteRuntime.State.LIVE);
            client = new Socket(); client.connect(runtime.token().endpoint(), 1000); client.setSoTimeout(1000);
            client.getOutputStream().write(new byte[]{5, 1, 0});
            assertEquals(5, client.getInputStream().read()); assertEquals(0, client.getInputStream().read());
            final var host = "example.com".getBytes(StandardCharsets.US_ASCII);
            client.getOutputStream().write(new byte[]{5, 1, 0, 3, (byte) host.length});
            client.getOutputStream().write(host); client.getOutputStream().write(new byte[]{1, (byte) 187});
            final var upstream = registered.get(1, TimeUnit.SECONDS);
            final var old = runtime.token(); runtime.retire();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.BLOCKED);
            assertTrue(upstream.isClosed()); assertEquals(-1, client.getInputStream().read());
            assertFalse(old.isCurrent());
            assertEquals(1, brokers.get(0).activeSessions());
            for (int i = 0; i < 100; i++) assertFalse(runtime.prepare(i % 2 == 0 ? DIRECT : TOR, () -> true));
            assertEquals(1, calls.get());
            runtime.checkRetirement();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.BLOCKED);
            assertEquals(1, calls.get());
            release.countDown();
            assertTrue(lateRejected.get(1, TimeUnit.SECONDS));
            assertTrue(brokers.get(0).awaitStopped(2000));
            runtime.checkRetirement();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.EMPTY);
            assertEquals(1, calls.get());
            assertFalse(old.isCurrent());
            assertTrue(runtime.prepare(DIRECT, () -> true));
            until(main, () -> runtime.state() == NativeRouteRuntime.State.LIVE);
            assertEquals(2, calls.get()); // Only this new explicit request creates a replacement.
            runtime.retire();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.EMPTY);
        } finally {
            release.countDown();
            if (client != null) client.close();
            synchronized (brokers) {
                for (final var broker : brokers) { broker.close(); assertTrue(broker.awaitStopped(2000)); }
            }
            runtime.retire(); runtime.checkRetirement();
            until(main, () -> runtime.state() == NativeRouteRuntime.State.EMPTY);
            worker.shutdownNow(); assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS));
        }
    }

    private static void awaitUninterruptibly(CountDownLatch latch) throws IOException {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (latch.getCount() != 0) {
            if (System.nanoTime() >= deadline) throw new IOException("Fixture release timed out");
            try { latch.await(10, TimeUnit.MILLISECONDS); }
            catch (InterruptedException ignored) { }
        }
    }

    private static void until(Main main, BooleanSupplier condition) throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (true) {
            main.flush();
            if (condition.getAsBoolean()) return;
            if (System.nanoTime() >= deadline) fail("Bounded runtime observation timed out");
            Thread.sleep(5);
        }
    }

    private static final class Main implements NativeRouteRuntime.Main {
        final Thread owner = Thread.currentThread();
        final ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
        @Override public void assertMainThread() { assertSame(owner, Thread.currentThread()); }
        @Override public void post(Runnable action) { queue.add(action); }
        void flush() {
            for (int i = 0; i < 100; i++) {
                final var action = queue.poll();
                if (action == null) return;
                action.run();
            }
            fail("Unbounded notification loop");
        }
    }

    private static final class Worker implements Executor {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        @Override public void execute(Runnable action) { tasks.add(action); }
        void run() { tasks.remove().run(); }
    }

    private static final class FakeBroker implements NativeRouteRuntime.Broker {
        final InetSocketAddress endpoint;
        final Runnable notifyClosed;
        volatile boolean closed;
        boolean stopped = true;
        FakeBroker(InetSocketAddress endpoint, Runnable notifyClosed) { this.endpoint = endpoint; this.notifyClosed = notifyClosed; }
        @Override public InetSocketAddress endpoint() { return endpoint; }
        @Override public void close() { if (!closed) { closed = true; notifyClosed.run(); } }
        @Override public boolean awaitStopped(long timeoutMs) { assertTrue(closed); return stopped; }
    }

    private static final class Harness {
        final Main main = new Main();
        final Worker worker = new Worker();
        final List<FakeBroker> brokers = new ArrayList<>();
        InetSocketAddress endpoint = ENDPOINT;
        final NativeRouteRuntime runtime = new NativeRouteRuntime(main, worker, (identity, current, closed) -> {
            final var broker = new FakeBroker(endpoint, closed); brokers.add(broker); return broker;
        }, 20);
        void start() { runtime.prepare(DIRECT, () -> true); worker.run(); main.flush(); }
        void stop() { runtime.retire(); worker.run(); main.flush(); }
    }
}
