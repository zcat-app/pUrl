package crypto.crab.app.purl.model;

import android.app.Application;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import crypto.crab.app.purl.live.OwnedServiceIdentity;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Serialized owned-content IPC. Bounded copied bytes; original typed epochs own Library publication and retirement. No descriptor/URI or scan grants. */
public final class OwnedContentService extends Service {
    public static final int TRANSACTION = IBinder.FIRST_CALL_TRANSACTION, MAGIC = 0x504f5332;
    public static final int OPEN = 0, BEGIN = 1, WRITE = 2, FINISH = 3, DELETE = 4,
            STATUS = 5, CLEAN_CLOSE = 6, SWEEP_HIDDEN = 7;
    public static final int MAX_BODY = 65536;
    public static final int LIBRARY_TRANSACTION=IBinder.FIRST_CALL_TRANSACTION+4;
    public static final int LIBRARY_CANCEL_TRANSACTION=IBinder.FIRST_CALL_TRANSACTION+5;
    public static final int LIVE_ROUTE_TRANSACTION=IBinder.FIRST_CALL_TRANSACTION+7, LIVE_REVOKE_TRANSACTION=IBinder.FIRST_CALL_TRANSACTION+8;
    static final int RAW_CATEGORY=41,RAW_OPEN=42,RAW_INDEX=43,RAW_FRAME=44,RAW_CLOSE=45,RAW_DRAIN=46,RAW_SELECT_OPEN=47,RAW_SELECT_READY=48,RAW_SELECT_REVIEW=49;
    public static final int LIVE_RESERVE=38,LIVE_BIND=39,LIVE_CONTROL=40;
    public static final int LIBRARY_BEGIN=20,LIBRARY_INFO=21,LIBRARY_LIST=22,LIBRARY_DERIVE=23,
            LIBRARY_REVIEW=24,LIBRARY_KEEP=25,LIBRARY_INVALIDATE=26,LIBRARY_DELETE=27,
            LIBRARY_PIXELS_OPEN=28,LIBRARY_PIXELS_ROW=29,LIBRARY_PIXELS_CLOSE=30,
            LIBRARY_MEMORY_BEGIN=31,LIBRARY_MEMORY_END=32,LIBRARY_DESCRIPTION=33,LIBRARY_RECORD=34,LIBRARY_STATUS=35,LIBRARY_ABANDON=36,LIBRARY_RECOVERY_ACK=37;
    /** Separate owner-control v3. It does not reinterpret unleased v1/v2 commands. */
    public static final int LEASE_TRANSACTION = IBinder.FIRST_CALL_TRANSACTION + 2, LEASE_PREPARE = 12;
    public static final int MAX_LEASE_REQUEST = 4096;
    /** Version4 incoming control only. Never reinterprets v1/v2/v3 or accepts payload bytes. */
    public static final int RECEIVE_TRANSACTION = IBinder.FIRST_CALL_TRANSACTION + 3, RECEIVE_PREPARE = 13;
    /** V5 reserves original Tor CONTROL only; its one-use returned control completes the same intent. */
    public static final int TOR_RECEIVE_TRANSACTION = IBinder.FIRST_CALL_TRANSACTION + 6;
    public static final int TOR_CAPTURE=1,TOR_COMPLETE=2,TOR_CANCEL=3;
    /** Version2 is a source-only reply protocol. V1 status framing remains unchanged. */
    public static final int SOURCE_TRANSACTION = IBinder.FIRST_CALL_TRANSACTION + 1;
    public static final int SOURCE_OPEN = 8, SOURCE_READ = 9, SOURCE_FINISH = 10, SOURCE_CANCEL = 11, SOURCE_VERIFY = 12;
    public static final int MAX_SOURCE_REQUEST = 60, MAX_SOURCE_CHUNK = OwnedContentStore.SOURCE_AUTH_CHUNK;
    public static final int SOURCE_REPLY_ENVELOPE = 204;
    // Actual reusable payload plus conservative per-call coexistence allowance. This does NOT
    // establish cumulative Java/Binder/JNI heap bounds or full D-4 operation admission.
    static final long SOURCE_POOL_RESERVATION = 2L*MAX_SOURCE_CHUNK + OwnedContentStore.SOURCE_HASH_BYTES + 4096;
    // Native TF_ACCEPT_FDS is transport willingness, not permission to accept any actual FD.
    // Synchronous framework AppOps bookkeeping is 0x2. Keep hasFileDescriptors independent.
    static boolean synchronousFlags(int flags) {
        final int semantic = flags & ~0x10;
        return semantic == 0 || semantic == 0x2;
    }
    public static boolean isStorageProcess(Context context) {
        // Public own-process identity only; no guessed name or descriptor constant.
        if (android.os.Build.VERSION.SDK_INT >= 28)
            return (context.getPackageName() + ":owned_content").equals(Application.getProcessName());
        final var manager = (android.app.ActivityManager) context.getSystemService(ACTIVITY_SERVICE);
        if (manager == null || manager.getRunningAppProcesses() == null) return false;
        for (final var process : manager.getRunningAppProcesses())
            if (process.pid == Process.myPid()) return (context.getPackageName() + ":owned_content").equals(process.processName);
        return false;
    }
    private static Coordinator owner;
    private Coordinator coordinator;
    private long binding;
    private IBinder endpoint;
    @Override public void onCreate() {
        super.onCreate();
        if (!isStorageProcess(this)) throw new IllegalStateException("Wrong storage process");
        try { OwnedContentFdGuard.requireAdmitted(); }
        catch (IOException failure) { throw new IllegalStateException("Owned storage admission failed", failure); }
        synchronized (OwnedContentService.class) {
            if (owner == null) owner = new Coordinator(getApplicationContext());
            coordinator = owner;
        }
        binding = coordinator.attach(); endpoint = coordinator.endpoint(binding);
    }
    @Override public IBinder onBind(Intent intent) { return endpoint; }
    @Override public void onDestroy() { coordinator.detach(binding); super.onDestroy(); }

    /** One owner/worker for this kernel process, independent of bound Service instance recreation. */
    private static final class Coordinator {
        // One owner RPC and one leased consumer RPC may coexist. Both use the same worker;
        // with its running command, two queue slots cover the other RPC plus client death.
        // The consumer permit protects sourceBuffer through reply serialization, independently
        // of owner receipt serialization. Binder's platform buffer is not an application queue.
        private final Semaphore admission = new Semaphore(1);
        private final Semaphore consumerAdmission = new Semaphore(1);
        private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(2), runnable -> new Thread(runnable, "owned-content"));
        private volatile Client client;
        private volatile long activeBinding;
        private long nextBinding;
        private final Context context;
        private OwnedContentStore store;
        private volatile AndroidOwnedContentFiles files;
        private volatile TransferLease lease;
        private volatile IncomingIntent incoming; // Retained even after uncertain bind/dispatch; no replacement.
        private boolean openFailed;
        private OwnedContentLedger.Allocation sourcePool;
        private byte[] sourceBuffer, sourceAuthenticationFrame, sourceHashes;
        private Source source;
        private final HashMap<Long, OwnedContentLedger.Allocation> allocations = new HashMap<>();
        private final HashMap<Long, OwnedContentStore.Writer> writers = new HashMap<>();

        Coordinator(Context context) { this.context = context; }
        private void ensureSourcePool() {
            if(sourcePool==null) {
                sourcePool=store.reserve(store.operation(),OwnedContentLedger.Kind.TRANSFER_COPY,SOURCE_POOL_RESERVATION);
                sourceBuffer=new byte[MAX_SOURCE_CHUNK];sourceAuthenticationFrame=new byte[MAX_SOURCE_CHUNK];
                sourceHashes=new byte[OwnedContentStore.SOURCE_HASH_BYTES];
            }
            if(sourceBuffer==null || sourceAuthenticationFrame==null || sourceHashes==null)
                throw new IllegalStateException("Original source pool allocation incomplete");
        }
        synchronized long attach() {
            if (nextBinding == Long.MAX_VALUE) throw new IllegalStateException("Binding identities exhausted");
            final var old = client; if (old != null) old.binderDied();
            activeBinding = ++nextBinding; return activeBinding;
        }
        synchronized void detach(long binding) {
            if (activeBinding != binding) return;
            activeBinding = 0;
            final var old = client; if (old != null && old.binding == binding) old.binderDied();
            // No executor shutdown, mutex release, empty-state inference or replacement owner.
            // The next Service instance reuses this exact worker; a delayed close queues ahead of it.
        }
        private Binder endpoint(long binding) { return new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if(code==OwnedServiceIdentity.TRANSACTION)return transferParentIdentity(binding,data,reply,flags);
                if(code==LIVE_REVOKE_TRANSACTION)return revokeLive(binding,data,flags);
                if(code==LIBRARY_CANCEL_TRANSACTION)return cancelLibrary(binding,data,reply,flags);
                if(code==LIBRARY_TRANSACTION || code==LIVE_ROUTE_TRANSACTION)return libraryTransaction(binding,data,reply,flags,code==LIVE_ROUTE_TRANSACTION);
                if (code == SOURCE_TRANSACTION) return sourceTransaction(binding, data, reply, flags);
                if (code == LEASE_TRANSACTION) return leaseTransaction(binding, data, reply, flags,3);
                if (code == RECEIVE_TRANSACTION) return leaseTransaction(binding, data, reply, flags,4);
                if (code == TOR_RECEIVE_TRANSACTION) return leaseTransaction(binding,data,reply,flags,5);
                if (code != TRANSACTION || reply == null || !synchronousFlags(flags) || Binder.getCallingUid() != Process.myUid()
                        || binding != activeBinding || data.dataSize() > MAX_BODY + 128 || data.hasFileDescriptors()
                        || !admission.tryAcquire()) return false;
                try {
                    if (data.dataAvail() < 52 || data.readInt() != MAGIC || data.readInt() != 1) return false;
                    final var token = data.readStrongBinder();
                    final long high = data.readLong(), low = data.readLong(), request = data.readLong();
                    final int position = data.dataPosition(), length = data.readInt();
                    if (token == null || length < 4 || length > MAX_BODY || data.dataAvail() != ((length + 3) & ~3)) return false;
                    final var body = new byte[length]; data.setDataPosition(position); data.readByteArray(body);
                    if (data.dataAvail() != 0) return false;
                    final var task = new FutureTask<long[]>(() -> {
                        try { return execute(binding, token, high, low, request, body); }
                        catch (Error failure) {
                            // A partially completed but unacknowledged decision cannot be retried as a new one.
                            final var c = client; if (c != null) c.dead = true;
                            markOwnerLost(); throw failure;
                        }
                        finally { final var c = client; if (c != null && c.dead) retire(c); }
                    });
                    worker.execute(task);
                    final var result = await(task);
                    reply.writeLongArray(result); return true;
                } catch (ExecutionException | RuntimeException failure) { return false; }
                finally { admission.release(); }
            }
        }; }
        /** Identity only. This callback must not reenter the owner executor waiting on IDENTIFY. */
        private boolean transferParentIdentity(long binding,Parcel data,Parcel reply,int flags) {
            final var c=client;
            final var originalFiles=files;
            if(c==null || originalFiles==null) return false;
            final java.util.function.BooleanSupplier current=()->client==c && !c.dead && c.binding==binding
                    && binding==activeBinding && c.token.isBinderAlive();
            if(!current.getAsBoolean())return false;
            try {
                final var challenge=OwnedServiceIdentity.request(data,reply,flags);
                final var witness=data.readStrongBinder();
                if(witness==null || data.dataAvail()!=0 || !originalFiles.claimTransferParent(challenge,witness,
                        Binder.getCallingPid(),c.epoch,current))return false;
                final var own=OwnedServiceIdentity.self(context,OwnedServiceIdentity.Role.STORAGE,challenge.job().boot,c.epoch);
                if(!current.getAsBoolean())return false;
                OwnedServiceIdentity.reply(reply,challenge,own);
                return true;
            } catch(IOException | RuntimeException | LinkageError rejected) { return false; }
        }
        private static <T> T await(FutureTask<T> task) throws ExecutionException {
            boolean interrupted = false;
            try {
                for (;;) {
                    try { return task.get(); }
                    catch (InterruptedException pending) { interrupted = true; }
                }
            } finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
        private final class Client implements IBinder.DeathRecipient {
            final IBinder token; final long binding; final UUID epoch = UUID.randomUUID();
            volatile boolean dead;
            volatile long cancelledRequest,dispatchedRequest;
            volatile int dispatchedCommand;
            volatile long last;
            byte[] lastBody,lastLibraryReply;
            long[] lastReply;
            int lastVersion = 1;
            SourceReply lastSourceReply;
            volatile OwnedContentJournal.UiHolder uiHolder;
            Client(IBinder token, long binding) { this.token = token; this.binding = binding; }
            @Override public synchronized void binderDied() {
                if (dead) return;
                dead = true;
                final var original=incoming;if(original!=null)original.fence();
                final var phase=livePhase;if(phase!=null)phase.revoke(false,()->{});
                if(files!=null)files.requestRasterRetirement();
                try { worker.execute(() -> retire(this)); }
                catch (java.util.concurrent.RejectedExecutionException ignored) {
                    // Stopping/full queue never releases charges. The admitted call's finally also observes dead.
                }
            }
        }
        private long[] execute(long binding, IBinder token, long high, long low, long request, byte[] body) throws Exception {
            if (binding != activeBinding) throw new IOException("Stale service binding");
            try { OwnedContentFdGuard.requireAdmitted(); }
            catch (IOException failure) {
                final var old = client;
                if (old != null) old.dead = true;
                markOwnerLost();
                throw failure;
            }
            final var in = new DataInputStream(new ByteArrayInputStream(body)); final int command = in.readInt();
            if (command == OPEN) {
                if (body.length != 4 || high != 0 || low != 0 || request != 0) throw new IOException("Invalid open");
                if (client != null && client.dead) retire(client);
                if (client != null) {
                    if (client.dead || client.token != token) throw new IOException("Client busy");
                    return status(client, 0, 0);
                }
                if (openFailed) throw new IOException("Prior opening uncertain");
                if (store == null) {
                    openFailed = true; files = AndroidOwnedContentFiles.confined(context);
                    store = new OwnedContentStore(files); libraryRecoveryNotice|=store.recoveredDecision(); openFailed = false;
                }
                final var next = new Client(token, binding); token.linkToDeath(next, 0);
                client = next;
                if (binding != activeBinding) { next.dead = true; throw new IOException("Binding retired during open"); }
                return status(next, 0, 0);
            }
            final var c = client;
            if (c == null || c.dead || c.binding != binding || c.token != token || high != c.epoch.getMostSignificantBits()
                    || low != c.epoch.getLeastSignificantBits() || request <= 0) throw new IOException("Stale client epoch");
            if (request == c.last) {
                if (c.lastVersion != 1 || !Arrays.equals(body, c.lastBody)) throw new IOException("Different repeated request");
                return c.lastReply.clone();
            }
            if (c.last == Long.MAX_VALUE || request != c.last + 1) throw new IOException("Stale or out-of-order request");
            long id = 0, error = 0;
            try {
                switch (command) {
                    case BEGIN: {
                        if (in.available() != 8) throw new IOException("Invalid reservation");
                        final long capacity = in.readLong();
                        final var allocation = store.reserve(store.operation(), OwnedContentLedger.Kind.RECEIVED_BYTES, capacity);
                        allocations.put(allocation.id, allocation); id = allocation.id;
                        writers.put(id, store.writer(allocation)); break;
                    }
                    case WRITE: {
                        if (in.available() < 9) throw new IOException("Invalid chunk");
                        id = in.readLong(); final var writer = writers.get(id);
                        if (writer == null) throw new IOException("Unknown writer");
                        writer.write(body, 12, body.length - 12); break;
                    }
                    case FINISH: {
                        if (in.available() != 8) throw new IOException("Invalid finish");
                        id = in.readLong(); final var writer = writers.get(id);
                        if (writer == null) throw new IOException("Unknown writer");
                        writer.close(); writers.remove(id); break;
                    }
                    case DELETE: {
                        if (in.available() != 8) throw new IOException("Invalid delete");
                        id = in.readLong(); final var allocation = allocations.get(id);
                        if (allocation == null || writers.containsKey(id)
                                || source != null && !source.retired && source.allocation == allocation)
                            throw new IOException("Unknown or live allocation");
                        store.discard(allocation); store.cleanup(allocation); allocations.remove(id); break;
                    }
                    case STATUS:
                        if (in.available() != 0) throw new IOException("Invalid status"); break;
                    case SWEEP_HIDDEN:
                        if (in.available() != 0) throw new IOException("Invalid sweep"); cleanupHidden(); break;
                    case CLEAN_CLOSE:
                        if (in.available() != 0 || !writers.isEmpty()) throw new IOException("Invalid close");
                        store.cleanClose(); break;
                    default: throw new IOException("Unknown command");
                }
            } catch (ArchiveAdmissionException refused) {
                // WRITE checks available space again at the start of each physical batch.
                error = admissionCode(refused);
            } catch (IOException | IllegalStateException | IllegalArgumentException failure) {
                error = 1; // A failed decision is cached too. No caller-triggered replay of uncertain I/O.
            }
            c.last = request; c.lastBody = body.clone(); c.lastVersion = 1; c.lastSourceReply = null;
            c.lastReply = status(c, error, id);
            if (command == CLEAN_CLOSE && error == 0) {
                c.token.unlinkToDeath(c, 0); client = null; store = null; allocations.clear();
            }
            return c.lastReply.clone();
        }
        /** Cancellation fences a known original request only. No file IO, publication,
         * new operation, quota release or replacement permission runs on this Binder thread. */
        private boolean cancelLibrary(long binding,Parcel data,Parcel reply,int flags) {
            if(reply==null || !synchronousFlags(flags) || Binder.getCallingUid()!=Process.myUid()
                    || binding!=activeBinding || data.dataSize()>128 || data.hasFileDescriptors())return false;
            try {
                if(data.readInt()!=MAGIC || data.readInt()!=6)return false;
                final var token=data.readStrongBinder();final long high=data.readLong(),low=data.readLong(),request=data.readLong();
                if(data.dataAvail()!=0 || request<1)return false;final var c=client;
                if(c==null || c.dead || c.token!=token || c.binding!=binding || c.uiHolder==null
                        || c.uiHolder.process.pid!=Binder.getCallingPid()
                        || high!=c.epoch.getMostSignificantBits() || low!=c.epoch.getLeastSignificantBits())return false;
                if(request!=c.dispatchedRequest || request<=c.last || c.dispatchedCommand==LIBRARY_KEEP
                        || c.dispatchedCommand==LIBRARY_DELETE || c.dispatchedCommand==LIBRARY_MEMORY_END)return false;
                synchronized(c){c.cancelledRequest=Math.max(c.cancelledRequest,request);}
                if(files!=null)files.requestRasterRetirement();reply.writeInt(1);return true;
            }catch(RuntimeException malformed){return false;}
        }
        private boolean libraryTransaction(long binding,Parcel data,Parcel reply,int flags,boolean routeFrame) {
            if(reply==null || !synchronousFlags(flags) || Binder.getCallingUid()!=Process.myUid()
                    || binding!=activeBinding || data.hasFileDescriptors() || data.dataSize()>MAX_LEASE_REQUEST+256 || !admission.tryAcquire())return false;
            try {
                if(data.dataAvail()<52 || data.readInt()!=MAGIC || data.readInt()!=7)return false;
                final var token=data.readStrongBinder();final long high=data.readLong(),low=data.readLong(),request=data.readLong();
                final IBinder liveRoute=routeFrame?data.readStrongBinder():null;
                final int position=data.dataPosition(),length=data.readInt();
                if(token==null || length<4 || length>MAX_LEASE_REQUEST || data.dataAvail()!=((length+3)&~3))return false;
                final var body=new byte[length];data.setDataPosition(position);data.readByteArray(body);
                if(data.dataAvail()!=0)return false;
                final int callerPid=Binder.getCallingPid();
                final var current=client;
                if(current==null || current.dead || current.token!=token || current.binding!=binding
                        || high!=current.epoch.getMostSignificantBits() || low!=current.epoch.getLeastSignificantBits())return false;
                current.dispatchedCommand=new DataInputStream(new ByteArrayInputStream(body)).readInt();
                current.dispatchedRequest=request;
                final var task=new FutureTask<byte[]>(()-> {
                    try{return executeLibrary(binding,token,high,low,request,body,callerPid,liveRoute);}
                    catch(Error failed){final var c=client;if(c!=null)c.dead=true;markOwnerLost();throw failed;}
                    finally{final var c=client;if(c!=null && c.dead)retire(c);}
                });
                worker.execute(task);final var result=await(task);
                final var c=client;if(c==null || c.dead || binding!=activeBinding || result.length>MAX_BODY)return false;
                reply.writeInt(MAGIC);reply.writeInt(7);reply.writeByteArray(result);return true;
            }catch(ExecutionException|IOException|RuntimeException failed){return false;}
            finally{admission.release();}
        }
        private boolean libraryRecoveryNotice;
        private OwnedLibrary library;
        private OwnedContentLedger.Allocation libraryPool;
        private int[] libraryRow;
        private final HashMap<Long,OwnedContentStore.UiMemory> uiMemory=new HashMap<>();
        private boolean mainLibraryCaller(int pid) {
            final var manager=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            if(manager==null || manager.getRunningAppProcesses()==null)return false;
            for(final var process:manager.getRunningAppProcesses())
                if(process.pid==pid && process.uid==Process.myUid() && context.getPackageName().equals(process.processName))return true;
            return false;
        }
        private static void text(java.io.DataOutputStream out,String text) throws IOException {
            final var bytes=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);
        }
        private OwnedContentLedger.Allocation libraryAllocation(long id) throws IOException {
            final var owned=allocations.get(id);
            if(owned!=null)return owned;
            final var a=store.find(id);final var use=store.usage(a);
            if(!use.kept || !use.published || use.tombstone)throw new IOException("No published item");
            allocations.put(id,a);return a;
        }
        private static void end(java.io.DataInputStream in) throws IOException {
            if(in.available()!=0)throw new IOException("Trailing library command");
        }
        private OwnedLibrary.Decision libraryDecision(java.io.DataInputStream in) throws IOException {
            final var id=new UUID(in.readLong(),in.readLong());final long revision=in.readLong(),allocation=in.readLong(),length=in.readLong();
            final var digest=new byte[32];in.readFully(digest);
            return library.current(id,revision,allocation,length,digest);
        }
        private void item(java.io.DataOutputStream out,OwnedLibrary.Item item) throws IOException {
            out.writeLong(item.id());out.writeInt(item.kind().ordinal());out.writeLong(item.length());out.write(item.digest());
        }
        private byte[] executeLibrary(long binding,IBinder token,long high,long low,long request,byte[] body,int callerPid,IBinder liveRoute) throws Exception {
            OwnedContentFdGuard.requireAdmitted();final var c=client;
            if(c==null || c.dead || c.token!=token || binding!=activeBinding || c.binding!=binding
                    || high!=c.epoch.getMostSignificantBits() || low!=c.epoch.getLeastSignificantBits() || request<1)
                throw new IOException("Stale library owner");
            if(request==c.last) {
                if(c.lastVersion!=7 || !Arrays.equals(body,c.lastBody))throw new IOException("Different library replay");
                return c.lastLibraryReply.clone();
            }
            if(c.last==Long.MAX_VALUE || request!=c.last+1)throw new IOException("Library request order");
            final var bytes=new java.io.ByteArrayOutputStream();final var out=new java.io.DataOutputStream(bytes);
            final var in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(body));
            final int command=in.readInt();long error=0;
            try {
                if((lease!=null || incoming!=null) && command!=LIVE_BIND && command!=LIVE_CONTROL)
                    throw new IOException("Transfer owns the content endpoint");
                if(command!=LIVE_BIND && liveRoute!=null)throw new IOException("Unexpected route capability");
                if(request<=c.cancelledRequest)throw new IOException("Library request cancelled before admission");
                files.setRasterOwner(()->!c.dead && request>c.cancelledRequest && binding==activeBinding,c.token);
                if(command!=LIBRARY_MEMORY_BEGIN && (c.uiHolder==null || c.uiHolder.process.pid!=callerPid || uiMemory.isEmpty()))
                    throw new IOException("No current UI-memory owner");
                if(library==null)library=new OwnedLibrary(store);
                if(libraryPool==null)libraryPool=store.reserve(store.operation(),OwnedContentLedger.Kind.METADATA,512L*1024);
                switch(command) {
                    case LIVE_RESERVE -> liveReserve(c,callerPid,in,out);
                    case LIVE_BIND -> {end(in);liveBind(c,liveRoute);}
                    case LIVE_CONTROL -> liveControl(c,binding,request,in,out);
                    case LIBRARY_MEMORY_BEGIN -> {
                        final var boot=new UUID(in.readLong(),in.readLong());final long ticks=in.readLong(),policy=in.readLong(),capacity=in.readLong();end(in);
                        if(!mainLibraryCaller(callerPid) || !OwnedContentJournal.uiPolicy(policy) || ticks<1)
                            throw new IOException("UI main-role admission refused");
                        final var holder=new OwnedContentJournal.UiHolder(new OwnedContentJournal.ProcessIdentity(boot,callerPid,ticks),policy);
                        if(c.uiHolder!=null && (!c.uiHolder.process.boot.equals(boot) || c.uiHolder.process.pid!=callerPid
                                || c.uiHolder.process.startTicks!=ticks))throw new IOException("UI incarnation changed");
                        if(c.uiHolder==null && policy!=OwnedContentJournal.UI_SERVICE)throw new IOException("Initial UI owner required");
                        final var memory=store.reserveUiMemory(holder,capacity);uiMemory.put(memory.id(),memory);
                        if(c.uiHolder==null)c.uiHolder=holder;
                        out.writeLong(memory.id());out.writeLong(memory.maximum());
                    }
                    case LIBRARY_MEMORY_END -> {
                        final long id=in.readLong();end(in);final var memory=uiMemory.get(id);
                        if(memory==null)throw new IOException("Unknown UI memory owner");
                        memory.closeAfterResourcesRetired();uiMemory.remove(id);
                    }
                    case LIBRARY_STATUS -> {end(in);out.writeByte(libraryRecoveryNotice?1:0);}
                    case LIBRARY_RECOVERY_ACK -> {end(in);libraryRecoveryNotice=false;}
                    case LIBRARY_DESCRIPTION -> {
                        final var d=libraryDecision(in);end(in);final var description=library.description(d);
                        text(out,description.source());text(out,description.author());text(out,description.date());out.writeInt(description.records().size());
                    }
                    case LIBRARY_RECORD -> {
                        final var d=libraryDecision(in);final int ordinal=in.readInt();end(in);final var description=library.description(d);
                        if(ordinal<0 || ordinal>=description.records().size())throw new IOException("Record ordinal");
                        final var record=description.records().get(ordinal);out.writeInt(ordinal);out.writeInt(record.isText()?0:1);
                        if(record.isText())text(out,record.text());else{out.writeInt(record.width());out.writeInt(record.height());}
                    }
                    case LIBRARY_BEGIN -> {
                        final int kind=in.readInt();final long capacity=in.readLong();end(in);
                        if(kind!=OwnedContentLedger.Kind.RAW_PAGE.ordinal() && kind!=OwnedContentLedger.Kind.SELECTED_POST.ordinal()
                                && kind!=OwnedContentLedger.Kind.SOURCE_RASTER.ordinal() && kind!=OwnedContentLedger.Kind.GENERIC_FILE.ordinal())throw new IOException("Unsupported content kind");
                        if(kind==OwnedContentLedger.Kind.SOURCE_RASTER.ordinal() && (capacity<1 || capacity>4L*1024*1024))
                            throw new IOException("Source raster capacity");
                        // The caller can request less space, never select the storage profile.
                        final boolean raw=kind==OwnedContentLedger.Kind.RAW_PAGE.ordinal() && ArchiveLimitSettings.available();
                        final var limits=raw ? ArchiveLimitSettings.snapshot(context) : null;
                        // A lower policy can veto the original request before disk or quota checks.
                        // Never shrink the reviewed reservation and continue the same operation.
                        if(raw && capacity>limits.inputBytes && capacity<=limits.supportedBytes)
                            throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.CHANGED);
                        final var action=raw ? store.operation(limits) : store.operation();
                        final var a=store.reserve(action,OwnedContentLedger.Kind.values()[kind],capacity);
                        allocations.put(a.id,a);
                        try { writers.put(a.id,store.writer(a)); }
                        catch(ArchiveAdmissionException refused) {
                            // Space was rechecked before a writer scope or file was created.
                            try { store.discard(a);store.cleanup(a);allocations.remove(a.id); }
                            catch(IOException|RuntimeException uncertain) {
                                error=OwnedLibraryClient.CLEANUP_UNCERTAIN;
                                break;
                            }
                            throw refused;
                        }
                        out.writeLong(a.id);
                    }
                    case LIBRARY_INFO -> {final var a=libraryAllocation(in.readLong());end(in);item(out,library.item(a));}
                    case LIBRARY_LIST -> {
                        end(in);final var items=library.list();out.writeInt(items.length);for(final var item:items)item(out,item);
                    }
                    case LIBRARY_DERIVE -> {
                        final var a=libraryAllocation(in.readLong());final int mime=in.readInt(),width=in.readInt(),height=in.readInt();end(in);
                        if(store.storedIdentity(a,store.operation()).kind!=OwnedContentLedger.Kind.SOURCE_RASTER || (mime!=1 && mime!=2))
                            throw new IOException("Not a source raster");
                        final var work=OwnedRasterDerivation.forSource(store,a,mime==1?"image/png":"image/jpeg",width,height);
                        try {
                            final var result=work.run();
                            if(c.dead || request<=c.cancelledRequest || binding!=activeBinding){work.cancel();cleanupHidden();throw new IOException("Raster action cancelled");}
                            allocations.put(result.derivative.id,result.derivative);item(out,library.item(result.derivative));
                        }catch(IOException|RuntimeException failed){
                            try{work.retireFailedWorker();cleanupHidden();}catch(IOException|RuntimeException retained){failed.addSuppressed(retained);}
                            throw failed;
                        }
                    }
                    case RAW_CATEGORY -> {
                        var a=libraryAllocation(in.readLong());long length=in.readLong();byte[] digest=new byte[32];
                        in.readFully(digest);end(in);
                        out.writeInt(library.category(a,length,digest,()->c.dead || request<=c.cancelledRequest || binding!=activeBinding));
                    }
                    case RAW_OPEN -> {
                        var d=libraryDecision(in);end(in);
                        out.writeInt(library.openRaw(d,()->c.dead || request<=c.cancelledRequest || binding!=activeBinding));
                    }
                    case RAW_SELECT_REVIEW -> {
                        final var a=libraryAllocation(in.readLong());final long revision=in.readLong();end(in);
                        final var opened=library.reviewAndOpenSelection(a,revision,()->c.dead || request<=c.cancelledRequest || binding!=activeBinding);
                        final var d=opened.decision();
                        out.writeLong(d.id.getMostSignificantBits());out.writeLong(d.id.getLeastSignificantBits());out.writeLong(d.revision);
                        item(out,library.item(a));out.writeInt(opened.indexLength());
                    }
                    case RAW_SELECT_OPEN -> {
                        var d=libraryDecision(in);end(in);
                        out.writeInt(library.openSelection(d,()->c.dead || request<=c.cancelledRequest || binding!=activeBinding));
                    }
                    case RAW_SELECT_READY -> {var d=libraryDecision(in);end(in);library.releaseSelectionIndex(d);}
                    case RAW_INDEX,RAW_FRAME -> {
                        var d=libraryDecision(in);int number=in.readInt();end(in);
                        var frame=library.frame(d,command==RAW_INDEX,number);
                        try{out.writeInt(number);out.write(frame);}finally{Arrays.fill(frame,(byte)0);}
                    }
                    case RAW_DRAIN -> {var d=libraryDecision(in);end(in);library.drainRaw(d);}
                    case RAW_CLOSE -> {libraryDecision(in);end(in);library.closeRaw();}
                    case LIBRARY_REVIEW -> {
                        final var a=libraryAllocation(in.readLong());final long revision=in.readLong();end(in);
                        final var d=library.review(a,revision,()->c.dead || request<=c.cancelledRequest || binding!=activeBinding);
                        out.writeLong(d.id.getMostSignificantBits());out.writeLong(d.id.getLeastSignificantBits());out.writeLong(d.revision);
                        item(out,library.item(a));
                    }
                    case LIBRARY_KEEP -> {
                        final var d=libraryDecision(in);end(in);out.writeLong(library.keep(d));
                    }
                    case LIBRARY_INVALIDATE -> {
                        final var id=new UUID(in.readLong(),in.readLong());end(in);library.invalidate(id);
                    }
                    case LIBRARY_DELETE -> {
                        final var a=libraryAllocation(in.readLong());final long length=in.readLong();final var digest=new byte[32];in.readFully(digest);end(in);
                        final var current=library.item(a);
                        if(length!=current.length() || !java.security.MessageDigest.isEqual(digest,current.digest()))throw new IOException("Delete identity changed");
                        library.delete(a);
                        if(source!=null && !source.retired && source.allocation==a) {
                            store.cancel(source.action);source.reader.close();source.retired=true;
                            cleanupHidden();
                        }
                        boolean exists=false;for(final var live:store.allocations())if(live==a)exists=true;
                        if(!exists)allocations.remove(a.id);
                    }
                    case LIBRARY_ABANDON -> {
                        final long id=in.readLong();end(in);if(id<1)throw new IOException("Invalid pending identity");final var a=allocations.get(id);
                        if(a==null) {
                            // Failed/cancelled work may already have durably removed this stage.
                            // Acknowledging its proven absence grants no Keep/read or new authority.
                            for(final var live:store.allocations())if(live.id==id)throw new IOException("No owned pending item");
                            break;
                        }
                        if(store.usage(a).kept)throw new IOException("No owned pending item");
                        if(source!=null && !source.retired && source.allocation==a) {
                            store.cancel(source.action);source.reader.close();source.retired=true;
                        }
                        final var writer=writers.get(id);
                        if(writer!=null){writer.close();writers.remove(id);}
                        library.delete(a);
                        boolean exists=false;for(final var live:store.allocations())if(live==a)exists=true;
                        if(!exists)allocations.remove(id);
                    }
                    case LIBRARY_PIXELS_OPEN -> {
                        final var d=libraryDecision(in);final int ordinal=in.readInt();end(in);library.openPixels(d,ordinal);
                        out.writeInt(library.width());out.writeInt(library.height());libraryRow=new int[library.width()];
                    }
                    case LIBRARY_PIXELS_ROW -> {
                        libraryDecision(in);final int y=in.readInt();end(in);
                        if(libraryRow==null)throw new IOException("No image row arena");library.row(y,libraryRow);
                        out.writeInt(y);out.writeInt(libraryRow.length);for(final int pixel:libraryRow)out.writeInt(pixel);
                    }
                    case LIBRARY_PIXELS_CLOSE -> {
                        libraryDecision(in);end(in);library.closePixels();if(libraryRow!=null)Arrays.fill(libraryRow,0);libraryRow=null;
                    }
                    default -> throw new IOException("Unknown library command");
                }
                if(c.dead || request<=c.cancelledRequest || client!=c || binding!=activeBinding) {
                    library.invalidate();throw new IOException("Library owner retired during work");
                }
            }catch(OwnedLibrary.FormatRefused format){
                error=format.getCause() instanceof crypto.crab.app.purl.ui.web.ArchiveDocument.Limit
                        ? OwnedLibraryClient.ARCHIVE_LIMIT : OwnedLibraryClient.FORMAT_REFUSED;
            }
            catch(OwnedContentLedger.Refused refused){error=2+refused.reason.ordinal();}
            catch(ArchiveAdmissionException refused){error=admissionCode(refused);}
            catch(OwnedContentStore.Failed failed){
                error=failed.getCause() instanceof ArchiveAdmissionException refused ? admissionCode(refused) : 1;
            }
            catch(IOException|IllegalArgumentException|IllegalStateException failed){error=1;}
            final var encoded=new java.io.ByteArrayOutputStream();final var reply=new java.io.DataOutputStream(encoded);
            c.last=request;c.lastVersion=7;c.lastBody=body.clone();c.lastReply=null;c.lastSourceReply=null;
            for(final long value:status(c,error,0))reply.writeLong(value);
            final var payload=error==0?bytes.toByteArray():new byte[0];reply.writeInt(payload.length);reply.write(payload);
            c.lastLibraryReply=encoded.toByteArray();return c.lastLibraryReply.clone();
        }
        private static long admissionCode(ArchiveAdmissionException refused) {
            return switch(refused.reason){
                case SETTING -> OwnedLibraryClient.ARCHIVE_SETTING;
                case CHANGED -> OwnedLibraryClient.LIMIT_CHANGED;
                case SPACE -> OwnedLibraryClient.SPACE_LIMIT;
                default -> 1L;
            };
        }
        private crypto.crab.app.purl.utils.SharingServerConfig liveServers;
        private boolean liveTor,liveBound,liveFileOnly;
        private long liveMaximum;
        private ArchiveLimits liveLimits;
        private ArchiveLimits.Transfer liveTransfer;
        private int liveControlCalls;
        private volatile Client liveOwner;
        private volatile crypto.crab.app.purl.live.OwnedTransferService.Job liveJob;
        private volatile OwnedLiveTransportPhase livePhase;
        private String liveName;
        private OwnedContentLedger.Allocation liveReceived;
        private boolean revokeLive(long binding,Parcel data,int flags) {
            if((flags&~0x10)!=IBinder.FLAG_ONEWAY || Binder.getCallingUid()!=Process.myUid()
                    || binding!=activeBinding || data.hasFileDescriptors() || data.dataSize()>256)return false;
            try {
                if(data.readInt()!=MAGIC || data.readInt()!=2)return false;
                final var token=data.readStrongBinder();final long high=data.readLong(),low=data.readLong();
                final var job=new UUID(data.readLong(),data.readLong());
                final long worker=data.readLong(),operation=data.readLong(),generation=data.readLong();
                final int reason=data.readInt();if(data.dataAvail()!=0 || reason<0 || reason>1)return false;
                final var c=client;final var original=liveJob;
                if(c==null || c!=liveOwner || c.dead || c.binding!=binding || c.token!=token || original==null
                        || high!=c.epoch.getMostSignificantBits() || low!=c.epoch.getLeastSignificantBits()
                        || !original.job.equals(job) || original.worker!=worker || original.operation!=operation || original.generation!=generation)return false;
                final var phase=livePhase;final var receiving=incoming;final var sending=lease;
                if(phase==null)return false;
                phase.revoke(reason==1,()->{
                    if(receiving!=null){receiving.fence();if(receiving.binding!=null)receiving.binding.revokeLive();}
                    if(sending!=null && sending.binding!=null)sending.binding.revokeLive();
                });
                return true;
            }catch(RuntimeException|LinkageError rejected){return false;}
        }
        private void liveReserve(Client c,int callerPid,DataInputStream in,java.io.DataOutputStream out) throws Exception {
            if(lease!=null || incoming!=null || liveOwner!=null || !mainLibraryCaller(callerPid))throw new IOException("Live owner busy");
            final int mode=in.readUnsignedByte();if(mode>3)throw new IOException("Invalid live direction");
            final boolean receive=mode==1 || mode==3;
            final boolean fileOnly=mode==3,tor=in.readBoolean();
            final long maximum=in.readLong();
            final int limitMiB=ArchiveLimits.fileLimitMiB(maximum);
            final boolean preview=receive && !fileOnly && ArchiveLimitSettings.available();
            final var limits=preview ? ArchiveLimitSettings.snapshot(context) : store.admissionLimits();
            final var frozen=limits.transfer(limitMiB,receive && fileOnly);
            // A reviewed capacity is a drift check only. Never use IPC to grant capacity.
            if(preview && in.readLong()!=frozen.receiveBytes)throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.CHANGED);
            final var servers=crypto.crab.app.purl.utils.SharingServerConfig.custom(in.readUTF(),in.readUTF(),in.readUTF()).requireRoute(tor);
            final OwnedLibrary.Decision exact=mode==0?libraryDecision(in):null;
            OwnedContentLedger.Allocation generic=null;String offered=null;
            if(mode==2) {
                generic=libraryAllocation(in.readLong());final long length=in.readLong();final var hash=new byte[32];in.readFully(hash);offered=in.readUTF();
                final var identity=store.storedIdentity(generic,store.operation());
                if((identity.kind!=OwnedContentLedger.Kind.GENERIC_FILE && identity.kind!=OwnedContentLedger.Kind.INBOUND_QUARANTINE) || identity.length!=length || !java.security.MessageDigest.isEqual(identity.digest(),hash)
                        || !offered.equals(crypto.crab.app.purl.live.LiveFilePolicy.offeredName(offered)))throw new IOException("Generic source confirmation changed");
            }
            end(in);
            final var action=store.operation();
            if(exact!=null)exact.receipt.checkCurrent();
            final var allocation=exact==null?generic:exact.allocation;
            final var identity=receive?null:store.storedIdentity(allocation,action);
            if(!receive)frozen.requireSendIdentity(identity,mode==0);

            // Claim the live owner after source validation and before any reservation can commit.
            liveFileOnly=receive && fileOnly;liveTor=tor;liveMaximum=frozen.fileBytes;liveLimits=limits;liveTransfer=frozen;
            liveOwner=c;liveServers=servers;liveBound=false;liveControlCalls=0;liveReceived=null;livePhase=new OwnedLiveTransportPhase();
            try {
                if(receive) {
                    final var reservation=store.reserveInbound(action);incoming=new IncomingIntent(action,reservation);
                    store.registerWorker(reservation.worker);final var registered=store.incomingControlWorker(reservation.worker);
                    incoming.binding=files.transfer(registered);
                    incoming.storage=OwnedInboundStorageEndpoint.create(store,action,reservation,incoming.binding,worker,frozen.receiveBytes);
                    if(liveTor)incoming.binding.reserveReceiveRoute();
                    liveJob=incoming.binding.liveJob();incoming.binding.liveIdentity(out);
                } else {
                    liveName=mode==2?offered:crypto.crab.app.purl.live.LiveFilePolicy.reviewedName(identity.kind==OwnedContentLedger.Kind.SELECTED_POST);
                    ensureSourcePool();
                    final var reservation=store.reserveTransfer(action,allocation);
                    lease=new TransferLease(c,allocation,action,identity,reservation);store.registerWorker(reservation.worker);
                    final var registered=store.handoffWorker(reservation.worker);
                    lease.registered=registered;lease.binding=files.transfer(registered);lease.pid=(int)registered.pid;
                    if(liveTor)lease.binding.reserveReceiveRoute();liveJob=lease.binding.liveJob();lease.binding.liveIdentity(out);
                }
            } catch(Exception | Error failure) {
                if(incoming==null && lease==null)clearLiveOwner();
                throw failure;
            }
        }
        private void liveBind(Client c,IBinder route) throws Exception {
            if(liveOwner!=c || liveBound || liveServers==null || liveTor!=(route!=null))throw new IOException("Original live route absent");
            liveBound=true;final var servers=liveServers;
            if(incoming!=null)incoming.binding.prepareReceiveStorage(servers.mailboxUrl(),servers.fileRelay().host(),Integer.toString(servers.fileRelay().port()),
                incoming.storage,incoming.storage.token,incoming.storage.ownerEpoch,store.incomingStorageIdentity(),liveTor?1:0,route,route==null?null:c.token);
            else if(lease!=null)lease.binding.prepare(lease.endpoint,lease.consumerToken,c.epoch.getMostSignificantBits(),c.epoch.getLeastSignificantBits(),Process.myPid(),
                servers.mailboxUrl(),servers.fileRelay().host(),Integer.toString(servers.fileRelay().port()),liveName,liveTor?1:0,route,route==null?null:c.token);
            else throw new IOException("Original live operation absent");
        }
        private void liveControl(Client c,long bindingId,long requestId,DataInputStream in,java.io.DataOutputStream out) throws Exception {
            final int command=in.readInt();final String code=in.readUTF();final long deadline=in.readLong();end(in);
            if(command<1 || command>5 || command!=1 && deadline!=0 || code.length()>255 || liveOwner!=c || !liveBound && command!=4 && command!=5)throw new IOException("Live command refused");
            if(command==1 && (liveTransfer==null || !crypto.crab.app.purl.live.OwnedLiveDeadline.start(
                    incoming!=null,deadline,android.os.SystemClock.elapsedRealtime(),liveTransfer.receiveMillis)))
                throw new IOException("Live deadline refused");
            if(++liveControlCalls>crypto.crab.app.purl.live.OwnedTransferService.MAX_LIVE_CONTROLS)throw new IOException("Live control admission exhausted");
            final var binding=incoming!=null?incoming.binding:lease!=null?lease.binding:null;
            if(binding==null)throw new IOException("Live binding lost");
            final OwnedTransferBinding.LiveFacts facts;
            try {
                facts=binding.live(command,code,deadline);
            } catch(IOException unavailable) {
                final var original=lease;
                if(command!=5 || original==null)throw unavailable;
                // Cancel can reach the original storage reaper even when native control cannot reply.
                livePhase.revoke(false,binding::revokeLive);
                original.requestRetirement();
                store.cleanupHidden();
                livePhase.retired();
                lease=null;
                clearLiveOwner();
                // Storage proved retirement, with no native outcome or code to report.
                writeLiveFacts(out,new OwnedTransferBinding.LiveFacts(false,true,0,false,0,0,"","",0,false),-1);
                return;
            }
            long received=0;
            if(facts.retired() || facts.canStop()) {
                final boolean success=facts.outcome()==1 && !facts.fenced();
                if(incoming!=null) {
                    final var original=incoming;final var token=original.reservation.worker;
                    final var receipt=success?original.storage.currentStorageReceipt():null;
                    if(success && !original.storage.successfullyDrained())throw new IOException("Incoming drain absent");
                    final var exact=store.originalWorker(token);
                    if(!success)original.storage.fence();
                    binding.awaitRetirement(exact,success);
                    final boolean uncancelled=livePhase.retired();
                    if(success && uncancelled) {
                        store.completeWorker(token);original.storage.retireAfterWorker();
                        try {
                            // Only actual original native/physical/process retirement precedes scratch cleanup.
                            final var control=store.find(original.reservation.control.id);store.discard(control);store.cleanup(control);
                            final var admitted=OwnedIncomingAdmission.admit(
                                    store,receipt,liveTransfer,liveLimits!=null?liveLimits:store.admissionLimits(),livePhase,
                                    ()->c.dead || requestId<=c.cancelledRequest || bindingId!=activeBinding,
                                    allocation->{liveReceived=allocation;allocations.put(allocation.id,allocation);});
                            received=admitted.receivedCode();
                        } finally {
                            incoming=null;
                            clearLiveOwner();
                        }
                    } else {
                        original.storage.abortOnOwner();original.storage.retireAfterWorker();
                        store.retireWorker(token);store.cleanupHidden();
                        incoming=null;
                        clearLiveOwner();
                    }
                } else {
                    final var original=lease;binding.awaitRetirement(original.registered,success);
                    final boolean uncancelled=livePhase.retired();
                    if(success && uncancelled){store.completeWorker(original.reservation.worker);
                        for(final var a:new OwnedContentLedger.Allocation[]{original.reservation.nativeCopy,original.reservation.javaScratch}){store.discard(a);store.cleanup(a);}}
                    else {original.requestRetirement();store.cleanupHidden();}
                    lease=null;
                    clearLiveOwner();
                }
                if(received==0)received=-1;
            }
            writeLiveFacts(out,facts,received);
        }
        private void clearLiveOwner() {
            liveOwner=null;liveJob=null;liveServers=null;liveName=null;liveTransfer=null;liveLimits=null;
        }
        private void writeLiveFacts(java.io.DataOutputStream out,OwnedTransferBinding.LiveFacts facts,long received) throws IOException {
            out.writeBoolean(facts.prepared());out.writeBoolean(facts.fenced() || livePhase.revoked());out.writeInt(facts.outcome());out.writeBoolean(facts.retired());
            out.writeLong(facts.progress());out.writeLong(facts.total());out.writeUTF(facts.code());out.writeUTF(facts.name());out.writeLong(facts.deadline());
            out.writeLong(received);
        }
        private boolean leaseTransaction(long binding, Parcel data, Parcel reply, int flags,int version) {
            if (reply == null || !synchronousFlags(flags) || Binder.getCallingUid() != Process.myUid()
                    || binding != activeBinding || data.dataSize() > MAX_LEASE_REQUEST + 128
                    || data.hasFileDescriptors() || !admission.tryAcquire()) return false;
            try {
                if (data.dataAvail() < 52 || data.readInt() != MAGIC || data.readInt() != version) return false;
                final var token = data.readStrongBinder();
                final int callerPid=Binder.getCallingPid();
                final long high=data.readLong(), low=data.readLong(), request=data.readLong();
                final int position=data.dataPosition(), length=data.readInt();
                if(token==null || length<4 || length>MAX_LEASE_REQUEST || data.dataAvail()!=((length+3)&~3)) return false;
                final var body=new byte[length]; data.setDataPosition(position); data.readByteArray(body);
                if(data.dataAvail()!=0) return false;
                final var task=new FutureTask<long[]>(()-> {
                    try { return version>=4?prepareIncoming(binding,token,high,low,request,body,version,callerPid):prepareLease(binding,token,high,low,request,body); }
                    catch(Error failed) {
                        final var c=client; if(c!=null) c.dead=true;
                        markOwnerLost(); throw failed;
                    } finally { final var c=client; if(c!=null && c.dead) retire(c); }
                });
                worker.execute(task);
                final var result=await(task);
                reply.writeInt(MAGIC); reply.writeInt(version); reply.writeInt(version>=4?RECEIVE_PREPARE:LEASE_PREPARE); reply.writeLongArray(result);
                if(version==5)reply.writeStrongBinder(result[0]==0 && incoming!=null?incoming.routeControl:null);
                return true;
            } catch(ExecutionException | RuntimeException failed) { return false; }
            finally { admission.release(); }
        }
        private long[] prepareLease(long binding,IBinder token,long high,long low,long request,byte[] body) throws Exception {
            OwnedContentFdGuard.requireAdmitted();
            final var c=client;
            if(c==null || c.dead || c.binding!=binding || binding!=activeBinding || c.token!=token
                    || high!=c.epoch.getMostSignificantBits() || low!=c.epoch.getLeastSignificantBits() || request<=0)
                throw new IOException("Stale lease owner");
            if(request==c.last) {
                if(c.lastVersion!=3 || !Arrays.equals(body,c.lastBody)) throw new IOException("Different lease replay");
                return c.lastReply.clone();
            }
            if(c.last==Long.MAX_VALUE || request!=c.last+1) throw new IOException("Lease sequence refused");
            long error=0,id=0;
            try {
                final var in=new DataInputStream(new ByteArrayInputStream(body));
                if(in.readInt()!=LEASE_PREPARE || in.available()<52 || lease!=null || incoming!=null || source!=null && !source.retired)
                    throw new IOException("Lease request refused");
                id=in.readLong(); final long length=in.readLong(); final var digest=new byte[32]; in.readFully(digest);
                final int route=in.readInt();
                final String mailbox=in.readUTF(), relay=in.readUTF(), port=in.readUTF(), name=in.readUTF();
                if(in.available()!=0 || route!=0 || name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>255)
                    throw new IOException("Lease policy refused");
                final var servers=crypto.crab.app.purl.utils.SharingServerConfig.custom(mailbox,relay,port).requireRoute(false);
                final var allocation=allocations.get(id);
                if(allocation==null || writers.containsKey(id)) throw new IOException("Missing sealed source");
                final var action=store.operation();
                final var identity=store.storedIdentity(allocation,action);
                if(identity.length!=length || !java.security.MessageDigest.isEqual(identity.digest(),digest))
                    throw new IOException("Lease bytes changed");
                // Refuse caller-classified bytes; only the actual future producer can supply these kinds.
                if(identity.kind!=OwnedContentLedger.Kind.SELECTED_POST && identity.kind!=OwnedContentLedger.Kind.RAW_PAGE)
                    throw new IOException("Source class unavailable");
                files.requireTransferWorkspace(crypto.crab.app.purl.live.LiveFilePolicy.WORKING_BYTES);
                ensureSourcePool(); // Permanent process-owned verification and reply producers precede bind.
                // The reviewed atomic reservation still revalidates workspace/source/capacity before worker authority.
                final var reservation=store.reserveTransfer(action,allocation);
                lease=new TransferLease(c,allocation,action,identity,reservation);
                store.registerWorker(reservation.worker); // Exact Binder calling-PID proof, durable before source authority.
                final var registered=store.handoffWorker(reservation.worker);
                lease.registered=registered; lease.binding=files.transfer(registered); lease.pid=(int)registered.pid;
                lease.binding.prepare(lease.endpoint,lease.consumerToken,high,low,Process.myPid(),
                        servers.mailboxUrl(),servers.fileRelay().host(),Integer.toString(servers.fileRelay().port()),name);
                // Dispatch receipt only. Native Client/NewSend preparation occurs in its private worker.
            } catch(IOException | RuntimeException | LinkageError failed) {
                error=1;
                if(lease!=null) {
                    try { store.cancel(lease.action); } catch(RuntimeException retained) { }
                    files.requestTransferRetirement();
                }
            }
            c.last=request; c.lastVersion=3; c.lastBody=body.clone(); c.lastSourceReply=null;
            c.lastReply=status(c,error,id); return c.lastReply.clone();
        }
        /** Original owner/control reservation before bind or native producers. No payload acceptance RPC. */
        private long[] prepareIncoming(long binding,IBinder token,long high,long low,long request,byte[] body,int version,int callerPid) throws Exception {
            OwnedContentFdGuard.requireAdmitted();
            final var c=client;
            if(c==null || c.dead || c.binding!=binding || binding!=activeBinding || c.token!=token
                    || high!=c.epoch.getMostSignificantBits() || low!=c.epoch.getLeastSignificantBits() || request<=0)
                throw new IOException("Stale incoming owner");
            if(request==c.last) {
                if(c.lastVersion!=version || !Arrays.equals(body,c.lastBody))throw new IOException("Different incoming replay");
                return c.lastReply.clone();
            }
            if(c.last==Long.MAX_VALUE || request!=c.last+1)throw new IOException("Incoming sequence refused");
            long error=0,id=0;
            try {
                final var in=new DataInputStream(new ByteArrayInputStream(body));
                if(in.readInt()!=RECEIVE_PREPARE || incoming!=null || lease!=null || source!=null && !source.retired)
                    throw new IOException("Incoming request refused");
                final int route=in.readInt();
                final String mailbox=in.readUTF(), relay=in.readUTF(), port=in.readUTF();
                if(in.available()!=0 || (version==4?route!=0:version!=5 || route!=1))throw new IOException("Incoming policy refused");
                final var servers=crypto.crab.app.purl.utils.SharingServerConfig.custom(mailbox,relay,port).requireRoute(route==1);
                final var action=store.operation();
                final var reservation=store.reserveInbound(action); // Durable full control before bind/native producer.
                incoming=new IncomingIntent(action,reservation);id=reservation.control.id;
                store.registerWorker(reservation.worker);
                final var registered=store.incomingControlWorker(reservation.worker);
                incoming.binding=files.transfer(registered);
                if(version==5) {
                    incoming.routeOwner=c;incoming.routeCaller=callerPid;incoming.routeServers=servers;
                    incoming.routeAdmission=new OwnedIncomingRouteAdmission(reservation.control.id,registered.id,registered.operation,registered.generation);
                    incoming.binding.reserveReceiveRoute(); // Original durable CONTROL precedes this fixed debit and main permit.
                    incoming.routeRetirementQueued=new java.util.concurrent.atomic.AtomicBoolean();
                    if(c.dead || !incoming.binding.routeMetadataCurrent(registered))throw new IOException("Original route precharge lost");
                }
                incoming.storage=OwnedInboundStorageEndpoint.create(store,action,reservation,incoming.binding,worker,store.admissionLimits().inputBytes);
                if(version==5) {
                    if(c.dead || !incoming.routeAdmission.live())throw new IOException("Original route owner lost");
                    incoming.routeControl=routeControl(incoming); // Issued only AFTER actual original fixed admission.
                } else incoming.binding.prepareReceiveStorage(servers.mailboxUrl(),servers.fileRelay().host(),Integer.toString(servers.fileRelay().port()),
                        incoming.storage,incoming.storage.token,incoming.storage.ownerEpoch,store.incomingStorageIdentity());
                // Dispatch only; no payload reservation, receipt, operation or received-local indication.
            } catch(IOException | RuntimeException | LinkageError failed) {
                error=1;
                if(incoming!=null) {
                    incoming.fence();
                    try {store.cancel(incoming.action);}catch(RuntimeException retained) { }
                    files.requestTransferRetirement();
                }
            }
            c.last=request;c.lastVersion=version;c.lastBody=body.clone();c.lastSourceReply=null;
            c.lastReply=status(c,error,id);return c.lastReply.clone();
        }
        /** The private original IncomingIntent control; no caller-selected target/job or repeated dispatch. */
        private Binder routeControl(IncomingIntent original) {
            return new Binder() {
                @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
                    if(code<TOR_CAPTURE || code>TOR_CANCEL || reply==null || !synchronousFlags(flags)
                            || Binder.getCallingUid()!=Process.myUid() || Binder.getCallingPid()!=original.routeCaller
                            || data.hasFileDescriptors() || data.dataSize()>256)return false;
                    final boolean entered=code!=TOR_CANCEL;
                    if(entered && !admission.tryAcquire())return false;
                    // Authenticated cancellation never waits for an entered CAPTURE/COMPLETE worker or RPC.
                    try {
                        if(data.readInt()!=MAGIC)return false;
                        final var owner=data.readStrongBinder();final long high=data.readLong(),low=data.readLong(),control=data.readLong();
                        final var route=code==TOR_COMPLETE?data.readStrongBinder():null;
                        if(data.dataAvail()!=0 || original.routeOwner==null || owner!=original.routeOwner.token
                                || high!=original.routeOwner.epoch.getMostSignificantBits() || low!=original.routeOwner.epoch.getLeastSignificantBits()
                                || control!=original.reservation.control.id || code==TOR_COMPLETE && route==null)throw new IOException("Original route control refused");
                        if(code==TOR_CANCEL) {
                            if(!original.routeAdmission.live())return false;
                            original.fence();queueRouteRetirement(original);reply.writeInt(MAGIC);reply.writeInt(1);return true;
                        }
                        final var task=new FutureTask<Boolean>(()->completeRouteControl(original,code,route));worker.execute(task);
                        if(!await(task) || original.routeOwner.dead || !original.routeAdmission.live())throw new IOException("Original route admission lost");
                        reply.writeInt(MAGIC);reply.writeInt(1);
                        if(code==TOR_CAPTURE)original.binding.writeIncomingIdentity(reply);
                        return true;
                    } catch(Exception | LinkageError refused) {original.fence();queueRouteRetirement(original);return false;}
                    finally {if(entered)admission.release();}
                }
            };
        }
        private boolean completeRouteControl(IncomingIntent original,int code,IBinder route) throws IOException {
            final var owner=original.routeOwner;
            if(original!=incoming || owner==null || owner!=client || owner.dead || owner.binding!=activeBinding
                    || original.routeAdmission==null || !original.routeAdmission.live())throw new IOException("Stale original route owner");
            final var registered=store.incomingControlWorker(original.reservation.worker);
            if(!original.binding.routeMetadataCurrent(registered))throw new IOException("Original route control changed");
            final boolean admitted=code==TOR_CAPTURE
                    ?original.routeAdmission.capture(original.reservation.control.id,registered.id,registered.operation,registered.generation)
                    :original.routeAdmission.complete(original.reservation.control.id,registered.id,registered.operation,registered.generation);
            if(!admitted || owner.dead)throw new IOException("Original route phase refused");
            if(code==TOR_COMPLETE) {
                final var servers=original.routeServers;
                original.binding.prepareReceiveStorage(servers.mailboxUrl(),servers.fileRelay().host(),Integer.toString(servers.fileRelay().port()),
                        original.storage,original.storage.token,original.storage.ownerEpoch,store.incomingStorageIdentity(),1,route,owner.token);
            }
            return original.routeAdmission.live() && !owner.dead;
        }
        private void queueRouteRetirement(IncomingIntent original) {
            if(!original.routeRetirementQueued.compareAndSet(false,true))return;
            try {worker.execute(()->{try {original.requestRetirement();}catch(IOException | RuntimeException retained){ /* No release or replacement. */ }});}
            catch(java.util.concurrent.RejectedExecutionException retained){ /* Existing entered/queued work retains all ownership. */ }
        }
        private final class IncomingIntent {
            final OwnedContentLedger.Operation action;
            final OwnedContentLedger.InboundReservation reservation;
            OwnedTransferBinding binding;
            volatile OwnedInboundStorageEndpoint storage;
            Client routeOwner;int routeCaller;
            crypto.crab.app.purl.utils.SharingServerConfig routeServers;
            volatile OwnedIncomingRouteAdmission routeAdmission;
            IBinder routeControl;
            java.util.concurrent.atomic.AtomicBoolean routeRetirementQueued;
            void fence() {
                final var phase=routeAdmission;if(phase!=null)phase.fence();
                final var original=storage;if(original!=null)original.fence();
            }
            IncomingIntent(OwnedContentLedger.Operation action,OwnedContentLedger.InboundReservation reservation) {
                this.action=action;this.reservation=reservation;
            }
            void requestRetirement() throws IOException {
                fence();final var exact=store.originalWorker(reservation.worker);final var original=storage;
                if(binding==null)throw new IOException("Original transfer bind unresolved");
                binding.awaitRetirement(exact,false);
                if(original!=null){original.abortOnOwner();original.retireAfterWorker();}else store.cancel(action);
                store.retireWorker(reservation.worker);store.cleanupHidden();
            }
        }
        private final class TransferLease {
            final Client owner;
            final OwnedContentLedger.Allocation allocation;
            final OwnedContentLedger.Operation action;
            final OwnedContentLedger.StoredIdentity identity;
            final OwnedContentLedger.TransferReservation reservation;
            final IBinder consumerToken=new Binder();
            final Binder endpoint;
            volatile OwnedTransferBinding binding;
            volatile OwnedContentJournal.Worker registered;
            volatile int pid;
            private final OwnedTransferWorkspaceGate.SourceAttempts sourceAttempts;
            volatile long last;
            byte[] lastBody,lastLibraryReply;
            SourceReply lastReply;
            Source selected;
            private boolean workerRetired;
            TransferLease(Client owner,OwnedContentLedger.Allocation allocation,OwnedContentLedger.Operation action,
                    OwnedContentLedger.StoredIdentity identity,OwnedContentLedger.TransferReservation reservation) throws IOException {
                this.owner=owner; this.allocation=allocation; this.action=action; this.identity=identity; this.reservation=reservation;
                sourceAttempts=new OwnedTransferWorkspaceGate.SourceAttempts(identity.length);
                endpoint=new Binder() {
                    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
                        if(code!=SOURCE_TRANSACTION || reply==null || !synchronousFlags(flags)
                                || Binder.getCallingUid()!=Process.myUid() || Binder.getCallingPid()!=pid || pid<=0
                                || data.hasFileDescriptors() || data.dataSize()>MAX_SOURCE_REQUEST+128 || !consumerAdmission.tryAcquire()) return false;
                        try {
                            final var exact=registered;
                            final var original=binding;
                            if(original==null || !original.sourceCaller(exact,Binder.getCallingPid(),Binder.getCallingUid())
                                    || !sourceAttempts.enter() || !original.workerResponding()) return false;
                            if(data.dataAvail()<52 || data.readInt()!=MAGIC || data.readInt()!=3 || data.readStrongBinder()!=consumerToken)
                                return false;
                            final long high=data.readLong(), low=data.readLong(), request=data.readLong();
                            final int position=data.dataPosition(), length=data.readInt();
                            if(high!=owner.epoch.getMostSignificantBits() || low!=owner.epoch.getLeastSignificantBits()
                                    || length<4 || length>MAX_SOURCE_REQUEST || data.dataAvail()!=((length+3)&~3)) return false;
                            final var body=new byte[length]; data.setDataPosition(position); data.readByteArray(body);
                            if(data.dataAvail()!=0) return false;
                            final var task=new FutureTask<SourceReply>(() -> {
                                try { return command(request,body); }
                                catch(Error failed) { owner.dead=true; markOwnerLost(); throw failed; }
                                finally { if(owner.dead) retire(owner); }
                            });
                            worker.execute(task); final var value=await(task);
                            if(owner.dead || client!=owner || lease!=TransferLease.this
                                    || !original.sourceReplyCurrent(Binder.getCallingPid(),value.command==SOURCE_CANCEL)) return false;
                            reply.writeInt(MAGIC); reply.writeInt(3); reply.writeInt(value.command);
                            reply.writeLongArray(value.status); reply.writeLongArray(value.facts); reply.writeByteArray(value.digest);
                            reply.writeByteArray(value.count==0?new byte[0]:sourceBuffer,0,value.count);
                            return reply.dataSize()<=MAX_BODY;
                        } catch(Exception | LinkageError failed) { return false; }
                        finally { consumerAdmission.release(); }
                    }
                };
            }
            private SourceReply command(long request,byte[] body) throws Exception {
                OwnedContentFdGuard.requireAdmitted();
                if(owner.dead || client!=owner || owner.binding!=activeBinding || request<=0 || binding==null)
                    throw new IOException("Lease owner retired");
                if(request==last) {
                    if(!Arrays.equals(body,lastBody)) throw new IOException("Different consumer replay");
                    return lastReply;
                }
                if(last==Long.MAX_VALUE || request!=last+1) throw new IOException("Consumer sequence refused");
                final var in=new DataInputStream(new ByteArrayInputStream(body)); final int command=in.readInt();
                long error=0; int count=0;
                try {
                    if(!binding.workspaceSourceAllowed(registered,command==SOURCE_CANCEL))
                        throw new IOException("Workspace source authority fenced");
                    if(command==SOURCE_OPEN) {
                        if(in.available()!=48 || selected!=null) throw new IOException("Consumer source already attempted");
                        final long id=in.readLong(), length=in.readLong(); final var digest=new byte[32]; in.readFully(digest);
                        final var registered=store.handoffWorker(reservation.worker);
                        if(!binding.matches(registered) || id!=allocation.id || length!=identity.length
                                || !java.security.MessageDigest.isEqual(digest,identity.digest())) throw new IOException("Consumer source changed");
                        if(sourcePool==null || sourceBuffer==null) throw new IOException("Missing admitted Source pool");
                        selected=new Source(allocation,action,identity,store.verifiedReader(allocation,action,sourceBuffer,sourceAuthenticationFrame,sourceHashes));
                    } else {
                        if(selected==null || selected.retired || in.available()<16 || in.readLong()!=action.id || in.readLong()!=action.generation)
                            throw new IOException("Stale consumer source");
                        if(command==SOURCE_VERIFY) {
                            if(in.available()!=8)throw new IOException("Consumer verification bounds");
                            selected.reader.verifyStep(in.readLong());
                        } else if(command==SOURCE_READ) {
                            if(in.available()!=12) throw new IOException("Consumer read bounds");
                            final long offset=in.readLong(); final int maximum=in.readInt();
                            if(maximum<1 || maximum>MAX_SOURCE_CHUNK) throw new IOException("Consumer chunk bound");
                            count=selected.reader.readFullyInto(offset,sourceBuffer,0,maximum);
                        } else if(command==SOURCE_FINISH) {
                            if(in.available()!=40) throw new IOException("Consumer finish bounds");
                            final long length=in.readLong(); final var digest=new byte[32]; in.readFully(digest);
                            if(length!=identity.length || !java.security.MessageDigest.isEqual(digest,identity.digest()))
                                throw new IOException("Consumer finish identity");
                            final var receipt=selected.reader.finish(); selected.retired=true; receipt.checkCurrent();
                            if(receipt.allocationId()!=allocation.id || receipt.actionId()!=action.id
                                    || receipt.actionGeneration()!=action.generation || receipt.length()!=identity.length
                                    || !java.security.MessageDigest.isEqual(receipt.sha256(),identity.digest()))
                                throw new IOException("Consumer close receipt");
                        } else if(command==SOURCE_CANCEL) {
                            if(in.available()!=0) throw new IOException("Consumer cancel bounds");
                            try { store.cancel(action); } finally { selected.reader.close(); selected.retired=true; }
                        } else throw new IOException("Unknown consumer command");
                    }
                } catch(IOException | RuntimeException failed) { error=1; }
                last=request; lastBody=body.clone();
                lastReply=new SourceReply(owner,command,error,selected,count);
                lastReply.status[11]=request; // Independent consumer sequence, original owner sequence is unchanged.
                return lastReply;
            }
            void requestRetirement() throws IOException {
                if(workerRetired)return; // A prior attempt may have completed retirement before the sweep failed.
                sourceAttempts.fence();
                // Fencing/reader close remains on the original worker; native callbacks do not release the pins.
                try { store.cancel(action); }
                finally {
                    try {
                        if(selected!=null && !selected.retired) { selected.reader.close(); selected.retired=true; }
                    } finally { files.requestTransferRetirement(); }
                }
                if(binding==null || registered==null)throw new IOException("Original transfer bind unresolved");
                binding.awaitRetirement(registered,false);store.retireWorker(reservation.worker);
                workerRetired=true;
            }
        }
        /** Same admission/worker as v1; new framing cannot reinterpret an old command reply. */
        private boolean sourceTransaction(long binding, Parcel data, Parcel reply, int flags) {
            if (reply == null || !synchronousFlags(flags) || Binder.getCallingUid() != Process.myUid()
                    || binding != activeBinding || data.dataSize() > MAX_SOURCE_REQUEST + 128
                    || data.hasFileDescriptors() || !admission.tryAcquire()) return false;
            try {
                if (data.dataAvail() < 52 || data.readInt() != MAGIC || data.readInt() != 2) return false;
                final var token = data.readStrongBinder();
                final long high = data.readLong(), low = data.readLong(), request = data.readLong();
                final int position = data.dataPosition(), length = data.readInt();
                if (token == null || length < 4 || length > MAX_SOURCE_REQUEST
                        || data.dataAvail() != ((length + 3) & ~3)) return false;
                final var body = new byte[length]; data.setDataPosition(position); data.readByteArray(body);
                if (data.dataAvail() != 0) return false;
                final var task = new FutureTask<SourceReply>(() -> {
                    try { return executeSource(binding, token, high, low, request, body); }
                    catch (Error failure) {
                        final var c = client; if (c != null) c.dead = true;
                        markOwnerLost(); throw failure;
                    }
                    finally { final var c = client; if (c != null && c.dead) retire(c); }
                });
                worker.execute(task);
                final var result = await(task);
                // The worker may have completed after Binder death or service detachment.
                if (result.client.dead || client != result.client || binding != activeBinding) return false;
                reply.writeInt(MAGIC); reply.writeInt(2); reply.writeInt(result.command);
                reply.writeLongArray(result.status); reply.writeLongArray(result.facts);
                reply.writeByteArray(result.digest);
                if (result.count == 0) reply.writeByteArray(new byte[0]);
                else reply.writeByteArray(sourceBuffer, 0, result.count);
                if (reply.dataSize() > MAX_BODY) throw new IllegalStateException("Source reply bound exceeded");
                return true;
            } catch (ExecutionException | RuntimeException failure) { return false; }
            finally { admission.release(); }
        }
        private final class Source {
            final OwnedContentLedger.Allocation allocation;
            final OwnedContentLedger.Operation action;
            final OwnedContentLedger.StoredIdentity identity;
            final OwnedContentStore.VerifiedReader reader;
            boolean retired;
            Source(OwnedContentLedger.Allocation allocation, OwnedContentLedger.Operation action,
                    OwnedContentLedger.StoredIdentity identity, OwnedContentStore.VerifiedReader reader) {
                this.allocation = allocation; this.action = action; this.identity = identity; this.reader = reader;
            }
        }
        private final class SourceReply {
            final Client client; final int command, count;
            final long[] status, facts; final byte[] digest;
            SourceReply(Client client, int command, long error, Source selected, int count) {
                this.client = client; this.command = command; this.count = error == 0 ? count : 0;
                status = status(client, error, selected == null ? 0 : selected.allocation.id);
                facts = selected == null ? new long[6] : new long[]{selected.allocation.id,
                        selected.identity.sourceOperation, selected.identity.sourceGeneration,
                        selected.action.id, selected.action.generation, selected.identity.length};
                digest = selected == null ? new byte[32] : selected.identity.digest();
            }
        }
        private SourceReply executeSource(long binding, IBinder token, long high, long low,
                long request, byte[] body) throws Exception {
            if (binding != activeBinding) throw new IOException("Stale service binding");
            try { OwnedContentFdGuard.requireAdmitted(); }
            catch (IOException failure) {
                final var old = client; if (old != null) old.dead = true;
                markOwnerLost(); throw failure;
            }
            final var c = client;
            if (c == null || c.dead || c.binding != binding || c.token != token
                    || high != c.epoch.getMostSignificantBits() || low != c.epoch.getLeastSignificantBits()
                    || request <= 0) throw new IOException("Stale client epoch");
            if (request == c.last) {
                if (c.lastVersion != 2 || !Arrays.equals(body, c.lastBody))
                    throw new IOException("Different repeated source request");
                return c.lastSourceReply;
            }
            if (c.last == Long.MAX_VALUE || request != c.last + 1)
                throw new IOException("Stale or out-of-order source request");
            final var in = new DataInputStream(new ByteArrayInputStream(body));
            final int command = in.readInt();
            Source selected = source; int count = 0; long error = 0;
            try {
                switch (command) {
                    case SOURCE_OPEN: {
                        if (in.available() != 48 || lease != null || source != null && !source.retired)
                            throw new IOException("Invalid or busy source open");
                        final long id = in.readLong(), length = in.readLong();
                        final var digest = new byte[32]; in.readFully(digest);
                        var allocation = allocations.get(id);
                        if(allocation==null && library!=null && c.uiHolder!=null)allocation=libraryAllocation(id);
                        if (allocation == null || writers.containsKey(id)) throw new IOException("Unknown or unsealed source");
                        final var action = store.operation();
                        final var identity = store.storedIdentity(allocation, action);
                        if (identity.length != length || !java.security.MessageDigest.isEqual(identity.digest(), digest))
                            throw new IOException("Source assertion mismatch");
                        ensureSourcePool();
                        final var reader = store.verifiedReader(allocation,action,sourceBuffer,sourceAuthenticationFrame,sourceHashes);
                        source = selected = new Source(allocation, action, identity, reader);
                        break;
                    }
                    case SOURCE_VERIFY: {
                        if(in.available()!=24)throw new IOException("Invalid source verification");
                        selected=currentSource(in.readLong(),in.readLong());
                        selected.reader.verifyStep(in.readLong());
                        break;
                    }
                    case SOURCE_READ: {
                        if (in.available() != 28) throw new IOException("Invalid source read");
                        selected = currentSource(in.readLong(), in.readLong());
                        final long offset = in.readLong(); final int maximum = in.readInt();
                        if (maximum < 1 || maximum > MAX_SOURCE_CHUNK) throw new IOException("Invalid source chunk bound");
                        count = selected.reader.readFullyInto(offset, sourceBuffer, 0, maximum);
                        break;
                    }
                    case SOURCE_FINISH: {
                        if (in.available() != 56) throw new IOException("Invalid source finish");
                        selected = currentSource(in.readLong(), in.readLong());
                        final long length = in.readLong(); final var digest = new byte[32]; in.readFully(digest);
                        if (length != selected.identity.length
                                || !java.security.MessageDigest.isEqual(digest, selected.identity.digest()))
                            throw new IOException("Source finish assertion mismatch");
                        final var receipt = selected.reader.finish();
                        selected.retired = true; receipt.checkCurrent();
                        if (receipt.actionId() != selected.action.id || receipt.actionGeneration() != selected.action.generation
                                || receipt.allocationId() != selected.identity.allocation || receipt.length() != length
                                || !java.security.MessageDigest.isEqual(receipt.sha256(), digest))
                            throw new IOException("Source close receipt mismatch");
                        break;
                    }
                    case SOURCE_CANCEL:
                        if (in.available() != 16) throw new IOException("Invalid source cancellation");
                        selected = currentSource(in.readLong(), in.readLong());
                        // Cancellation and close facts are separate. Close still runs if durable
                        // cancellation fails, but no failed checkpoint becomes a success reply.
                        try { store.cancel(selected.action); }
                        finally { selected.reader.close(); selected.retired = true; }
                        break;
                    default: throw new IOException("Unknown source command");
                }
                if (c.dead || client != c || binding != activeBinding) throw new IOException("Source client retired during command");
            } catch (IOException | IllegalStateException | IllegalArgumentException failure) {
                error = 1; // Cache failure, including uncertain I/O. No duplicate can replay it.
            }
            c.last = request; c.lastBody = body.clone(); c.lastVersion = 2; c.lastReply = null;
            c.lastSourceReply = new SourceReply(c, command, error, selected, count);
            return c.lastSourceReply;
        }
        private Source currentSource(long action, long generation) throws IOException {
            final var selected = source;
            if (selected == null || selected.retired || selected.action.id != action || selected.action.generation != generation)
                throw new IOException("Stale source action");
            return selected;
        }
        private long[] status(Client c, long error, long allocation) {
            final var s = store.status();
            return new long[]{error, c.epoch.getMostSignificantBits(), c.epoch.getLeastSignificantBits(),
                    Process.myPid(), s.pendingBytes, s.keptBytes, s.keptItems, s.scopes,
                    s.tombstones, s.recoveryBlocked ? 1 : 0, allocation, c.last};
        }
        /** Forget only exact identities already durably removed by the Store. This
         * bookkeeping map grants no physical retirement or reservation release. */
        private void pruneRemovedAllocations() {
            final var live=new java.util.HashSet<>(java.util.Arrays.asList(store.allocations()));
            allocations.values().removeIf(allocation->!live.contains(allocation));
        }
        private void cleanupHidden() throws IOException {
            store.cleanupHidden();pruneRemovedAllocations();
        }
        private void markOwnerLost() {
            try { if (store != null) store.ownerLost(); }
            catch (RuntimeException ignored) {
                // Ledger already fenced ownerAlive and recoveryBlocked before any commit failure.
            }
        }
        private void retire(Client old) {
            if (old == null || client != old) return;
            // Exact handle closures run on their original serialized writer thread. Death is cancellation,
            // not cleanup or a capacity release. Any close uncertainty keeps this service fenced.
            boolean failed = false;
            try {
                if (!old.token.isBinderAlive()) libraryRecoveryNotice |= store.hasUncommittedLibraryDecision();
            } catch (RuntimeException retained) { failed = true; }
            try { pruneRemovedAllocations(); }
            catch (RuntimeException retained) { failed = true; }
            for(final var memory:new java.util.ArrayList<>(uiMemory.values())) {
                try {
                    // Normal explicit closure already retired its resources. A dead binding alone
                    // cannot refund copied UI bytes while that original process remains alive.
                    if(old.token.isBinderAlive())throw new IOException("Original UI resources remain owned");
                    memory.closeAfterProcessRetired();uiMemory.remove(memory.id());
                }catch(IOException|RuntimeException retained){failed=true;}
            }
            if(library!=null)try{library.invalidate();}catch(IOException|RuntimeException retained){failed=true;}
            if(libraryRow!=null){Arrays.fill(libraryRow,0);libraryRow=null;}
            if (incoming != null) {
                try { incoming.requestRetirement(); }
                catch (IOException | RuntimeException retained) { failed = true; }
            }
            if (lease != null) {
                try { lease.requestRetirement(); }
                catch (IOException | RuntimeException retained) { failed = true; }
            }
            for (final var allocation : allocations.values()) {
                try { if (!store.usage(allocation).kept) store.discard(allocation); }
                catch (RuntimeException failure) { failed = true; }
            }
            // Source action is distinct from the original pending/kept source allocation. Always
            // attempt its exact same-thread closure, including when a prior checkpoint failed.
            if (source != null && !source.retired) {
                try { store.cancel(source.action); }
                catch (RuntimeException failure) { failed = true; }
                try { source.reader.close(); source.retired = true; }
                catch (IOException | RuntimeException failure) { failed = true; }
            }
            // A failed discard/checkpoint must not skip closure of other already-owned handles.
            for (final var writer : writers.values()) {
                try { writer.close(); }
                catch (IOException | RuntimeException failure) { failed = true; }
            }
            if (!failed) {
                try {
                    final var current = store.status();
                    if (current.recoveryBlocked || current.ownerLost) failed = true;
                } catch (RuntimeException retained) { failed = true; }
            }
            if (failed) {
                markOwnerLost(); // Preserve maps/dead client and refuse replacement after uncertain retirement.
            } else {
                try { cleanupHidden(); }
                catch (IOException | RuntimeException retained) { markOwnerLost(); return; }
                writers.clear(); allocations.clear(); source = null;
                // Fixed source pool remains physically allocated and durably charged for this
                // Coordinator/store incarnation. Dead-client closure is not pool retirement.
                try { old.token.unlinkToDeath(old, 0); }
                catch (RuntimeException ignored) { }
                client = null;
            }
        }
    }
}
