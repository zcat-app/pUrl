package crypto.crab.app.purl.model;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Internal, single-use owner-executor raster handoff. No scanner/preview/Keep/Send authority.
 * Android Files still refuses authentication/retirement. The future trusted adapter must
 * prove actual decode -> distinct fresh sRGB/ARGB pixels -> canonical PNG provenance.
 * Neither these byte receipts nor modeled Worker implementations supply that proof. */
final class OwnedRasterDerivation {
    static final int IMAGE_LIMIT = 4 * 1024 * 1024;
    // A wire adapter must bound the WHOLE Parcel to65536 including its identity/framing.
    static final int CHUNK_LIMIT = 60 * 1024;

    /** Same authenticated endpoint retained by Files.authenticateWorker, never a new bind.
     * Implementations must validate complete wire job identities before returning objects
     * carrying this exact Job. Calls run off main and must not call back into an owner
     * executor waiting for them. No path/FD/URI/stream/mapping can cross this interface. */
    interface Worker {
        InputAck input(Job job, long offset, byte[] copied) throws IOException;
        InputAck finishInput(Job job) throws IOException;
        Output decode(DecodeGrant grant) throws IOException;
        OutputChunk output(Job job, long offset, int maximum) throws IOException;
        /** Nonblocking retirement request only. No acknowledgment constitutes release proof. */
        void requestRetirement(Job job);
    }
    static final class Job {
        final UUID job, incarnation, boot;
        final long operation, generation, source, copy, output, length, pid, startTicks;
        final String mime;
        final int width, height;
        private final byte[] digest;
        private Job(OwnedContentJournal.Worker w, String mime, int width, int height) {
            job=w.job; incarnation=w.incarnation; boot=w.boot; operation=w.operation;
            generation=w.generation; source=w.source; copy=w.copy; output=w.output;
            length=w.length; pid=w.pid; startTicks=w.startTicks; digest=w.digest();
            this.mime=mime; this.width=width; this.height=height;
        }
        byte[] sha256() { return digest.clone(); }
    }
    /** Constructed only after full receipt/close/currentness; adapter serializes ONE grant.
     * Delivery may race cancellation; cancellation always fences completion/output authority. */
    static final class DecodeGrant {
        final Job job;
        final UUID ownerEpoch;
        private final AtomicBoolean consumed = new AtomicBoolean();
        private DecodeGrant(Job job, OwnedContentStore.ReadReceipt receipt) {
            this.job=job; ownerEpoch=receipt.ownerEpoch();
        }
        void consume() throws IOException {
            if (!consumed.compareAndSet(false,true)) throw new IOException("Decode grant already consumed");
        }
    }
    static final class InputAck {
        final Job job; final long offset; private final byte[] digest;
        InputAck(Job job, long offset, byte[] digest) {
            if(digest!=null && digest.length!=32) throw new IllegalArgumentException("Input digest bound");
            this.job=job; this.offset=offset; this.digest=digest==null?null:digest.clone();
        }
    }
    static final class Output {
        final Job job; final int width, height, length; private final byte[] digest;
        Output(Job job, int width, int height, int length, byte[] digest) {
            if(digest==null || digest.length!=32 || length<1 || length>IMAGE_LIMIT
                    || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>4000000)
                throw new IllegalArgumentException("Raster result bounds");
            this.job=job; this.width=width; this.height=height; this.length=length;
            this.digest=digest.clone();
        }
    }
    static final class OutputChunk {
        final Job job; final long offset; private final byte[] bytes;
        OutputChunk(Job job,long offset,byte[] bytes) {
            if (bytes==null || bytes.length<1 || bytes.length>CHUNK_LIMIT)
                throw new IllegalArgumentException("Unbounded raster output chunk");
            this.job=job; this.offset=offset; this.bytes=bytes.clone();
        }
    }
    /** Sealed byte identity only, still requiring scan and actual pixel provenance. */
    static final class Result {
        final Allocation derivative;
        final OwnedContentStore.ReadReceipt source, bytes;
        final int width, height;
        private Result(Allocation derivative,OwnedContentStore.ReadReceipt source,
                OwnedContentStore.ReadReceipt bytes,int width,int height) {
            this.derivative=derivative; this.source=source; this.bytes=bytes;
            this.width=width; this.height=height;
        }
    }
    private final OwnedContentStore store;
    private final Operation operation;
    private final Allocation source;
    private Worker worker;
    private final String mime;
    private final int width,height;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile WorkerToken pending;
    private volatile boolean exited;


    OwnedRasterDerivation(OwnedContentStore store,Operation operation,Allocation source,
            String mime,int width,int height) {
        if (store==null || operation==null || source==null
                || !("image/png".equals(mime)||"image/jpeg".equals(mime))
                || width<1 || height<1 || width>4096 || height>4096
                || (long)width*height>4000000) throw new IllegalArgumentException("Raster handoff bounds");
        this.store=store; this.operation=operation; this.source=source;
        this.mime=mime; this.width=width; this.height=height;
    }
    /** Thread-safe fencing only; the running owner requests adapter retirement on exit.
     * An uncooperative call requires the adapter's independent watchdog, not another worker. */
    void cancel() { store.cancel(operation); }

    /** Owner-thread cleanup for a failed run only; no replay or replacement permission.
     * Preserve this token while proof refuses. Existing Store is the only retirement authority. */
    void retireFailedWorker() throws IOException {
        if(!exited || pending==null) throw new IOException("No failed worker to retire");
        store.retireWorker(pending); pending=null;
    }

    Result run() throws IOException {
        if (!started.compareAndSet(false,true)) throw new IOException("Raster derivation already attempted");
        WorkerToken token=null; Job job=null;
        try {
            final var copy=store.reserve(operation,Kind.DECODED_PART,IMAGE_LIMIT);
            final var output=store.reserve(operation,Kind.DERIVATIVE,IMAGE_LIMIT);
            token=store.spawnPending(operation,source,copy,output); pending=token;
            store.registerWorker(token); // Sole trusted Files authentication; defaults refuse.
            final var registered=store.handoffWorker(token);
            job=new Job(registered,mime,width,height);
            worker=store.rasterWorker(token); // Same trusted retained endpoint; no caller-selected transport.
            require(job.length>0,"Empty source raster");
            final OwnedContentStore.ReadReceipt sourceReceipt;
            try (final var reader=store.reader(source,operation)) {
                long offset=0;
                while (offset<job.length) {
                    final var bytes=reader.read(offset,(int)Math.min(CHUNK_LIMIT,job.length-offset));
                    final var ack=worker.input(job,offset,bytes.clone());
                    require(ack!=null && ack.job==job && ack.offset==offset+bytes.length,"Input acknowledgment");
                    offset=ack.offset;
                }
                final var ack=worker.finishInput(job);
                require(ack!=null && ack.job==job && ack.offset==job.length
                        && ack.digest!=null && ack.digest.length==32
                        && MessageDigest.isEqual(job.digest,ack.digest),"Complete input identity");
                sourceReceipt=reader.finish(); // Actual EOF/digest/identity/physical close FIRST.
            }
            sourceReceipt.checkCurrent();
            require(sourceReceipt.allocationId()==job.source && sourceReceipt.actionId()==job.operation
                    && sourceReceipt.actionGeneration()==job.generation && sourceReceipt.length()==job.length
                    && MessageDigest.isEqual(sourceReceipt.sha256(),job.digest)
                    && store.handoffWorker(token)==registered,"Closed input currentness");
            final var grant=new DecodeGrant(job,sourceReceipt);
            final var header=worker.decode(grant); // Distinct decode grant; no implicit input decode.
            require(grant.consumed.get() && header!=null && header.job==job && header.width==width
                    && header.height==height && header.length>0 && header.length<=IMAGE_LIMIT
                    && header.digest!=null && header.digest.length==32,"Raster result identity/bounds");
            sourceReceipt.checkCurrent();
            final var bytes=new byte[header.length];
            int offset=0;
            while(offset<bytes.length) {
                sourceReceipt.checkCurrent();
                final var chunk=worker.output(job,offset,Math.min(CHUNK_LIMIT,bytes.length-offset));
                require(chunk!=null && chunk.job==job && chunk.offset==offset
                        && chunk.bytes.length<=Math.min(CHUNK_LIMIT,bytes.length-offset),"Raster result chunk");
                System.arraycopy(chunk.bytes,0,bytes,offset,chunk.bytes.length); offset+=chunk.bytes.length;
            }
            require(MessageDigest.isEqual(OwnedContentJournal.sha256().digest(bytes),header.digest),"Raster result digest");
            SelectedPostCodec.png(width,height,bytes); // Envelope only; not fresh-pixel proof.
            sourceReceipt.checkCurrent();
            require(store.handoffWorker(token)==registered,"Current result worker");
            worker.requestRetirement(job);
            store.completeWorker(token); // Trusted worker AND helper proof; no output Writer before this.
            pending=null;
            store.discard(copy); // Pins are durably gone: retire only this unused intermediate.
            store.cleanup(copy); // Proven absence/removal + directory + durable accounting FIRST.
            sourceReceipt.checkCurrent();
            try(final var writer=store.writer(output)) { writer.write(bytes,0,bytes.length); }
            final OwnedContentStore.ReadReceipt outputReceipt;
            try(final var reader=store.reader(output,operation)) {
                long consumed=0;
                while(consumed<bytes.length) consumed+=reader.read(consumed,
                        (int)Math.min(CHUNK_LIMIT,bytes.length-consumed)).length;
                outputReceipt=reader.finish();
            }
            outputReceipt.checkCurrent(); sourceReceipt.checkCurrent();
            require(outputReceipt.length()==bytes.length && MessageDigest.isEqual(outputReceipt.sha256(),header.digest),
                    "Sealed derivative differs");
            return new Result(output,sourceReceipt,outputReceipt,width,height);
        } catch(IOException|RuntimeException|Error failure) {
            try { store.cancel(operation); } catch(RuntimeException|Error fence) { failure.addSuppressed(fence); }
            if(job!=null && worker!=null) try { worker.requestRetirement(job); }
                catch(RuntimeException|Error request) { failure.addSuppressed(request); }
            // Pins/charges remain until the existing trusted retirement/reconciliation path proves them.
            throw failure;
        } finally { exited=true; }
    }
    private static void require(boolean fact,String reason) throws IOException {
        if(!fact) throw new IOException(reason);
    }
}
