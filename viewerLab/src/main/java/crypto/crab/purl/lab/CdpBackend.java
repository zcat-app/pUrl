package crypto.crab.purl.lab;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native browser networking with app-local CDP checkpoints. Synthetic lab traffic only. */
public final class CdpBackend implements LabBackend {
    private static final int MAX_HOLDS = 256;
    private final boolean protectiveStop;
    private final CdpCookieProbePolicy.Mode cookieMode;
    private CdpCookieProbePolicy cookieProbe;
    private volatile boolean stopping;
    volatile boolean transportClosed;
    volatile boolean viewerDestroyed;
    volatile String stopOutcome = "not stopped";
    private int lossReactionDelayMs;

    public CdpBackend() { this(false, null); }
    CdpBackend(boolean protectiveStop, CdpCookieProbePolicy.Mode cookieMode) {
        this.protectiveStop = protectiveStop;
        this.cookieMode = cookieMode;
    }
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService startup = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "lab-cdp-startup"));
    private final Object state = new Object();
    private final Map<String, Hold> holds = new LinkedHashMap<>();
    private final String blankUrl = "about:blank#purl-lab-" + UUID.randomUUID();
    private volatile boolean closed;
    private volatile boolean ready;
    private volatile boolean detached;
    private volatile boolean deliberateDisconnect;
    private boolean paused;
    private boolean startedDiscovery;
    private boolean ownsProxy;
    private long sequence;
    private WebView webView;
    private Listener listener;
    private CdpConnection connection;
    private final Runnable startupDeadline = () -> {
        if (!closed && !ready && !detached) failStartup("CDP/proxy startup exceeded 15 seconds; "
                + (connection == null ? "connection not created" : connection.startupDiagnostic()));
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void attach(Activity activity, FrameLayout container, Config config, Listener listener) {
        if (webView != null || closed) throw new IllegalStateException("Backend already attached or closed");
        this.listener = listener;
        // Intentionally enabled in the non-debuggable lab release too. No ADB forwarding is needed.
        WebView.setWebContentsDebuggingEnabled(true);
        webView = new WebView(activity);
        webView.getSettings().setJavaScriptEnabled(config.javaScript);
        webView.getSettings().setDomStorageEnabled(config.javaScript);
        webView.getSettings().setSafeBrowsingEnabled(false); // Local synthetic lab only.
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView view, String title) {
                if (!closed && !blankUrl.equals(view.getUrl())) listener.title(title);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if (!closed && !detached && blankUrl.equals(url)) discoverTarget();
            }
        });
        container.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        connection = new CdpConnection(new CdpConnection.Events() {
            @Override public void event(JSONObject message) { receive(message); }
            @Override public void disconnected(String reason) { controllerLost(reason); }
            @Override public void transportClosed(boolean completed, String diagnostic) {
                transportClosed = completed;
                if (!closed && deliberateDisconnect) {
                    listener.status((completed ? "CDP transport closed: " : "CDP transport teardown incomplete: ")
                            + diagnostic + "; held-request outcome remains a fixture observation");
                }
            }
        });
        main.postDelayed(startupDeadline, 15_000);
        try {
            if (config.proxyPort > 0) {
                if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                    failStartup("Native SOCKS proxy override is unsupported by this WebView");
                    return;
                }
                ownsProxy = true;
                ProxyController.getInstance().setProxyOverride(new ProxyConfig.Builder()
                                .addProxyRule("socks://" + config.proxyHost + ":" + config.proxyPort)
                                .removeImplicitRules().build(), main::post, () -> {
                            if (closed || detached) return;
                            listener.status("Native SOCKS proxy applied; implicit local bypass removed");
                            webView.loadUrl(blankUrl);
                        });
            } else {
                listener.status("Native direct mode selected; no SOCKS proxy configured");
                webView.loadUrl(blankUrl);
            }
        } catch (RuntimeException error) {
            failStartup("Native proxy setup failed: " + error.getMessage());
        }
    }

    private void discoverTarget() {
        if (startedDiscovery) return;
        startedDiscovery = true;
        listener.status("Discovering this blank WebView through the app-local debugger socket");
        startup.execute(() -> {
            try {
                connection.connect(blankUrl);
                JSONArray patterns = new JSONArray()
                        .put(new JSONObject().put("urlPattern", "*").put("requestStage", "Request"))
                        .put(new JSONObject().put("urlPattern", "*").put("requestStage", "Response"));
                CompletableFuture<JSONObject> setup = cookieMode == null
                        ? CompletableFuture.completedFuture(new JSONObject())
                        : connection.command("Page.getFrameTree", new JSONObject()).thenApply(tree -> {
                            try {
                                String frame = tree.getJSONObject("frameTree").getJSONObject("frame").getString("id");
                                cookieProbe = new CdpCookieProbePolicy(cookieMode, frame);
                                return tree;
                            } catch (JSONException error) { throw new IllegalStateException(error); }
                        });
                setup.thenCompose(ignored -> {
                            try { return connection.command("Fetch.enable", new JSONObject().put("patterns", patterns)); }
                            catch (JSONException error) { throw new IllegalStateException(error); }
                        })
                        .whenComplete((result, error) -> {
                            if (closed || detached) return;
                            if (error != null) {
                                failStartup("Fetch interception unavailable: " + CdpConnection.describe(error));
                                return;
                            }
                            synchronized (state) {
                                if (closed || detached) return;
                                ready = true;
                            }
                            main.removeCallbacks(startupDeadline);
                            listener.status("CDP request and response handlers enabled; native cookie policy; "
                                    + "subtargets and non-Fetch traffic are not covered");
                            if (!closed && !detached) listener.ready();
                        });
            } catch (Exception error) {
                failStartup("CDP startup failed: " + CdpConnection.describe(error)
                        + "; " + connection.startupDiagnostic());
            }
        });
    }

    private void receive(JSONObject message) {
        if (closed || detached || !"Fetch.requestPaused".equals(message.optString("method"))) return;
        JSONObject params = message.optJSONObject("params");
        if (params == null) return;
        String requestId = params.optString("requestId");
        JSONObject request = params.optJSONObject("request");
        if (requestId.isEmpty() || request == null) {
            failStartup("Malformed Fetch pause; controller detached and native requests may resume");
            return;
        }
        boolean response = params.has("responseStatusCode") || params.has("responseErrorReason");
        String stage = response ? "response" : "request";
        String details = "Fetch id=" + requestId + "  type=" + params.optString("resourceType")
                + "  frame=" + params.optString("frameId")
                + "\nnetworkId=" + params.optString("networkId")
                + "  redirectedRequestId=" + params.optString("redirectedRequestId")
                + "\nheaders=" + limited(request.optString("headers"), 3000);
        if (request.has("postData")) details += "\nbody preview=" + limited(request.optString("postData"), 2000);
        else if (request.optBoolean("hasPostData")) details += "\nUpload present; body preview unavailable";
        if (response) details += "\nstatus=" + params.optString("responseStatusCode") + " "
                + params.optString("responseStatusText") + " error=" + params.optString("responseErrorReason")
                + "\nresponse headers=" + limited(params.optString("responseHeaders"), 3000);
        CdpCookieProbePolicy.Result policy = null;
        if (cookieProbe != null) {
            try {
                policy = cookieProbe.onPaused(params);
                details += "\nCOOKIE PROBE: " + policy.diagnostic;
            } catch (JSONException error) {
                reject(requestId);
                listener.status("Cookie probe rejected malformed metadata; no policy compliance claim");
                return;
            }
        }
        Hold hold;
        boolean run;
        boolean overflow;
        synchronized (state) {
            if (closed || detached) return;
            if (stopping) { reject(requestId); return; }
            overflow = holds.size() >= MAX_HOLDS;
            hold = new Hold("cdp-" + (++sequence), requestId, policy);
            if (!overflow) {
                holds.put(hold.id, hold);
                // Publish before RUN or an acknowledgement can resolve this checkpoint.
                listener.checkpoint(hold.id, stage, request.optString("method"),
                        request.optString("url"), details);
            }
            run = !paused;
        }
        if (overflow) {
            listener.status("CDP checkpoint limit reached; rejecting the new paused request");
            try {
                connection.command("Fetch.failRequest", new JSONObject().put("requestId", requestId)
                                .put("errorReason", "BlockedByClient"))
                        .whenComplete((value, error) -> {
                            if (!closed && error != null) listener.status("CDP overflow rejection failed: "
                                    + error.getMessage());
                        });
            } catch (JSONException error) { failStartup("Unable to reject overflow request"); }
            return;
        }
        if (run) decide(hold.id, true);
    }

    @Override public void setPaused(boolean pause) {
        ArrayList<String> release;
        synchronized (state) {
            if (closed || detached || stopping) return;
            paused = pause;
            release = pause ? new ArrayList<>() : new ArrayList<>(holds.keySet());
        }
        for (String id : release) decide(id, true);
    }

    @Override public void decide(String checkpointId, boolean allow) {
        Hold hold;
        synchronized (state) {
            if (closed || detached || stopping) return;
            hold = holds.get(checkpointId);
            if (hold == null || hold.resolving) return;
            hold.resolving = true;
        }
        try {
            JSONObject params = allow && hold.policy != null ? hold.policy.parameters()
                    : new JSONObject().put("requestId", hold.requestId);
            if (!allow) params.put("errorReason", "BlockedByClient");
            // Fetch.requestPaused explicitly permits continueRequest at either stage. No header/body
            // overrides: native navigation, redirects and wire bodies remain owned by the browser.
            connection.command(allow ? (hold.policy == null ? "Fetch.continueRequest" : hold.policy.method)
                            : "Fetch.failRequest", params)
                    .whenComplete((result, error) -> {
                        synchronized (state) {
                            if (closed || detached || holds.get(checkpointId) != hold) return;
                            if (error == null) holds.remove(checkpointId);
                            else hold.resolving = false;
                        }
                        if (error == null) listener.resolved(checkpointId);
                        else listener.status("CDP decision failed; checkpoint remains unresolved: "
                                + error.getMessage());
                    });
        } catch (JSONException error) {
            synchronized (state) { hold.resolving = false; }
            if (!closed) listener.status("CDP decision encoding failed");
        }
    }

    @Override public void load(String url) {
        if (canNavigate()) webView.loadUrl(url);
    }

    @Override public void reload() {
        if (canNavigate()) webView.reload();
    }

    @Override public void back() {
        if (canNavigate() && webView.canGoBack()) webView.goBack();
    }

    @Override public void evaluate(String script) {
        if (!canNavigate()) return;
        if (!webView.getSettings().getJavaScriptEnabled()) {
            listener.status("Page automation unavailable while JavaScript is disabled");
            return;
        }
        webView.evaluateJavascript(script, null);
    }

    private boolean canNavigate() {
        if (closed || stopping || viewerDestroyed) return false;
        // Deliberate detach keeps the native viewer operable for observing loss of control.
        if (ready) return true;
        listener.status("Navigation unavailable: CDP startup has not completed");
        return false;
    }

    @Override public void disconnect() {
        if (protectiveStop) { stopBeforeDisconnect(); return; }
        if (closed || detached || connection == null) return;
        deliberateDisconnect = true;
        controllerLost("Controller deliberately disconnected; held requests may resume natively. "
                + "This does not remove the configured SOCKS proxy");
        connection.close();
    }

    private void controllerLost(String reason) {
        ArrayList<String> abandoned;
        synchronized (state) {
            if (closed || detached) return;
            detached = true;
            abandoned = new ArrayList<>(holds.keySet());
            holds.clear();
        }
        main.removeCallbacks(startupDeadline);
        if (protectiveStop && !stopping) {
            stopping = true;
            ready = false;
            stopOutcome = "unexpected loss: viewer cancellation pending";
            // The browser has already detached. This callback cannot promise pre-transmission cancellation.
            main.postDelayed(() -> {
                if (closed) return;
                destroyViewer();
                stopOutcome = "unexpected loss: viewer cancelled after notification";
                listener.status(stopOutcome + "; already resumed traffic cannot be undone");
            }, lossReactionDelayMs);
        }
        listener.status(reason + ". No automatic retry or replay was performed");
        for (String id : abandoned) {
            if (!closed) listener.resolved(id); // No longer controllable, not an allow/deny acknowledgement.
        }
    }

    private CompletableFuture<JSONObject> reject(String requestId) {
        try {
            return connection.command("Fetch.failRequest", new JSONObject().put("requestId", requestId)
                    .put("errorReason", "BlockedByClient"));
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    /** Ordered user stop: deny known holds while CDP is alive, stop the page, then detach. */
    private void stopBeforeDisconnect() {
        ArrayList<Hold> pending;
        synchronized (state) {
            if (closed || detached || stopping) return;
            stopping = true;
            ready = false;
            paused = true;
            pending = new ArrayList<>(holds.values());
        }
        stopOutcome = "ordered stop pending";
        listener.status(stopOutcome);
        var rejections = new ArrayList<CompletableFuture<JSONObject>>();
        for (Hold hold : pending) if (!hold.resolving) rejections.add(reject(hold.requestId));
        CompletableFuture.allOf(rejections.toArray(new CompletableFuture<?>[0]))
                .thenCompose(ignored -> connection.command("Page.stopLoading", new JSONObject()))
                .whenComplete((result, error) -> main.post(() -> {
                    if (closed) return;
                    destroyViewer();
                    stopOutcome = error == null ? "ordered stop acknowledged"
                            : "ordered stop failed; cancellation unconfirmed";
                    listener.status(stopOutcome);
                    controllerLost(stopOutcome);
                    connection.close();
                }));
    }

    /** Failure injection: remove CDP without the ordered stop; delay models queued UI reaction. */
    void simulateTransportLossForProbe(int reactionDelayMs) {
        if (!protectiveStop || closed || detached || stopping) throw new IllegalStateException("Probe not ready");
        if (reactionDelayMs < 0 || reactionDelayMs > 250) throw new IllegalArgumentException("Probe delay");
        lossReactionDelayMs = reactionDelayMs;
        connection.close();
    }

    private void destroyViewer() {
        if (webView == null) return;
        webView.getSettings().setJavaScriptEnabled(false);
        webView.stopLoading();
        if (webView.getParent() instanceof ViewGroup) ((ViewGroup) webView.getParent()).removeView(webView);
        webView.destroy();
        webView = null;
        viewerDestroyed = true;
    }

    private void failStartup(String reason) {
        if (closed || detached) return;
        controllerLost(reason);
        if (connection != null) connection.close();
        startup.shutdownNow();
    }

    @Override public void close() {
        synchronized (state) {
            if (closed) return;
            closed = true;
            holds.clear();
        }
        main.removeCallbacks(startupDeadline);
        startup.shutdownNow();
        if (protectiveStop) destroyViewer();
        if (connection != null) connection.close();
        // Activity owns UI-thread calls. Destroy before clearing the process-wide proxy override.
        if (webView != null) {
            webView.stopLoading();
            if (webView.getParent() instanceof ViewGroup) ((ViewGroup) webView.getParent()).removeView(webView);
            webView.destroy();
            webView = null;
        }
        if (ownsProxy && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ownsProxy = false;
            try { ProxyController.getInstance().clearProxyOverride(main::post, () -> { }); }
            catch (RuntimeException ignored) { /* Closing the lab never falls back to another request. */ }
        }
    }

    private static String limited(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "… [truncated]";
    }

    private static final class Hold {
        final String id;
        final String requestId;
        boolean resolving;
        final CdpCookieProbePolicy.Result policy;
        Hold(String id, String requestId, CdpCookieProbePolicy.Result policy) {
            this.id = id; this.requestId = requestId; this.policy = policy;
        }
    }
}
