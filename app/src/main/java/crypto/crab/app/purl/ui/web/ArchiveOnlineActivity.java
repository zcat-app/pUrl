package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.ViewerDestination;

/** Non-exported, fixed-route viewer. Only a current process-local confirmation authorizes startup GET. */
public final class ArchiveOnlineActivity extends WebActivity {
    private static final String ROUTE = "crypto.crab.app.purl.archive.ROUTE_TOR";
    private static final String RECEIPT = "crypto.crab.app.purl.archive.LAUNCH_RECEIPT";
    private static final int LIMIT = 16;
    private static final long TTL = 30_000;
    private static final Map<String, Grant> grants = new HashMap<>();
    private static final Handler expiry = new Handler(Looper.getMainLooper());
    private static final Runnable expiration = ArchiveOnlineActivity::expire;
    private Grant grant;
    private boolean recreation;
    private static final class Grant {
        final String destination;
        final boolean tor;
        final TorController.ReadyRoute transport;
        final long expires = SystemClock.uptimeMillis() + TTL;
        Grant(String destination, boolean tor, TorController.ReadyRoute transport) {
            this.destination = destination; this.tor = tor; this.transport = transport;
        }
        boolean current() { return SystemClock.uptimeMillis() < expires && (!tor || transport != null && transport.isCurrent()); }
    }
    private static void mainThread() { if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Main thread required"); }
    private static void expire() {
        mainThread();
        long next = Long.MAX_VALUE;
        Iterator<Grant> entries = grants.values().iterator();
        while (entries.hasNext()) {
            Grant value = entries.next();
            if (!value.current()) entries.remove(); else next = Math.min(next, value.expires);
        }
        expiry.removeCallbacks(expiration);
        if (next != Long.MAX_VALUE) expiry.postDelayed(expiration, Math.max(1, next - SystemClock.uptimeMillis()));
    }
    static Intent intent(Context context, String destination, boolean tor, TorController.ReadyRoute transport) throws IOException {
        mainThread(); expire();
        if (!ViewerDestination.classifyUrl(destination).permits(tor) || tor && (transport == null || !transport.isCurrent()))
            throw new IOException("Child destination or transport retired");
        if (grants.size() >= LIMIT) throw new IOException("Child confirmation capacity reached");
        final String token = UUID.randomUUID().toString();
        grants.put(token, new Grant(destination, tor, transport)); expire();
        return new Intent(context, ArchiveOnlineActivity.class).putExtra(URL_TO_LOAD_IN_WEBVIEW, destination)
                .putExtra(ROUTE, tor).putExtra(RECEIPT, token);
    }
    static Intent intent(Context context, String destination, boolean tor) {
        try { return intent(context, destination, tor, tor ? TorController.get(context.getApplicationContext()).requireReadyRoute() : null); }
        catch (IOException failure) { throw new IllegalStateException("Child route unavailable", failure); }
    }
    static void revoke(Intent intent) { mainThread(); grants.remove(intent.getStringExtra(RECEIPT)); expire(); }
    @Override protected boolean initialTorSelection() { return getIntent().getBooleanExtra(ROUTE, true); }
    @Override protected boolean initialEntryAllowed() { return recreation || grant != null && grant.current(); }
    @Override protected boolean initialNavigationAllowed() {
        return grant != null && grant.current();
    }
    @Override public void onCreate(Bundle state) {
        recreation = state != null;
        if (!recreation) {
            mainThread(); expire(); grant = grants.remove(getIntent().getStringExtra(RECEIPT)); expire();
            if (grant != null && (!grant.current() || grant.tor != getIntent().getBooleanExtra(ROUTE, true)
                    || !grant.destination.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW)))) grant = null;
        }
        super.onCreate(state);
        if (!getIntent().hasExtra(ROUTE) || !ViewerDestination.classifyUrl(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))
                .permits(getIntent().getBooleanExtra(ROUTE, true)) || !recreation && grant == null) finish();
    }
}
