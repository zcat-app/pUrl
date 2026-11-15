package crypto.crab.app.purl.model;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import static crypto.crab.app.purl.live.OwnedTransferService.*;

/** Original IncomingIntent's private storage inlet. No native transport/scanner/publication receipt. */
final class OwnedInboundStorageEndpoint extends Binder {
    final UUID ownerEpoch;
    final IBinder token;
    private final OwnedContentStore store;
    private final OwnedContentLedger.Operation action;
    private final OwnedContentLedger.InboundReservation reservation;
    private final OwnedTransferBinding binding;
    private final OwnedContentJournal.Worker original;
    private final Executor worker;
    private final long maximum;
    private final Thread ownerThread=Thread.currentThread();
    private final Semaphore admission=new Semaphore(1);
    private final byte[] ingress,finishHash;
    private volatile boolean fenced;
    private long sequence,metadata=32768;
    private volatile long declared=-1;
    private OwnedContentStore.InboundWriter writer;
    private OwnedContentStore.InboundReceipt receipt;
    private boolean drained;

    static OwnedInboundStorageEndpoint create(OwnedContentStore store,OwnedContentLedger.Operation action,
            OwnedContentLedger.InboundReservation reservation,OwnedTransferBinding binding,Executor worker) {
        return create(store,action,reservation,binding,worker,16L*1024*1024);
    }
    static OwnedInboundStorageEndpoint create(OwnedContentStore store,OwnedContentLedger.Operation action,
            OwnedContentLedger.InboundReservation reservation,OwnedTransferBinding binding,Executor worker,long maximum) {
        if(maximum<0 || maximum>crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES)throw new IllegalArgumentException("Invalid original receive limit");
        store.reserveInboundStorageProfile(reservation.worker); // Before Binder/token/arrays/endpoint producers.
        return new OwnedInboundStorageEndpoint(store,action,reservation,binding,worker,maximum);
    }
    private OwnedInboundStorageEndpoint(OwnedContentStore store,OwnedContentLedger.Operation action,
            OwnedContentLedger.InboundReservation reservation,OwnedTransferBinding binding,Executor worker,long maximum) {
        this.maximum=maximum;this.store=store;this.action=action;this.reservation=reservation;this.binding=binding;this.worker=worker;
        original=store.incomingControlWorker(reservation.worker);ownerEpoch=store.incomingOwnerEpoch();
        if(original.operation!=action.id || original.generation!=action.generation || !binding.matches(original))
            throw new IllegalArgumentException("Different original incoming owner");
        token=new Binder();ingress=new byte[STORAGE_CHUNK];finishHash=new byte[32];
    }
    void fence() {fenced=true;} // No monitor/I/O wait and no quota or actor-retirement inference.

    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags) {
        if(code!=1 || reply==null || !OwnedContentService.synchronousFlags(flags) || data.hasFileDescriptors()
                || Binder.getCallingUid()!=Process.myUid() || !binding.incomingCaller(Binder.getCallingPid())
                || data.dataSize()>STORAGE_CHUNK+512 || !admission.tryAcquire())return false;
        try {
            if(metadata<1024)return false;metadata-=1024; // Before parsed objects/task/reply producers; never refunded.
            if(data.dataAvail()<112 || data.readInt()!=STORAGE_MAGIC || data.readInt()!=1 || data.readStrongBinder()!=token
                    || !uuid(data,ownerEpoch) || !uuid(data,original.job) || !uuid(data,original.boot)
                    || !uuid(data,original.incarnation) || data.readLong()!=original.id
                    || data.readLong()!=original.operation || data.readLong()!=original.generation || data.readInt()!=1)return false;
            final long request=data.readLong();final int command=data.readInt();
            if(sequence==Long.MAX_VALUE || request!=sequence+1 || command<STORAGE_ACCEPT || command>STORAGE_OBSERVE)return false;
            final long value;final int count;
            if(command==STORAGE_ACCEPT) {if(data.dataAvail()!=8)return false;value=data.readLong();count=0;}
            else if(command==STORAGE_WRITE) {
                if(declared<0 || data.dataAvail()!=STORAGE_CHUNK+16)return false;
                value=data.readLong();count=data.readInt();final int position=data.dataPosition();
                if(count<1 || count>STORAGE_CHUNK || data.readInt()!=STORAGE_CHUNK)return false;
                data.setDataPosition(position);data.readByteArray(ingress);
                for(int i=count;i<ingress.length;i++)if(ingress[i]!=0)return false;
            } else if(command==STORAGE_FINISH) {
                if(data.dataAvail()!=44)return false;value=data.readLong();count=0;final int position=data.dataPosition();
                if(data.readInt()!=32)return false;data.setDataPosition(position);data.readByteArray(finishHash);
            } else {if(data.dataAvail()!=0)return false;value=0;count=0;}
            if(data.dataAvail()!=0 || fenced && command!=STORAGE_ABORT && command!=STORAGE_OBSERVE)return false;
            sequence=request;if(command==STORAGE_ABORT)fence();
            final var task=new FutureTask<Void>(() -> {execute(command,value,count,reply);return null;});
            worker.execute(task);
            boolean interrupted=false;
            try {for(;;)try{task.get();break;}catch(InterruptedException retained){interrupted=true;}}
            finally {if(interrupted)Thread.currentThread().interrupt();}
            return command==STORAGE_ABORT || command==STORAGE_OBSERVE || !fenced;
        } catch(Exception | LinkageError failure) {fence();return false;}
        finally {admission.release();}
    }
    private static boolean uuid(Parcel data,UUID expected) {
        return data.readLong()==expected.getMostSignificantBits() && data.readLong()==expected.getLeastSignificantBits();
    }
    private void execute(int command,long value,int count,Parcel reply) throws Exception {
        sameWorker();
        try {
            if(command==STORAGE_ABORT) {abort();ack(reply);return;}
            if(command==STORAGE_OBSERVE) {
                if(!fenced && !binding.incomingStorageCurrent(store,reservation.worker))throw new IOException("Original storage observation owner absent");
                ack(reply);reply.writeInt(receipt!=null?1:0);reply.writeInt(drained?1:0);
                reply.writeInt(store.inboundActorsRetired(reservation.worker)?1:0);return;
            }
            if(fenced || !binding.incomingStorageCurrent(store,reservation.worker))throw new IOException("Original prepared incoming owner absent");
            switch(command) {
                case STORAGE_ACCEPT:
                    if(declared!=-1 || value<0 || value>maximum)throw new IOException("Incoming acceptance bounds");
                    store.acceptInboundStorage(reservation.worker,value); // All disk/copies/metadata before writer or payload.
                    try {writer=store.inboundWriter(reservation.worker);}
                    catch(Exception | LinkageError failure){writer=store.originalInboundActor(reservation.worker);throw failure;}
                    requireActive();declared=value;metadata+=1024*((value+STORAGE_CHUNK-1)/STORAGE_CHUNK);
                    break;
                case STORAGE_WRITE:
                    if(writer==null || receipt!=null || drained || value<0 || value>declared
                            || count!=Math.min(STORAGE_CHUNK,declared-value))throw new IOException("Incoming exact chunk bounds");
                    writer.write(value,ingress,0,count);break;
                case STORAGE_FINISH:
                    if(writer==null || receipt!=null || drained || value!=declared)throw new IOException("Incoming finish bounds");
                    final var completed=writer.closeVerified(value,finishHash);writer.retireArena();
                    requireActive();completed.checkCurrent();receipt=completed;
                    ack(reply);writeReceipt(reply);requireActive();return;
                case STORAGE_DRAIN:
                    if(receipt==null || drained)throw new IOException("Incoming successful drain absent");
                    receipt.checkCurrent();requireActive();drained=true;break; // Preserve original pending decision, all quota and worker record.
                default:throw new IOException("Incoming command refused");
            }
            requireActive();ack(reply);requireActive();
        } catch(Exception | LinkageError failure) {
            fence();try{abort();}catch(Exception retained){failure.addSuppressed(retained);}throw failure;
        }
    }
    private void requireActive() throws IOException {
        if(fenced || !binding.incomingStorageCurrent(store,reservation.worker))throw new IOException("Original incoming owner fenced during storage I/O");
    }
    private static void ack(Parcel reply) {reply.writeInt(STORAGE_MAGIC);reply.writeInt(1);}
    private void writeReceipt(Parcel reply) {
        reply.writeLong(ownerEpoch.getMostSignificantBits());reply.writeLong(ownerEpoch.getLeastSignificantBits());
        reply.writeLong(original.job.getMostSignificantBits());reply.writeLong(original.job.getLeastSignificantBits());
        reply.writeLong(original.incarnation.getMostSignificantBits());reply.writeLong(original.incarnation.getLeastSignificantBits());
        reply.writeLong(receipt.allocationId());reply.writeLong(receipt.operationId());reply.writeLong(receipt.generation());
        reply.writeLong(receipt.length());reply.writeByteArray(receipt.sha256());
    }
    void abortOnOwner() throws IOException {sameWorker();abort();}
    private void abort() throws IOException {
        fence();receipt=null;drained=false;
        try {
            store.cancel(action);
            if(writer==null)writer=store.originalInboundActor(reservation.worker);
            if(writer!=null) {writer.close();writer.retireArena();}
        } finally {binding.requestNativeCancellation();} // Constituent request only; no external retirement or quota release.
    }
    OwnedContentStore.InboundReceipt currentStorageReceipt() {
        sameWorker();if(fenced || receipt==null)throw new IllegalStateException("No storage receipt");receipt.checkCurrent();return receipt;
    }
    void retireAfterWorker() throws IOException {
        sameWorker();if(!admission.tryAcquire())throw new IOException("Original storage callback still entered");
        try {
            if(writer!=null && !writer.actorRetired())throw new IOException("Original writer remains owned");
            java.util.Arrays.fill(ingress,(byte)0);java.util.Arrays.fill(finishHash,(byte)0);
        }finally{admission.release();}
    }
    boolean successfullyDrained() {sameWorker();return !fenced && drained;}
    private void sameWorker() {if(Thread.currentThread()!=ownerThread)throw new IllegalStateException("Incoming original storage worker mismatch");}
}
