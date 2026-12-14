package crypto.crab.app.purl.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Adversarial host recognition through the public parser/rebuilder entry point. */
public class KnownSiteRulesTest {
    private static final String[][] SITES = {
            {"youtube.com", "v"}, {"youtu.be", "v"}, {"alltheinternet.com", "q"},
            {"search.aol.com", "q"}, {"archive.org", "query"}, {"ask.com", "q"},
            {"baidu.com", "wd"}, {"base-search.net", "lookfor"}, {"bing.com", "q"},
            {"search.brave.com", "q"}, {"search.centrum.cz", "q"}, {"dogpile.com", "q"},
            {"duckduckgo.com", "q"}, {"ecosia.org", "q"}, {"egerin.com", "s"},
            {"fireball.com", "q"}, {"search.goo.ne.jp", "MT"}, {"google.com", "q"},
            {"search.lycos.com", "q"}, {"mojeek.com", "q"}, {"search.naver.com", "query"},
            {"search.daum.net", "q"}, {"qwant.com", "q"}, {"rambler.ru", "query"},
            {"search.seznam.cz", "q"}, {"sogou.com", "query"}, {"swisscows.com", "query"},
            {"yandex.ru", "text"}, {"search.yahoo.com", "p"}, {"youdao.com", "word"},
            {"yep.com", "p"}, {"webcrawler.com", "q"}, {"wolframalpha.com", "i"}
    };

    @Test
    public void everyExistingProviderKeepsItsExistingParameterOnItsActualHost() {
        for (final var site : SITES) {
            assertKept("https://" + site[0] + "/search", site[1]);
            assertKept("http://www." + site[0] + "/search", site[1]);
        }
    }

    @Test
    public void providerNamesInOtherHostsCredentialsAndPathsNeverSelectRules() {
        for (final var site : SITES) {
            final var host = site[0];
            final var key = site[1];
            for (final var base : new String[]{
                    "https://www." + host + ".evil.example/p",
                    "https://evil" + host + "/p",
                    "https://www." + host + "@evil.example/p",
                    "https://user:www." + host + "@evil.example/p",
                    "https://evil.example/www." + host,
                    "https://evil.example/https://www." + host + "/search",
                    "https://evil.example/encoded%2Fwww." + host}) {
                assertDropped(base, key);
            }
        }
    }

    @Test
    public void queryAndFragmentLookalikesDoNotSelectRules() {
        final var base = "https://example.org/search";
        assertEquals(base, clean(base + "?next=https://www.youtube.com/watch&v=fixture"));
        assertEquals(base + "#https://www.google.com/search?q=fixture",
                clean(base + "?q=fixture#https://www.google.com/search?q=fixture"));
    }

    @Test
    public void actualHostWinsOverAnotherProviderInCredentialsOrPath() {
        final var base = "https://www.youtube.com@www.google.com/youtube.com";
        assertEquals(base + "?q=words", clean(base + "?v=video&q=words&utm=x"));
        assertKept("https://user:password@www.youtube.com:8443/watch", "v");
    }

    @Test
    public void caseSubdomainsAndTrailingDnsDotUseTheSameRuleWithoutRewritingInput() {
        assertKept("HtTpS://M.YouTube.CoM.:443/watch", "v");
        assertKept("HTTP://UK.SEARCH.YAHOO.COM:8080/search", "p");
        assertKept("https://m.search.naver.com/search.naver", "query");
    }

    @Test
    public void publishedCountryDomainsRetainTheirExistingDefaults() {
        for (final var host : new String[]{"www.google.cz", "google.co.uk", "www.google.co.jp",
                "www.google.com.au", "google.cat", "google.co.za", "www.google.com.br",
                "mojeek.co.uk", "www.mojeek.de", "mojeek.fr", "www.qwant.fr", "www.qwant.ch",
                "www.qwant.de", "www.qwant.re", "www.qwant.bzh", "www.qwant.corsica", "www.qwant.eus",
                "www.qwant.net"}) {
            assertKept("https://" + host + "/search", "q");
        }
        for (final var host : new String[]{"yandex.com", "yandex.by", "yandex.kz", "yandex.com.tr",
                "yandex.uz", "yandex.ua", "yandex.co.il", "yandex.com.am", "yandex.com.ge"}) {
            assertKept("https://" + host + "/search/", "text");
        }
        for (final var host : new String[]{"search.yahoo.co.jp", "search.yahoo.co.uk", "search.yahoo.de",
                "search.yahoo.fr", "search.yahoo.it", "search.yahoo.ca", "search.yahoo.com.au",
                "search.yahoo.co.in", "search.yahoo.com.hk", "search.yahoo.com.tw", "search.yahoo.co.nz"}) {
            assertKept("https://" + host + "/search", "p");
        }
    }

    @Test
    public void unknownCountryLikeDomainsAndSearchSiblingsDoNotInheritRules() {
        for (final var host : new String[]{"www.google.example", "www.google.co.example",
                "www.google.com.example", "www.baidu.example", "www.sogou.example",
                "www.qwant.example", "www.mojeek.example", "yandex.example",
                "search.yahoo.example", "search.lycos.example", "search.naver.example",
                "search.seznam.example", "seznam.cz", "naver.com", "yahoo.com",
                "aol.com", "brave.com", "centrum.cz", "lycos.com", "daum.net"}) {
            final var base = "https://" + host + "/search";
            assertEquals(base, clean(base + "?q=fixture&wd=fixture&query=fixture&p=fixture&text=fixture"));
        }
    }

    @Test
    public void malformedPartialNonHttpAndEncodedHostsHaveNoAutomaticDefaults() {
        for (final var base : new String[]{"//www.youtube.com/watch", "www.youtube.com/watch",
                "https:www.youtube.com/watch", "http:///www.youtube.com/watch",
                "ftp://www.youtube.com/watch", "file://www.youtube.com/watch",
                "javascript://www.youtube.com/watch", "https://www.youtube.com:bad/watch",
                "https://www.youtube.com:65536/watch", "https://www.youtube.com:-1/watch",
                "https://invalid host/www.youtube.com", "https://www.youtube.com../watch",
                "https://www%2eyoutube.com/watch", "https://%77ww.youtube.com/watch",
                "https://www.youtube.com%2eevil.example/watch",
                "https://www.youtube.com%40evil.example/watch",
                "https://www.youtube.com\\@evil.example/watch",
                "https://www.youtube.com@evil.example@evil.example/watch",
                "https://www.youtubе.com/watch", // Cyrillic е, not ASCII e.
                "https://[::1]/www.youtube.com", "https://127.0.0.1/www.youtube.com"}) {
            assertDropped(base, "v");
        }
    }

    @Test
    public void defaultsKeepOnlyFirstExactRawOccurrenceAndNeverOverwriteManualChoices() {
        final var base = "https://www.youtube.com/watch";
        final var parsed = ParseURLUtils.parseURLWithParams(base
                + "?%76=encoded&V=uppercase&v=a%26b+z&v=second&v&empty=#section");
        assertEquals(6, parsed.parameters.size());
        assertFalse(parsed.parameters.get(0).shouldBeAdded);
        assertFalse(parsed.parameters.get(1).shouldBeAdded);
        assertTrue(parsed.parameters.get(2).shouldBeAdded);
        assertFalse(parsed.parameters.get(3).shouldBeAdded);
        assertFalse(parsed.parameters.get(4).shouldBeAdded);
        assertEquals(base + "?v=a%26b+z#section", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(2).shouldBeAdded = false;
        assertEquals(base + "#section", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(3).shouldBeAdded = true;
        parsed.parameters.get(4).shouldBeAdded = true;
        parsed.parameters.get(5).shouldBeAdded = true;
        assertEquals(base + "?v=second&v&empty=#section", ParseURLUtils.rebuildURL(parsed));
        assertEquals(base + "?v=second&v&empty=#section", ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void knownDefaultsSkipEmptyAndValuelessDuplicates() {
        assertEquals("https://youtube.com/watch?v=second", clean("https://youtube.com/watch?v&v=second"));
        assertEquals("https://youtube.com/watch?v=second", clean("https://youtube.com/watch?v=&v=second"));
    }

    @Test
    public void youtubePreservesOpaqueVideoAndFirstValidExtrasInRawOrder() {
        final var base = "https://www.youtube.com/watch";
        assertEquals(base + "?v=abc&list=xyz&t=90", clean(base + "?v=abc&list=xyz&t=90"));
        final var input = base + "?t=bad&list=bad%2Fid&v=&t=%39%30&v=a%26b+z&list=PL%2Dx_1"
                + "&v=other&t=60&list=other&si=ref#t=45";
        final var parsed = ParseURLUtils.parseURLWithParams(input);
        assertEquals(base + "?t=%39%30&v=a%26b+z&list=PL%2Dx_1#t=45", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.forEach(p -> p.shouldBeAdded = false);
        assertEquals(base + "#t=45", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.forEach(p -> p.shouldBeAdded = true);
        assertEquals(input, ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void youtubeExtrasRequireARecognizedTarget() {
        final var playlist = "https://music.youtube.com/playlist";
        assertEquals(playlist + "?list=PL_a-1&t=1m30s", clean(playlist + "?list=PL_a-1&t=1m30s&index=4"));
        assertEquals(playlist, clean(playlist + "?list=bad+id&t=90"));
        final var shortLink = "https://youtu.be/AbC_9-x";
        assertEquals(shortLink + "?t=2h3m4s&list=X", clean(shortLink + "?t=2h3m4s&list=X&si=ref"));
        for (final var base : new String[]{"https://youtube.com/watch", "https://youtube.com/search",
                "https://youtube.com/watch/other", "https://youtube.com.evil.example/watch",
                "https://youtube.com@evil.example/watch", "https://youtu.be/", "https://youtu.be/a/b",
                "https://youtu.be.evil.example/a"}) {
            assertEquals(base, clean(base + "?v&v=&list=PL_a&t=90"));
        }
        assertEquals("https://youtube.com/search?v=legacy",
                clean("https://youtube.com/search?v=legacy&list=PL_a&t=90"));
    }

    @Test
    public void youtubeRejectsMalformedExtrasWithoutChangingExistingVideo() {
        final var video = "https://youtube.com/watch?v=abc";
        for (final var invalid : new String[]{"t=-1", "t=3.5", "t=5s1m", "t=h", "t=%ZZ", "t=%2530",
                "list=%", "list=", "list=X%26Y", "list=one+two", "T=90", "%74=90", "start=90"}) {
            assertEquals(video, clean(video + "&" + invalid));
        }
        for (final var time : new String[]{"0", "90s", "1m", "2h", "1h5s", "1h2m3s"}) {
            assertEquals(video + "&t=" + time, clean(video + "&t=" + time));
        }
    }

    @Test
    public void knownSearchKeysPreferFirstNonemptyRawValue() {
        final var base = "https://www.google.com/search";
        assertEquals(base + "?q=", clean(base + "?q="));
        assertEquals(base + "?q=a%26b+c", clean(base + "?q&q=&Q=wrong&q=a%26b+c&q=last"));
    }

    @Test
    public void mapsSearchRequiresThePairAndPreservesOrderAndManualOverrides() {
        final var base = "https://www.google.com/maps/search/";
        assertEquals(base + "?api=1&query=Prague", clean(base + "?api=1&query=Prague"));
        final var input = base + "?query=&api=2&query=A%26B+C&api=1&api=1&query=D&utm=x#query=X";
        final var parsed = ParseURLUtils.parseURLWithParams(input);
        assertEquals(base + "?query=A%26B+C&api=1#query=X", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.forEach(p -> p.shouldBeAdded = false);
        assertEquals(base + "#query=X", ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.forEach(p -> p.shouldBeAdded = true);
        assertEquals(input, ParseURLUtils.rebuildURL(parsed));
    }

    @Test
    public void mapsSearchRequiresActualHostPathAndExactKeys() {
        final var base = "https://google.com/maps/search";
        assertEquals(base + "?query=X&api=1", clean(base + "?query=X&api=1"));
        for (final var query : new String[]{"api=1", "query=X", "api=1&query=", "api=1&query",
                "api=01&query=X", "API=1&query=X", "api=1&%71uery=X"}) {
            assertEquals(base, clean(base + "?" + query));
        }
        for (final var other : new String[]{"https://google.com.evil.example/maps/search/",
                "https://google.com@evil.example/maps/search/", "https://google.com/maps/search/other",
                "https://google.com/maps%2Fsearch/", "https://google.com/search"}) {
            assertEquals(other, clean(other + "?api=1&query=X"));
        }
    }

    @Test
    public void novinkyFragmentRulesStaySeparateFromKnownQueryDefaults() {
        final var base = "https://www.novinky.cz/www.google.com/search";
        final var parsed = ParseURLUtils.parseURLWithParams(base + "?q=query#q=fragment&dop_id=123");
        assertEquals(base, ParseURLUtils.rebuildURL(parsed));
        parsed.parameters.get(0).shouldBeAdded = true;
        parsed.parameters.get(1).shouldBeAdded = true;
        assertEquals(base + "?q=query#q=fragment", ParseURLUtils.rebuildURL(parsed));
        assertEquals("https://youtube.com/watch?v=fixture#v=fragment",
                clean("https://youtube.com/watch?v=fixture#v=fragment"));
    }

    private static void assertKept(final String base, final String key) {
        assertEquals(base, base + "?" + key + "=fixture%26raw+value",
                clean(base + "?utm_source=tracker&" + key + "=fixture%26raw+value"));
    }

    private static void assertDropped(final String base, final String key) {
        assertEquals(base, base, clean(base + "?" + key + "=fixture&utm_source=tracker"));
    }

    private static String clean(final String input) {
        return ParseURLUtils.rebuildURL(ParseURLUtils.parseURLWithParams(input));
    }
}
