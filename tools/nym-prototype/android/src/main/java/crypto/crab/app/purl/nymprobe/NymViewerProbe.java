package crypto.crab.app.purl.nymprobe;

import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AtomicFile;
import androidx.webkit.WebViewFeature;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/** Slice4, excluded headless viewer composition. Same approved packages/files and SDK. */
public final class NymViewerProbe extends Instrumentation {
    private Bundle args;
    private final JSONObject report=new JSONObject();
    private final JSONArray requests=new JSONArray(), viewers=new JSONArray();
    private final ViewerLease leases=new ViewerLease();
    private NymLifecycleSession nym;
    private HeadlessViewer viewer;
    @Override public void onCreate(Bundle args) { this.args=args; start(); }
    private void checkpoint() {
        AtomicFile file=new AtomicFile(new File(getTargetContext().getNoBackupFilesDir(),"slice1-report.json"));
        FileOutputStream stream=null;
        try { stream=file.startWrite(); stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8)); file.finishWrite(stream); }
        catch(Exception failure) { if(stream!=null)file.failWrite(stream); throw new IllegalStateException(failure); }
    }
    private void phase(String value) throws Exception { report.put("phase",value); checkpoint(); }
    private HeadlessViewer create(boolean nymRoute,boolean headers,boolean tls,String scenario) throws Exception {
        viewer=new HeadlessViewer(getTargetContext(),leases,nymRoute?nym:null,headers,tls);
        viewer.facts.put("scenario",scenario); viewers.put(viewer.facts); checkpoint(); return viewer;
    }
    private JSONObject fetch(String endpoint,Proxy proxy,String phase,int seconds) throws Exception {
        return ProbeRequests.fetch(okhttp3.HttpUrl.get(endpoint),proxy,phase,seconds,requests,this::checkpoint);
    }
    private static String ip(JSONObject row) throws Exception {
        return android.net.InetAddresses.parseNumericAddress(new JSONObject(row.getString("body")).getString("ip")).getHostAddress();
    }
    private void closeViewer() throws Exception { viewer.retire(); checkpoint(); viewer=null; }
    private static String html(String value) { return value.replace("&","&amp;").replace("\"","&quot;").replace("<","&lt;"); }
    private void deniedDestinations(HeadlessViewer view) throws Exception {
        JSONArray denied=new JSONArray();
        for(String authority:new String[]{"127.0.0.1:443","10.0.0.1:443","169.254.169.254:443","localhost:443",
                "[::1]:443","a.onion:443","a.i2p:443","example.invalid:443","zecsite.org:80"}) {
            try(Socket socket=new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1",view.broker.port()),1000); socket.setSoTimeout(3000);
                socket.getOutputStream().write(("CONNECT "+authority+" HTTP/1.1\r\nHost: "+authority+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                byte[] prefix=new byte[12];
                for(int offset=0;offset<prefix.length;) {
                    int count=socket.getInputStream().read(prefix,offset,prefix.length-offset);
                    if(count<0)throw new IOException("Missing CONNECT refusal");
                    offset+=count;
                }
                if(!new String(prefix,StandardCharsets.US_ASCII).startsWith("HTTP/1.1 403"))throw new IOException("Denied CONNECT was not refused");
                denied.put(authority);
            }
        }
        report.put("deniedConnects",denied);
        JSONArray refusedRedirects=new JSONArray();
        for(String location:new String[]{"http://zecsite.org/","https://127.0.0.1/","https://10.0.0.1/",
                "https://a.onion/","https://a.i2p/","https://example.invalid/"}) {
            try { ViewerPolicy.redirect(ViewerPolicy.admit("https://zecsite.org/"),location); throw new IllegalStateException("Wrong-network redirect admitted"); }
            catch(IOException expected) { refusedRedirects.put(location); }
        }
        report.put("controlledRedirectRefusals",refusedRedirects);
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        ViewerCanary canary=null;
        try {
            String endpoint=args.getString("endpoint",""), ipEndpoint=args.getString("ipEndpoint","");
            ViewerPolicy.admit(endpoint); ViewerPolicy.admit(ipEndpoint);
            if(!okhttp3.HttpUrl.get(endpoint).host().equals("zecsite.org") || !okhttp3.HttpUrl.get(ipEndpoint).host().equals("api.ipify.org"))throw new IOException("Selected endpoints changed");
            String runId=args.getString("runId",""); UUID.fromString(runId);
            report.put("slice",4).put("runId",runId).put("sdk","1.21.6").put("uid",android.os.Process.myUid())
                    .put("model",android.os.Build.MODEL).put("androidSdk",android.os.Build.VERSION.SDK_INT)
                    .put("requests",requests).put("viewers",viewers);
            phase("preflight");
            boolean supported=ProbeMain.call(() -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));
            report.put("proxySupported",supported);
            if(!supported || !NymLifecycleSession.listenerRefused())throw new IOException("Proxy unavailable or SDK endpoint occupied");
            var cm=getTargetContext().getSystemService(android.net.ConnectivityManager.class);
            var caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            report.put("activeVpn",caps!=null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN));
            String direct=ip(fetch(ipEndpoint,Proxy.NO_PROXY,"direct-before",20)); report.put("directBefore",direct);
            phase("nym-start");
            nym=new NymLifecycleSession(getTargetContext(),new NymGeneration()); nym.awaitReady();
            report.put("client",nym.facts);
            Proxy socks=new Proxy(Proxy.Type.SOCKS,new InetSocketAddress("127.0.0.1",31561));
            phase("owner-positive");
            String exit=ip(fetch(ipEndpoint,socks,"owner-positive",40)); report.put("nymObservedIp",exit);
            if(exit.equals(direct))throw new IOException("Nym exit not distinguishable from direct control");

            phase("composite-viewer");
            HeadlessViewer composite=create(true,false,false,"composite");
            composite.http.forbiddenWebsiteNeedle=exit;
            try {
                new HeadlessViewer(getTargetContext(),leases,null,false,false);
                throw new IOException("Conflicting Direct viewer admitted");
            } catch(IllegalStateException busy) { report.put("conflictingDirectRefused",true); }
            String nativeIp=HeadlessViewer.unique(ipEndpoint,"native-resource");
            String interceptedIp=HeadlessViewer.unique(ipEndpoint,"intercepted-resource");
            String redirect=HeadlessViewer.unique("https://zecsite.org/default/en","redirect-resource");
            String root=HeadlessViewer.unique("https://api.ipify.org/__purl_fixture","fixture");
            String fixture="<!doctype html><html><head><title>pURL diagnostic</title></head><body>"
                    +"<iframe width=1000 height=240 src=\""+html(nativeIp)+"\"></iframe>"
                    +"<iframe width=1000 height=240 src=\""+html(interceptedIp)+"\"></iframe>"
                    +"<iframe width=1000 height=700 src=\""+html(redirect)+"\"></iframe></body></html>";
            var compositeLoad=composite.begin(root,root,Map.of(interceptedIp,"intercepted-ip",redirect,"website-redirect"),Set.of(nativeIp),fixture);
            composite.facts.put("renderedExitMatches",composite.find(compositeLoad,exit,2));
            deniedDestinations(composite);
            JSONArray wire=composite.http.snapshot(); String finalUrl=null,expectedTitle=null;
            int redirects=0;
            for(int i=0;i<wire.length();i++) {
                JSONObject row=wire.getJSONObject(i);
                if(row.getString("phase").equals("intercepted-ip") && row.optInt("status")==200 && !ip(row).equals(exit))throw new IOException("Intercepted IP mismatch");
                if(row.getString("phase").equals("website-redirect")) {
                    if(row.optInt("status")>=300 && row.optInt("status")<400)redirects++;
                    if(row.optInt("status")==200) {
                        finalUrl=row.getString("url");
                        var title=java.util.regex.Pattern.compile("<title[^>]*>(.*?)</title>",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.DOTALL).matcher(row.getString("body"));
                        if(title.find())expectedTitle=android.text.Html.fromHtml(title.group(1),android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();
                    }
                }
            }
            if(redirects<1 || finalUrl==null || expectedTitle==null || expectedTitle.isBlank())throw new IOException("Expected real HTTPS redirect/title not observed");
            report.put("realRedirectHops",redirects).put("redirectFinalUrl",finalUrl);
            phase("cross-app-window");
            report.put("windowStartedMs",SystemClock.elapsedRealtime()); checkpoint();
            SystemClock.sleep(120000);
            report.put("ownerAfterWindowIp",ip(fetch(ipEndpoint,socks,"owner-after-window",40)));
            if(!report.getString("ownerAfterWindowIp").equals(exit))throw new IOException("Owner exit changed inside viewer window");
            closeViewer();

            phase("native-redirect");
            HeadlessViewer nativeRedirect=create(true,false,false,"native-redirect");
            String nativeStart=HeadlessViewer.unique("https://zecsite.org/default/en","native-redirect");
            String nativeFinal=ViewerPolicy.equivalentRedirect(redirect,finalUrl,nativeStart);
            nativeRedirect.facts.put("nativeRedirectFinalUrl",nativeFinal);
            var nativeRedirectLoad=nativeRedirect.begin(nativeStart,nativeFinal,Map.of(),Set.of(nativeStart,nativeFinal));
            String actualTitle=nativeRedirect.title(nativeRedirectLoad);
            if(!expectedTitle.equals(actualTitle))throw new IOException("Native redirect document title mismatch");
            nativeRedirect.facts.put("titleMatches",true); closeViewer();

            phase("intercepted-load-stop");
            HeadlessViewer intercepted=create(true,true,false,"intercepted-stop");
            String pending=HeadlessViewer.unique(ipEndpoint,"intercepted-stop");
            intercepted.begin(pending,pending,Map.of(pending,"intercepted-stop"),Set.of());
            if(!intercepted.http.headersReached.await(45,TimeUnit.SECONDS) || !intercepted.http.claimStop())throw new IOException("No live intercepted headers barrier");
            closeViewer();
            intercepted.facts.put("stopOwnedCancellation",intercepted.http.barrier.validStop())
                    .put("barrierExpired",intercepted.http.barrier.expiredOrInterrupted());
            if(!intercepted.http.barrier.validStop())throw new IOException("Intercepted barrier, rather than Stop, cancelled load");

            phase("native-load-stop");
            HeadlessViewer nativeStop=create(true,false,true,"native-stop");
            String tls=HeadlessViewer.unique(ipEndpoint,"native-stop");
            nativeStop.begin(tls,tls,Map.of(),Set.of(tls));
            if(!nativeStop.broker.tlsReached.await(45,TimeUnit.SECONDS) || nativeStop.broker.heldTlsFirstByte!=22
                    || !nativeStop.stopNativeAtCheckpoint())throw new IOException("No live original native TLS checkpoint");
            int closedPort=nativeStop.broker.port();
            closeViewer();
            nativeStop.facts.put("stopOwnedCancellation",nativeStop.broker.tlsStopValid())
                    .put("barrierExpired",nativeStop.broker.tlsBarrierFailed()).put("tlsFirstByte",nativeStop.broker.heldTlsFirstByte)
                    .put("stoppedConnectionId",nativeStop.broker.stoppedConnectionId());
            if(!nativeStop.broker.tlsStopValid())throw new IOException("Original native Stop claim lost");

            phase("native-fallback-controls");
            canary=new ViewerCanary(); String canaryUrl=canary.url();
            HeadlessViewer directCanary=create(false,false,false,"canary-direct-before");
            directCanary.awaitError(directCanary.canary(canaryUrl));
            if(canary.accepts.get()<1)throw new IOException("Canary lacks positive direct control");
            closeViewer();
            int before=canary.accepts.get();
            HeadlessViewer unavailable=create(false,false,false,"unavailable-proxy-control");
            unavailable.faultProxy(closedPort);
            unavailable.awaitError(unavailable.canary(canaryUrl)); SystemClock.sleep(500);
            report.put("canaryBeforeFault",before).put("canaryAfterFault",canary.accepts.get());
            if(canary.accepts.get()!=before)throw new IOException("Native fallback/bypass reached own canary");
            closeViewer(); SystemClock.sleep(1000);
            if(canary.accepts.get()!=before)throw new IOException("Late old renderer used cleared route");
            report.put("canaryAfterClear",canary.accepts.get());
            HeadlessViewer after=create(false,false,false,"direct-after-clear");
            after.awaitError(after.canary(canaryUrl));
            if(canary.accepts.get()<=before)throw new IOException("Canary after-control missing");
            report.put("canaryAfterPositive",canary.accepts.get());
            String directNative=HeadlessViewer.unique(ipEndpoint,"direct-native-after");
            var directLoad=after.begin(directNative,directNative,Map.of(),Set.of(directNative));
            after.facts.put("renderedDirectMatches",after.find(directLoad,direct,1));
            closeViewer(); canary.close(); canary=null;

            phase("client-stop");
            nym.stop(false,true); checkpoint();
            try { fetch(ipEndpoint,socks,"unavailable",5); throw new IOException("Stopped SDK delivered HTTP"); }
            catch(java.net.SocketException expected) { report.put("listenerRefusedAfterStop",true); }
            report.put("directAfter",ip(fetch(ipEndpoint,Proxy.NO_PROXY,"direct-after",20)));
            if(!report.getString("directAfter").equals(direct))throw new IOException("Direct baseline changed");
            report.put("result","VIEWER_SEQUENCE_COMPLETED"); phase("complete");
            result.putString("result","VIEWER_SEQUENCE_COMPLETED");
        } catch(Throwable failure) {
            try { report.put("result","FAILED").put("failure",failure.toString()); } catch(Exception ignored){}
            result.putString("failure",failure.toString());
        } finally {
            if(viewer!=null)try { viewer.retire(); } catch(Exception cleanup) { try{report.put("viewerCleanupFailure",cleanup.toString());}catch(Exception ignored){} }
            if(canary!=null)try{canary.close();}catch(Exception ignored){}
            if(nym!=null)nym.abandon();
            checkpoint(); finish(report.optString("result").equals("VIEWER_SEQUENCE_COMPLETED")?0:1,result);
        }
    }
}
