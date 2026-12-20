package crypto.crab.app.purl.model;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

/** Opt-in synthetic accounting owner only. No production hook or scanner/Keep receipt. */
public final class OwnedContentRecoveryFixtureService extends Service {
    private OwnedContentStore held;
    private OwnedContentStore.Writer writer;
    private OwnedContentLedger.Allocation pending;
    private boolean nonfatalIssued;
    private long readerSequence;
    private java.util.UUID readerOwner;
    // All fixture handles are opened and closed by this exact single worker, never a later Binder thread.
    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor();
    @Override public void onCreate() {
        super.onCreate();
        if (android.os.Build.VERSION.SDK_INT < 28) throw new IllegalStateException("Current-Android diagnostic only");
        if (!OwnedContentService.isStorageProcess(this)) throw new IllegalStateException("Not storage process");
        try { OwnedContentFdGuard.requireAdmitted(); }
        catch (IOException failure) { throw new IllegalStateException("Missing capped owner",failure); }
        try (final var input = new java.io.FileInputStream("/proc/self/maps")) {
            final var bytes = new byte[1024 * 1024 + 1]; int count = 0;
            while (count < bytes.length) { final int n = input.read(bytes,count,bytes.length-count); if(n<0)break; if(n==0)throw new IOException("Unknown maps read"); count+=n; }
            if(count==bytes.length)throw new IOException("Maps observation exceeds diagnostic bound");
            final String maps = new String(bytes,0,count,java.nio.charset.StandardCharsets.UTF_8);
            if(maps.contains("librealm-jni.so") || maps.contains("libtor.so") || maps.contains("libmonochrome.so"))
                throw new IOException("Unexpected native Realm/Tor/WebView initialization in storage process");
            Log.i("PurlOwnedRecovery","storageProcess="+android.app.Application.getProcessName()+" nativeRealmTorMonochromeAbsent=true");
        } catch(IOException failure) { throw new IllegalStateException("Storage process observation failed",failure); }
    }
    @Override public IBinder onBind(Intent ignored) { return endpoint; }
    private final Binder endpoint = new Binder() {
        @Override protected synchronized boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (Binder.getCallingUid() != Process.myUid() || data.hasFileDescriptors() || data.dataSize() != 0
                    || !OwnedContentService.synchronousFlags(flags) || reply == null || code < 1 || code > 33) return false;
            try {
                if(code==22){reply.writeLongArray(fenceHeldIncomingFinish());return true;}
                final var task = worker.submit(() -> command(code));
                reply.writeLongArray(task.get()); return true;
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt(); throw new IllegalStateException("Diagnostic interrupted",failure);
            } catch (java.util.concurrent.ExecutionException failure) {
                throw new IllegalStateException("Synthetic recovery fixture failed",failure.getCause());
            } catch (Exception failure) {
                throw new IllegalStateException("Fixed asynchronous fence diagnostic failed",failure);
            }
        }
    };
    /** Fixed excluded diagnostic on the existing worker; no app command/payload/sink exposure. */
    private long[] incomingPreparation() throws Exception {
        if(android.os.Build.VERSION.SDK_INT!=36 || !Process.is64Bit()
                || !Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64")
                || Os.sysconf(OsConstants._SC_PAGESIZE)!=4096
                || !"crypto.crab.app.purl.ownedrecovery".equals(getPackageName())
                || !(getPackageName()+":owned_content").equals(android.app.Application.getProcessName()) || held!=null)
            throw new IOException("Incoming diagnostic requires the exact fresh owned cell");
        final var files=AndroidOwnedContentFiles.confined(this);
        held=new OwnedContentStore(files);
        if(held.status().allocations!=1 || held.status().pendingBytes!=OwnedContentJournal.INBOUND_CAPACITY
                || held.status().scopes!=0 || held.status().externalWorkers!=0)
            throw new IOException("Incoming diagnostic requires positively empty v7 storage");
        final var action=held.operation();final var reservation=held.reserveInbound(action);
        final long charged=OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES;
        if(held.status().pendingBytes!=charged)throw new IOException("Incoming control not precharged");
        held.registerWorker(reservation.worker);
        final var registered=held.incomingControlWorker(reservation.worker);
        if(registered.kind!=OwnedContentJournal.WorkerKind.INBOUND || registered.source!=0
                || registered.length!=0 || registered.pid==Process.myPid())throw new IOException("Wrong incoming worker");
        final var original=files.transfer(registered);
        original.prepareReceive("wss://127.0.0.1:1/v1","127.0.0.1","1");
        final long deadline=android.os.SystemClock.elapsedRealtime()+5000;
        while(!original.workspaceConfirmed(registered) && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(25);
        if(!original.workspaceConfirmed(registered))throw new IOException("Original Receive workspace witness absent");
        if(original.workspaceSourceAllowed(registered,false) || original.workspaceSourceAllowed(registered,true))
            throw new IOException("Incoming workspace acquired Source authority");
        if(held.status().pendingBytes!=charged || held.status().scopes!=0 || held.status().keptBytes!=0)
            throw new IOException("Preparation produced payload or released control");
        held.cancel(action);original.requestNativeCancellation();
        boolean refused=false;
        try {held.retireWorker(reservation.worker);}catch(IOException expected){refused=true;}
        if(!refused || held.status().pendingBytes!=charged || held.status().externalWorkers!=1
                || original.workspaceConfirmed(registered))throw new IOException("Cancellation replaced retirement proof");
        return new long[]{Process.myPid(),registered.pid,reservation.control.id,registered.operation,
                registered.generation,charged,held.status().scopes,held.status().externalWorkers,1,1,held.status().keptBytes};
        // Retain held/files/binding/native owner; host retires the disposable package. No refund/close assertion.
    }
    private OwnedInboundStorageEndpoint incomingStorage;
    private HeldIncomingFiles incomingFiles;
    private Thread incomingOwnerThread;
    /** Excluded actual-files delegate: one fixed payload force boundary, never journal I/O. */
    private static final class HeldIncomingFiles implements OwnedContentStore.Files {
        final AndroidOwnedContentFiles original;
        final java.util.concurrent.CountDownLatch forceEntered=new java.util.concurrent.CountDownLatch(1),releaseForce=new java.util.concurrent.CountDownLatch(1);
        volatile boolean armed;
        boolean fenceIssued;
        HeldIncomingFiles(AndroidOwnedContentFiles original){this.original=original;}
        @Override public int ownershipVersion(){return original.ownershipVersion();}
        @Override public OwnedContentJournal.ProcessIdentity processIdentity() throws IOException{return original.processIdentity();}
        @Override public OwnedContentJournal.State reconcile(OwnedContentJournal.Generation old,OwnedContentJournal.ProcessIdentity current) throws IOException{return original.reconcile(old,current);}
        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending) throws IOException{return original.authenticateWorker(pending);}
        @Override public OwnedContentStore.WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending,java.util.UUID owner) throws IOException{return original.authenticateWorker(pending,owner);}
        @Override public void requireTransferWorkspace(long maximum) throws IOException{original.requireTransferWorkspace(maximum);}
        @Override public void proveWorkerRetirement(OwnedContentJournal.Worker worker,OwnedContentJournal.ProcessIdentity current) throws IOException{original.proveWorkerRetirement(worker,current);}
        @Override public void closeNamespace() throws IOException{original.closeNamespace();}
        @Override public boolean initialize() throws IOException{return original.initialize();}
        @Override public byte[] readCurrent() throws IOException{return original.readCurrent();}
        @Override public void checkInventory(java.util.HashSet<Long> ids) throws IOException{original.checkInventory(ids);}
        @Override public OwnedContentStore.Handle createNext() throws IOException{return original.createNext();}
        @Override public void replaceCurrent() throws IOException{original.replaceCurrent();}
        @Override public void forceDirectory() throws IOException{original.forceDirectory();}
        @Override public OwnedContentStore.ReadHandle openPayload(long id) throws IOException{return original.openPayload(id);}
        @Override public void removePayload(long id,long[] identity,long maximum) throws IOException{original.removePayload(id,identity,maximum);}
        @Override public OwnedContentStore.Handle createPayload(long id) throws IOException {
            final var handle=original.createPayload(id);
            return new OwnedContentStore.Handle() {
                @Override public int write(byte[] bytes,int offset,int length) throws IOException{return handle.write(bytes,offset,length);}
                @Override public long[] identity() throws IOException{return handle.identity();}
                @Override public void close() throws IOException{handle.close();}
                @Override public void force() throws IOException {
                    if(armed) {
                        armed=false;forceEntered.countDown();
                        try {if(!releaseForce.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Fixed force release absent");}
                        catch(InterruptedException failure){Thread.currentThread().interrupt();throw new IOException("Fixed force interrupted",failure);}
                    }
                    handle.force();
                }
            };
        }
    }
    /** Actual endpoint fast fence on this Binder thread; ledger abort queues behind held original worker.
     * Injected ordering, not a claimed naturally delivered main-client Binder death. */
    private long[] fenceHeldIncomingFinish() throws Exception {
        final var files=incomingFiles;final var inlet=incomingStorage;
        if(files==null || inlet==null || files.fenceIssued || Thread.currentThread()==incomingOwnerThread)throw new IOException("Fixed held finish absent");
        if(!files.forceEntered.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Original force did not enter");
        files.fenceIssued=true;
        try {
            inlet.fence();
            if(files.releaseForce.getCount()!=1)throw new IOException("Fast fence waited for original I/O");
            worker.execute(() -> {try{inlet.abortOnOwner();}catch(IOException failure){throw new IllegalStateException(failure);}});
            return new long[]{Process.myPid(),1,1,1};
        } finally {files.releaseForce.countDown();}
    }
    private OwnedTransferBinding incomingBinding;
    private OwnedContentLedger.InboundReservation incomingReservation;
    private OwnedContentJournal.Worker incomingRegistered;
    private long[] incomingStorageSetup() throws Exception { return incomingStorageSetup(false); }
    private long[] incomingStorageSetup(boolean officialProtocol) throws Exception {
        if(held!=null && incomingFiles==null || !"crypto.crab.app.purl.ownedrecovery".equals(getPackageName())
                || android.os.Build.VERSION.SDK_INT!=36 || !Process.is64Bit()
                || Os.sysconf(OsConstants._SC_PAGESIZE)!=4096
                || !Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64"))throw new IOException("Fresh exact storage cell required");
        final var files=incomingFiles==null?AndroidOwnedContentFiles.confined(this):incomingFiles.original;
        if(held==null)held=new OwnedContentStore(files);
        if(held.status().allocations!=1 || held.status().scopes!=0 || held.status().externalWorkers!=0 || held.status().pendingBytes!=OwnedContentJournal.INBOUND_CAPACITY)
            throw new IOException("Positively empty storage required");
        final var action=held.operation();incomingReservation=held.reserveInbound(action);held.registerWorker(incomingReservation.worker);
        incomingRegistered=held.incomingControlWorker(incomingReservation.worker);incomingBinding=files.transfer(incomingRegistered);
        if(!incomingBinding.matches(incomingRegistered)
                || incomingBinding.matches(incomingRegistered.inbound(OwnedContentJournal.InboundStage.ACCEPTED,999,1,new byte[32]))
                || incomingBinding.matches(incomingRegistered.inbound(OwnedContentJournal.InboundStage.STAGED,0,0,new byte[32]))
                || incomingBinding.matches(incomingRegistered.inbound(OwnedContentJournal.InboundStage.STAGED,999,0,OwnedContentJournal.sha256().digest(new byte[0]))))
            throw new IOException("Original CONTROL comparison admitted a forged evolved record");
        incomingOwnerThread=Thread.currentThread();
        incomingStorage=OwnedInboundStorageEndpoint.create(held,action,incomingReservation,incomingBinding,worker);
        final var wrongPidData=Parcel.obtain();final var wrongPidReply=Parcel.obtain();
        try {if(incomingStorage.transact(1,wrongPidData,wrongPidReply,0))throw new IOException("Storage caller impersonated transfer producer");}
        finally {wrongPidData.recycle();wrongPidReply.recycle();}
        incomingBinding.prepareReceiveStorage(officialProtocol?"wss://relay.magic-wormhole.io/v1":"wss://127.0.0.1:1/v1",
                officialProtocol?"transit.magic-wormhole.io":"127.0.0.1",officialProtocol?"4001":"1",incomingStorage,incomingStorage.token,
                incomingStorage.ownerEpoch,held.incomingStorageIdentity());
        final long deadline=android.os.SystemClock.elapsedRealtime()+5000;
        while(!incomingBinding.workspaceConfirmed(incomingRegistered) && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(25);
        if(!incomingBinding.workspaceConfirmed(incomingRegistered))throw new IOException("Original workspace absent");
        return new long[]{Process.myPid(),incomingRegistered.pid,held.status().pendingBytes,held.status().scopes,held.status().externalWorkers};
    }
    private long[] incomingStorageResult() throws Exception {
        if(incomingStorage==null)throw new IOException("Original inlet absent");
        final var r=incomingStorage.currentStorageReceipt();final long length=r.length();
        if(length!=0 && length!=32769)throw new IOException("Fixed diagnostic length absent");
        if(!java.security.MessageDigest.isEqual(r.sha256(),expectedStorageHash(length)))throw new IOException("Fixed stored bytes changed");
        if(held.status().scopes!=0 || held.status().externalWorkers!=1 || !incomingStorage.successfullyDrained()
                || !incomingBinding.incomingStorageCurrent(held,incomingReservation.worker)
                || incomingBinding.workspaceSourceAllowed(held.currentInboundWorker(incomingReservation.worker),false))
            throw new IOException("Wrong original storage receipt state");
        return new long[]{Process.myPid(),incomingRegistered.pid,r.allocationId(),r.operationId(),r.generation(),r.length(),
                held.status().pendingBytes,held.status().scopes,held.status().externalWorkers,1,1};
    }
    private static byte[] expectedStorageHash(long length) {
        return length==0?EMPTY_HASH:FIXED_HASH;
    }
    private static final byte[] EMPTY_HASH=new byte[]{(byte)0xe3,(byte)0xb0,(byte)0xc4,(byte)0x42,(byte)0x98,(byte)0xfc,(byte)0x1c,(byte)0x14,(byte)0x9a,(byte)0xfb,(byte)0xf4,(byte)0xc8,(byte)0x99,(byte)0x6f,(byte)0xb9,(byte)0x24,(byte)0x27,(byte)0xae,(byte)0x41,(byte)0xe4,(byte)0x64,(byte)0x9b,(byte)0x93,(byte)0x4c,(byte)0xa4,(byte)0x95,(byte)0x99,(byte)0x1b,(byte)0x78,(byte)0x52,(byte)0xb8,(byte)0x55};
    private static final byte[] FIXED_HASH=new byte[]{(byte)0x42,(byte)0x71,(byte)0x6c,(byte)0x16,(byte)0x68,(byte)0x73,(byte)0xd3,(byte)0x34,(byte)0xf5,(byte)0x90,(byte)0x5c,(byte)0xa5,(byte)0xab,(byte)0xf7,(byte)0xd7,(byte)0x3b,(byte)0xd1,(byte)0xee,(byte)0x57,(byte)0x36,(byte)0xbd,(byte)0xbc,(byte)0x4c,(byte)0x22,(byte)0xa9,(byte)0xba,(byte)0xd2,(byte)0x8b,(byte)0x7e,(byte)0x5e,(byte)0xf1,(byte)0x7a};
    private long[] incomingStorageFailure() throws Exception {
        if(incomingStorage==null || held.status().scopes!=0 || held.status().externalWorkers!=1)throw new IOException("Original failure actors not drained");
        try{held.currentInboundWorker(incomingReservation.worker);throw new AssertionError("Failed action still current");}
        catch(OwnedContentLedger.Refused expected) { }
        try{incomingStorage.currentStorageReceipt();throw new AssertionError("Failed storage receipt published");}
        catch(IllegalStateException expected) { }
        final long length=32769,chunks=2;
        final long charged=OwnedContentJournal.INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES
                +OwnedContentLedger.INBOUND_STORAGE_FIXED_BYTES+length+2*chunks*32768+1024*chunks;
        if(held.status().pendingBytes!=charged)throw new IOException("Failed storage released quota");
        return new long[]{Process.myPid(),incomingRegistered.pid,charged,held.status().scopes,held.status().externalWorkers,1};
    }
    private long[] incomingMemoryRecoveryRefusals() throws Exception {
        if(held!=null || !"crypto.crab.app.purl.ownedrecovery".equals(getPackageName()))throw new IOException("Fresh diagnostic only");
        final var files=AndroidOwnedContentFiles.confined(this);incomingFiles=new HeldIncomingFiles(files);held=new OwnedContentStore(incomingFiles);
        final var actual=files.processIdentity();
        try {Os.kill(Integer.MAX_VALUE,0);throw new IOException("Required absent synthetic task occupied");}
        catch(android.system.ErrnoException absent) {if(absent.errno!=OsConstants.ESRCH)throw absent;}
        final var ledger=new OwnedContentLedger();ledger.infrastructure(OwnedContentJournal.INBOUND_CAPACITY);
        ledger.reserveInbound(ledger.operation(ledger.epoch()),actual.boot);final var state=ledger.durableState();
        final var workerless=new OwnedContentJournal.State(state.nextIdentity,state.flags,state.entries,state.actors,null);
        final var old=new OwnedContentJournal.Generation(OwnedContentJournal.INBOUND_SERVICE,java.util.UUID.randomUUID(),java.util.UUID.randomUUID(),
                new OwnedContentJournal.ProcessIdentity(actual.boot,Integer.MAX_VALUE,1),1,workerless);
        OwnedContentJournal.encode(old); // Valid workerless non-CLEAN record, distinct from forged CLEAN below.
        final var next=new File(getNoBackupFilesDir(),"owned-content-v1/next");
        if(!next.createNewFile())throw new IOException("Fresh owned marker required");
        try(final var out=new java.io.FileOutputStream(next)){out.write(new byte[]{17,23,31});out.getFD().sync();}
        final long inode=Os.lstat(next.getPath()).st_ino;int refused=0;
        try{files.reconcile(old,actual);throw new IOException("Workerless heap admitted");}
        catch(IOException expected){if(!expected.getMessage().contains("Prior incoming owner heap"))throw expected;refused++;}
        try{files.reconcile(old,new OwnedContentJournal.ProcessIdentity(java.util.UUID.randomUUID(),actual.pid,actual.startTicks));throw new AssertionError("Wrong context admitted");}
        catch(IOException expected){if(!expected.getMessage().contains("context identity mismatch"))throw expected;refused++;}
        final var forged=new OwnedContentJournal.Generation(old.version,old.owner,old.process,old.kernel,old.sequence,
                new OwnedContentJournal.State(workerless.nextIdentity,4,workerless.entries,workerless.actors,null));
        try{OwnedContentJournal.encode(forged);throw new AssertionError("Forged CLEAN incoming accepted");}catch(IOException expected){refused++;}
        if(Os.lstat(next.getPath()).st_ino!=inode || next.length()!=3)throw new IOException("Refusal mutated owned next marker");
        try(final var input=new java.io.FileInputStream(next)) {
            if(input.read()!=17 || input.read()!=23 || input.read()!=31 || input.read()!=-1)throw new IOException("Refusal changed owned marker bytes");
        }
        if(!next.delete())throw new IOException("Exact fresh diagnostic marker cleanup failed");
        return new long[]{Process.myPid(),refused,held.status().pendingBytes,held.status().scopes,held.status().externalWorkers,1};
    }
    private ArchiveStorageFixture archiveFixture;
    private long[] command(int code) throws Exception {
        if (code >= 24) {
            if (held != null || archiveFixture != null) throw new IOException("Fresh archive owner required");
            archiveFixture = new ArchiveStorageFixture();
            return archiveFixture.run(this, code);
        }
        if (android.os.Build.VERSION.SDK_INT < 28) throw new IllegalStateException("Current-Android diagnostic only");
        if(code==16)return incomingPreparation();
        if(code==17)return incomingStorageSetup();
        if(code==23)return incomingStorageSetup(true); // Fixed endpoints captured BEFORE original PREPARE, excluded diagnostic only.
        if(code==18)return incomingStorageResult();
        if(code==19)return incomingMemoryRecoveryRefusals();
        if(code==20)return incomingStorageFailure();
        if(code==21) {
            if(incomingFiles==null || held==null || incomingFiles.armed || incomingFiles.fenceIssued)throw new IOException("Reconcile-first fixed preparation absent");
            incomingFiles.armed=true;return incomingStorageSetup();
        }
        // New current-v4 observations are separate from the unchanged historical v3 protocol.
        if (code >= 12 && code <= 15) return readerObservation(code);
        if (code == 1) {
            if (held != null) throw new IOException("Already armed");
            held = AndroidOwnedContentFiles.open(OwnedContentRecoveryFixtureService.this);
            if (held.status().allocations != 1 || held.status().pendingBytes != OwnedContentJournal.CAPACITY)
                throw new IOException("Fixture requires positively empty current store");
            final var op = held.operation();
            final var a = held.reserve(op, OwnedContentLedger.Kind.RAW_PAGE, 8192);
            try (final var w = held.writer(a)) { w.write(new byte[]{1,2,3,4},0,4); }
            final var b = held.reserve(op, OwnedContentLedger.Kind.METADATA, 32);
            try (final var w = held.writer(b)) { w.write(new byte[]{5,6},0,2); }
            held.accountRetainedGroup(a,b); // Synthetic accounting, never product Keep or scan admission.
            pending = held.reserve(held.operation(), OwnedContentLedger.Kind.RECEIVED_BYTES, 8192);
            writer = held.writer(pending); writer.write(new byte[]{7,8,9},0,3);
            Os.kill(Process.myPid(),0);
            return receipt();
        }
        if (code == 2) {
            if (held == null) throw new IOException("Not armed");
            Log.i("PurlOwnedRecovery", "intentionalNativeAbort pid="+Process.myPid()+" openWriter="+(writer!=null));
            OwnedContentFdGuardDiagnostic.fatalAbort(); throw new AssertionError("abort returned");
        }
        if (code == 3) return receipt();
        if (code == 4) return clientOwnerObservation();
        if (code == 5) return OwnedContentFdGuardDiagnostic.snapshot();
        if (code == 6) {
            openEmpty(); return OwnedContentFdGuardDiagnostic.emfileRetainsAndRefuses(held);
        }
        if (code == 7) {
            openEmpty(); pending=held.reserve(held.operation(),OwnedContentLedger.Kind.RECEIVED_BYTES,8192);
            writer=held.writer(pending);writer.write(new byte[]{41,42,43},0,3);
            final var fd=OwnedContentFdGuardDiagnostic.descriptors(payload(pending.id));
            if(fd.length!=1||fd[0]<0||fd[0]>=1024)throw new IOException("Expected one low owned writer");
            return new long[]{Process.myPid(),pending.id,fd[0],held.status().pendingBytes,held.status().scopes};
        }
        if (code == 8) {
            if(held==null||writer==null||pending==null)throw new IOException("No nonfatal writer");
            final var file=payload(pending.id);writer.close();writer=null;
            if(OwnedContentFdGuardDiagnostic.descriptors(file).length!=0)throw new IOException("Original writer not closed");
            OwnedContentFdGuardDiagnostic.javaOriginalOpensAndDup(file);
            held.discard(pending);held.cleanup(pending);pending=null;
            final var status=held.status();
            if(status.pendingBytes!=OwnedContentJournal.CAPACITY||status.scopes!=0)throw new IOException("Cleanup incomplete");
            held.cleanClose();held=null;
            return new long[]{Process.myPid(),status.pendingBytes,status.scopes,0};
        }
        if (code == 11) {
            // Android16 platform-specific diagnostic protocol; never a production API or arbitrary signal.
            if (android.os.Build.VERSION.SDK_INT != 36 || !Process.is64Bit()
                    || !Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64")
                    || Os.sysconf(OsConstants._SC_PAGESIZE) != 4096
                    || !"crypto.crab.app.purl.ownedrecovery".equals(getPackageName())
                    || !(getPackageName()+":owned_content").equals(android.app.Application.getProcessName()))
                throw new IOException("Self-dump requires the exact diagnostic cell/process");
            if (held == null || writer == null || pending == null || nonfatalIssued)
                throw new IOException("Self-dump requires one armed writer and one request");
            OwnedContentFdGuard.requireAdmitted();
            final var status=held.status();
            if(status.recoveryBlocked||status.ownerLost||status.allocations!=2||status.scopes!=1
                    ||status.pendingBytes!=OwnedContentJournal.CAPACITY+8192||status.keptBytes!=0)
                throw new IOException("Self-dump accounting not armed");
            final var before=clientOwnerObservation();
            if(before[4]!=1||before[6]!=pending.id||before[9]!=8192||before[10]!=3)
                throw new IOException("Self-dump writer observation not armed");
            nonfatalIssued=true; // No retry even if platform signal delivery is refused.
            Log.i("PurlOwnedRecovery","SELF_DUMP_REQUEST pid="+Process.myPid()+" signal=35");
            Os.kill(Process.myPid(),35); // BIONIC_SIGNAL_DEBUGGER in the pinned Android16 handler.
            final var after=clientOwnerObservation();
            if(!Arrays.equals(before,after))throw new IOException("Self-dump changed owner/accounting");
            return after; // Delivery alone never satisfies the instrumentation helper/backtrace gate.
        }
        if (code == 9) {
            openEmpty();held.cleanClose();held=null;
            final var root=new File(getNoBackupFilesDir(),"owned-content-v1");
            final var current=new File(root,"current");
            final var g=OwnedContentJournal.decode(read(current,OwnedContentJournal.MAX_BYTES));
            final var legacy=OwnedContentJournal.encode(new OwnedContentJournal.Generation(
                    OwnedContentJournal.UNCAPPED_SERVICE,g.owner,g.process,g.kernel,g.sequence,g.state));
            // Only this generated synthetic diagnostic namespace is changed. No production mutation hook.
            final var fd=Os.open(current.getPath(),OsConstants.O_WRONLY|OsConstants.O_TRUNC|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
            try { int n=0;while(n<legacy.length){int written=Os.write(fd,legacy,n,legacy.length-n);if(written<=0)throw new IOException("Short legacy write");n+=written;}Os.fsync(fd); }
            finally { Os.close(fd); }
            final var directory=Os.open(root.getPath(),OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
            try { Os.fsync(directory); } finally { Os.close(directory); }
            held=AndroidOwnedContentFiles.open(this);
            if(!held.status().recoveryBlocked||!Arrays.equals(legacy,read(current,OwnedContentJournal.MAX_BYTES)))
                throw new IOException("Uncapped CLEAN acquired authority");
            try { held.operation();throw new IOException("Legacy replacement admitted"); }
            catch(OwnedContentLedger.Refused refusal){if(refusal.reason!=OwnedContentLedger.Reason.RECOVERY_BLOCKED)throw refusal;}
            return new long[]{Process.myPid(),held.status().pendingBytes,1};
        }
        if (code == 10) {
            final var root=new File(getNoBackupFilesDir(),"owned-content-v1");
            if(held!=null||root.exists())throw new IOException("Fresh namespace required");
            boolean refused=false;
            try { OwnedContentFdGuard.initializeStorageProcess(); }
            catch(IOException expected){refused=true;}
            if(!refused)throw new IOException("Repeated guard initialization admitted");
            try { AndroidOwnedContentFiles.open(this);throw new AssertionError("Lost guard admitted store"); }
            catch(IOException expected){if(!"Storage FD guard not admitted".equals(expected.getMessage()))throw expected;}
            if(root.exists())throw new IOException("Guard failure created namespace");
            return new long[]{Process.myPid(),1,0};
        }
        throw new IOException("Unknown diagnostic command");
    }
    private void openEmpty() throws IOException {
        if(held!=null)throw new IOException("Already owns a store");
        held=AndroidOwnedContentFiles.open(this);
        if(held.status().allocations!=1||held.status().pendingBytes!=OwnedContentJournal.CAPACITY||held.status().recoveryBlocked)
            throw new IOException("Requires exact empty admitted store");
    }
    private File payload(long id) { return new File(new File(getNoBackupFilesDir(),"owned-content-v1"),
            "p-"+String.format(java.util.Locale.ROOT,"%016x",id)); }
    /** Four owner-local synthetic observations; no Reader, bytes, pathname or FD crosses Binder. */
    private long[] readerObservation(int code) throws Exception {
        requireReaderCell(); openReaderEmpty();
        final var source = readerBytes(code == 12 ? OwnedContentStore.READ_CHUNK_LIMIT + 17 : 4097);
        final var action = held.operation();
        final var allocation = held.reserve(action, OwnedContentLedger.Kind.SOURCE_RASTER, source.length);
        try (final var output = held.writer(allocation)) { output.write(source, 0, source.length); }
        final var sealed = readerEntry(allocation.id);
        requireReader(sealed.actual == source.length && sealed.charged == source.length
                && (sealed.flags & 2) != 0 && Arrays.equals(sealed.digest, OwnedContentJournal.sha256().digest(source)),
                "Actual force/close/seal not observed");
        readerState(allocation, payload(allocation.id), source.length, 0, false);
        OwnedContentLedger.Allocation sibling = null;
        if (code == 15) {
            // Reserve a second complete copy BEFORE corruption. Its generated path is never uncharged.
            sibling = held.reserve(held.operation(), OwnedContentLedger.Kind.SOURCE_RASTER, source.length);
        }
        final long charged = OwnedContentJournal.WORKER_CAPACITY + source.length * (code == 15 ? 2L : 1L);
        final var reader = held.reader(allocation, action);
        readerState(allocation, payload(allocation.id), charged - OwnedContentJournal.WORKER_CAPACITY, 1, false);
        final long[] facts = new long[20];
        facts[0] = code; facts[1] = Process.myPid(); facts[2] = Process.myTid();
        facts[3] = source.length; facts[4] = charged; facts[5] = 1; facts[6] = 1;
        final var hash = java.nio.ByteBuffer.wrap(OwnedContentJournal.sha256().digest(source));
        for (int i = 0; i < 4; i++) facts[16 + i] = hash.getLong();
        if (code == 12) {
            // Invalid requests cannot consume a byte; this does not fabricate an adapter I/O failure.
            expectReadArgument(() -> reader.read(1, 1));
            expectReadArgument(() -> reader.read(0, 0));
            expectReadArgument(() -> reader.read(0, OwnedContentStore.READ_CHUNK_LIMIT + 1));
            requireReader(reader.offset() == 0, "Invalid request consumed bytes");
            consumeReader(reader, source, true);
            final var receipt = reader.finish();
            readerReceipt(receipt, sealed, action, source);
            readerState(allocation, payload(allocation.id), source.length, 0, false);
            facts[7] = 1; // Receipt exists only after actual Reader.finish EOF/close path.
            // Returned arrays and digest copies cannot alter the owned bytes or another read.
            try (final var reopened = held.reader(allocation, held.operation())) {
                consumeReader(reopened, source, false); readerReceipt(reopened.finish(), sealed, null, source);
            }
            final var emptyAction = held.operation();
            final var empty = held.reserve(emptyAction, OwnedContentLedger.Kind.SOURCE_RASTER, 1);
            try (final var output = held.writer(empty)) { output.write(new byte[0], 0, 0); }
            final var emptySealed = readerEntry(empty.id);
            try (final var input = held.reader(empty, emptyAction)) {
                requireReader(input.read(0, 1).length == 0 && input.offset() == 0, "Empty source advanced");
                readerState(empty, payload(empty.id), source.length, 1, false);
                readerReceipt(input.finish(), emptySealed, emptyAction, new byte[0]);
            }
            readerState(empty, payload(empty.id), source.length, 0, false);
            held.discard(empty); held.cleanup(empty);
            held.discard(allocation); held.cleanup(allocation);
            requireReader(!payload(empty.id).exists() && !payload(allocation.id).exists(), "Actual cleanup not observed");
            fillReaderFinal(facts, 0, 0, 1);
            held.cleanClose(); held = null;
            return facts;
        }
        if (code == 13) {
            requireReader(Arrays.equals(Arrays.copyOf(source, 3), reader.read(0, 3)), "Initial copied read differs");
            held.cancel(action);
            expectReaderRefusal(OwnedContentLedger.Reason.STALE, () -> reader.read(3, 1));
            expectReaderRefusal(OwnedContentLedger.Reason.BUSY, () -> held.cleanup(allocation));
            readerState(allocation, payload(allocation.id), source.length, 1, false);
            // finish refusal itself physically closes; check held state BEFORE calling it.
            expectReaderRefusal(OwnedContentLedger.Reason.STALE, reader::finish);
            readerState(allocation, payload(allocation.id), source.length, 0, false);
            reader.close();
            expectReaderIo(reader::finish);
            held.cleanup(allocation);
            requireReader(!payload(allocation.id).exists(), "Cancelled payload not physically removed");
            fillReaderFinal(facts, 1, 0, 1);
            held.cleanClose(); held = null;
            return facts;
        }
        if (code == 14) {
            // Actual private same-inode/same-length mutation; no reflected/injected I/O error.
            mutateReaderPayload(payload(allocation.id), sealed, source);
            final var changed = source.clone(); changed[0] ^= 1;
            consumeReader(reader, changed, false);
            expectReaderIoMessage("Owned read digest changed", reader::finish); // Stat/length still agree.
            readerState(allocation, payload(allocation.id), source.length, 0, true);
            expectReaderRefusal(OwnedContentLedger.Reason.RECOVERY_BLOCKED, held::operation);
            expectReaderRefusal(OwnedContentLedger.Reason.RECOVERY_BLOCKED, () -> held.cleanup(allocation));
            fillReaderFinal(facts, 1, 0, 0);
            return facts;
        }
        requireReader(sibling != null, "Missing reserved diagnostic copy");
        requireReader(Arrays.equals(Arrays.copyOf(source, 3), reader.read(0, 3)), "Initial named read differs");
        final var original = payload(allocation.id); final var moved = payload(sibling.id);
        requireReader(!moved.exists(), "Generated sibling unexpectedly exists");
        Os.rename(original.getPath(), moved.getPath());
        // This deliberate corruption uses only the two generated, precharged allocation paths.
        createReaderReplacement(original, source);
        forceReaderDirectory();
        final var replacement = Os.lstat(original.getPath()); final var retained = Os.lstat(moved.getPath());
        requireReader(retained.st_dev == sealed.device && retained.st_ino == sealed.inode
                && retained.st_size == source.length && replacement.st_size == source.length
                && (replacement.st_dev != sealed.device || replacement.st_ino != sealed.inode), "Actual rename/inode divergence absent");
        expectReaderIoMessage("Owned identity changed", () -> reader.read(3, 1));
        requireReader(reader.offset() == 3, "Identity refusal consumed bytes");
        readerState(allocation, moved, 2L * source.length, 1, true);
        requireReader(OwnedContentFdGuardDiagnostic.descriptors(original).length == 0, "Replacement has a live descriptor");
        reader.close();
        readerState(allocation, moved, 2L * source.length, 0, true);
        requireReader(held.usage(sibling).chargedBytes == source.length, "Diagnostic copy charge released");
        expectReaderRefusal(OwnedContentLedger.Reason.RECOVERY_BLOCKED, held::operation);
        expectReaderRefusal(OwnedContentLedger.Reason.RECOVERY_BLOCKED, () -> held.cleanup(allocation));
        expectReaderIo(reader::finish);
        fillReaderFinal(facts, 1, 1, 0);
        return facts;
    }
    private void fillReaderFinal(long[] facts, long refused, long secondCopy, long cleanCloseSelected) throws IOException {
        final var status = held.status();
        facts[8] = readerJournal().version; facts[9] = status.scopes;
        facts[10] = readerPayloadDescriptors();
        requireReader(facts[10] == 0, "Final owned payload descriptor not retired");
        facts[11] = status.pendingBytes; facts[12] = status.recoveryBlocked ? 1 : 0;
        facts[13] = refused; facts[14] = secondCopy; facts[15] = cleanCloseSelected;
    }
    private void openReaderEmpty() throws IOException {
        if (held != null) throw new IOException("Already owns a Reader store");
        held = AndroidOwnedContentFiles.open(this);
        final var status = held.status(); final var journal = readerJournal();
        requireReader(status.allocations == 1 && status.pendingBytes == OwnedContentJournal.WORKER_CAPACITY
                && status.keptBytes == 0 && status.scopes == 0 && !status.recoveryBlocked && !status.ownerLost
                && journal.state.entries.size() == 1 && journal.state.actors.isEmpty()
                && readerPayloadDescriptors() == 0, "Requires exact empty admitted current-v4 Reader store");
    }
    private int readerPayloadDescriptors() throws IOException {
        final String prefix = new File(getNoBackupFilesDir(), "owned-content-v1").getCanonicalPath() + "/p-";
        int visited = 0, count = 0;
        try (final var paths = java.nio.file.Files.newDirectoryStream(new File("/proc/self/fd").toPath())) {
            for (final var path : paths) {
                requireReader(++visited <= 4096, "Reader descriptor observation exceeds bound");
                final String target;
                try { target = Os.readlink(path.toString()); }
                catch (android.system.ErrnoException absent) {
                    if (absent.errno == OsConstants.ENOENT) continue;
                    throw new IOException(absent);
                }
                requireReader(target.length() <= 4096, "Reader descriptor path observation exceeds bound");
                if (target.startsWith(prefix)) count++;
            }
        }
        return count;
    }
    private void requireReaderCell() throws Exception {
        requireReader(android.os.Build.VERSION.SDK_INT == 36 && Process.is64Bit()
                && Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("x86_64")
                && Os.sysconf(OsConstants._SC_PAGESIZE) == 4096
                && "crypto.crab.app.purl.ownedrecovery".equals(getPackageName())
                && (getPackageName() + ":owned_content").equals(android.app.Application.getProcessName()), "Unexpected Reader diagnostic cell");
        OwnedContentFdGuard.requireAdmitted();
        final var cap = OwnedContentFdGuardDiagnostic.snapshot();
        requireReader(cap.length == 8 && cap[0] == Process.myPid() && cap[1] == Process.myTid()
                && cap[3] == 1024 && cap[4] == 1024 && cap[5] == 0 && cap[6] == 0 && cap[7] == 0, "Unconfined Reader owner");
    }
    private OwnedContentJournal.Generation readerJournal() throws IOException {
        final var g = OwnedContentJournal.decode(read(new File(new File(getNoBackupFilesDir(), "owned-content-v1"), "current"), OwnedContentJournal.WORKER_MAX_BYTES));
        requireReader(g.version == OwnedContentJournal.WORKER_SERVICE && g.kernel.pid == Process.myPid()
                && g.kernel.startTicks > 0 && g.state.worker == null && g.sequence > 0, "Not exact current Reader journal");
        final String bootText = new String(proc("/proc/sys/kernel/random/boot_id", 64), java.nio.charset.StandardCharsets.US_ASCII).trim();
        final var boot = java.util.UUID.fromString(bootText);
        final String stat = new String(proc("/proc/self/stat", 8192), java.nio.charset.StandardCharsets.US_ASCII).trim();
        final int opening = stat.indexOf('('), closing = stat.lastIndexOf(") ");
        requireReader(opening >= 2 && closing > opening && Long.parseLong(stat.substring(0, opening).trim()) == Process.myPid(), "Unknown actual Reader PID");
        final long ticks = Long.parseLong(stat.substring(closing + 2).split(" +")[19]);
        requireReader(boot.toString().equals(bootText) && boot.version() == 4 && boot.variant() == 2
                && boot.equals(g.kernel.boot) && ticks == g.kernel.startTicks && g.sequence >= readerSequence
                && (readerOwner == null || readerOwner.equals(g.owner)), "Reader owner/sequence changed");
        readerOwner = g.owner; readerSequence = g.sequence;
        return g;
    }
    private OwnedContentJournal.Entry readerEntry(long id) throws IOException {
        for (final var e : readerJournal().state.entries) if (e.id == id) return e;
        throw new IOException("Missing exact Reader allocation");
    }
    private void readerState(OwnedContentLedger.Allocation a, File descriptorPath, long chargedPayloads, int readers, boolean blocked) throws IOException {
        final var status = held.status(); final var journal = readerJournal();
        requireReader(status.pendingBytes == OwnedContentJournal.WORKER_CAPACITY + chargedPayloads && status.keptBytes == 0
                && status.scopes == readers && status.recoveryBlocked == blocked && journal.state.actors.size() == readers,
                "Reader accounting/actor transition differs");
        for (final var actor : journal.state.actors)
            requireReader(actor.allocation == a.id && actor.role == OwnedContentLedger.Role.READER.ordinal()
                    && actor.thread == Thread.currentThread().getId(), "Unexpected durable Reader actor");
        final var descriptors = OwnedContentFdGuardDiagnostic.descriptors(descriptorPath);
        requireReader(descriptors.length == readers, "Actual Reader descriptors differ from durable actors");
        for (final long fd : descriptors) requireReader(fd >= 0 && fd < 1024, "Reader descriptor escaped cap");
    }
    private void readerReceipt(OwnedContentStore.ReadReceipt receipt, OwnedContentJournal.Entry source,
            OwnedContentLedger.Operation action, byte[] bytes) throws IOException {
        final var journal = readerJournal();
        requireReader(receipt.allocationId() == source.id && receipt.sourceOperation() == source.operation
                && receipt.sourceGeneration() == source.generation && receipt.ownerEpoch().equals(journal.owner)
                && receipt.length() == bytes.length && Arrays.equals(receipt.sha256(), OwnedContentJournal.sha256().digest(bytes)), "Returned-byte receipt differs");
        if (action != null) requireReader(receipt.actionId() == action.id && receipt.actionGeneration() == action.generation, "Receipt action differs");
        final var copy = receipt.sha256(); copy[0] ^= 1;
        requireReader(Arrays.equals(receipt.sha256(), OwnedContentJournal.sha256().digest(bytes)), "Receipt digest aliases");
        receipt.checkCurrent();
    }
    private static byte[] readerBytes(int length) {
        final var bytes = new byte[length]; for (int i = 0; i < length; i++) bytes[i] = (byte) ((i * 31 + (i >>> 8) + 17) & 255);
        return bytes;
    }
    private static void consumeReader(OwnedContentStore.Reader reader, byte[] expected, boolean mutateCopy) throws IOException {
        int turn = 0;
        while (reader.offset() < expected.length) {
            final int offset = (int) reader.offset(); final int maximum = turn++ % 2 == 0 ? OwnedContentStore.READ_CHUNK_LIMIT : 7;
            final var chunk = reader.read(offset, maximum);
            requireReader(chunk.length > 0 && chunk.length <= maximum && offset + chunk.length <= expected.length, "Copied read bound differs");
            for (int i = 0; i < chunk.length; i++) requireReader(chunk[i] == expected[offset + i], "Actual copied bytes differ");
            requireReader(reader.offset() == offset + chunk.length, "Nonmonotonic read offset");
            if (mutateCopy) chunk[0] ^= 1;
        }
    }
    private static void mutateReaderPayload(File file, OwnedContentJournal.Entry sealed, byte[] expected) throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 27) throw new IOException("Unsupported atomic descriptor API");
        final var descriptor = Os.open(file.getPath(), OsConstants.O_WRONLY | OsConstants.O_CLOEXEC | OsConstants.O_NOFOLLOW, 0);
        try {
            final var stat = Os.fstat(descriptor);
            requireReader(stat.st_dev == sealed.device && stat.st_ino == sealed.inode && stat.st_size == expected.length, "Mutation source changed");
            requireReader(Os.write(descriptor, new byte[]{(byte) (expected[0] ^ 1)}, 0, 1) == 1, "Short controlled mutation");
            Os.fsync(descriptor);
        } finally { Os.close(descriptor); }
        final var after = Os.lstat(file.getPath());
        requireReader(after.st_dev == sealed.device && after.st_ino == sealed.inode && after.st_size == expected.length, "Mutation changed identity/length");
    }
    private static void createReaderReplacement(File file, byte[] bytes) throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 27) throw new IOException("Unsupported atomic descriptor API");
        final var descriptor = Os.open(file.getPath(), OsConstants.O_WRONLY | OsConstants.O_CREAT | OsConstants.O_EXCL
                | OsConstants.O_CLOEXEC | OsConstants.O_NOFOLLOW, 0600);
        try {
            int offset = 0; while (offset < bytes.length) { final int count = Os.write(descriptor, bytes, offset, bytes.length - offset);
                requireReader(count > 0 && count <= bytes.length - offset, "Replacement write bound"); offset += count; }
            Os.fsync(descriptor);
        } finally { Os.close(descriptor); }
    }
    private void forceReaderDirectory() throws Exception {
        if (android.os.Build.VERSION.SDK_INT < 27) throw new IOException("Unsupported atomic descriptor API");
        final var descriptor = Os.open(new File(getNoBackupFilesDir(), "owned-content-v1").getPath(),
                OsConstants.O_RDONLY | OsConstants.O_CLOEXEC | OsConstants.O_NOFOLLOW, 0);
        try { Os.fsync(descriptor); } finally { Os.close(descriptor); }
    }
    private static void requireReader(boolean condition, String message) throws IOException { if (!condition) throw new IOException(message); }
    private interface ReaderAction { void run() throws Exception; }
    private static void expectReaderRefusal(OwnedContentLedger.Reason reason, ReaderAction action) throws Exception {
        try { action.run(); } catch (OwnedContentLedger.Refused refused) { if (refused.reason == reason) return; throw refused; }
        throw new IOException("Expected Reader refusal " + reason);
    }
    private static void expectReaderIo(ReaderAction action) throws Exception {
        try { action.run(); } catch (IOException expected) { return; }
        throw new IOException("Expected actual Reader integrity/terminal refusal");
    }
    private static void expectReaderIoMessage(String message, ReaderAction action) throws Exception {
        try { action.run(); } catch (IOException expected) {
            if (message.equals(expected.getMessage())) return;
            throw new IOException("Different Reader failure than selected discriminator", expected);
        }
        throw new IOException("Expected exact Reader integrity refusal: " + message);
    }
    private static void expectReadArgument(ReaderAction action) throws Exception {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new IOException("Expected monotonic/bounded Reader argument refusal");
    }
    @Override public void onDestroy() {
        // Never fabricate handle retirement on service callback. Tests explicitly close or kill this owner.
        worker.shutdown();super.onDestroy();
    }
    /** Read-only actual service-incarnation/FD observation for a single synthetic client reservation. */
    private long[] clientOwnerObservation() throws IOException {
        final var root = new File(getNoBackupFilesDir(),"owned-content-v1").getCanonicalFile();
        final var g = OwnedContentJournal.decode(read(new File(root,"current"),OwnedContentJournal.MAX_BYTES));
        final String bootText = new String(proc("/proc/sys/kernel/random/boot_id",64),java.nio.charset.StandardCharsets.US_ASCII).trim();
        final java.util.UUID boot;
        final long ticks;
        try {
            boot=java.util.UUID.fromString(bootText);
            if(!boot.toString().equals(bootText)||boot.version()!=4||boot.variant()!=2)throw new IllegalArgumentException();
            final String stat=new String(proc("/proc/self/stat",8192),java.nio.charset.StandardCharsets.US_ASCII).trim();
            final int opening=stat.indexOf('('),closing=stat.lastIndexOf(") ");
            if(opening<2||closing<=opening||Long.parseLong(stat.substring(0,opening).trim())!=Process.myPid())throw new IllegalArgumentException();
            ticks=Long.parseLong(stat.substring(closing+2).split(" +")[19]);if(ticks<=0)throw new IllegalArgumentException();
        }catch(IllegalArgumentException|IndexOutOfBoundsException failure){throw new IOException("Unknown actual service incarnation",failure);}
        if(g.version!=OwnedContentJournal.CAPPED_SERVICE||g.kernel.pid!=Process.myPid()||g.kernel.startTicks!=ticks||!g.kernel.boot.equals(boot)
                ||g.state.entries.size()!=2||g.state.flags!=1)throw new IOException("Not the same live service owner");
        OwnedContentJournal.Entry payload=null;long pending=0,kept=0;
        for(final var e:g.state.entries){
            if((e.flags&4)!=0)kept+=e.charged;else pending+=e.charged;
            if((e.flags&256)==0){if(payload!=null)throw new IOException("Multiple client allocations");payload=e;}
        }
        if(payload==null||payload.kind!=OwnedContentLedger.Kind.RECEIVED_BYTES.ordinal()||kept!=0)
            throw new IOException("Unexpected client fixture");
        int descriptors=0,count=0;
        try(final var paths=java.nio.file.Files.newDirectoryStream(new File("/proc/self/fd").toPath())){
            for(final var path:paths){
                if(++count>4096)throw new IOException("FD observation exceeds bound");
                final String target;
                try{target=Os.readlink(path.toString());}
                catch(android.system.ErrnoException failure){if(failure.errno==OsConstants.ENOENT)continue;throw new IOException(failure);}
                if(target.length()>4096)throw new IOException("FD target exceeds bound");
                if(target.startsWith(root.getPath()+"/p-"))descriptors++;
            }
        }
        return new long[]{Process.myPid(),ticks,boot.getMostSignificantBits(),boot.getLeastSignificantBits(),
                descriptors,g.sequence,payload.id,payload.device,payload.inode,payload.charged,payload.actual,
                payload.flags,g.state.actors.size(),pending,kept,0};
    }
    private static byte[] proc(String path,int maximum)throws IOException{
        try(final var input=new java.io.FileInputStream(path)){
            final var bytes=new byte[maximum+1];int count=0;
            while(count<bytes.length){final int n=input.read(bytes,count,bytes.length-count);if(n<0)break;if(n==0)throw new IOException("Unknown proc read");count+=n;}
            if(count==0||count>maximum)throw new IOException("Unknown proc bound");return Arrays.copyOf(bytes,count);
        }
    }
    private long[] receipt() throws IOException {
        final var root = new File(getNoBackupFilesDir(),"owned-content-v1");
        final var g = OwnedContentJournal.decode(read(new File(root,"current"),OwnedContentJournal.MAX_BYTES));
        if (g.version != OwnedContentJournal.CAPPED_SERVICE || g.state.entries.size() > 4) throw new IOException("Unexpected fixture inventory");
        final var values = new ArrayList<Long>();
        values.add((long)Process.myPid()); values.add(g.kernel.boot.getMostSignificantBits());
        values.add(g.kernel.boot.getLeastSignificantBits()); values.add(g.kernel.pid); values.add(g.kernel.startTicks);
        values.add((long)g.state.actors.size());
        long charged=0, kept=0; for(final var e:g.state.entries) { if((e.flags&4)!=0)kept+=e.charged;else charged+=e.charged; }
        values.add(charged); values.add(kept);
        for(final var e:g.state.entries) if((e.flags&4)!=0) {
            final var f = new File(root,"p-"+String.format(java.util.Locale.ROOT,"%016x",e.id));
            try {
                final var st=Os.lstat(f.getPath());
                if(st.st_dev!=e.device || st.st_ino!=e.inode || st.st_size!=e.actual)throw new IOException("Changed retained identity");
                final var digest=OwnedContentJournal.sha256().digest(read(f,32));
                if(!Arrays.equals(digest,e.digest))throw new IOException("Changed retained bytes");
                values.add(e.id);values.add(e.group);values.add(e.device);values.add(e.inode);values.add(e.actual);
                final var buffer=java.nio.ByteBuffer.wrap(digest); for(int i=0;i<4;i++)values.add(buffer.getLong());
            }catch(android.system.ErrnoException failure){throw new IOException(failure);}
        }
        if(values.size()!=26)throw new IOException("Expected exact two-member accounting group");
        final var result=new long[values.size()];for(int i=0;i<result.length;i++)result[i]=values.get(i);
        Log.i("PurlOwnedRecovery","receipt="+Arrays.toString(result)+" syntheticAccounting=true publication=false");
        return result;
    }
    private static byte[] read(File file,int maximum)throws IOException {
        if(android.os.Build.VERSION.SDK_INT<27)throw new IOException("Unsupported atomic descriptor API");
        java.io.FileDescriptor fd=null;
        try {
            fd=Os.open(file.getPath(),OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
            final var st=Os.fstat(fd);
            if(!OsConstants.S_ISREG(st.st_mode)||st.st_uid!=Process.myUid()||st.st_nlink!=1
                    ||st.st_size<0||st.st_size>maximum)throw new IOException("Unknown fixture file");
            final var bytes=new byte[(int)st.st_size];int position=0;
            while(position<bytes.length){final int n=Os.read(fd,bytes,position,bytes.length-position);if(n<=0)throw new IOException("Truncated");position+=n;}
            return bytes;
        }catch(android.system.ErrnoException failure){throw new IOException(failure);}
        finally{if(fd!=null)try{Os.close(fd);}catch(android.system.ErrnoException failure){throw new IOException(failure);}}
    }
}
