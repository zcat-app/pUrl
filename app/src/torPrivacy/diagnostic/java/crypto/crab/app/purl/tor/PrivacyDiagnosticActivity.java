package crypto.crab.app.purl.tor;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.webkit.SafeBrowsingResponse;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import crypto.crab.app.purl.utils.LanguageUtils;

/** Non-exported, opt-in debug diagnostic. This platform control has no pURL interceptor. */
public final class PrivacyDiagnosticActivity extends Activity {
    public static final String PUBLIC_MALWARE = "https://testsafebrowsing.appspot.com/s/malware.html";
    public static final String UI_MALWARE = "chrome://safe-browsing/match?type=malware";
    public volatile int initialized = -1, hits, lastThreat, errors, finished;
    public WebView webView;

    @Override protected void attachBaseContext(final Context base) {
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(base));
    }
    @Override public void onCreate(final Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        setContentView(webView);
        webView.getSettings().setJavaScriptEnabled(false);
        webView.getSettings().setSafeBrowsingEnabled(true);
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request,
                                                     final int threat, final SafeBrowsingResponse response) {
                hits++; lastThreat = threat;
                // Callback exists only on 27+, with an explicit guard for the app's minSdk 26.
                if (android.os.Build.VERSION.SDK_INT >= 27) response.backToSafety(false);
            }
            @Override public void onReceivedError(final WebView view, final WebResourceRequest request, final WebResourceError error) {
                if (request.isForMainFrame()) errors++;
            }
            @Override public void onPageFinished(final WebView view, final String url) { finished++; }
        });
        if (android.os.Build.VERSION.SDK_INT >= 27)
            WebView.startSafeBrowsing(this, success -> initialized = Boolean.TRUE.equals(success) ? 1 : 0);
        else initialized = 0;
    }
    public void begin(final String url, final boolean safe) {
        if (!PUBLIC_MALWARE.equals(url) && !UI_MALWARE.equals(url))
            throw new IllegalArgumentException("Only official safe fixture/control URLs");
        webView.stopLoading(); hits = 0; lastThreat = 0; errors = 0; finished = 0;
        webView.getSettings().setSafeBrowsingEnabled(safe);
        webView.loadUrl(url);
    }
    @Override protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            setContentView(new android.widget.FrameLayout(this));
            webView.destroy(); webView = null;
        }
        super.onDestroy();
    }
}
