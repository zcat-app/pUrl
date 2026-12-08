package crypto.crab.app.purl.live;

import android.app.Application;
import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.model.OwnedContentService;
import crypto.crab.app.purl.utils.SharingServerConfig;

/** One main-process confirmed Tor capture. No engine start, Connect, sink or retirement grant. */
public final class OwnedReceiveRouteLease implements AutoCloseable {
    private static final int MAGIC=0x50524c31, CLAIM=IBinder.FIRST_CALL_TRANSACTION,
            CURRENT=CLAIM+1, DETACH=CLAIM+2, INVALIDATE=IBinder.FIRST_CALL_TRANSACTION;
    static final int FIXED_METADATA=65536;
    static final int CURRENT_BYTES=20;
    private final Context context;
    private final TorController controller;
    private final TorController.ReadyRoute route;
    private final SharingServerConfig servers;
    private final IBinder owner;
    private final Reserved control;
    private final TorController.Listener listener;
    private final int mainPid=Process.myPid();
    private final AtomicBoolean closed=new AtomicBoolean();
    private volatile boolean fenced;
    private boolean claimed;
    private int transferPid;
    private OwnedTransferService.Job job;
    private final OwnedTransferService.Job expectedJob;
    private final UUID expectedIncarnation;
    private UUID incarnation;
    private volatile IBinder callback;
    private volatile OwnedServiceIdentity.Verified transferIdentity;
    private final IBinder.DeathRecipient callbackDeath=this::close,ownerDeath=this::close;
    private final Binder endpoint=new Binder() {
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
            if(!OwnedTransferService.synchronous(flags) || Binder.getCallingUid()!=Process.myUid()
                    || data.hasFileDescriptors() || data.dataSize()>8192) return false;
            try {
                if(data.readInt()!=MAGIC) return false;
                if(code==CLAIM) return reply!=null && claim(data,reply,Binder.getCallingPid(),Binder.getCallingUid());
                if((code!=CURRENT && code!=DETACH) || data.dataAvail()!=16) return false;
                final long nativeGeneration=data.readLong(),torGeneration=data.readLong();
                final boolean current;
                synchronized(OwnedReceiveRouteLease.this) {
                    current=!fenced && claimed && Binder.getCallingPid()==transferPid && callback!=null
                            && transferIdentity!=null && transferIdentity.current()
                            && callback.isBinderAlive() && nativeGeneration==job.generation
                            && torGeneration==route.generation && (code==DETACH || route.isCurrent());
                }
                if(code==DETACH && current)detach();else if(!current)close();
                // Synchronous Binder status only: no app-created reply payload/backing per check.
                return current;
            } catch(Exception | LinkageError failed) {close();return false;}
        }
    };
    /** Existing authenticated main storage binding only. Opens no route/Client/workspace/network session. */
    static Reserved reserve(Context context,IBinder storage,IBinder owner,long high,long low,long request,
            SharingServerConfig servers,boolean routeAndEndpointsConfirmed) throws IOException {
        worker();
        if(!mainProcess(context) || storage==null || owner==null || request<=0 || servers==null || !routeAndEndpointsConfirmed)throw refused();
        servers.requireRoute(true);
        final var bytes=new java.io.ByteArrayOutputStream(OwnedContentService.MAX_LEASE_REQUEST);
        try(final var body=new java.io.DataOutputStream(bytes)) {
            body.writeInt(OwnedContentService.RECEIVE_PREPARE);body.writeInt(1);
            body.writeUTF(servers.mailboxUrl());body.writeUTF(servers.fileRelay().host());body.writeUTF(Integer.toString(servers.fileRelay().port()));
        }
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            data.writeInt(OwnedContentService.MAGIC);data.writeInt(5);data.writeStrongBinder(owner);
            data.writeLong(high);data.writeLong(low);data.writeLong(request);data.writeByteArray(bytes.toByteArray());
            if(data.dataSize()>OwnedContentService.MAX_LEASE_REQUEST+128
                    || !storage.transact(OwnedContentService.TOR_RECEIVE_TRANSACTION,data,reply,0)
                    || reply.hasFileDescriptors() || reply.dataSize()>256 || reply.readInt()!=OwnedContentService.MAGIC
                    || reply.readInt()!=5 || reply.readInt()!=OwnedContentService.RECEIVE_PREPARE)throw refused();
            final int position=reply.dataPosition();if(reply.readInt()!=12)throw refused();reply.setDataPosition(position);
            final var facts=reply.createLongArray();final var grant=reply.readStrongBinder();
            if(facts==null || facts[0]!=0 || facts[1]!=high || facts[2]!=low || facts[3]<=0 || facts[10]<=0 || facts[11]!=request
                    || grant==null || !grant.isBinderAlive() || reply.dataAvail()!=0)throw refused();
            return new Reserved(owner,grant,high,low,facts[10],servers); // Actual positive original admission precedes construction.
        } catch(Exception | LinkageError rejected) {throw refused();}
        finally {data.recycle();reply.recycle();}
    }
    /** Off-UI original control receipt, private construction only from the actual reserve response. */
    static final class Reserved {
        private final IBinder owner,grant;
        private final long high,low,control;
        private final SharingServerConfig servers;
        private final AtomicBoolean captureAttempted=new AtomicBoolean(),completeAttempted=new AtomicBoolean(),cancelAttempted=new AtomicBoolean(),cancelled=new AtomicBoolean();
        private volatile OwnedReceiveRouteLease captured;
        private Reserved(IBinder owner,IBinder grant,long high,long low,long control,SharingServerConfig servers) {
            this.owner=owner;this.grant=grant;this.high=high;this.low=low;this.control=control;this.servers=servers;
        }
        CapturePermit admitCapture() throws IOException {
            worker();if(!captureAttempted.compareAndSet(false,true) || cancelled.get())throw refused();
            final var data=Parcel.obtain();final var reply=Parcel.obtain();
            try {
                header(data);
                if(!grant.transact(OwnedContentService.TOR_CAPTURE,data,reply,0) || reply.hasFileDescriptors()
                        || reply.dataSize()!=132 || reply.readInt()!=OwnedContentService.MAGIC || reply.readInt()!=1)throw refused();
                final var job=OwnedTransferService.Job.readReceive(reply);
                final var incarnation=new UUID(reply.readLong(),reply.readLong());
                if(reply.dataAvail()!=0 || !OwnedTransferService.Job.uuid(incarnation) || cancelled.get())throw refused();
                return new CapturePermit(this,job,incarnation);
            } catch(Exception | LinkageError rejected) {cancel();throw refused();}
            finally {data.recycle();reply.recycle();}
        }
        private void complete(IBinder lease) throws IOException {
            worker();if(lease==null || cancelled.get() || !completeAttempted.compareAndSet(false,true))throw refused();
            final var data=Parcel.obtain();final var reply=Parcel.obtain();
            try {
                header(data);data.writeStrongBinder(lease);
                if(!grant.transact(OwnedContentService.TOR_COMPLETE,data,reply,0) || reply.hasFileDescriptors()
                        || reply.dataSize()!=8 || reply.readInt()!=OwnedContentService.MAGIC || reply.readInt()!=1 || cancelled.get())throw refused();
            } catch(Exception | LinkageError rejected) {cancel();throw refused();}
            finally {data.recycle();reply.recycle();}
        }
        void cancel() {
            worker();cancelled.set(true);final var lease=captured;if(lease!=null)lease.close();
            if(!cancelAttempted.compareAndSet(false,true))return;
            final var data=Parcel.obtain();final var reply=Parcel.obtain();
            try {header(data);grant.transact(OwnedContentService.TOR_CANCEL,data,reply,0);}
            catch(Exception | LinkageError retained) { /* Original reservation/worker remains charged, never replaced. */ }
            finally {data.recycle();reply.recycle();}
        }
        private void header(Parcel data) {
            data.writeInt(OwnedContentService.MAGIC);data.writeStrongBinder(owner);
            data.writeLong(high);data.writeLong(low);data.writeLong(control);
        }
    }
    static final class CapturePermit {
        private final Reserved original;
        private final OwnedTransferService.Job job;
        private final UUID incarnation;
        private final AtomicBoolean consumed=new AtomicBoolean();
        private CapturePermit(Reserved original,OwnedTransferService.Job job,UUID incarnation) {
            this.original=original;this.job=job;this.incarnation=incarnation;
        }
    }
    /** Main-thread local permit consumption only; all original storage admission occurred off UI first. */
    static OwnedReceiveRouteLease capture(Context context,CapturePermit permit) throws IOException {
        if(!mainProcess(context) || Looper.myLooper()!=Looper.getMainLooper() || permit==null
                || !permit.consumed.compareAndSet(false,true) || permit.original.cancelled.get()
                || !permit.original.grant.isBinderAlive())throw refused();
        final var controller=TorController.get(context.getApplicationContext());
        return new OwnedReceiveRouteLease(context.getApplicationContext(),controller,controller.requireReadyRoute(),permit);
    }
    private OwnedReceiveRouteLease(Context context,TorController controller,TorController.ReadyRoute route,CapturePermit permit) throws IOException {
        if(route==null || !route.isCurrent())throw refused();
        this.context=context;this.control=permit.original;this.servers=control.servers;this.controller=controller;
        this.owner=control.owner;this.route=route;this.expectedJob=permit.job;this.expectedIncarnation=permit.incarnation;
        listener=snapshot->{if(!this.route.isCurrent())close();};
        try {owner.linkToDeath(ownerDeath,0);}catch(RemoteException dead){close();throw refused();}
        controller.addListener(listener);
        if(closed.get()){controller.removeListener(listener);throw refused();} // Death may win before listener registration.
        control.captured=this; // Publish only after all listener/death ownership is initialized.
        if(control.cancelled.get() || !route.isCurrent()){close();throw refused();}
    }
    /** One uncertain dispatch remains one attempt; caller uses the existing operation worker. */
    void complete() throws IOException {
        worker();
        if(fenced){control.cancel();throw refused();}
        try {control.complete(endpoint);if(fenced)throw refused();}
        catch(IOException rejected){close();control.cancel();throw rejected;}
    }
    /** Original storage reservation precharged the fixed main metadata before this capture. */
    public static OwnedReceiveRouteLease captureLive(Context context,crypto.crab.app.purl.model.OwnedLibraryClient.LiveReservation reservation,TorController.ReadyRoute expected) throws IOException {
        if(Looper.myLooper()!=Looper.getMainLooper() || reservation==null || !reservation.current() || !mainProcess(context))throw refused();
        final var original=new Reserved(reservation.owner(),reservation.storage(),0,0,1,reservation.servers());
        final var permit=new CapturePermit(original,reservation.job(),reservation.incarnation());
        if(expected==null || !expected.isCurrent())throw refused();
        permit.consumed.set(true);
        final var controller=TorController.get(context.getApplicationContext());
        if(!controller.isCurrent(expected))throw refused();
        return new OwnedReceiveRouteLease(context.getApplicationContext(),controller,expected,permit);
    }
    public IBinder liveEndpoint(){return endpoint;}
    private static boolean mainProcess(Context context) {
        return context!=null && android.os.Build.VERSION.SDK_INT>=28 && context.getPackageName().equals(Application.getProcessName());
    }
    private static void worker() {if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Original route control requires a worker");}
    IBinder endpoint() {return endpoint;}
    private synchronized boolean claim(Parcel data,Parcel reply,int caller,int callerUid) throws Exception {
        if(fenced || claimed)throw refused();
        claimed=true; // Even uncertain/malformed admission is one-use.
        final var proposed=expectedJob.incoming?OwnedTransferService.Job.readReceive(data):OwnedTransferService.Job.read(data);
        final var proposedIncarnation=new UUID(data.readLong(),data.readLong());
        final var originalOwner=data.readStrongBinder();final var proposedCallback=data.readStrongBinder();
        final String mailbox=data.readString(),relay=data.readString(),port=data.readString();
        if(data.dataAvail()!=0 || !expectedJob.same(proposed) || !expectedIncarnation.equals(proposedIncarnation)
                || !OwnedTransferService.Job.uuid(proposedIncarnation)
                || caller<=0 || caller==mainPid || originalOwner==null || !owner.equals(originalOwner)
                || proposedCallback==null || !proposedCallback.isBinderAlive()
                || !servers.mailboxUrl().equals(mailbox) || !servers.fileRelay().host().equals(relay)
                || !Integer.toString(servers.fileRelay().port()).equals(port) || !route.isCurrent())throw refused();
        final var identity=OwnedServiceIdentity.verifyExisting(context,OwnedServiceIdentity.Role.TRANSFER,
                OwnedServiceIdentity.Challenge.fresh(expectedJob),null);
        if(fenced || !route.isCurrent() || !identity.birth.matchesCaller(caller,callerUid,expectedJob.boot)
                || !expectedIncarnation.equals(identity.birth.incarnation()))throw refused();
        boolean accepted=false;
        try {
            identity.endpoint.linkToDeath(callbackDeath,0);
            proposedCallback.linkToDeath(callbackDeath,0);
            job=proposed;incarnation=proposedIncarnation;transferPid=caller;callback=proposedCallback;transferIdentity=identity;
            if(fenced || !route.isCurrent() || !identity.current() || !proposedCallback.isBinderAlive())throw refused();
            reply.writeInt(MAGIC);reply.writeInt(1);reply.writeInt(mainPid);reply.writeLong(route.generation);
            reply.writeString(route.endpoint.getAddress().getHostAddress());reply.writeInt(route.endpoint.getPort());
            accepted=true;return true;
        } finally {
            if(!accepted) {
                unlinkTransfer(identity.endpoint);
                unlinkTransfer(proposedCallback);
            }
        }
    }
    @Override public void close() {
        if(!closed.compareAndSet(false,true))return;
        control.cancelled.set(true); // Local failure blocks completion immediately; existing worker owns the one cancellation RPC.
        fenced=true;final IBinder original=callback;
        final var role=transferIdentity;if(role!=null)unlinkTransfer(role.endpoint);
        controller.removeListener(listener);
        try {owner.unlinkToDeath(ownerDeath,0);}catch(RuntimeException ignored) { }
        if(original!=null) {
            unlinkTransfer(original);
            final var data=Parcel.obtain();
            try {
                data.writeInt(MAGIC);data.writeStrongBinder(owner);
                data.writeLong(expectedJob.generation);data.writeLong(route.generation);
                original.transact(INVALIDATE,data,null,IBinder.FLAG_ONEWAY);
            }
            catch(Exception | LinkageError ignored) { /* Local fence remains terminal; death also fences remotely. */ }
            finally {data.recycle();}
        }
    }
    private void detach() {
        if(!closed.compareAndSet(false,true))return;
        fenced=true;controller.removeListener(listener);
        try {owner.unlinkToDeath(ownerDeath,0);}catch(RuntimeException ignored) { }
        final var original=callback;
        if(original!=null)unlinkTransfer(original);
        final var role=transferIdentity;if(role!=null)unlinkTransfer(role.endpoint);
        // No invalidation, socket, content, storage/quota or worker-retirement receipt.
    }
    private void unlinkTransfer(IBinder exact) {
        try {exact.unlinkToDeath(callbackDeath,0);}catch(RuntimeException ignored) { }
    }
    private static IOException refused(){return new IOException("Original confirmed Tor route refused");}

    /** Scalar ownership for the single retained request; fencing never waits for an entered call. */
    static final class CurrentCalls {
        static final int ACTIVE=0,FENCED=1,LOCAL=2;
        private final java.util.concurrent.atomic.AtomicInteger terminal=new java.util.concurrent.atomic.AtomicInteger(ACTIVE);
        private volatile boolean inFlight;
        synchronized boolean begin() {
            if(terminal.get()!=ACTIVE || inFlight)return false;
            inFlight=true;if(terminal.get()!=ACTIVE){inFlight=false;return false;}return true;
        }
        void end(){inFlight=false;}
        boolean fence(){return terminal.compareAndSet(ACTIVE,FENCED);}
        synchronized boolean local() {return !inFlight && terminal.compareAndSet(ACTIVE,LOCAL);}
        boolean localOnly(){return terminal.get()==LOCAL;}
        boolean inFlight(){return inFlight;}
        boolean allowed(){return terminal.get()==ACTIVE;}
    }
    /** Revoke-only frame; receiver reply wrappers exist even for ONEWAY and grant no reply authority.
     * 0x10 is Binder's existing internal app-ops flag allowance. The receiver never writes a reply. */
    private static boolean invalidationFrame(int code,int flags,boolean receiverReplyPresent,boolean descriptors,int bytes) {
        return code==INVALIDATE && (flags&~0x10)==IBinder.FLAG_ONEWAY && !descriptors && bytes>=20 && bytes<=64;
    }
    /** No route/work/retirement grant. An authenticated pre-bind notification makes construction refuse. */
    private static final class InvalidationBinding {
        private static final long UNBOUND=-1,RACED=-2;
        private final Object owner;
        private final long nativeGeneration;
        private final java.util.concurrent.atomic.AtomicLong tor=new java.util.concurrent.atomic.AtomicLong(UNBOUND);
        private InvalidationBinding(Object owner,long nativeGeneration) {
            if(owner==null || nativeGeneration<=0)throw new IllegalArgumentException("Original invalidation owner required");
            this.owner=owner;this.nativeGeneration=nativeGeneration;
        }
        private boolean bind(long generation) {return generation>=0 && tor.compareAndSet(UNBOUND,generation);}
        private boolean admit(Object original,long nativeGeneration,long torGeneration) {
            if(original==null || !owner.equals(original) || nativeGeneration!=this.nativeGeneration || torGeneration<0)return false;
            for(;;) {
                final long captured=tor.get();
                if(captured!=UNBOUND)return captured>=0 && captured==torGeneration;
                if(tor.compareAndSet(UNBOUND,RACED))return false;
            }
        }
    }
    /** Original transfer-process consumer; fixed backing is charged BEFORE its construction. */
    static final class Remote {
        final IBinder endpoint;
        final OwnedTransferService.Job job;
        final Runnable fence;
        final Binder callback;
        final long torGeneration;
        final String proxyIP;
        final int proxyPort;
        volatile boolean fenced;
        final CurrentCalls calls=new CurrentCalls();
        private final Parcel currentRequest,currentReply;
        private final int currentCapacity;
        private final AtomicBoolean closed=new AtomicBoolean();
        Remote(IBinder endpoint,IBinder owner,OwnedTransferService.Job job,UUID incarnation,
                SharingServerConfig servers,Runnable fence) throws Exception {
            if(endpoint==null || owner==null || job==null || incarnation==null
                    || servers==null || fence==null)throw refused();
            this.endpoint=endpoint;this.job=job;this.fence=fence;
            final var invalidations=new InvalidationBinding(owner,job.generation);
            callback=new Binder(){
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
                    if(!invalidationFrame(code,flags,reply!=null,data.hasFileDescriptors(),data.dataSize())
                            || Binder.getCallingUid()!=Process.myUid())return false;
                    try {
                        if(data.readInt()!=MAGIC)return false;
                        final var originalOwner=data.readStrongBinder();
                        if(data.dataAvail()!=16)return false;
                        final long nativeGeneration=data.readLong(),torGeneration=data.readLong();
                        if(data.dataAvail()!=0 || !invalidations.admit(originalOwner,nativeGeneration,torGeneration))return false;
                        invalidate();return true;
                    } catch(RuntimeException | LinkageError rejected) {return false;}
                    // One-way Binder does not supply a caller PID. This unique revoke-only node
                    // requires the same kernel UID, original owner capability and both generations.
                }
            };
            endpoint.linkToDeath(this::invalidate,0);
            final var data=Parcel.obtain();final var reply=Parcel.obtain();
            try {
                data.writeInt(MAGIC);job.write(data);data.writeLong(incarnation.getMostSignificantBits());
                data.writeLong(incarnation.getLeastSignificantBits());data.writeStrongBinder(owner);data.writeStrongBinder(callback);
                data.writeString(servers.mailboxUrl());data.writeString(servers.fileRelay().host());
                data.writeString(Integer.toString(servers.fileRelay().port()));
                if(data.dataSize()>8192 || !endpoint.transact(CLAIM,data,reply,0) || reply.hasFileDescriptors()
                        || reply.dataSize()>256 || reply.readInt()!=MAGIC || reply.readInt()!=1)throw refused();
                final int mainPid=reply.readInt();torGeneration=reply.readLong();proxyIP=reply.readString();proxyPort=reply.readInt();
                if(reply.dataAvail()!=0 || mainPid<=0 || mainPid==Process.myPid() || torGeneration<0
                        || proxyIP==null || proxyIP.length()>45 || !numericLoopback(proxyIP,proxyPort)
                        || fenced || !endpoint.isBinderAlive() || !invalidations.bind(torGeneration))throw refused();
            } catch(Exception | LinkageError failed) {invalidate();throw failed;}
            finally {data.recycle();reply.recycle();}
            currentRequest=Parcel.obtain();currentReply=Parcel.obtain();currentRequest.setDataCapacity(32);
            currentRequest.writeInt(MAGIC);currentRequest.writeLong(job.generation);currentRequest.writeLong(torGeneration);
            currentRequest.setDataPosition(0);currentCapacity=currentRequest.dataCapacity();
            if(currentRequest.dataSize()!=CURRENT_BYTES || currentCapacity<32) {invalidate();throw refused();}
            // Never recycled/replaced on fence. The original worker/native callback retains it until return/retirement.
        }
        boolean current(long generation) {
            if(!generationMatches(generation,job.generation) || fenced || !endpoint.isBinderAlive()) {invalidate();return false;}
            synchronized(currentRequest) { // Exactly one synchronous IPC may own the immutable request.
                if(!calls.begin())return false;
                try {
                    if(!requestUnchanged()){invalidate();return false;}
                    currentRequest.setDataPosition(0);
                    currentReply.setDataSize(0);currentReply.setDataPosition(0);
                    final boolean current=endpoint.transact(CURRENT,currentRequest,currentReply,0)
                            && !currentReply.hasFileDescriptors() && currentReply.dataSize()==0
                            && requestUnchanged() && calls.allowed();
                    if(!current)invalidate();return current;
                } catch(Exception | LinkageError failed) {invalidate();return false;}
                finally {calls.end();} // A held/lost Binder call remains an entered original native callback until actual return.
            }
        }
        private boolean requestUnchanged() {
            if(currentRequest.dataSize()!=CURRENT_BYTES || currentRequest.dataCapacity()!=currentCapacity)return false;
            currentRequest.setDataPosition(0);
            final boolean exact=currentRequest.readInt()==MAGIC && currentRequest.readLong()==job.generation
                    && currentRequest.readLong()==torGeneration;
            currentRequest.setDataPosition(0);return exact;
        }
        /** Called only by the original adapter after facade reads actual native retirement and physical completion. */
        boolean retireAfterReceipt() {
            synchronized(currentRequest) {
                if(calls.localOnly())return true;
                if(!calls.local())return false; // Linearization: a prior route loss wins; later loss cannot fence local bytes.
                try {
                    if(requestUnchanged()) {
                        currentReply.setDataSize(0);currentReply.setDataPosition(0);
                        endpoint.transact(DETACH,currentRequest,currentReply,0);
                        // Failure/nonempty reply gives no main detachment receipt; LOCAL still follows actual native/physical retirement.
                    }
                } catch(Exception | LinkageError detachedPeer) { /* No transport remains; local owner still owns all bytes/quota. */ }
                return true;
            }
        }
        void invalidate(){if(calls.fence() && closed.compareAndSet(false,true)){fenced=true;fence.run();}}
    }
    static boolean generationMatches(long actual,long expected){return expected>0 && actual==expected;}
    static boolean numericLoopback(String ip,int port) {
        if(port<1 || port>65535 || ip==null)return false;
        // No name service; the server already derives these literals from ReadyRoute's numeric loopback.
        if(ip.startsWith("127.")) {
            final var parts=ip.split("\\.",-1);
            if(parts.length!=4)return false;
            for(final var part:parts) {
                if(part.isEmpty() || part.length()>3 || part.length()>1 && part.charAt(0)=='0')return false;
                int value=0;for(int index=0;index<part.length();index++) {
                    final char digit=part.charAt(index);if(digit<'0' || digit>'9')return false;value=value*10+digit-'0';
                }
                if(value>255)return false;
            }
            return true;
        }
        return ip.equals("0:0:0:0:0:0:0:1") || ip.equals("::1");
    }
}
