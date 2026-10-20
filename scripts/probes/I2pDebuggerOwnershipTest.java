package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.EventListener;
import crypto.crab.app.purl.i2p.I2pDebuggerCallObservation;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Test;

/**
 * Opt-in host socket/app-owner composition using the published JVM variant.
 * Not an Android unit-test source, route, worker or Stop receipt.
 */
public class I2pDebuggerOwnershipTest {
    @Test public void addedListenerObservesOriginalTimeoutBeforeCleanupAndPreservesFactory() throws Exception {
        observedCall(false);
    }

    @Test public void addedListenerObservesOriginalResponseWithoutReplacingFactory() throws Exception {
        observedCall(true);
    }

    private static void observedCall(boolean complete) throws Exception {
        final var baselineConnects = new AtomicInteger();
        final var baselineFailures = new AtomicInteger();
        final var baselineResponses = new AtomicInteger();
        final var observation = new I2pDebuggerCallObservation();
        final var client = new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(350, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false).eventListenerFactory(call -> new EventListener() {
                    @Override public void connectStart(okhttp3.Call actual, InetSocketAddress address, Proxy proxy) {
                        baselineConnects.incrementAndGet();
                    }
                    @Override public void callFailed(okhttp3.Call actual, IOException error) { baselineFailures.incrementAndGet(); }
                    @Override public void responseHeadersEnd(okhttp3.Call actual, okhttp3.Response response) { baselineResponses.incrementAndGet(); }
                }).build();
        final var observed = client.newBuilder().addInterceptor(chain -> {
            final var attempt = observation.observe(chain.call());
            assertNotNull(attempt);
            try { return chain.proceed(chain.request()); }
            catch (IOException failure) { attempt.interceptorFailed(failure); throw failure; }
        }).build();
        assertSame(client.eventListenerFactory(), observed.eventListenerFactory());
        assertSame(client.connectionPool(), observed.connectionPool());
        assertEquals(client.protocols(), observed.protocols());
        try (final var origin = new OriginalOrigin(complete, complete)) {
            final var call = observed.newCall(new Request.Builder().url(origin.url()).build());
            if (complete) {
                try (final var response = call.execute()) {
                    assertEquals(200, response.code());
                    assertEquals("x", response.body().string());
                }
            } else {
                try (final var response = call.execute()) { fail("Original stalled headers must time out"); }
                catch (java.net.SocketTimeoutException expected) { assertFalse(call.isCanceled()); }
            }
            await(origin.requestSeen, "Original observed request never reached owned origin");
            await(origin.peerClosed, "Original socket must close before fixture cleanup");
            final String beforeCleanup = observation.freeze();
            assertTrue(beforeCleanup, beforeCleanup.contains("calls=1,overflow=false"));
            assertTrue(beforeCleanup, beforeCleanup.contains("connects=1,tlsStarts=0,acquired=1,requests=1"));
            assertTrue(beforeCleanup, beforeCleanup.contains("cancelled=false"));
            assertEquals(1, baselineConnects.get());
            assertEquals(complete ? 1 : 0, baselineResponses.get());
            assertEquals(complete ? 0 : 1, baselineFailures.get());
            if (complete) {
                assertTrue(beforeCleanup, beforeCleanup.contains("responses=1,status=200,ended=true,failed=false"));
            } else {
                assertTrue(beforeCleanup, beforeCleanup.contains("responses=0,status=0,ended=false,failed=true"));
                assertTrue(beforeCleanup, beforeCleanup.contains("callFailure=java.net.SocketTimeoutException"));
                assertTrue(beforeCleanup, beforeCleanup.contains("interceptorFailure=java.net.SocketTimeoutException"));
            }
            assertFalse(beforeCleanup.contains(origin.url()));
            assertFalse(beforeCleanup.contains("127.0.0.1"));
            assertFalse(beforeCleanup.contains("/owned"));
            call.cancel();
            assertTrue(observation.snapshot().contains("cancelled=true"));
            assertEquals("Cleanup must not rewrite the original failure snapshot", beforeCleanup, observation.freeze());
            assertEquals(1, origin.requests.get());
        } finally {
            observed.connectionPool().evictAll();
            observed.dispatcher().executorService().shutdownNow();
        }
    }

    @Test public void pauseAndCloseCancelOriginalCallBlockedBeforeResponseWithoutEarlyRefund() throws Exception {
        for (final boolean close : new boolean[]{false, true}) cancellation(false, close);
    }

    @Test public void pauseAndCloseWakeHeldResponseAndCloseOriginalSocketWithoutDelivery() throws Exception {
        for (final boolean close : new boolean[]{false, true}) cancellation(true, close);
    }

    private static void cancellation(final boolean heldResponse, final boolean close) throws Exception {
        final var attempts = new AtomicInteger();
        final var client = new OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .eventListener(new EventListener() {
                    @Override public void connectStart(okhttp3.Call call, InetSocketAddress address, Proxy proxy) {
                        attempts.incrementAndGet();
                    }
                }).build();
        final var disposal = Executors.newSingleThreadExecutor(task -> new Thread(task, "p053-owned-disposal"));
        final var scope = new ViewerRequestScope(disposal);
        final var capacity = new I2pDebuggerCapacity();
        final var queue = new RequestDebugger(() -> { });
        queue.setPausing(true);
        final var work = scope.beginRequest();
        final var admission = queue.admit(work);
        work.recordDebuggerAdmission(admission);
        assertTrue(work.ownDebugger(capacity.tryAcquire()));
        final var producerAtExit = new CountDownLatch(1);
        final var releaseProducer = new CountDownLatch(1);
        final var failure = new AtomicReference<Throwable>();
        final var decision = new AtomicReference<RequestDebugger.Decision>();
        final var delivered = new AtomicInteger();
        Thread producer = null;
        try (final var origin = new OriginalOrigin(heldResponse)) {
            final var call = client.newCall(new Request.Builder().url(origin.url()).build());
            assertTrue(work.registerCall(call));
            producer = new Thread(() -> {
                try {
                    final var response = call.execute();
                    assertTrue("Only the original current producer owns this response", work.ownResponse(response));
                    assertTrue("This case requires an original response checkpoint", heldResponse);
                    decision.set(queue.awaitAdmitted(admission, "owned response", true, 0, work::isCurrent));
                    if (decision.get() == RequestDebugger.Decision.CONTINUE) delivered.incrementAndGet();
                } catch (IOException cancelled) {
                    if (heldResponse || !call.isCanceled()) failure.compareAndSet(null, cancelled);
                } catch (Throwable error) {
                    failure.compareAndSet(null, error);
                } finally {
                    work.finish();
                    producerAtExit.countDown();
                    try {
                        assertTrue("Original producer exit was not released", releaseProducer.await(5, TimeUnit.SECONDS));
                    } catch (Throwable error) { failure.compareAndSet(null, error); }
                    work.producerFinished();
                    queue.forget(admission);
                }
            }, "p053-original-call-producer");
            producer.start();
            await(origin.requestSeen, "Original request did not reach the owned origin");
            if (heldResponse) awaitPause(queue, failure);
            else assertNull(queue.head());
            assertEquals(1, capacity.occupied());
            assertEquals(0, delivered.get());
            assertEquals(1, origin.requests.get());

            // These are the production scope invalidation/wake operations, not a
            // simulated successful cancel callback or a worker-retirement receipt.
            if (close) scope.close(); else scope.pause();
            queue.wake();
            assertFalse(work.isCurrent());
            assertNull(scope.beginRequest());
            await(producerAtExit, "Original request did not leave execute/checkpoint");
            await(origin.peerClosed, "Original socket did not close before fixture cleanup");
            // A FIFO sentinel follows the original cancel/body-close drains. This
            // makes the refund assertion independent of cleanup-thread scheduling.
            disposal.submit(() -> { }).get(3, TimeUnit.SECONDS);
            assertNull(origin.failure.get());
            assertNull(failure.get());
            assertTrue(call.isCanceled());
            if (heldResponse) assertEquals(RequestDebugger.Decision.DROP, decision.get());
            else assertNull(decision.get());
            assertEquals(0, queue.pendingCount());
            assertEquals(0, delivered.get());
            assertEquals(1, attempts.get());
            assertEquals(1, origin.requests.get());
            assertEquals("Socket closure alone cannot refund an executing producer", 1, capacity.occupied());

            releaseProducer.countDown();
            producer.join(3000);
            assertFalse("Original producer leaked", producer.isAlive());
            assertNull(failure.get());
            awaitCapacity(capacity, 0);
            scope.resume();
            if (close) assertNull(scope.beginRequest());
            else {
                assertEquals("Resume cannot create or replay a request", 0, scope.activeCount());
                final var fresh = scope.beginRequest();
                assertNotNull(fresh);
                assertTrue(fresh.isCurrent());
                assertFalse("Resume cannot revive the original request", work.isCurrent());
                fresh.finish();
            }
            assertEquals(1, origin.requests.get());
            assertEquals(0, delivered.get());
        } finally {
            releaseProducer.countDown();
            scope.close();
            queue.wake();
            if (producer != null) {
                producer.join(3000);
                assertFalse("Original producer leaked during cleanup", producer.isAlive());
            }
            client.connectionPool().evictAll();
            client.dispatcher().executorService().shutdownNow();
            disposal.shutdownNow();
            assertTrue("Original disposal executor leaked", disposal.awaitTermination(3, TimeUnit.SECONDS));
        }
    }

    private static void awaitPause(RequestDebugger queue, AtomicReference<Throwable> failure) throws Exception {
        final long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (queue.head() == null && failure.get() == null && System.nanoTime() < until) Thread.sleep(5);
        assertNull(failure.get());
        final var pause = queue.head();
        assertNotNull("Original response never entered its admitted checkpoint", pause);
        assertTrue(pause.sent);
    }

    private static void await(CountDownLatch signal, String message) throws InterruptedException {
        assertTrue(message, signal.await(3, TimeUnit.SECONDS));
    }

    private static void awaitCapacity(I2pDebuggerCapacity capacity, int expected) throws InterruptedException {
        final long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (capacity.occupied() != expected && System.nanoTime() < until) Thread.sleep(5);
        assertEquals(expected, capacity.occupied());
    }

    /** No response completion and no origin-side close until peer EOF/reset was observed. */
    private static final class OriginalOrigin implements AutoCloseable {
        final ServerSocket listener;
        final AtomicReference<Socket> original = new AtomicReference<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final AtomicInteger requests = new AtomicInteger();
        final CountDownLatch requestSeen = new CountDownLatch(1), peerClosed = new CountDownLatch(1);
        final Thread worker;

        OriginalOrigin(boolean headers) throws IOException { this(headers, false); }
        OriginalOrigin(boolean headers, boolean complete) throws IOException {
            listener = new ServerSocket(0, 1, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
            listener.setSoTimeout(5000);
            worker = new Thread(() -> {
                try (final var socket = listener.accept()) {
                    original.set(socket);
                    socket.setSoTimeout(5000);
                    final var bytes = new ByteArrayOutputStream();
                    while (true) {
                        final int next = socket.getInputStream().read();
                        if (next < 0) throw new IOException("Request headers ended early");
                        bytes.write(next);
                        assertTrue("Request header bound", bytes.size() <= 4096);
                        if (bytes.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) break;
                    }
                    assertTrue(bytes.toString(StandardCharsets.US_ASCII).startsWith("GET /owned HTTP/1.1\r\n"));
                    requests.incrementAndGet();
                    requestSeen.countDown();
                    if (headers) {
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: " + (complete ? "1" : "8") + "\r\n"
                                + (complete ? "Connection: close\r\n" : "")
                                + "Content-Type: text/plain\r\n\r\nx").getBytes(StandardCharsets.US_ASCII));
                        socket.getOutputStream().flush();
                    }
                    try {
                        assertEquals("No second request or body may be sent", -1, socket.getInputStream().read());
                    } catch (SocketException reset) {
                        // A peer reset also proves this exact connection closed.
                        assertFalse("Fixture did not close the socket to produce this result", socket.isClosed());
                    }
                    peerClosed.countDown();
                } catch (Throwable error) { failure.compareAndSet(null, error); }
            }, "p053-original-http-origin");
            worker.start();
        }

        String url() { return "http://127.0.0.1:" + listener.getLocalPort() + "/owned"; }

        @Override public void close() throws Exception {
            listener.close();
            final var socket = original.get();
            if (socket != null) socket.close();
            worker.join(3000);
            assertFalse("Original origin thread leaked", worker.isAlive());
            assertNull("Original origin failed", failure.get());
        }
    }
}
