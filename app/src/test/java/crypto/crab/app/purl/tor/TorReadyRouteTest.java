package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;

import okhttp3.OkHttpClient;

/** Pure immutable-snapshot checks. No Handler, native engine, DNS or network is initialized. */
public class TorReadyRouteTest {
    private static final InetSocketAddress A = new InetSocketAddress("127.0.0.1", 9050);
    private static final InetSocketAddress B = new InetSocketAddress("127.0.0.1", 9150);

    @Test public void repeatedReadyVerificationOfSameTransportPreservesAuthority() throws Exception {
        final var h = new Harness();
        final var client = client(A);
        h.ready(7, A, client, 100);
        final var captured = h.controller.requireReadyRoute();
        assertEquals(7, captured.generation);
        assertEquals(A, captured.endpoint);
        assertSame(client, captured.client());
        h.now = 200;
        h.ready(7, A, client, 200);
        assertTrue(captured.isCurrent());
        assertTrue(h.controller.isCurrent(captured));
        assertNotSame(captured, h.controller.requireReadyRoute());
    }

    @Test public void samePortNewGenerationAndSameGenerationReplacedClientOrEndpointAreStale() throws Exception {
        for (int mutation = 0; mutation < 3; mutation++) {
            final var h = new Harness();
            final var original = client(A);
            h.ready(7, A, original, 100);
            final var captured = h.controller.requireReadyRoute();
            h.ready(mutation == 0 ? 8 : 7, mutation == 1 ? B : A,
                    mutation == 0 ? original : client(mutation == 1 ? B : A), 100);
            assertFalse(captured.isCurrent());
            assertTrue(h.controller.requireReadyRoute().isCurrent());
        }
    }

    @Test public void freshnessAndUnavailableStatesRefuseWithoutHandlerOrBootstrap() throws Exception {
        final var h = new Harness();
        h.ready(2, A, client(A), 100);
        final var captured = h.controller.requireReadyRoute();
        h.now = 1100; // Exactly at freshness deadline.
        assertFalse(captured.isCurrent());
        assertThrows(IOException.class, h.controller::requireReadyRoute);
        for (final var state : new TorController.State[]{TorController.State.STARTING, TorController.State.FAILED}) {
            h.snapshot(new TorController.Snapshot(state, null, 3, h.now, null, null));
            assertFalse(captured.isCurrent());
            assertThrows(IOException.class, h.controller::requireReadyRoute);
        }
        // A call to onMain/start/retry would dereference the intentionally absent Handler/backend.
    }

    @Test public void owningControllerIsPartOfAuthorityEvenWithIdenticalSnapshotFields() throws Exception {
        final var first = new Harness();
        final var second = new Harness();
        final var shared = client(A);
        first.ready(1, A, shared, 100);
        second.ready(1, A, shared, 100);
        final var captured = first.controller.requireReadyRoute();
        assertFalse(second.controller.isCurrent(captured));
        assertTrue(first.controller.isCurrent(captured));
    }

    @Test public void captureNeverPairsFieldsFromDifferentReadySnapshots() throws Exception {
        final var h = new Harness();
        final var oldClient = client(A);
        h.ready(1, A, oldClient, 100);
        final var replacement = new TorController.Snapshot(TorController.State.READY, null, 2, 100, client(B), B);
        h.onClockRead = () -> h.snapshot(replacement);
        final var captured = h.controller.requireReadyRoute();
        assertEquals(1, captured.generation);
        assertEquals(A, captured.endpoint);
        assertSame(oldClient, captured.client());
        assertFalse(captured.isCurrent());
        assertEquals(2, h.controller.requireReadyRoute().generation);
    }

    @Test public void invalidOrMismatchedVerifiedEndpointCannotYieldAuthority() throws Exception {
        final var h = new Harness();
        for (final var endpoint : new InetSocketAddress[]{null,
                InetSocketAddress.createUnresolved("localhost", 9050), new InetSocketAddress("0.0.0.0", 9050),
                new InetSocketAddress("192.0.2.1", 9050), new InetSocketAddress("127.0.0.1", 0)}) {
            h.ready(1, endpoint, client(A), 100);
            assertThrows(IOException.class, h.controller::requireReadyRoute);
        }
        h.ready(1, A, new OkHttpClient.Builder().proxy(Proxy.NO_PROXY).build(), 100);
        assertThrows(IOException.class, h.controller::requireReadyRoute);
        h.ready(1, A, client(B), 100);
        assertThrows(IOException.class, h.controller::requireReadyRoute);
        h.ready(-1, A, client(A), 100);
        assertThrows(IOException.class, h.controller::requireReadyRoute);
    }

    @Test public void resolvedLoopbackLabelIsRemovedWithoutNameLookup() throws Exception {
        final var h = new Harness();
        final var labelled = new InetSocketAddress(InetAddress.getByAddress("synthetic.invalid", new byte[]{127, 0, 0, 1}), 9050);
        h.ready(1, labelled, client(labelled), 100);
        final var route = h.controller.requireReadyRoute();
        assertEquals("127.0.0.1", route.endpoint.getHostString());
        assertTrue(route.isCurrent());
    }

    private static OkHttpClient client(InetSocketAddress endpoint) {
        return new OkHttpClient.Builder().proxy(new Proxy(Proxy.Type.SOCKS, endpoint)).build();
    }

    private static final class Harness {
        long now = 100;
        Runnable onClockRead;
        final TorController controller = new TorController(null, null, () -> {
            final var action = onClockRead;
            onClockRead = null;
            if (action != null) action.run();
            return now;
        }, new TorController.Timing(100, 1000, 100, 100, 1000), TorReadyRouteTest::client);
        void ready(long generation, InetSocketAddress endpoint, OkHttpClient client, long verifiedAt) {
            snapshot(new TorController.Snapshot(TorController.State.READY, null, generation, verifiedAt, client, endpoint));
        }
        void snapshot(TorController.Snapshot snapshot) {
            try {
                final Field current = TorController.class.getDeclaredField("current");
                current.setAccessible(true);
                current.set(controller, snapshot);
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
    }
}
