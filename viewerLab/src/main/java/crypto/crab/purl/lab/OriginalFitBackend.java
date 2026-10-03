package crypto.crab.purl.lab;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebViewClient;
import android.net.Uri;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.FrameLayout;
import com.acsbendi.requestinspectorwebview.RequestInspectorWebViewClient;
import com.acsbendi.requestinspectorwebview.WebViewRequest;
import com.acsbendi.requestinspectorwebview.RequestInspectorOptions;
import com.acsbendi.requestinspectorwebview.matcher.RequestUrlMatcher;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.File;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Isolated P-021 adapter candidate: unnamed-control recorder repair and real MHT APIs.
 * The adapter mechanism is copied for experimental isolation; production cookie,
 * Tor readiness and workload ownership remain absent, just as in AdapterBackend.
 */
public final class OriginalFitBackend implements LabBackend {
    private final Map<String, Hold> holds = new LinkedHashMap<>();
    private final Set<Call> calls = ConcurrentHashMap.newKeySet();
    private WebView view;
    private Activity activity;
    private FrameLayout container;
    private volatile boolean archiveOffline;
    private CompletableFuture<String> archiveSave;
    private OkHttpClient client;
    private Listener listener;
    private boolean paused;
    private volatile boolean closed;
    private volatile boolean disconnected;
    private long sequence;
    private static final class Hold {
        final CountDownLatch latch = new CountDownLatch(1);
        boolean allow;
    }
    @SuppressLint("SetJavaScriptEnabled")
    @Override public void attach(Activity activity, FrameLayout container, Config config, Listener listener) {
        this.listener=listener;
        this.activity=activity;
        this.container=container;
        var builder = new OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS)
                .connectTimeout(5, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS);
        builder.proxy(config.proxyPort > 0
                ? new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(config.proxyHost, config.proxyPort))
                : Proxy.NO_PROXY);
        client=builder.build();
        view=new WebView(activity);
        view.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView source, String title) { if (!closed && source == view) listener.title(title); }
        });
        view.setWebViewClient(new RequestInspectorWebViewClient(view, new RequestUrlMatcher(),
                new RequestInspectorOptions(OriginalFitFormRepair.SCRIPT)) {
            @Override public WebResourceResponse shouldInterceptRequest(WebView source, WebViewRequest request) {
                if (!(request.getUrl().startsWith("http://") || request.getUrl().startsWith("https://"))) return null;
                if (archiveOffline) return blocked();
                Call call=null;
                try {
                    if (!checkpoint("REQUEST", request, "Captured body: " + request.getBody()
                            + "\nRequest headers: " + request.getHeaders()
                            + "\nMain frame: " + request.isForMainFrame())) return blocked();
                    var outgoing=new Request.Builder().url(request.getUrl()).headers(Headers.of(request.getHeaders()));
                    if (request.getMethod().equals("GET") || request.getMethod().equals("HEAD")) {
                        outgoing.method(request.getMethod(), null);
                    } else {
                        String contentType=request.getHeaders().get("content-type");
                        outgoing.method(request.getMethod(), RequestBody.create(
                                request.getBody() == null ? "" : request.getBody(),
                                contentType == null ? null : MediaType.parse(contentType)));
                    }
                    call=client.newCall(outgoing.build());
                    calls.add(call);
                    if (closed || archiveOffline) { call.cancel(); return blocked(); }
                    try (var response=call.execute()) {
                        if (!checkpoint("RESPONSE", request, "HTTP " + response.code()
                                + "\nFinal transport URL: " + response.request().url()
                                + "\n" + response.headers())) return blocked();
                        // Tiny synthetic pages only: bounded buffering simplifies prototype ownership.
                        var buffer=new java.io.ByteArrayOutputStream();
                        var stream=response.body().byteStream();
                        byte[] chunk=new byte[4096]; int count;
                        while ((count=stream.read(chunk)) != -1) {
                            if (closed || archiveOffline || buffer.size()+count > 65536) throw new IOException("Lab response limit");
                            buffer.write(chunk, 0, count);
                        }
                        byte[] bytes=buffer.toByteArray();
                        var headers=new HashMap<String,String>();
                        for (String name:response.headers().names()) headers.put(name,response.header(name));
                        String mime=response.header("Content-Type", "text/html").split(";")[0];
                        return new WebResourceResponse(mime, "UTF-8", response.code(),
                                response.message().trim().isEmpty() ? "HTTP response" : response.message(), headers,
                                new ByteArrayInputStream(bytes));
                    }
                } catch (Exception error) {
                    if (!closed) listener.status("Adapter request failed: " + error.getClass().getSimpleName());
                    return blocked();
                } finally { if (call != null) calls.remove(call); }
            }
        });
        // Inspector constructor enables scripts; restore choice before loading anything.
        view.getSettings().setJavaScriptEnabled(config.javaScript);
        view.getSettings().setDomStorageEnabled(config.javaScript);
        view.getSettings().setSafeBrowsingEnabled(false);
        view.getSettings().setAllowFileAccess(false);
        view.getSettings().setAllowContentAccess(false);
        container.addView(view, new FrameLayout.LayoutParams(-1,-1));
        listener.status("Original fit ready: unnamed controls omitted; other inspector body limitations remain");
        listener.ready();
    }
    private boolean checkpoint(String stage, WebViewRequest request, String details) throws InterruptedException {
        Hold hold; String id;
        synchronized (holds) {
            if (closed || archiveOffline) return false;
            if (!paused || disconnected) return true;
            if (holds.size() >= 128) return false;
            id="original-fit-" + (++sequence); hold=new Hold(); holds.put(id,hold);
            listener.checkpoint(id,stage,request.getMethod(),request.getUrl(),details);
        }
        boolean signalled=hold.latch.await(60, TimeUnit.SECONDS);
        synchronized (holds) { holds.remove(id); }
        listener.resolved(id);
        if (!signalled && !closed) listener.status("Adapter checkpoint timed out and was cancelled");
        return signalled && hold.allow && !closed && !archiveOffline;
    }
    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(
                "Lab request cancelled".getBytes(StandardCharsets.UTF_8)));
    }
    @Override public void load(String url) { if (!closed && !archiveOffline) view.loadUrl(url); }
    @Override public void reload() { if (!closed) view.reload(); }
    @Override public void back() { if (!closed && view.canGoBack()) view.goBack(); }
    @Override public void evaluate(String script) {
        if (!closed && view.getSettings().getJavaScriptEnabled()) view.evaluateJavascript(script,null);
    }
    @Override public void setPaused(boolean value) {
        synchronized (holds) {
            paused=value;
            if (!value) for (var hold:holds.values()) { hold.allow=true; hold.latch.countDown(); }
        }
    }
    @Override public void decide(String id, boolean allow) {
        synchronized (holds) {
            var hold=holds.get(id);
            if (hold != null) { hold.allow=allow; hold.latch.countDown(); }
        }
    }
    @Override public void disconnect() {
        disconnected=true;
        synchronized (holds) { for (var hold:holds.values()) hold.latch.countDown(); }
        listener.status("Adapter inspection removed: held calls cancelled, later calls run; SOCKS retained");
    }
    /** Main-thread API; completion means WebView's asynchronous save callback completed. */
    CompletableFuture<String> saveArchive(String path) {
        var result = new CompletableFuture<String>();
        if (closed || archiveOffline || archiveSave != null) {
            result.completeExceptionally(new IllegalStateException("Archive save unavailable"));
            return result;
        }
        archiveSave = result;
        try {
            view.saveWebArchive(path, false, saved -> {
                archiveSave = null;
                if (closed || saved == null || !new File(saved).isFile()
                        || new File(saved).length() == 0) {
                    result.completeExceptionally(new IOException("Archive save failed"));
                } else result.complete(saved);
            });
        } catch (RuntimeException error) {
            archiveSave = null;
            result.completeExceptionally(error);
        }
        return result;
    }

    /**
     * Main-thread API. A new WebView reads the real archive file with no inspector,
     * scripts, or network. This is a terminal offline mode for this lab backend.
     * It is a fixture experiment, not a production archive policy change.
     */
    void loadArchive(String path) {
        if (closed) return;
        archiveOffline = true;
        synchronized (holds) {
            for (var hold : holds.values()) { hold.allow=false; hold.latch.countDown(); }
        }
        for (Call call : calls) call.cancel();
        view.stopLoading();
        container.removeView(view);
        view.destroy();
        listener.title("");
        view = new WebView(activity);
        view.getSettings().setJavaScriptEnabled(false);
        view.getSettings().setDomStorageEnabled(false);
        view.getSettings().setBlockNetworkLoads(true);
        view.getSettings().setAllowFileAccess(true);
        view.getSettings().setAllowContentAccess(false);
        view.getSettings().setAllowFileAccessFromFileURLs(false);
        view.getSettings().setAllowUniversalAccessFromFileURLs(false);
        view.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView source,
                    WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)
                        ? blocked() : null;
            }
        });
        view.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView source, String title) {
                if (!closed && source == view) listener.title(title);
            }
        });
        container.addView(view, new FrameLayout.LayoutParams(-1, -1));
        view.loadUrl(Uri.fromFile(new File(path)).toString());
    }

    boolean isArchiveOffline() {
        return archiveOffline && !view.getSettings().getJavaScriptEnabled()
                && view.getSettings().getBlockNetworkLoads();
    }

    @Override public void close() {
        closed=true;
        if (archiveSave != null) {
            archiveSave.completeExceptionally(new IOException("Viewer closed during archive save"));
            archiveSave = null;
        }
        synchronized (holds) { for (var hold:holds.values()) hold.latch.countDown(); }
        for (Call call:calls) call.cancel();
        if (view != null) { view.stopLoading(); view.destroy(); }
        if (client != null) client.connectionPool().evictAll();
    }
}
