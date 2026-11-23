package crypto.crab.app.purl.nymprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.net.ConnectivityManager;
import android.net.InetAddresses;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Independent UID, no Nym client. Attempts only the explicitly supplied loopback port. */
public final class NymPeerProbe extends Instrumentation {
    private Bundle arguments;
    private final JSONObject report = new JSONObject();
    private final JSONArray requests = new JSONArray();

    @Override public void onCreate(Bundle input) {
        super.onCreate(input);
        arguments = input == null ? new Bundle() : input;
        start();
    }

    @Override public void onStart() {
        int result = Activity.RESULT_CANCELED;
        try {
            String runId = arguments.getString("runId", "");
            java.util.UUID.fromString(runId);
            int port = Integer.parseInt(arguments.getString("port", ""));
            if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid loopback port");
            HttpUrl endpoint = HttpUrl.get(arguments.getString("ipEndpoint", ""));
            if (!endpoint.isHttps() || !endpoint.username().isEmpty()
                    || !endpoint.password().isEmpty() || endpoint.fragment() != null) {
                throw new IllegalArgumentException("Explicit credential-free HTTPS endpoint required");
            }
            report.put("runId", runId);
            report.put("startedMs", SystemClock.elapsedRealtime());
            report.put("uid", android.os.Process.myUid());
            report.put("requests", requests);
            ConnectivityManager connectivity = getTargetContext().getSystemService(ConnectivityManager.class);
            NetworkCapabilities network = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
            report.put("activeVpn", network != null && network.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
            report.put("activeWifi", network != null && network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
            String directBefore = ip(fetch(endpoint, Proxy.NO_PROXY, "peer-direct-before", 15));
            report.put("directBefore", directBefore);
            Proxy proxy = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", port));
            try {
                report.put("proxiedIp", ip(fetch(endpoint, proxy, "peer-proxied", 45)));
            } catch (IOException failure) {
                report.put("proxyFailure", failure.getClass().getName());
            }
            report.put("directAfter", ip(fetch(endpoint, Proxy.NO_PROXY, "peer-direct-after", 15)));
            report.put("result", "PEER_SEQUENCE_COMPLETED");
            report.put("completedMs", SystemClock.elapsedRealtime());
            result = Activity.RESULT_OK;
        } catch (Throwable failure) {
            try {
                report.put("result", "FAILED");
                report.put("failure", failure.toString());
            } catch (Exception ignored) { /* Retain the earlier checkpoint. */ }
        } finally {
            checkpoint();
            Bundle output = new Bundle();
            output.putString("report", report.toString());
            finish(result, output);
        }
    }

    private JSONObject fetch(HttpUrl endpoint, Proxy proxy, String phase, int seconds) throws Exception {
        return ProbeRequests.fetch(endpoint, proxy, phase, seconds, requests, this::checkpoint);
    }

    private static String ip(JSONObject entry) throws Exception {
        return InetAddresses.parseNumericAddress(
                new JSONObject(entry.getString("body")).getString("ip")).getHostAddress();
    }

    private void checkpoint() {
        try {
            report.put("checkpointMs", SystemClock.elapsedRealtime());
            AtomicFile file = new AtomicFile(new File(
                    getTargetContext().getNoBackupFilesDir(), "slice2-peer-report.json"));
            FileOutputStream stream = file.startWrite();
            try {
                stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
                file.finishWrite(stream);
            } catch (Exception failure) {
                file.failWrite(stream);
                throw failure;
            }
        } catch (Exception failure) {
            Bundle status = new Bundle();
            status.putString("checkpointFailure", failure.toString());
            sendStatus(1, status);
        }
    }
}
