package crypto.crab.app.purl.nymprobe;

import android.os.SystemClock;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.ConnectionPool;
import okhttp3.EventListener;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okio.BufferedSource;
import org.json.JSONArray;
import org.json.JSONObject;

final class ProbeRequests {
    interface Hooks {
        void register(Call call) throws IOException;
        void headersSent(Call call);
    }
    private ProbeRequests() {}
    static JSONObject fetch(HttpUrl endpoint, Proxy proxy, String phase, int seconds,
            JSONArray requests, Runnable checkpoint) throws Exception {
        return fetch(endpoint, proxy, phase, seconds, requests, checkpoint, null);
    }
    static JSONObject fetch(HttpUrl endpoint, Proxy proxy, String phase, int seconds,
            JSONArray requests, Runnable checkpoint, Hooks hooks) throws Exception {
        String nonce = UUID.randomUUID().toString();
        JSONObject entry = new JSONObject();
        entry.put("phase", phase);
        entry.put("requestId", nonce);
        entry.put("proxy", proxy.type().name());
        entry.put("endpoint", endpoint.toString());
        requests.put(entry);
        checkpoint.run();
        JSONArray connects = new JSONArray();
        entry.put("connects", connects);
        JSONArray lookups = new JSONArray();
        entry.put("dnsLookups", lookups);
        ConnectionPool pool = new ConnectionPool(0, 1, TimeUnit.SECONDS);
        OkHttpClient client = new OkHttpClient.Builder()
                .proxy(proxy)
                .connectionPool(pool)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .connectTimeout(seconds, TimeUnit.SECONDS)
                .readTimeout(seconds, TimeUnit.SECONDS)
                .callTimeout(seconds, TimeUnit.SECONDS)
                .eventListener(new EventListener() {
                    @Override public void connectStart(Call call, InetSocketAddress address, Proxy route) {
                        connects.put(address + " via " + route.type());
                    }
                    @Override public void dnsStart(Call call, String domainName) {
                        lookups.put(domainName);
                    }
                    @Override public void requestHeadersEnd(Call call, Request request) {
                        if (hooks != null) hooks.headersSent(call);
                    }
                }).build();
        long started = SystemClock.elapsedRealtime();
        Request request = new Request.Builder()
                .url(endpoint.newBuilder().addQueryParameter("purl_probe_id", nonce).build())
                .header("X-Purl-Probe-Id", nonce)
                .header("Cache-Control", "no-cache, no-store")
                .header("Connection", "close")
                .build();
        Call call = client.newCall(request);
        try {
            if (hooks != null) hooks.register(call);
            try (Response response = call.execute()) {
            entry.put("status", response.code());
            entry.put("responseDate", response.header("Date", ""));
            entry.put("responseAge", response.header("Age", ""));
            entry.put("responseCacheControl", response.header("Cache-Control", ""));
            if (response.body() == null) throw new IOException("Missing response body");
            BufferedSource source = response.body().source();
            if (source.request(16385)) throw new IOException("Response exceeds 16 KiB");
            String body = source.readUtf8();
            entry.put("body", body);
            entry.put("echoedId", body.contains(nonce));
            if (response.code() != 200) throw new IOException("Expected HTTP200");
            if (proxy.type() == Proxy.Type.SOCKS && lookups.length() != 0) {
                throw new IOException("Unexpected local destination lookup on SOCKS request");
            }
            return entry;
            }
        } catch (IOException failure) {
            entry.put("failureType", failure.getClass().getName());
            throw failure;
        } finally {
            entry.put("elapsedMs", SystemClock.elapsedRealtime() - started);
            pool.evictAll();
            client.dispatcher().executorService().shutdown();
            checkpoint.run();
        }
    }

}
