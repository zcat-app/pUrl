package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.ui.web.RedirectHandoffRegistry.Outcome.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class RedirectHandoffRegistryTest {
    private static final String TARGET = "https://example.test/final";

    @Test public void nymInitialPermissionRequiresItsOwnMarkedNonredirectMainFrameGet() {
        final var registry = new RedirectHandoffRegistry<String>(ignored -> { });
        final var link = crypto.crab.app.purl.utils.NymDestinationPolicy.credentialLink(
                "https://synthetic:fixture@example.org/path?q=a%40b#fragment");
        assertNotNull(link);
        final var ticket = registry.authorizeNymInitial(link, 0);
        final var marker = Map.of(RedirectHandoffRegistry.HEADER, ticket.nonce);
        assertEquals(REJECT, registry.claim(Map.of(), link.original(), true, "GET", 1, true).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), link.clean(), true, "GET", 1, true).outcome);
        assertEquals(REJECT, registry.claim(marker, link.original(), false, "GET", 1, true).outcome);
        assertEquals(REJECT, registry.claim(marker, link.original(), true, "POST", 1, true).outcome);
        assertEquals(REJECT, registry.claim(marker, link.original(), true, "GET", 1, false).outcome);
        assertEquals(REJECT, registry.claim(marker, "https://other@example.org/path?q=a%40b", true, "GET", 1, true).outcome);
        final var initial = registry.claim(marker, link.clean(), true, "GET", 2, true);
        assertEquals(FETCH, initial.outcome);
        assertSame(link, initial.initialLink);
        assertTrue(registry.isCurrent(initial));
        assertEquals(REJECT, registry.claim(marker, link.original(), true, "GET", 3, true).outcome);
        assertNull(registry.claim(Map.of(), "https://example.org/ordinary", true, "GET", 3, true).initialLink);
        registry.invalidate();
        assertFalse(registry.isCurrent(initial));
    }

    @Test public void retainedResponseHasExactlyOneClaimAndMarkerNeverAuthorizesFetch() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var ticket = registry.retain(TARGET, "body", 0);
        assertTrue(registry.isActive(ticket, 1));
        assertEquals(ticket.expiresAtMillis, registry.nextExpiryMillis());
        final var result = claim(registry, ticket, TARGET, true, "GET", 1);
        assertEquals(RETAINED, result.outcome);
        assertEquals("body", result.payload);
        assertFalse(registry.isActive(ticket, 2));
        assertEquals(Long.MAX_VALUE, registry.nextExpiryMillis());
        assertEquals(REJECT, claim(registry, ticket, TARGET, true, "GET", 2).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), TARGET, true, "GET", 2).outcome);
        registry.invalidate();
        assertTrue(disposed.isEmpty()); // Claimed payload now belongs to its caller.
    }

    @Test public void mismatchDoesNotConsumeValidPayloadOrAnyReplacement() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var first = registry.retain(TARGET, "old", 0);
        registry.invalidate();
        final var replacement = registry.retain(TARGET, "new", 1);
        assertEquals(REJECT, claim(registry, first, TARGET, true, "GET", 2).outcome);
        assertEquals(REJECT, claim(registry, replacement, TARGET + "x", true, "GET", 2).outcome);
        assertEquals(REJECT, claim(registry, replacement, TARGET, false, "GET", 2).outcome);
        assertEquals(REJECT, claim(registry, replacement, TARGET, true, "POST", 2).outcome);
        assertEquals("new", claim(registry, replacement, TARGET, true, "GET", 3).payload);
        assertEquals(java.util.List.of("old"), disposed);
    }

    @Test public void expiryClosesOnlyExpiredResponseAndRetainsTargetTombstone() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var first = registry.retain(TARGET, "old", 0);
        final var newer = registry.retain(TARGET, "new", 100);
        registry.expire(first.expiresAtMillis);
        assertEquals(java.util.List.of("old"), disposed);
        assertEquals(REJECT, claim(registry, first, TARGET, true, "GET", first.expiresAtMillis).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), TARGET, true, "GET", first.expiresAtMillis).outcome);
        assertEquals("new", claim(registry, newer, TARGET, true, "GET", first.expiresAtMillis).payload);
        registry.close();
        assertEquals(java.util.List.of("old"), disposed);
    }

    @Test public void exactDeadlineClaimRejectsWithoutSeparateExpiryCallback() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var ticket = registry.retain(TARGET, "body", 0);
        assertEquals(REJECT, claim(registry, ticket, TARGET, true, "GET", ticket.expiresAtMillis).outcome);
        assertEquals(java.util.List.of("body"), disposed);
    }

    @Test public void explicitFetchIsOneUseAndSeparateFromRetainedResponse() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var held = registry.retain(TARGET, "body", 0);
        final var fetch = registry.authorizeFetch(TARGET, 1);
        assertEquals(FETCH, claim(registry, fetch, TARGET, true, "GET", 2).outcome);
        assertEquals(REJECT, claim(registry, fetch, TARGET, true, "GET", 2).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), TARGET, true, "GET", 2).outcome);
        assertEquals("body", claim(registry, held, TARGET, true, "GET", 3).payload);
        assertTrue(disposed.isEmpty());
    }

    @Test public void cancellationAndLifecyclePreserveReservationsAndNeverReplay() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        final var first = registry.retain(TARGET, "one", 0);
        registry.cancel(first);
        assertFalse(registry.isActive(first, 0));
        registry.cancel(first);
        registry.retain(TARGET, "two", 1);
        final var fetch = registry.authorizeFetch(TARGET, 1);
        registry.pause();
        assertNull(registry.retain(TARGET, "paused", 2));
        assertEquals(REJECT, registry.claim(Map.of(), "https://unreserved.test/", true, "GET", 2).outcome);
        registry.resume();
        assertEquals(REJECT, claim(registry, fetch, TARGET, true, "GET", 3).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), TARGET, true, "GET", 3).outcome);
        assertTrue(registry.requiresFetchToken(TARGET + "#fragment"));
        assertFalse(registry.requiresFetchToken("https://unreserved.test/"));
        assertEquals(NORMAL, registry.claim(Map.of(), "https://unreserved.test/", true, "GET", 3).outcome);
        registry.close();
        registry.resume();
        assertNull(registry.authorizeFetch(TARGET, 4));
        assertEquals(java.util.List.of("one", "two", "paused"), disposed);
    }

    @Test public void fetchClaimCannotEnterReplacementWorkAfterItsTicketWasConsumed() throws Exception {
        for (final boolean pause : new boolean[]{false, true}) {
            final var registry = new RedirectHandoffRegistry<String>(ignored -> { });
            final var scope = new ViewerRequestScope(Runnable::run);
            final var ticket = registry.authorizeFetch(TARGET, 0);
            final var claimed = new CountDownLatch(1);
            final var allowAdmission = new CountDownLatch(1);
            final var finished = new CountDownLatch(1);
            final var failure = new AtomicReference<Throwable>();
            final var captured = new AtomicReference<RedirectHandoffRegistry.Decision<String>>();
            final var callback = new Thread(() -> {
                try {
                    final var decision = claim(registry, ticket, TARGET, true, "GET", 1);
                    assertEquals(FETCH, decision.outcome);
                    assertTrue(registry.isCurrent(decision));
                    captured.set(decision);
                    claimed.countDown();
                    assertTrue(allowAdmission.await(5, TimeUnit.SECONDS));
                    final var work = scope.beginRequest();
                    assertNotNull(work);
                    // The old callback can acquire a fresh P016 handle after replacement.
                    assertTrue(work.isCurrent());
                    // Its consumed FETCH decision must still reject that fresh admission.
                    assertFalse(registry.isCurrent(decision));
                    work.finish();
                } catch (Throwable error) { failure.set(error); }
                finally { finished.countDown(); }
            });
            callback.start();
            try {
                assertTrue(claimed.await(5, TimeUnit.SECONDS));
                if (pause) {
                    registry.pause();
                    assertFalse(registry.isCurrent(captured.get()));
                    scope.pause();
                    scope.resume();
                    registry.resume();
                } else {
                    registry.invalidate();
                    assertFalse(registry.isCurrent(captured.get()));
                    scope.replaceWork();
                }
            } finally { allowAdmission.countDown(); }
            assertTrue(finished.await(5, TimeUnit.SECONDS));
            callback.join();
            if (failure.get() != null) throw new AssertionError(failure.get());
            assertEquals(0, scope.activeCount());
            scope.close();
        }
    }

    @Test public void markerHeaderIsCaseInsensitiveButAmbiguousOrUnknownIsRejected() {
        final var registry = new RedirectHandoffRegistry<String>(ignored -> { });
        final var ticket = registry.retain(TARGET, "body", 0);
        final var headers = new HashMap<String, String>();
        headers.put(RedirectHandoffRegistry.HEADER, ticket.nonce);
        headers.put(RedirectHandoffRegistry.HEADER.toLowerCase(java.util.Locale.ROOT), ticket.nonce);
        assertEquals(REJECT, registry.claim(headers, TARGET, true, "GET", 1).outcome);
        assertEquals(REJECT, registry.claim(Map.of(RedirectHandoffRegistry.HEADER, "unknown"),
                "https://unreserved.test/", true, "GET", 1).outcome);
        assertEquals(RETAINED, registry.claim(Map.of(RedirectHandoffRegistry.HEADER.toLowerCase(java.util.Locale.ROOT), ticket.nonce),
                TARGET, true, "GET", 2).outcome);
    }

    @Test public void canonicalMatchingPreservesQueryAndIgnoresFragmentAndDefaultPort() {
        final var registry = new RedirectHandoffRegistry<String>(ignored -> { });
        final var ticket = registry.retain("https://EXAMPLE.test:443/final?a=1#old", "body", 0);
        assertEquals(REJECT, claim(registry, ticket, TARGET + "?a=2", true, "GET", 1).outcome);
        assertEquals(RETAINED, claim(registry, ticket, TARGET + "?a=1#new", true, "GET", 1).outcome);
        assertEquals(REJECT, registry.claim(Map.of(), TARGET + "?a=1", false, "GET", 2).outcome);
        assertEquals(NORMAL, registry.claim(Map.of(), TARGET + "?a=2", true, "GET", 2).outcome);
    }

    @Test public void lifetimeCapNeverEvictsOldReservedTargetsAndAllowsExplicitReload() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        for (int i = 0; i < RedirectHandoffRegistry.MAX_RESERVED_TARGETS; i++) {
            final String address = TARGET + "?n=" + i;
            final var ticket = registry.authorizeFetch(address, i);
            assertNotNull(ticket);
            assertEquals(FETCH, claim(registry, ticket, address, true, "GET", i).outcome);
        }
        registry.invalidate();
        assertNull(registry.retain(TARGET + "?overflow", "rejected", 300));
        assertNull(registry.authorizeFetch(TARGET + "?overflow", 300));
        assertEquals(REJECT, registry.claim(Map.of(), TARGET + "?n=0", true, "GET", 300).outcome);
        final var reload = registry.authorizeFetch(TARGET + "?n=0", 300);
        assertNotNull(reload);
        assertEquals(FETCH, claim(registry, reload, TARGET + "?n=0", true, "GET", 301).outcome);
        assertEquals(java.util.List.of("rejected"), disposed);
    }

    @Test public void activeTicketCapRejectsWithoutEvictionAndRecoversAfterExpiry() {
        final var disposed = new ArrayList<String>();
        final var registry = new RedirectHandoffRegistry<String>(disposed::add);
        for (int i = 0; i < RedirectHandoffRegistry.MAX_ACTIVE_TICKETS; i++)
            assertNotNull(registry.retain(TARGET, "body" + i, 0));
        assertNull(registry.retain(TARGET, "overflow", 0));
        assertEquals(java.util.List.of("overflow"), disposed);
        registry.expire(RedirectHandoffRegistry.TTL_MILLIS);
        assertEquals(RedirectHandoffRegistry.MAX_ACTIVE_TICKETS + 1, disposed.size());
        assertNotNull(registry.authorizeFetch(TARGET, RedirectHandoffRegistry.TTL_MILLIS));
    }

    @Test public void disposalDoesNotHoldRegistryLockOrStrandLaterPayloads() throws Exception {
        final var reference = new AtomicReference<RedirectHandoffRegistry<String>>();
        final var entered = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var completed = new CountDownLatch(1);
        final var disposed = new ArrayList<String>();
        final var first = new AtomicBoolean(true);
        final var registry = new RedirectHandoffRegistry<String>(payload -> {
            disposed.add(payload);
            if (first.getAndSet(false)) {
                entered.countDown();
                try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
                catch (InterruptedException error) { throw new AssertionError(error); }
                throw new IllegalStateException("Synthetic disposal failure");
            }
        });
        reference.set(registry);
        registry.retain(TARGET, "one", 0);
        registry.retain(TARGET, "two", 0);
        final var invalidator = new Thread(() -> { registry.invalidate(); completed.countDown(); });
        invalidator.start();
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            final var claimantDone = new CountDownLatch(1);
            final var claimant = new Thread(() -> {
                assertEquals(NORMAL, reference.get().claim(Map.of(), "https://other.test/", true, "GET", 1).outcome);
                claimantDone.countDown();
            });
            claimant.start();
            assertTrue("Disposal held the registry lock", claimantDone.await(2, TimeUnit.SECONDS));
            claimant.join();
        } finally { release.countDown(); }
        assertTrue(completed.await(5, TimeUnit.SECONDS));
        invalidator.join();
        assertEquals(2, disposed.size());
    }

    private static <T> RedirectHandoffRegistry.Decision<T> claim(final RedirectHandoffRegistry<T> registry,
            final RedirectHandoffRegistry.Ticket ticket, final String address,
            final boolean mainFrame, final String method, final long nowMillis) {
        return registry.claim(Map.of(RedirectHandoffRegistry.HEADER, ticket.nonce),
                address, mainFrame, method, nowMillis);
    }
}
