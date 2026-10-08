package crypto.crab.app.purl;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import crypto.crab.app.purl.utils.BookmarkUrlValidator;

public class BookmarkUrlValidatorTest {
    @Test public void acceptsHttpDestinationsWithoutChangingIdentity() {
        for (final var url : new String[]{
                "https://example.invalid/p?q=%2f&q=2#frag?x=3", "HTTP://EXAMPLE.invalid:8080/",
                "http://localhost/", "https://127.0.0.1:65535/", "http://[::1]:80/",
                "https://[2001:db8::1]/", "https://žluťoučký.example/článek?q=č#část",
                "https://user:pass@example.invalid/", "https://example.invalid:000080/", "https://example.invalid./", "http://host:0/"
        }) assertTrue(url, BookmarkUrlValidator.isValid(url));
    }

    @Test public void rejectsMissingHostAndMalformedSyntaxWithoutRepair() {
        assertFalse(BookmarkUrlValidator.isValid(null));
        for (final var url : new String[]{
                "", "https://", "https:///path", "https:/example.invalid", "example.invalid/",
                "ftp://example.invalid/", "file:///tmp/a", "https://?q=1", "https://#part",
                " https://example.invalid/", "https://example.invalid/ ", "https://example.invalid/a\nb",
                "https://example.invalid/\u00a0", "https://example.invalid/%", "https://example.invalid/%xz",
                "https://example.invalid:/", "https://example.invalid:65536/", "https://host:-1/",
                "https://host:port/", "https://host:80:90/", "https://[::1/", "https://[xyz]/",
                "https://[::1]evil/", "https://999.1.1.1/", "https://1.2.3/", "https://a..b/",
                "https://-host/", "https://host_/", "https://%65xample.invalid/", "https://a@b@host/",
                "https://example.invalid/\ud800"
        }) assertFalse(url, BookmarkUrlValidator.isValid(url));
    }
}
