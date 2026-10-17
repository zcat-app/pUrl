package crypto.crab.app.purl.live;

import android.app.Application;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import crypto.crab.app.purl.utils.SharingServerConfig;
import deliverycore.Client;
import deliverycore.Deliverycore;
import deliverycore.Events;
import deliverycore.SendOperation;

/** One private dormant native consumer. There is deliberately no Start/Accept/network execution RPC. */
public final class OwnedTransferService extends Service {
    public static final int MAGIC = 0x50544c31, IDENTIFY = IBinder.FIRST_CALL_TRANSACTION,
            PREPARE = IDENTIFY + 1, CANCEL = IDENTIFY + 2, OBSERVE = IDENTIFY + 3,
            WORKSPACE = IDENTIFY + 4, // Reverse witness only; not an incoming execution RPC.
            RECEIVE_IDENTIFY = IDENTIFY + 5, PREPARE_RECEIVE = IDENTIFY + 6, PREPARE_RECEIVE_STORAGE = IDENTIFY + 7;
    public static final int STORAGE_MAGIC=0x50495331, STORAGE_ACCEPT=1, STORAGE_WRITE=2, STORAGE_FINISH=3,
            STORAGE_ABORT=4, STORAGE_DRAIN=5, STORAGE_OBSERVE=6, STORAGE_CHUNK=32768;
    public static final int MAX_REQUEST = 16384;
    private static Coordinator owner;
    private Coordinator coordinator;
    public static boolean isTransferProcess(Context context) {
        if (android.os.Build.VERSION.SDK_INT < 28) return false; // No guessed private identity.
        return (context.getPackageName() + ":live_transfer").equals(Application.getProcessName());
    }
    @Override public void onCreate() {
        super.onCreate();
        if (!isTransferProcess(this)) throw new IllegalStateException("Wrong transfer process");
        synchronized (OwnedTransferService.class) {
            if (owner == null) owner = new Coordinator(getApplicationContext());
            coordinator = owner;
        }
    }
    @Override public IBinder onBind(Intent intent) { return coordinator.endpoint; }
    @Override public void onDestroy() {
        coordinator.fence(); super.onDestroy();
        // This retires this process only. It is never helper/descriptor/quota-release evidence.
        Process.killProcess(Process.myPid());
    }
    /** Fixed bounded wire identity, never scanner/content admission. */
    public static final class Job {
        public final UUID job, boot;
        public final long worker, operation, generation, source, length;
        public final byte[] digest;
        public final boolean incoming;
        public Job(UUID job, UUID boot, long worker, long operation, long generation, long source,
                long length, byte[] digest) throws IOException {
            this(job,boot,worker,operation,generation,source,length,digest,false);
        }
        private Job(UUID job,UUID boot,long worker,long operation,long generation,long source,
                long length,byte[] digest,boolean incoming) throws IOException {
            if (!uuid(job) || !uuid(boot) || worker <= 0 || operation <= 0 || generation <= 0 || (!incoming && source <= 0)
                    || (incoming && (source != 0 || length != 0 || !zeroDigest(digest)))
                    || length < 0 || length > 16L * 1024 * 1024 || digest == null || digest.length != 32)
                throw new IOException("Transfer identity refused");
            this.job=job; this.boot=boot; this.worker=worker; this.operation=operation;
            this.generation=generation; this.source=source; this.length=length; this.digest=digest.clone(); this.incoming=incoming;
        }
        public static Job incoming(UUID job,UUID boot,long worker,long operation,long generation) throws IOException {
            return new Job(job,boot,worker,operation,generation,0,0,new byte[32],true);
        }
        private static boolean zeroDigest(byte[] digest) {
            if(digest==null || digest.length!=32)return false;
            for(final byte value:digest)if(value!=0)return false;
            return true;
        }
        static boolean uuid(UUID id) { return id != null && id.version() == 4 && id.variant() == 2; }
        public void write(Parcel out) {
            out.writeLong(job.getMostSignificantBits()); out.writeLong(job.getLeastSignificantBits());
            out.writeLong(boot.getMostSignificantBits()); out.writeLong(boot.getLeastSignificantBits());
            for (long value : new long[]{worker, operation, generation, source, length}) out.writeLong(value);
            out.writeByteArray(digest);
        }
        static Job read(Parcel in) throws IOException { return read(in,false); }
        static Job readReceive(Parcel in) throws IOException { return read(in,true); }
        private static Job read(Parcel in,boolean incoming) throws IOException {
            if (in.dataAvail() < 108) throw new IOException("Short transfer identity");
            final var job = new UUID(in.readLong(), in.readLong());
            final var boot = new UUID(in.readLong(), in.readLong());
            final long worker=in.readLong(), operation=in.readLong(), generation=in.readLong(), source=in.readLong(), length=in.readLong();
            final int position=in.dataPosition(), size=in.readInt();
            if (size != 32 || in.dataAvail() < 32) throw new IOException("Transfer digest bound");
            final var digest=new byte[32]; in.setDataPosition(position); in.readByteArray(digest);
            return new Job(job, boot, worker, operation, generation, source, length, digest,incoming);
        }
        boolean same(Job other) {
            return other != null && incoming==other.incoming && job.equals(other.job) && boot.equals(other.boot) && worker==other.worker
                    && operation==other.operation && generation==other.generation && source==other.source
                    && length==other.length && java.security.MessageDigest.isEqual(digest,other.digest);
        }
    }
    /** Read bounded /proc metadata for the exact process, never a caller-selected path. */
    public static long[] observeProcess(Context context, int pid, String suffix, UUID boot) throws IOException {
        if(context==null) throw new IOException("Process identity refused");
        final var original=OwnedProcessObserver.forRole(context.getPackageName(),pid,Process.myUid(),suffix,boot,0);
        return new long[]{pid,original.observe()}; // One-shot authentication only; v3 owns a retained observer.
    }
    private static final class Coordinator {
        final Context context;
        final OwnedTransferMetadata working = new OwnedTransferMetadata();
        final UUID incarnation=UUID.randomUUID();
        final Semaphore admission=new Semaphore(1);
        final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(2),r->new Thread(r,"owned-transfer"));
        final Binder endpoint;
        volatile boolean fenced;
        Job job; int parentPid; long parentStartTicks; IBinder parent;
        boolean prepared;
        volatile OwnedSourceAdapter source;
        volatile OwnedInboundStorageAdapter incomingStorage;
        volatile Client client;
        volatile SendOperation operation;
        volatile PlatformSystemChainValidator trust;
        volatile long nativeWorkspaceOwner; // Original native constituent, retained even on failure.
        Coordinator(Context context) {
            this.context=context;
            endpoint=new Binder() {
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {
                    if (((code<IDENTIFY || code>OBSERVE) && code!=RECEIVE_IDENTIFY && code!=PREPARE_RECEIVE && code!=PREPARE_RECEIVE_STORAGE) || reply==null || !synchronous(flags)
                            || Binder.getCallingUid()!=Process.myUid() || data.hasFileDescriptors()
                            || data.dataSize()>MAX_REQUEST || !admission.tryAcquire()) return false;
                    final int caller=Binder.getCallingPid();
                    try {
                        if(data.dataAvail()<4 || data.readInt()!=MAGIC) return false;
                        if(code==IDENTIFY || code==RECEIVE_IDENTIFY) { working.control(); return identify(caller,data,reply,code==RECEIVE_IDENTIFY); }
                        if(job==null || caller!=parentPid || parent==null || !parent.isBinderAlive()) return false;
                        if(code==CANCEL) {
                            if(data.dataAvail()!=0) return false;
                            fence(); reply.writeInt(MAGIC); reply.writeInt(1); return true;
                        }
                        if(code==OBSERVE) {
                            if(data.dataAvail()!=0) return false;
                            // Native retirement is only a constituent fact. No external retirement/grant is returned.
                            reply.writeInt(MAGIC); reply.writeInt(fenced?1:0);
                            reply.writeInt(source!=null && source.readerRetired()?1:0);
                            reply.writeInt(operation!=null && operation.retired()?1:0); return true;
                        }
                        if(prepared || fenced || (job.incoming ? code!=PREPARE_RECEIVE && code!=PREPARE_RECEIVE_STORAGE : code!=PREPARE)) return false;
                        working.control();
                        prepared=true; // Mark before uncertain dispatch/parse/factory; no retry.
                        if(!job.same(job.incoming?Job.readReceive(data):Job.read(data))) return false;
                        if(job.incoming) {
                            final int route=data.readInt();
                            final String mailbox=data.readString(), relay=data.readString(), port=data.readString();
                            final IBinder storage,storageToken;final UUID storageOwner;final long storagePid,storageTicks,storageUid,transferPid,transferTicks,transferUid;
                            if(code==PREPARE_RECEIVE_STORAGE) {
                                storage=data.readStrongBinder();storageToken=data.readStrongBinder();
                                storageOwner=new UUID(data.readLong(),data.readLong());
                                storagePid=data.readLong();storageTicks=data.readLong();storageUid=data.readLong();
                                transferPid=data.readLong();transferTicks=data.readLong();transferUid=data.readLong();
                                if(storage==null || storageToken==null || !Job.uuid(storageOwner) || storagePid!=parentPid
                                        || storageTicks!=parentStartTicks || storageUid!=Process.myUid() || transferPid!=Process.myPid()
                                        || transferTicks<=0 || transferUid!=Process.myUid())throw new IOException("Incoming storage owner refused");
                            } else {storage=null;storageToken=null;storageOwner=null;storagePid=storageTicks=storageUid=transferPid=transferTicks=transferUid=0;}
                            if(data.dataAvail()!=0 || route!=0) throw new IOException("Incoming policy refused");
                            final var servers=SharingServerConfig.custom(mailbox,relay,port).requireRoute(false);
                            worker.execute(()->prepareReceive(servers,storage,storageToken,storageOwner,storagePid,storageTicks,storageUid,transferPid,transferTicks,transferUid));
                            reply.writeInt(MAGIC);reply.writeInt(1);return true; // Dispatch only.
                        }
                        final var sourceEndpoint=data.readStrongBinder(); final var sourceToken=data.readStrongBinder();
                        final long high=data.readLong(), low=data.readLong(), storagePid=data.readLong();
                        final int route=data.readInt();
                        final String mailbox=data.readString(), relay=data.readString(), port=data.readString(), name=data.readString();
                        if(data.dataAvail()!=0 || route!=0 || sourceEndpoint==null || sourceToken==null
                                || name==null || name.length()>255 || name.getBytes(StandardCharsets.UTF_8).length>255)
                            throw new IOException("Prepared policy refused");
                        // No route substitution: Tor needs its separate exact native-lease composition.
                        final var servers=SharingServerConfig.custom(mailbox,relay,port).requireRoute(false);
                        // Return dispatch receipt before native preparation calls its storage Source.
                        // The storage owner is waiting here on its sole worker; waiting for the factory
                        // would deadlock that worker against the subsequent Source_OPEN callback.
                        worker.execute(()->prepare(sourceEndpoint,sourceToken,high,low,storagePid,servers,name));
                        reply.writeInt(MAGIC); reply.writeInt(1); return true;
                    } catch(Exception | LinkageError failed) { fence(); return false; }
                    finally { admission.release(); }
                }
            };
        }
        private boolean identify(int caller,Parcel data,Parcel reply,boolean incoming) throws Exception {
            final var proposed=incoming?Job.readReceive(data):Job.read(data);
            final var witness=data.readStrongBinder();
            if(data.dataAvail()!=0 || witness==null || caller==Process.myPid()) return false;
            final var storageIdentity=observeProcess(context,caller,":owned_content",proposed.boot);
            if(job!=null && parentStartTicks!=storageIdentity[1])return false;
            if(job!=null && (!job.same(proposed) || parent!=witness || caller!=parentPid)) return false;
            if(job==null) {
                job=proposed; parent=witness; parentPid=caller;parentStartTicks=storageIdentity[1];
                witness.linkToDeath(this::fence,0);
            }
            final var proof=Parcel.obtain(); final var acknowledgment=Parcel.obtain();
            try {
                proof.writeInt(MAGIC); job.write(proof);
                proof.writeLong(incarnation.getMostSignificantBits()); proof.writeLong(incarnation.getLeastSignificantBits());
                if(!witness.transact(job.incoming?RECEIVE_IDENTIFY:IDENTIFY,proof,acknowledgment,0) || acknowledgment.hasFileDescriptors()
                        || acknowledgment.dataSize()!=8 || acknowledgment.readInt()!=MAGIC || acknowledgment.readInt()!=1)
                    throw new IOException("Process witness refused");
            } finally { proof.recycle(); acknowledgment.recycle(); }
            reply.writeInt(MAGIC); reply.writeInt(1); return true;
        }
        private boolean prepare(IBinder endpoint,IBinder token,long high,long low,long storagePid,
                SharingServerConfig servers,String name) {
            try {
                if(fenced || storagePid!=parentPid || endpoint==null || token==null) throw new IOException("Source endpoint refused");
                final var connection=OwnedSourceAdapter.Connection.leased(endpoint,token,high,low,storagePid,working);
                trust=new PlatformSystemChainValidator(context,servers.mailbox().host()); trust.admit(job.generation);
                // Actual generated factory, with system-only local trust. No default Client or replacement cryptography.
                client=Deliverycore.newPlatformClient(servers.mailboxUrl(),servers.fileRelay().host(),servers.fileRelay().port(),
                        0,"",0,job.generation,generation->
                        !fenced && generation==job.generation && parent.isBinderAlive() && endpoint.isBinderAlive()?1:0,trust);
                if(client==null || client.routeGeneration()!=job.generation) throw new IOException("Native policy refused");
                nativeWorkspaceOwner=client.claimPlatformWorkspace(job.job.toString(),job.worker,job.operation,job.generation,
                        job.source,job.length,2L*1024*1024);
                if(nativeWorkspaceOwner<=0 || fenced) throw new IOException("Native workspace refused");
                confirmWorkspace(); // Actual original owner proof precedes the first Source_OPEN callback.
                if(fenced) throw new IOException("Native workspace cancelled");
                source=OwnedSourceAdapter.capture(connection,client,job.source,job.length,job.digest,name,new Events() {
                    public int code(long id,String code,int remaining) { return 0; } // No Start/code/publication authority.
                    public int progress(long id,long sent,long total) { return 0; }
                    public int outcome(long id,int value) { return 0; }
                });
                operation=source.capturedOperation();
                if(operation==null || source.constructionFailed()) throw new IOException("Native source refused");
                if(fenced) { fence(); return false; }
                return true;
            } catch(Exception | LinkageError failed) { fence(); return false; }
        }
        /** Fixed original Receive workspace only. No sink factory, operation, code, Connect or payload. */
        private void prepareReceive(SharingServerConfig servers,IBinder storage,IBinder storageToken,UUID storageOwner,
                long storagePid,long storageTicks,long storageUid,long transferPid,long transferTicks,long transferUid) {
            try {
                if(fenced || !job.incoming || parent==null || !parent.isBinderAlive())
                    throw new IOException("Incoming owner refused");
                trust=new PlatformSystemChainValidator(context,servers.mailbox().host());trust.admit(job.generation);
                client=Deliverycore.newPlatformClient(servers.mailboxUrl(),servers.fileRelay().host(),servers.fileRelay().port(),
                        0,"",0,job.generation,generation->
                        !fenced && generation==job.generation && parent.isBinderAlive()?1:0,trust);
                if(client==null || client.routeGeneration()!=job.generation)throw new IOException("Incoming native policy refused");
                nativeWorkspaceOwner=client.claimPlatformReceiveWorkspace(job.job.toString(),job.worker,
                        job.operation,job.generation,2L*1024*1024);
                if(nativeWorkspaceOwner<=0 || fenced)throw new IOException("Incoming native workspace refused");
                confirmWorkspace(); // Original native control owner; NOT a consumed operation/sink receipt.
                if(storage!=null)incomingStorage=new OwnedInboundStorageAdapter(storage,storageToken,storageOwner,job,incarnation,
                        storagePid,storageTicks,storageUid,transferPid,transferTicks,transferUid,client,nativeWorkspaceOwner);
                // Storage-only adapter. No native Sink/NewReceive/Connect/transport receipt.
            } catch(Exception | LinkageError failed) { fence(); }
        }
        private void confirmWorkspace() throws IOException {
            final var proof=Parcel.obtain(); final var reply=Parcel.obtain();
            try {
                proof.writeInt(MAGIC); job.write(proof);
                proof.writeLong(incarnation.getMostSignificantBits()); proof.writeLong(incarnation.getLeastSignificantBits());
                proof.writeLong(nativeWorkspaceOwner);
                if(fenced || !parent.transact(WORKSPACE,proof,reply,0) || reply.hasFileDescriptors()
                        || reply.dataSize()!=8 || reply.readInt()!=MAGIC || reply.readInt()!=1 || fenced)
                    throw new IOException("Native workspace witness refused");
            } catch(RemoteException failed) { throw new IOException("Native workspace witness failed",failed); }
            finally { proof.recycle();reply.recycle(); }
        }
        void fence() {
            fenced=true;
            final var incoming=incomingStorage;if(incoming!=null)incoming.fence();
            final var validator=trust; if(validator!=null) validator.cancel();
            final var actual=operation;
            if(actual!=null) try { actual.cancel(); } catch(RuntimeException | LinkageError ignored) { }
        }
    }
    static boolean synchronous(int flags) { final int semantic=flags&~0x10; return semantic==0 || semantic==0x2; }
}
