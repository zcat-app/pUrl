package crypto.crab.app.purl.nym;

import android.content.Context;

import static org.junit.Assert.*;

/** Disposable package only. Install one selected preset through the real atomic storage path. */
public final class DirectDnsCandidate {
    private DirectDnsCandidate() { }

    public static WebDnsPreferences.Direct select(Context context, String input) {
        assertEquals("crypto.crab.app.purl.directdnscheck", context.getPackageName());
        var provider = switch (input) {
            case "quad9" -> NymRequesterPolicy.Provider.QUAD9_SECURE;
            case "cloudflare" -> NymRequesterPolicy.Provider.CLOUDFLARE_STANDARD;
            case "google" -> NymRequesterPolicy.Provider.GOOGLE_PUBLIC;
            default -> throw new AssertionError("Unknown qualification provider");
        };
        var store = WebDnsPreferences.from(context);
        var original = store.read();
        assertTrue(original.originalDefaults());
        assertNull(original.savedCustom());
        assertNull(original.requester());
        for (var candidate : NymRequesterPolicy.Provider.values()) {
            assertEquals(candidate == provider, new WebDnsPreferences.Choice(candidate, null).directAvailable());
        }
        var chosen = new WebDnsPreferences.Choice(provider, null);
        assertEquals(WebDnsPreferences.Result.SAVED, store.saveProvider(original, chosen));
        assertEquals(chosen, store.read());
        var direct = WebDnsPreferences.direct(context);
        assertTrue(direct.available());
        assertFalse(direct.original());
        assertEquals(provider.endpoint.host(), direct.host());
        assertArrayEquals(provider.bootstrap(), direct.bootstrap());
        assertTrue(WebDnsNames.permits("example.org"));
        assertFalse(WebDnsNames.permits("child.example.org"));
        assertFalse(WebDnsNames.permits("example.net"));
        return direct;
    }
}
