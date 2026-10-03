package crypto.crab.purl.lab;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.FrameLayout;
import com.acsbendi.requestinspectorwebview.RequestInspectorWebViewClient;
import com.acsbendi.requestinspectorwebview.WebViewRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Minimal adapter mechanism, not a copy of production lifecycle/cookie policy. */
public final class AdapterBackend implements LabBackend {
    private final Map<String, Hold> holds = new LinkedHashMap<>();
    private final Set<Call> calls = ConcurrentHashMap.newKeySet();
    private WebView view;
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
        var builder = new OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS)
                .connectTimeout(5, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS);
        builder.proxy(config.proxyPort > 0
                ? new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(config.proxyHost, config.proxyPort))
                : Proxy.NO_PROXY);
        client=builder.build();
        view=new WebView(activity);
        view.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView source, String title) { if (!closed) listener.title(title); }
        });
        view.setWebViewClient(new RequestInspectorWebViewClient(view) {
            @Override public WebResourceResponse shouldInterceptRequest(WebView source, WebViewRequest request) {
                if (!(request.getUrl().startsWith("http://") || request.getUrl().startsWith("https://"))) return null;
                Call call=null;
                try {
                    if (!checkpoint("REQUEST", request, "Captured body: " + request.getBody())) return blocked();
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
                    if (closed) { call.cancel(); return blocked(); }
                    try (var response=call.execute()) {
                        if (!checkpoint("RESPONSE", request, "HTTP " + response.code()
                                + "\nFinal transport URL: " + response.request().url()
                                + "\n" + response.headers())) return blocked();
                        // Tiny synthetic pages only: bounded buffering simplifies prototype ownership.
                        var buffer=new java.io.ByteArrayOutputStream();
                        var stream=response.body().byteStream();
                        byte[] chunk=new byte[4096]; int count;
                        while ((count=stream.read(chunk)) != -1) {
                            if (closed || buffer.size()+count > 65536) throw new IOException("Lab response limit");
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
        listener.status("Adapter ready; captured HTTP only, bounded fixture bodies; no production cookie/lifecycle policy");
        listener.ready();
    }
    private boolean checkpoint(String stage, WebViewRequest request, String details) throws InterruptedException {
        Hold hold; String id;
        synchronized (holds) {
            if (closed) return false;
            if (!paused || disconnected) return true;
            if (holds.size() >= 128) return false;
            id="adapter-" + (++sequence); hold=new Hold(); holds.put(id,hold);
            listener.checkpoint(id,stage,request.getMethod(),request.getUrl(),details);
        }
        boolean signalled=hold.latch.await(60, TimeUnit.SECONDS);
        synchronized (holds) { holds.remove(id); }
        listener.resolved(id);
        if (!signalled && !closed) listener.status("Adapter checkpoint timed out and was cancelled");
        return signalled && hold.allow && !closed;
    }
    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(
                "Lab request cancelled".getBytes(StandardCharsets.UTF_8)));
    }
    @Override public void load(String url) { if (!closed) view.loadUrl(url); }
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
    @Override public void close() {
        closed=true;
        synchronized (holds) { for (var hold:holds.values()) hold.latch.countDown(); }
        for (Call call:calls) call.cancel();
        if (view != null) { view.stopLoading(); view.destroy(); }
        if (client != null) client.connectionPool().evictAll();
    }
}
