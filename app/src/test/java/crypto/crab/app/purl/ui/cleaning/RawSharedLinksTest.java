package crypto.crab.app.purl.ui.cleaning;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

public class RawSharedLinksTest {
    @Test public void ordinaryEditorForStandaloneOrMissingLinks() {
        for (final var text : new String[]{null, "", "caption", "https://", "https://example.org",
                "\t\u00a0https://example.org/a?flag&b=#raw\n", "www.example.org",
                "prefixhttps://example.org", "ftp://example.org/?url=https://other.org",
                "Read https://-bad.org http://a..b https://a:70000 https://999.0.0.1"}) {
            assertEquals(text, List.of(), RawSharedLinks.candidates(text));
        }
    }

    @Test public void auditSharesAndRepeatsInMessageOrder() {
        final var video = "https://www.youtube.com/watch?v=abc&ref=x";
        final var one = "https://example.org/?ref=1";
        final var two = "https://example.com/";
        assertEquals(List.of(video), RawSharedLinks.candidates("Read this " + video));
        assertEquals(List.of(one, two), RawSharedLinks.candidates(one + " " + two));
        assertEquals(List.of(video, one, video), RawSharedLinks.candidates(
                video + "\u00a0" + one + "\n" + video + " caption"));
    }

    @Test public void unicodeNewlineAndAdjacentWrappersKeepSeparateChoices() {
        final var one = "https://one.example/?x=1";
        final var two = "https://two.example/";
        assertEquals(List.of(one), RawSharedLinks.candidates("Will this work?\u0085" + one));
        assertEquals(List.of(one, two), RawSharedLinks.candidates("(" + one + ")[" + two + "]"));
        assertEquals(List.of(), RawSharedLinks.candidates("Read https://one.example,https://two.example"));
        assertEquals(List.of(one + "," + two), RawSharedLinks.candidates("Read " + one + "," + two));
    }

    @Test public void spellingAndUnicodeAreNeverNormalized() {
        final var raw = "HtTpS://例子.测试/Čau🌐?k=%2f&k=%2F&flag&empty=#a?b=c";
        final var local = "http://[::1]:8080/a";
        assertEquals(List.of(raw, local), RawSharedLinks.candidates("例：" + raw + "\u202f" + local));
    }

    @Test public void explicitPairsAndAmbiguousPunctuation() {
        final var article = "https://example.org/a_(b)";
        final var quote = "https://example.org/it's";
        final var host = "https://example.org";
        final var data = "https://example.org/a)?q=.,!";
        assertEquals(List.of(article, quote, host, host, data), RawSharedLinks.candidates(
                "Read (" + article + "), '" + quote + "' «" + host + "»; " + host + ", " + data));
    }

    @Test public void literalAndEncodedDestinationsStayInsideTheOuterLink() {
        final var raw = "https://example.org/?next=https://other.org/a,http://third.org"
                + "&next=https%3A%2F%2Fexample.org#https://last.org";
        assertEquals(List.of(), RawSharedLinks.candidates(raw));
        assertEquals(List.of(raw), RawSharedLinks.candidates("See <" + raw + ">."));
    }

    @Test public void longInputsRetainTheLastOccurrenceAndAllNestedText() {
        final var raw = "https://example.org/?q=" + "https://nested.org/".repeat(5000);
        final var tail = "http://example.org";
        assertEquals(List.of(raw, tail), RawSharedLinks.candidates(
                "h".repeat(100000) + " " + raw + " " + tail));
    }
}
