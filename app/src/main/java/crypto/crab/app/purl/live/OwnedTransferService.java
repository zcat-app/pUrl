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
import java.util.concurrent.atomic.AtomicBoolean;
import crypto.crab.app.purl.utils.SharingServerConfig;
import deliverycore.Client;
import deliverycore.Deliverycore;
import deliverycore.Events;
import deliverycore.SendOperation;

/** One original private native transfer owner, with bounded explicit live controls. */
public final class OwnedTransferService extends Service {
    public static final int MAX_LIVE_CONTROLS=2048,LIVE_CONTROL_BACKING=4096;
    public static final int MAGIC = 0x50544c31, IDENTIFY = IBinder.FIRST_CALL_TRANSACTION,
            PREPARE = IDENTIFY + 1, CANCEL = IDENTIFY + 2, OBSERVE = IDENTIFY + 3,
            WORKSPACE = IDENTIFY + 4, // Reverse witness only; not an incoming execution RPC.
            RECEIVE_IDENTIFY = IDENTIFY + 5, PREPARE_RECEIVE = IDENTIFY + 6, PREPARE_RECEIVE_STORAGE = IDENTIFY + 7, RESERVE_RECEIVE_ROUTE = IDENTIFY + 8;
    public static final int STORAGE_MAGIC=0x50495331, STORAGE_ACCEPT=1, STORAGE_WRITE=2, STORAGE_FINISH=3,
            STORAGE_ABORT=4, STORAGE_DRAIN=5, STORAGE_OBSERVE=6, STORAGE_CHUNK=32768;
    public static final int LIVE = IDENTIFY + 10, REVOKE_LIVE=IDENTIFY+11;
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
        if(!coordinator.liveRetiring)coordinator.fence(); super.onDestroy();
        // This retires this process only. It is never helper/descriptor/quota-release evidence.
        Process.killProcess(Process.myPid());
    }
    /** Fixed bounded wire identity, never scanner/content admission. */
    public static final class Job {
        public final UUID job, boot;
        public final long worker, operation, generation, source, length;
        private final byte[] digest;
        public final boolean incoming;
        public Job(UUID job, UUID boot, long worker, long operation, long generation, long source,
                long length, byte[] digest) throws IOException {
            this(job,boot,worker,operation,generation,source,length,digest,false);
        }
        private Job(UUID job,UUID boot,long worker,long operation,long generation,long source,
                long length,byte[] digest,boolean incoming) throws IOException {
            if (!uuid(job) || !uuid(boot) || worker <= 0 || operation <= 0 || generation <= 0 || (!incoming && source <= 0)
                    || (incoming && (source != 0 || length != 0 || !zeroDigest(digest)))
                    || length < 0 || length > LiveFilePolicy.MAX_BYTES || digest == null || digest.length != 32)
                throw new IOException("Transfer identity refused");
            this.job=job; this.boot=boot; this.worker=worker; this.operation=operation;
            this.generation=generation; this.source=source; this.length=length; this.digest=digest.clone(); this.incoming=incoming;
        }
        public static Job incoming(UUID job,UUID boot,long worker,long operation,long generation) throws IOException {
            return new Job(job,boot,worker,operation,generation,0,0,new byte[32],true);
        }
        public byte[] digest() { return digest.clone(); }
        public boolean matchesDigest(byte[] other) { return java.security.MessageDigest.isEqual(digest,other); }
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
    /** Original private execution owner. PREPARE binds it but never calls start(). */
    private static final class SendOwner implements Events {
        private final Coordinator original;
        private final Client nativeClient;
        private final String jobID;
        // Original workspace, worker, transfer action/generation, source, length,
        // and separately the immutable Source generation. No caller-supplied native ID.
        private final long[] identity = new long[7];
        private volatile OwnedSourceAdapter source;
        private volatile SendOperation nativeOperation;
        private volatile boolean fenced;
        private boolean bound, startAttempted, codeSeen, codeTaken;
        private String allocatedCode;
        private long nativeID, progress, codeDeadline;
        private int remainingMillis, outcome, progressCalls;
        private final long progressLimit;
        private SendOwner(Coordinator original) throws IOException {
            this.original=original; nativeClient=original.client; jobID=original.job.job.toString();
            final var job=original.job;
            if(job.incoming || nativeClient==null || original.nativeWorkspaceOwner<=0)throw refused();
            identity[0]=original.nativeWorkspaceOwner;identity[1]=job.worker;identity[2]=job.operation;
            identity[3]=job.generation;identity[4]=job.source;identity[5]=job.length;
            // Actual file-v1 owned snapshot Reader fills every 16KiB-secretbox.Overhead record.
            progressLimit=(job.length+16367)/16368;
        }
        private void bind() throws IOException {
            final var actual=original.operation;final var captured=original.source;
            if(actual==null || captured==null || actual!=captured.capturedOperation()
                    || !captured.originalFor(nativeClient,actual,original.job,original.parentPid))throw refused();
            synchronized(this) {
                if(bound || fenced || original.fenced)throw refused();
                source=captured;nativeOperation=actual;nativeID=actual.id();
                identity[6]=actual.sourceGeneration();
                if(nativeID<=0 || identity[6]<=0 || actual.declaredBytes()!=identity[5])throw refused();
                bound=true;
            }
        }
        private static IOException refused(){return new IOException("Original Send owner refused");}
        private static void worker(){
            if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())
                throw new IllegalStateException("Owned Send requires a worker");
        }
        private void current() throws IOException {
            if(fenced || original.fenced || original.sendOwner!=this || original.job.incoming
                    || original.client!=nativeClient || original.source!=source || original.operation!=nativeOperation
                    || original.nativeWorkspaceOwner!=identity[0] || !original.parentCurrent()
                    || source==null || !source.originalFor(nativeClient,nativeOperation,original.job,original.parentPid))throw refused();
        }
        /** Called by JNI too, outside Go owner locks. No returned authority boolean. */
        private void verifyStartBoundary() throws IOException {
            worker();current();
            synchronized(this){if(!bound || !startAttempted || fenced || codeSeen || outcome!=0)throw refused();}
        }
        /** Private and uncalled by ordinary product code. Unknown entry is terminal; no retry. */
        private void start() throws IOException {
            worker();
            synchronized(this){if(!bound || startAttempted || fenced)throw refused();startAttempted=true;}
            try {verifyStartBoundary();if(startNative()!=1)throw refused();current();}
            catch(Exception | LinkageError failed){fence();throw refused();}
        }
        private native int startNative() throws Exception;
        private void fence(){
            fenced=true; // Publish before native cancellation; never wait for Source/Binder I/O.
            synchronized(this){allocatedCode=null;}
            final var actual=nativeOperation;
            if(actual!=null)try{actual.cancel();}catch(RuntimeException | LinkageError retained){/* No retirement fact. */}
        }
        private void tag(long id) throws IOException {
            worker();current();
            synchronized(this){if(!bound || !startAttempted || fenced || nativeID!=id || outcome!=0)throw refused();}
        }
        private static boolean codeShape(String value){
            if(value==null || value.length()<14 || value.length()>255)return false;
            int at=0,words=0;
            if(value.charAt(0)<'1' || value.charAt(0)>'9')return false;
            while(at<value.length() && value.charAt(at)>='0' && value.charAt(at)<='9')at++;
            while(at<value.length()){
                if(value.charAt(at++)!='-')return false;
                final int begin=at;
                while(at<value.length() && value.charAt(at)>='a' && value.charAt(at)<='z')at++;
                if(at==begin || ++words>6)return false;
            }
            return words==6;
        }
        @Override public int code(long id,String code,int remaining) throws Exception {
            tag(id);
            synchronized(this){
                if(fenced || codeSeen || !codeShape(code) || !OwnedLiveDeadline.sendCodeRemaining(identity[5],remaining))throw refused();
                codeSeen=true;allocatedCode=code;remainingMillis=remaining;codeDeadline=android.os.SystemClock.elapsedRealtime()+remaining;
            }
            return 1; // Bounded private retention only; no UI, automatic clipboard or transmission.
        }
        /** Excluded controlled-peer driver consumes it once outside the native callback. */
        private String takeCode() throws IOException {
            worker();current();
            synchronized(this){
                if(fenced || !codeSeen || codeTaken || allocatedCode==null)throw refused();
                codeTaken=true;final String result=allocatedCode;allocatedCode=null;return result;
            }
        }
        @Override public int progress(long id,long sent,long total) throws Exception {
            tag(id);
            synchronized(this){
                if(fenced || !codeSeen || total!=identity[5] || sent<=progress || sent>total
                        || ++progressCalls>progressLimit)throw refused();
                progress=sent;
            }
            return 1;
        }
        @Override public int outcome(long id,int status) throws Exception {
            tag(id);
            synchronized(this){
                if(fenced || (status!=1 && status!=2) || status==1 && (!codeSeen || progress!=identity[5]))throw refused();
                outcome=status;allocatedCode=null;
            }
            return 1; // Transport ACK only. Source/native/external retirement and quota remain separate.
        }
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
        private IBinder parentComponent;
        private UUID parentEpoch;
        private OwnedServiceIdentity.Birth ownBirth;
        private boolean identifyAttempted;
        private volatile boolean identified;
        private final AtomicBoolean routeProofAttempted=new AtomicBoolean();
        volatile boolean prepared;
        volatile boolean routeMetadataReserved,routeMetadataConsumed;
        volatile OwnedSourceAdapter source;
        volatile OwnedInboundStorageAdapter incomingStorage;
        volatile OwnedReceiveRouteLease.Remote incomingRoute;
        volatile Client client;
        volatile SendOperation operation;
        volatile SendOwner sendOwner;
        volatile PlatformSystemChainValidator trust;
        volatile OwnedReceiveAdapter liveReceiver;
        volatile deliverycore.ReceiveOperation liveReceive;
        volatile int liveOutcome;
        private int liveCalls;
        volatile long liveProgress,liveTotal,liveAbsolute,liveOfferExpiry;
        volatile String liveOffer;
        volatile boolean liveStarted,liveRetiring,preparationFinished;

        volatile long nativeWorkspaceOwner; // Original native constituent, retained even on failure.
        Coordinator(Context context) {
            this.context=context;
            endpoint=new Binder() {
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) throws RemoteException {
                    if(code==OwnedServiceIdentity.TRANSACTION)return routeIdentity(data,reply,flags);
                    if(code==REVOKE_LIVE) {
                        if((flags&~0x10)!=IBinder.FLAG_ONEWAY || Binder.getCallingUid()!=Process.myUid()
                                || data.hasFileDescriptors() || data.dataSize()>256 || !identified)return false;
                        try {
                            if(data.readInt()!=MAGIC || data.readStrongBinder()!=parent)return false;
                            final var original=job.incoming?Job.readReceive(data):Job.read(data);
                            if(data.dataAvail()!=0 || !job.same(original))return false;
                            fence();return true;
                        }catch(Exception|LinkageError rejected){return false;}
                    }
                    if(code==LIVE)return live(data,reply,flags);
                    if (((code<IDENTIFY || code>OBSERVE) && code!=RECEIVE_IDENTIFY && code!=PREPARE_RECEIVE && code!=PREPARE_RECEIVE_STORAGE && code!=RESERVE_RECEIVE_ROUTE) || reply==null || !synchronous(flags)
                            || Binder.getCallingUid()!=Process.myUid() || data.hasFileDescriptors()
                            || data.dataSize()>MAX_REQUEST || !admission.tryAcquire()) return false;
                    final int caller=Binder.getCallingPid();
                    try {
                        if(data.dataAvail()<4 || data.readInt()!=MAGIC) return false;
                        if(code==IDENTIFY || code==RECEIVE_IDENTIFY) { working.control(); return identify(caller,data,reply,code==RECEIVE_IDENTIFY); }
                        if(!parentCurrent() || caller!=parentPid) return false;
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
                        if(code==RESERVE_RECEIVE_ROUTE) {
                            working.control();
                            if(prepared || fenced || routeMetadataReserved || !job.same(job.incoming?Job.readReceive(data):Job.read(data)) || data.dataAvail()!=0)
                                throw new IOException("Original route reservation refused");
                            routeMetadataReserved=true; // Ambiguous/failed debit cannot be retried.
                            working.charge(OwnedReceiveRouteLease.FIXED_METADATA);
                            reply.writeInt(MAGIC);reply.writeInt(1);return true; // No Client, workspace, route or payload.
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
                                        || transferTicks!=ownBirth.ticks() || transferUid!=Process.myUid())throw new IOException("Incoming storage owner refused");
                            } else {storage=null;storageToken=null;storageOwner=null;storagePid=storageTicks=storageUid=transferPid=transferTicks=transferUid=0;}
                            final IBinder routeLease=route==1?data.readStrongBinder():null;
                            final IBinder routeOwner=route==1?data.readStrongBinder():null;
                            if(data.dataAvail()!=0 || route<0 || route>1 || route==1 && (routeLease==null || routeOwner==null || storage==null))
                                throw new IOException("Incoming policy refused");
                            if(route==1 ? !routeMetadataReserved || routeMetadataConsumed : routeMetadataReserved)
                                throw new IOException("Original route budget not admitted");
                            if(route==1)routeMetadataConsumed=true; // Before ambiguous worker dispatch.
                            final var servers=SharingServerConfig.custom(mailbox,relay,port).requireRoute(route==1);
                            worker.execute(()->prepareReceive(servers,storage,storageToken,storageOwner,storagePid,storageTicks,storageUid,transferPid,transferTicks,transferUid,route,routeLease,routeOwner));
                            reply.writeInt(MAGIC);reply.writeInt(1);return true; // Dispatch only.
                        }
                        final var sourceEndpoint=data.readStrongBinder(); final var sourceToken=data.readStrongBinder();
                        final long high=data.readLong(), low=data.readLong(), storagePid=data.readLong();
                        final int route=data.readInt();
                        final String mailbox=data.readString(), relay=data.readString(), port=data.readString(), name=data.readString();
                        final IBinder sendRoute=route==1?data.readStrongBinder():null;
                        final IBinder sendOwner=route==1?data.readStrongBinder():null;
                        if(data.dataAvail()!=0 || route<0 || route>1 || route==1 && (sendRoute==null || sendOwner==null || !routeMetadataReserved) || sourceEndpoint==null || sourceToken==null
                                || name==null || name.length()>255 || name.getBytes(StandardCharsets.UTF_8).length>255)
                            throw new IOException("Prepared policy refused");
                        // No route substitution: Tor needs its separate exact native-lease composition.
                        final var servers=SharingServerConfig.custom(mailbox,relay,port).requireRoute(route==1);
                        // Return dispatch receipt before native preparation calls its storage Source.
                        // The storage owner is waiting here on its sole worker; waiting for the factory
                        // would deadlock that worker against the subsequent Source_OPEN callback.
                        worker.execute(()->prepare(sourceEndpoint,sourceToken,high,low,storagePid,servers,name,route,sendRoute,sendOwner));
                        reply.writeInt(MAGIC); reply.writeInt(1); return true;
                    } catch(Exception | LinkageError failed) { fence(); return false; }
                    finally { admission.release(); }
                }
            };
        }
        private boolean live(Parcel data,Parcel reply,int flags) {
            if(reply==null || !synchronous(flags) || Binder.getCallingUid()!=Process.myUid()
                    || Binder.getCallingPid()!=parentPid || !parentCurrent()
                    || data.hasFileDescriptors() || data.dataSize()>2048)return false;
            try {
                synchronized(this){if(++liveCalls>MAX_LIVE_CONTROLS+1)throw new IOException("Live control limit");working.charge(LIVE_CONTROL_BACKING);}
                if(data.readInt()!=MAGIC)return false;
                final int command=data.readInt();final String code=data.readString();final long deadline=data.readLong();
                if(data.dataAvail()!=0 || code==null || code.length()>255 || command<1 || command>6 || command!=1 && deadline!=0)return false;
                if(command==6) {
                    final boolean retired=job!=null && (job.incoming?liveReceive!=null && liveReceive.retired():operation!=null && operation.retired());
                    if(!retired || (job.incoming?liveOutcome:sendOwner.outcome)!=1)throw new IOException("Successful retirement absent");
                    if(job.incoming)liveReceiver.completedReceipt();
                    liveRetiring=true;
                } else if(command!=4) {
                    if(command==5)fence();
                    else worker.execute(()->{
                        try {
                            if(fenced)throw new IOException("Live operation fenced");
                            if(command==1) {
                                if(liveStarted || client==null || job==null || !OwnedLiveDeadline.start(job.incoming,deadline,android.os.SystemClock.elapsedRealtime()))throw new IOException("Live start unavailable");
                                liveStarted=true;liveAbsolute=job.incoming?deadline:0;
                                if(job.incoming) {
                                    if(incomingStorage==null)throw new IOException("Incoming storage unavailable");
                                    liveReceiver=OwnedReceiveAdapter.capture(incomingStorage,code,true,new deliverycore.ReceiveEvents(){
                                        @Override public int offer(long id,deliverycore.ReceiveOffer offer,int remaining) {
                                            if(offer==null || offer.suggestedName()==null || offer.declaredBytes()<0
                                                    || offer.declaredBytes()>LiveFilePolicy.MAX_BYTES
                                                    || !OwnedLiveDeadline.offerRemaining(remaining))return 0;
                                            final long cutoff;
                                            try{cutoff=OwnedLiveDeadline.offerCutoff(android.os.SystemClock.elapsedRealtime(),remaining,liveAbsolute);}
                                            catch(IllegalArgumentException expired){return 0;}
                                            liveTotal=offer.declaredBytes();liveOfferExpiry=cutoff;liveOffer=offer.suggestedName();return 1;
                                        }
                                        @Override public int progress(long id,long done,long total){liveProgress=done;liveTotal=total;return 1;}
                                        @Override public int outcome(long id,int value){liveOutcome=value;return 1;}
                                    });
                                    liveReceive=liveReceiver.capturedOperation();
                                    if(liveReceive==null)throw new IOException("Incoming operation unavailable");
                                    if(!OwnedLiveDeadline.current(deadline,android.os.SystemClock.elapsedRealtime())) {
                                        liveReceive.cancel();throw new IOException("Original Receive deadline expired");
                                    }
                                    liveReceive.connectBefore(deadline);
                                } else {if(sendOwner==null)throw new IOException("Send owner unavailable");sendOwner.start();}
                            } else {
                                if(liveReceive==null || liveOffer==null)throw new IOException("No live offer");
                                final long id=liveReceive.id();
                                liveOffer=null;
                                if(command==2)liveReceive.receive(id);else liveReceive.decline(id);
                            }
                        }catch(Exception|LinkageError failure){liveOutcome=2;fence();}
                    });
                }
                final String currentOffer=liveOffer;
                String allocated="",name=currentOffer==null?"":currentOffer;
                int result=liveOutcome;long done=liveProgress,total=liveTotal;
                if(sendOwner!=null)synchronized(sendOwner) {
                    if(command==4 && sendOwner.allocatedCode!=null){allocated=sendOwner.allocatedCode;sendOwner.allocatedCode=null;}
                    result=sendOwner.outcome==0?result:sendOwner.outcome;done=sendOwner.progress;total=job.length;
                }
                final boolean prepared=job!=null && (job.incoming?incomingStorage!=null:sendOwner!=null);
                boolean retired=job!=null && (job.incoming?liveReceive!=null && liveReceive.retired():operation!=null && operation.retired());
                if(retired && job.incoming && result==1 && liveReceiver!=null)liveReceiver.completedReceipt();
                if(retired && !job.incoming && incomingRoute!=null)incomingRoute.retireAfterReceipt();
                reply.writeInt(MAGIC);reply.writeInt(prepared?1:0);reply.writeInt(fenced?1:0);
                reply.writeInt(result);reply.writeInt(retired?1:0);reply.writeLong(done);reply.writeLong(total);
                reply.writeString(allocated);reply.writeString(name);
                final long expiry=job!=null && !job.incoming && sendOwner!=null?sendOwner.codeDeadline:
                    name.isEmpty()?liveAbsolute:Math.min(liveAbsolute,liveOfferExpiry);
                reply.writeLong(expiry);
                reply.writeInt(fenced && (!prepared || preparationFinished) && liveReceive==null && operation==null?1:0);return true;
            }catch(Exception|LinkageError failure){fence();return false;}
        }
        private boolean identify(int caller,Parcel data,Parcel reply,boolean incoming) throws Exception {
            OwnedTransferBoundary.requireAdmitted();
            if(fenced || identifyAttempted || caller<=0 || caller==Process.myPid())return false;
            identifyAttempted=true;
            final int callerUid=Binder.getCallingUid();
            final var challenge=OwnedServiceIdentity.Challenge.read(data);
            final var proposed=challenge.job();
            final var witness=data.readStrongBinder();
            if(data.dataAvail()!=0 || witness==null || proposed.incoming!=incoming) return false;
            final var storage=OwnedServiceIdentity.verifyExisting(context,OwnedServiceIdentity.Role.STORAGE,challenge,witness);
            if(fenced || !storage.birth.matchesCaller(caller,callerUid,proposed.boot) || !witness.isBinderAlive())return false;
            final var birth=OwnedServiceIdentity.self(context,OwnedServiceIdentity.Role.TRANSFER,proposed.boot,incarnation);
            storage.endpoint.linkToDeath(this::fence,0);
            witness.linkToDeath(this::fence,0);
            final var proof=Parcel.obtain(); final var acknowledgment=Parcel.obtain();
            try {
                proof.writeInt(MAGIC); challenge.write(proof); birth.write(proof);
                OwnedServiceIdentity.writeUuid(proof,storage.birth.incarnation());
                if(fenced || !witness.transact(incoming?RECEIVE_IDENTIFY:IDENTIFY,proof,acknowledgment,0)
                        || acknowledgment.hasFileDescriptors() || acknowledgment.dataSize()!=8
                        || acknowledgment.readInt()!=MAGIC || acknowledgment.readInt()!=1
                        || fenced || !storage.current() || !witness.isBinderAlive())
                    throw new IOException("Process witness refused");
            } finally { proof.recycle(); acknowledgment.recycle(); }
            job=proposed; parent=witness; parentPid=caller; parentStartTicks=storage.birth.ticks();
            parentComponent=storage.endpoint; parentEpoch=storage.birth.incarnation(); ownBirth=birth;
            identified=true;
            reply.writeInt(MAGIC); reply.writeInt(1); reply.writeInt(10); return true;
        }

        private boolean parentCurrent() {
            return identified && parent.isBinderAlive() && parentComponent.isBinderAlive();
        }

        /** The main route owner calls the exact already-bound component, never an address from the request. */
        private boolean routeIdentity(Parcel data,Parcel reply,int flags) {
            try {
                if(fenced || !parentCurrent() || !prepared || !routeMetadataReserved)return false;
                final var challenge=OwnedServiceIdentity.request(data,reply,flags);
                if(data.dataAvail()!=0 || !job.same(challenge.job()) || !routeProofAttempted.compareAndSet(false,true))return false;
                final var birth=OwnedServiceIdentity.self(context,OwnedServiceIdentity.Role.TRANSFER,job.boot,incarnation);
                if(fenced || !parentCurrent() || !ownBirth.equals(birth))return false;
                OwnedServiceIdentity.reply(reply,challenge,birth);
                return true;
            } catch(IOException | RuntimeException | LinkageError rejected) { return false; }
        }

        private boolean prepare(IBinder endpoint,IBinder token,long high,long low,long storagePid,
                SharingServerConfig servers,String name,int route,IBinder routeEndpoint,IBinder routeOwner) {
            try {
                if(fenced || !parentCurrent() || storagePid!=parentPid || endpoint==null || token==null
                        || high!=parentEpoch.getMostSignificantBits() || low!=parentEpoch.getLeastSignificantBits())
                    throw new IOException("Source endpoint refused");
                final var connection=OwnedSourceAdapter.Connection.leased(endpoint,token,high,low,storagePid,working);
                final var capturedRoute=route==1?new OwnedReceiveRouteLease.Remote(routeEndpoint,routeOwner,job,incarnation,servers,this::fence):null;
                incomingRoute=capturedRoute;
                trust=new PlatformSystemChainValidator(context,servers.mailbox().host()); trust.admit(job.generation);
                // Actual generated factory, with system-only local trust. No default Client or replacement cryptography.
                client=Deliverycore.newPlatformClient(servers.mailboxUrl(),servers.fileRelay().host(),servers.fileRelay().port(),
                        route,capturedRoute==null?"":capturedRoute.proxyIP,capturedRoute==null?0:capturedRoute.proxyPort,job.generation,generation->
                        !fenced && generation==job.generation && parentCurrent() && endpoint.isBinderAlive()
                                && (capturedRoute==null || capturedRoute.current(generation))?1:0,trust);
                if(client==null || client.routeGeneration()!=job.generation) throw new IOException("Native policy refused");
                nativeWorkspaceOwner=client.claimPlatformWorkspace(job.job.toString(),job.worker,job.operation,job.generation,
                        job.source,job.length,LiveFilePolicy.WORKING_BYTES);
                if(nativeWorkspaceOwner<=0 || fenced) throw new IOException("Native workspace refused");
                confirmWorkspace(); // Actual original owner proof precedes the first Source_OPEN callback.
                if(fenced) throw new IOException("Native workspace cancelled");
                working.charge(OwnedTransferMetadata.SEND_OWNER); // Before owner/facts/code producers; never refunded.
                sendOwner=new SendOwner(this);
                source=OwnedSourceAdapter.capture(connection,client,job.source,job.length,job.digest,name,sendOwner);
                operation=source.capturedOperation();
                if(operation==null || source.constructionFailed()) throw new IOException("Native source refused");
                sendOwner.bind(); // Exact original result only. PREPARE still never starts transport.
                if(fenced) { fence(); return false; }
                return true;
            } catch(Exception | LinkageError failed) { fence(); return false; }
            finally{preparationFinished=true;}
        }
        /** Fixed original Receive workspace/route only. No code, Connect, payload or scanner admission. */
        private void prepareReceive(SharingServerConfig servers,IBinder storage,IBinder storageToken,UUID storageOwner,
                long storagePid,long storageTicks,long storageUid,long transferPid,long transferTicks,long transferUid,
                int routeMode,IBinder routeLease,IBinder routeOwner) {
            try {
                if(fenced || !job.incoming || !parentCurrent())
                    throw new IOException("Incoming owner refused");
                final OwnedReceiveRouteLease.Remote capturedRoute;
                if(routeMode==1) {
                    if(!routeMetadataReserved || !routeMetadataConsumed)throw new IOException("Original route metadata absent");
                    capturedRoute=new OwnedReceiveRouteLease.Remote(routeLease,routeOwner,job,incarnation,servers,this::fence);
                    incomingRoute=capturedRoute;
                    if(fenced || !capturedRoute.current(job.generation))throw new IOException("Incoming Tor lease refused");
                } else if(routeMode==0 && routeLease==null && routeOwner==null) capturedRoute=null;
                else throw new IOException("Incoming fixed route refused");
                trust=new PlatformSystemChainValidator(context,servers.mailbox().host());trust.admit(job.generation);
                client=Deliverycore.newPlatformClient(servers.mailboxUrl(),servers.fileRelay().host(),servers.fileRelay().port(),
                        routeMode,capturedRoute==null?"":capturedRoute.proxyIP,capturedRoute==null?0:capturedRoute.proxyPort,
                        job.generation,generation->!fenced && OwnedLiveDeadline.current(liveAbsolute,android.os.SystemClock.elapsedRealtime()) && generation==job.generation && parentCurrent()
                                && (capturedRoute==null || capturedRoute.current(generation))?1:0,trust);
                if(client==null || client.routeGeneration()!=job.generation)throw new IOException("Incoming native policy refused");
                nativeWorkspaceOwner=client.claimPlatformReceiveWorkspace(job.job.toString(),job.worker,
                        job.operation,job.generation,LiveFilePolicy.WORKING_BYTES);
                if(nativeWorkspaceOwner<=0 || fenced)throw new IOException("Incoming native workspace refused");
                confirmWorkspace(); // Original native control owner; NOT a consumed operation/sink receipt.
                if(storage!=null)incomingStorage=new OwnedInboundStorageAdapter(storage,storageToken,storageOwner,job,incarnation,
                        storagePid,storageTicks,storageUid,transferPid,transferTicks,transferUid,client,nativeWorkspaceOwner);
                if(incomingStorage!=null)incomingStorage.bindRoute(capturedRoute);
                if(fenced)fence(); // Fence may have raced the original adapter's construction.
                // Storage-only adapter. No native Sink/NewReceive/Connect/transport receipt.
            } catch(Exception | LinkageError failed) { fence(); }
            finally{preparationFinished=true;}
        }
        private void confirmWorkspace() throws IOException {
            final var proof=Parcel.obtain(); final var reply=Parcel.obtain();
            try {
                proof.writeInt(MAGIC); job.write(proof);
                proof.writeLong(incarnation.getMostSignificantBits()); proof.writeLong(incarnation.getLeastSignificantBits());
                proof.writeLong(nativeWorkspaceOwner);
                if(fenced || !parentCurrent() || !parent.transact(WORKSPACE,proof,reply,0) || reply.hasFileDescriptors()
                        || reply.dataSize()!=8 || reply.readInt()!=MAGIC || reply.readInt()!=1 || fenced || !parentCurrent())
                    throw new IOException("Native workspace witness refused");
            } catch(RemoteException failed) { throw new IOException("Native workspace witness failed",failed); }
            finally { proof.recycle();reply.recycle(); }
        }
        void fence() {
            fenced=true;
            final var sending=sendOwner;if(sending!=null)sending.fence();
            final var incoming=incomingStorage;if(incoming!=null){incoming.fence();incoming.cancelCapturedReceive();}
            final var validator=trust; if(validator!=null) validator.cancel();
            final var actual=operation;
            if(actual!=null) try { actual.cancel(); } catch(RuntimeException | LinkageError ignored) { }
        }
    }
    static boolean synchronous(int flags) { final int semantic=flags&~0x10; return semantic==0 || semantic==0x2; }
}
