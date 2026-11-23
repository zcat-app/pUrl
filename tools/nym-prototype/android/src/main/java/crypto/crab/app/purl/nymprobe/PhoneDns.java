package crypto.crab.app.purl.nymprobe;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.DnsResolver;
import android.net.Network;
import android.os.CancellationSignal;
import android.os.SystemClock;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/** Exact generated-name DNS controls. No generic resolver or extra destination capability. */
final class PhoneDns {
    static final String SUFFIX=".dnsleak.dk-cph-conncheck-001.mullvad.net";
    static String name(String id) {
        if(id==null || !id.matches("[0-9a-f]{32}"))throw new IllegalArgumentException("Fresh DNS token required");
        return id+SUFFIX;
    }
    static JSONObject android(Context context,String id) throws Exception {
        String name=name(id);Network network=context.getSystemService(ConnectivityManager.class).getActiveNetwork();
        if(network==null)throw new IOException("No original Network");
        JSONObject result=new JSONObject().put("name",name).put("network",network.toString());
        CountDownLatch done=new CountDownLatch(1);CancellationSignal cancellation=new CancellationSignal();
        DnsResolver.getInstance().query(network,name,DnsResolver.FLAG_NO_RETRY,
                Runnable::run,cancellation,new DnsResolver.Callback<List<InetAddress>>() {
                    @Override public void onAnswer(List<InetAddress> addresses,int rcode) {
                        synchronized(result) { try{result.put("rcode",rcode).put("answers",addresses.size());}catch(Exception ignored){} }done.countDown();
                    }
                    @Override public void onError(DnsResolver.DnsException error) {
                        synchronized(result) { try{result.put("error",error.toString());}catch(Exception ignored){} }done.countDown();
                    }
                });
        if(!done.await(20,TimeUnit.SECONDS)) { cancellation.cancel();throw new IOException("Android DNS control deadline; netd retirement unproven"); }
        return result;
    }
    static JSONObject nym(String id,PhoneRoute route) throws Exception {
        NymLifecycleSession original=route.nym;
        String name=name(id);if(!original.admits())throw new IOException("Original Nym route invalid");
        long began=SystemClock.elapsedRealtime();
        JSONObject result=new JSONObject().put("name",name).put("socksConnected",false);
        // java.net SOCKS with an unresolved endpoint sends this literal name via ATYP3.
        // No HTTP/TLS bytes follow the SOCKS connection response.
        try(PhoneControls.Permit permit=route.controls.permit();Socket socket=new Socket(new Proxy(Proxy.Type.SOCKS,new InetSocketAddress("127.0.0.1",31561)))) {
            permit.register(socket);socket.setSoTimeout(20000);
            socket.connect(InetSocketAddress.createUnresolved(name,443),20000);
            result.put("socksConnected",true);
            long holdUntil=SystemClock.elapsedRealtime()+5000;
            while(SystemClock.elapsedRealtime()<holdUntil) {
                if(!original.admits() || socket.isClosed())throw new IOException("Original DNS control revoked");
                SystemClock.sleep(100);
            }
            result.put("noPayloadHoldMs",5000);
        } catch(IOException failure) { result.put("connectionFailure",failure.toString()); }
        if(!original.admits())throw new IOException("Original route lost during DNS control");
        return result.put("elapsedMs",SystemClock.elapsedRealtime()-began);
    }
    private PhoneDns() {}
}
