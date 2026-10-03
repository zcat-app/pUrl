package crypto.crab.purl.lab;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebRequestError;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** GeckoView 157 prototype; browser-owned navigation, extension-owned checkpoints. */
public final class GeckoBackend implements LabBackend {
    private static final String EXTENSION_ID = "viewer-lab@purl.invalid";
    private static final String APP_ID = "purl_lab";
    // GeckoRuntime.create explicitly requires process lifetime. Shutdown/recreation is not supported.
    // Extension proxy policy is runtime-wide: this lab permits only one Gecko backend at a time.
    private static GeckoRuntime runtime;
    private static GeckoBackend owner;
    private static GeckoResult<Void> cleanup;

    private final boolean protectiveStop;
    private final String cookieMode;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, CompletableFuture<JSONObject>> cookieCalls = new LinkedHashMap<>();
    private int cookieSequence;
    private boolean stopping;
    volatile boolean sessionClosed, controllerUninstalled, stopAcknowledged, messagingDisconnected;
    volatile String stopOutcome = "not stopped";
    private final Runnable stopDeadline = () -> finishOrderedStop(false);

    public GeckoBackend() { this(false, null); }
    GeckoBackend(boolean protectiveStop, String cookieMode) {
        this.protectiveStop = protectiveStop;
        if (cookieMode != null && !cookieMode.equals("FILTER") && !cookieMode.equals("NATIVE_CONTROL"))
            throw new IllegalArgumentException("Unknown lab cookie mode");
        this.cookieMode = cookieMode;
    }

    private final Set<String> checkpoints = new LinkedHashSet<>();
    private Listener listener;
    private Config config;
    private GeckoView view;
    private GeckoSession session;
    private GeckoResult<WebExtension> installation;
    private WebExtension extension;
    private WebExtension.Port port;
    private boolean paused;
    private boolean ready;
    private boolean closed;
    private boolean disconnected;
    private boolean canGoBack;

    @Override public void attach(Activity activity, FrameLayout container, Config config,
                                 Listener listener) {
        this.listener = listener;
        this.config = config;
        if (owner != null && owner != this) owner.close();
        owner = this;
        try {
            if (runtime == null) {
                runtime = GeckoRuntime.create(activity.getApplicationContext(),
                        new GeckoRuntimeSettings.Builder().javaScriptEnabled(true)
                                .consoleOutput(false).debugLogging(false).build());
                cleanup = GeckoResult.fromValue(null);
            }
            session = new GeckoSession(new GeckoSessionSettings.Builder()
                    .allowJavascript(config.javaScript).build());
            session.setContentDelegate(new GeckoSession.ContentDelegate() {
                @Override public void onTitleChange(GeckoSession source, String title) {
                    if (!closed) listener.title(title == null ? "" : title);
                }
            });
            session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
                @Override public void onPageStop(GeckoSession source, boolean success) {
                    status("Gecko page stop; success=" + success);
                }
            });
            session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
                @Override public void onCanGoBack(GeckoSession source, boolean value) {
                    if (!closed) canGoBack = value;
                }
                @Override public GeckoResult<String> onLoadError(GeckoSession source,
                                                                String uri, WebRequestError error) {
                    status("Gecko load error category=" + error.category + " code=" + error.code);
                    return null;
                }
            });
            view = new GeckoView(activity);
            container.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            session.open(runtime);
            view.setSession(session);
            installation = cleanup.then(ignored -> {
                if (closed) return GeckoResult.fromValue(null);
                return runtime.getWebExtensionController()
                        .installBuiltIn("resource://android/assets/gecko-lab/");
            });
            installation.accept(installed -> {
                if (closed || disconnected || installed == null) return;
                extension = installed;
                installed.setMessageDelegate(new WebExtension.MessageDelegate() {
                    @Override public void onConnect(WebExtension.Port incoming) {
                        if (closed || disconnected || !APP_ID.equals(incoming.name)
                                || incoming.sender.session != null
                                || incoming.sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION
                                || !EXTENSION_ID.equals(incoming.sender.webExtension.id)) {
                            incoming.disconnect();
                            return;
                        }
                        port = incoming;
                        incoming.setDelegate(new WebExtension.PortDelegate() {
                            @Override public void onPortMessage(Object message, WebExtension.Port source) {
                                if (!closed && !disconnected && source == port
                                        && message instanceof JSONObject) receive((JSONObject) message);
                            }
                            @Override public void onDisconnect(WebExtension.Port source) {
                                if (source != port) return;
                                port = null;
                                if (!closed && !disconnected) messagingLost();
                            }
                        });
                    }
                }, APP_ID);
            }, error -> status("Gecko extension installation failed: " + error.getClass().getSimpleName()));
            status("Gecko starting; waiting for bundled extension and proxy configuration");
        } catch (RuntimeException error) {
            status("Gecko setup failed: " + error.getClass().getSimpleName());
        }
    }

    private void receive(JSONObject message) {
        switch (message.optString("type")) {
            case "hello":
                send(json("type", "configure", "proxyHost", config.proxyHost,
                        "proxyPort", config.proxyPort, "paused", paused,
                        "protectiveStop", protectiveStop, "cookieMode", cookieMode));
                break;
            case "ready":
                if (!ready && !stopping && !sessionClosed) {
                    ready = true;
                    status("Gecko controller ready; page scripts=" + config.javaScript
                            + "; proxy=" + (config.proxyPort > 0 ? "SOCKSv5, DNS through proxy" : "direct"));
                    listener.ready();
                }
                break;
            case "checkpoint": {
                String id = message.optString("id");
                String stage = message.optString("stage");
                if (id.isEmpty() || id.length() > 128
                        || !("REQUEST".equals(stage) || "RESPONSE".equals(stage))) return;
                checkpoints.add(id);
                listener.checkpoint(id, stage, bounded(message, "method", 32),
                        bounded(message, "url", 8192), bounded(message, "details", 12000));
                break;
            }
            case "resolved": {
                String id = message.optString("id");
                if (checkpoints.remove(id)) listener.resolved(id);
                break;
            }
            case "stopped":
                if (protectiveStop && stopping) finishOrderedStop(true);
                break;
            case "cookieResult": {
                CompletableFuture<JSONObject> call = cookieCalls.remove(message.optString("id"));
                if (call != null) {
                    if (message.has("error")) call.completeExceptionally(new IllegalStateException(message.optString("error")));
                    else call.complete(message);
                }
                break;
            }
            case "status": status(bounded(message, "text", 512)); break;
            default: break;
        }
    }

    @Override public void load(String url) {
        if (!closed && ready && !stopping && !sessionClosed) session.loadUri(url);
        else status("Gecko not ready; navigation was not queued");
    }
    @Override public void reload() { if (!closed && ready && !stopping && !sessionClosed) session.reload(); }
    @Override public void back() { if (!closed && ready && !stopping && !sessionClosed && canGoBack) session.goBack(); }
    @Override public void evaluate(String script) {
        if (!closed && ready && !stopping && !sessionClosed && config.javaScript) {
            send(json("type", "evaluate", "script", script));
        } else status("Gecko fixture script unavailable while page scripts are off or not ready");
    }

    @Override public void setPaused(boolean value) {
        if (closed || stopping || sessionClosed) return;
        paused = value;
        send(json("type", "pause", "paused", value));
    }
    @Override public void decide(String checkpointId, boolean allow) {
        if (!stopping && !sessionClosed && checkpoints.contains(checkpointId)) {
            send(json("type", "decide", "id", checkpointId, "allow", allow));
        }
    }

    @Override public void disconnect() {
        if (closed || disconnected) return;
        if (protectiveStop) {
            if (stopping) return;
            stopping = true;
            ready = false;
            stopOutcome = "ordered stop pending";
            send(json("type", "stop"));
            main.postDelayed(stopDeadline, 3_000);
            return;
        }
        disconnected = true;
        status("Uninstalling Gecko inspection AND proxy controller; no explicit allow/drop is sent");
        uninstall().accept(ignored -> {
            if (closed) return;
            controllerUninstalled = true;
            status("Gecko controller uninstalled; native outcome of " + checkpoints.size()
                    + " abandoned checkpoints must be determined from fixture receipts");
            clearCheckpointRows();
        }, error -> status("Gecko controller uninstall failed: " + error.getClass().getSimpleName()));
    }

    private GeckoResult<Void> uninstall() {
        if (installation == null) return GeckoResult.fromValue(null);
        GeckoResult<WebExtension> installed = installation;
        installation = null;
        cleanup = installed.then(value -> {
            if (value == null) return GeckoResult.fromValue(null);
            value.setMessageDelegate(null, APP_ID);
            return runtime.getWebExtensionController().uninstall(value);
        }, error -> GeckoResult.fromValue(null));
        // A failed uninstall blocks the next attach instead of silently reusing unknown policy.
        return cleanup;
    }

    /** Lab-only cookie store RPC, independent of paused network decisions. UI-thread entry. */
    CompletableFuture<JSONObject> cookieProbe(String operation, String url, JSONObject cookie) {
        var result = new CompletableFuture<JSONObject>();
        if (closed || disconnected || !ready || port == null || cookieMode == null || cookieCalls.size() >= 32) {
            result.completeExceptionally(new IllegalStateException("Cookie probe unavailable"));
            return result;
        }
        String id = "cookie-" + (++cookieSequence);
        cookieCalls.put(id, result);
        send(json("type", "cookieProbe", "id", id, "operation", operation,
                "url", url == null ? "" : url, "cookie", cookie == null ? new JSONObject() : cookie));
        main.postDelayed(() -> {
            if (cookieCalls.remove(id) == result)
                result.completeExceptionally(new IllegalStateException("Cookie probe timed out"));
        }, 5_000);
        return result;
    }

    private void finishOrderedStop(boolean acknowledged) {
        if (closed || disconnected || !stopping || sessionClosed) return;
        main.removeCallbacks(stopDeadline);
        stopAcknowledged = acknowledged;
        // Extension acknowledgement means its promises were cancelled, not a network-engine ACK.
        closeSession();
        disconnected = true;
        stopOutcome = acknowledged ? "ordered stop: extension cancelled holds; session closed"
                : "ordered stop unconfirmed; session closed";
        uninstall().accept(ignored -> {
            controllerUninstalled = true;
            clearCheckpointRows();
            status(stopOutcome);
        }, error -> status("Ordered stop uninstall failed"));
    }

    private void messagingLost() {
        messagingDisconnected = true;
        if (!protectiveStop) {
            status("Gecko native messaging lost; removing controller to expose native teardown");
            disconnect();
            return;
        }
        stopping = true;
        ready = false;
        closeSession();
        clearCheckpointRows();
        stopOutcome = "messaging lost: session closed; extension and proxy retained";
        status(stopOutcome);
        failCookieCalls();
    }

    void simulateMessagingLossForProbe() {
        if (!protectiveStop || !ready || closed || stopping || port == null)
            throw new IllegalStateException("Probe not ready");
        WebExtension.Port source = port;
        port = null;
        source.disconnect();
        messagingLost();
    }

    /** Uninstall really removes the hooks; cancellation after notification cannot undo traffic. */
    void simulateExtensionLossForProbe(int reactionDelayMs) {
        if (!protectiveStop || !ready || closed || stopping || reactionDelayMs < 0 || reactionDelayMs > 250)
            throw new IllegalStateException("Probe not ready/delay invalid");
        stopping = true;
        ready = false;
        disconnected = true;
        uninstall().accept(ignored -> {
            controllerUninstalled = true;
            main.postDelayed(() -> {
                if (closed) return;
                closeSession();
                clearCheckpointRows();
                stopOutcome = "extension lost: session closed after notification; resumed traffic cannot be undone";
                status(stopOutcome);
            }, reactionDelayMs);
        }, error -> status("Failure probe uninstall failed"));
    }

    private void closeSession() {
        if (sessionClosed) return;
        ready = false;
        if (session != null) {
            session.stop();
            if (view != null) view.releaseSession();
            if (session.isOpen()) session.close();
        }
        if (view != null && view.getParent() instanceof ViewGroup)
            ((ViewGroup) view.getParent()).removeView(view);
        sessionClosed = true;
    }

    private void failCookieCalls() {
        for (var call : cookieCalls.values()) call.completeExceptionally(new IllegalStateException("Controller closed"));
        cookieCalls.clear();
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(stopDeadline);
        if (owner == this) owner = null;
        closeSession();
        uninstall().accept(ignored -> {}, error -> {});
        if (port != null) {
            port.disconnect();
            port = null;
        }
        failCookieCalls();
        checkpoints.clear();
        extension = null;
    }

    private void clearCheckpointRows() {
        for (String id : checkpoints) listener.resolved(id);
        checkpoints.clear();
    }
    private void status(String text) { if (!closed && listener != null) listener.status(text); }
    private void send(JSONObject message) {
        if (!closed && !disconnected && port != null) port.postMessage(message);
    }
    private static String bounded(JSONObject message, String key, int limit) {
        String value = message.optString(key);
        return value.length() <= limit ? value : value.substring(0, limit);
    }
    private static JSONObject json(Object... pairs) {
        JSONObject result = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        } catch (JSONException impossible) { throw new IllegalArgumentException(impossible); }
        return result;
    }
}
