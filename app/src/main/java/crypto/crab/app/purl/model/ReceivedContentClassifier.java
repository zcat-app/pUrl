package crypto.crab.app.purl.model;

import crypto.crab.app.purl.ui.web.ArchiveDocument;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Exact-byte structural facts only. No scanner, transport identity, decoder or publication authority.
 * Store retains the original source array/actor even after refusal; this component cannot prove
 * backing-resource retirement or refund its workspace by callback, elapsed time or GC. */
final class ReceivedContentClassifier {
    enum ContentClass { SELECTED_POST, RAW_HTML, RAW_MHT, OPAQUE }
    enum Refusal { AMBIGUOUS, INVALID_SELECTED_POST, INVALID_RAW_PAGE, LIMIT }
    static final class Refused extends IOException {
        final Refusal reason;
        Refused(Refusal reason) { super("Received content classification refused");this.reason=reason; }
    }
    private static final byte[] MAGIC="PURLPOST".getBytes(StandardCharsets.US_ASCII);
    private static final String[] MIME_NAMES={"mime-version","content-type"};
    /** Scoped payload-producer profile, not a theorem about all Java/native heap allocations.
     * Borrowed codec has <=256KiB text+3200 metadata bytes; eightfold covers bounded byte/char/String
     * conversions. Flat MIME has <=257 entity streams:4096-byte initial line buffers and bounded
     * growth under4096-line/8192-header limits, <=256 transfer decoders (base64 default1536+512,
     * QP validation uses raw fixed4KiB/scalar length counting, no decoder blank buffers), <=128KiB total headers, plus one4KiB
     * drain/HTML sniff.8MiB conservatively covers these cumulative producers without GC refunds.
     * No decoded HTML, full PNG or package-copy producer is admitted by validation-only modes. */
    static final long PARSER_PAYLOAD_BYTES=8L*1024*1024;
    static long workingBytes(long length) {
        if(length<0 || length>OwnedContentLedger.ITEM_LIMIT) throw new IllegalArgumentException("Received byte limit");
        return Math.addExact(length,PARSER_PAYLOAD_BYTES);
    }
    private final OwnedContentStore store;
    private final OwnedContentStore.InboundReceipt received;
    private final OwnedContentLedger.Scope actor;
    private final Thread thread=Thread.currentThread();
    private byte[] source;
    private OwnedContentStore.Reader reader;
    private boolean attempted;
    ReceivedContentClassifier(OwnedContentStore store,OwnedContentStore.InboundReceipt received,OwnedContentLedger.Scope actor) {
        this.store=store;this.received=received;this.actor=actor;
    }
    long allocationId() { return received.allocationId(); }
    private void current(BooleanSupplier cancelled) throws InterruptedIOException {
        if(Thread.currentThread()!=thread) throw new IllegalStateException("Different classification owner thread");
        check(cancelled);actor.checkCurrent();received.checkCurrent();
    }
    Result inspect(BooleanSupplier cancelled) throws IOException {
        current(cancelled);
        if(attempted) throw new IllegalStateException("Classification owner already attempted");
        attempted=true;source=new byte[(int)received.length()];
        reader=store.classificationReader(received);
        try {
            int offset=0;
            while(offset<source.length) {
                current(cancelled);
                offset+=reader.readInto(offset,source,offset,Math.min(OwnedContentStore.READ_CHUNK_LIMIT,source.length-offset));
            }
            current(cancelled);
            final var exact=reader.finish();reader=null; // Actual EOF/hash/fstat/physical close, never declared EOF.
            final var kind=identifyOwned(source,cancelled);current(cancelled);exact.checkCurrent();
            return new Result(kind,exact,received,actor);
        } catch(IOException | RuntimeException | Error failure) {
            if(reader!=null) {
                try { reader.close();reader=null; }
                catch(IOException | RuntimeException | Error closeFailure) { failure.addSuppressed(closeFailure); }
            }
            throw failure; // Original actor/source and uncertain original Reader remain retained by Store.
        }
    }
    static final class Result {
        private final ContentClass kind;
        private final OwnedContentStore.ReadReceipt exact;
        private final OwnedContentStore.InboundReceipt received;
        private final OwnedContentLedger.Scope actor;
        private Result(ContentClass kind,OwnedContentStore.ReadReceipt exact,OwnedContentStore.InboundReceipt received,OwnedContentLedger.Scope actor) {
            this.kind=kind;this.exact=exact;this.received=received;this.actor=actor;
        }
        void checkCurrent() { actor.checkCurrent();received.checkCurrent();exact.checkCurrent(); }
        ContentClass contentClass() { checkCurrent();return kind; }
        UUID ownerEpoch() { return exact.ownerEpoch(); }
        long allocationId() { return exact.allocationId(); }
        long operationId() { return received.operationId(); }
        long generation() { return received.generation(); }
        long length() { return exact.length(); }
        byte[] sha256() { return exact.sha256(); }
    }
    /** Private synthetic/structural path; the enum is not an owned receipt or action capability. */
    static ContentClass identifyOwned(byte[] owned,BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if(owned==null || owned.length>OwnedContentLedger.ITEM_LIMIT) throw new Refused(Refusal.LIMIT);
        int matched=0;while(matched<owned.length && matched<MAGIC.length && owned[matched]==MAGIC[matched])matched++;
        if(matched==MAGIC.length) {
            try { SelectedPostCodec.validateOwned(owned); }
            catch(SelectedPostCodec.InvalidPackageException invalid) { throw new Refused(Refusal.INVALID_SELECTED_POST); }
            check(cancelled);return ContentClass.SELECTED_POST;
        }
        if(owned.length>0 && matched==owned.length) throw new Refused(Refusal.AMBIGUOUS);
        final boolean html=ArchiveDocument.identifiesHtmlSnapshot(owned);
        if(html || mimeCandidate(owned,cancelled)) {
            try {
                final var format=ArchiveDocument.validateOwnedSnapshot(owned,cancelled);check(cancelled);
                return format==ArchiveDocument.Format.HTML?ContentClass.RAW_HTML:ContentClass.RAW_MHT;
            } catch(InterruptedIOException cancelledRead) { throw cancelledRead; }
            catch(IOException invalid) { throw new Refused(Refusal.INVALID_RAW_PAGE); }
        }
        check(cancelled);return ContentClass.OPAQUE;
    }
    /** Identify across the complete initial header-shaped section of the already<=16MiB input.
     * No allocations or parser-limit early exits: header count/line/aggregate violations belong to
     * strict ArchiveDocument acceptance AFTER identity is known. Actual blank/body boundaries stop
     * the scan, so unrelated headers and MIME-looking body text do not become format authority. */
    private static boolean mimeCandidate(byte[] bytes,BooleanSupplier cancelled) throws IOException {
        int position=0;boolean previous=false;
        while(position<bytes.length) {
            check(cancelled);final int start=position;
            int end=start;while(end<bytes.length && bytes[end]!='\n')end++;
            int logicalEnd=end;if(logicalEnd>start && bytes[logicalEnd-1]=='\r')logicalEnd--;
            if(logicalEnd==start)return false;
            final int boundary=recognizedNameBoundary(bytes,start,logicalEnd);
            if(boundary>=0) {
                if(boundary>=logicalEnd || bytes[boundary]!=':')throw new Refused(Refusal.AMBIGUOUS);
                return true;
            }
            if(bytes[start]==' ' || bytes[start]=='\t') {
                if(!previous)return false;
            } else {
                int colon=start;while(colon<logicalEnd && fieldNameByte(bytes[colon]) && bytes[colon]!=':')colon++;
                if(colon==start || colon>=logicalEnd || bytes[colon]!=':')return false;
                previous=true;
            }
            position=end<bytes.length?end+1:end;
        }
        return false;
    }
    private static int recognizedNameBoundary(byte[] bytes,int start,int end) {
        for(final String name:MIME_NAMES) {
            if(end-start<name.length())continue;
            int i=0;while(i<name.length() && lower(bytes[start+i])==name.charAt(i))i++;
            if(i!=name.length())continue;
            final int next=start+i;
            if(next==end || bytes[next]==':' || bytes[next]==' ' || bytes[next]=='\t' || !fieldNameByte(bytes[next]))return next;
        }
        return -1;
    }
    private static boolean fieldNameByte(byte b) { return b>=33 && b<=126; }
    private static int lower(byte b) { return b>='A' && b<='Z'?b+32:b; }
    private static void check(BooleanSupplier cancelled) throws InterruptedIOException {
        if(cancelled==null)throw new IllegalArgumentException("Missing cancellation owner");
        if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())throw new InterruptedIOException("Classification cancelled");
    }
}
