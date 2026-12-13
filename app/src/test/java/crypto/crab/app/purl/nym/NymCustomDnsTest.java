package crypto.crab.app.purl.nym;

import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import crypto.crab.app.purl.nym.WebDnsEditor.AddressIssue;
import crypto.crab.app.purl.nym.WebDnsPreferences.Choice;
import crypto.crab.app.purl.nym.WebDnsPreferences.Result;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Confirmation;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Profile;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver;

import static org.junit.Assert.*;

public class NymCustomDnsTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private static final String URL = "https://resolver.purl-fixture.org/private-path/dns-query";
    private static final String IP = "11.0.0.82";
    private static final String IP6 = "2600::52";
    private static final NymCustomDns CUSTOM = NymCustomDns.parse(URL, IP);
    private static final Choice CHOICE = new Choice(null, null, CUSTOM);
    private static final Profile WEST = new Profile("quad", "west", Resolver.QUAD9_SECURE);
    private static final Profile EAST = new Profile("cloud", "east", Resolver.CLOUDFLARE_STANDARD);
    private static final NymRequesterPolicy POLICY = new NymRequesterPolicy(List.of(WEST, EAST));

    @Test public void parsesOnlyNamedHttpsWithPublicLiteralAndKeepsExactPath() {
        assertNotNull(CUSTOM);
        assertEquals(URL, CUSTOM.endpoint().toString());
        var bytes = CUSTOM.bootstrap();
        bytes[0] = 127;
        assertArrayEquals(new byte[]{11, 0, 0, 82}, CUSTOM.bootstrap());
        assertEquals(16, NymCustomDns.parse(URL, IP6).bootstrap().length);
        assertNotNull(NymCustomDns.parse("https://resolver.purl-fixture.org:443/dns-query", "1.1.1.1"));
        for (String invalid : List.of("http://site.org/", "https://site.org:8443/path", "https://site.org/?token=a",
                "https://a:b@site.org/", "https://@site.org/", "https://site.org/#fragment", "https://intranet/",
                "https://a.local/", "https://site.onion/", "https://site.i2p/", "https://site.org/a/../b",
                "https://9.9.9.9/", "https://[2600::1]/", "https://site.org/%2E%2e/path")) {
            assertNull(NymCustomDns.parse(invalid, IP));
        }
        for (String invalid : List.of("", "localhost", "1.2.3", "011.0.0.82", "127.0.0.1", "10.0.0.1",
                "192.0.2.1", "169.254.1.1", "fc00::1", "::ffff:9.9.9.9", "2600::1%1", "2001:db8::1")) {
            assertNull(NymCustomDns.parse(URL, invalid));
        }
    }

    @Test public void noSpecialNamesEvenAsProviderOrCanonicalAlias() {
        for (var host : List.of("office", "x.internal", "x.example", "example.com", "EXAMPLE.ORG.",
                "child.example.net", "printer.local", "a.home.arpa", "x.invalid", "x.onion", "x.i2p",
                "x.test", "x.alt", "127.0.0.1", "2600::1")) {
            assertFalse(WebDnsNames.permits(host));
            assertNull(NymCustomDns.parse("https://" + host + "/dns-query", IP));
        }
    }

    @Test public void presetHostsCannotBeRelabelledEvenWithDifferentPathOrIp() {
        for (var preset : NymRequesterPolicy.Provider.values()) {
            assertNull(NymCustomDns.parse(preset.endpoint.toString(), IP));
            assertNull(NymCustomDns.parse("https://" + preset.endpoint.host() + ":443/other", IP6));
        }
        assertNull(NymCustomDns.parse("https://DNS.QUAD9.NET./dns-query", IP));
        assertNull(NymCustomDns.parse("https://one.one.one.one/dns-query", IP));
        var production = NymRequesterPolicy.PRODUCTION;
        assertEquals(2, production.customExits().size());
        assertEquals("Sofia", production.customExits().get(0).location().city());
        var lille = production.configuredProfiles(Resolver.QUAD9_SECURE).stream()
                .filter(p -> p.location().city().equals("Lille")).findFirst().orElseThrow();
        var choice = new Choice(null, lille.requester(), CUSTOM);
        var shown = choice.confirm(production);
        assertTrue(choice.matchesConfirmation(production, shown));
        assertEquals(lille.requester(), shown.profile().requester());
        assertNotEquals(Resolver.QUAD9_SECURE, shown.profile().resolver());
        assertEquals(shown, production.forWorker(shown.profile().evidenceId(), "custom", URL, IP, () -> 1, 200).confirmation());
        assertNull(Choice.defaults(lille.requester()).confirm(production));
        assertNull(production.forWorker(lille.evidenceId(), "custom", URL, IP, () -> 1, 200));
    }

    @Test public void noCustomChoiceWithOnlyRequesterModeOrExpiredEvidence() {
        var clock = new AtomicLong(100);
        var timed = new Profile("timed", "east", Resolver.QUAD9_SECURE, 100, 150);
        var unmanaged = new Profile("unmanaged", "west", Resolver.REQUESTER);
        var policy = new NymRequesterPolicy(List.of(timed, unmanaged), clock::get);
        var shown = CHOICE.confirm(policy);
        assertSame(timed, shown.profile());
        assertNull(policy.authorizeConfirmed(new Confirmation(unmanaged, CUSTOM), () -> 0));
        assertNull(policy.forWorker("unmanaged", "custom", URL, IP, () -> 0, 100));
        var parent = policy.authorizeConfirmed(shown, () -> 10);
        assertEquals(60, parent.deadlineElapsedMs());
        var worker = policy.forWorker("timed", "custom", URL, IP, () -> 11, parent.deadlineElapsedMs());
        assertEquals(60, worker.deadlineElapsedMs());
        assertEquals(shown, worker.confirmation());
        clock.set(150);
        assertFalse(parent.isCurrent());
        assertFalse(worker.isCurrent());
        assertFalse(CHOICE.matchesConfirmation(policy, shown));
        assertNull(CHOICE.confirm(policy));
        assertNull(policy.authorizeConfirmed(shown, () -> 12));
    }

    @Test public void confirmationAndWorkerRefuseMismatchAndNeverFallBack() {
        var manual = new Choice(null, "west", CUSTOM);
        var shown = manual.confirm(POLICY);
        assertTrue(manual.matchesConfirmation(POLICY, shown));
        assertFalse(manual.matchesConfirmation(POLICY, new Confirmation(EAST, CUSTOM)));
        assertFalse(manual.matchesConfirmation(POLICY, new Confirmation(WEST, null)));
        assertFalse(manual.matchesConfirmation(POLICY, new Confirmation(WEST, NymCustomDns.parse(URL, IP6))));
        assertFalse(manual.matchesConfirmation(POLICY, new Confirmation(WEST, NymCustomDns.parse(URL + "2", IP))));
        assertNull(POLICY.forWorker("quad", "custom", null, IP, () -> 1, 100));
        assertNull(POLICY.forWorker("quad", "custom", URL, null, () -> 1, 100));
        assertNull(POLICY.forWorker("quad", "custom", URL, "127.0.0.1", () -> 1, 100));
        assertNull(POLICY.forWorker("quad", "preset", URL, IP, () -> 1, 100));
        assertNull(POLICY.forWorker("quad", null, null, null, () -> 1, 100));
        assertNull(POLICY.forWorker("unknown", "custom", URL, IP, () -> 1, 100));
        assertFalse(shown.toString().contains("private-path"));
        assertFalse(manual.toString().contains(IP));
    }

    @Test public void invalidInactiveEntryIsNeverSelectableAndInvalidActiveEntryNeverFallsBack() throws Exception {
        var file = folder.getRoot().toPath().resolve("choice");
        var store = new WebDnsPreferences(file, () -> "west", POLICY);
        var preset = store.read();
        for (boolean active : new boolean[]{true, false}) {
            try (var output = new java.io.DataOutputStream(Files.newOutputStream(file))) {
                output.writeByte(active ? 2 : 3);
                if (!active) output.writeUTF(preset.provider().name());
                output.writeUTF(URL);
                output.writeUTF("127.0.0.1");
                output.writeByte(1);
                output.writeUTF("west");
            }
            var saved = store.read();
            assertNull(saved.savedCustom());
            if (active) assertNull(saved.confirm(POLICY));
            else assertEquals(new Choice(preset.provider(), "west"), saved);
        }
    }

    @Test public void failedSaveAndLaterDefaultChangeCannotAlterOriginalGeneration() throws Exception {
        var file = folder.getRoot().toPath().resolve("choice");
        var store = new WebDnsPreferences(file, () -> "west", POLICY);
        var original = store.read();
        assertEquals(Result.SAVED, store.save(original, CHOICE));
        assertEquals(CHOICE, store.read());
        var active = POLICY.authorizeConfirmed(store.read().confirm(POLICY), () -> 1);
        Files.createDirectory(file.resolveSibling("choice.pending"));
        assertEquals(Result.FAILED, store.save(CHOICE, original));
        assertEquals(CHOICE, store.read());
        assertEquals(Result.SAVED, store.save(CHOICE, original));
        var restored = new WebDnsPreferences(file, () -> null, POLICY).read();
        assertSame(original.provider(), restored.provider());
        assertEquals(original.requester(), restored.requester());
        assertNull(restored.custom());
        assertEquals(CUSTOM, restored.savedCustom());
        assertNull(restored.confirm(POLICY).custom());
        assertFalse(restored.toString().contains("private-path"));
        assertFalse(restored.toString().contains(IP));
        assertEquals(Result.CHANGED, store.save(original, CHOICE));
        var secondPreset = new Choice(Resolver.CLOUDFLARE_STANDARD.provider, "east");
        assertEquals(Result.SAVED, store.save(restored, secondPreset));
        var saved = store.read();
        assertEquals(CUSTOM, saved.savedCustom());
        assertSame(EAST, saved.confirm(POLICY).profile());
        assertNull(saved.confirm(POLICY).custom());
        var explicit = new Choice(null, saved.requester(), saved.savedCustom());
        assertEquals(Result.SAVED, store.save(saved, explicit));
        assertEquals(explicit, store.read());
        assertEquals(CUSTOM, store.read().confirm(POLICY).custom());
        assertEquals(URL, active.confirmation().endpoint().toString());
        assertArrayEquals(CUSTOM.bootstrap(), active.confirmation().bootstrap());
    }

    @Test public void diagnosticsAreIndependentOfTheOtherDraftAndDoNotEchoSecrets() {
        var both = WebDnsEditor.problems(URL + "?token=private", "127.0.0.1");
        assertEquals(AddressIssue.QUERY, both.address());
        assertTrue(both.invalidIp());
        assertFalse(both.toString().contains("private"));
        assertFalse(both.toString().contains("127.0.0.1"));
        assertEquals(AddressIssue.NONE, WebDnsEditor.problems(URL, "127.0.0.1").address());
        assertFalse(WebDnsEditor.problems(URL + "?token=private", IP6).invalidIp());
        assertEquals(AddressIssue.NONE, WebDnsEditor.problems(URL + "/%3F", IP).address());
        for (var item : java.util.Map.of(
                "http://resolver.org/", AddressIssue.HTTPS,
                "https://127.0.0.1/", AddressIssue.HOST,
                "https://resolver.org:8443/", AddressIssue.PORT,
                "https://name:secret@resolver.org/", AddressIssue.CREDENTIALS,
                URL + "#section", AddressIssue.FRAGMENT,
                URL + "/../private", AddressIssue.PATH,
                "https://dns.quad9.net/dns-query", AddressIssue.PRESET,
                URL + "x".repeat(2048), AddressIssue.LENGTH).entrySet()) {
            assertNull(NymCustomDns.parse(item.getKey(), IP));
            var issue = WebDnsEditor.problems(item.getKey(), IP);
            assertEquals(item.getValue(), issue.address());
            assertFalse(issue.invalidIp());
            assertFalse(issue.toString().contains("secret"));
        }
    }
}
