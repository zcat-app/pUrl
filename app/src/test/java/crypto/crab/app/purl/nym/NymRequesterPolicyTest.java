package crypto.crab.app.purl.nym;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.Test;

import static crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver.CLOUDFLARE_STANDARD;
import static crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver.QUAD9_SECURE;
import static crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver.REQUESTER;
import static org.junit.Assert.*;

public class NymRequesterPolicyTest {
    private static final long VALID_FROM = 1_000;
    private static final long EXPIRES_AT = 2_000;
    private static final long PARENT_DEADLINE = 9_000;

    @Test public void defaultPresetHasExactQuad9EndpointAndDoesNotGrantStart() {
        assertSame(QUAD9_SECURE, NymRequesterPolicy.DEFAULT_RESOLVER);
        assertEquals("https://dns.quad9.net/dns-query", QUAD9_SECURE.endpoint.toString());
        final byte[] bootstrap = QUAD9_SECURE.bootstrap();
        assertArrayEquals(new byte[]{9, 9, 9, 9}, bootstrap);
        bootstrap[0] = 127;
        assertArrayEquals(new byte[]{9, 9, 9, 9}, QUAD9_SECURE.bootstrap());
        final var presetsOnly = new NymRequesterPolicy(List.of());
        assertNull(presetsOnly.select(QUAD9_SECURE));
        assertNull(NymRequesterPolicy.PRODUCTION.forStart("unqualified", () -> 0, PARENT_DEADLINE));
    }

    @Test public void settingAndWorkerLookupMustMatchTheExactQualifiedProfile() {
        final var quad = profile("quad-receipt", QUAD9_SECURE);
        final var cloud = profile("cloud-receipt", CLOUDFLARE_STANDARD);
        final var source = new ArrayList<>(List.of(quad));
        final var queue = new NymRequesterPolicy(source, () -> VALID_FROM);
        source.add(cloud);
        assertSame(quad, queue.select(QUAD9_SECURE));
        assertSame(quad, queue.forStart(quad.evidenceId(), () -> 0, PARENT_DEADLINE).profile());
        assertNull(queue.select(CLOUDFLARE_STANDARD));
        assertNull(queue.select(REQUESTER));
        assertNull(queue.forStart(cloud.evidenceId(), () -> 0, PARENT_DEADLINE));
        assertNull(queue.forStart(quad.requester(), () -> 0, PARENT_DEADLINE));
        assertNull(queue.forStart(null, () -> 0, PARENT_DEADLINE));
        assertNull(queue.authorize(profile(quad.evidenceId(), QUAD9_SECURE), () -> 0));
        final var twoProfiles = new NymRequesterPolicy(source, () -> VALID_FROM);
        assertSame(quad, twoProfiles.forStart(quad.evidenceId(), () -> 0, PARENT_DEADLINE).profile());
        assertSame(cloud, twoProfiles.select(CLOUDFLARE_STANDARD));
        assertSame(cloud, twoProfiles.forStart(cloud.evidenceId(), () -> 0, PARENT_DEADLINE).profile());
    }

    @Test public void rejectsDuplicateRequesterForAResolverOrDuplicateEvidenceId() {
        final var quad = profile("evidence", QUAD9_SECURE);
        final var duplicateRequester = profile("other", QUAD9_SECURE);
        final var duplicateId = profile("evidence", CLOUDFLARE_STANDARD);
        assertThrows(IllegalArgumentException.class, () -> new NymRequesterPolicy(List.of(quad, duplicateRequester)));
        assertThrows(IllegalArgumentException.class, () -> new NymRequesterPolicy(List.of(quad, duplicateId)));
    }

    @Test public void automaticAndExactSelectionUseTheSameCurrentExitsForTheChosenResolver() {
        final var west = new NymRequesterPolicy.Profile("west-quad", "west", QUAD9_SECURE, VALID_FROM, EXPIRES_AT);
        final var east = new NymRequesterPolicy.Profile("east-quad", "east", QUAD9_SECURE, VALID_FROM, EXPIRES_AT);
        final var cloud = new NymRequesterPolicy.Profile("north-cloud", "north", CLOUDFLARE_STANDARD, VALID_FROM, EXPIRES_AT);
        final var policy = new NymRequesterPolicy(List.of(west, cloud, east), () -> VALID_FROM);
        final var choices = policy.eligibleProfiles(QUAD9_SECURE);
        assertEquals(List.of(west, east), choices);
        assertThrows(UnsupportedOperationException.class, () -> choices.add(cloud));
        assertSame(west, policy.select(QUAD9_SECURE, west.requester()));
        assertSame(east, policy.select(QUAD9_SECURE, east.requester()));
        assertNull(policy.select(QUAD9_SECURE, cloud.requester()));
        assertNull(policy.select(QUAD9_SECURE, null));
        assertNull(policy.select(null, east.requester()));
        assertTrue(choices.contains(policy.chooseForStart(QUAD9_SECURE)));
        assertSame(cloud, policy.chooseForStart(CLOUDFLARE_STANDARD));
        assertNull(policy.chooseForStart(REQUESTER));
        assertNull(policy.chooseForStart(null));
        assertSame(west, policy.forStart(west.evidenceId(), () -> 0, PARENT_DEADLINE).profile());
        assertSame(east, policy.forStart(east.evidenceId(), () -> 0, PARENT_DEADLINE).profile());
    }

    @Test public void quad9RefusalAppliesToAutomaticManualAndBothOwners() {
        final var policy = NymRequesterPolicy.PRODUCTION;
        final var manual = policy.configuredProfiles(QUAD9_SECURE);
        final var sofia = manual.stream().filter(p -> p.location().city().equals("Sofia")).findFirst().orElseThrow();
        final var lille = manual.stream().filter(p -> p.location().city().equals("Lille")).findFirst().orElseThrow();

        assertEquals(List.of(sofia), policy.eligibleProfiles(QUAD9_SECURE));
        assertSame(sofia, policy.chooseForStart(QUAD9_SECURE));
        assertNull(policy.select(QUAD9_SECURE, lille.requester()));
        assertNull(policy.authorize(lille, () -> 0));
        assertNull(policy.forStart(lille.evidenceId(), () -> 0, PARENT_DEADLINE));
        final var renamed = new NymRequesterPolicy.Profile("renamed", lille.requester(), QUAD9_SECURE);
        assertNull(new NymRequesterPolicy(List.of(renamed)).select(QUAD9_SECURE));
        assertNull(new NymRequesterPolicy(List.of(lille)).chooseForStart(QUAD9_SECURE));
    }

    @Test public void automaticExclusionDoesNotApplyToOtherPairings() {
        final var lille = NymRequesterPolicy.PRODUCTION.configuredProfiles(QUAD9_SECURE).stream()
                .filter(p -> p.location().city().equals("Lille")).findFirst().orElseThrow();
        final var sameRequesterDifferentResolver = new NymRequesterPolicy.Profile(
                lille.evidenceId(), lille.requester(), CLOUDFLARE_STANDARD);
        final var anotherRequesterInFrance = new NymRequesterPolicy.Profile(
                "different-france-exit", "another-requester", QUAD9_SECURE,
                new NymRequesterPolicy.Location("FR", "Hauts-de-France", "Lille"));
        final var policy = new NymRequesterPolicy(List.of(sameRequesterDifferentResolver, anotherRequesterInFrance));

        assertSame(sameRequesterDifferentResolver, policy.chooseForStart(CLOUDFLARE_STANDARD));
        assertSame(anotherRequesterInFrance, policy.chooseForStart(QUAD9_SECURE));
    }

    @Test public void anExitBecomingIneligibleDoesNotRebindTheExistingChoice() {
        final var west = new NymRequesterPolicy.Profile("west-quad", "west", QUAD9_SECURE, VALID_FROM, 1_500);
        final var east = new NymRequesterPolicy.Profile("east-quad", "east", QUAD9_SECURE, 1_400, EXPIRES_AT);
        final var wall = new AtomicLong(VALID_FROM);
        final var policy = new NymRequesterPolicy(List.of(west, east), wall::get);

        final var confirmed = policy.chooseForStart(QUAD9_SECURE);
        assertSame(west, confirmed);
        assertNull(policy.select(QUAD9_SECURE, east.requester()));
        final var originalGrant = policy.authorize(confirmed, () -> 0);
        wall.set(1_500);
        assertFalse(originalGrant.isCurrent());
        assertNull(policy.select(QUAD9_SECURE, confirmed.requester()));
        assertNull(policy.authorize(confirmed, () -> 0));
        assertNull(policy.forStart(confirmed.evidenceId(), () -> 0, PARENT_DEADLINE));
        assertSame(east, policy.chooseForStart(QUAD9_SECURE));
    }

    @Test public void collidingShortIdsExpandAndStayStableAcrossEligibilityAndOrder() {
        final var first = new NymRequesterPolicy.Profile("first", "example-3668", QUAD9_SECURE);
        final var second = new NymRequesterPolicy.Profile("second", "example-4079", QUAD9_SECURE,
                VALID_FROM, EXPIRES_AT);
        final var wall = new AtomicLong(VALID_FROM);
        final var policy = new NymRequesterPolicy(List.of(first, second), wall::get);
        final var reversed = new NymRequesterPolicy(List.of(second, first), wall::get);

        assertEquals("A8402F2", policy.shortDisplayId(first));
        assertEquals("A8402FD", policy.shortDisplayId(second));
        assertEquals(policy.shortDisplayId(first), reversed.shortDisplayId(first));
        assertEquals(policy.shortDisplayId(second), reversed.shortDisplayId(second));
        assertSame(second, policy.select(QUAD9_SECURE, second.requester()));
        assertNull(policy.select(QUAD9_SECURE, policy.shortDisplayId(second)));

        wall.set(EXPIRES_AT);
        assertNull(policy.select(QUAD9_SECURE, second.requester()));
        assertEquals("A8402F2", policy.shortDisplayId(first));
    }

    @Test public void aReleaseProfileHasNoCalendarCutoff() {
        final var profile = new NymRequesterPolicy.Profile("verified-release", "tested-exit", QUAD9_SECURE);
        final var wall = new AtomicLong(VALID_FROM);
        final var elapsed = new AtomicLong(20);
        final var policy = new NymRequesterPolicy(List.of(profile), wall::get);
        final var parent = policy.authorize(profile, elapsed::get);
        final var worker = policy.forStart(profile.evidenceId(), elapsed::get, parent.deadlineElapsedMs());

        wall.set(EXPIRES_AT + 365L * 24 * 60 * 60 * 1_000);
        elapsed.set(30);
        assertSame(profile, policy.select(QUAD9_SECURE, profile.requester()));
        assertSame(profile, policy.chooseForStart(QUAD9_SECURE));
        assertTrue(parent.isCurrent());
        assertTrue(worker.isCurrent());
        assertEquals(Long.MAX_VALUE, parent.deadlineElapsedMs());

        elapsed.set(19);
        assertFalse(parent.isCurrent());
        assertFalse(worker.isCurrent());
    }

    @Test public void bothOwnersRefuseBeforeTheEvidenceWindowAndAtItsEnd() {
        final var profile = profile("quad", QUAD9_SECURE);
        final var wall = new AtomicLong(VALID_FROM - 1);
        final var policy = new NymRequesterPolicy(List.of(profile), wall::get);
        assertNull(policy.select(QUAD9_SECURE));
        assertNull(policy.forStart("quad", () -> 0, PARENT_DEADLINE));
        wall.set(VALID_FROM);
        assertSame(profile, policy.select(QUAD9_SECURE));
        assertTrue(policy.forStart("quad", () -> 0, PARENT_DEADLINE).isCurrent());
        wall.set(EXPIRES_AT);
        assertNull(policy.authorize(profile, () -> 0));
        assertNull(policy.select(QUAD9_SECURE));
        assertNull(policy.forStart("quad", () -> 0, PARENT_DEADLINE));
        assertThrows(IllegalArgumentException.class,
                () -> new NymRequesterPolicy.Profile("quad", "fixture", QUAD9_SECURE, VALID_FROM, VALID_FROM));
    }

    @Test public void aWallClockRollbackCannotExtendTheOriginalGrant() {
        final var profile = profile("quad", QUAD9_SECURE);
        final var wall = new AtomicLong(EXPIRES_AT - 50);
        final var elapsed = new AtomicLong(20);
        final var policy = new NymRequesterPolicy(List.of(profile), wall::get);
        final var authority = policy.authorize(profile, elapsed::get);
        wall.set(VALID_FROM);
        elapsed.set(69);
        assertTrue(authority.isCurrent());
        elapsed.set(70);
        assertFalse(authority.isCurrent());
    }

    @Test public void losingEvidenceCannotBeUndoneWithinAnActiveGeneration() {
        final var profile = profile("quad", QUAD9_SECURE);
        final var wall = new AtomicLong(VALID_FROM);
        final var policy = new NymRequesterPolicy(List.of(profile), wall::get);
        final var authority = policy.forStart("quad", () -> 20, PARENT_DEADLINE);
        assertTrue(authority.isCurrent());
        wall.set(EXPIRES_AT);
        assertFalse(authority.isCurrent());
        wall.set(VALID_FROM);
        assertFalse(authority.isCurrent());
    }

    @Test public void theWorkerCanShortenButNeverExtendTheParentsDeadline() {
        final var profile = profile("quad", QUAD9_SECURE);
        final var wall = new AtomicLong(EXPIRES_AT - 50);
        final var elapsed = new AtomicLong(20);
        final var policy = new NymRequesterPolicy(List.of(profile), wall::get);
        final var parent = policy.authorize(profile, elapsed::get);
        assertEquals(70, parent.deadlineElapsedMs());

        elapsed.set(30);
        wall.set(VALID_FROM);
        final var worker = policy.forStart("quad", elapsed::get, parent.deadlineElapsedMs());
        assertEquals(70, worker.deadlineElapsedMs());
        assertNull(policy.forStart("quad", elapsed::get, 0));

        wall.set(EXPIRES_AT - 5);
        final var shorter = policy.forStart("quad", elapsed::get, parent.deadlineElapsedMs());
        assertEquals(35, shorter.deadlineElapsedMs());
        elapsed.set(35);
        assertFalse(shorter.isCurrent());
        assertTrue(worker.isCurrent());
        elapsed.set(70);
        assertFalse(worker.isCurrent());
        assertNull(policy.forStart("quad", elapsed::get, parent.deadlineElapsedMs()));
    }

    private static NymRequesterPolicy.Profile profile(String id, NymRequesterPolicy.Resolver resolver) {
        return new NymRequesterPolicy.Profile(id, "fixture", resolver, VALID_FROM, EXPIRES_AT);
    }
}
