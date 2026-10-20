package crypto.crab.app.purl.i2p;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.SystemClock;
import crypto.crab.app.purl.dnsvpn.DnsVpnTrialService;
import java.io.IOException;
import java.net.InetAddress;

/** Excluded emulator-only capability; no page resolver, fallback, query worker or packet forwarding. */
public final class DnsVpnSeedPermit {
    private static final String DESCRIPTOR="purl.P053.OriginalSeedFetch";
    private static final int BEGIN=IBinder.FIRST_CALL_TRANSACTION, RETURNED=BEGIN+1;
    private static volatile Guard active;
    private DnsVpnSeedPermit() { }

    /** Called only by the original trial Service after it captures the pre-TUN network. */
    public static void guardStarted(Context context, DnsVpnTrialService.Session session, Network underlying) throws IOException {
        if(Looper.myLooper()!=Looper.getMainLooper() || active!=null) throw new IOException("Single main-thread guard owner");
        active=new Guard(context.getApplicationContext(),session,underlying);
        active.requireUnderlying();
    }
    public static synchronized Bundle observation() {
        final var result=new Bundle(); final var guard=active;
        if(guard==null)return result;
        result.putLong("underlying",guard.underlying.getNetworkHandle());
        final var permit=guard.permit;
        if(permit!=null)synchronized(permit){
            result.putInt("workerPid",permit.worker.pid);result.putLong("workerTicks",permit.worker.startTicks);
            result.putBoolean("began",permit.began);result.putBoolean("returned",permit.returned);
            result.putLong("lookupBegan",permit.beganAt);result.putLong("lookupReturned",permit.returnedAt);
            result.putLong("lookupBeganWall",permit.beganWall);result.putLong("lookupReturnedWall",permit.returnedWall);
            result.putInt("addresses",permit.addresses);result.putLong("lookupMs",permit.returnedAt-permit.beganAt);
        }
        return result;
    }
    /** Original authenticated RUN only. A UI/Intent hostname cannot mint this token. */
    static IBinder claimRun(Bundle original) {
        try {
            if(Looper.myLooper()!=Looper.getMainLooper() || active==null)throw new IOException("Guard absent");
            final var guard=active;
            if(guard.permit!=null)throw new IOException("Original RUN already claimed");
            final Network vpn=original.getParcelable("network");
            final int pid=original.getInt("pid",-1);
            final long ticks=original.getLong("ticks",-1);
            if(!I2pPreparationProtocol.nonce(original.getString("epoch")) || !I2pPreparationProtocol.nonce(original.getString("nonce"))
                    || !I2pPreparationProtocol.boot().equals(original.getString("boot"))
                    || original.getInt("parentPid",-1)!=Process.myPid()
                    || I2pProcessIdentity.read(Process.myPid(),Process.myUid()).startTicks!=original.getLong("parentTicks",-1)
                    || original.getLong("confirmedStart",-1)<guard.session.startedMs
                    || original.getLong("confirmedStart",-1)>SystemClock.elapsedRealtime())throw new IOException("Original preparation required");
            final var worker=I2pProcessIdentity.read(pid,Process.myUid());
            if(worker.startTicks!=ticks || !I2pPreparationProtocol.processName(pid).equals(guard.context.getPackageName()+I2pPreparationProtocol.PROCESS_SUFFIX))
                throw new IOException("Original worker required");
            guard.require(vpn);
            return guard.permit=new Permit(guard,vpn,worker);
        }catch(Exception refused){throw new IllegalStateException("Original seed capability refused",refused);}
    }
    static InetAddress[] resolve(IBinder permit,String host,int port,I2pCountedTlsChannel.FetchWindow window) throws IOException {
        if(permit==null || window==null || !"reseed.stormycloud.org".equals(host) || port!=443)
            throw new IOException("Only original pinned seed fetch");
        window.check();
        final Network network=exchange(permit,BEGIN,0);
        window.check();
        // Synchronous, inside the original private fetch thread and its independently watched slot.
        // No resolver thread, fresh deadline, retry, cached address or alternate network is supplied.
        final InetAddress[] result;
        try { result=network.getAllByName(host); }
        catch (IOException | RuntimeException refused) {
            // Fixed seed and excluded diagnostic only. Never report success or extend the slot.
            try { android.util.Log.i("PurlDnsVpn053",new org.json.JSONObject().put("event","i2p_seed_lookup_failure")
                    .put("type",refused.getClass().getSimpleName()).put("detail",refused.getMessage())
                    .put("worker_pid",Process.myPid()).put("elapsed_ms",SystemClock.elapsedRealtime()).toString()); }
            catch (org.json.JSONException ignored) { }
            throw refused;
        }
        window.check();
        if(result==null || result.length<1 || result.length>64)throw new IOException("Trial resolver answer bound");
        exchange(permit,RETURNED,result.length); window.check();
        return result;
    }
    private static Network exchange(IBinder binder,int code,int count)throws IOException {
        final var request=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            request.writeInterfaceToken(DESCRIPTOR);request.writeInt(count);
            if(!binder.transact(code,request,reply,0))throw new IOException("Original guard capability unavailable");
            reply.readException();
            return Network.CREATOR.createFromParcel(reply);
        }catch(android.os.RemoteException|RuntimeException refused){throw new IOException("Original guard capability lost",refused);}
        finally{request.recycle();reply.recycle();}
    }
    private static final class Guard {
        final Context context;final ConnectivityManager connectivity;final DnsVpnTrialService.Session session;final Network underlying;
        volatile Permit permit;
        Guard(Context context,DnsVpnTrialService.Session session,Network underlying)throws IOException {
            this.context=context;this.session=session;this.underlying=underlying;connectivity=context.getSystemService(ConnectivityManager.class);
            if(connectivity==null || underlying==null || session==null)throw new IOException("Original underlying owner absent");
        }
        void requireUnderlying()throws IOException {
            final var caps=connectivity.getNetworkCapabilities(underlying);
            if(caps==null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED))throw new IOException("Original underlying network lost");
        }
        void require(Network vpn)throws IOException {
            requireUnderlying();final var snapshot=session.snapshot();
            if(snapshot.closed || snapshot.revoked || snapshot.deadline || snapshot.failure!=null
                    || !session.resolverGuardCurrent() || SystemClock.elapsedRealtime()-session.startedMs>=DnsVpnTrialService.MAX_LIFETIME_MS)
                throw new IOException("Original guard lost");
            if(vpn==null)throw new IOException("Original preparation VPN absent");
            final var caps=connectivity.getNetworkCapabilities(vpn);
            if(vpn==null || !vpn.equals(connectivity.getActiveNetwork()) || caps==null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                throw new IOException("Original preparation VPN lost");
        }
    }
    private static final class Permit extends Binder {
        final Guard guard;final Network vpn;final I2pProcessIdentity.Snapshot worker;
        boolean began,returned;int addresses;long beganAt,returnedAt,beganWall,returnedWall;
        Permit(Guard guard,Network vpn,I2pProcessIdentity.Snapshot worker){this.guard=guard;this.vpn=vpn;this.worker=worker;}
        @Override protected synchronized boolean onTransact(int code,Parcel request,Parcel reply,int flags)throws android.os.RemoteException {
            if(code!=BEGIN && code!=RETURNED)return super.onTransact(code,request,reply,flags);
            request.enforceInterface(DESCRIPTOR);int count=request.readInt();
            try {
                if(Binder.getCallingPid()!=worker.pid || Binder.getCallingUid()!=worker.uid
                        || I2pProcessIdentity.read(worker.pid,worker.uid).startTicks!=worker.startTicks)throw new IOException("Original resolver worker lost");
                guard.require(vpn);
                if(code==BEGIN){if(began || count!=0)throw new IOException("One original fetch lookup");began=true;beganAt=SystemClock.elapsedRealtime();beganWall=System.currentTimeMillis();}
                else {if(!began || returned || count<1 || count>64)throw new IOException("Original lookup completion required");returned=true;addresses=count;returnedAt=SystemClock.elapsedRealtime();returnedWall=System.currentTimeMillis();}
                reply.writeNoException();guard.underlying.writeToParcel(reply,0);return true;
            }catch(Exception refused){reply.writeException(new IllegalStateException("Seed capability refused",refused));return true;}
        }
    }
}
