package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okio.Buffer;

public class RedirectCookieUtilsTest {
    private static final String ORIGINAL = "https://a.purl.invalid/private/start";

    @Test public void firstExchangeIsUnchangedWithoutLookupOrNotice() {
        final var original = new Request.Builder().url(ORIGINAL)
                .addHeader("Cookie", "first=1").addHeader("Cookie", "second=2").build();
        assertSame(original, RedirectCookieUtils.forHop(original, original, true,
                url -> { throw new AssertionError("Initial cookies must stay raw"); },
                () -> { throw new AssertionError("No initial notice"); }));
    }

    @Test public void originChangesStripAllCookiesWithoutLoadingDestinationCredentials() {
        final var original = request("private=1; sharedDomain=2");
        for (final var target : List.of("https://b.purl.invalid/end", "https://child.a.purl.invalid/end",
                "https://a.purl.invalid:444/end", "http://a.purl.invalid/private/end")) {
            final var notices = new AtomicInteger();
            final var result = RedirectCookieUtils.forHop(original,
                    original.newBuilder().url(target).build(), false,
                    url -> { throw new AssertionError("Cross-origin lookup would grant too much authority"); },
                    notices::incrementAndGet);
            assertTrue(result.headers("Cookie").isEmpty());
            assertEquals(1, notices.get());
        }
        final var http = new Request.Builder().url("http://a.purl.invalid/").header("Cookie", "a=1").build();
        assertNull(filter(http, ORIGINAL, "a=1", new AtomicInteger()).header("Cookie"));
    }

    @Test public void sameOriginKeepsOnlyExactOriginallyPresentTargetEligiblePairs() {
        final var notices = new AtomicInteger();
        final var result = filter(request("path=private; root=public; session=old"),
                "https://a.purl.invalid/public/end", "root=public; session=new; targetOnly=secret", notices);
        assertEquals("root=public", result.header("Cookie"));
        assertEquals(1, notices.get());
    }

    @Test public void defaultPortAndCanonicalHostRemainSameOrigin() {
        final var notices = new AtomicInteger();
        final var result = filter(request("a=1"), "https://A.PURL.INVALID:443/end", "a=1; extra=2", notices);
        assertEquals("a=1", result.header("Cookie"));
        assertEquals(0, notices.get());
    }

    @Test public void absentOriginalCookiesNeverAcquireAnyNorShowNotice() {
        for (final var original : List.of(new Request.Builder().url(ORIGINAL).build(),
                new Request.Builder().url(ORIGINAL).header("Cookie", " \t ").build())) {
            final var notices = new AtomicInteger();
            final var result = filter(original, "https://a.purl.invalid/admin", "session=secret", notices);
            assertNull(result.header("Cookie"));
            assertEquals(0, notices.get());
        }
    }

    @Test public void originalOrderValuesQuotesAndCountsSurviveIntersection() {
        final var original = new Request.Builder().url(ORIGINAL)
                .addHeader("Cookie", "sid=public; sid=private; duplicate=1; duplicate=1")
                .addHeader("cookie", "Case=A; case=a; token=YWJj==; empty=; quote=\"abc\"").build();
        final var notices = new AtomicInteger();
        final var result = filter(original, "https://a.purl.invalid/private/end",
                "quote=\"abc\"; empty=; token=YWJj==; case=a; Case=A; duplicate=1; sid=private", notices);
        assertEquals(List.of("sid=private; duplicate=1; Case=A; case=a; token=YWJj==; empty=; quote=\"abc\""),
                result.headers("Cookie"));
        assertEquals(1, notices.get());
        assertNull(filter(request("x=\"abc\""), ORIGINAL, "x=abc", new AtomicInteger()).header("Cookie"));
    }

    @Test public void unchangedOccurrencesDoNotNotifyDespiteHeaderFormattingChanges() {
        final var original = new Request.Builder().url(ORIGINAL)
                .addHeader("Cookie", "a=1").addHeader("Cookie", " b=2 ").build();
        final var notices = new AtomicInteger();
        assertEquals("a=1; b=2", filter(original, ORIGINAL, "b=2; a=1; new=3", notices).header("Cookie"));
        assertEquals(0, notices.get());
        for (final var formatting : List.of("", " ", ";;;", "=", " ; \t ; ")) {
            assertNull(filter(request(formatting), ORIGINAL, "", notices).header("Cookie"));
            assertEquals(0, notices.get());
        }
    }

    @Test public void returningToOriginalRechecksRatherThanRestoringExpiredOrChangedCookies() {
        final var original = request("still=1; changed=old; expired=2");
        final var atB = filter(original, "https://b.purl.invalid/end", "b=secret", new AtomicInteger());
        assertNull(atB.header("Cookie"));
        final var notices = new AtomicInteger();
        final var returned = RedirectCookieUtils.forHop(original, atB.newBuilder().url(ORIGINAL).build(), false,
                url -> "still=1; changed=new; extra=3", notices::incrementAndGet);
        assertEquals("still=1", returned.header("Cookie"));
        assertEquals(1, notices.get());
    }

    @Test public void ambiguousSerializationDropsWholeHeaderWithoutSalvagingFragments() {
        for (final var malformed : List.of("x=\"a;b\"; good=1", "x=\"unterminated", "x=a\\b",
                "x=a,b", "a =1", "x=1;; good=1", "x=bad value", "x=ž")) {
            final var notices = new AtomicInteger();
            assertNull(filter(request("good=1"), ORIGINAL, malformed, notices).header("Cookie"));
            assertEquals(1, notices.get());
        }
        final var notices = new AtomicInteger();
        assertNull(filter(request("x=\"a;b\"; good=1"), ORIGINAL, "good=1", notices).header("Cookie"));
        assertEquals(1, notices.get());
    }

    @Test public void nullAndEmptyLookupRemoveNamedEmptyValueCookiesAndNotify() {
        for (final String target : new String[]{null, ""}) {
            final var notices = new AtomicInteger();
            assertNull(filter(request("named="), ORIGINAL, target, notices).header("Cookie"));
            assertEquals(1, notices.get());
        }
    }

    @Test public void methodBodyAndOtherHeadersArePreserved() throws Exception {
        final var body = RequestBody.create(MediaType.parse("text/plain; charset=utf-8"), "body=žluťoučký");
        final var original = request("old=1").newBuilder().post(body)
                .header("Authorization", "fixture").header("X-Fixture", "value").build();
        final var result = filter(original, "https://a.purl.invalid/private/end", "old=1", new AtomicInteger());
        assertEquals("POST", result.method());
        assertSame(body, result.body());
        final var bytes = new Buffer();
        result.body().writeTo(bytes);
        assertEquals("body=žluťoučký", bytes.readUtf8());
        assertEquals("fixture", result.header("Authorization"));
        assertEquals("value", result.header("X-Fixture"));
    }

    @Test public void cookieLookupFailureDoesNotProduceStaleRequest() {
        final var original = request("secret=1");
        try {
            RedirectCookieUtils.forHop(original, original, false,
                    url -> { throw new IllegalStateException("fixture unavailable"); }, () -> { });
            fail("A failed lookup must not return inherited cookies");
        } catch (IllegalStateException expected) {
            assertEquals("fixture unavailable", expected.getMessage());
        }
    }

    private static Request request(final String cookie) {
        return new Request.Builder().url(ORIGINAL).header("Cookie", cookie).build();
    }
    private static Request filter(final Request original, final String target, final String eligible,
                                  final AtomicInteger notices) {
        return RedirectCookieUtils.forHop(original, original.newBuilder().url(target).build(), false,
                url -> eligible, notices::incrementAndGet);
    }
}
