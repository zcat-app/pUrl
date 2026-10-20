package crypto.crab.app.purl.utils;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Test-only cookie seam; actual traversal, guards, pool and Call remain production code. */
public final class RedirectTimingCallFixture {
    private RedirectTimingCallFixture() { }
    public static Call create(OkHttpClient client, Request request, RedirectCookieUtils.Admission admission,
                              RedirectCookieUtils.HopGuard guard) {
        return RedirectCookieUtils.createCall(client, request, true, () -> { }, () -> { }, admission, guard,
                new RedirectCookieUtils.CookieAccess() {
                    public String get(String url) { return null; }
                    public boolean store(String url, String header, long deadline) { throw new AssertionError("No fixture cookies"); }
                }, RedirectCookieUtils.RedirectPolicy.ADMITTED_HTTP_HTTPS);
    }
}
