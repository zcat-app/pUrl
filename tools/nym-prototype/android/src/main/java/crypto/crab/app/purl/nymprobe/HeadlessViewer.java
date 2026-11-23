package crypto.crab.app.purl.nymprobe;

import android.content.Context;
import android.net.http.SslError;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

/** No Activity/window or JavaScript. Diagnostic fixture URLs are exact one-load capabilities. */
final class HeadlessViewer {
    private final ViewerLease registry;
    final long token;
    final ViewerHttp http;
    final ViewerBroker broker;
    final JSONObject facts=new JSONObject();
    private final AtomicBoolean alive=new AtomicBoolean(true);
    private final NymLifecycleSession nym;
    private WebView web;
    private volatile Load workload;
    private final ConcurrentLinkedQueue<Load> loads=new ConcurrentLinkedQueue<>();
    private boolean finished;
    private boolean clearRequested;
    private static ProxyController proxy() {
        if(WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE))return ProxyController.getInstance();
        throw new IllegalStateException("Proxy override unavailable");
    }
    HeadlessViewer(Context context,ViewerLease registry,NymLifecycleSession nym,boolean holdHeaders,boolean holdTls) throws Exception {
        this.registry=registry; this.nym=nym; token=registry.acquire();
        try {
            http=nym==null?null:new ViewerHttp(this::current,nym.generation,holdHeaders);
            broker=nym==null?null:new ViewerBroker(() -> alive.get() && nym.admits(),holdTls);
            facts.put("token",token).put("route",nym==null?"DIRECT":"NYM").put("generation",nym==null?0:nym.generation);
            ProbeMain.call(() -> {
                web=new WebView(context);
                var settings=web.getSettings();
                settings.setJavaScriptEnabled(false);
                settings.setBlockNetworkLoads(true);
                settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
                settings.setDomStorageEnabled(false); settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                settings.setSafeBrowsingEnabled(false); // Excluded experiment: do not admit additional platform destinations.
                CookieManager.getInstance().setAcceptCookie(false);
                web.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080,android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(1920,android.view.View.MeasureSpec.EXACTLY));
                web.layout(0,0,1080,1920);
                facts.put("userAgent",settings.getUserAgentString()).put("scriptsOff",!settings.getJavaScriptEnabled())
                        .put("headless",true).put("safeBrowsingDiagnosticDisabled",true);
                web.setWebViewClient(new Client());
                return null;
            });
            CountDownLatch applied=new CountDownLatch(1);
            ProbeMain.call(() -> {
                if(broker!=null)proxy().setProxyOverride(new ProxyConfig.Builder()
                        .addProxyRule("http://127.0.0.1:"+broker.port()).removeImplicitRules().build(),
                        command -> new android.os.Handler(android.os.Looper.getMainLooper()).post(command),() -> {
                            registry.applied(token); applied.countDown();
                        });
                else { registry.applied(token); applied.countDown(); }
                return null;
            });
            if(!applied.await(10,TimeUnit.SECONDS) || !current())throw new IOException("Proxy apply unavailable or stale");
            facts.put("proxyApplied",true);
        } catch(Exception error) { registry.blocked(token); alive.set(false); throw error; }
    }
    boolean current() { return alive.get() && registry.admits(token) && (nym==null || nym.admits()); }
    void attachTo(android.view.ViewGroup parent) throws Exception {
        ProbeMain.call(() -> {
            if(!current())throw new IOException("Stale renderer attachment");
            parent.addView(web,new android.view.ViewGroup.LayoutParams(-1,200));
            facts.put("headless",false).put("ownedActivityAttached",true);
            return null;
        });
    }
    boolean stopNativeAtCheckpoint() {
        return broker!=null && broker.stopHeldTls(() -> { alive.set(false); registry.retire(token); });
    }
    static String unique(String endpoint,String label) {
        return okhttp3.HttpUrl.get(endpoint).newBuilder().addQueryParameter("purl_case",label)
                .addQueryParameter("purl_probe_id",UUID.randomUUID().toString()).build().toString();
    }
    Load begin(String url,String finalUrl,Map<String,String> intercepted,Set<String> nativeUrls) throws Exception {
        return begin(url,finalUrl,intercepted,nativeUrls,null);
    }
    Load begin(String url,String finalUrl,Map<String,String> intercepted,Set<String> nativeUrls,String fixture) throws Exception {
        if(!current())throw new IOException("Viewer admission closed");
        Load next=new Load(url,finalUrl,intercepted,nativeUrls,fixture);
        loads.add(next);
        ProbeMain.call(() -> {
            if(!current())throw new IOException("Stale explicit Load");
            workload=next; web.getSettings().setBlockNetworkLoads(false);
            web.loadUrl(url,Map.of("Cache-Control","no-cache, no-store"));
            return null;
        });
        return next;
    }
    void awaitSuccess(Load load) throws Exception {
        if(!load.done.await(90,TimeUnit.SECONDS))throw new IOException("WebView load deadline");
        if(!load.errors.isEmpty())throw new IOException("WebView load failed: "+load.errors);
        if(!current() || workload!=load || !load.pageFinished)throw new IOException("Stale document completion");
    }
    int find(Load load,String text,int expected) throws Exception {
        awaitSuccess(load);
        CountDownLatch found=new CountDownLatch(1);
        int[] matches={0};
        ProbeMain.call(() -> {
            if(!current() || workload!=load)throw new IOException("Stale find");
            web.clearMatches();
            web.setFindListener((active,count,done) -> { if(done)load.findMatches=count; if(done && count>=expected) { matches[0]=count; found.countDown(); } });
            web.findAllAsync(text);
            return null;
        });
        if(!found.await(10,TimeUnit.SECONDS))throw new IOException("Rendered text not found with scripts off");
        ProbeMain.call(() -> { web.setFindListener(null); return null; });
        if(matches[0]!=expected)throw new IOException("Unexpected rendered text count");
        return matches[0];
    }
    String title(Load load) throws Exception {
        awaitSuccess(load);
        return ProbeMain.call(() -> web.getTitle());
    }
    void faultProxy(int closedPort) throws Exception {
        if(nym!=null || !current())throw new IOException("Fault control requires an otherwise idle diagnostic owner");
        CountDownLatch applied=new CountDownLatch(1);
        ProbeMain.call(() -> {
            proxy().setProxyOverride(new ProxyConfig.Builder()
                    .addProxyRule("http://127.0.0.1:"+closedPort).removeImplicitRules().build(),
                    command -> new android.os.Handler(android.os.Looper.getMainLooper()).post(command),applied::countDown);
            return null;
        });
        if(!applied.await(10,TimeUnit.SECONDS))throw new IOException("Fault proxy apply deadline");
        facts.put("faultUnavailableProxy",true);
    }
    Load canary(String exactOwnedUrl) throws Exception {
        if(nym!=null)throw new IOException("Canary is an unfiltered engine control, not Nym destination admission");
        var url=new java.net.URI(exactOwnedUrl);
        if(!"https".equals(url.getScheme()) || !"127.0.0.1".equals(url.getHost()) || url.getPort()<1
                || url.getRawUserInfo()!=null || url.getRawFragment()!=null)throw new IOException("Exact numeric own canary required");
        return begin(exactOwnedUrl,exactOwnedUrl,Map.of(),Set.of(exactOwnedUrl));
    }
    void awaitError(Load load) throws Exception {
        if(!load.done.await(15,TimeUnit.SECONDS) || load.errors.isEmpty())throw new IOException("Expected browser connection error");
        facts.put("expectedNetworkErrors",new JSONArray(new java.util.ArrayList<>(load.errors)));
    }
    JSONObject retire() throws Exception {
        if(finished)return facts;
        if(clearRequested)throw new IOException("Original proxy clear is quarantined; no repeated clear");
        alive.set(false); registry.retire(token);
        ProbeMain.call(() -> { if(web!=null) { web.getSettings().setBlockNetworkLoads(true); web.stopLoading(); } return null; });
        boolean calls=http==null || http.retire();
        if(broker!=null)broker.close();
        boolean brokerStopped=broker==null || broker.awaitStopped();
        ProbeMain.call(() -> { if(web!=null) { if(web.getParent() instanceof android.view.ViewGroup parent)parent.removeView(web); web.destroy(); web=null; } return null; });
        facts.put("destroyed",true).put("callsRetired",calls).put("brokerRetired",brokerStopped);
        JSONArray loadFacts=new JSONArray();
        for(Load load:loads)loadFacts.put(new JSONObject().put("url",load.url).put("finalUrl",load.finalUrl)
                .put("pageFinished",load.pageFinished).put("findMatches",load.findMatches)
                .put("errors",new JSONArray(new java.util.ArrayList<>(load.errors)))
                .put("refusedUrls",new JSONArray(new java.util.ArrayList<>(load.refusedUrls)))
                .put("finishedUrls",new JSONArray(new java.util.ArrayList<>(load.finishedUrls))));
        facts.put("loads",loadFacts);
        if(http!=null)facts.put("http",http.snapshot());
        if(broker!=null)facts.put("native",broker.snapshot());
        registry.clearing(token,true,calls,brokerStopped);
        clearRequested=true;
        CountDownLatch cleared=new CountDownLatch(1);
        ProbeMain.call(() -> {
            proxy().clearProxyOverride(command -> new android.os.Handler(android.os.Looper.getMainLooper()).post(command),() -> {
                registry.cleared(token); cleared.countDown();
            });
            return null;
        });
        if(!cleared.await(10,TimeUnit.SECONDS)) { registry.blocked(token); throw new IOException("Proxy clear deadline: slot quarantined"); }
        facts.put("proxyCleared",true); finished=true;
        return facts;
    }
    private static WebResourceResponse denied() {
        return new WebResourceResponse("text/plain","UTF-8",403,"Refused",Map.of(),new ByteArrayInputStream(new byte[0]));
    }
    private final class Client extends WebViewClient {
        @Override public boolean onRenderProcessGone(WebView view,android.webkit.RenderProcessGoneDetail detail) {
            Load original=workload;
            if(original!=null) { original.errors.add("renderer-gone:"+detail.didCrash()); original.done.countDown(); }
            if(alive.getAndSet(false))registry.retire(token);
            if(broker!=null)broker.close();
            return true;
        }
        @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
            Load original=workload;
            String url=request.getUrl().toString();
            return original==null || !current() || (!original.nativeUrls.contains(url) && !original.intercepted.containsKey(url)
                    && !(original.fixture!=null && original.url.equals(url)));
        }
        @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request) {
            Load original=workload;
            String url=request.getUrl().toString();
            if(original==null || !current())return denied();
            boolean canary=nym==null && original.nativeUrls.contains(url);
            try { if(!canary)ViewerPolicy.admit(url); }
            catch(IOException refused) { original.refusedUrls.add(url.substring(0,Math.min(url.length(),256))); return denied(); }
            try {
                if(original.fixture!=null && original.url.equals(url)) {
                    return new WebResourceResponse("text/html","UTF-8",200,"Fixture",Map.of("Cache-Control","no-store",
                            "Content-Security-Policy","default-src 'none'; frame-src https://api.ipify.org https://zecsite.org; script-src 'none'"),
                            new ByteArrayInputStream(original.fixture.getBytes(StandardCharsets.UTF_8)));
                }
                if(original.nativeUrls.contains(url))return null;
                String phase=original.intercepted.get(url);
                if(phase==null || http==null)return denied();
                ViewerHttp.Resource response=http.fetch(url,phase);
                if(!current() || workload!=original)return denied();
                return new WebResourceResponse("text/plain","UTF-8",response.status(),"HTTP response",
                        Map.of("Cache-Control","no-store"),new ByteArrayInputStream(response.bytes()));
            } catch(Exception error) { original.errors.add(error.toString()); original.done.countDown(); return denied(); }
        }
        @Override public void onPageFinished(WebView view,String url) {
            Load original=workload;
            if(original!=null)original.finishedUrls.add(url);
            if(original!=null && original.finalUrl.equals(url) && current()) { original.pageFinished=true; original.done.countDown(); }
        }
        @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error) {
            fail(request.getUrl().toString(),"network:"+error.getErrorCode());
        }
        @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response) {
            fail(request.getUrl().toString(),"HTTP:"+response.getStatusCode());
        }
        @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error) {
            handler.cancel(); fail(error.getUrl(),"SSL:"+error.getPrimaryError());
        }
        private void fail(String url,String error) {
            Load original=workload;
            if(original!=null && (original.nativeUrls.contains(url) || original.intercepted.containsKey(url))) {
                original.errors.add(error); original.done.countDown();
            }
        }
    }
    static final class Load {
        final String url,finalUrl;
        final Map<String,String> intercepted;
        final Set<String> nativeUrls;
        final String fixture;
        final CountDownLatch done=new CountDownLatch(1);
        final ConcurrentLinkedQueue<String> errors=new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<String> finishedUrls=new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<String> refusedUrls=new ConcurrentLinkedQueue<>();
        volatile boolean pageFinished;
        volatile int findMatches;
        Load(String url,String finalUrl,Map<String,String> intercepted,Set<String> nativeUrls,String fixture) {
            this.url=url;this.finalUrl=finalUrl;this.intercepted=Map.copyOf(intercepted);this.nativeUrls=Set.copyOf(nativeUrls);
            this.fixture=fixture;
        }
    }
}
