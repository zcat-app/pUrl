package crypto.crab.app.purl.nym;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;

import okhttp3.HttpUrl;

/** Current evidence for exact public requester and resolution-mode pairs. */
final class NymRequesterPolicy {
    enum Provider {
        QUAD9_SECURE("https://dns.quad9.net/dns-query", new byte[]{9, 9, 9, 9}),
        CLOUDFLARE_STANDARD("https://cloudflare-dns.com/dns-query", new byte[]{1, 1, 1, 1}),
        GOOGLE_PUBLIC("https://dns.google/dns-query", new byte[]{8, 8, 8, 8});

        final HttpUrl endpoint;
        private final byte[] bootstrap;

        Provider(String url, byte[] bootstrap) {
            endpoint = HttpUrl.get(url);
            this.bootstrap = bootstrap;
        }

        byte[] bootstrap() { return bootstrap.clone(); }
    }

    // A documented endpoint alone does not establish a supported resolution mode.
    enum Resolver {
        REQUESTER(null),
        QUAD9_SECURE(Provider.QUAD9_SECURE),
        CLOUDFLARE_STANDARD(Provider.CLOUDFLARE_STANDARD),
        GOOGLE_PUBLIC(Provider.GOOGLE_PUBLIC);

        final Provider provider;
        final HttpUrl endpoint;

        Resolver(Provider provider) {
            this.provider = provider;
            endpoint = provider == null ? null : provider.endpoint;
        }

        byte[] bootstrap() { return provider == null ? null : provider.bootstrap(); }

        static Resolver managed(Provider provider) {
            if (provider == null) return null;
            for (var mode : values()) if (mode.provider == provider) return mode;
            return null;
        }
    }

    /** Published location of the gateway, for display and search only. */
    record Location(String countryCode, String region, String city) {
        Location {
            if (countryCode == null || !countryCode.matches("[A-Z]{2}") || region == null || city == null)
                throw new IllegalArgumentException("Invalid Nym gateway location");
        }
    }

    record Profile(String evidenceId, String requester, Resolver resolver, DiagnosticWindow diagnosticWindow,
                   Location location) {
        Profile {
            if (evidenceId == null || evidenceId.isBlank() || requester == null || requester.isBlank() || resolver == null)
                throw new IllegalArgumentException("Incomplete Nym qualification");
        }

        Profile(String evidenceId, String requester, Resolver resolver) {
            this(evidenceId, requester, resolver, null, null);
        }

        Profile(String evidenceId, String requester, Resolver resolver, Location location) {
            this(evidenceId, requester, resolver, null, location);
        }

        Profile(String evidenceId, String requester, Resolver resolver, long validFromEpochMs, long expiresAtEpochMs) {
            this(evidenceId, requester, resolver, new DiagnosticWindow(validFromEpochMs, expiresAtEpochMs), null);
        }

        boolean covers(long wallTimeMs) {
            // Recorded public refusal. Retain the identity for old selections, but
            // never admit this exact pair, even under a different evidence ID.
            if (resolver == Resolver.QUAD9_SECURE && requester.equals(LILLE_REQUESTER)) return false;
            return diagnosticWindow == null
                    || wallTimeMs >= diagnosticWindow.validFromEpochMs() && wallTimeMs < diagnosticWindow.expiresAtEpochMs();
        }

        long remaining(long wallTimeMs) {
            return diagnosticWindow == null ? Long.MAX_VALUE : diagnosticWindow.expiresAtEpochMs() - wallTimeMs;
        }
    }

    private record DiagnosticWindow(long validFromEpochMs, long expiresAtEpochMs) {
        DiagnosticWindow {
            if (validFromEpochMs <= 0 || expiresAtEpochMs <= validFromEpochMs)
                throw new IllegalArgumentException("Invalid Nym diagnostic window");
        }
    }

    /** The profile supplies exit evidence only when a custom resolver is selected. */
    record Confirmation(Profile profile, NymCustomDns custom) {
        HttpUrl endpoint() { return custom == null ? profile.resolver().endpoint : custom.endpoint(); }
        byte[] bootstrap() { return custom == null ? profile.resolver().bootstrap() : custom.bootstrap(); }
    }

    /** One owner's admission. Once lost, time changes cannot revive this generation. */
    static final class Qualification {
        private final Confirmation confirmation;
        private final LongSupplier wallClock;
        private final LongSupplier elapsedClock;
        private final long acceptedElapsedMs;
        private final long remainingAtStartMs;
        private boolean expired;

        private Qualification(Confirmation confirmation, LongSupplier wallClock, LongSupplier elapsedClock,
                              long acceptedElapsedMs, long remainingAtStartMs) {
            this.confirmation = confirmation;
            this.wallClock = wallClock;
            this.elapsedClock = elapsedClock;
            this.acceptedElapsedMs = acceptedElapsedMs;
            this.remainingAtStartMs = remainingAtStartMs;
        }

        Profile profile() { return confirmation.profile(); }
        Confirmation confirmation() { return confirmation; }
        long deadlineElapsedMs() { return acceptedElapsedMs + remainingAtStartMs; }

        synchronized boolean isCurrent() {
            if (expired) return false;
            final long nowElapsedMs = elapsedClock.getAsLong();
            expired = nowElapsedMs < acceptedElapsedMs
                    || nowElapsedMs - acceptedElapsedMs >= remainingAtStartMs
                    || !profile().covers(wallClock.getAsLong());
            return !expired;
        }
    }

    // Preset publication does not qualify a public requester/resolver pair under B-1.
    static final Resolver DEFAULT_RESOLVER = Resolver.QUAD9_SECURE;
    private static final String LILLE_QUAD9_EVIDENCE = "p063-quad9-directory-start-second";
    private static final String LILLE_REQUESTER = "9jBcGHTpiFUX6Bw2BU5nRbKTyQgF7CSvYfsUESCjZ7sF.G97EE51LqYN3NQ4omWVBcxmJwBdxMYkvN4gRDNECRv57@8JwwKuuTKixx2pGah96PiinJZHd3EvHvgG84nF8Mpusr";
    private static final String SOFIA_REQUESTER = "7jfmoMEfp5Knd3YLSg8JE4SdGvhaqHvas3LLmgxvv65u.9yAjzjYsBNGTkYEh9dULdj1RgqaLBFV2fgMZRrcaHvK7@Du9HzfWBLBYA4KsKTEGVPqjRMeLRAfd4jygSV3QDhu1X";
    private static final Location SOFIA = new Location("BG", "Sofia-Capital", "Sofia");
    private static final Location LILLE = new Location("FR", "Hauts-de-France", "Lille");

    // Exact pairs in scripts/dns-qualification.md. Keep the refused identity for saved choices.
    static final NymRequesterPolicy PRODUCTION = new NymRequesterPolicy(List.of(
            new Profile("p063-quad9-directory-start", SOFIA_REQUESTER, DEFAULT_RESOLVER, SOFIA),
            new Profile(LILLE_QUAD9_EVIDENCE, LILLE_REQUESTER, DEFAULT_RESOLVER, LILLE),
            new Profile("dns07-cloudflare-sofia", SOFIA_REQUESTER, Resolver.CLOUDFLARE_STANDARD, SOFIA),
            new Profile("dns07-cloudflare-lille", LILLE_REQUESTER, Resolver.CLOUDFLARE_STANDARD, LILLE),
            new Profile("dns07-google-sofia", SOFIA_REQUESTER, Resolver.GOOGLE_PUBLIC, SOFIA),
            new Profile("dns07-google-lille", LILLE_REQUESTER, Resolver.GOOGLE_PUBLIC, LILLE)));

    private final Map<Resolver, Map<String, Profile>> byResolver;
    private final Map<String, Profile> byEvidenceId;
    private final LongSupplier wallClock;

    NymRequesterPolicy(List<Profile> qualified) {
        this(qualified, System::currentTimeMillis);
    }

    NymRequesterPolicy(List<Profile> qualified, LongSupplier wallClock) {
        this.wallClock = wallClock;
        final var resolvers = new EnumMap<Resolver, Map<String, Profile>>(Resolver.class);
        final var ids = new HashMap<String, Profile>();
        for (var profile : qualified) {
            final var requesters = resolvers.computeIfAbsent(profile.resolver(), ignored -> new LinkedHashMap<>());
            if (requesters.putIfAbsent(profile.requester(), profile) != null
                    || ids.putIfAbsent(profile.evidenceId(), profile) != null) {
                throw new IllegalArgumentException("Ambiguous Nym qualification");
            }
        }
        resolvers.replaceAll((resolver, requesters) -> Collections.unmodifiableMap(requesters));
        byResolver = Map.copyOf(resolvers);
        byEvidenceId = Map.copyOf(ids);
    }

    /** A current profile for availability and resolution-mode display. */
    Profile select(Resolver requested) {
        final var eligible = eligibleProfiles(requested);
        return eligible.isEmpty() ? null : eligible.get(0);
    }

    Profile select(Resolver requested, String exactRequester) {
        if (requested == null || exactRequester == null) return null;
        final var profile = byResolver.getOrDefault(requested, Map.of()).get(exactRequester);
        return profile != null && profile.covers(wallClock.getAsLong()) ? profile : null;
    }

    List<Profile> eligibleProfiles(Resolver requested) {
        if (requested == null) return List.of();
        final long now = wallClock.getAsLong();
        final var eligible = new ArrayList<Profile>();
        for (var profile : byResolver.getOrDefault(requested, Map.of()).values()) {
            if (profile.covers(now)) eligible.add(profile);
        }
        return List.copyOf(eligible);
    }

    List<Profile> configuredProfiles(Resolver resolver) {
        return List.copyOf(byResolver.getOrDefault(resolver, Map.of()).values());
    }

    /** Use the shortest distinguishing prefix of at least six digits within this resolver. */
    String shortDisplayId(Profile profile) {
        final var configured = byResolver.getOrDefault(profile.resolver(), Map.of());
        if (configured.get(profile.requester()) != profile) {
            throw new IllegalArgumentException("Profile is not configured by this policy");
        }
        final String fingerprint = fingerprint(profile.requester());
        int length = 6;
        // Compare every configured profile so temporary ineligibility never changes the ID.
        for (String requester : configured.keySet()) {
            if (requester.equals(profile.requester())) continue;
            final String other = fingerprint(requester);
            final int mismatch = commonPrefixLength(fingerprint, other);
            if (mismatch == fingerprint.length()) return profile.requester();
            length = Math.max(length, mismatch + 1);
        }
        return fingerprint.substring(0, length);
    }

    static int commonPrefixLength(String first, String second) {
        int length = 0;
        while (length < first.length() && first.charAt(length) == second.charAt(length)) {
            length++;
        }
        return length;
    }

    static String fingerprint(String requester) {
        try {
            final byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(requester.getBytes(StandardCharsets.UTF_8));
            final var hex = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                hex.append(Character.forDigit((value >>> 4) & 15, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return hex.toString().toUpperCase(Locale.ROOT);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 unavailable", unavailable);
        }
    }

    /** Select once for the Start confirmation. Revalidate the exact choice on acceptance. */
    Profile chooseForStart(Resolver requested) {
        final var eligible = eligibleProfiles(requested);
        return eligible.isEmpty() ? null : eligible.get(ThreadLocalRandom.current().nextInt(eligible.size()));
    }

    /** A custom exit needs current managed evidence. Count each requester once. */
    List<Profile> customExits() {
        var exits = new LinkedHashMap<String, Profile>();
        for (var mode : Resolver.values()) {
            if (mode.provider == null) continue;
            for (var profile : eligibleProfiles(mode)) exits.putIfAbsent(profile.requester(), profile);
        }
        return List.copyOf(exits.values());
    }

    boolean current(Profile profile) {
        return profile != null && select(profile.resolver(), profile.requester()) == profile;
    }

    Qualification forStart(String evidenceId, LongSupplier elapsedClock, long parentDeadlineElapsedMs) {
        return forWorker(evidenceId, "preset", null, null, elapsedClock, parentDeadlineElapsedMs);
    }

    Qualification forWorker(String evidenceId, String kind, String endpoint, String numeric,
                            LongSupplier elapsedClock, long parentDeadlineElapsedMs) {
        var profile = evidenceId == null ? null : byEvidenceId.get(evidenceId);
        if ("preset".equals(kind) && endpoint == null && numeric == null)
            return authorize(new Confirmation(profile, null), elapsedClock, parentDeadlineElapsedMs);
        if (!"custom".equals(kind)) return null;
        var custom = NymCustomDns.parse(endpoint, numeric);
        if (custom == null || !custom.endpoint().toString().equals(endpoint)) return null;
        return authorize(new Confirmation(profile, custom), elapsedClock, parentDeadlineElapsedMs);
    }

    Qualification authorize(Profile profile, LongSupplier elapsedClock) {
        return authorizeConfirmed(new Confirmation(profile, null), elapsedClock);
    }

    Qualification authorizeConfirmed(Confirmation confirmed, LongSupplier elapsedClock) {
        return authorize(confirmed, elapsedClock, Long.MAX_VALUE);
    }

    private Qualification authorize(Confirmation confirmed, LongSupplier elapsedClock, long deadlineElapsedMs) {
        if (confirmed == null || !current(confirmed.profile())) return null;
        var profile = confirmed.profile();
        var custom = confirmed.custom();
        if (custom != null && (profile.resolver().provider == null ||
                !custom.equals(NymCustomDns.parse(custom.endpoint().toString(), custom.numeric())))) return null;
        final long elapsed = elapsedClock.getAsLong();
        final long now = wallClock.getAsLong();
        if (elapsed < 0 || elapsed >= deadlineElapsedMs || !profile.covers(now)) return null;
        final long remaining = Math.min(profile.remaining(now), deadlineElapsedMs - elapsed);
        return new Qualification(confirmed, wallClock, elapsedClock, elapsed, remaining);
    }
}
