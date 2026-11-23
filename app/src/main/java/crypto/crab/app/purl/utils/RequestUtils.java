package crypto.crab.app.purl.utils;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import crypto.crab.app.purl.R;

import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.i2p.I2pVisitActivity;


/**
 * Util class for opening app links.
 */
public final class RequestUtils {

    //contact links
    public static final String WEBSITE_URL = "https://cryptocrab.wz.cz/";
    public static final String TWITTER_URL = "https://twitter.com/zCat_App";

    // app adds
    public static final String ZCAT_URL = "https://play.google.com/store/apps/details?id=crypto.crab.app.zcat";
    public static final String BTC_MAXI_URL = "https://play.google.com/store/apps/details?id=crypto.crab.app.btc.maxi";
    public static final String TAPROT_URL = "https://play.google.com/store/apps/details?id=org.jarvis.squad.taprot";
    public static final String WITCHER_URL = "https://play.google.com/store/apps/details?id=org.jarvis.squad.witcherapp";
    public static final String DEFI_URL = "https://play.google.com/store/apps/details?id=crypto.crab.app.defioverview";
    public static final String SYMBOL_SWAP_URL = "https://play.google.com/store/apps/details?id=crypto.crab.app.symbolswap";


    /**
     * Classify the destination before routing. Ordinary Tor-off visits use an explicit external
     * browser (with Custom Tab extras where supported), with the in-app viewer as fallback.
     *
     * @param context
     * @param url
     * @param enabledTor
     */
    public static void websiteVisitRequest(final Context context, final String url, final boolean enabledTor) {
        final var destination = ViewerDestination.classifyUrl(url);
        if (destination.kind() == ViewerDestination.Kind.UNSUPPORTED_I2P) {
            final var intent = viewerIntent(context, url);
            intent.addFlags(FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return;
        }
        if (destination.kind() == ViewerDestination.Kind.INVALID) {
            Toast.makeText(context, R.string.destination_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        if (enabledTor || destination.kind() == ViewerDestination.Kind.ONION) {
            openWebView(context, url, enabledTor);
        }
        else {
            try{
                final var intent = ExternalBrowserUtils.createIntent(context, Uri.parse(url));
                if (intent != null) {
                    context.startActivity(intent);
                    return;
                }
            }
            catch(Exception e) {
                // An external browser can disappear or refuse the launch after discovery.
            }
            openWebView(context, url, enabledTor);
        }
    }

    /**
     * Common approach to open the URL in the WebActivity
     *
     * @param context
     * @param url
     */
    private static void openWebView(final Context context, final String url, final boolean ordinaryTor) {
        // Preserve the caller's selected route even when it differs from the saved default.
        Intent i = viewerIntent(context, url, ordinaryTor);
        i.setFlags(FLAG_ACTIVITY_NEW_TASK);
        i.putExtra(URL_TO_LOAD_IN_WEBVIEW, url);
        context.startActivity(i);
    }

    /** Local actual-host dispatch for explicit in-app visits, including bookmarks and preview.
     * Creating an Intent grants no Start/Load authority and has no network effects.
     */
    public static Intent viewerIntent(final Context context, final String url) {
        final var i2p = ViewerDestination.classifyUrl(url).kind() == ViewerDestination.Kind.UNSUPPORTED_I2P;
        return new Intent(context, i2p ? I2pVisitActivity.class : WebActivity.class)
                .putExtra(URL_TO_LOAD_IN_WEBVIEW, url);
    }

    public static Intent viewerIntent(final Context context, final String url, final boolean ordinaryTor) {
        if (ViewerDestination.classifyUrl(url).kind() != ViewerDestination.Kind.ORDINARY) return viewerIntent(context, url);
        return new Intent(context, crypto.crab.app.purl.ui.web.ExplicitVisitActivity.class)
                .putExtra(URL_TO_LOAD_IN_WEBVIEW, url)
                .putExtra(crypto.crab.app.purl.ui.web.ExplicitVisitActivity.WITH_TOR, ordinaryTor);
    }

    /** Explicit in-app Nym entry. The fixed viewer owns destination refusal and both consent actions. */
    public static Intent nymViewerIntent(final Context context, final String url) {
        return new Intent(context, crypto.crab.app.purl.nym.NymVisitActivity.class)
                .putExtra(URL_TO_LOAD_IN_WEBVIEW, url);
    }

    private RequestUtils() {
        //private
    }
}
