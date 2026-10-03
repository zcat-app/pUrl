package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.List;

import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class RedirectReferrerPolicyTest {
    private static final String SOURCE = "https://source.purl.invalid/private/page?token=synthetic";
    private static final String ORIGIN = "https://source.purl.invalid/";
    private static final String START = "https://redirect.purl.invalid/start";
    private static final String SAME = "https://source.purl.invalid/target";
    private static final String CROSS = "https://other.purl.invalid/target";
    private static final String DOWNGRADE = "http://other.purl.invalid/target";

    @Test public void allEightPoliciesApplyToSourceOriginCrossOriginAndDowngrade() {
        final String[][] cases = {
                {"no-referrer", null, null, null},
                {"no-referrer-when-downgrade", SOURCE, SOURCE, null},
                {"same-origin", SOURCE, null, null},
                {"origin", ORIGIN, ORIGIN, ORIGIN},
                {"strict-origin", ORIGIN, ORIGIN, null},
                {"origin-when-cross-origin", SOURCE, ORIGIN, ORIGIN},
                {"strict-origin-when-cross-origin", SOURCE, ORIGIN, null},
                {"unsafe-url", SOURCE, SOURCE, SOURCE}
        };
        for (final var entry : cases) {
            assertEquals(entry[0] + " same origin", entry[1], follow(SOURCE, SAME, entry[0]));
            assertEquals(entry[0] + " cross origin", entry[2], follow(SOURCE, CROSS, entry[0]));
            assertEquals(entry[0] + " downgrade", entry[3], follow(SOURCE, DOWNGRADE, entry[0]));
        }
    }

    @Test public void unknownSourcePolicyPreservesExistingDisclosureUntilExplicitPolicy() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        assertSame(request, policy.apply(request, true));
        assertEquals(SOURCE, next(policy, request, CROSS).header("Referer"));
        assertEquals(SOURCE, follow(SOURCE, SAME));
        assertEquals(SOURCE, follow(SOURCE, DOWNGRADE));
    }

    @Test public void unknownPolicyPreservesExactHeadersUntilAnExplicitRestriction() {
        for (final var headers : List.of(
                List.of("https://source.purl.invalid/path,with,commas?token=a,b"),
                List.of("https://user:pass@source.purl.invalid/path#fragment"),
                List.of(SOURCE, "https://second.purl.invalid/path"))) {
            final var builder = new Request.Builder().url(START);
            for (final var header : headers) builder.addHeader("Referer", header);
            final var request = builder.build();
            final var policy = new RedirectReferrerPolicy();
            policy.apply(request, true);
            policy.onResponse(response(request, 302, CROSS));
            final var first = request.newBuilder().url(CROSS).build();
            assertSame(first, policy.apply(first, false));
            assertEquals(headers, first.headers("Referer"));
            policy.onResponse(response(first, 302, SAME, "unknown-policy"));
            final var second = first.newBuilder().url(SAME).build();
            assertSame(second, policy.apply(second, false));
            assertEquals(headers, second.headers("Referer"));
            assertNull(next(policy, second, CROSS, "no-referrer").header("Referer"));
        }
    }

    @Test public void policyListsUseLastRecognizedValueAcrossCaseInsensitiveHeaderNames() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        policy.onResponse(response(request, 302, CROSS).newBuilder()
                .addHeader("Referrer-Policy", "no-referrer, unknown-future-policy")
                .addHeader("referrer-policy", "\torigin , unsafe-url , ")
                .addHeader("REFERRER-POLICY", "ORIGIN, \"no-referrer\", nonsense").build());
        assertEquals(SOURCE, policy.apply(request.newBuilder().url(CROSS).build(), false).header("Referer"));
        assertEquals(SOURCE, follow(SOURCE, CROSS, "NO-REFERRER"));
        assertEquals(SOURCE, follow(SOURCE, CROSS, "unsafe-url; no-referrer"));
    }

    @Test public void absentAndInvalidPoliciesPreservePreviousRecognizedPolicy() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        final var first = next(policy, request, CROSS, "unsafe-url");
        assertEquals(SOURCE, first.header("Referer"));
        final var second = next(policy, first, DOWNGRADE, "unknown", "\"origin\"");
        assertEquals(SOURCE, second.header("Referer"));
        assertEquals(SOURCE, next(policy, second, SAME).header("Referer"));
    }

    @Test public void suppressionSurvivesLaterPermissivePolicyAndStaleOriginalHeaders() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        final var first = next(policy, request, CROSS, "no-referrer");
        assertNull(first.header("Referer"));
        policy.onResponse(response(first, 302, SAME, "unsafe-url"));
        assertNull(policy.apply(request.newBuilder().url(SAME).build(), false).header("Referer"));
    }

    @Test public void originReductionSurvivesReturnToSourceAndPermissivePolicy() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        final var first = next(policy, request, CROSS, "strict-origin-when-cross-origin");
        assertEquals(ORIGIN, first.header("Referer"));
        policy.onResponse(response(first, 302, SAME, "unsafe-url"));
        final var returned = policy.apply(request.newBuilder().url(SAME).build(), false);
        assertEquals(ORIGIN, returned.header("Referer"));
        assertEquals(ORIGIN, next(policy, returned, CROSS, "unsafe-url").header("Referer"));
    }

    @Test public void absentAndAmbiguousReferrersCannotBeCreatedByRedirectPolicy() {
        for (final String value : new String[]{null, "", "about:blank", "file:///private",
                "/relative", "https://source.purl.invalid/a https://other.purl.invalid/b",
                "https://source.purl.invalid/a,https://other.purl.invalid/b",
                "https://source.purl.invalid/valid,but-conservatively-rejected",
                "https:\\source.purl.invalid\\private", "https://source.purl.invalid/%invalid"}) {
            assertNull(String.valueOf(value), follow(value, SAME, "unsafe-url"));
        }
        final var request = request(SOURCE).newBuilder().addHeader("referer", SOURCE).build();
        final var policy = new RedirectReferrerPolicy();
        assertSame(request, policy.apply(request, true));
        assertNull(next(policy, request, SAME, "unsafe-url").header("Referer"));
    }

    @Test public void missingOrDuplicateFollowupHeaderCannotGainAuthorityFromStoredSource() {
        for (final boolean missing : new boolean[]{true, false}) {
            final var request = request(SOURCE);
            final var policy = new RedirectReferrerPolicy();
            policy.apply(request, true);
            policy.onResponse(response(request, 302, SAME, "unsafe-url"));
            final var builder = request.newBuilder().url(SAME);
            if (missing) builder.removeHeader("Referer");
            else builder.addHeader("referer", SOURCE);
            final var first = policy.apply(builder.build(), false);
            assertNull(first.header("Referer"));
            policy.onResponse(response(first, 302, CROSS, "unsafe-url"));
            assertNull(policy.apply(request.newBuilder().url(CROSS).build(), false).header("Referer"));
        }
    }

    @Test public void credentialsAndFragmentsAreRemovedAndLongReferrerBecomesOrigin() {
        assertEquals(SOURCE, follow("https://user:pass@source.purl.invalid/private/page?token=synthetic#secret",
                SAME, "unsafe-url"));
        final var longSource = ORIGIN + "x".repeat(4096);
        assertEquals(ORIGIN, follow(longSource, SAME, "unsafe-url"));
        assertEquals("https://[::1]:8443/private?q=1", follow("https://u:p@[::1]:8443/private?q=1#secret",
                CROSS, "unsafe-url"));
    }

    @Test public void originComparisonUsesReferrerSchemeHostAndEffectivePort() {
        assertEquals(SOURCE, follow(SOURCE, "https://SOURCE.PURL.INVALID:443/end", "same-origin"));
        assertNull(follow(SOURCE, "https://source.purl.invalid:444/end", "same-origin"));
        assertNull(follow(SOURCE, "https://child.source.purl.invalid/end", "same-origin"));
        assertNull(follow(SOURCE, "http://source.purl.invalid/end", "same-origin"));
        assertNull(follow(SOURCE, START, "same-origin"));
        assertEquals("http://source.purl.invalid/", follow("http://source.purl.invalid/private",
                SAME, "origin-when-cross-origin"));
    }

    @Test public void downgradeRulesAlsoProtectLocalhostWhileHttpSourcesRemainEligible() {
        for (final var policy : List.of("strict-origin", "strict-origin-when-cross-origin",
                "no-referrer-when-downgrade")) {
            assertNull(follow(SOURCE, "http://localhost/end", policy));
            assertNull(follow("https://localhost/private", "http://127.0.0.1/end", policy));
        }
        assertEquals("http://source.purl.invalid/", follow("http://source.purl.invalid/private",
                DOWNGRADE, "strict-origin"));
    }

    @Test public void retriesAndFinalResponsesDoNotCreateRedirectsOrOverridePolicy() {
        for (final int code : new int[]{200, 304, 305, 401, 407, 408, 421, 500, 503}) {
            final var request = request(SOURCE);
            final var policy = new RedirectReferrerPolicy();
            policy.apply(request, true);
            policy.onResponse(response(request, code, START, "no-referrer"));
            assertSame(request, policy.apply(request, false));
            // The ignored response policy must not affect a subsequent real redirect.
            assertEquals(SOURCE, next(policy, request, CROSS).header("Referer"));
        }
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        assertSame(request, policy.apply(request, false)); // Network failure: no response.
    }

    @Test public void retryAfterRedirectRetainsFilteredHeaderWithoutApplyingResponsePolicy() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        final var first = next(policy, request, CROSS, "strict-origin-when-cross-origin");
        policy.onResponse(response(first, 503, CROSS, "unsafe-url"));
        final var retry = policy.apply(request.newBuilder().url(CROSS).build(), false);
        assertEquals(ORIGIN, retry.header("Referer"));
        assertNull(next(policy, retry, DOWNGRADE).header("Referer"));
    }

    @Test public void onlyResolvedRedirectTargetsApplyPendingPolicy() {
        final var request = request(SOURCE);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        policy.onResponse(response(request, 302, "ftp://unsupported.invalid/file", "no-referrer"));
        assertSame(request, policy.apply(request, false));
        policy.onResponse(response(request, 302, null, "no-referrer"));
        assertSame(request, policy.apply(request, false));
        policy.onResponse(response(request, 302, CROSS, "no-referrer"));
        assertSame(request, policy.apply(request, false));
        assertEquals(SOURCE, next(policy, request, CROSS).header("Referer"));
        policy.onResponse(response(request, 302, "/relative", "no-referrer"));
        assertNull(policy.apply(request.newBuilder().url("https://redirect.purl.invalid/relative").build(), false)
                .header("Referer"));
    }

    @Test public void locationFragmentDoesNotPreventApplyingRedirectPolicy() {
        for (final var nextTarget : List.of(CROSS, CROSS + "#section")) {
            final var request = request(SOURCE);
            final var policy = new RedirectReferrerPolicy();
            policy.apply(request, true);
            policy.onResponse(response(request, 302, CROSS + "#section", "no-referrer"));
            assertNull(policy.apply(request.newBuilder().url(nextTarget).build(), false).header("Referer"));
        }
    }

    @Test public void everyOkHttpRedirectCodeIsCoveredWithoutChangingBodyOrOtherHeaders() {
        final var body = RequestBody.create(MediaType.parse("text/plain"), "synthetic-body");
        for (final int code : new int[]{300, 301, 302, 303, 307, 308}) {
            final var request = request(SOURCE).newBuilder().post(body)
                    .header("Cookie", "fixture=1").header("Authorization", "synthetic")
                    .header("X-Fixture", "keep").build();
            final var policy = new RedirectReferrerPolicy();
            policy.apply(request, true);
            policy.onResponse(response(request, code, CROSS, "no-referrer"));
            final var result = policy.apply(request.newBuilder().url(CROSS).build(), false);
            assertNull(result.header("Referer"));
            assertEquals("POST", result.method());
            assertSame(body, result.body());
            assertEquals("fixture=1", result.header("Cookie"));
            assertEquals("synthetic", result.header("Authorization"));
            assertEquals("keep", result.header("X-Fixture"));
        }
    }

    private static Request request(final String referrer) {
        final var builder = new Request.Builder().url(START);
        if (referrer != null) builder.header("Referer", referrer);
        return builder.build();
    }

    private static String follow(final String source, final String target, final String... policies) {
        final var request = request(source);
        final var policy = new RedirectReferrerPolicy();
        policy.apply(request, true);
        return next(policy, request, target, policies).header("Referer");
    }

    private static Request next(final RedirectReferrerPolicy policy, final Request previous,
                                final String target, final String... policies) {
        policy.onResponse(response(previous, 302, target, policies));
        return policy.apply(previous.newBuilder().url(target).build(), false);
    }

    private static Response response(final Request request, final int code, final String target,
                                     final String... policies) {
        final var builder = new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("Synthetic response");
        if (target != null) builder.header("Location", target);
        for (final var policy : policies) builder.addHeader("Referrer-Policy", policy);
        return builder.build();
    }
}
