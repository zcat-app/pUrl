package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import okhttp3.Call;
import okhttp3.ConnectionPool;
import okhttp3.EventListener;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

/** Buffered diagnostic interception, with an original generation gate at every hop. */
final class ViewerHttp {
    record Resource(int status, byte[] bytes, URI finalUrl) {}
    private final Object lock = new Object();
    private final BooleanSupplier current;
    private final long generation;
    private final Set<Call> calls = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ConcurrentLinkedQueue<JSONObject> completed = new ConcurrentLinkedQueue<>();
    private final ConnectionPool pool = new ConnectionPool(0,1,TimeUnit.SECONDS);
    private final OkHttpClient base = new OkHttpClient.Builder()
            .proxy(new Proxy(Proxy.Type.SOCKS,new InetSocketAddress("127.0.0.1",31561)))
            .connectionPool(pool).followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .connectTimeout(30,TimeUnit.SECONDS).readTimeout(40,TimeUnit.SECONDS).callTimeout(40,TimeUnit.SECONDS).build();
    private int active;
    private boolean retired;
    private final boolean holdHeaders;
    volatile String forbiddenWebsiteNeedle;
    final CountDownLatch headersReached = new CountDownLatch(1), release = new CountDownLatch(1);
    final NymFetchBarrier barrier = new NymFetchBarrier();
    ViewerHttp(BooleanSupplier current, long generation, boolean holdHeaders) {
        this.current=current; this.generation=generation; this.holdHeaders=holdHeaders;
    }
    private void requireCurrent() throws IOException {
        if (retired || !current.getAsBoolean()) throw new IOException("Original viewer route retired");
    }
    Resource fetch(String entered, String phase) throws Exception {
        synchronized(lock) { requireCurrent(); active++; }
        try {
            URI url=ViewerPolicy.admit(entered);
            String requestId=UUID.randomUUID().toString();
            for(int hop=0;hop<5;hop++) {
                JSONObject row=new JSONObject().put("phase",phase).put("url",url.toString()).put("hop",hop)
                        .put("generation",generation).put("proxy","SOCKS").put("requestId",requestId);
                JSONArray dns=new JSONArray(),connects=new JSONArray();
                row.put("dnsLookups",dns).put("connects",connects);
                long started=System.nanoTime();
                Call call=null;
                try {
                    synchronized(lock) { requireCurrent(); }
                    ViewerPolicy.admit(url.toString());
                    OkHttpClient client=base.newBuilder().eventListener(new EventListener() {
                        @Override public void dnsStart(Call c,String domain) { dns.put(domain); }
                        @Override public void connectStart(Call c,InetSocketAddress address,Proxy proxy) { connects.put(address+" via "+proxy.type()); }
                        @Override public void requestHeadersEnd(Call c,Request request) {
                            if(!holdHeaders)return;
                            barrier.headersReached(); headersReached.countDown();
                            try { if(!release.await(10,TimeUnit.SECONDS)) { barrier.expired(); c.cancel(); } }
                            catch(InterruptedException error) { barrier.interrupted(); c.cancel(); Thread.currentThread().interrupt(); }
                        }
                    }).build();
                    call=client.newCall(new Request.Builder().url(url.toString()).header("X-Purl-Probe-Id",requestId)
                            .header("Cache-Control","no-cache, no-store").header("Connection","close").build());
                    synchronized(lock) { requireCurrent(); calls.add(call); }
                    try(Response response=call.execute()) {
                        synchronized(lock) { requireCurrent(); }
                        row.put("status",response.code());
                        if(dns.length()!=0)throw new IOException("Local destination DNS callback");
                        if(response.code()>=300 && response.code()<400) {
                            String location=response.header("Location");
                            row.put("location",location);
                            url=ViewerPolicy.redirect(url,location); // Before constructing the next Call.
                            row.put("next",url.toString());
                            continue;
                        }
                        if(response.code()!=200 || response.body()==null)throw new IOException("Expected bounded HTTP200");
                        var source=response.body().source();
                        if(source.request(262145))throw new IOException("Response exceeds256KiB");
                        byte[] bytes=source.readByteArray();
                        synchronized(lock) { requireCurrent(); }
                        String body=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
                        if(phase.equals("website-redirect") && forbiddenWebsiteNeedle!=null && body.contains(forbiddenWebsiteNeedle)) {
                            throw new IOException("Website would confound rendered IP attribution");
                        }
                        row.put("bytes",bytes.length).put("body",body.substring(0,Math.min(body.length(),4096)));
                        return new Resource(response.code(),bytes,url);
                    }
                } catch(Exception error) {
                    row.put("failureType",error.getClass().getName());
                    throw error;
                } finally {
                    if(call!=null) synchronized(lock) { calls.remove(call); }
                    row.put("elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));
                    completed.add(row);
                }
            }
            throw new IOException("Redirect hop bound");
        } finally { synchronized(lock) { active--; lock.notifyAll(); } }
    }
    boolean claimStop() {
        synchronized(lock) {
            return calls.size()==1 && !calls.iterator().next().isCanceled() && barrier.claimStop();
        }
    }
    boolean retire() throws InterruptedException {
        ArrayList<Call> original;
        synchronized(lock) { retired=true; original=new ArrayList<>(calls); }
        for(Call call:original)call.cancel();
        release.countDown();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        synchronized(lock) {
            while(active!=0 && System.nanoTime()<deadline) TimeUnit.NANOSECONDS.timedWait(lock,Math.max(1,deadline-System.nanoTime()));
            if(active!=0 || !calls.isEmpty())return false;
        }
        pool.evictAll(); base.dispatcher().executorService().shutdown();
        return true;
    }
    JSONArray snapshot() { return new JSONArray(new ArrayList<>(completed)); }
}
