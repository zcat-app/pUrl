package crypto.crab.app.purl.live;

import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import static crypto.crab.app.purl.live.OwnedTransferService.*;

/** One original incoming binding's storage-only producer. Not a native Sink or transport receipt. */
final class OwnedInboundStorageAdapter {
    private final IBinder endpoint,token;
    final UUID owner,incarnation;
    final Job job;
    final deliverycore.Client originalClient;
    final long workspaceOwner;
    final long storagePid,storageStartTicks,storageUid,transferPid,transferStartTicks,transferUid;
    private final byte[] frame;
    private long sequence,declared=-1,offset;
    private final Attempts attempts=new Attempts();
    private boolean abortAttempted;
    private static final IOException REFUSED=new IOException("Incoming storage fenced or producer allowance exhausted");
    /** The original adapter's precharged metadata attempts, not a new owner or quota receipt. */
    static final class Attempts {
        static final int CONTROL=0,ACTIVE=1,DRAINED=2,ABORTED=3,FAILED=4;
        private int remaining=32,phase=CONTROL;
        private boolean accepted,retired,prepared;
        private long preparedOffset;
        private int preparedCount;
        boolean prepared(){return prepared;}
        boolean prepare(long offset,int count){if(phase!=ACTIVE || prepared || !take())return false;prepared=true;preparedOffset=offset;preparedCount=count;return true;}
        boolean consume(long offset,int count){if(!prepared || preparedOffset!=offset || preparedCount!=count)return false;prepared=false;return true;}
        boolean take() {if(remaining==0)return false;remaining--;return true;}
        void accepted(long length) {
            if(accepted || phase!=CONTROL || length<0 || length>LiveFilePolicy.MAX_BYTES)throw new IllegalStateException("Acceptance already consumed");
            accepted=true;remaining+=(int)((length+STORAGE_CHUNK-1)/STORAGE_CHUNK);phase=ACTIVE;retired=false;
        }
        void terminal(int next) {if(next<DRAINED || next>FAILED)throw new IllegalArgumentException("Terminal phase required");prepared=false;if(phase!=next){phase=next;retired=false;}}
        void observed(int state) {if(phase>=DRAINED && (state&4)!=0 && (phase!=DRAINED || state==7))retired=true;}
        boolean retired() {return retired;}
    }
    private volatile boolean fenced;
    private volatile deliverycore.ReceiveOperation capturedReceive;
    private OwnedReceiveRouteLease.Remote capturedRoute;
    private StorageReceipt receipt;
    private boolean drained;
    OwnedInboundStorageAdapter(IBinder endpoint,IBinder token,UUID owner,Job job,UUID incarnation,long storagePid,long storageStartTicks,long storageUid,
            long transferPid,long transferStartTicks,long transferUid,deliverycore.Client originalClient,long workspaceOwner) throws IOException {
        if(endpoint==null || token==null || !Job.uuid(owner) || !Job.uuid(incarnation) || job==null || !job.incoming
                || storagePid<=0 || storagePid==Process.myPid() || storageStartTicks<=0 || storageUid!=Process.myUid()
                || transferPid!=Process.myPid() || transferStartTicks<=0 || transferUid!=Process.myUid() || originalClient==null || workspaceOwner<=0)throw new IOException("Original incoming storage grant absent");
        this.endpoint=endpoint;this.token=token;this.owner=owner;this.job=job;this.incarnation=incarnation;this.storagePid=storagePid;this.storageStartTicks=storageStartTicks;this.storageUid=storageUid;
        this.transferPid=transferPid;this.transferStartTicks=transferStartTicks;this.transferUid=transferUid;
        this.originalClient=originalClient;this.workspaceOwner=workspaceOwner;
        frame=new byte[STORAGE_CHUNK]; // Original storage owner durably precharged this fixed array before PREPARE.
    }
    void fence() {fenced=true;} // No blocking lock, replacement, buffer/quota release or native-retirement fact.
    /** The private facade hands back only its exact retained native result, even on a fence race. */
    void bindCapturedReceive(deliverycore.ReceiveOperation original) throws IOException {
        if(original==null)throw new IOException("Original Receive absent");
        synchronized(this) {
            if(capturedReceive!=null)throw new IOException("Original Receive already bound");
            capturedReceive=original;
        }
        if(fenced){cancelCapturedReceive();throw REFUSED;}
    }
    void cancelCapturedReceive() {
        final var original=capturedReceive;
        if(original!=null)try {original.cancel();}catch(RuntimeException | LinkageError unknown) { /* No retirement fact. */ }
    }
    void bindRoute(OwnedReceiveRouteLease.Remote route) throws IOException {
        if(route==null)return;
        synchronized(this) {
            if(capturedRoute!=null || route.job!=job || originalClient.routeMode()!=1)throw REFUSED;
            capturedRoute=route;
        }
        if(fenced)throw REFUSED;
    }
    /** No caller-supplied retirement flag: recheck the exact original native object and physical receipt. */
    synchronized void retireReceiveRoute(deliverycore.ReceiveOperation original,StorageReceipt exact) throws IOException {
        current();
        if(original==null || original!=capturedReceive || !original.retired() || original.sinkGeneration()!=job.generation
                || original.id()<=0 || exact==null || exact!=receipt || !drained || !attempts.retired())throw REFUSED;
        if(capturedRoute!=null && !capturedRoute.retireAfterReceipt())throw REFUSED;
        current(); // Original D4/parent fence still applies after transport handoff.
    }
    synchronized void verifyPrepared() throws IOException {
        current();if(declared!=-1 || receipt!=null || drained)throw new IOException("Storage control already consumed");
        if(!attempts.take())throw REFUSED;final int state=observeAdmitted();if(state!=4)throw new IOException("Original prepared storage control absent");
    }
    synchronized boolean actorsRetired() throws IOException {
        if(fenced && !abortAttempted)attempts.terminal(Attempts.FAILED);
        if(attempts.retired())return true;
        if(!attempts.take())return false; // No Parcel/header/IPC or new refusal object after exhaustion.
        final int state=observeAdmitted();attempts.observed(state);return (state&4)!=0;
    }
    synchronized StorageReceipt currentReceipt() throws IOException {
        current();if(receipt==null)throw new IOException("Original storage receipt absent");return receipt;
    }
    private int observeAdmitted() throws IOException {
        if(sequence==Long.MAX_VALUE)throw new IOException("Storage sequence exhausted");
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            header(data,++sequence,STORAGE_OBSERVE);
            if(!endpoint.transact(1,data,reply,0) || reply.hasFileDescriptors() || reply.dataSize()!=20
                    || reply.readInt()!=STORAGE_MAGIC || reply.readInt()!=1)throw new IOException("Storage actor observation absent");
            int result=0;for(int i=0;i<3;i++){final int value=reply.readInt();if(value<0 || value>1)throw new IOException("Storage observation bounds");result|=value<<i;}
            return result;
        } catch(Exception | LinkageError failure){fence();attempts.terminal(Attempts.FAILED);throw new IOException("Storage actor observation failed",failure);}
        finally {data.recycle();reply.recycle();}
    }
    synchronized void accept(long length) throws IOException {
        current();if(declared!=-1 || length<0 || length>LiveFilePolicy.MAX_BYTES)throw new IOException("Storage offer bounds");
        call(STORAGE_ACCEPT,length,0,null,false);current();attempts.accepted(length);declared=length;
    }
    synchronized void write(long expectedOffset,byte[] bytes,int start,int count) throws IOException {
        if(bytes==null || start<0 || count>bytes.length || start>bytes.length-count)throw new IOException("Storage array bounds");
        prepareWrite(expectedOffset,count);
        System.arraycopy(bytes,start,frame,0,count);writePrepared(expectedOffset,count);
    }
    // JNI holds this original object's monitor through validation, SetByteArrayRegion and writePrepared.
    synchronized void prepareWrite(long expectedOffset,int count) throws IOException {
        current();if(declared<0 || receipt!=null || drained || count<1 || count>STORAGE_CHUNK || expectedOffset!=offset
                || count!=Math.min(STORAGE_CHUNK,declared-offset) || attempts.prepared())throw new IOException("Storage exact chunk bounds");
        if(!attempts.prepare(expectedOffset,count))throw REFUSED; // Before Java copy/fill or JNI SetByteArrayRegion.
    }
    synchronized void writePrepared(long expectedOffset,int count) throws IOException {
        current();if(offset!=expectedOffset || !attempts.consume(expectedOffset,count))throw REFUSED;
        Arrays.fill(frame,count,frame.length,(byte)0);
        call(STORAGE_WRITE,offset,count,null,true);current();offset+=count;
    }
    synchronized StorageReceipt finish(long length,byte[] digest) throws IOException {
        current();if(declared<0 || offset!=declared || length!=declared || digest==null || digest.length!=32 || receipt!=null || drained)
            throw new IOException("Storage finish bounds");
        receipt=call(STORAGE_FINISH,length,0,digest,false);current();return receipt;
    }
    synchronized void drain() throws IOException {
        current();if(receipt==null || drained)throw new IOException("Storage pending receipt absent");
        call(STORAGE_DRAIN,0,0,null,false);current();drained=true;attempts.terminal(Attempts.DRAINED); // Successful transport-free storage drain preserves pending decision.
    }
    synchronized void abort() throws IOException {
        fence();
        if(abortAttempted)return;abortAttempted=true;attempts.terminal(Attempts.ABORTED);
        if(!attempts.take())return; // Conservatively fenced; no acknowledgement/retirement is inferred.
        call(STORAGE_ABORT,0,0,null,true); // Explicit invalidation; never successful drain or quota release.
    }
    private StorageReceipt call(int command,long value,int count,byte[] digest,boolean admitted) throws IOException {
        if(!admitted && !attempts.take())throw REFUSED;
        if(sequence==Long.MAX_VALUE)throw REFUSED;
        final var data=Parcel.obtain();final var reply=Parcel.obtain();
        try {
            header(data,++sequence,command);
            if(command==STORAGE_ACCEPT)data.writeLong(value);
            else if(command==STORAGE_WRITE){data.writeLong(value);data.writeInt(count);data.writeByteArray(frame);}
            else if(command==STORAGE_FINISH){data.writeLong(value);data.writeByteArray(digest);}
            if(data.dataSize()>STORAGE_CHUNK+512 || !endpoint.transact(1,data,reply,0) || reply.hasFileDescriptors()
                    || reply.dataSize()!=(command==STORAGE_FINISH?124:8) || reply.readInt()!=STORAGE_MAGIC || reply.readInt()!=1)
                throw new IOException("Original storage inlet refused");
            if(command!=STORAGE_FINISH)return null;
            if(reply.readLong()!=owner.getMostSignificantBits() || reply.readLong()!=owner.getLeastSignificantBits()
                    || reply.readLong()!=job.job.getMostSignificantBits() || reply.readLong()!=job.job.getLeastSignificantBits()
                    || reply.readLong()!=incarnation.getMostSignificantBits() || reply.readLong()!=incarnation.getLeastSignificantBits())
                throw new IOException("Different original storage receipt");
            final long allocation=reply.readLong(),operation=reply.readLong(),generation=reply.readLong(),length=reply.readLong();
            final int position=reply.dataPosition();if(reply.readInt()!=32 || reply.dataAvail()!=32)throw new IOException("Storage digest bound");
            final var actual=new byte[32];reply.setDataPosition(position);reply.readByteArray(actual);
            if(reply.dataAvail()!=0 || allocation<=0 || operation!=job.operation || generation!=job.generation || length!=declared
                    || !java.security.MessageDigest.isEqual(actual,digest))throw new IOException("Storage receipt mismatch");
            current();return new StorageReceipt(owner,job.job,incarnation,allocation,operation,generation,length,actual);
        } catch(Exception | LinkageError failure) {fence();attempts.terminal(Attempts.FAILED);throw new IOException("Incoming storage transaction failed",failure);}
        finally {data.recycle();reply.recycle();}
    }
    private void header(Parcel out,long request,int command) {
        out.writeInt(STORAGE_MAGIC);out.writeInt(1);out.writeStrongBinder(token);
        uuid(out,owner);uuid(out,job.job);uuid(out,job.boot);uuid(out,incarnation);
        out.writeLong(job.worker);out.writeLong(job.operation);out.writeLong(job.generation);out.writeInt(1);
        out.writeLong(request);out.writeInt(command);
    }
    private static void uuid(Parcel out,UUID value) {out.writeLong(value.getMostSignificantBits());out.writeLong(value.getLeastSignificantBits());}
    private void current() throws IOException {
        if(fenced || !endpoint.isBinderAlive() || !token.isBinderAlive() || storagePid==Process.myPid())
            throw REFUSED;
    }
    static final class StorageReceipt {
        final UUID owner,job,incarnation;
        final long allocation,operation,generation,length;
        private final byte[] hash;
        private StorageReceipt(UUID owner,UUID job,UUID incarnation,long allocation,long operation,long generation,long length,byte[] hash) {
            this.owner=owner;this.job=job;this.incarnation=incarnation;this.allocation=allocation;this.operation=operation;
            this.generation=generation;this.length=length;this.hash=hash.clone();
        }
        byte[] sha256() {return hash.clone();}
    }
}
