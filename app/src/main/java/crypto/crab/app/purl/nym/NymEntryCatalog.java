package crypto.crab.app.purl.nym;

import android.content.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Public Nym directory data used for display. The worker revalidates the gateway at Start. */
final class NymEntryCatalog {
    private static final int MAX_GATEWAYS = 4096;
    private static final int MAX_DIRECTORY_CHARS = MAX_GATEWAYS * 48;
    private static final Pattern IDENTITY = Pattern.compile("[1-9A-HJ-NP-Za-km-z]{32,44}");
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final java.util.concurrent.Executor EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        final var thread = new Thread(r, "purl-nym-entry-directory");
        thread.setDaemon(true);
        return thread;
    });

    record Gateway(String identity, String country, String shortId) {}

    private static volatile Map<String, Gateway> mostRecent = Map.of();
    private static CompletableFuture<List<Gateway>> currentFetch;

    private NymEntryCatalog() {}

    /** Null is Automatic. Corrupt stored data must stay distinguishable from Automatic. */
    static boolean validIdentity(String identity) {
        return identity != null && IDENTITY.matcher(identity).matches();
    }

    static Gateway recentGateway(String identity) {
        return identity == null ? null : mostRecent.get(identity);
    }

    static synchronized CompletableFuture<List<Gateway>> fetch(Context context) {
        if (currentFetch != null && !currentFetch.isDone()) return currentFetch;
        final Context app = context.getApplicationContext();
        currentFetch = CompletableFuture.supplyAsync(() -> {
            try {
                if (!NymReleaseAdmission.canOffer(app) || !NymNative.initializeVerifier(app))
                    throw new IOException("Nym entry directory unavailable");
                final var gateways = decode(NymNative.entryGatewayCatalog());
                final var snapshot = new LinkedHashMap<String, Gateway>();
                gateways.forEach(gateway -> snapshot.put(gateway.identity(), gateway));
                mostRecent = Map.copyOf(snapshot);
                return gateways;
            } catch (IOException | LinkageError unavailable) {
                throw new java.util.concurrent.CompletionException(unavailable);
            }
        }, EXECUTOR);
        return currentFetch;
    }

    static List<Gateway> decode(String rows) throws IOException {
        if (rows == null || rows.length() > MAX_DIRECTORY_CHARS) throw new IOException("Nym entry directory unavailable");
        if (rows.isEmpty()) return List.of();
        final var candidates = rows.split("\n", -1);
        if (candidates.length > MAX_GATEWAYS) throw new IOException("Nym entry directory exceeds bound");
        final var countries = new LinkedHashMap<String, String>();
        for (var row : candidates) {
            final int tab = row.indexOf('\t');
            if (tab < 0) throw new IOException("Invalid Nym entry row");
            final String identity = row.substring(0, tab);
            final String country = row.substring(tab + 1);
            if (!validIdentity(identity) || !country.isEmpty() && !COUNTRY.matcher(country).matches()
                    || countries.putIfAbsent(identity, country) != null) {
                throw new IOException("Invalid Nym entry row");
            }
        }

        record Candidate(String identity, String digest) {}
        final var byDigest = countries.keySet().stream()
                .map(identity -> new Candidate(identity, NymRequesterPolicy.fingerprint(identity)))
                .sorted(java.util.Comparator.comparing(Candidate::digest)).toList();
        final var gateways = new ArrayList<Gateway>(byDigest.size());
        for (int i = 0; i < byDigest.size(); i++) {
            final var candidate = byDigest.get(i);
            final String digest = candidate.digest();
            final int left = i == 0 ? 0
                    : NymRequesterPolicy.commonPrefixLength(digest, byDigest.get(i - 1).digest());
            final int right = i + 1 == byDigest.size() ? 0
                    : NymRequesterPolicy.commonPrefixLength(digest, byDigest.get(i + 1).digest());
            final int length = Math.max(6, 1 + Math.max(left, right));
            final String displayId = length > digest.length() ? candidate.identity() : digest.substring(0, length);
            final String country = countries.get(candidate.identity());
            gateways.add(new Gateway(candidate.identity(), country.isEmpty() ? null : country, displayId));
        }
        return List.copyOf(gateways);
    }
}
