package crypto.crab.app.purl.nymprobe;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import org.json.JSONArray;

/** Labelled original-header checkpoint, never a delayed destination or a production retry. */
final class PhoneOwnedControl {
    final JSONArray rows=new JSONArray();
    final CountDownLatch headers=new CountDownLatch(1),release=new CountDownLatch(1);
    final NymFetchBarrier barrier=new NymFetchBarrier();
    final Thread caller;
    private volatile Call originalCall;
    volatile Throwable failure;
    volatile boolean stopClaim;
    PhoneOwnedControl(PhoneRoute original,String endpoint) {
        caller=new Thread(() -> {
            try(PhoneControls.Permit permit=original.controls.permit()) {
                ProbeRequests.fetch(okhttp3.HttpUrl.get(endpoint),new java.net.Proxy(java.net.Proxy.Type.SOCKS,
                        new java.net.InetSocketAddress("127.0.0.1",31561)),"ownership-active",40,rows,() -> {},new ProbeRequests.Hooks() {
                    @Override public void register(Call call) throws java.io.IOException { originalCall=call;permit.register(call); }
                    @Override public void headersSent(Call call) {
                        barrier.headersReached();headers.countDown();
                        try { if(!release.await(10,TimeUnit.SECONDS)) { barrier.expired();call.cancel(); } }
                        catch(InterruptedException error) { barrier.interrupted();call.cancel();Thread.currentThread().interrupt(); }
                    }
                });
            }catch(Throwable error) { failure=error; }
        },"nym-owned-phone-control");
    }
    void claimStop() { stopClaim=caller.isAlive() && originalCall!=null && !originalCall.isCanceled() && barrier.claimStop(); }
    boolean finish() throws InterruptedException { release.countDown();caller.join(5000);return !caller.isAlive(); }
}
