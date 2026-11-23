package crypto.crab.app.purl.nymprobe;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import org.json.JSONArray;
import org.json.JSONObject;

/** Captures one original default Network. Availability never opens admission or starts work. */
final class PhoneNetworkWatch implements AutoCloseable {
    final CountDownLatch lost;
    private final PhoneDefaultOwner owner;
    private final PhoneNetworkSelection selected;
    private final ConnectivityManager cm;
    private final Network original;
    private final PhoneEpisode episode;
    private final java.util.concurrent.ConcurrentLinkedQueue<JSONObject> events=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network network) { event(owner.available(network)?"default-replaced":"available",network); }
        @Override public void onLost(Network network) {
            if(owner.disconnected(network)) {
                event("original-lost",network);
            } else event("other-lost",network);
        }
    };
    PhoneNetworkWatch(Context context,PhoneEpisode episode,PhoneNetworkSelection selected) throws IOException {
        this.selected=selected;
        cm=context.getSystemService(ConnectivityManager.class);this.episode=episode;original=cm.getActiveNetwork();
        if(original==null)throw new IOException("No original default Network");
        owner=new PhoneDefaultOwner(original,episode);lost=owner.lost;
        cm.registerDefaultNetworkCallback(callback,new Handler(Looper.getMainLooper()));
        owner.registered(cm.getActiveNetwork());
    }
    private void event(String kind,Network network) {
        if(owner.closed())return;
        if(events.size()>=64) { episode.invalidate("NETWORK_EVENT_OVERFLOW");lost.countDown();return; }
        try { events.add(new JSONObject().put("event",kind).put("network",network.toString()).put("atMs",SystemClock.elapsedRealtime())); }
        catch(Exception ignored) {}
    }
    JSONArray snapshot() { return new JSONArray(new java.util.ArrayList<>(events)); }
    boolean selectedCurrent() {
        Network current=cm.getActiveNetwork();
        var caps=current==null?null:cm.getNetworkCapabilities(current);
        return !owner.closed() && original.toString().equals(selected.network) && caps!=null
                && selected.matches(current.toString(),caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI),
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN),caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED));
    }
    void requireSelected() throws IOException {
        if(!selectedCurrent()) {
            episode.invalidate("SELECTED_NETWORK_CHANGED");lost.countDown();
            throw new IOException("Selected Network/conditions changed before admission");
        }
    }
    String expected() { return original.toString(); }
    void controlledReplacement() throws Exception {
        owner.available(new Object());
        events.add(new JSONObject().put("event","default-replaced").put("network","controlled-replacement")
                .put("controlled",true).put("atMs",SystemClock.elapsedRealtime()));
    }
    @Override public void close() { if(owner.close())cm.unregisterNetworkCallback(callback); }
}
