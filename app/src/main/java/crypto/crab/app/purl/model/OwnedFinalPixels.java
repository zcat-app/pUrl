package crypto.crab.app.purl.model;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Exact FINAL package/ordinal pixel backend, independent of candidate/source derivation.
 * No user entry, scanner issuer, preview publication or Keep/Send action exists.
 * Real content remains unavailable through ordinary platform/scanner gates. Diagnostic callers
 * must be excluded fixed-corpus code. One image is complete; no cropped thumbnail substitution.
 * Work is serialized on the existing storage owner. All retained copies/planes remain charged. */
final class OwnedFinalPixels {
    // Strict parser strings/UTF-8 temporaries/metadata coexist with byte copies; PNG lengths alone are insufficient.
    static final long POOL_BYTES = OwnedRasterWire.IPC_POOL_BYTES + 2L*SelectedPostCodec.MAX_TOTAL_TEXT_BYTES
            + 4L*SelectedPostCodec.MAX_TEXT_BYTES + 16L*(SelectedPostCodec.MAX_SOURCE_BYTES
            + SelectedPostCodec.MAX_AUTHOR_BYTES + SelectedPostCodec.MAX_DATE_BYTES);
    private final OwnedContentStore store;
    private final Allocation source;
    private final Operation action;
    private final int ordinal;
    private boolean attempted, exited, workerCompleted, succeeded, failedRetired;
    private WorkerToken pending;
    private Allocation workspace, plane;
    private Scope workspaceActor, planeActor, sourceActor;
    private AndroidOwnedRasterWorker worker;
    private byte[] inputBytes, planeBytes,inputArena,outputArena;

    OwnedFinalPixels(OwnedContentStore store, Allocation finalPackage, Operation action, int ordinal) {
        if (store == null || finalPackage == null || action == null || ordinal < 0 || ordinal >= 64)
            throw new IllegalArgumentException("Final pixel action identity");
        this.store = store; source = finalPackage; this.action = action; this.ordinal = ordinal;
    }
    void cancel() { store.cancel(action); }
    static long parserBytes(long length) {
        if (length < 1 || length > SelectedPostCodec.MAX_PACKAGE_BYTES) throw new IllegalArgumentException("Final package bound");
        return Math.addExact(length,POOL_BYTES); // one owned package + bounded strict-text/metadata scratch; PNG views allocate no clone.
    }
    static long workerBytes(long packageLength,int encoded,int width,int height) {
        if(encoded<1 || encoded>SelectedPostCodec.MAX_PNG_BYTES || width<1 || height<1 || width>4096 || height>4096
                || (long)width*height>SelectedPostCodec.MAX_IMAGE_PIXELS) throw new IllegalArgumentException("Final image bounds");
        // Borrowed selected PNG: worker input, structural clone and possible JNI backing, plus original/fresh software bitmaps.
        return Math.addExact(parserBytes(packageLength),Math.addExact(3L*encoded,8L*width*height));
    }
    Result run() throws IOException {
        if(attempted || !store.pixelBackend()) throw new IOException("Final pixel action unavailable/reused");
        attempted=true;
        try {
            final var expected=store.storedIdentity(source,action);
            if(expected.length<1 || expected.length>SelectedPostCodec.MAX_PACKAGE_BYTES) throw new IOException("Final package length");
            workspace=store.reserve(action,Kind.PIXEL_WORKSPACE,parserBytes(expected.length));
            workspaceActor=store.memoryActor(workspace,action); // Durable before even the quarantine parser copy.
            inputBytes=new byte[Math.toIntExact(expected.length)];
            inputArena=new byte[OwnedRasterWire.CHUNK];outputArena=new byte[OwnedRasterWire.CHUNK];
            final OwnedContentStore.ReadReceipt receipt;
            try(final var reader=store.reader(source,action)) {
                int offset=0;
                while(offset<inputBytes.length) offset+=reader.readFullyInto(offset,inputBytes,offset,
                        Math.min(OwnedContentStore.READ_CHUNK_LIMIT,inputBytes.length-offset));
                receipt=reader.finish();
            }
            receipt.checkCurrent();
            if(receipt.length()!=inputBytes.length || !MessageDigest.isEqual(receipt.sha256(),expected.digest()))
                throw new IOException("Final package identity changed");
            final var record=SelectedPostCodec.inspectOwnedImage(inputBytes,ordinal);
            receipt.checkCurrent(); // Complete borrowed strict validation is still byte-only authority.
            final long pixels=4L*record.width()*record.height();
            store.expandWorkspace(workspace,workerBytes(inputBytes.length,record.length(),record.width(),record.height()));
            plane=store.reserve(action,Kind.PIXEL_PLANE,pixels); // Before full parent plane allocation/worker export.
            final var partDigest=OwnedContentJournal.sha256();
            partDigest.update(inputBytes,record.offset(),record.length());
            final var partHash=partDigest.digest();
            receipt.checkCurrent();
            pending=store.spawnPixels(action,source,workspace,plane,ordinal,record.width(),record.height(),record.length(),partHash,workspaceActor);
            workspaceActor=null; // Atomically replaced by the durable worker pins, not uncharged.
            store.registerWorker(pending);
            final var registered=store.handoffWorker(pending);
            worker=store.pixelsWorker(pending);
            final var image=new OwnedRasterWire.Image(1,1,record.width(),record.height(),record.length(),partHash,
                    receipt.length(),receipt.sha256(),ordinal);
            worker.configure(image);
            int sent=0;
            while(sent<record.length()) {
                receipt.checkCurrent();
                final int count=Math.min(record.length()-sent,OwnedRasterWire.CHUNK);
                System.arraycopy(inputBytes,record.offset()+sent,inputArena,0,count);OwnedRasterWire.padArena(inputArena,count);
                final long next=worker.copyInput(sent,inputArena,count);
                if(next!=sent+count) throw new IOException("Final PNG copy sequence");
                sent=(int)next;
            }
            if(!MessageDigest.isEqual(worker.finishCopiedInput(record.length()),partHash)) throw new IOException("Final PNG copy digest");
            receipt.checkCurrent();
            if(store.handoffWorker(pending)!=registered) throw new IOException("Final PNG worker changed");
            // Complete final package Reader is already physically closed; this exact part belongs to that package/ordinal.
            OwnedRasterAdmission.finalPng(receipt,ordinal,record.width(),record.height(),partHash);
            final var header=worker.decodeCopiedInput();
            if(header.width()!=record.width() || header.height()!=record.height() || header.length()!=pixels)
                throw new IOException("Final PNG full-plane size");
            planeBytes=new byte[header.length()]; int received=0;
            while(received<planeBytes.length) {
                receipt.checkCurrent();
                final int maximum=Math.min(OwnedRasterWire.CHUNK,planeBytes.length-received);
                final int count=worker.copiedOutputInto(received,maximum,outputArena);
                OwnedRasterWire.requireSequence(received,received,count,planeBytes.length);
                System.arraycopy(outputArena,0,planeBytes,received,count);received+=count;
            }
            if(!MessageDigest.isEqual(OwnedContentJournal.sha256().digest(planeBytes),header.digest()))
                throw new IOException("Final PNG pixel digest");
            receipt.checkCurrent();
            worker.requestRetirement(null);
            store.completeWorker(pending); pending=null;workerCompleted=true;
            receipt.checkCurrent();
            // A new durable memory actor protects the locally retained plane after exact worker pins drain.
            planeActor=store.memoryActor(plane,action);
            sourceActor=store.memoryActor(source,action);
            // The exact child and original parent Parcel arenas have retired. Clear the
            // remaining parser/input copies before refunding that now-unused workspace.
            clearInput();store.discard(workspace);store.cleanup(workspace);workspace=null;
            final var result=new Result(store,source,action,plane,workspace,planeActor,sourceActor,workspaceActor,
                    receipt,ordinal,record.width(),record.height(),partHash,header.digest(),planeBytes);
            planeBytes=null;workspaceActor=null;planeActor=null;sourceActor=null;succeeded=true;
            // Single owned handoff; no returned raw byte array.
            clearInput(); // Only the complete owned plane and its source identity remain.
            return result;
        } catch(IOException|RuntimeException|Error failure) {
            try { store.cancel(action); } catch(RuntimeException|Error fence) { failure.addSuppressed(fence); }
            if(worker!=null) worker.requestRetirement(null);
            if(workerCompleted) try { clearAndCleanup(); } catch(IOException|RuntimeException|Error cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        } finally { exited=true; }
    }
    /** No replay. Before exact worker/helper proof this retains every input/plane/reservation. */
    void retireFailedWorker() throws IOException {
        if(!exited || succeeded || failedRetired) throw new IOException("No failed final-pixel action");
        if(pending!=null) { store.retireWorker(pending);pending=null; }
        clearAndCleanup();failedRetired=true; // No replay after the exact failed work retired.
    }
    private void clearInput() {
        if(inputArena!=null) { Arrays.fill(inputArena,(byte)0);inputArena=null; }
        if(outputArena!=null) { Arrays.fill(outputArena,(byte)0);outputArena=null; }
        if(inputBytes!=null) { Arrays.fill(inputBytes,(byte)0);inputBytes=null; }
    }
    private void clearAndCleanup() throws IOException {
        if(pending!=null) throw new IOException("Final pixel bytes still worker-pinned");
        clearInput(); if(planeBytes!=null) { Arrays.fill(planeBytes,(byte)0);planeBytes=null; }
        if(planeActor!=null) { planeActor.close();planeActor=null; }
        if(sourceActor!=null) { sourceActor.close();sourceActor=null; }
        if(workspaceActor!=null) { workspaceActor.close();workspaceActor=null; }
        if(plane!=null) { store.discard(plane);store.cleanup(plane);plane=null; }
        if(workspace!=null) { store.discard(workspace);store.cleanup(workspace);workspace=null; }
    }
    /** Process-only plane identity, no malware/admission/publication capability. Owner-thread use/close only. */
    static final class Result implements AutoCloseable {
        private final OwnedContentStore store;
        private final Allocation source,plane,workspace;
        private final Operation action;
        private final Scope planeActor,sourceActor,workspaceActor;
        private final OwnedContentStore.ReadReceipt receipt;
        private final int ordinal,width,height;
        private final byte[] partHash,pixelHash;
        private byte[] argb;
        private final Thread thread=Thread.currentThread();
        private boolean planeGone, workspaceGone;
        private Result(OwnedContentStore store,Allocation source,Operation action,Allocation plane,Allocation workspace,
                Scope planeActor,Scope sourceActor,Scope workspaceActor,OwnedContentStore.ReadReceipt receipt,
                int ordinal,int width,int height,byte[] partHash,byte[] pixelHash,byte[] bytes) {
            this.store=store;this.source=source;this.action=action;this.plane=plane;this.workspace=workspace;
            this.planeActor=planeActor;this.sourceActor=sourceActor;this.workspaceActor=workspaceActor;this.receipt=receipt;
            this.workspaceGone=workspace==null;
            this.ordinal=ordinal;this.width=width;this.height=height;this.partHash=partHash.clone();this.pixelHash=pixelHash.clone();argb=bytes;
        }
        private void current() {
            if(Thread.currentThread()!=thread || argb==null) throw new IllegalStateException("Final plane ownership lost");
            receipt.checkCurrent();planeActor.checkCurrent();sourceActor.checkCurrent();if(workspaceActor!=null)workspaceActor.checkCurrent();
        }
        UUID ownerEpoch() { current();return receipt.ownerEpoch(); }
        byte[] packageDigest() { current();return receipt.sha256(); }
        byte[] partDigest() { current();return partHash.clone(); }
        byte[] pixelDigest() { current();return pixelHash.clone(); }
        int ordinal() { current();return ordinal; }
        int width() { current();return width; }
        int height() { current();return height; }
        /** Full-row read into caller-owned bounded storage; this method allocates no plane or row copy. */
        void copyRowInto(int y,int[] ownedDestination) {
            current();
            if(y<0 || y>=height || ownedDestination==null || ownedDestination.length!=width) throw new IllegalArgumentException("Full row bound");
            for(int x=0;x<width;x++) {
                final int p=(y*width+x)*4;
                ownedDestination[x]=(argb[p]&255)<<24 | (argb[p+1]&255)<<16 | (argb[p+2]&255)<<8 | argb[p+3]&255;
            }
        }
        @Override public void close() throws IOException {
            if(Thread.currentThread()!=thread) throw new IllegalStateException("Final plane owner thread changed");
            if(planeGone && workspaceGone) return;
            Throwable failure=null;
            boolean planeDiscarded=false,workspaceDiscarded=false;
            // Make both cleanup obligations visible before the first physical removal attempt.
            if(!planeGone){
                try{store.discard(plane);planeDiscarded=true;}
                catch(RuntimeException|Error error){failure=error;}
            }
            if(!workspaceGone){
                try{store.discard(workspace);workspaceDiscarded=true;}
                catch(RuntimeException|Error error){failure=combine(failure,error);}
            }
            if(argb!=null) { Arrays.fill(argb,(byte)0);argb=null; }
            try{planeActor.close();}catch(RuntimeException|Error error){failure=combine(failure,error);}
            try{sourceActor.close();}catch(RuntimeException|Error error){failure=combine(failure,error);}
            if(workspaceActor!=null){
                try{workspaceActor.close();}catch(RuntimeException|Error error){failure=combine(failure,error);}
            }
            if(!planeGone && planeDiscarded) {
                try{store.cleanup(plane);planeGone=true;}
                catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
            }
            if(!workspaceGone && workspaceDiscarded) {
                try{store.cleanup(workspace);workspaceGone=true;}
                catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
            }
            if(failure!=null)rethrow(failure);
        }
        private static Throwable combine(Throwable first,Throwable next) {
            if(first==null)return next;if(first!=next)first.addSuppressed(next);return first;
        }
        private static void rethrow(Throwable failure) throws IOException {
            if(failure instanceof IOException io)throw io;
            if(failure instanceof RuntimeException runtime)throw runtime;
            if(failure instanceof Error error)throw error;
            throw new IOException("Final plane closure failed",failure);
        }
    }
}
