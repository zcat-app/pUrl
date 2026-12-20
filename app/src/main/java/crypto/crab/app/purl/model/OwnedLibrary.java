package crypto.crab.app.purl.model;

import crypto.crab.app.purl.ui.web.ArchiveDocument;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Product decisions on the one existing Store. All calls belong to its serialized
 * worker. No URI, descriptor, provider, network or invented malware receipt enters.
 */
final class OwnedLibrary {
    static final class FormatRefused extends IOException {FormatRefused(Exception cause){super("Private content format refused",cause);}}
    record Item(long id,Kind kind,long length,byte[] digest) {
        Item { digest=digest.clone(); }
        @Override public byte[] digest(){return digest.clone();}
    }
    static final class Decision {
        final UUID id=UUID.randomUUID();
        final long revision;
        final Allocation allocation;
        final OwnedContentStore.ReadReceipt receipt;
        final byte[][] finalPixels;
        private boolean cancelled,metadataGone;
        private SelectedPostCodec.Description description;
        private final Allocation metadata;private final Scope metadataActor;
        Decision(long revision,Allocation allocation,OwnedContentStore.ReadReceipt receipt,byte[][] pixels,
                SelectedPostCodec.Description description,Allocation metadata,Scope metadataActor) {
            this.revision=revision;this.allocation=allocation;this.receipt=receipt;finalPixels=pixels;
            this.description=description;this.metadata=metadata;this.metadataActor=metadataActor;metadataGone=metadata==null;
        }
    }
    private final OwnedContentStore store;
    private Decision decision;
    private OwnedRawPage raw;

    int category(Allocation allocation,long length,byte[] digest,java.util.function.BooleanSupplier cancelled)throws IOException{
        var original=item(allocation);
        if(original.kind()!=Kind.RAW_PAGE || !store.usage(allocation).kept || original.length()!=length
                || !MessageDigest.isEqual(original.digest(),digest))throw new IOException("Wrong Raw source");
        final OwnedRawPage projection;
        try{projection=new OwnedRawPage(store,OwnedRawPage.Purpose.CATEGORY,cancelled);}
        catch(Refused refused){if(refused.reason==Reason.LIMIT)return -1;throw refused;}
        try(projection){
            try{return projection.read(allocation).kind().ordinal();}
            catch(FormatRefused unavailable){
                // Failed reader closure must never become an unavailable label.
                if(unavailable.getSuppressed().length!=0 || cancelled.getAsBoolean()
                        || Thread.currentThread().isInterrupted())throw new IOException("Raw label failed",unavailable);
                return -1;
            }
        }
    }

    int openRaw(Decision exact,java.util.function.BooleanSupplier cancelled)throws IOException{
        if(raw!=null || exact!=decision || exact.cancelled)throw new IOException("Raw page still owned");
        exact.receipt.checkCurrent();
        raw=new OwnedRawPage(store,OwnedRawPage.Purpose.DISPLAY,cancelled);
        boolean prepared=false;
        try{
            raw.read(exact.allocation);
            exact.receipt.checkCurrent();
            prepared=true;return raw.indexLength();
        }finally{if(!prepared)closeRaw();}
    }
    record SelectionOpen(Decision decision,int indexLength) {}
    SelectionOpen reviewAndOpenSelection(Allocation allocation,long revision,java.util.function.BooleanSupplier cancelled)throws IOException{
        if(revision<1)throw new IOException("Invalid preview generation");
        invalidate();
        final var action=store.operation();final var identity=store.storedIdentity(allocation,action);
        if(identity.kind!=Kind.RAW_PAGE || store.storedLimits().supportedBytes==ArchiveLimits.CURRENT_BYTES)
            throw new IOException("Not a streamed raw selection source");
        raw=new OwnedRawPage(store,OwnedRawPage.Purpose.SELECTION,cancelled);
        boolean prepared=false;
        try{
            final var result=raw.read(allocation);
            checkCancelled(action,cancelled);
            result.receipt().checkCurrent();
            decision=new Decision(revision,allocation,result.receipt(),new byte[0][],null,null,null);
            prepared=true;return new SelectionOpen(decision,raw.indexLength());
        }finally{if(!prepared)closeRaw();}
    }
    int openSelection(Decision exact,java.util.function.BooleanSupplier cancelled)throws IOException{
        if(raw!=null || exact!=decision || exact.cancelled)throw new IOException("Raw page still owned");
        exact.receipt.checkCurrent();
        raw=new OwnedRawPage(store,OwnedRawPage.Purpose.SELECTION,cancelled);
        boolean prepared=false;
        try{
            raw.read(exact.allocation);
            exact.receipt.checkCurrent();
            prepared=true;return raw.indexLength();
        }finally{if(!prepared)closeRaw();}
    }
    void releaseSelectionIndex(Decision exact)throws IOException{
        if(raw==null || exact!=decision || exact.cancelled)throw new IOException("No Raw page");
        exact.receipt.checkCurrent();
        raw.releaseSelectionIndex();
        exact.receipt.checkCurrent();
    }
    byte[] frame(Decision exact,boolean metadata,int number)throws IOException{
        if(raw==null || exact!=decision || exact.cancelled)throw new IOException("No Raw page");
        exact.receipt.checkCurrent();
        return raw.frame(metadata,number);
    }
    void drainRaw(Decision exact)throws IOException{
        if(raw==null || exact!=decision || exact.cancelled)throw new IOException("No Raw page");
        exact.receipt.checkCurrent();
        raw.drain();
        exact.receipt.checkCurrent();
    }
    void closeRaw()throws IOException{
        if(raw!=null){raw.close();raw=null;}
    }
    private OwnedFinalPixels.Result pixels;
    private OwnedFinalPixels pixelWork;
    private Operation pixelAction;
    OwnedLibrary(OwnedContentStore store){this.store=store;}
    Item item(Allocation allocation) {
        final var action=store.operation(); final var id=store.storedIdentity(allocation,action);
        return new Item(allocation.id,id.kind,id.length,id.digest());
    }
    Item[] list() {
        final var result=new ArrayList<Item>();
        for(final var a:store.allocations()) {
            final var use=store.usage(a);
            if(use.kept && use.published && !use.tombstone)result.add(item(a));
        }
        return result.toArray(Item[]::new);
    }
    /** Complete exact immutable bytes/physical-close validation before minting a decision.
     * Final PNGs receive actual contained full-plane validation, not a header-only pass.
     */
    Decision review(Allocation allocation,long revision) throws IOException {return review(allocation,revision,()->false);}
    Decision review(Allocation allocation,long revision,java.util.function.BooleanSupplier cancelled) throws IOException {
        if(revision<1)throw new IOException("Invalid preview generation");
        invalidate();
        final var action=store.operation();final var identity=store.storedIdentity(allocation,action);
        if(identity.kind!=Kind.SELECTED_POST && identity.kind!=Kind.RAW_PAGE)throw new IOException("Not a library content class");
        if(identity.kind==Kind.RAW_PAGE && store.storedLimits().supportedBytes>ArchiveLimits.CURRENT_BYTES){
            final OwnedContentStore.ReadReceipt receipt;
            try(var page=new OwnedRawPage(store,OwnedRawPage.Purpose.CATEGORY,cancelled)){
                receipt=page.read(allocation).receipt();
            }
            checkCancelled(action,cancelled);receipt.checkCurrent();
            return decision=new Decision(revision,allocation,receipt,new byte[0][],null,null,null);
        }
        final var workspace=store.reserve(action,Kind.PIXEL_WORKSPACE,Math.addExact(identity.length,2L*1024*1024));
        final var actor=store.memoryActor(workspace,action);byte[] bytes=null;
        boolean workspaceReleased=false,descriptionTransferred=false;Throwable failed=null;
        Allocation descriptionMemory=null;Scope descriptionActor=null;
        SelectedPostCodec.Description description=null;
        try {
            checkCancelled(action,cancelled);
            final var copied=read(allocation,action,identity.length,cancelled);bytes=copied.bytes();
            final var receipt=copied.receipt();
            if(!MessageDigest.isEqual(identity.digest(),receipt.sha256()))throw new IOException("Review identity changed");
            final byte[][] hashes=new byte[SelectedPostCodec.MAX_RECORDS][];
            if(identity.kind==Kind.RAW_PAGE) {
                try{ArchiveDocument.validateOwnedSnapshot(bytes,cancelled);}catch(java.io.InterruptedIOException cancellation){throw cancellation;}
                catch(IOException format){throw new FormatRefused(format);}
            }
            else {
                descriptionMemory=store.reserve(action,Kind.PIXEL_WORKSPACE,1024L*1024);
                descriptionActor=store.memoryActor(descriptionMemory,action);
                try{description=SelectedPostCodec.describeOwned(bytes);}
                catch(SelectedPostCodec.InvalidPackageException format){throw new FormatRefused(format);}
                final var ordinals=new ArrayList<Integer>();
                for(int i=0;i<description.records().size();i++)
                    if(!description.records().get(i).isText())ordinals.add(i);
                // Release only our exact parser workspace before sequential native full-plane jobs.
                // The immutable final package remains owned; no derived bytes are published here.
                Arrays.fill(bytes,(byte)0);bytes=null;
                actor.close();store.discard(workspace);store.cleanup(workspace);workspaceReleased=true;
                for(final int i:ordinals) {
                    checkCancelled(action,cancelled);
                    final var image=new OwnedFinalPixels(store,allocation,action,i);
                    try(final var result=image.run()) {
                        if(result.ordinal()!=i || !MessageDigest.isEqual(result.packageDigest(),receipt.sha256()))
                            throw new IOException("Final pixel identity changed");
                        hashes[i]=result.pixelDigest();
                    } catch(IOException|RuntimeException failure) {
                        try{image.retireFailedWorker();}catch(IOException|RuntimeException retained){failure.addSuppressed(retained);}
                        throw failure;
                    }
                }
            }
            checkCancelled(action,cancelled);
            receipt.checkCurrent();decision=new Decision(revision,allocation,receipt,hashes,
                description,descriptionMemory,descriptionActor);descriptionTransferred=true;return decision;
        } catch(IOException|RuntimeException|Error failure) {failed=failure;throw failure;} finally {
            if(bytes!=null)Arrays.fill(bytes,(byte)0);
            // Idempotent closure is safe; successful selected-package cleanup already retired this allocation.
            try {
                actor.close();
                if(!workspaceReleased){store.discard(workspace);store.cleanup(workspace);}
                if(!descriptionTransferred && descriptionMemory!=null) {
                    description=null;if(descriptionActor!=null)descriptionActor.close();
                    store.discard(descriptionMemory);store.cleanup(descriptionMemory);
                }
            } catch(IOException|RuntimeException cleanup) {
                if(failed!=null)failed.addSuppressed(cleanup);else throw cleanup;
            }
        }
    }
    // Worker-local receipt pairing; read() never returns a path, stream or unfinished read.
    private record ClosedBytes(byte[] bytes,OwnedContentStore.ReadReceipt receipt) { }
    private ClosedBytes read(Allocation allocation,Operation action,long length,java.util.function.BooleanSupplier cancelled) throws IOException {
        if(length<1 || length>ITEM_LIMIT)throw new IOException("Library read bounds");
        final var bytes=new byte[Math.toIntExact(length)];
        try(final var reader=store.reader(allocation,action)) {
            int offset=0;
            while(offset<bytes.length){checkCancelled(action,cancelled);offset+=reader.readFullyInto(offset,bytes,offset,Math.min(65536,bytes.length-offset));}
            checkCancelled(action,cancelled);
            final var receipt=reader.finish();receipt.checkCurrent();return new ClosedBytes(bytes,receipt);
        } catch(IOException|RuntimeException failure){Arrays.fill(bytes,(byte)0);throw failure;}
    }
    private void checkCancelled(Operation action,java.util.function.BooleanSupplier cancelled) throws IOException {
        if(cancelled.getAsBoolean()){store.cancel(action);throw new IOException("Library action cancelled");}
    }
    Decision current(UUID id,long revision,long allocation,long length,byte[] digest) throws IOException {
        final var d=decision;
        if(d==null || d.cancelled || !d.id.equals(id) || d.revision!=revision || d.allocation.id!=allocation
                || d.receipt.length()!=length || !MessageDigest.isEqual(d.receipt.sha256(),digest))
            throw new IOException("Stale library decision");
        d.receipt.checkCurrent();return d;
    }
    SelectedPostCodec.Description description(Decision exact) throws IOException {
        if(exact!=decision || exact.cancelled || exact.description==null)throw new IOException("No selected-post description");
        exact.receipt.checkCurrent();exact.metadataActor.checkCurrent();return exact.description;
    }
    long keep(Decision exact) throws IOException {
        if(exact!=decision || exact.cancelled)throw new IOException("Stale Keep");
        exact.receipt.checkCurrent();closePixels();
        store.publishLibraryItem(exact.allocation,exact.receipt);return exact.allocation.id;
    }
    void delete(Allocation allocation) throws IOException {
        // Durable tombstone precedes reader closure/removal; list/admission stops immediately.
        store.discard(allocation);
        if(decision!=null && decision.allocation==allocation)invalidate();
        try{store.cleanup(allocation);}catch(OwnedContentLedger.Refused held) {
            if(held.reason!=Reason.BUSY)throw held; // Pending cleanup stays charged and visible through status.
        }
    }
    void openPixels(Decision exact,int ordinal) throws IOException {
        if(exact!=decision || exact.cancelled || ordinal<0 || ordinal>=exact.finalPixels.length
                || exact.finalPixels[ordinal]==null)throw new IOException("No admitted final image");
        closePixels();exact.receipt.checkCurrent();pixelAction=store.operation();
        pixelWork=new OwnedFinalPixels(store,exact.allocation,pixelAction,ordinal);
        try {
            pixels=pixelWork.run();
            if(!MessageDigest.isEqual(pixels.packageDigest(),exact.receipt.sha256())
                    || !MessageDigest.isEqual(pixels.pixelDigest(),exact.finalPixels[ordinal]))
                throw new IOException("Final image pixels changed");
        }catch(IOException|RuntimeException failure){
            try{closePixels();}catch(IOException|RuntimeException retained){failure.addSuppressed(retained);}throw failure;
        }
    }
    int width() throws IOException { if(pixels==null)throw new IOException("No final pixels");return pixels.width(); }
    int height() throws IOException { if(pixels==null)throw new IOException("No final pixels");return pixels.height(); }
    void row(int y,int[] buffer) throws IOException {if(pixels==null)throw new IOException("No final pixels");pixels.copyRowInto(y,buffer);}
    void closePixels() throws IOException {
        if(pixels!=null){pixels.close();pixels=null;}
        else if(pixelWork!=null)pixelWork.retireFailedWorker();
        pixelWork=null;pixelAction=null;
    }
    void invalidate(UUID exact) throws IOException {
        if(decision!=null && decision.id.equals(exact))invalidate();
    }
    void invalidate() throws IOException {
        if(decision!=null)decision.cancelled=true;
        Throwable failure=null;
        try{closeRaw();}catch(IOException|RuntimeException|Error error){failure=error;}
        try{closePixels();}catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
        if(decision!=null && !decision.metadataGone) {
            decision.description=null;
            try{decision.metadataActor.close();}catch(RuntimeException|Error error){failure=combine(failure,error);}
            try{store.discard(decision.metadata);store.cleanup(decision.metadata);decision.metadataGone=true;}
            catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
        }
        if(failure!=null)rethrow(failure);
        decision=null;
    }
    private static Throwable combine(Throwable first,Throwable next){
        if(first==null)return next;if(first!=next)first.addSuppressed(next);return first;
    }
    private static void rethrow(Throwable failure)throws IOException{
        if(failure instanceof IOException io)throw io;
        if(failure instanceof RuntimeException runtime)throw runtime;
        if(failure instanceof Error error)throw error;
        throw new IOException("Library invalidation failed",failure);
    }
}
