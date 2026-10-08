package crypto.crab.app.purl.hiddenroutes;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import crypto.crab.app.purl.utils.LanguageUtils;

/** Opt-in native WebView control, deliberately without pURL's HTTP interceptor. */
public final class HiddenRouteDiagnosticActivity extends Activity {
    public static final String HOST = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaam2dqd.onion";
    public static final String DENIED = "denied.p045.i2p";
    public WebView webView;
    public volatile int errors;
    public static volatile boolean destroyed;

    @Override protected void attachBaseContext(final Context base) {
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(base));
    }

    @Override public void onCreate(final Bundle savedState) {
        super.onCreate(savedState);
        destroyed = false;
        webView = new WebView(this);
        setContentView(webView);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setSafeBrowsingEnabled(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(final WebView view, final WebResourceRequest request,
                                                   final WebResourceError error) {
                if (request.isForMainFrame()) errors++;
            }
        });
    }

    public void loadFixture(final int port, final String path) {
        if (port < 1 || port > 65535 || !("/page".equals(path) || "/redirect".equals(path)))
            throw new IllegalArgumentException("Only bounded synthetic fixture navigation");
        webView.loadUrl("http://" + HOST + ":" + port + path);
    }

    @Override protected void onDestroy() {
        if (webView != null) {
            webView.setNetworkAvailable(false);
            webView.stopLoading();
            setContentView(new android.widget.FrameLayout(this));
            webView.destroy(); webView = null;
        }
        destroyed = true;
        super.onDestroy();
    }
}
