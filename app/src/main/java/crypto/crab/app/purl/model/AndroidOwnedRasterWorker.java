package crypto.crab.app.purl.model;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** One retained explicit endpoint. Never rebound or reconstructed from a journal/PID.
 * Callback kernel identity is captured on its Binder thread before dispatch; ticks remain
 * observations from this exact trusted component, not cross-UID kernel proc authentication. */
final class AndroidOwnedRasterWorker implements OwnedRasterDerivation.ArenaWorker {
    private final Context context;
    private final OwnedContentJournal.Worker pending;
    private final UUID owner;
    private final ComponentName component;
    private final CountDownLatch connected = new CountDownLatch(1), death = new CountDownLatch(1);
    private final CountDownLatch bindFinished = new CountDownLatch(1), unbindFinished = new CountDownLatch(1);
    private final AtomicBoolean retirement = new AtomicBoolean();
    private final CountDownLatch retirementStarted=new CountDownLatch(1);
    private final Object lock = new Object();
    private IBinder endpoint;
    private volatile boolean bound, callbackReceived, failed, unbindFailed;
    private long pid, uid, ticks;
    private UUID incarnation;
    private OwnedRasterWire.Identity identity;
    private OwnedRasterWire.Image image;
    private final Thread payloadOwner=Thread.currentThread();
    private Parcel outgoing,incoming;
    private long inputOffset,outputOffset;
    private int outputLength;
    private boolean inputComplete,decoded,nativeRetired,payloadClosed;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            synchronized (lock) {
                if (failed || retirement.get() || endpoint != null || !component.equals(name) || service == null) {
                    failed = true; requestRetirement(null); return;
                }
                endpoint = service;
                try { service.linkToDeath(() -> { death.countDown(); requestRetirement(null); }, 0); }
                catch (RemoteException dead) { failed = true; death.countDown(); }
            }
            connected.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName name) { failed = true; requestRetirement(null); }
        @Override public void onBindingDied(ComponentName name) { failed = true; requestRetirement(null); }
        @Override public void onNullBinding(ComponentName name) { failed = true; connected.countDown(); requestRetirement(null); }
    };
    private final Binder callback = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            final int actualPid = Binder.getCallingPid(), actualUid = Binder.getCallingUid();
            if (code != OwnedRasterWire.IDENTITY || reply == null || !OwnedContentService.synchronousFlags(flags)
                    || !OwnedRasterWire.bounded(data)) return false;
            try {
                data.enforceInterface(OwnedRasterWire.DESCRIPTOR);
                final var echoed = OwnedRasterWire.identity(data);
                final long declaredPid = data.readInt(), declaredUid = data.readInt(), declaredTicks = data.readLong();
                final var observedIncarnation = OwnedRasterWire.uuid(data);
                final long domain = data.readLong(), protocol = data.readLong(); final int admitted = data.readInt();
                OwnedRasterWire.end(data);
                synchronized (lock) {
                    if (failed || retirement.get() || endpoint == null || callbackReceived
                            || !proposed().equals(echoed) || declaredPid != actualPid || declaredUid != actualUid
                            || actualPid <= 0 || actualPid == Process.myPid() || actualUid == Process.myUid()
                            || declaredTicks < 1 || domain != 8 || protocol != 3 || admitted != 1
                            || observedIncarnation.version() != 4 || observedIncarnation.variant() != 2)
                        throw new IOException("Raster callback identity refused");
                    pid = actualPid; uid = actualUid; ticks = declaredTicks;
                    incarnation = observedIncarnation;
                    identity = new OwnedRasterWire.Identity(owner, pending.job, pending.boot, incarnation,
                            pending.operation, pending.generation, pending.source, pending.copy, pending.output);
                    callbackReceived = true;
                }
                reply.writeNoException(); reply.writeInt(1); return true;
            } catch (IOException | RuntimeException refusal) { failed = true; requestRetirement(null); return false; }
        }
    };
    private final java.util.function.BooleanSupplier ownerCurrent;
    private final IBinder releaseWitness;
    AndroidOwnedRasterWorker(Context context,OwnedContentJournal.Worker pending,UUID owner) {this(context,pending,owner,()->true);}
    AndroidOwnedRasterWorker(Context context,OwnedContentJournal.Worker pending,UUID owner,java.util.function.BooleanSupplier ownerCurrent) {
        this(context,pending,owner,ownerCurrent,null);
    }
    AndroidOwnedRasterWorker(Context context,OwnedContentJournal.Worker pending,UUID owner,
            java.util.function.BooleanSupplier ownerCurrent,IBinder releaseWitness) {
        this.releaseWitness=releaseWitness;this.ownerCurrent=ownerCurrent;this.context = context; this.pending = pending; this.owner = owner;
        component = new ComponentName(context, OwnedRasterService.class);
    }
    private OwnedRasterWire.Identity proposed() {
        return new OwnedRasterWire.Identity(owner, pending.job, pending.boot, new UUID(0, 0),
                pending.operation, pending.generation, pending.source, pending.copy, pending.output);
    }
    OwnedContentStore.WorkerIdentity authenticate() throws IOException {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IOException("Raster bind cannot wait on main");
        OwnedRasterPlatform.requireAcceptedCell();
        try {
            synchronized (lock) {
                if (bound || endpoint != null || failed) throw new IOException("Raster bind already attempted");
                bound = true; // Ambiguous/failed bind cannot become a replacement attempt.
            }
            try {
                startTrustedDeadline();
                if (!context.bindService(new Intent().setComponent(component), connection, Context.BIND_AUTO_CREATE))
                    throw new IOException("Raster bind unavailable");
            } finally { bindFinished.countDown(); }
            if (!connected.await(5, TimeUnit.SECONDS)) throw new IOException("Raster bind deadline");
            final var request = Parcel.obtain();
            try {
                request.writeInterfaceToken(OwnedRasterWire.DESCRIPTOR); OwnedRasterWire.identity(request, proposed());
                request.writeInt(Process.myPid()); request.writeStrongBinder(callback);
                final var response = transact(OwnedRasterWire.HELLO, request);
                try { if (response.readInt() != 1) throw new IOException("Raster handshake refused"); OwnedRasterWire.end(response); }
                finally { releaseResponse(response); }
            } finally { releaseRequest(request); }
            synchronized (lock) {
                if (failed || retirement.get() || !callbackReceived || death.getCount() == 0) throw new IOException("Raster session retired");
                return new OwnedContentStore.WorkerIdentity(pending.job, pending.boot, incarnation,
                        pending.operation, pending.generation, pid, ticks);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); requestRetirement(null); throw new IOException("Raster bind interrupted", interrupted);
        } catch (IOException | RuntimeException failure) { requestRetirement(null); throw failure; }
    }
    /** This original trusted parent owns the deadline even if every child thread stops.
     * Expiry requests unbind only; original death/kernel/buffer proofs still own release. */
    private void startTrustedDeadline() throws IOException {
        final long deadline=SystemClock.elapsedRealtime()+60_000;
        final var control=new Thread(()->{
            try {
                while(retirementStarted.getCount()!=0) {
                    final long left=deadline-SystemClock.elapsedRealtime();
                    if(left<=0){failed=true;requestRetirement(null);return;}
                    if(retirementStarted.await(Math.min(left,100),TimeUnit.MILLISECONDS))return;
                }
            }catch(InterruptedException interrupted){Thread.currentThread().interrupt();failed=true;requestRetirement(null);}
        },"raster-parent-deadline");
        control.setDaemon(true);
        try{control.start();}catch(RuntimeException|Error unavailable){throw new IOException("Raster deadline unavailable",unavailable);}
    }
    void requireExact(OwnedContentJournal.Worker registered) throws IOException {
        synchronized (lock) {
            if (!callbackReceived || (failed && !retirement.get()) || registered == null || registered.id != pending.id
                    || !registered.job.equals(pending.job) || !registered.boot.equals(pending.boot)
                    || !registered.incarnation.equals(incarnation) || registered.pid != pid || registered.startTicks != ticks
                    || registered.operation != pending.operation || registered.generation != pending.generation
                    || registered.source!=pending.source || registered.copy!=pending.copy || registered.output!=pending.output
                    || registered.kind!=pending.kind || registered.length!=pending.length
                    || !java.security.MessageDigest.isEqual(registered.digest(),pending.digest()))
                throw new IOException("Different raster endpoint incarnation");
        }
    }
    private void owner() throws IOException {
        if(!ownerCurrent.getAsBoolean()){requestRetirement(null);throw new IOException("Raster action owner cancelled");}
        if(Thread.currentThread()!=payloadOwner || payloadClosed)throw new IOException("Raster payload owner lost");
    }
    private Parcel transact(int code, Parcel request) throws IOException {
        owner();final IBinder target;
        synchronized(lock) { target=endpoint; }
        if(target==null || !OwnedRasterWire.bounded(request))throw new IOException("Raster endpoint/framing unavailable");
        final Parcel response;
        if(request==outgoing) {
            if(incoming==null)incoming=Parcel.obtain();
            incoming.setDataSize(0);incoming.setDataPosition(0);response=incoming;
        } else response=Parcel.obtain(); // Content-free HELLO identity handshake only.
        try {
            if(!target.transact(code,request,response,0) || !OwnedRasterWire.bounded(response))throw new IOException("Raster response framing");
            response.readException();return response;
        } catch(RemoteException|RuntimeException|IOException failure) {
            if(response!=incoming)response.recycle(); // Actual payload buffers retain their charge on failure.
            failed=true;requestRetirement(null);throw new IOException("Raster endpoint failed",failure);
        }
    }
    private Parcel request() throws IOException {
        owner();
        synchronized(lock) {
            if(failed || retirement.get() || identity==null || death.getCount()==0)throw new IOException("Raster endpoint retired");
            if(outgoing==null){outgoing=Parcel.obtain();OwnedRasterWire.prepareWritableParcel(outgoing);}
            outgoing.setDataSize(0);outgoing.setDataPosition(0);
            outgoing.writeInterfaceToken(OwnedRasterWire.DESCRIPTOR);OwnedRasterWire.identity(outgoing,identity);return outgoing;
        }
    }
    private void releaseRequest(Parcel parcel) { if(parcel!=outgoing)parcel.recycle(); }
    private void releaseResponse(Parcel parcel) { if(parcel!=incoming)parcel.recycle(); }
    /** Exact child retirement precedes same-thread buffer release. A remote reply is borrowed
     * read-only Binder backing; only our outgoing request may be overwritten. */
    void closePayloadParcels() throws IOException {
        // Cancellation fences new production, while this original thread still owes cleanup.
        if(Thread.currentThread()!=payloadOwner || payloadClosed || !nativeRetired)
            throw new IOException("Raster native payload retirement unproved");
        OwnedRasterWire.scrubWritableParcel(outgoing);
        if(outgoing!=null) { outgoing.recycle();outgoing=null; }
        if(incoming!=null) { incoming.recycle();incoming=null; }
        // recycle queues BC_FREE_BUFFER on this thread. Flush is void and cannot prove success.
        // A positive PING to the original remote client is a real subsequent driver roundtrip;
        // failed/local/dead witnesses retain the charged workspace rather than authorize reuse.
        Binder.flushPendingCommands();
        if(releaseWitness==null || releaseWitness instanceof Binder || !releaseWitness.pingBinder())
            throw new IOException("Original Binder buffer-release barrier unavailable");
        payloadClosed=true;
    }
    void configure(OwnedRasterWire.Image value) throws IOException {
        owner();synchronized (lock) { if (image != null && !image.same(value)) throw new IOException("Raster image changed"); image = value; }
    }
    long copyInput(long offset,byte[] arena,int count) throws IOException {
        owner();
        if(image==null || inputComplete || decoded)throw new IOException("Raster input phase");
        OwnedRasterWire.requireSequence(offset,inputOffset,count,image.length());OwnedRasterWire.requirePadding(arena,count,OwnedRasterWire.CHUNK);
        final var request=request();
        try {
            OwnedRasterWire.image(request,image);request.writeLong(offset);OwnedRasterWire.writeArena(request,arena,count);
            final var response=transact(OwnedRasterWire.INPUT,request);
            try {
                final long next=response.readLong();OwnedRasterWire.end(response);
                if(next!=offset+count)throw new IOException("Raster copied sequence acknowledgment");inputOffset=next;return next;
            } finally { releaseResponse(response); }
        } finally { releaseRequest(request); }
    }
    byte[] finishCopiedInput(long expected) throws IOException {
        owner();if(image==null || inputComplete || decoded || expected!=image.length() || inputOffset!=expected)
            throw new IOException("Raster incomplete input phase");
        final var request = request();
        try {
            final var response = transact(OwnedRasterWire.FINISH_INPUT, request);
            try {
                if (response.readLong() != expected) throw new IOException("Raster copied length");
                final var digest = OwnedRasterWire.bytes(response, 32); OwnedRasterWire.end(response);
                if(!java.security.MessageDigest.isEqual(digest,image.digest()))throw new IOException("Raster copied input digest");
                inputComplete=true;return digest;
            } finally { releaseResponse(response); }
        } finally { releaseRequest(request); }
    }
    record PixelsHeader(int width, int height, int length, byte[] digest) { }
    PixelsHeader decodeCopiedInput() throws IOException {
        owner();if(!inputComplete || decoded)throw new IOException("Raster decode phase");
        final var request = request();
        try {
            OwnedRasterWire.image(request, image); final var response = transact(OwnedRasterWire.DECODE, request);
            try {
                final var result = new PixelsHeader(response.readInt(), response.readInt(), response.readInt(), OwnedRasterWire.bytes(response, 32));
                OwnedRasterWire.end(response);
                final int maximum = image.mode() == 0 ? 4 * 1024 * 1024 : image.planeBytes();
                if (result.width() != image.width() || result.height() != image.height()
                        || result.length() < 1 || result.length() > maximum || result.digest().length != 32
                        || (image.mode() == 1 && result.length() != maximum)) throw new IOException("Raster output dimensions/length");
                outputLength=result.length();decoded=true;return result;
            } finally { releaseResponse(response); }
        } finally { releaseRequest(request); }
    }
    int copiedOutputInto(long offset,int maximum,byte[] arena) throws IOException {
        owner();
        if(!decoded || offset!=outputOffset || offset>=outputLength || maximum<1 || maximum>OwnedRasterWire.CHUNK)
            throw new IOException("Raster output phase/sequence");
        final var request=request();
        try {
            request.writeLong(offset);request.writeInt(maximum);final var response=transact(OwnedRasterWire.OUTPUT,request);
            try {
                if(response.readLong()!=offset)throw new IOException("Raster output offset");
                final int count=OwnedRasterWire.readArena(response,arena,(int)Math.min(maximum,outputLength-offset));
                OwnedRasterWire.end(response);OwnedRasterWire.requireSequence(offset,outputOffset,count,outputLength);
                outputOffset+=count;return count;
            } finally { releaseResponse(response); }
        } finally { releaseRequest(request); }
    }
    private void job(OwnedRasterDerivation.Job value) throws IOException {
        if (value == null || !value.job.equals(pending.job) || !value.incarnation.equals(incarnation)
                || value.operation != pending.operation || value.generation != pending.generation
                || value.source != pending.source || value.copy != pending.copy || value.output != pending.output
                || value.length != pending.length || value.pid != pid || value.startTicks != ticks)
            throw new IOException("Raster job correlation");
        configure(new OwnedRasterWire.Image(0, value.mime.equals("image/png") ? 1 : 2, value.width,
                value.height, Math.toIntExact(value.length), value.sha256(), 0, new byte[32], -1));
    }
    @Override public OwnedRasterDerivation.InputAck input(OwnedRasterDerivation.Job job, long offset, byte[] copied) throws IOException {
        throw new IOException("Legacy raster payload-copy API unavailable");
    }
    @Override public OwnedRasterDerivation.InputAck finishInput(OwnedRasterDerivation.Job job) throws IOException {
        job(job); return new OwnedRasterDerivation.InputAck(job, job.length, finishCopiedInput(job.length));
    }
    @Override public OwnedRasterDerivation.Output decode(OwnedRasterDerivation.DecodeGrant grant) throws IOException {
        job(grant.job); if (!owner.equals(grant.ownerEpoch)) throw new IOException("Raster owner epoch changed");
        grant.consume(); final var header = decodeCopiedInput();
        return new OwnedRasterDerivation.Output(grant.job, header.width(), header.height(), header.length(), header.digest());
    }
    @Override public OwnedRasterDerivation.OutputChunk output(OwnedRasterDerivation.Job job, long offset, int maximum) throws IOException {
        throw new IOException("Legacy raster payload-copy API unavailable");
    }
    @Override public OwnedRasterDerivation.InputAck inputArena(OwnedRasterDerivation.Job job,long offset,byte[] arena,int count) throws IOException {
        job(job);return new OwnedRasterDerivation.InputAck(job,copyInput(offset,arena,count),null);
    }
    @Override public OwnedRasterDerivation.ArenaOutputAck outputArena(OwnedRasterDerivation.Job job,long offset,int maximum,byte[] arena) throws IOException {
        job(job);return new OwnedRasterDerivation.ArenaOutputAck(job,offset,copiedOutputInto(offset,maximum,arena));
    }
    @Override public void requestRetirement(OwnedRasterDerivation.Job ignored) {
        if (!retirement.compareAndSet(false, true)) return;
        retirementStarted.countDown();
        // Only this original connection is removed. Framework recreation remains an unproved
        // platform obligation; reconnections receive no HELLO, input or output authority.
        final var unbind=new Thread(() -> {
            try {
                // Avoid unbinding before the original bind call actually registers its connection.
                // One bounded owned task; a stalled bind/unbind retains every journal charge.
                if (bound && !bindFinished.await(30, TimeUnit.SECONDS))
                    throw new IOException("Original raster bind did not finish");
                if (bound) context.unbindService(connection);
            } catch (IOException | RuntimeException | Error refusal) { failed = true; unbindFailed = true; }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt(); failed = true; unbindFailed = true;
            } finally { unbindFinished.countDown(); }
        },"raster-unbind");
        unbind.setDaemon(true);
        try { unbind.start(); }
        catch(RuntimeException|Error unavailable) {
            failed=true;unbindFailed=true;unbindFinished.countDown();
        } // No synchronous wait or replacement task.

    }
    void proveRetired(OwnedContentJournal.Worker exact, OwnedContentJournal.ProcessIdentity current) throws IOException {
        OwnedRasterPlatform.requireRetirementEvidence(); requireExact(exact); requestRetirement(null);
        if (!pending.boot.equals(current.boot) || !pending.boot.equals(OwnedRasterBirth.boot())) throw new IOException("Raster boot changed during retirement");
        final long deadline = SystemClock.elapsedRealtime() + 30_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (unbindFinished.getCount() == 0 && !unbindFailed
                    && death.getCount() == 0 && absent(pid)) {
                if (!pending.boot.equals(OwnedRasterBirth.boot())) throw new IOException("Raster retirement boot raced");
                nativeRetired=true;return; // Filtered payload domain: original Binder death, kernel absence and actual unbind.
            }
            try { Thread.sleep(25); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException("Raster retirement interrupted", interrupted); }
        }
        throw new IOException("Raster worker retirement unavailable");
    }
    private static boolean absent(long pid) throws IOException {
        if (pid < 1 || pid > Integer.MAX_VALUE) throw new IOException("Unknown raster PID");
        try { Os.kill((int) pid, 0); return false; }
        catch (ErrnoException observation) {
            if (observation.errno == OsConstants.ESRCH) return true;
            if (observation.errno == OsConstants.EPERM) return false;
            throw new IOException("Raster retirement observation", observation);
        }
    }
}
