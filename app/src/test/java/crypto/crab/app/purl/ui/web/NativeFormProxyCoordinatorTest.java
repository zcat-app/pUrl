package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Injected backend only; Android's ProxyController is not mocked or initialized. */
public class NativeFormProxyCoordinatorTest {
    private static final InetSocketAddress TOR = new InetSocketAddress("127.0.0.1", 9050);
    private static final InetSocketAddress OTHER = new InetSocketAddress("127.0.0.1", 9150);

    @Test public void sameRouteCohortSharesOneApplicationAndWaitsForCompletion() {
        final var h = new Harness();
        final Object a = new Object(), b = new Object();
        final var ca = h.acquire(a, TOR);
        final var cb = h.acquire(b, new InetSocketAddress("127.0.0.1", 9050));
        h.backend.flush();
        assertFalse(h.coordinator.isOwnerReady(a, TOR));
        assertEquals(1, h.backend.calls.size());
        assertTrue(ca.events.isEmpty());
        assertTrue(cb.events.isEmpty());
        h.backend.complete(0);
        h.backend.flush();
        assertEquals(List.of("ready"), ca.events);
        assertEquals(List.of("ready"), cb.events);
        assertTrue(h.coordinator.isOwnerReady(a, TOR));
        assertTrue(h.coordinator.isOwnerReady(b, TOR));
    }

    @Test public void anotherRouteAndSameOwnerRouteMutationAreBusyWithoutBackendChange() {
        final var h = new Harness();
        final var owner = new Object();
        h.acquire(owner, TOR);
        h.backend.complete(0);
        h.backend.flush();
        final var other = h.acquire(new Object(), null);
        final var mutate = h.acquire(owner, OTHER);
        h.backend.flush();
        assertEquals(List.of("BUSY"), other.events);
        assertEquals(List.of("BUSY"), mutate.events);
        assertEquals(1, h.backend.calls.size());
        assertTrue(h.coordinator.isOwnerReady(owner, TOR));
        assertFalse(h.coordinator.isOwnerReady(owner, OTHER));
    }

    @Test public void onlyLastDestroyedOwnerStartsCleanupAndDifferentRouteWaitsUntilComplete() {
        final var h = new Harness();
        final Object a = new Object(), b = new Object();
        h.acquire(a, TOR);
        h.acquire(b, TOR);
        h.backend.complete(0);
        h.backend.flush();
        h.coordinator.releaseAfterDestroy(a);
        assertEquals(1, h.backend.calls.size());
        assertTrue(h.coordinator.isOwnerReady(b, TOR));
        h.coordinator.releaseAfterDestroy(b);
        assertEquals("clear", h.backend.calls.get(1).kind);
        final var refused = h.acquire(new Object(), null);
        h.backend.flush();
        assertEquals(List.of("BUSY"), refused.events);
        h.backend.complete(1);
        final var directOwner = new Object();
        final var direct = h.acquire(directOwner, null);
        assertNull(h.backend.calls.get(2).endpoint);
        assertFalse(h.coordinator.isOwnerReady(directOwner, null));
        h.backend.complete(2);
        h.backend.flush();
        assertEquals(List.of("ready"), direct.events);
        assertTrue(h.coordinator.isOwnerReady(directOwner, null));
    }

    @Test public void recreationDuringCleanupQueuesSameRouteThenReappliesBeforeGrant() {
        final var h = new Harness();
        final Object old = new Object(), replacement = new Object();
        h.acquire(old, TOR);
        h.backend.complete(0);
        h.backend.flush();
        h.coordinator.releaseAfterDestroy(old);
        final var next = h.acquire(replacement, TOR);
        h.backend.flush();
        assertTrue(next.events.isEmpty());
        assertEquals(2, h.backend.calls.size());
        h.backend.complete(1);
        assertEquals(3, h.backend.calls.size());
        assertFalse(h.coordinator.isOwnerReady(replacement, TOR));
        h.backend.complete(2);
        h.backend.flush();
        assertEquals(List.of("ready"), next.events);
    }

    @Test public void destroyDuringApplicationSerializesCleanupEvenWithReplacementWaiting() {
        final var h = new Harness();
        final Object old = new Object(), replacement = new Object();
        final var canceled = h.acquire(old, TOR);
        h.coordinator.releaseAfterDestroy(old);
        final var next = h.acquire(replacement, TOR);
        assertEquals(1, h.backend.calls.size());
        h.backend.complete(0);
        h.backend.flush();
        assertEquals("clear", h.backend.calls.get(1).kind);
        assertTrue(canceled.events.isEmpty());
        assertTrue(next.events.isEmpty());
        h.backend.complete(1);
        h.backend.complete(2);
        h.backend.flush();
        assertEquals(List.of("ready"), next.events);
    }

    @Test public void canceledAcquisitionKeepsLeaseAndRequiresExplicitSameRouteReacquire() {
        final var h = new Harness();
        final var owner = new Object();
        final var canceled = h.acquire(owner, TOR);
        h.coordinator.cancelPending(owner);
        h.backend.complete(0);
        h.backend.flush();
        assertTrue(canceled.events.isEmpty());
        assertFalse(h.coordinator.isOwnerReady(owner, TOR));
        final var refused = h.acquire(new Object(), null);
        final var fresh = h.acquire(owner, TOR);
        h.backend.flush();
        assertEquals(List.of("BUSY"), refused.events);
        assertEquals(List.of("ready"), fresh.events);
        assertEquals(1, h.backend.calls.size());
    }

    @Test public void destroyOrCancelSuppressesAlreadyQueuedSuccess() {
        for (final boolean destroy : new boolean[]{false, true}) {
            final var h = new Harness();
            final var owner = new Object();
            final var callback = h.acquire(owner, TOR);
            h.backend.complete(0);
            if (destroy) h.coordinator.releaseAfterDestroy(owner);
            else h.coordinator.cancelPending(owner);
            h.backend.flush();
            assertTrue(callback.events.isEmpty());
            assertFalse(h.coordinator.isOwnerReady(owner, TOR));
        }
    }

    @Test public void replacementCallbackAndDuplicateProviderCallbacksCannotDoubleEnable() {
        final var h = new Harness();
        final var owner = new Object();
        final var old = h.acquire(owner, TOR);
        h.backend.complete(0);
        final var current = h.acquire(owner, TOR);
        h.backend.complete(0);
        h.backend.flush();
        assertTrue(old.events.isEmpty());
        assertEquals(List.of("ready"), current.events);
        h.coordinator.releaseAfterDestroy(owner);
        h.backend.complete(1);
        final var nextOwner = new Object();
        final var next = h.acquire(nextOwner, null);
        h.backend.complete(0);
        h.backend.complete(1);
        h.backend.flush();
        assertFalse(h.coordinator.isOwnerReady(nextOwner, null));
        assertTrue(next.events.isEmpty());
        h.backend.complete(2);
        h.backend.flush();
        assertEquals(List.of("ready"), next.events);
    }

    @Test public void queuedReplacementCanBeDestroyedWithoutReapplying() {
        final var h = new Harness();
        final Object a = new Object(), b = new Object();
        h.acquire(a, TOR);
        h.backend.complete(0);
        h.backend.flush();
        h.coordinator.releaseAfterDestroy(a);
        final var queued = h.acquire(b, TOR);
        h.coordinator.releaseAfterDestroy(b);
        h.backend.complete(1);
        h.backend.flush();
        assertEquals(2, h.backend.calls.size());
        assertTrue(queued.events.isEmpty());
        h.acquire(new Object(), null);
        assertEquals(3, h.backend.calls.size());
    }

    @Test public void unsupportedProviderDoesNotReserveOwnerOrInvokeProxyChanges() {
        final var h = new Harness();
        h.backend.supported = false;
        final var unsupported = h.acquire(new Object(), TOR);
        h.backend.flush();
        assertEquals(List.of("UNSUPPORTED"), unsupported.events);
        assertTrue(h.backend.calls.isEmpty());
        h.backend.supported = true;
        h.acquire(new Object(), null);
        assertEquals(1, h.backend.calls.size());
    }

    @Test public void partialApplicationFailureRetainsLeaseUntilDestroyAndSuccessfulCleanup() {
        final var h = new Harness();
        final var owner = new Object();
        h.backend.throwApply = true;
        final var failed = h.acquire(owner, TOR);
        h.backend.flush();
        assertEquals(List.of("CONFIG"), failed.events);
        assertFalse(h.coordinator.isOwnerReady(owner, TOR));
        final var refused = h.acquire(new Object(), null);
        final var retry = h.acquire(owner, TOR);
        h.backend.flush();
        assertEquals(List.of("BUSY"), refused.events);
        assertEquals(List.of("CONFIG"), retry.events);
        h.coordinator.releaseAfterDestroy(owner);
        h.backend.complete(1);
        h.backend.throwApply = false;
        h.acquire(new Object(), null);
        assertEquals(3, h.backend.calls.size());
    }

    @Test public void failedCleanupCannotGrantAnyNewOwnerOrFallbackToDirect() {
        final var h = new Harness();
        final var owner = new Object();
        h.acquire(owner, TOR);
        h.backend.complete(0);
        h.backend.flush();
        h.backend.throwClear = true;
        h.coordinator.releaseAfterDestroy(owner);
        final var same = h.acquire(new Object(), TOR);
        final var direct = h.acquire(new Object(), null);
        h.backend.complete(1); // A late callback after the synchronous failure is stale.
        h.backend.flush();
        assertEquals(List.of("CONFIG"), same.events);
        assertEquals(List.of("CONFIG"), direct.events);
        assertEquals(2, h.backend.calls.size());
    }

    @Test public void equalObjectsAreStillIndependentWebViewOwners() {
        final var h = new Harness();
        final Object a = new String("owner"), b = new String("owner");
        h.acquire(a, TOR);
        h.acquire(b, TOR);
        h.backend.complete(0);
        h.backend.flush();
        h.coordinator.releaseAfterDestroy(a);
        assertTrue(h.coordinator.isOwnerReady(b, TOR));
        assertEquals(1, h.backend.calls.size());
    }

    @Test public void allPublicStateOperationsEnforceMainThreadContract() {
        final var h = new Harness();
        h.backend.mainThread = false;
        final var owner = new Object();
        assertThrows(IllegalStateException.class, () -> h.acquire(owner, TOR));
        assertThrows(IllegalStateException.class, () -> h.coordinator.isOwnerReady(owner, TOR));
        assertThrows(IllegalStateException.class, () -> h.coordinator.cancelPending(owner));
        assertThrows(IllegalStateException.class, () -> h.coordinator.releaseAfterDestroy(owner));
        assertTrue(h.backend.calls.isEmpty());
    }

    @Test public void reusedPortDoesNotAdmitAnotherControllerGeneration() {
        final var h = new Harness();
        final var owner = new Object();
        final var route = NativeRouteIdentity.tor(7, TOR);
        final var callback = new Capture();
        h.coordinator.acquire(owner, route, OTHER, callback);
        h.backend.complete(0);
        h.backend.flush();
        assertTrue(h.coordinator.isOwnerReady(owner, route, OTHER));
        final var newer = NativeRouteIdentity.tor(8, TOR);
        final var denied = new Capture();
        h.coordinator.acquire(new Object(), newer, OTHER, denied);
        h.backend.flush();
        assertEquals(List.of("BUSY"), denied.events);
        assertFalse(h.coordinator.isOwnerReady(owner, newer, OTHER));
        assertEquals(1, h.backend.calls.size());
        h.coordinator.releaseAfterDestroy(owner);
        h.backend.complete(1);
        final var replacement = new Object();
        h.coordinator.acquire(replacement, newer, OTHER, new Capture());
        h.backend.complete(2);
        h.backend.flush();
        assertTrue(h.coordinator.isOwnerReady(replacement, newer, OTHER));
    }

    @Test public void fixedPoliciesAndLegacyCohortsCannotShareAnEndpointAccidentally() {
        final var h = new Harness();
        final var owner = new Object();
        h.coordinator.acquire(owner, NativeRouteIdentity.direct(), OTHER, new Capture());
        h.backend.complete(0);
        h.backend.flush();
        final var tor = new Capture();
        h.coordinator.acquire(new Object(), NativeRouteIdentity.tor(0, TOR), OTHER, tor);
        final var legacy = h.acquire(new Object(), OTHER);
        final var wrongBroker = new Capture();
        h.coordinator.acquire(new Object(), NativeRouteIdentity.direct(), TOR, wrongBroker);
        h.backend.flush();
        assertEquals(List.of("BUSY"), tor.events);
        assertEquals(List.of("BUSY"), legacy.events);
        assertEquals(List.of("BUSY"), wrongBroker.events);
        assertFalse(h.coordinator.isOwnerReady(owner, OTHER));
        assertEquals(1, h.backend.calls.size());
    }

    @Test public void sameExplicitPolicyGenerationAndBrokerShareOneLease() {
        final var h = new Harness();
        final var first = new Object();
        final var second = new Object();
        final var a = new Capture();
        final var b = new Capture();
        h.coordinator.acquire(first, NativeRouteIdentity.tor(3, TOR), OTHER, a);
        h.coordinator.acquire(second, NativeRouteIdentity.tor(3, TOR), OTHER, b);
        h.backend.complete(0);
        h.backend.flush();
        assertEquals(List.of("ready"), a.events);
        assertEquals(List.of("ready"), b.events);
        h.coordinator.releaseAfterDestroy(first);
        assertTrue(h.coordinator.isOwnerReady(second, NativeRouteIdentity.tor(3, TOR), OTHER));
        assertEquals(1, h.backend.calls.size());
    }

    private static final class Capture implements NativeFormProxyCoordinator.Callback {
        final List<String> events = new ArrayList<>();
        @Override public void acquired() { events.add("ready"); }
        @Override public void failed(NativeFormProxyCoordinator.Failure reason) { events.add(reason.name()); }
    }

    private static final class Harness {
        final FakeBackend backend = new FakeBackend();
        final NativeFormProxyCoordinator coordinator = new NativeFormProxyCoordinator(backend);
        Capture acquire(Object owner, InetSocketAddress endpoint) {
            final var capture = new Capture();
            coordinator.acquire(owner, endpoint, capture);
            return capture;
        }
    }

    private static final class Call {
        final String kind;
        final InetSocketAddress endpoint;
        final Runnable complete;
        Call(String kind, InetSocketAddress endpoint, Runnable complete) {
            this.kind = kind;
            this.endpoint = endpoint;
            this.complete = complete;
        }
    }

    private static final class FakeBackend implements NativeFormProxyCoordinator.Backend {
        final List<Call> calls = new ArrayList<>();
        final ArrayDeque<Runnable> notifications = new ArrayDeque<>();
        boolean supported = true, mainThread = true, throwApply, throwClear;
        @Override public void assertMainThread() {
            if (!mainThread) throw new IllegalStateException("not main");
        }
        @Override public boolean isSupported() { return supported; }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            calls.add(new Call("apply", endpoint, completion));
            if (throwApply) throw new IllegalStateException("synthetic provider failure");
        }
        @Override public void clear(Runnable completion) {
            calls.add(new Call("clear", null, completion));
            if (throwClear) throw new IllegalStateException("synthetic provider failure");
        }
        @Override public void post(Runnable notification) { notifications.add(notification); }
        void complete(int call) { calls.get(call).complete.run(); }
        void flush() {
            int remaining = 100;
            while (!notifications.isEmpty()) {
                if (--remaining == 0) throw new AssertionError("notification loop");
                notifications.remove().run();
            }
        }
    }
}
