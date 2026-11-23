package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.Intent;
import android.content.ComponentName;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.ViewerDestination;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.nym.NymVisitActivity;

/** Non-exported, fixed-route viewer. Only a current process-local confirmation authorizes startup GET. */
public final class ArchiveOnlineActivity extends WebActivity {
    private static final String ROUTE = "crypto.crab.app.purl.archive.ROUTE_TOR";
    private static final String RECEIPT = "crypto.crab.app.purl.archive.LAUNCH_RECEIPT";
    private static final String I2P_ENTRY = "crypto.crab.app.purl.archive.I2P_ENTRY";
    private static final String NYM_ENTRY = "crypto.crab.app.purl.archive.NYM_ENTRY";
    private static final int LIMIT = 16;
    private static final long TTL = 30_000;
    private static final Map<String, Grant> grants = new HashMap<>();
    private static final Handler expiry = new Handler(Looper.getMainLooper());
    private static final Runnable expiration = ArchiveOnlineActivity::expire;
    private Grant grant;
    private boolean recreation;
    private static final class Grant {
        final String destination;
        final NativeRouteIdentity.Policy policy;
        final TorController.ReadyRoute transport;
        final ComponentName target;
        final long expires = SystemClock.uptimeMillis() + TTL;
        Grant(String destination, NativeRouteIdentity.Policy policy, TorController.ReadyRoute transport, ComponentName target) {
            this.destination = destination; this.policy = policy; this.transport = transport; this.target = target;
        }
        boolean current() { return SystemClock.uptimeMillis() < expires
                && (policy != NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION || transport != null && transport.isCurrent()); }
    }
    /** Consumed local entry only. Never a ready route, Start permission or pending GET.
     * Retained as an object through configuration change, never serialized. */
    public static final class PrivateEntry {
        private final String token, destination, key;
        private final ComponentName target;
        private PrivateEntry(String token, Grant grant, String key) {
            this.token = token; destination = grant.destination; target = grant.target; this.key = key;
        }
        public boolean matches(Intent intent) {
            return intent != null && target.equals(intent.getComponent()) && intent.getBooleanExtra(key, false)
                    && !intent.hasExtra(key.equals(I2P_ENTRY) ? NYM_ENTRY : I2P_ENTRY)
                    && !intent.hasExtra(ROUTE) && token.equals(intent.getStringExtra(RECEIPT))
                    && destination.equals(intent.getStringExtra(URL_TO_LOAD_IN_WEBVIEW));
        }
    }
    public static boolean isArchiveEntry(Intent intent) {
        return intent != null && (intent.hasExtra(RECEIPT) || intent.hasExtra(ROUTE) || hasPrivateEntry(intent));
    }
    private static boolean hasPrivateEntry(Intent intent) {
        return intent.hasExtra(I2P_ENTRY) || intent.hasExtra(NYM_ENTRY);
    }
    public static PrivateEntry consumeI2pEntry(Intent intent) {
        return consumePrivateEntry(intent, NativeRouteIdentity.Policy.I2P_ONLY, I2P_ENTRY);
    }
    public static PrivateEntry consumeNymEntry(Intent intent) {
        return consumePrivateEntry(intent, NativeRouteIdentity.Policy.NYM_HTTPS, NYM_ENTRY);
    }
    private static PrivateEntry consumePrivateEntry(Intent intent, NativeRouteIdentity.Policy policy, String key) {
        mainThread(); expire();
        final String token = intent == null ? null : intent.getStringExtra(RECEIPT);
        final Grant selected = grants.remove(token); expire();
        if (selected == null || !selected.current() || selected.policy != policy) return null;
        final var entry = new PrivateEntry(token, selected, key);
        return entry.matches(intent) ? entry : null;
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
        return intent(context, destination, tor ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP, transport);
    }
    static Intent intent(Context context, String destination, NativeRouteIdentity.Policy policy, TorController.ReadyRoute transport) throws IOException {
        mainThread(); expire();
        final boolean tor = policy == NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION;
        if (!ArchiveChildRoute.permits(destination, policy) || tor && (transport == null || !transport.isCurrent())
                || policy == NativeRouteIdentity.Policy.NYM_HTTPS && !NymVisitActivity.archiveEntryAvailable(context))
            throw new IOException("Child destination or transport retired");
        if (grants.size() >= LIMIT) throw new IOException("Child confirmation capacity reached");
        final String token = UUID.randomUUID().toString();
        final var target = switch (policy) {
            case I2P_ONLY -> I2pVisitActivity.class;
            case NYM_HTTPS -> NymVisitActivity.class;
            case DIRECT_HTTP, TOR_HTTP_AND_ONION -> ArchiveOnlineActivity.class;
        };
        final var intent = new Intent(context, target)
                .putExtra(URL_TO_LOAD_IN_WEBVIEW, destination).putExtra(RECEIPT, token);
        if (policy == NativeRouteIdentity.Policy.I2P_ONLY) intent.putExtra(I2P_ENTRY, true);
        else if (policy == NativeRouteIdentity.Policy.NYM_HTTPS) intent.putExtra(NYM_ENTRY, true);
        else intent.putExtra(ROUTE, tor);
        grants.put(token, new Grant(destination, policy, transport, intent.getComponent())); expire();
        return intent;
    }
    static Intent intent(Context context, String destination, boolean tor) {
        try { return intent(context, destination, tor, tor ? TorController.get(context.getApplicationContext()).requireReadyRoute() : null); }
        catch (IOException failure) { throw new IllegalStateException("Child route unavailable", failure); }
    }
    static void revoke(Intent intent) { mainThread(); grants.remove(intent.getStringExtra(RECEIPT)); expire(); }
    /** Presentation only: the header caption names the already-classified destination, as the confirmation did. Grants nothing. */
    static void captionDestination(View caption, Context context, String destination) {
        if (caption instanceof TextView overline && ViewerDestination.classifyUrl(destination).kind() != ViewerDestination.Kind.INVALID)
            overline.setText(DestinationLabels.destination(context, destination));
    }
    static void bindDestinationCaption(View root, Context context, String currentUrl) {
        final View caption = root.findViewById(R.id.label);
        captionDestination(caption, context, currentUrl);
        final TextView address = root.findViewById(R.id.web_url);
        address.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable text) {
                captionDestination(caption, context, ViewerUrlBreaks.canonicalOf(address));
            }
        });
    }
    @Override protected boolean initialTorSelection() { return getIntent().getBooleanExtra(ROUTE, true); }
    @Override protected boolean initialEntryAllowed() { return recreation || grant != null && grant.current(); }
    @Override protected boolean initialNavigationAllowed() {
        return grant != null && grant.current();
    }
    @Override public void onCreate(Bundle state) {
        recreation = state != null;
        if (!recreation) {
            mainThread(); expire(); grant = grants.remove(getIntent().getStringExtra(RECEIPT)); expire();
            if (grant != null && (!grant.current() || !grant.target.equals(getIntent().getComponent()) || hasPrivateEntry(getIntent())
                    || grant.policy != (getIntent().getBooleanExtra(ROUTE, true) ? NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION : NativeRouteIdentity.Policy.DIRECT_HTTP)
                    || !grant.destination.equals(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW)))) grant = null;
        }
        super.onCreate(state);
        bindDestinationCaption(findViewById(R.id.main), this, url);
        if (!getIntent().hasExtra(ROUTE) || hasPrivateEntry(getIntent()) || !ViewerDestination.classifyUrl(getIntent().getStringExtra(URL_TO_LOAD_IN_WEBVIEW))
                .permits(getIntent().getBooleanExtra(ROUTE, true)) || !recreation && grant == null) finish();
    }
}
