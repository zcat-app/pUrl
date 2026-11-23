package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

/** Exercises the existing coordinator as the sole member/proxy authority, with controlled receipts. */
public class NativeRouteCoordinatorTest {
    private static final NativeRouteIdentity DIRECT = NativeRouteIdentity.direct();
    private static final InetSocketAddress UPSTREAM = new InetSocketAddress("127.0.0.1", 9050);
    private static final InetSocketAddress BROKER = new InetSocketAddress("127.0.0.1", 12345);
    private static final NativeRouteIdentity TOR = NativeRouteIdentity.tor(1, UPSTREAM);

    @Test public void nymCannotAcquireTorOrDirectAuthorityThroughLegacyOrFixedEntry() throws Exception {
        final var h = new Harness();
        final var identity = NativeRouteIdentity.nym(new Object(), 1, BROKER);
        assertThrows(IOException.class,
                () -> h.coordinator.readyIdentity(NativeRouteIdentity.Policy.NYM_HTTPS));
        assertEquals(List.of("failed:STALE"), h.acquireAndFlush(new Object(), identity).events);
        final var outcomes = new ArrayList<String>();
        h.coordinator.acquire(new Object(), identity, BROKER, new NativeFormProxyCoordinator.Callback() {
            public void acquired() { outcomes.add("acquired"); }
            public void failed(NativeFormProxyCoordinator.Failure reason) { outcomes.add(reason.name()); }
        });
        h.backend.flush();
        assertEquals(List.of("STALE"), outcomes);
        assertTrue(h.worker.tasks.isEmpty());
        assertTrue(h.backend.calls.isEmpty());
        assertTrue(h.brokers.isEmpty());
    }

    @Test public void preparationReservationExcludesBothFacadesWithoutProxyOrBrokerEffects() {
        final var h = new Harness(); final Object epoch = new Object();
        final var reservation = h.coordinator.reservePreparation(epoch); assertNotNull(reservation);
        assertTrue(reservation.isCurrent());
        assertEquals(NativeFormProxyCoordinator.Availability.PREPARING, h.coordinator.availability());
        assertNull(h.coordinator.reservePreparation(new Object()));
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        final var failures = new ArrayList<String>();
        h.coordinator.acquire(new Object(), (InetSocketAddress) null, new NativeFormProxyCoordinator.Callback() {
            public void acquired() { failures.add("acquired"); }
            public void failed(NativeFormProxyCoordinator.Failure reason) { failures.add(reason.name()); }
        });
        h.backend.flush(); assertEquals(List.of("BUSY"), failures);
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.backend.calls.isEmpty()); assertTrue(h.brokers.isEmpty());
        assertNull(h.coordinator.releasePreparation(new Object(), reservation));
        final var other = new Harness(); assertNull(other.coordinator.releasePreparation(epoch, reservation));
        final var receipt = h.coordinator.releasePreparation(epoch, reservation);
        assertNotNull(receipt); assertTrue(receipt.matches(reservation)); assertFalse(reservation.isCurrent());
        assertNull(h.coordinator.releasePreparation(epoch, reservation));
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        final var replacement = h.coordinator.reservePreparation(new Object()); assertNotNull(replacement);
        assertFalse(receipt.matches(replacement)); assertTrue(replacement.isCurrent());
    }

    @Test public void preparationCannotReserveAcrossStartingApplyingLiveClearingOrBlockedRetirement() {
        final var h = new Harness(); final Object owner = new Object();
        h.acquire(owner, TOR); assertNull(h.coordinator.reservePreparation(new Object()));
        h.start(); assertNull(h.coordinator.reservePreparation(new Object()));
        h.backend.complete(0); h.backend.flush(); assertNull(h.coordinator.reservePreparation(new Object()));
        h.coordinator.releaseAfterDestroy(owner); assertNull(h.coordinator.reservePreparation(new Object()));
        h.brokers.get(0).stopped = false; h.worker.run(); h.backend.flush();
        h.backend.complete(1); h.backend.flush(); assertNull(h.coordinator.reservePreparation(new Object()));
        h.brokers.get(0).stopped = true; h.coordinator.retryRetirement(); h.worker.run(); h.backend.flush();
        assertNotNull(h.coordinator.reservePreparation(new Object()));
    }

    @Test public void compatibleOwnersShareOneBrokerApplyAndOnlyLastDestroyedOwnerClears() {
        for (final var identity : new NativeRouteIdentity[]{DIRECT, TOR}) {
            final var h = new Harness();
            final Object a = new Object(), b = new Object();
            final var first = h.acquire(a, identity);
            final var second = h.acquire(b, identity);
            assertEquals(1, h.worker.tasks.size());
            assertTrue(h.backend.calls.isEmpty());
            h.start();
            assertEquals(1, h.brokers.size());
            assertEquals(1, h.backend.calls.size());
            assertEquals(BROKER, h.backend.calls.get(0).endpoint);
            assertTrue(first.events.isEmpty());
            h.backend.complete(0); h.backend.flush();
            assertTrue(h.coordinator.isRouteReady(a, first.lease));
            assertTrue(h.coordinator.isRouteReady(b, second.lease));
            assertEquals(first.lease.endpoint(), second.lease.endpoint());
            h.coordinator.releaseAfterDestroy(a);
            assertFalse(first.lease.isCurrent());
            assertTrue(second.lease.isCurrent());
            assertTrue(h.worker.tasks.isEmpty());
            assertEquals(1, h.backend.calls.size());
            h.coordinator.releaseAfterDestroy(b);
            assertFalse(second.lease.isCurrent());
            assertEquals("clear", h.backend.calls.get(1).kind);
            h.stopAndClear(1);
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        }
    }

    @Test public void incompatiblePolicyGenerationAndLegacyCannotStealTheProcessProxy() {
        final var h = new Harness(); final var owner = new Object();
        final var live = h.ready(owner, TOR);
        for (final var identity : new NativeRouteIdentity[]{DIRECT, NativeRouteIdentity.tor(2, UPSTREAM),
                NativeRouteIdentity.tor(1, new InetSocketAddress("127.0.0.1", 9150))}) {
            assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), identity).events);
            assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(owner, identity).events);
        }
        final var legacy = new ArrayList<String>();
        h.coordinator.acquire(new Object(), (InetSocketAddress) null, new NativeFormProxyCoordinator.Callback() {
            @Override public void acquired() { legacy.add("ready"); }
            @Override public void failed(NativeFormProxyCoordinator.Failure reason) { legacy.add(reason.name()); }
        });
        h.backend.flush();
        assertEquals(List.of("BUSY"), legacy);
        assertEquals(1, h.brokers.size()); assertEquals(1, h.backend.calls.size());
        assertTrue(live.lease.isCurrent());
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
    }

    @Test public void unsupportedProviderAndStaleSourceRefuseBeforeFactoryOrOwnerReservation() {
        final var h = new Harness(); h.backend.supported = false;
        assertEquals(List.of("failed:UNSUPPORTED"), h.acquireAndFlush(new Object(), DIRECT).events);
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.brokers.isEmpty());
        h.backend.supported = true;
        assertEquals(List.of("failed:STALE"), h.acquireAndFlush(new Object(), NativeRouteIdentity.tor(2, UPSTREAM)).events);
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.backend.calls.isEmpty());
        final var owner = new Object(); h.ready(owner, DIRECT);
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
    }

    @Test public void clearAndTrueTerminationAreIndependentBarriersInEitherOrder() {
        for (boolean clearFirst : new boolean[]{false, true}) {
            final var h = new Harness(); final var owner = new Object(); h.ready(owner, DIRECT);
            h.coordinator.releaseAfterDestroy(owner);
            if (clearFirst) { h.backend.complete(1); h.backend.flush(); }
            else { h.worker.run(); h.backend.flush(); }
            assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
            assertEquals(1, h.brokers.size()); assertEquals(2, h.backend.calls.size());
            if (clearFirst) { h.worker.run(); h.backend.flush(); }
            else { h.backend.complete(1); h.backend.flush(); }
            assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
            assertTrue(h.worker.tasks.isEmpty()); assertEquals(1, h.brokers.size());
            final var next = new Object(); h.ready(next, TOR);
            assertEquals(2, h.brokers.size());
            h.coordinator.releaseAfterDestroy(next); h.stopAndClear(3);
        }
    }

    @Test public void blockedRetirementAfterClearRefusesAllPoliciesAndRetryNeverCreatesAReplacement() {
        final var h = new Harness(); final var owner = new Object(); final var live = h.ready(owner, DIRECT);
        h.brokers.get(0).stopped = false;
        h.coordinator.releaseAfterDestroy(owner); h.backend.complete(1);
        h.worker.run(); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED, h.coordinator.availability());
        assertFalse(live.lease.isCurrent());
        assertEquals(List.of("failed:RETIREMENT_BLOCKED"), h.acquireAndFlush(new Object(), DIRECT).events);
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
        for (int i = 0; i < 100; i++) h.coordinator.retryRetirement();
        assertEquals(1, h.worker.tasks.size());
        h.worker.run(); h.backend.flush();
        assertEquals(1, h.brokers.size()); assertEquals(2, h.backend.calls.size());
        h.brokers.get(0).stopped = true;
        h.coordinator.retryRetirement(); h.worker.run(); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        assertEquals(1, h.brokers.size());
        assertTrue(h.worker.tasks.isEmpty());
        final var next = new Object(); h.ready(next, DIRECT);
        assertFalse(live.lease.isCurrent());
        h.coordinator.releaseAfterDestroy(next); h.stopAndClear(3);
    }

    @Test public void coalescedRetirementReceiptCannotResetFailedClearOrCreateReplacement() {
        final var h = new Harness(); final var owner = new Object(); final var old = h.ready(owner, DIRECT);
        h.brokers.get(0).stopped = false; h.backend.throwClear = true;
        h.coordinator.releaseAfterDestroy(owner); h.worker.run(); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.QUARANTINED, h.coordinator.availability());
        final var seen = new ArrayList<NativeFormProxyCoordinator.Availability>();
        final var observation = h.coordinator.observeAvailability(() -> seen.add(h.coordinator.availability()));
        for (int i = 0; i < 100; i++) h.coordinator.retryRetirement();
        assertEquals("Exactly one retained stop check", 1, h.worker.tasks.size());
        h.worker.run(); h.backend.flush();
        assertFalse(seen.isEmpty()); assertTrue(seen.stream().allMatch(value -> value==NativeFormProxyCoordinator.Availability.QUARANTINED));
        assertEquals(1, h.brokers.size()); assertFalse(old.lease.isCurrent());
        h.brokers.get(0).stopped = true;
        h.coordinator.retryRetirement(); h.worker.run(); h.backend.flush();
        assertEquals(NativeRouteRuntime.State.EMPTY, h.runtime.state());
        // True worker retirement and a late clear completion do not undo failed-clear quarantine.
        h.backend.complete(1); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.QUARANTINED, h.coordinator.availability());
        assertEquals(List.of("failed:CONFIG"), h.acquireAndFlush(new Object(), DIRECT).events);
        assertEquals(1, h.brokers.size()); assertTrue(h.worker.tasks.isEmpty());
        observation.close(); final int delivered = seen.size(); h.backend.flush(); assertEquals(delivered, seen.size());
    }

    @Test public void failedBrokerConstructionRetainsPendingOwnerUntilActualDestroyRelease() {
        final var h = new Harness(); h.failFactoryOnce = true;
        final var owner = new Object(); final var failed = h.acquire(owner, DIRECT); h.start();
        assertEquals(List.of("failed:BROKER_START"), failed.events);
        assertTrue(h.brokers.isEmpty()); assertTrue(h.backend.calls.isEmpty());
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        h.coordinator.releaseAfterDestroy(owner); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        assertEquals(List.of("failed:BROKER_START"), failed.events); // No callback/replay resurrection.
        final var replacement = new Object(); h.ready(replacement, DIRECT);
        assertEquals(1, h.brokers.size());
        h.coordinator.releaseAfterDestroy(replacement); h.stopAndClear(1);
    }

    @Test public void everyOldRendererMustDestroyEvenAfterRetiredBrokerActuallyStops() {
        final var h = new Harness(); final Object a = new Object(), b = new Object();
        final var first = h.acquire(a, TOR); final var second = h.acquire(b, TOR);
        h.start(); h.backend.complete(0); h.backend.flush();
        h.source.replaceTransport();
        assertFalse(first.lease.isCurrent()); assertFalse(second.lease.isCurrent());
        assertEquals(List.of("ready"), first.events); // Revocation precedes deferred delivery.
        h.backend.flush();
        assertEquals(List.of("ready", "invalidated:STALE"), first.events);
        h.worker.run(); h.backend.flush();
        h.coordinator.releaseAfterDestroy(a);
        assertEquals(1, h.backend.calls.size());
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        h.coordinator.releaseAfterDestroy(b);
        assertEquals(2, h.backend.calls.size());
        h.backend.complete(1); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        assertEquals(1, h.brokers.size());
    }

    @Test public void sameTransportReadyRefreshDoesNotRestartOrExtendAnAcquisition() {
        final var h = new Harness(); final var owner = new Object(); final var pending = h.acquire(owner, TOR);
        for (int i = 0; i < 100; i++) h.source.refresh();
        assertEquals(1, h.worker.tasks.size());
        h.start();
        for (int i = 0; i < 100; i++) h.source.refresh();
        h.backend.flush();
        assertEquals(1, h.backend.calls.size()); assertTrue(pending.events.isEmpty());
        h.backend.complete(0); h.backend.flush();
        for (int i = 0; i < 100; i++) h.source.refresh();
        h.backend.flush();
        assertTrue(pending.lease.isCurrent()); assertEquals(1, h.brokers.size());
        assertEquals(List.of("ready"), pending.events);
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
    }

    @Test public void destroyDuringApplyWaitsForProviderBeforeClearAndSuppressesLateGrants() {
        final var h = new Harness(); final var owner = new Object(); final var pending = h.acquire(owner, DIRECT);
        h.start(); h.coordinator.releaseAfterDestroy(owner);
        h.worker.run(); h.backend.flush();
        assertEquals(1, h.backend.calls.size()); assertTrue(pending.events.isEmpty());
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        h.backend.complete(0); h.backend.flush();
        assertEquals("clear", h.backend.calls.get(1).kind);
        h.backend.complete(1); h.backend.flush();
        final var replacement = new Object(); final var next = h.acquire(replacement, TOR); h.start();
        h.backend.complete(0); h.backend.complete(1); h.backend.flush();
        assertTrue(next.events.isEmpty());
        h.backend.complete(2); h.backend.flush();
        assertEquals(List.of("ready"), next.events); assertTrue(pending.events.isEmpty());
        h.coordinator.releaseAfterDestroy(replacement); h.stopAndClear(3);
    }

    @Test public void cancellationRetainsReservationButSuppressesQueuedSuccessAndOldLease() {
        final var h = new Harness(); final var owner = new Object(); final var old = h.acquire(owner, DIRECT);
        h.start(); h.backend.complete(0);
        h.coordinator.cancelPending(owner); h.backend.flush();
        assertTrue(old.events.isEmpty());
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
        final var fresh = h.acquireAndFlush(owner, DIRECT);
        assertEquals(List.of("ready"), fresh.events);
        h.coordinator.cancelPending(owner);
        assertFalse(fresh.lease.isCurrent());
        final var again = h.acquireAndFlush(owner, DIRECT);
        assertTrue(again.lease.isCurrent()); assertFalse(fresh.lease.isCurrent());
        assertEquals(1, h.brokers.size()); assertEquals(1, h.backend.calls.size());
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
    }

    @Test public void transportLostAfterApplyBeforeGrantCannotDeliverAnObsoleteCapability() {
        final var h = new Harness(); final var owner = new Object(); final var pending = h.acquire(owner, TOR);
        h.start(); h.backend.complete(0); // Success delivery is still queued.
        h.source.replaceTransport();
        h.backend.flush();
        assertNull(pending.lease);
        assertEquals(List.of("failed:STALE"), pending.events);
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
    }

    @Test public void destroyBeforeQueuedFactoryStartsNeverAppliesProxyOrRetainsAReplacementRequest() {
        final var h = new Harness(); final var owner = new Object(); final var pending = h.acquire(owner, DIRECT);
        h.coordinator.releaseAfterDestroy(owner);
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
        h.worker.run(); h.backend.flush();
        assertTrue(h.brokers.isEmpty()); assertTrue(h.backend.calls.isEmpty());
        assertTrue(pending.events.isEmpty());
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        assertTrue(h.worker.tasks.isEmpty());
    }

    @Test public void failedAndHungClearNeverAdmitDirectOrResetOnRetry() {
        for (boolean throwsClear : new boolean[]{false, true}) {
            final var h = new Harness(); final var owner = new Object(); h.ready(owner, TOR);
            h.backend.throwClear = throwsClear;
            h.coordinator.releaseAfterDestroy(owner); h.worker.run(); h.backend.flush();
            for (int i = 0; i < 10; i++) h.coordinator.retryRetirement();
            final var refused = h.acquireAndFlush(new Object(), DIRECT);
            assertEquals(List.of(throwsClear ? "failed:CONFIG" : "failed:BUSY"), refused.events);
            assertEquals(1, h.brokers.size()); assertEquals(2, h.backend.calls.size());
            assertTrue(h.worker.tasks.isEmpty());
            if (throwsClear) {
                h.backend.complete(1); h.backend.flush();
                assertEquals(NativeFormProxyCoordinator.Availability.QUARANTINED, h.coordinator.availability());
            } else {
                assertEquals(NativeFormProxyCoordinator.Availability.CLEARING, h.coordinator.availability());
                h.backend.complete(1); h.backend.flush();
                assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
            }
        }
    }

    @Test public void partialApplyFailureRetiresBrokerButKeepsOwnerUntilDestructionAndClear() {
        final var h = new Harness(); final var owner = new Object(); h.backend.throwApply = true;
        final var failed = h.acquire(owner, DIRECT); h.start();
        assertEquals(List.of("failed:CONFIG"), failed.events);
        h.worker.run(); h.backend.flush();
        assertEquals(1, h.backend.calls.size());
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
        h.coordinator.releaseAfterDestroy(owner);
        h.backend.complete(0); // The provider's late apply completion cannot undo its failure.
        h.backend.complete(1); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.IDLE, h.coordinator.availability());
        assertEquals(1, h.brokers.size());
    }

    @Test public void availabilityObservationIsReadOnlyClosableAndCannotAuthorizeReplacement() {
        final var h = new Harness(); final var seen = new ArrayList<NativeFormProxyCoordinator.Availability>();
        final var observation = h.coordinator.observeAvailability(() -> seen.add(h.coordinator.availability()));
        assertTrue(seen.isEmpty()); h.backend.flush();
        assertEquals(List.of(NativeFormProxyCoordinator.Availability.IDLE), seen);
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.backend.calls.isEmpty());
        final var owner = new Object(); h.ready(owner, DIRECT);
        h.coordinator.releaseAfterDestroy(owner); h.stopAndClear(1);
        final int delivered = seen.size(); observation.close();
        h.backend.flush();
        assertEquals(delivered, seen.size()); assertEquals(1, h.brokers.size());
        assertTrue(h.worker.tasks.isEmpty());
        final var canceled = h.coordinator.observeAvailability(() -> fail("Closed observation delivered"));
        canceled.close(); h.backend.flush();
    }

    @Test public void throwingCallbackCannotPreventOtherOwnersRevocation() {
        final var h = new Harness(); final Object a = new Object(), b = new Object();
        final var first = new Capture(); first.throwInvalidated = true;
        h.coordinator.acquire(a, TOR, first);
        final var second = h.acquire(b, TOR);
        h.start(); h.backend.complete(0); h.backend.flush();
        h.source.replaceTransport();
        assertFalse(first.lease.isCurrent()); assertFalse(second.lease.isCurrent());
        h.backend.flush();
        assertEquals(List.of("ready", "invalidated:STALE"), second.events);
        h.coordinator.releaseAfterDestroy(a); h.coordinator.releaseAfterDestroy(b); h.stopAndClear(1);
    }

    @Test public void explicitEndpointOverloadRejectsNullWithoutChangingLegacyNullContract() {
        final var h = new Harness(); final var events = new ArrayList<String>();
        final var callback = new NativeFormProxyCoordinator.Callback() {
            @Override public void acquired() { events.add("ready"); }
            @Override public void failed(NativeFormProxyCoordinator.Failure reason) { events.add(reason.name()); }
        };
        h.coordinator.acquire(new Object(), DIRECT, null, callback); h.backend.flush();
        assertEquals(List.of("CONFIG"), events); assertTrue(h.backend.calls.isEmpty());
        final var legacy = new Object();
        h.coordinator.acquire(legacy, (InetSocketAddress) null, callback);
        assertNull(h.backend.calls.get(0).endpoint);
        h.backend.complete(0); h.backend.flush();
        assertTrue(h.coordinator.isOwnerReady(legacy, (InetSocketAddress) null));
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        h.coordinator.releaseAfterDestroy(legacy); h.backend.complete(1); h.backend.flush();
        assertTrue(h.brokers.isEmpty());
    }

    @Test public void newFacadeStateMethodsRemainMainThreadOnly() {
        final var h = new Harness(); h.backend.main = false;
        assertThrows(IllegalStateException.class, () -> h.coordinator.acquire(new Object(), DIRECT, new Capture()));
        assertThrows(IllegalStateException.class, () -> h.coordinator.readyIdentity(DIRECT.policy()));
        assertThrows(IllegalStateException.class, () -> h.coordinator.isRouteReady(new Object(), null));
        assertThrows(IllegalStateException.class, h.coordinator::availability);
        assertThrows(IllegalStateException.class, h.coordinator::retryRetirement);
        assertThrows(IllegalStateException.class, () -> h.coordinator.observeAvailability(() -> { }));
        assertTrue(h.worker.tasks.isEmpty());
    }

    @Test public void preparationRefusesUnsupportedProxyBeforeWorkerReservation() {
        final var h = new Harness(); h.backend.supported = false;
        assertEquals(NativeFormProxyCoordinator.Failure.UNSUPPORTED, h.coordinator.preparationFailure());
        assertNull(h.coordinator.reservePreparation(new Object()));
        assertTrue(h.backend.calls.isEmpty()); assertTrue(h.worker.tasks.isEmpty());
        h.backend.supported = true; assertNull(h.coordinator.preparationFailure());
        assertNotNull(h.coordinator.reservePreparation(new Object()));
    }

    @Test public void i2pConversionIsAtomicAndNeverCreatesParentBrokerOrGrantsFromPort() {
        final var h = new Harness(); final var epoch = new Object();
        final var reservation = h.coordinator.reservePreparation(epoch);
        final var identity = NativeRouteIdentity.i2p(epoch, 1, BROKER);
        assertNotEquals(identity, NativeRouteIdentity.i2p(new Object(), 1, BROKER));
        final var retired = new java.util.concurrent.atomic.AtomicBoolean();
        final var cohort = h.coordinator.convertPreparation(epoch, reservation, identity, () -> true, retired::get);
        assertNotNull(cohort); h.backend.flush();
        assertTrue(h.worker.tasks.isEmpty()); assertTrue(h.brokers.isEmpty()); assertTrue(h.backend.calls.isEmpty());
        assertNull(h.coordinator.releasePreparation(epoch, reservation));
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
        assertEquals(List.of("failed:STALE"), h.acquireAndFlush(new Object(), identity).events);
        assertTrue(cohort.isCurrent());
        final var renderer = new Object(); final var capture = new Capture();
        h.coordinator.acquirePrivate(renderer, cohort, capture);
        assertEquals(1, h.backend.calls.size()); assertEquals(BROKER, h.backend.calls.get(0).endpoint);
        assertNull(capture.lease); h.backend.complete(0); h.backend.flush();
        assertTrue(h.coordinator.isRouteReady(renderer, capture.lease));
        h.coordinator.retirePrivate(cohort); assertFalse(capture.lease.isCurrent());
        retired.set(true); h.worker.run(); h.backend.flush();
        assertNull(h.coordinator.releasePrivate(epoch, cohort)); // Renderer still physically owns proxy.
        h.coordinator.releaseAfterDestroy(renderer); h.backend.complete(1); h.backend.flush();
        final var proof = h.coordinator.releasePrivate(epoch, cohort);
        assertNotNull(proof); assertTrue(proof.matches(reservation));
        assertNull(h.coordinator.releasePrivate(epoch, cohort));
        assertTrue(h.brokers.isEmpty());
    }

    @Test public void nymNeedsOriginalPreparationAndRetirementAndNeverReusesADestroyedRenderer() {
        final var h = new Harness();
        final var owner = new Object();
        final var reservation = h.coordinator.reservePreparation(owner);
        final var identity = NativeRouteIdentity.nym(owner, 1, BROKER);
        final var retired = new java.util.concurrent.atomic.AtomicBoolean();
        assertNull(h.coordinator.convertPreparation(new Object(), reservation, identity, () -> true, retired::get));
        assertNull(h.coordinator.convertPreparation(owner, reservation, identity, () -> false, retired::get));
        final var cohort = h.coordinator.convertPreparation(owner, reservation, identity, () -> true, retired::get);
        assertNotNull(cohort);

        final var renderer = new Object();
        final var original = new Capture();
        final var other = new Capture();
        h.coordinator.acquirePrivate(renderer, cohort, original);
        h.coordinator.acquirePrivate(new Object(), cohort, other);
        h.backend.complete(0); h.backend.flush();
        assertEquals(List.of("failed:BUSY"), other.events);
        assertTrue(h.coordinator.isRouteReady(renderer, original.lease));
        assertEquals(identity, original.lease.identity());
        assertTrue("Worker's broker is adopted, not created through the Direct or Tor factory", h.brokers.isEmpty());

        h.coordinator.releaseAfterDestroy(renderer);
        assertFalse(original.lease.isCurrent());
        final var replacement = new Capture();
        h.coordinator.acquirePrivate(new Object(), cohort, replacement);
        h.worker.run(); h.backend.flush();
        assertEquals(List.of("failed:STALE"), replacement.events);
        assertNull(h.coordinator.releasePrivate(owner, cohort));
        h.backend.complete(1); h.backend.flush();
        assertNull(h.coordinator.reservePreparation(new Object()));
        retired.set(true);
        h.coordinator.checkPrivateRetirement(cohort); h.worker.run(); h.backend.flush();
        final var proof = h.coordinator.releasePrivate(owner, cohort);
        assertNotNull(proof);
        assertTrue(proof.matches(reservation));
        assertNotNull(h.coordinator.reservePreparation(new Object()));
    }

    @Test public void i2pRecreationRetainsCohortButRevokesDestroyedRendererAndNeverReapplies() {
        final var h = new Harness(); final var epoch = new Object();
        final var reservation = h.coordinator.reservePreparation(epoch);
        final var retired = new java.util.concurrent.atomic.AtomicBoolean();
        final var cohort = h.coordinator.convertPreparation(epoch, reservation,
                NativeRouteIdentity.i2p(epoch, 1, BROKER), () -> true, retired::get);
        final var first = new Object(); final var a = new Capture();
        h.coordinator.acquirePrivate(first, cohort, a); h.backend.complete(0); h.backend.flush();
        h.coordinator.releaseAfterDestroy(first);
        assertFalse(a.lease.isCurrent()); assertTrue(cohort.isCurrent());
        assertEquals(1, h.backend.calls.size()); assertTrue(h.worker.tasks.isEmpty());
        final var second = new Object(); final var b = new Capture();
        h.coordinator.acquirePrivate(second, cohort, b); h.backend.flush();
        assertTrue(h.coordinator.isRouteReady(second, b.lease)); assertNotSame(a.lease, b.lease);
        assertEquals(1, h.backend.calls.size());
        h.coordinator.retirePrivate(cohort); h.coordinator.releaseAfterDestroy(second);
        h.backend.complete(1); h.worker.run(); h.backend.flush();
        assertNull(h.coordinator.releasePrivate(epoch, cohort)); // Port closure / cleared proxy is not worker death.
        assertEquals(NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED, h.coordinator.availability());
        retired.set(true); h.coordinator.checkPrivateRetirement(cohort); h.worker.run(); h.backend.flush();
        assertTrue(h.coordinator.releasePrivate(epoch, cohort).matches(reservation));
    }

    @Test public void nymAndI2pCannotInheritTheSameEndpointBeforeOriginalRetirement() {
        for (final boolean nymFirst : new boolean[]{true, false}) {
            final var h = new Harness();
            final var owner = new Object();
            final var successor = new Object();
            final var first = nymFirst ? NativeRouteIdentity.nym(owner, 1, BROKER)
                    : NativeRouteIdentity.i2p(owner, 1, BROKER);
            final var second = nymFirst ? NativeRouteIdentity.i2p(successor, 1, BROKER)
                    : NativeRouteIdentity.nym(successor, 1, BROKER);
            final var retired = new java.util.concurrent.atomic.AtomicBoolean();
            final var reservation = h.coordinator.reservePreparation(owner);
            assertNull(h.coordinator.reservePreparation(successor));
            assertNull(h.coordinator.convertPreparation(successor, reservation, second, () -> true, () -> false));
            final var cohort = h.coordinator.convertPreparation(owner, reservation, first, () -> true, retired::get);
            assertNotNull(cohort);

            final var renderer = new Object();
            final var capture = new Capture();
            h.coordinator.acquirePrivate(renderer, cohort, capture);
            h.backend.complete(0);
            h.backend.flush();
            assertTrue(h.coordinator.isRouteReady(renderer, capture.lease));
            assertEquals(first, capture.lease.identity());
            assertNull(h.coordinator.reservePreparation(successor));
            assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
            assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), TOR).events);
            assertEquals(1, h.backend.calls.size());

            h.coordinator.retirePrivate(cohort);
            assertFalse(capture.lease.isCurrent());
            assertNull(h.coordinator.reservePreparation(successor));
            h.coordinator.releaseAfterDestroy(renderer);
            assertNull(h.coordinator.reservePreparation(successor));
            h.backend.complete(1);
            h.worker.run();
            h.backend.flush();
            assertNull(h.coordinator.releasePrivate(owner, cohort));
            assertNull(h.coordinator.reservePreparation(successor));
            retired.set(true);
            h.coordinator.checkPrivateRetirement(cohort);
            h.worker.run();
            h.backend.flush();
            assertTrue(h.coordinator.releasePrivate(owner, cohort).matches(reservation));

            final var newReservation = h.coordinator.reservePreparation(successor);
            final var newCohort = h.coordinator.convertPreparation(successor, newReservation, second, () -> true, () -> false);
            assertNotNull(newCohort);
            final var newRenderer = new Object();
            final var newCapture = new Capture();
            h.coordinator.acquirePrivate(newRenderer, newCohort, newCapture);
            final var stale = new Capture();
            h.coordinator.acquirePrivate(renderer, cohort, stale);
            h.backend.complete(2);
            h.backend.flush();
            assertEquals(List.of("failed:STALE"), stale.events);
            assertTrue(h.coordinator.isRouteReady(newRenderer, newCapture.lease));
            assertEquals(second, newCapture.lease.identity());
            assertEquals(capture.lease.endpoint(), newCapture.lease.endpoint());
            assertFalse(capture.lease.isCurrent());
            assertTrue(h.brokers.isEmpty());
        }
    }

    @Test public void i2pRetirementOrdersRequireEveryOriginalBarrierBeforeOneUseRelease() {
        for (final boolean retiredBeforeProbe : new boolean[]{false, true}) {
            // A provider cannot complete clear before the last renderer releases it.
            for (final int order : new int[]{0, 1, 2}) {
                final boolean destroyBeforeProbe = order != 0, clearBeforeProbe = order == 2;
                final String label = "retiredBeforeProbe=" + retiredBeforeProbe + ",order=" + order;
                final var h = new Harness(); final var epoch = new Object();
                final var reservation = h.coordinator.reservePreparation(epoch);
                final var retired = new java.util.concurrent.atomic.AtomicBoolean();
                final var cohort = h.coordinator.convertPreparation(epoch, reservation,
                        NativeRouteIdentity.i2p(epoch, 1, BROKER), () -> true, retired::get);
                final var renderer = new Object(); final var capture = new Capture();
                h.coordinator.acquirePrivate(renderer, cohort, capture);
                h.backend.complete(0); h.backend.flush();
                assertTrue(label, h.coordinator.isRouteReady(renderer, capture.lease));
                h.coordinator.retirePrivate(cohort);
                assertFalse(label, capture.lease.isCurrent());
                if (destroyBeforeProbe) h.coordinator.releaseAfterDestroy(renderer);
                if (clearBeforeProbe) { h.backend.complete(1); h.backend.flush(); }
                assertNull(label, h.coordinator.releasePrivate(epoch, cohort));
                assertTrue(label, reservation.isCurrent());
                assertNull(label, h.coordinator.releasePreparation(epoch, reservation));
                assertEquals(label, List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);

                if (retiredBeforeProbe) retired.set(true);
                h.worker.run(); h.backend.flush();
                if (!destroyBeforeProbe) {
                    assertNull(label, h.coordinator.releasePrivate(epoch, cohort));
                    h.coordinator.releaseAfterDestroy(renderer);
                }
                if (!retiredBeforeProbe) {
                    assertNull(label, h.coordinator.releasePrivate(epoch, cohort));
                    retired.set(true);
                    h.coordinator.checkPrivateRetirement(cohort); // Rechecks only the retained private object.
                    h.worker.run(); h.backend.flush();
                }
                if (!clearBeforeProbe) {
                    assertNull(label, h.coordinator.releasePrivate(epoch, cohort));
                    h.backend.complete(1); h.backend.flush();
                }
                final var proof = h.coordinator.releasePrivate(epoch, cohort);
                assertNotNull(label, proof); assertTrue(label, proof.matches(reservation));
                assertFalse(label, reservation.isCurrent());
                assertNull(label, h.coordinator.releasePrivate(epoch, cohort));
                assertNull(label, h.coordinator.preparationFailure());
                assertEquals(label, List.of("apply", "clear"), h.backend.calls.stream().map(call -> call.kind).toList());
                assertEquals(label, 1, capture.events.stream().filter("ready"::equals).count());
                assertTrue(label, h.worker.tasks.isEmpty()); assertTrue(label, h.brokers.isEmpty());
            }
        }
    }

    @Test public void i2pConversionRefusesForeignReservationStaleGenerationAndUnsupportedProviderBeforeEffects() {
        final var h = new Harness(); final var epoch = new Object();
        final var reservation = h.coordinator.reservePreparation(epoch);
        final var identity = NativeRouteIdentity.i2p(epoch, 1, BROKER);
        assertNull(h.coordinator.convertPreparation(new Object(), reservation, identity, () -> true, () -> false));
        assertNull(h.coordinator.convertPreparation(epoch, reservation,
                NativeRouteIdentity.i2p(new Object(), 1, BROKER), () -> true, () -> false));
        assertNull(h.coordinator.convertPreparation(epoch, reservation, identity, () -> false, () -> false));
        h.backend.supported = false;
        assertNull(h.coordinator.convertPreparation(epoch, reservation, identity, () -> true, () -> false));
        assertTrue(h.backend.calls.isEmpty()); assertTrue(h.worker.tasks.isEmpty());
        assertTrue(h.coordinator.releasePreparation(epoch, reservation).matches(reservation));
    }

    @Test public void i2pFailedClearRetainsPreparationAndCannotPublishRetirementProof() {
        final var h = new Harness(); final var epoch = new Object();
        final var reservation = h.coordinator.reservePreparation(epoch);
        final var cohort = h.coordinator.convertPreparation(epoch, reservation,
                NativeRouteIdentity.i2p(epoch, 1, BROKER), () -> true, () -> false);
        final var renderer = new Object(); final var capture = new Capture();
        h.coordinator.acquirePrivate(renderer, cohort, capture); h.backend.complete(0); h.backend.flush();
        h.backend.throwClear = true;
        h.coordinator.retirePrivate(cohort); h.coordinator.releaseAfterDestroy(renderer); h.worker.run(); h.backend.flush();
        assertEquals(NativeFormProxyCoordinator.Availability.QUARANTINED, h.coordinator.availability());
        assertNull(h.coordinator.releasePrivate(epoch, cohort));
        assertNull(h.coordinator.releasePreparation(epoch, reservation));
        assertEquals(List.of("failed:BUSY"), h.acquireAndFlush(new Object(), DIRECT).events);
    }

    private static final class Capture implements NativeFormProxyCoordinator.RouteCallback {
        final List<String> events = new ArrayList<>();
        NativeFormProxyCoordinator.RouteLease lease;
        boolean throwInvalidated;
        @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) { this.lease = lease; events.add("ready"); }
        @Override public void failed(NativeFormProxyCoordinator.Failure reason) { events.add("failed:" + reason); }
        @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) {
            if (throwInvalidated) throw new IllegalStateException("Synthetic callback failure");
            events.add("invalidated:" + reason);
        }
    }

    private static final class Call {
        final String kind;
        final InetSocketAddress endpoint;
        final Runnable completion;
        Call(String kind, InetSocketAddress endpoint, Runnable completion) {
            this.kind = kind; this.endpoint = endpoint; this.completion = completion;
        }
    }

    private static final class Backend implements NativeFormProxyCoordinator.Backend, NativeRouteRuntime.Main {
        final ArrayDeque<Runnable> queue = new ArrayDeque<>();
        final List<Call> calls = new ArrayList<>();
        boolean supported = true, main = true, throwApply, throwClear;
        @Override public void assertMainThread() { if (!main) throw new IllegalStateException("Not main"); }
        @Override public boolean isSupported() { return supported; }
        @Override public void post(Runnable action) { queue.add(action); }
        @Override public void apply(InetSocketAddress endpoint, Runnable completion) {
            calls.add(new Call("apply", endpoint, completion));
            if (throwApply) throw new IllegalStateException("Synthetic apply failure");
        }
        @Override public void clear(Runnable completion) {
            calls.add(new Call("clear", null, completion));
            if (throwClear) throw new IllegalStateException("Synthetic clear failure");
        }
        void complete(int index) { calls.get(index).completion.run(); }
        void flush() {
            int remaining = 200;
            while (!queue.isEmpty()) {
                if (--remaining == 0) throw new AssertionError("Unbounded notification loop");
                queue.remove().run();
            }
        }
    }

    private static final class Worker implements Executor {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        @Override public void execute(Runnable action) { tasks.add(action); }
        void run() { tasks.remove().run(); }
    }

    private static final class Source implements NativeFormProxyCoordinator.RouteSource {
        long transport;
        Runnable observer;
        @Override public NativeRouteIdentity readyIdentity() { return TOR; }
        @Override public BooleanSupplier currentFor(NativeRouteIdentity expected) throws IOException {
            if (!TOR.equals(expected)) throw new IOException("Changed generation");
            final long captured = transport;
            return () -> transport == captured;
        }
        @Override public NativeFormProxyCoordinator.Observation observe(Runnable changed) {
            observer = changed;
            return () -> { if (observer == changed) observer = null; };
        }
        void refresh() { if (observer != null) observer.run(); }
        void replaceTransport() { transport++; refresh(); }
    }

    private static final class Broker implements NativeRouteRuntime.Broker {
        final Runnable terminal;
        boolean closed, stopped = true;
        Broker(Runnable terminal) { this.terminal = terminal; }
        @Override public InetSocketAddress endpoint() { return BROKER; }
        @Override public void close() { if (!closed) { closed = true; terminal.run(); } }
        @Override public boolean awaitStopped(long ms) { assertTrue(closed); return stopped; }
    }

    private static final class Harness {
        final Backend backend = new Backend();
        final Worker worker = new Worker();
        final Source source = new Source();
        final List<Broker> brokers = new ArrayList<>();
        boolean failFactoryOnce;
        final NativeRouteRuntime runtime = new NativeRouteRuntime(backend, worker, (identity, current, closed) -> {
            if (failFactoryOnce) { failFactoryOnce = false; throw new IOException("One-time construction refusal"); }
            final var broker = new Broker(closed); brokers.add(broker); return broker;
        }, 20);
        final NativeFormProxyCoordinator coordinator = new NativeFormProxyCoordinator(backend, source, runtime);
        Capture acquire(Object owner, NativeRouteIdentity identity) {
            final var capture = new Capture(); coordinator.acquire(owner, identity, capture); return capture;
        }
        Capture acquireAndFlush(Object owner, NativeRouteIdentity identity) { final var capture = acquire(owner, identity); backend.flush(); return capture; }
        void start() { worker.run(); backend.flush(); }
        Capture ready(Object owner, NativeRouteIdentity identity) {
            final var capture = acquire(owner, identity); start(); backend.complete(backend.calls.size() - 1); backend.flush(); return capture;
        }
        void stopAndClear(int clearIndex) { worker.run(); backend.flush(); backend.complete(clearIndex); backend.flush(); }
    }
}
