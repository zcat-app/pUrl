package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Cookie;
import okhttp3.HttpUrl;
import okhttp3.Request;

public class SessionCookieTest {
    private static final String START = "https://a.purl.invalid/private/start";

    @Test public void issuedAuthorityAddsOnlyAcceptedValuesAndPreservesBrowserOrderAndCounts() {
        final var session = session("keep=1; keep=1; old=2");
        accept(session, START, "fresh=3; Path=/; Secure");
        final var used = new AtomicInteger();
        final var blocked = new AtomicInteger();
        assertEquals("fresh=3; old=2; keep=1; keep=1", hop(session, START,
                "destination=secret; fresh=3; old=2; keep=1; keep=1", blocked, used));
        assertEquals(0, blocked.get());
        assertEquals(1, used.get());
    }

    @Test public void replacementAndDeletionCannotResurrectOriginalValuesFromOtherScopes() {
        final var session = session("sid=old; untouched=1");
        accept(session, START, "sid=new; Path=/");
        assertEquals("sid=new; untouched=1", hop(session, START,
                "sid=old; sid=new; untouched=1", new AtomicInteger(), new AtomicInteger()));
        accept(session, START, "sid=; Path=/; Max-Age=0");
        assertEquals("untouched=1", hop(session, START,
                "sid=old; untouched=1", new AtomicInteger(), new AtomicInteger()));
    }

    @Test public void issuedCookiesNeedBothMetadataScopeAndActualStoreEligibility() {
        final var session = session(null);
        accept(session, START, "path=1; Path=/private; Secure");
        accept(session, START, "expired=1; Path=/; Max-Age=0");
        final var used = new AtomicInteger();
        assertNull(hop(session, "https://a.purl.invalid/public", "path=1; expired=1; extra=secret",
                new AtomicInteger(), used));
        assertNull(hop(session, START, "path=changed; expired=1", new AtomicInteger(), used));
        assertEquals(0, used.get());
        assertEquals("path=1", hop(session, START, "path=1; expired=1", new AtomicInteger(), used));
        assertEquals(1, used.get());
    }

    @Test public void duplicateNamesKeepDistinctPathsButReplacementUsesCookieIdentity() {
        final var session = session(null);
        accept(session, START, "sid=root; Path=/");
        accept(session, START, "sid=private; Path=/private");
        accept(session, START, "sid=replaced; Path=/private");
        assertEquals("sid=replaced; sid=root", hop(session, START,
                "sid=private; sid=replaced; sid=root; destination=secret", new AtomicInteger(), new AtomicInteger()));
        assertEquals("sid=root", hop(session, "https://a.purl.invalid/public", "sid=root; sid=replaced",
                new AtomicInteger(), new AtomicInteger()));
    }

    @Test public void crossOriginNeverLooksUpOrSendsIssuedCookiesAndReturningRechecksThem() {
        for (final var target : new String[]{"https://b.purl.invalid/end", "https://child.a.purl.invalid/end",
                "https://a.purl.invalid:444/end", "http://a.purl.invalid/end"}) {
            final var session = session(null);
            accept(session, START, "sid=issued; Path=/");
            final var blocked = new AtomicInteger();
            final var used = new AtomicInteger();
            assertEquals("sid=issued", hop(session, START, "sid=issued", blocked, used));
            final var result = session.forHop(new Request.Builder().url(target).header("Cookie", "sid=issued").build(),
                    false, url -> { throw new AssertionError("No destination lookup"); }, blocked::incrementAndGet,
                    used::incrementAndGet);
            assertNull(result.header("Cookie"));
            assertEquals(1, blocked.get());
            assertEquals(1, used.get());
            assertNull(hop(session, START, "sid=other; destination=secret", blocked, used));
            assertEquals(1, used.get());
        }
    }

    @Test public void malformedStoreSerializationDoesNotSalvageIssuedCookies() {
        final var session = session(null);
        accept(session, START, "fresh=1; Path=/");
        final var used = new AtomicInteger();
        assertNull(hop(session, START, "fresh=1; broken=\"a;b\"", new AtomicInteger(), used));
        assertEquals(0, used.get());
    }

    @Test public void cookieFirstIssuedForDestinationDoesNotGrantOtherDestinationValues() {
        final var session = session("root=original");
        accept(session, START, "newPath=issued; Path=/admin");
        assertEquals("root=original; newPath=issued", hop(session, "https://a.purl.invalid/admin/end",
                "root=original; preexisting=secret; newPath=issued", new AtomicInteger(), new AtomicInteger()));
    }

    @Test public void browserPathOrderWinsForNewMoreSpecificCookieWithSameName() {
        final var session = session("sid=old");
        accept(session, START, "sid=new; Path=/finish");
        assertEquals("sid=new; sid=old", hop(session, "https://a.purl.invalid/finish",
                "sid=new; sid=old; destination=secret", new AtomicInteger(), new AtomicInteger()));
    }

    @Test public void neverSentIssuedCookieDoesNotProduceBlockedNotice() {
        final var session = session(null);
        accept(session, START, "sid=issued; Path=/");
        final var blocked = new AtomicInteger();
        assertNull(hop(session, "https://b.purl.invalid/end", "sid=issued", blocked, new AtomicInteger()));
        assertEquals(0, blocked.get());
    }

    @Test public void duplicateScopedAttributesAndPartitionedCookiesAreNotParsedAsAuthority() {
        for (final var header : new String[]{"sid=1; Path=/private; Path=/", "sid=1; Path=/; pAtH=/x",
                "sid=1; Domain=a.purl.invalid; Domain=purl.invalid", "sid=1; Max-Age=0; Max-Age=600",
                "sid=1; Secure; Partitioned"}) {
            assertNull(RedirectCookieUtils.unambiguousCookie(HttpUrl.get(START), header));
        }
        assertNotNull(RedirectCookieUtils.unambiguousCookie(HttpUrl.get(START),
                "sid=1; Secure; HttpOnly; Path=/; SameSite=Lax"));
    }

    private static RedirectCookieUtils.Session session(final String original) {
        final var request = new Request.Builder().url(START);
        if (original != null) request.header("Cookie", original);
        return new RedirectCookieUtils.Session(request.build());
    }
    private static void accept(final RedirectCookieUtils.Session session, final String url, final String header) {
        final var cookie = Cookie.parse(HttpUrl.get(url), header);
        assertNotNull(cookie);
        session.accept(cookie, header.split(";", 2)[0]);
    }
    private static String hop(final RedirectCookieUtils.Session session, final String url, final String eligible,
                              final AtomicInteger blocked, final AtomicInteger used) {
        return session.forHop(new Request.Builder().url(url).build(), false, ignored -> eligible,
                blocked::incrementAndGet, used::incrementAndGet).header("Cookie");
    }
}
