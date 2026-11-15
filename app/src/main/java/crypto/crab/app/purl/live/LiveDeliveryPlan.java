package crypto.crab.app.purl.live;

import android.content.Context;
import android.os.Looper;

import java.io.IOException;

import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;

/** Immutable confirmation metadata. No source, scanner, quota, network or code authority. */
public final class LiveDeliveryPlan {
    public enum Direction { SEND, RECEIVE }
    public enum Route { DIRECT, TOR }
    public enum Content { SELECTED_POST, RAW_PAGE, GENERIC_FILE, NOT_YET_RECEIVED }
    static final long FILE_LIMIT = 16L * 1024 * 1024;
    interface ConfigurationSource { SharingServerConfig read() throws IOException; }

    private final SharingServerConfig servers;
    private final Direction direction;
    private final Route route;
    private final Content content;
    private final long bytes, contentGeneration;
    private final TorController.ReadyRoute tor;

    private LiveDeliveryPlan(SharingServerConfig servers, Direction direction, Route route,
            Content content, long bytes, long contentGeneration, TorController.ReadyRoute tor) throws IOException {
        if (servers == null || route == null) throw new IOException("Missing delivery configuration");
        servers.requireRoute(route == Route.TOR);
        if (route == Route.DIRECT && tor != null || route == Route.TOR && (tor == null || !tor.isCurrent()))
            throw new IOException("Delivery route unavailable");
        this.servers = servers; this.direction = direction; this.route = route;
        this.content = content; this.bytes = bytes; this.contentGeneration = contentGeneration; this.tor = tor;
    }
    public static LiveDeliveryPlan fromSavedSend(Context context, Content content, long bytes,
            long generation, Route route, TorController.ReadyRoute tor) throws IOException {
        offUi();
        return captureSend(() -> SharedPreferencesUtils.getSharingServerConfig(context.getApplicationContext()),
                content, bytes, generation, route, tor);
    }
    public static LiveDeliveryPlan fromSavedReceive(Context context, Route route,
            TorController.ReadyRoute tor) throws IOException {
        offUi();
        return captureReceive(() -> SharedPreferencesUtils.getSharingServerConfig(context.getApplicationContext()), route, tor);
    }
    static LiveDeliveryPlan captureSend(ConfigurationSource source, Content content, long bytes,
            long generation, Route route, TorController.ReadyRoute tor) throws IOException {
        if (source == null || content == null || content == Content.NOT_YET_RECEIVED
                || bytes < 0 || bytes == 0 && content != Content.GENERIC_FILE || bytes > (content==Content.GENERIC_FILE?LiveFilePolicy.MAX_BYTES:FILE_LIMIT) || generation <= 0) throw new IOException("Invalid source metadata");
        return new LiveDeliveryPlan(source.read(), Direction.SEND, route, content, bytes, generation, tor);
    }
    static LiveDeliveryPlan captureReceive(ConfigurationSource source, Route route,
            TorController.ReadyRoute tor) throws IOException {
        if (source == null) throw new IOException("Missing saved configuration");
        return new LiveDeliveryPlan(source.read(), Direction.RECEIVE, route, Content.NOT_YET_RECEIVED, -1, 0, tor);
    }
    private static void offUi() {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Delivery capture requires a worker");
    }
    public SharingServerConfig servers() { return servers; }
    public Direction direction() { return direction; }
    public Route route() { return route; }
    public Content content() { return content; }
    public long bytes() { return bytes; }
    public long contentGeneration() { return contentGeneration; }
    /** Exact production object, including its numeric endpoint, client and generation; never reconstructed. */
    public TorController.ReadyRoute torRoute() { return tor; }
    public boolean routeCurrent() { return route == Route.DIRECT || tor.isCurrent(); }
}
