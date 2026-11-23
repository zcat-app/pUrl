package crypto.crab.app.purl.nymprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.InetAddresses;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import okhttp3.HttpUrl;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit P-061 instrumentation. The host must enforce an absolute run deadline. */
public final class NymProbe extends Instrumentation {
    private static final int PORT = 31561;
    private Bundle arguments;
    private final JSONObject report = new JSONObject();
    private final JSONArray requests = new JSONArray();
    private final long began = SystemClock.elapsedRealtime();

    @Override public void onCreate(Bundle input) {
        super.onCreate(input);
        arguments = input == null ? new Bundle() : input;
        start();
    }

    @Override public void onStart() {
        int result = Activity.RESULT_CANCELED;
        boolean attempted = false;
        try {
            HttpUrl endpoint = endpoint("endpoint");
            HttpUrl ipEndpoint = endpoint("ipEndpoint");
            String mode = arguments.getString("mode", "slice1");
            if (!mode.equals("slice1") && !mode.equals("slice2-owner")) {
                throw new IllegalArgumentException("Unknown diagnostic mode");
            }
            String runId = arguments.getString("runId", "");
            if (mode.equals("slice2-owner")) java.util.UUID.fromString(runId);
            if (!Build.SUPPORTED_ABIS[0].equals("arm64-v8a")) {
                throw new IllegalStateException("Slice 1 requires the selected ARM64 phone");
            }
            report.put("model", Build.MODEL);
            report.put("sdkInt", Build.VERSION.SDK_INT);
            report.put("abi", Build.SUPPORTED_ABIS[0]);
            report.put("uid", android.os.Process.myUid());
            report.put("runId", runId);
            report.put("requests", requests);
            report.put("endpoint", endpoint.toString());
            report.put("sdk", "1.21.6");
            ConnectivityManager connectivity = getTargetContext().getSystemService(ConnectivityManager.class);
            NetworkCapabilities network = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
            report.put("activeVpn", network != null && network.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
            report.put("activeWifi", network != null && network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
            // Refuse an occupied port before starting a native client.
            try (ServerSocket reservation = new ServerSocket()) {
                reservation.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT));
            }
            String directBefore = observedIp(fetch(ipEndpoint, Proxy.NO_PROXY, "ip-direct-before", 30));
            fetch(endpoint, Proxy.NO_PROXY, "website-direct-before", 30);
            checkpoint();
            attempted = true;
            long startup = SystemClock.elapsedRealtime();
            report.put("phase", "native-starting");
            checkpoint();
            NymNative.initializeVerifier(getTargetContext().getApplicationContext());
            JSONObject nativeInfo = new JSONObject(NymNative.start());
            report.put("native", nativeInfo);
            report.put("startupMs", SystemClock.elapsedRealtime() - startup);
            if (!nativeInfo.getString("endpoint").equals("socks5h://127.0.0.1:" + PORT)) {
                throw new IOException("Unexpected SDK endpoint");
            }
            awaitListener();
            report.put("phase", "nym-requests");
            Proxy proxy = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", PORT));
            String nymIp = observedIp(fetch(ipEndpoint, proxy, "ip-nym", 120));
            report.put("directBefore", directBefore);
            report.put("nymObservedIp", nymIp);
            fetch(endpoint, proxy, "website-nym", 120);
            if (mode.equals("slice2-owner")) {
                report.put("phase", "cross-app-window");
                report.put("result", "OWNER_WINDOW_READY");
                report.put("windowStartedMs", SystemClock.elapsedRealtime());
                checkpoint();
                SystemClock.sleep(120000);
                report.put("ownerAfterWindowIp",
                        observedIp(fetch(ipEndpoint, proxy, "ip-owner-after-window", 45)));
            }
            report.put("phase", "native-stopping");
            checkpoint();
            long shutdown = SystemClock.elapsedRealtime();
            NymNative.stop();
            report.put("shutdownMs", SystemClock.elapsedRealtime() - shutdown);
            attempted = false;
            report.put("phase", "stopped-proxy-control");
            // A fresh connection and pool ensure this cannot reuse a pre-Stop socket.
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", PORT), 1000);
                throw new IllegalStateException("SDK disconnect returned with listener still accepting");
            } catch (java.net.ConnectException expected) {
                report.put("listenerRefusedAfterStop", true);
            }
            boolean refused = false;
            try {
                fetch(endpoint, proxy, "unavailable", 10);
            } catch (IOException expected) {
                refused = true;
                report.put("unavailableError", expected.getClass().getSimpleName());
            }
            if (!refused) throw new IllegalStateException("Unavailable proxy request completed");
            fetch(endpoint, Proxy.NO_PROXY, "website-direct-after", 30);
            String directAfter = observedIp(fetch(ipEndpoint, Proxy.NO_PROXY, "ip-direct-after", 30));
            report.put("directBefore", directBefore);
            report.put("directAfter", directAfter);
            report.put("nymObservedIp", nymIp);
            report.put("directIpStable", directBefore.equals(directAfter));
            report.put("nymIpDiffers", !nymIp.equals(directBefore) && !nymIp.equals(directAfter));
            report.put("result", "REQUESTS_COMPLETED_REQUIRES_ATTRIBUTION");
            report.put("phase", "finished");
            result = Activity.RESULT_OK;
        } catch (Throwable failure) {
            try {
                report.put("result", "FAILED");
                report.put("failureType", failure.getClass().getName());
                report.put("failure", String.valueOf(failure.getMessage()));
            } catch (Exception ignored) { /* Preserve original failure. */ }
        } finally {
            checkpoint();
            if (attempted) {
                try { NymNative.stop(); }
                catch (Throwable failure) {
                    result = Activity.RESULT_CANCELED;
                    try { report.put("cleanupFailure", failure.getClass().getName()); }
                    catch (Exception ignored) { /* Final report still contains earlier evidence. */ }
                }
            }
            checkpoint();
            Bundle output = new Bundle();
            output.putString("report", report.toString());
            finish(result, output);
        }
    }

    private HttpUrl endpoint(String argument) {
        HttpUrl url = HttpUrl.get(arguments.getString(argument, ""));
        if (!url.isHttps() || !url.username().isEmpty()
                || !url.password().isEmpty() || url.fragment() != null) {
            throw new IllegalArgumentException("Explicit credential-free HTTPS " + argument + " required");
        }
        return url;
    }

    private static String observedIp(JSONObject entry) throws Exception {
        String ip = new JSONObject(entry.getString("body")).getString("ip");
        return InetAddresses.parseNumericAddress(ip).getHostAddress();
    }

    private void awaitListener() throws Exception {
        long started = SystemClock.elapsedRealtime();
        IOException lastFailure = null;
        do {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", PORT), 200);
                socket.setSoTimeout(200);
                socket.getOutputStream().write(new byte[] {5, 1, 0});
                if (socket.getInputStream().read() != 5 || socket.getInputStream().read() != 0) {
                    throw new IOException("SOCKS5 method selection refused");
                }
                report.put("listenerHandshakeMs", SystemClock.elapsedRealtime() - started);
                return;
            } catch (IOException failure) {
                lastFailure = failure;
                SystemClock.sleep(50);
            }
        } while (SystemClock.elapsedRealtime() - started < 5000);
        throw new IOException("SDK listener did not accept SOCKS5", lastFailure);
    }

    private JSONObject fetch(HttpUrl endpoint, Proxy proxy, String phase, int seconds) throws Exception {
        return ProbeRequests.fetch(endpoint, proxy, phase, seconds, requests, this::checkpoint);
    }

    private void checkpoint() {
        try {
            report.put("elapsedMs", SystemClock.elapsedRealtime() - began);
            AtomicFile file = new AtomicFile(new File(
                    getTargetContext().getNoBackupFilesDir(), "slice1-report.json"));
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
            status.putString("checkpointFailure", failure.getClass().getName());
            sendStatus(1, status);
        }
    }
}
