package crypto.crab.app.purl.model;

import crypto.crab.app.purl.ui.web.ArchiveDocument;
import crypto.crab.app.purl.utils.ViewerDestination;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Worker-local v13 Raw preparation. The derived allocation never enters the
 * client allocation table. The reader closes on child handoff or retirement. */
final class OwnedRawPage implements AutoCloseable {
    enum Purpose { CATEGORY, DISPLAY, SELECTION }
    private static final int FRAME=ArchiveDocument.CHUNK_BYTES;
    static final int MAX_INDEX=4*1024*1024;
    private final OwnedContentStore store;
    private final Purpose purpose;
    private final Operation action;
    private final Allocation workspace;
    private final Scope actor;
    private Allocation walkWorkspace;
    private Scope walkActor;
    private Allocation file;
    private OwnedContentStore.Reader reader;
    private byte[][] hashes;
    private byte[] index;
    private boolean closed;
    private final BooleanSupplier cancelled;

    OwnedRawPage(OwnedContentStore store,Purpose purpose,BooleanSupplier cancelled)throws IOException{
        this.store=store;this.purpose=purpose;this.cancelled=cancelled;
        action=store.operation();
        long retained=purpose==Purpose.DISPLAY?24L*1024*1024:purpose==Purpose.SELECTION?512L*1024:8L*1024*1024;
        workspace=store.reserve(action,Kind.PIXEL_WORKSPACE,retained);
        Scope baseActor=null;
        try{
            baseActor=store.memoryActor(workspace,action);
            if(purpose==Purpose.SELECTION){
                walkWorkspace=store.reserve(action,Kind.PIXEL_WORKSPACE,16L*1024*1024);
                walkActor=store.memoryActor(walkWorkspace,action);
            }
            actor=baseActor;
        }catch(RuntimeException|Error failure){
            // A refused scope grants no memory authority. A failed journal
            // checkpoint instead fences cleanup and must remain a hard error.
            try{
                if(walkActor!=null)walkActor.close();
                if(walkWorkspace!=null){store.discard(walkWorkspace);store.cleanup(walkWorkspace);walkWorkspace=null;}
                if(baseActor!=null)baseActor.close();
                store.discard(workspace);store.cleanup(workspace);
            }catch(IOException|RuntimeException cleanup){failure.addSuppressed(cleanup);}
            throw failure;
        }
    }

    record Result(OwnedContentStore.ReadReceipt receipt,ViewerDestination.Kind kind) {}

    /** Check all original bytes before parsing, including malformed documents.
     * Each subsequent read authenticates the exact chunk before exposing it. */
    Result read(Allocation original) throws IOException {
        var identity=store.storedIdentity(original,action);
        var limits=store.storedLimits();
        if(identity.kind!=Kind.RAW_PAGE || identity.length<1 || identity.length>limits.inputBytes
                || limits.supportedBytes==ArchiveLimits.CURRENT_BYTES)
            throw new IOException("Wrong Raw storage profile");
        try(var verified=store.verifiedReader(original,action,new byte[FRAME],new byte[FRAME],
                new byte[OwnedContentStore.SOURCE_HASH_BYTES])){
            for(long at=0;!verified.ready();at+=OwnedContentStore.SOURCE_VERIFY_STEP){
                check();verified.verifyStep(at);
            }
            var input=new InputStream(){
                long offset;
                IOException failed;
                @Override public int read() throws IOException {
                    byte[] one=new byte[1];return read(one,0,1)<0?-1:one[0]&255;
                }
                @Override public int read(byte[] b,int at,int n) throws IOException {
                    if(n==0)return 0;
                    if(offset==identity.length)return -1;
                    try{
                        int count=verified.readFullyInto(offset,b,at,(int)Math.min(Math.min(FRAME,n),identity.length-offset));
                        offset+=count;return count;
                    }catch(IOException failure){failed=failure;throw failure;}
                }
            };
            ViewerDestination.Kind kind;
            if(purpose!=Purpose.CATEGORY){
                file=store.reserve(action,Kind.ARCHIVE_TEMPORARY,identity.length);
                ArchiveDocument.Streamed page=null;
                IOException[] writeFailed=new IOException[1];
                boolean walked=false;
                try{
                    try(var writer=store.writer(file);var output=new BufferedOutputStream(new OutputStream(){
                        @Override public void write(int b) throws IOException {write(new byte[]{(byte)b},0,1);}
                        @Override public void write(byte[] b,int at,int n)throws IOException{
                            check();
                            try{writer.write(b,at,n);}
                            catch(IOException failure){writeFailed[0]=failure;throw failure;}
                        }
                    },FRAME)){
                        page=purpose==Purpose.SELECTION
                                ?ArchiveDocument.streamSelection(input,limits,(int)identity.length,output,cancelled)
                                :identity.legacyRaw
                                        ?ArchiveDocument.migratedRaw(input,(int)identity.length,output,cancelled)
                                        :ArchiveDocument.stream(input,limits,(int)identity.length,output,cancelled);
                        walked=true;
                    }catch(IOException format){
                        if(purpose==Purpose.SELECTION && !walked){
                            check();
                            if(input.failed!=null)throw input.failed;
                            if(writeFailed[0]!=null)throw writeFailed[0];
                            if(format instanceof InterruptedIOException)throw format;
                            throw new OwnedLibrary.FormatRefused(format);
                        }
                        throw format;
                    }
                    if(page.document.index.bytes!=identity.length || !MessageDigest.isEqual(page.sourceDigest(),identity.digest())
                            || store.storedIdentity(file,action).length!=page.storedBytes)
                        throw new IOException("Raw resource identity changed");
                    pack(page);
                    if(purpose==Purpose.SELECTION && page.storedBytes==0){
                        store.discard(file);store.cleanup(file);file=null;
                    }
                    kind=page.document.sourceKind;
                } finally {if(page!=null)Arrays.fill(page.html,(byte)0);}
            }else{
                try{kind=ArchiveDocument.storedCategory(input,limits,identity.legacyRaw,cancelled);}
                catch(IOException format){
                    check();if(input.failed!=null)throw input.failed;
                    throw new OwnedLibrary.FormatRefused(format);
                }
            }
            check();
            var receipt=verified.finish();
            receipt.checkCurrent();
            if(receipt.length()!=identity.length || !MessageDigest.isEqual(receipt.sha256(),identity.digest()))
                throw new IOException("Raw receipt changed");
            if(purpose==Purpose.DISPLAY && hashes.length!=0)reader=store.reader(file,action);
            return new Result(receipt,kind);
        }
    }

    private void check() throws IOException {
        if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Raw preparation cancelled");
        actor.checkCurrent();
    }

    private static void string(DataOutputStream out,String value)throws IOException {
        if(value==null){out.writeInt(-1);return;}
        var bytes=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.writeInt(bytes.length);out.write(bytes);
    }

    /** At most 2 MiB HTML, 128 Ki characters of headers, 255 non-root
     * entries, and at most 4096 hashes. No serialized Java objects. */
    private void pack(ArchiveDocument.Streamed page)throws IOException{
        try(var bytes=new ByteArrayOutputStream(){
            @Override public void close(){Arrays.fill(buf,(byte)0);}
        };var out=new DataOutputStream(bytes)){
            out.write(page.sourceDigest());out.writeInt(page.document.index.bytes);
            out.writeByte(page.document.format.ordinal());
            string(out,page.location);string(out,page.charset);string(out,page.id);
            out.writeInt(page.html.length);out.write(page.html);
            out.writeInt(page.storedBytes);out.writeInt(page.resources.size());
            for(var part:page.resources){
                string(out,part.mimeType);string(out,part.charset);string(out,part.location);string(out,part.id);
                out.writeInt(part.offset);out.writeInt(part.length);
                if(purpose==Purpose.SELECTION){out.writeInt(part.width);out.writeInt(part.height);}
            }
            hashes=new byte[(page.storedBytes+FRAME-1)/FRAME][];
            for(int i=0;i<hashes.length;i++){hashes[i]=page.chunkDigest(i);out.write(hashes[i]);}
            if(bytes.size()>MAX_INDEX)throw new IOException("Raw metadata bounds");
            index=bytes.toByteArray();
        }
    }
    int indexLength(){return index==null?0:index.length;}
    byte[] frame(boolean metadata,int number)throws IOException {
        actor.checkCurrent();
        if(closed || number<0)throw new IOException("Retired Raw page");
        if(metadata){
            if(index==null || (long)number*FRAME>=index.length)throw new IOException("Raw metadata bounds");
            return Arrays.copyOfRange(index,number*FRAME,Math.min(index.length,(number+1)*FRAME));
        }
        if(file==null || number>=hashes.length)throw new IOException("Raw frame bounds");
        // An explicit new display may resume the same sealed file. The old
        // reader was closed on this serialized thread before any child launch.
        if(reader==null)reader=store.reader(file,action);
        return reader.resourceFrame(number,hashes[number]);
    }
    void releaseSelectionIndex()throws IOException {
        actor.checkCurrent();
        if(closed || purpose!=Purpose.SELECTION)throw new IOException("No selection index");
        if(index!=null){Arrays.fill(index,(byte)0);index=null;}
        releaseWalkWorkspace();
        drain();
    }
    private void releaseWalkWorkspace()throws IOException {
        if(walkActor!=null){walkActor.close();walkActor=null;}
        if(walkWorkspace!=null){store.discard(walkWorkspace);store.cleanup(walkWorkspace);walkWorkspace=null;}
    }
    void drain()throws IOException {
        actor.checkCurrent();
        if(reader!=null){reader.close();reader=null;}
    }
    @Override public void close() throws IOException {
        if(closed)return;
        Throwable failure=null;
        if(reader!=null){
            try{reader.close();reader=null;}
            catch(IOException|RuntimeException|Error error){failure=error;}
        }
        if(index!=null){Arrays.fill(index,(byte)0);index=null;}
        hashes=null;
        if(file!=null){
            try{store.discard(file);store.cleanup(file);file=null;}
            catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
        }
        if(walkActor!=null){
            try{walkActor.close();walkActor=null;}
            catch(RuntimeException|Error error){failure=combine(failure,error);}
        }
        if(walkWorkspace!=null){
            try{store.discard(walkWorkspace);store.cleanup(walkWorkspace);walkWorkspace=null;}
            catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
        }
        try{actor.close();}
        catch(RuntimeException|Error error){failure=combine(failure,error);}
        try{store.discard(workspace);store.cleanup(workspace);}
        catch(IOException|RuntimeException|Error error){failure=combine(failure,error);}
        if(failure!=null)rethrow(failure);
        closed=true;
    }
    private static Throwable combine(Throwable first,Throwable next){
        if(first==null)return next;if(first!=next)first.addSuppressed(next);return first;
    }
    private static void rethrow(Throwable failure)throws IOException{
        if(failure instanceof IOException io)throw io;
        if(failure instanceof RuntimeException runtime)throw runtime;
        if(failure instanceof Error error)throw error;
        throw new IOException("Raw page closure failed",failure);
    }
}
