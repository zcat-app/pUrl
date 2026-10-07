package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Non-exported entry for one confirmed GET, with a route inherited from the archive viewer. */
public final class ArchiveOnlineActivity extends WebActivity {
    private static final String ROUTE = "crypto.crab.app.purl.archive.ROUTE_TOR";

    static Intent intent(Context context, String destination, boolean tor) {
        return new Intent(context, ArchiveOnlineActivity.class)
                .putExtra(URL_TO_LOAD_IN_WEBVIEW, destination).putExtra(ROUTE, tor);
    }

    @Override protected boolean initialTorSelection() {
        return getIntent().getBooleanExtra(ROUTE, true);
    }

    @Override protected boolean requiresFixedNativeRoute() { return true; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!getIntent().hasExtra(ROUTE)
                || ArchiveDocument.destination(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW), null) == null) {
            finish();
        }
    }
}
