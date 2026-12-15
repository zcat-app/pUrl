package crypto.crab.app.purl.nym;

import crypto.crab.app.purl.nym.WebDnsEditor.Item;
import crypto.crab.app.purl.nym.WebDnsEditor.Scope;
import crypto.crab.app.purl.nym.WebDnsEditor.Status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import crypto.crab.app.purl.nym.WebDnsPreferences.Choice;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Profile;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver;

import static crypto.crab.app.purl.nym.WebDnsPreferences.Result.*;
import static crypto.crab.app.purl.nym.NymRequesterPolicy.Provider.*;
import static org.junit.Assert.*;

public class NymDnsPreferencesTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private final Profile quad = new Profile("quad", "west", Resolver.QUAD9_SECURE);
    private final Profile cloud = new Profile("cloud", "east", Resolver.CLOUDFLARE_STANDARD);
    private final NymRequesterPolicy policy = new NymRequesterPolicy(List.of(quad, cloud));
    private final Choice automatic = Choice.defaults(null);
    private final Choice manual = new Choice(CLOUDFLARE_STANDARD, "east");

    private Path file() { return folder.getRoot().toPath().resolve("choice"); }

    @Test public void directIsIndependentOfExitAndDefaultRestorationIsExplicit() {
        var store = new WebDnsPreferences(file(), () -> "unavailable", policy);
        var original = store.read();
        assertTrue(original.originalDefaults());
        assertTrue(original.directAvailable());
        assertFalse(original.available(policy));
        var selected = new Choice(QUAD9_SECURE, "west");
        assertEquals(SAVED, store.saveProvider(original, selected));
        assertEquals(selected.withExit("unavailable"), store.read());
        assertTrue(store.read().directAvailable());
        assertFalse(store.read().available(policy));
        assertEquals(SAVED, store.saveProvider(store.read(), automatic));
        assertEquals(original, store.read());
    }

    @Test public void customDirectRequiresNoNymEvidenceAndSurvivesRestore() {
        var store = new WebDnsPreferences(file(), () -> null, new NymRequesterPolicy(List.of()));
        var custom = NymCustomDns.parse("https://resolver.purl-fixture.org/dns-query", "11.0.0.82");
        var selected = new Choice(null, null, custom);
        assertTrue(selected.directAvailable());
        assertFalse(selected.available(new NymRequesterPolicy(List.of())));
        assertEquals(SAVED, store.saveProvider(automatic, selected));
        assertEquals(UNAVAILABLE, store.save(selected, selected));
        assertEquals(SAVED, store.saveProvider(selected, automatic));
        assertTrue(store.read().originalDefaults());
        assertEquals(custom, store.read().savedCustom());
        assertNull(store.read().custom());
    }

    @Test public void directPresetsNeedNoNymPairAndDoNotRepairUnknownExits() {
        assertEquals("https://dns.google/dns-query", GOOGLE_PUBLIC.endpoint.toString());
        var bytes = GOOGLE_PUBLIC.bootstrap();
        bytes[0] = 127;
        assertArrayEquals(new byte[]{8, 8, 8, 8}, GOOGLE_PUBLIC.bootstrap());
        assertEquals("https://cloudflare-dns.com/dns-query", CLOUDFLARE_STANDARD.endpoint.toString());
        assertArrayEquals(new byte[]{1, 1, 1, 1}, CLOUDFLARE_STANDARD.bootstrap());
        var none = new NymRequesterPolicy(List.of());
        var store = new WebDnsPreferences(file(), () -> "unknown", none);
        for (var provider : List.of(QUAD9_SECURE, GOOGLE_PUBLIC, CLOUDFLARE_STANDARD)) {
            var choice = new Choice(provider, "unknown");
            assertTrue(choice.directAvailable());
            assertEquals(SAVED, store.saveProvider(store.read(), choice));
            assertEquals(choice, store.read());
            assertNull(choice.confirm(NymRequesterPolicy.PRODUCTION));
            assertEquals(UNAVAILABLE, store.save(choice, choice));
        }
    }

    @Test public void syntheticPairsStayIsolatedFromPublicAdmissionAndOtherExits() {
        var production = NymRequesterPolicy.PRODUCTION;
        var exits = production.configuredProfiles(Resolver.QUAD9_SECURE);
        assertEquals(2, exits.size());
        for (var mode : List.of(Resolver.CLOUDFLARE_STANDARD, Resolver.GOOGLE_PUBLIC)) {
            assertEquals(2, production.eligibleProfiles(mode).size());
            var automaticChoice = new Choice(mode.provider, null);
            assertTrue(automaticChoice.matchesConfirmation(production, automaticChoice.confirm(production)));
            for (var exit : exits) {
                var fixture = new Profile("offline-only", exit.requester(), mode);
                var isolated = new NymRequesterPolicy(List.of(fixture));
                var choice = new Choice(mode.provider, exit.requester());
                assertSame(fixture, choice.chooseForStart(isolated));
                assertSame(fixture, new Choice(mode.provider, null).chooseForStart(isolated));
                assertSame(fixture, isolated.forStart(fixture.evidenceId(), () -> 1, 100).profile());
                var shown = choice.confirm(production);
                var actual = shown.profile();
                assertEquals(mode, actual.resolver());
                assertEquals(exit.requester(), actual.requester());
                assertEquals(exit.location(), actual.location());
                assertTrue(choice.matchesConfirmation(production, shown));
                assertFalse(Choice.defaults(exit.requester()).matchesConfirmation(production, shown));
                assertSame(actual, production.forStart(actual.evidenceId(), () -> 1, 100).profile());
                assertNull(production.forStart(fixture.evidenceId(), () -> 1, 100));
                assertNull(production.authorize(fixture, () -> 1));
                for (var other : exits) {
                    if (other != exit) assertNull(isolated.select(mode, other.requester()));
                }
            }
        }
    }

    @Test public void changingProviderPreservesLilleAndRequiresExplicitCorrectionForQuad9() {
        var production = NymRequesterPolicy.PRODUCTION;
        var lille = production.eligibleProfiles(Resolver.GOOGLE_PUBLIC).stream()
                .filter(p -> p.location().city().equals("Lille")).findFirst().orElseThrow();
        var store = new WebDnsPreferences(file(), lille::requester, production);
        assertNull(store.read().confirm(production));
        assertEquals(Status.READY, new WebDnsEditor(store, Scope.NYM).save(Item.GOOGLE, "", ""));
        var displayed = store.read().confirm(production);
        assertSame(lille, displayed.profile());
        assertEquals(Status.READY, new WebDnsEditor(store, Scope.DIRECT).save(Item.QUAD9, "", ""));
        assertTrue(store.read().directAvailable());
        assertEquals(lille.requester(), store.read().requester());
        assertNull(store.read().confirm(production));
        assertFalse(store.read().matchesConfirmation(production, displayed));
        var nym = new WebDnsEditor(store, Scope.NYM);
        assertEquals(Status.EXIT, nym.status(Item.QUAD9, "", ""));
        assertEquals(Status.READY, nym.save(Item.CLOUDFLARE, "", ""));
        assertEquals(lille.requester(), store.read().confirm(production).profile().requester());
        assertFalse(store.read().matchesConfirmation(production, displayed));
    }

    @Test public void firstSaveAfterUpgradeKeepsLegacyExitAndCannotRewriteActiveConfirmation() {
        var production = NymRequesterPolicy.PRODUCTION;
        var exit = production.select(Resolver.QUAD9_SECURE).requester();
        var store = new WebDnsPreferences(file(), () -> exit, production);
        var editor = new WebDnsEditor(store, Scope.NYM);
        var confirmed = store.read().confirm(production);
        assertEquals(Item.DEFAULTS, editor.selected());
        assertEquals(Resolver.QUAD9_SECURE, confirmed.profile().resolver());
        assertFalse(Files.exists(file()));
        assertEquals(Status.READY, editor.save(Item.GOOGLE, "", ""));
        var reopened = new WebDnsPreferences(file(), () -> { throw new AssertionError("Read legacy again"); }, production);
        assertEquals(exit, reopened.read().requester());
        assertEquals(Resolver.GOOGLE_PUBLIC, reopened.read().confirm(production).profile().resolver());
        assertFalse(reopened.read().matchesConfirmation(production, confirmed));
        assertEquals(Resolver.QUAD9_SECURE, confirmed.profile().resolver());
    }

    @Test public void freshAndLegacyChoicesHaveNoReadSideEffectsOrManualFallback() {
        assertEquals(automatic, new WebDnsPreferences(file(), () -> null, policy).read());
        assertEquals(Choice.defaults("west"), new WebDnsPreferences(file(), () -> "west", policy).read());
        for (var legacy : List.of("", "east", "unknown")) {
            var old = new WebDnsPreferences(file(), () -> legacy, policy).read();
            assertEquals(legacy, old.requester());
            assertNull(old.chooseForStart(policy));
        }
        assertFalse(Files.exists(file()));
    }

    @Test public void bothFieldsCommitTogetherAndStaleOrIncompatibleSavesCannotReplaceThem() {
        var store = new WebDnsPreferences(file(), () -> null, policy);
        assertEquals(SAVED, store.save(automatic, manual));
        assertEquals(manual, new WebDnsPreferences(file(), () -> "west", policy).read());
        assertEquals(CHANGED, store.save(automatic, automatic));
        assertEquals(UNAVAILABLE, store.save(manual, new Choice(QUAD9_SECURE, "east")));
        assertEquals(manual, store.read());
        assertEquals(SAVED, store.save(manual, automatic));
        assertEquals(automatic, store.read());
    }

    @Test public void failedStagingPreservesOriginalChoice() throws Exception {
        var store = new WebDnsPreferences(file(), () -> null, policy);
        assertEquals(SAVED, store.save(automatic, manual));
        Files.createDirectory(file().resolveSibling("choice.pending"));
        assertEquals(FAILED, store.save(manual, automatic));
        assertEquals(manual, store.read());
    }

    @Test public void corruptRecordNeverRestoresLegacyOrAutomaticWithoutExplicitCorrection() throws Exception {
        var store = new WebDnsPreferences(file(), () -> "west", policy);
        assertEquals(SAVED, store.save(store.read(), manual));
        var record = Files.readAllBytes(file());
        for (int length : new int[]{0, 1, record.length - 1, record.length + 1}) {
            Files.write(file(), java.util.Arrays.copyOf(record, length));
            assertNull(store.read().provider());
            assertNull(store.read().chooseForStart(policy));
        }
        assertEquals(SAVED, store.save(store.read(), automatic));
        assertEquals(automatic, store.read());
    }

    @Test public void automaticConfirmationCannotSwitchToNewlyEligibleExitOrProvider() {
        var clock = new AtomicLong(100);
        var original = new Profile("first", "west", Resolver.QUAD9_SECURE, 100, 200);
        var later = new Profile("later", "east", Resolver.QUAD9_SECURE, 200, 300);
        var timed = new NymRequesterPolicy(List.of(original, later, cloud), clock::get);
        var shown = automatic.chooseForStart(timed);
        assertSame(original, shown);
        assertTrue(automatic.matches(timed, shown));
        clock.set(200);
        assertFalse(automatic.matches(timed, shown));
        assertSame(later, automatic.chooseForStart(timed));
        assertFalse(manual.matches(timed, later));
        assertTrue(manual.matches(timed, cloud));
    }

    @Test public void editorChecksTheOpeningRouteAndNeverRepairsAnExitOrCommitsADraftImplicitly() {
        var store = new WebDnsPreferences(file(), () -> "east", policy);
        var direct = new WebDnsEditor(store, Scope.DIRECT);
        assertEquals(Item.DEFAULTS, direct.selected());
        assertEquals(Status.EXIT, direct.status(Item.QUAD9, "", ""));
        assertEquals(Status.DIRECT_ONLY, direct.status(Item.GOOGLE, "", ""));
        assertEquals(Status.DIRECT_ONLY, new WebDnsEditor(store, Scope.NYM).save(Item.GOOGLE, "", ""));
        assertEquals(Status.INVALID, direct.save(Item.CUSTOM, "https://other.org/?s=secret", "11.0.0.82"));
        assertTrue(Files.notExists(file()));
        var settings = new WebDnsEditor(store, Scope.SETTINGS);
        assertEquals(Status.READY, settings.save(Item.QUAD9, "", ""));
        assertEquals("east", store.read().requester());
        assertFalse(store.read().available(policy));
        assertEquals(Status.CHANGED, direct.save(Item.DEFAULTS, "", ""));
        var reopen = new WebDnsEditor(store, Scope.NYM);
        assertEquals(Item.QUAD9, reopen.selected());
        assertEquals(Status.EXIT, reopen.status(Item.DEFAULTS, "", ""));
    }
}
