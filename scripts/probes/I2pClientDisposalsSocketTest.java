package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.SocketFactory;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Test;

/** Excluded host probe: actual published JVM pool/socket plus the production disposal component. */
public final class I2pClientDisposalsSocketTest {
    @Test public void synchronousPublishedEvictionCanThrowAfterBookkeepingBeforeOriginalSocketClose() throws Exception {
        final var sockets = new GuardFactory(Thread.currentThread());
        final var client = client(sockets);
        try (final var origin = new Origin()) {
            read(client, origin);
            assertEquals(1, client.connectionPool().idleConnectionCount());
            try { client.connectionPool().evictAll(); fail("Forbidden-thread original close must fail"); }
            catch (IllegalStateException expected) { assertEquals(1, sockets.denied.get()); }
            assertEquals("Pool bookkeeping is not physical closure", 0, client.connectionPool().connectionCount());
            assertNotNull(sockets.original.get()); assertFalse(sockets.original.get().isClosed());
            assertEquals(1, origin.peerClosed.getCount());
            closeOnWorker(sockets.original.get());
            await(origin.peerClosed, "Original socket EOF after off-main closure");
            assertEquals(1, origin.requests.get());
        } finally { cleanup(client, sockets); }
    }

    @Test public void originalPeerClosesOffMainButMembershipWaitsForExactMainCompletion() throws Exception {
        final Thread mainThread = Thread.currentThread();
        final var sockets = new GuardFactory(mainThread); final var client = client(sockets);
        final var worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), action -> new Thread(action, "owned-client-disposal-socket"),
                new ThreadPoolExecutor.AbortPolicy());
        final var receipts = new ConcurrentLinkedQueue<Runnable>(); final var queued = new CountDownLatch(1);
        final var memberRetained = new AtomicBoolean(true); final var released = new AtomicInteger();
        final var failed = new AtomicInteger();
        final var task = new I2pClientDisposals.Task(new Object(), client.dispatcher()::cancelAll, client.connectionPool()::evictAll);
        final var disposals = new I2pClientDisposals(() -> assertSame(mainThread, Thread.currentThread()), worker,
                receipt -> { receipts.add(receipt); queued.countDown(); }, new I2pClientDisposals.Owner() {
                    @Override public I2pClientDisposals.Task next() { return task.available() ? task : null; }
                    @Override public void completed(I2pClientDisposals.Task actual) {
                        assertSame(mainThread, Thread.currentThread()); assertSame(task, actual);
                        assertTrue(memberRetained.compareAndSet(true, false)); released.incrementAndGet();
                    }
                    @Override public void failed(I2pClientDisposals.Task actual) { failed.incrementAndGet(); }
                    @Override public void changed(I2pClientDisposals.Task actual) { }
                });
        try (final var origin = new Origin()) {
            read(client, origin); assertEquals(1, client.connectionPool().idleConnectionCount());
            disposals.drain();
            await(origin.peerClosed, "Actual peer EOF must precede fixture cleanup/main release");
            await(queued, "Original disposal did not deliver its main receipt");
            assertTrue(sockets.original.get().isClosed()); assertEquals(0, sockets.denied.get());
            assertEquals(0, client.connectionPool().connectionCount());
            assertTrue(memberRetained.get()); assertEquals(0, released.get()); assertEquals("DISPOSED", task.state());
            final var receipt = receipts.remove(); receipt.run(); receipt.run();
            assertFalse(memberRetained.get()); assertEquals(1, released.get()); assertEquals(0, failed.get());
            assertTrue(task.released()); assertEquals(1, origin.requests.get());
        } finally {
            worker.shutdownNow(); assertTrue(worker.awaitTermination(3, TimeUnit.SECONDS)); cleanup(client, sockets);
        }
    }

    private static OkHttpClient client(GuardFactory sockets) {
        return new OkHttpClient.Builder().socketFactory(sockets).proxy(Proxy.NO_PROXY)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false).build();
    }
    private static void read(OkHttpClient client, Origin origin) throws IOException {
        try (final var response = client.newCall(new Request.Builder().url(origin.url()).build()).execute()) {
            assertEquals(200, response.code()); assertEquals("x", response.body().string());
        }
    }
    private static void await(CountDownLatch signal, String message) throws InterruptedException {
        assertTrue(message, signal.await(3, TimeUnit.SECONDS));
    }
    private static void cleanup(OkHttpClient client, GuardFactory sockets) throws Exception {
        if (sockets.original.get() != null && !sockets.original.get().isClosed()) closeOnWorker(sockets.original.get());
        client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
    }
    private static void closeOnWorker(Socket original) throws Exception {
        final var failure = new AtomicReference<Throwable>();
        final var thread = new Thread(() -> {
            try { original.close(); } catch (Throwable error) { failure.set(error); }
        }, "owned-original-socket-close");
        thread.start(); thread.join(3000); assertFalse(thread.isAlive()); assertNull(failure.get());
    }

    private static final class GuardFactory extends SocketFactory {
        final Thread forbidden;
        final AtomicInteger denied = new AtomicInteger();
        final AtomicReference<Socket> original = new AtomicReference<>();
        GuardFactory(Thread forbidden) { this.forbidden = forbidden; }
        @Override public Socket createSocket() {
            final var socket = new Socket() {
                @Override public synchronized void close() throws IOException {
                    if (Thread.currentThread() == forbidden) {
                        denied.incrementAndGet(); throw new IllegalStateException("Synthetic forbidden-thread close");
                    }
                    super.close();
                }
            };
            assertTrue("Only one original connection is admitted", original.compareAndSet(null, socket)); return socket;
        }
        @Override public Socket createSocket(String host, int port) { throw new AssertionError("Unexpected preconnected socket"); }
        @Override public Socket createSocket(InetAddress host, int port) { throw new AssertionError("Unexpected preconnected socket"); }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) { throw new AssertionError("Unexpected preconnected socket"); }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) { throw new AssertionError("Unexpected preconnected socket"); }
    }

    private static final class Origin implements AutoCloseable {
        final ServerSocket server;
        final AtomicReference<Socket> original = new AtomicReference<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final AtomicInteger requests = new AtomicInteger(); final CountDownLatch peerClosed = new CountDownLatch(1);
        final Thread worker;
        Origin() throws IOException {
            server = new ServerSocket(0, 1, InetAddress.getByAddress(new byte[]{127,0,0,1})); server.setSoTimeout(5000);
            worker = new Thread(() -> {
                try (final var socket = server.accept()) {
                    original.set(socket); socket.setSoTimeout(5000); final var headers = new ByteArrayOutputStream();
                    while (!headers.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) {
                        final int value = socket.getInputStream().read(); assertTrue(value >= 0 && headers.size() < 4096); headers.write(value);
                    }
                    assertTrue(headers.toString(StandardCharsets.US_ASCII).startsWith("GET /owned HTTP/1.1\r\n"));
                    requests.incrementAndGet(); socket.getOutputStream().write(
                            "HTTP/1.1 200 OK\r\nContent-Length: 1\r\nConnection: keep-alive\r\n\r\nx".getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().flush();
                    try { assertEquals(-1, socket.getInputStream().read()); }
                    catch (SocketException reset) { assertFalse(socket.isClosed()); }
                    peerClosed.countDown();
                } catch (Throwable error) { failure.set(error); }
            }, "owned-client-disposal-origin"); worker.start();
        }
        String url() { return "http://127.0.0.1:"+server.getLocalPort()+"/owned"; }
        @Override public void close() throws Exception {
            server.close(); if (original.get() != null) original.get().close();
            worker.join(3000); assertFalse(worker.isAlive()); assertNull(failure.get());
        }
    }
}
