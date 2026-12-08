package crypto.crab.app.purl.model;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import crypto.crab.app.purl.live.OwnedTransferService;
import crypto.crab.app.purl.live.OwnedServiceIdentity;

/** One exact private component/job binding retained by trusted Files, including ambiguous failure. */
final class OwnedTransferBinding implements ServiceConnection {
    private final Context context;
    private final OwnedTransferService.Job job;
    private final OwnedServiceIdentity.Challenge challenge;
    private final CountDownLatch connected=new CountDownLatch(1);
    private volatile IBinder endpoint;
    private volatile boolean dead;
    private boolean attempted, bound;
    private boolean routeMetadataAttempted;
    private volatile boolean routeMetadataAdmitted;
    private volatile OwnedContentStore.WorkerIdentity identity;
    private final Binder witness;
    private int parentProofCaller;
    private UUID parentEpoch;
    private java.util.function.BooleanSupplier parentCurrent;
    private final OwnedTransferWorkspaceGate workspace=new OwnedTransferWorkspaceGate();
    OwnedTransferBinding(Context context,OwnedContentJournal.Worker pending) throws IOException {
        if(pending==null || (pending.kind!=OwnedContentJournal.WorkerKind.TRANSFER
                && pending.kind!=OwnedContentJournal.WorkerKind.INBOUND)
                || pending.phase!=OwnedContentJournal.WorkerPhase.SPAWN_PENDING
                || (pending.kind==OwnedContentJournal.WorkerKind.INBOUND && (pending.inboundStage!=OwnedContentJournal.InboundStage.CONTROL
                    || pending.source!=0 || pending.output!=0 || pending.length!=0
                    || !java.security.MessageDigest.isEqual(pending.digest(),new byte[32]))))
            throw new IOException("Transfer intent refused");
        this.context=context;
        job=pending.kind==OwnedContentJournal.WorkerKind.INBOUND
                ?OwnedTransferService.Job.incoming(pending.job,pending.boot,pending.id,pending.operation,pending.generation)
                :new OwnedTransferService.Job(pending.job,pending.boot,pending.id,pending.operation,pending.generation,
                    pending.source,pending.length,pending.digest());
        challenge=OwnedServiceIdentity.Challenge.fresh(job);
        witness=new Binder() {
            @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
                if((code!=identifyCode() && code!=OwnedTransferService.WORKSPACE) || reply==null || !synchronous(flags)
                        || Binder.getCallingUid()!=Process.myUid() || data.hasFileDescriptors()
                        || data.dataSize()!=(code==identifyCode()
                            ?4+OwnedServiceIdentity.CHALLENGE_BYTES+OwnedServiceIdentity.BIRTH_BYTES+16:136)) return false;
                final int actualPid=Binder.getCallingPid();
                try {
                    if(code==OwnedTransferService.WORKSPACE) workspace.enterWitness(); // Bound once before any metadata producer.
                    if(data.readInt()!=OwnedTransferService.MAGIC) return false;
                    if(code==identifyCode()) return identifyWorker(data,reply,actualPid,Binder.getCallingUid());
                    // Job frame is checked byte-exactly without accepting caller-selected observations.
                    final var expected=Parcel.obtain();
                    try {
                        job.write(expected); expected.setDataPosition(0);
                        final int offset=data.dataPosition();
                        for(int i=0;i<expected.dataSize()/4;i++) if(data.readInt()!=expected.readInt()) return false;
                        if(data.dataPosition()-offset!=108) return false;
                    } finally { expected.recycle(); }
                    final var incarnation=new UUID(data.readLong(),data.readLong());
                    if(incarnation.version()!=4 || incarnation.variant()!=2) return false;
                    final long nativeOwner=data.readLong();
                    if(data.dataAvail()!=0 || !workerResponding()) return false;
                    synchronized(OwnedTransferBinding.this) {
                        if(!workerCurrent(actualPid) || !identity.incarnation.equals(incarnation)) return false;
                        workspace.confirm(nativeOwner);
                    }
                    reply.writeInt(OwnedTransferService.MAGIC); reply.writeInt(1); return true;
                } catch(IOException | RuntimeException failed) { dead=true; return false; }
            }
        };
    }

    /** Called directly by the original storage service Binder, while its owner is in IDENTIFY. */
    synchronized boolean claimParentProof(OwnedServiceIdentity.Challenge proposed, IBinder proposedWitness,
            int callerPid, UUID epoch, java.util.function.BooleanSupplier current) {
        if(!attempted || dead || identity!=null || parentProofCaller!=0 || endpoint==null || !endpoint.isBinderAlive()
                || proposedWitness!=witness || callerPid<=0 || callerPid==Process.myPid() || !challenge.matches(proposed)
                || !current.getAsBoolean())
            return false;
        parentProofCaller=callerPid;
        parentEpoch=epoch;
        parentCurrent=current;
        return true;
    }

    private synchronized boolean identifyWorker(Parcel data,Parcel reply,int callerPid,int callerUid) throws IOException {
        final var proposed=OwnedServiceIdentity.Challenge.read(data);
        final var birth=OwnedServiceIdentity.Birth.read(data);
        final var epoch=OwnedServiceIdentity.readUuid(data);
        if(dead || endpoint==null || !endpoint.isBinderAlive() || identity!=null || parentProofCaller!=callerPid
                || !epoch.equals(parentEpoch) || !challenge.matches(proposed) || !birth.matchesCaller(callerPid,callerUid,job.boot)
                || data.dataAvail()!=0 || parentCurrent==null || !parentCurrent.getAsBoolean()) return false;
        identity=new OwnedContentStore.WorkerIdentity(job.job,job.boot,birth.incarnation(),job.operation,job.generation,
                birth.pid(),birth.ticks());
        reply.writeInt(OwnedTransferService.MAGIC); reply.writeInt(1); return true;
    }

    private boolean workerCurrent(int callerPid) {
        return !dead && identity!=null && identity.pid==callerPid && endpoint!=null && endpoint.isBinderAlive();
    }

    /** A fresh kernel-mediated ping to the original component, with no monitor held across IPC. */
    boolean workerResponding() {
        final var exact=endpoint;
        return !dead && exact!=null && exact.pingBinder() && !dead;
    }

    OwnedContentStore.WorkerIdentity authenticate() throws IOException {
        synchronized(this) { if(attempted) throw new IOException("Transfer bind already attempted"); attempted=true; }
        try {
            bound=context.bindService(new Intent(context,OwnedTransferService.class),this,Context.BIND_AUTO_CREATE);
            if(!bound || !connected.await(30,TimeUnit.SECONDS)) throw new IOException("Transfer bind unavailable");
            final var data=Parcel.obtain(); final var reply=Parcel.obtain();
            try {
                data.writeInt(OwnedTransferService.MAGIC); challenge.write(data); data.writeStrongBinder(witness);
                if(dead || endpoint==null || !endpoint.transact(identifyCode(),data,reply,0)
                        || reply.hasFileDescriptors() || reply.dataSize()!=12 || reply.readInt()!=OwnedTransferService.MAGIC
                        || reply.readInt()!=1 || reply.readInt()!=10) throw new IOException("Transfer handshake refused");
            } finally { data.recycle(); reply.recycle(); }
            synchronized(this) {
                if(identity==null || !workerCurrent((int)identity.pid) || parentCurrent==null || !parentCurrent.getAsBoolean())
                    throw new IOException("Transfer identity unavailable");
                return identity;
            }
        } catch(Exception | LinkageError failed) { dead=true; requestRetirement(); throw new IOException("Transfer authentication failed"); }
    }
    synchronized boolean matches(OwnedContentJournal.Worker exact) {
        return exact!=null && workerCurrent((int)exact.pid) && exact.kind==(job.incoming?OwnedContentJournal.WorkerKind.INBOUND:OwnedContentJournal.WorkerKind.TRANSFER)
                && exact.phase==OwnedContentJournal.WorkerPhase.REGISTERED && !exact.cancelled
                && (!job.incoming || exact.inboundStage==OwnedContentJournal.InboundStage.CONTROL && exact.output==0)
                && job.job.equals(exact.job) && job.boot.equals(exact.boot) && job.operation==exact.operation
                && job.generation==exact.generation && job.worker==exact.id && job.source==exact.source
                && job.length==exact.length && job.matchesDigest(exact.digest())
                && identity.incarnation.equals(exact.incarnation) && identity.pid==exact.pid && identity.startTicks==exact.startTicks;
    }
    synchronized boolean incomingStorageCurrent(OwnedContentStore store,OwnedContentLedger.WorkerToken token) {
        if(!job.incoming || identity==null || !workerCurrent((int)identity.pid) || !workspace.current())return false;
        final var exact=store.currentInboundWorker(token); // Journal-issued only; no caller stage/digest/length assertion.
        return exact.kind==OwnedContentJournal.WorkerKind.INBOUND && exact.source==0
                && exact.inboundStage!=OwnedContentJournal.InboundStage.NONE
                && exact.phase==OwnedContentJournal.WorkerPhase.REGISTERED && !exact.cancelled
                && job.job.equals(exact.job) && job.boot.equals(exact.boot) && job.operation==exact.operation
                && job.generation==exact.generation && job.worker==exact.id
                && identity.incarnation.equals(exact.incarnation) && identity.pid==exact.pid && identity.startTicks==exact.startTicks;
    }
    synchronized boolean incomingCaller(int pid) {return job.incoming && workerCurrent(pid);}
    synchronized boolean workspaceConfirmed(OwnedContentJournal.Worker exact) {
        return matches(exact) && workspace.current();
    }
    synchronized boolean workspaceSourceAllowed(OwnedContentJournal.Worker exact,boolean terminalClose) {
        return !job.incoming && matches(exact) && workspace.sourceAllowed(terminalClose);
    }

    synchronized boolean sourceCaller(OwnedContentJournal.Worker exact,int callerPid,int callerUid) {
        return exact!=null && exact.pid==callerPid && callerUid==Process.myUid() && workspaceSourceAllowed(exact,true);
    }

    synchronized boolean sourceReplyCurrent(int callerPid,boolean terminalClose) {
        return workerCurrent(callerPid) && workspace.sourceAllowed(terminalClose);
    }
    /** Dispatch acknowledgment only; not successful native factory/reader/transport or release. */
    void prepare(IBinder source,IBinder token,long high,long low,long storagePid,
            String mailbox,String relay,String port,String name) throws IOException {
        prepare(source,token,high,low,storagePid,mailbox,relay,port,name,0,null,null);
    }
    void prepare(IBinder source,IBinder token,long high,long low,long storagePid,String mailbox,String relay,String port,String name,
            int route,IBinder routeEndpoint,IBinder routeOwner) throws IOException {
        final var data=Parcel.obtain(); final var reply=Parcel.obtain();
        try {
            if(job.incoming)throw new IOException("Incoming binding has no Source grant");
            workspace.begin(); // Before dispatch; unknown dispatch can never authorize replacement.
            data.writeInt(OwnedTransferService.MAGIC); job.write(data);
            data.writeStrongBinder(source); data.writeStrongBinder(token);
            data.writeLong(high); data.writeLong(low); data.writeLong(storagePid);
            data.writeInt(route); data.writeString(mailbox); data.writeString(relay); data.writeString(port); data.writeString(name);
            if(route==1){data.writeStrongBinder(routeEndpoint);data.writeStrongBinder(routeOwner);}
            if(data.dataSize()>OwnedTransferService.MAX_REQUEST || dead || endpoint==null
                    || !endpoint.transact(OwnedTransferService.PREPARE,data,reply,0) || reply.hasFileDescriptors()
                    || reply.dataSize()!=8 || reply.readInt()!=OwnedTransferService.MAGIC || reply.readInt()!=1)
                throw new IOException("Transfer factory refused");
        } catch(Exception | LinkageError failed) { dead=true; requestRetirement(); throw new IOException("Transfer prepare failed"); }
        finally { data.recycle(); reply.recycle(); }
    }
    /** One dispatch of the original fixed incoming workspace. No payload or positive sink grant. */
    void prepareReceive(String mailbox,String relay,String port) throws IOException {
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            if(!job.incoming)throw new IOException("Outgoing binding has no Receive grant");
            workspace.begin();
            data.writeInt(OwnedTransferService.MAGIC);job.write(data);
            data.writeInt(0);data.writeString(mailbox);data.writeString(relay);data.writeString(port);
            if(data.dataSize()>OwnedTransferService.MAX_REQUEST || dead || endpoint==null
                    || !endpoint.transact(OwnedTransferService.PREPARE_RECEIVE,data,reply,0)
                    || reply.hasFileDescriptors() || reply.dataSize()!=8
                    || reply.readInt()!=OwnedTransferService.MAGIC || reply.readInt()!=1)
                throw new IOException("Incoming workspace dispatch refused");
        } catch(Exception | LinkageError failed) {dead=true;requestRetirement();throw new IOException("Incoming preparation failed",failed);}
        finally {data.recycle();reply.recycle();}
    }
    void prepareReceiveStorage(String mailbox,String relay,String port,IBinder storage,IBinder token,UUID owner,OwnedContentJournal.ProcessIdentity storageIdentity) throws IOException {
        prepareReceiveStorage(mailbox,relay,port,storage,token,owner,storageIdentity,0,null,null);
    }
    void prepareReceiveStorage(String mailbox,String relay,String port,IBinder storage,IBinder token,UUID owner,
            OwnedContentJournal.ProcessIdentity storageIdentity,int route,IBinder routeLease,IBinder routeOwner) throws IOException {
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            if(route<0 || route>1 || route==0 && (routeLease!=null || routeOwner!=null)
                    || route==1 && (routeLease==null || routeOwner==null)
                    || !job.incoming || storage==null || token==null || owner==null)throw new IOException("Incoming storage authority absent");
            workspace.begin();data.writeInt(OwnedTransferService.MAGIC);job.write(data);
            data.writeInt(route);data.writeString(mailbox);data.writeString(relay);data.writeString(port);
            data.writeStrongBinder(storage);data.writeStrongBinder(token);
            data.writeLong(owner.getMostSignificantBits());data.writeLong(owner.getLeastSignificantBits());
            final var original=identity;
            if(original==null || storageIdentity==null || storageIdentity.pid!=Process.myPid()
                    || !storageIdentity.boot.equals(job.boot))throw new IOException("Original process identity absent");
            data.writeLong(storageIdentity.pid);data.writeLong(storageIdentity.startTicks);data.writeLong(Process.myUid());
            data.writeLong(original.pid);data.writeLong(original.startTicks);data.writeLong(Process.myUid());
            if(route==1){data.writeStrongBinder(routeLease);data.writeStrongBinder(routeOwner);}
            if(data.dataSize()>OwnedTransferService.MAX_REQUEST || dead || endpoint==null
                    || !endpoint.transact(OwnedTransferService.PREPARE_RECEIVE_STORAGE,data,reply,0) || reply.hasFileDescriptors()
                    || reply.dataSize()!=8 || reply.readInt()!=OwnedTransferService.MAGIC || reply.readInt()!=1)
                throw new IOException("Incoming storage dispatch refused");
        } catch(Exception | LinkageError failed) {dead=true;requestRetirement();throw new IOException("Incoming storage preparation failed",failed);}
        finally {data.recycle();reply.recycle();}
    }
    /** Original CONTROL only: fixed route backing before any main lease construction. No workspace begin. */
    void reserveReceiveRoute() throws IOException {
        if(routeMetadataAttempted)throw new IOException("Route metadata already attempted");
        routeMetadataAttempted=true;
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            data.writeInt(OwnedTransferService.MAGIC);job.write(data);
            if(dead || endpoint==null || !endpoint.transact(OwnedTransferService.RESERVE_RECEIVE_ROUTE,data,reply,0)
                    || reply.hasFileDescriptors() || reply.dataSize()!=8 || reply.readInt()!=OwnedTransferService.MAGIC || reply.readInt()!=1)
                throw new IOException("Original route metadata refused");
            routeMetadataAdmitted=true;
        } catch(Exception | LinkageError failed) {dead=true;requestRetirement();throw new IOException("Route admission failed");}
        finally {data.recycle();reply.recycle();}
    }
    synchronized boolean routeMetadataCurrent(OwnedContentJournal.Worker exact) {
        return routeMetadataAdmitted && matches(exact) && !workspace.current();
    }
    void writeIncomingIdentity(Parcel reply) throws IOException {
        final var actual=identity;
        if(!job.incoming || dead || !routeMetadataAdmitted || actual==null)throw new IOException("Original route identity absent");
        job.write(reply);reply.writeLong(actual.incarnation.getMostSignificantBits());reply.writeLong(actual.incarnation.getLeastSignificantBits());
    }
    OwnedTransferService.Job liveJob(){return job;}
    void revokeLive() {
        final var remote=endpoint;if(remote==null)return;
        final var data=Parcel.obtain();
        try{data.writeInt(OwnedTransferService.MAGIC);data.writeStrongBinder(witness);job.write(data);
            remote.transact(OwnedTransferService.REVOKE_LIVE,data,null,IBinder.FLAG_ONEWAY);}
        catch(Exception|LinkageError retained){/* Original reservation remains; ordinary worker observes retirement. */}
        finally{data.recycle();}
    }
    void liveIdentity(java.io.DataOutputStream out) throws IOException {
        final var actual=identity;if(dead || actual==null)throw new IOException("No original transfer identity");
        out.writeBoolean(job.incoming);
        for(final var id:new UUID[]{job.job,job.boot,actual.incarnation}){out.writeLong(id.getMostSignificantBits());out.writeLong(id.getLeastSignificantBits());}
        for(final long n:new long[]{job.worker,job.operation,job.generation,job.source,job.length})out.writeLong(n);
        out.write(job.digest());
    }
    record LiveFacts(boolean prepared,boolean fenced,int outcome,boolean retired,long progress,long total,String code,String name,long deadline,boolean canStop) { }
    LiveFacts live(int command,String code) throws IOException {return live(command,code,0);}
    LiveFacts live(int command,String code,long deadline) throws IOException {
        final var request=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            request.writeInt(OwnedTransferService.MAGIC);request.writeInt(command);request.writeString(code);request.writeLong(deadline);
            if(dead || endpoint==null || !endpoint.transact(OwnedTransferService.LIVE,request,reply,0)
                    || reply.hasFileDescriptors() || reply.dataSize()>2048 || reply.readInt()!=OwnedTransferService.MAGIC)
                throw new IOException("Live control unavailable");
            final var result=new LiveFacts(reply.readInt()==1,reply.readInt()==1,reply.readInt(),reply.readInt()==1,
                    reply.readLong(),reply.readLong(),reply.readString(),reply.readString(),reply.readLong(),reply.readInt()==1);
            if(reply.dataAvail()!=0)throw new IOException("Trailing live facts");return result;
        }catch(RemoteException failure){throw new IOException("Live owner unavailable",failure);}
        finally{request.recycle();reply.recycle();}
    }
    void awaitRetirement(OwnedContentJournal.Worker exact,boolean successful) throws IOException {
        if(identity==null || identity.pid!=exact.pid || identity.startTicks!=exact.startTicks || !identity.incarnation.equals(exact.incarnation))
            throw new IOException("Different transfer retirement owner");
        if(successful) {
            if(!live(6,"").retired())throw new IOException("Original native retirement absent");
            if(bound){context.unbindService(this);bound=false;}
        } else requestRetirement();
        final long deadline=android.os.SystemClock.elapsedRealtime()+30000;
        while(android.os.SystemClock.elapsedRealtime()<deadline) {
            if(!bound && dead)try {
                android.system.Os.kill((int)exact.pid,0);
            }catch(android.system.ErrnoException absent){
                if(absent.errno==android.system.OsConstants.ESRCH)return;
                throw new IOException("Transfer retirement observation refused",absent);
            }
            try{Thread.sleep(25);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IOException("Transfer retirement interrupted",interrupted);}
        }
        throw new IOException("Transfer retirement unavailable");
    }
    private int identifyCode() { return job.incoming?OwnedTransferService.RECEIVE_IDENTIFY:OwnedTransferService.IDENTIFY; }
    /** Fence new work, retaining the original binding for exact terminal Source_CANCEL/OBSERVE. */
    void requestNativeCancellation() {
        workspace.fence();
        final var remote=endpoint;
        if(remote!=null) {
            final var data=Parcel.obtain(); final var reply=Parcel.obtain();
            try { data.writeInt(OwnedTransferService.MAGIC); remote.transact(OwnedTransferService.CANCEL,data,reply,0); }
            catch(Exception | LinkageError ignored) { /* No release/close/proof. */ }
            finally { data.recycle(); reply.recycle(); }
        }
    }
    /** Scalar constituent observations only, never reader/helper/descriptor/quota release authority. */
    int observeNative() throws IOException {
        final var remote=endpoint;
        if(dead || remote==null) throw new IOException("Native observation unavailable");
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            data.writeInt(OwnedTransferService.MAGIC);
            if(!remote.transact(OwnedTransferService.OBSERVE,data,reply,0) || reply.hasFileDescriptors()
                    || reply.dataSize()!=16 || reply.readInt()!=OwnedTransferService.MAGIC)
                throw new IOException("Native observation refused");
            int result=0;
            for(int bit=0;bit<3;bit++) { final int value=reply.readInt();
                if(value<0 || value>1) throw new IOException("Native observation shape");result|=value<<bit;
            }
            return result;
        } catch(RemoteException failed) {throw new IOException("Native observation failed",failed);}
        finally {data.recycle();reply.recycle();}
    }
    void requestRetirement() {
        requestNativeCancellation();
        // Unbind is a request only, never an external retirement receipt.
        if(bound) try { context.unbindService(this); bound=false; } catch(RuntimeException ignored) { }
    }
    @Override public void onServiceConnected(ComponentName name,IBinder service) {
        if(!new ComponentName(context,OwnedTransferService.class).equals(name) || service==null || dead) { dead=true; connected.countDown(); return; }
        endpoint=service;
        try { service.linkToDeath(()->dead=true,0); } catch(android.os.RemoteException failed) { dead=true; }
        connected.countDown();
    }
    @Override public void onServiceDisconnected(ComponentName name) { dead=true; }
    @Override public void onBindingDied(ComponentName name) { dead=true; }
    @Override public void onNullBinding(ComponentName name) { dead=true; connected.countDown(); }
    private static boolean synchronous(int flags) { final int semantic=flags&~0x10; return semantic==0 || semantic==0x2; }
}
