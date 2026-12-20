package crypto.crab.app.purl.model;

import crypto.crab.app.purl.ui.web.ArchiveDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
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
    static final long STREAMING_WORKING_BYTES=PARSER_PAYLOAD_BYTES+65536L;
    private static final int STREAM_FRAME_BYTES=32768;
    private static final int HTML_SNIFF_BYTES=4096;
    static long workingBytes(long length) {
        if(length<0 || length>OwnedContentLedger.ITEM_LIMIT) throw new IllegalArgumentException("Received byte limit");
        return Math.addExact(length,PARSER_PAYLOAD_BYTES);
    }
    static long streamingWorkingBytes(long length) {
        if(length<0 || length>ArchiveLimits.FORMAT_BYTES) throw new IllegalArgumentException("Received byte limit");
        return length<=SelectedPostCodec.MAX_PACKAGE_BYTES
                ?Math.max(STREAMING_WORKING_BYTES,workingBytes(length)):STREAMING_WORKING_BYTES;
    }
    interface StreamOpener { InputStream open() throws IOException; }
    record Verified(ContentClass kind,OwnedContentStore.ReadReceipt exact) { }
    private final OwnedContentStore store;
    private final OwnedContentStore.InboundReceipt received;
    private final OwnedContentLedger.Scope actor;
    private final Thread thread=Thread.currentThread();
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
        attempted=true;
        final var verified=identifyOwnedStreamReceipt(store,received,store.admissionLimits(),()->{
            if(cancelled==null) throw new IllegalArgumentException("Missing cancellation owner");
            if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) return true;
            actor.checkCurrent();received.checkCurrent();
            return false;
        });
        current(cancelled);verified.exact().checkCurrent();
        return new Result(verified.kind(),verified.exact(),received,actor);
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
    /** Bounded streaming classification over an immutable sealed quarantine receipt.
     * Never allocates a full-archive array for >16 MiB inputs and always verifies exact length,
     * stored identity, EOF, SHA-256 and physical Reader close before returning any ContentClass. */
    static ContentClass identifyOwnedStream(OwnedContentStore store,OwnedContentStore.InboundReceipt receipt,
                                            ArchiveLimits limits,BooleanSupplier cancelled) throws IOException {
        return identifyOwnedStreamReceipt(store,receipt,limits,cancelled).kind();
    }
    static Verified identifyOwnedStreamReceipt(OwnedContentStore store,OwnedContentStore.InboundReceipt receipt,
                                               ArchiveLimits limits,BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if(store==null || receipt==null || limits==null) throw new IllegalArgumentException("Missing stream classification inputs");
        final long length=receipt.length();
        if(length<0 || length>limits.inputBytes) throw new Refused(Refusal.LIMIT);
        final var frame=new byte[STREAM_FRAME_BYTES];
        final var prefix=new byte[HTML_SNIFF_BYTES];
        try {
            try(final var reader=store.classificationReader(receipt)) {
                if(length==0) {
                    final var exact=verifyFinish(reader,receipt);check(cancelled);
                    return new Verified(ContentClass.OPAQUE,exact);
                }
                long offset=0;
                final int magicTarget=(int)Math.min(MAGIC.length,length);
                while(offset<magicTarget) {
                    check(cancelled);
                    final int count=reader.readInto(offset,prefix,(int)offset,magicTarget-(int)offset);
                    if(count<=0) throw new IOException("Truncated incoming classification read");
                    offset+=count;
                }
                check(cancelled);
                int matched=0;
                while(matched<magicTarget && prefix[matched]==MAGIC[matched]) matched++;
                if(matched==MAGIC.length) {
                    if(length>SelectedPostCodec.MAX_PACKAGE_BYTES) throw new Refused(Refusal.INVALID_SELECTED_POST);
                    final var post=new byte[(int)length];
                    try {
                        System.arraycopy(prefix,0,post,0,MAGIC.length);
                        while(offset<length) {
                            check(cancelled);
                            final int more=reader.readInto(offset,post,(int)offset,(int)Math.min(STREAM_FRAME_BYTES,length-offset));
                            if(more<=0) throw new IOException("Truncated incoming selected-post read");
                            offset+=more;
                        }
                        check(cancelled);
                        final var exact=verifyFinish(reader,receipt);check(cancelled);
                        try { SelectedPostCodec.validateOwned(post); }
                        catch(SelectedPostCodec.InvalidPackageException invalid) { throw new Refused(Refusal.INVALID_SELECTED_POST); }
                        check(cancelled);
                        return new Verified(ContentClass.SELECTED_POST,exact);
                    } finally { Arrays.fill(post,(byte)0); }
                }
                if(length<MAGIC.length && matched==length) {
                    verifyFinish(reader,receipt);check(cancelled);throw new Refused(Refusal.AMBIGUOUS);
                }
                final int prefixTarget=(int)Math.min(prefix.length,length);
                while(offset<prefixTarget) {
                    check(cancelled);
                    final int count=reader.readInto(offset,prefix,(int)offset,prefixTarget-(int)offset);
                    if(count<=0) throw new IOException("Truncated incoming classification read");
                    offset+=count;
                }
                check(cancelled);
                if(!ArchiveDocument.identifiesHtmlSnapshot(prefix,prefixTarget)) {
                    final var scanner=new HeaderScanner();
                    scanner.feed(prefix,0,prefixTarget,cancelled);
                    while(!scanner.isCandidate() && offset<length) {
                        check(cancelled);
                        final int wanted=(int)Math.min(frame.length,length-offset);
                        final int count=reader.readInto(offset,frame,0,wanted);
                        if(count<=0) throw new IOException("Truncated incoming classification read");
                        offset+=count;
                        check(cancelled);
                        if(!scanner.isDone()) scanner.feed(frame,0,count,cancelled);
                    }
                    if(!scanner.isCandidate()) {
                        if(!scanner.isDone()) scanner.finish();
                        if(!scanner.isCandidate()) {
                            final var exact=verifyFinish(reader,receipt);check(cancelled);
                            return new Verified(ContentClass.OPAQUE,exact);
                        }
                    }
                }
            }
            check(cancelled);
            final IOException[] readerFailure={null};
            try(final var reader=store.classificationReader(receipt)) {
                final var stream=new ReaderInputStream(reader,length,cancelled,readerFailure);
                final var format=validateArchiveStream(stream,length,limits,cancelled,readerFailure);
                while(stream.drain(frame)>0) check(cancelled);
                check(cancelled);
                final var exact=verifyFinish(reader,receipt);check(cancelled);
                return new Verified(format==ArchiveDocument.Format.HTML?ContentClass.RAW_HTML:ContentClass.RAW_MHT,exact);
            }
        } finally {
            Arrays.fill(frame,(byte)0);
            Arrays.fill(prefix,(byte)0);
        }
    }
    /** Pure streaming classification over a reopenable exact-length source for bounded JVM verification. */
    static ContentClass identifyStream(StreamOpener opener,long length,ArchiveLimits limits,BooleanSupplier cancelled) throws IOException {
        check(cancelled);
        if(opener==null || limits==null) throw new IllegalArgumentException("Missing stream classification inputs");
        if(length<0 || length>limits.inputBytes) throw new Refused(Refusal.LIMIT);
        final var frame=new byte[STREAM_FRAME_BYTES];
        final var prefix=new byte[HTML_SNIFF_BYTES];
        try {
            try(final var in=opener.open()) {
                if(length==0) {
                    if(in.read()!=-1) throw new IOException("Stream exceeded declared zero length");
                    check(cancelled);return ContentClass.OPAQUE;
                }
                long offset=0;
                final int magicTarget=(int)Math.min(MAGIC.length,length);
                while(offset<magicTarget) {
                    check(cancelled);
                    final int count=in.read(prefix,(int)offset,magicTarget-(int)offset);
                    if(count<=0) throw new IOException("Truncated stream classification read");
                    offset+=count;
                }
                check(cancelled);
                int matched=0;
                while(matched<magicTarget && prefix[matched]==MAGIC[matched]) matched++;
                if(matched==MAGIC.length) {
                    if(length>SelectedPostCodec.MAX_PACKAGE_BYTES) throw new Refused(Refusal.INVALID_SELECTED_POST);
                    final var post=new byte[(int)length];
                    try {
                        System.arraycopy(prefix,0,post,0,MAGIC.length);
                        while(offset<length) {
                            check(cancelled);
                            final int more=in.read(post,(int)offset,(int)Math.min(STREAM_FRAME_BYTES,length-offset));
                            if(more<=0) throw new IOException("Truncated stream selected-post read");
                            offset+=more;
                        }
                        if(in.read()!=-1) throw new IOException("Stream exceeded declared selected-post length");
                        check(cancelled);
                        try { SelectedPostCodec.validateOwned(post); }
                        catch(SelectedPostCodec.InvalidPackageException invalid) { throw new Refused(Refusal.INVALID_SELECTED_POST); }
                        check(cancelled);return ContentClass.SELECTED_POST;
                    } finally { Arrays.fill(post,(byte)0); }
                }
                if(length<MAGIC.length && matched==length) {
                    if(in.read()!=-1) throw new IOException("Stream exceeded declared ambiguous length");
                    check(cancelled);throw new Refused(Refusal.AMBIGUOUS);
                }
                final int prefixTarget=(int)Math.min(prefix.length,length);
                while(offset<prefixTarget) {
                    check(cancelled);
                    final int count=in.read(prefix,(int)offset,prefixTarget-(int)offset);
                    if(count<=0) throw new IOException("Truncated stream classification read");
                    offset+=count;
                }
                check(cancelled);
                if(!ArchiveDocument.identifiesHtmlSnapshot(prefix,prefixTarget)) {
                    final var scanner=new HeaderScanner();
                    scanner.feed(prefix,0,prefixTarget,cancelled);
                    while(!scanner.isCandidate() && offset<length) {
                        check(cancelled);
                        final int wanted=(int)Math.min(frame.length,length-offset);
                        final int count=in.read(frame,0,wanted);
                        if(count<=0) throw new IOException("Truncated stream classification read");
                        offset+=count;
                        check(cancelled);
                        if(!scanner.isDone()) scanner.feed(frame,0,count,cancelled);
                    }
                    if(!scanner.isCandidate()) {
                        if(!scanner.isDone()) scanner.finish();
                        if(!scanner.isCandidate()) {
                            if(in.read()!=-1) throw new IOException("Stream exceeded declared opaque length");
                            check(cancelled);return ContentClass.OPAQUE;
                        }
                    }
                }
            }
            check(cancelled);
            final IOException[] sourceFailure={null};
            try(final var in=opener.open()) {
                final var stream=new BoundedInputStream(in,length,cancelled,sourceFailure);
                final var format=validateArchiveStream(stream,length,limits,cancelled,sourceFailure);
                while(stream.read(frame,0,frame.length)!=-1) check(cancelled);
                if(in.read()!=-1) throw new IOException("Stream exceeded declared archive length");
                check(cancelled);
                return format==ArchiveDocument.Format.HTML?ContentClass.RAW_HTML:ContentClass.RAW_MHT;
            }
        } finally {
            Arrays.fill(frame,(byte)0);
            Arrays.fill(prefix,(byte)0);
        }
    }
    private static ArchiveDocument.Format validateArchiveStream(InputStream stream,long length,ArchiveLimits limits,
                                                                BooleanSupplier cancelled,IOException[] sourceFailure) throws IOException {
        try {
            final var format=limits.supportedBytes==ArchiveLimits.CURRENT_BYTES
                    ?ArchiveDocument.validateLegacyStream(stream,cancelled)
                    :ArchiveDocument.validateStream(stream,limits,Math.toIntExact(length),cancelled);
            check(cancelled);
            return format;
        } catch(InterruptedIOException cancelledRead) {
            throw cancelledRead;
        } catch(IOException invalid) {
            if(sourceFailure[0]!=null) throw sourceFailure[0];
            throw new Refused(Refusal.INVALID_RAW_PAGE);
        }
    }
    private static OwnedContentStore.ReadReceipt verifyFinish(OwnedContentStore.Reader reader,OwnedContentStore.InboundReceipt receipt) throws IOException {
        final var closed=reader.finish();
        closed.checkCurrent();
        if(closed.length()!=receipt.length() || !MessageDigest.isEqual(closed.sha256(),receipt.sha256()))
            throw new IOException("Incoming bytes changed");
        return closed;
    }
    private static final class ReaderInputStream extends InputStream {
        private final OwnedContentStore.Reader reader;
        private final long length;
        private final BooleanSupplier cancelled;
        private final IOException[] failure;
        private long offset;
        ReaderInputStream(OwnedContentStore.Reader reader,long length,BooleanSupplier cancelled,IOException[] failure) {
            this.reader=reader;this.length=length;this.cancelled=cancelled;this.failure=failure;
        }
        @Override public int read() throws IOException {
            final var one=new byte[1];final int n=read(one,0,1);return n==-1?-1:(one[0]&0xff);
        }
        @Override public int read(byte[] b,int off,int len) throws IOException {
            check(cancelled);
            if(len==0) return 0;
            if(offset>=length) return -1;
            final int want=(int)Math.min(Math.min(len,STREAM_FRAME_BYTES),length-offset);
            try {
                final int n=reader.readInto(offset,b,off,want);
                if(n<=0) throw new IOException("Truncated incoming archive read");
                offset+=n;
                check(cancelled);
                return n;
            } catch(InterruptedIOException cancelledRead) {
                throw cancelledRead;
            } catch(IOException storage) {
                if(failure[0]==null) failure[0]=storage;
                throw storage;
            }
        }
        int drain(byte[] scratch) throws IOException {
            final int n=read(scratch,0,scratch.length);
            return Math.max(0,n);
        }
    }
    private static final class BoundedInputStream extends InputStream {
        private final InputStream in;
        private final long length;
        private final BooleanSupplier cancelled;
        private final IOException[] failure;
        private long offset;
        BoundedInputStream(InputStream in,long length,BooleanSupplier cancelled,IOException[] failure) {
            this.in=in;this.length=length;this.cancelled=cancelled;this.failure=failure;
        }
        @Override public int read() throws IOException {
            final var one=new byte[1];final int n=read(one,0,1);return n==-1?-1:(one[0]&0xff);
        }
        @Override public int read(byte[] b,int off,int len) throws IOException {
            check(cancelled);
            if(len==0) return 0;
            if(offset>=length) return -1;
            final int want=(int)Math.min(Math.min(len,STREAM_FRAME_BYTES),length-offset);
            try {
                final int n=in.read(b,off,want);
                if(n<=0) throw new IOException("Truncated stream archive read");
                offset+=n;
                check(cancelled);
                return n;
            } catch(InterruptedIOException cancelledRead) {
                throw cancelledRead;
            } catch(IOException source) {
                if(failure[0]==null) failure[0]=source;
                throw source;
            }
        }
    }
    /** Constant-memory streaming equivalent of mimeCandidate(byte[], BooleanSupplier). */
    private static final class HeaderScanner {
        private static final int LINE_PREFIX=13;
        private static final int STATE_START=0,STATE_CONT=1,STATE_NAME=2,STATE_HEADER_OK=3,STATE_NOT_HEADER=4;
        private final byte[] linePrefix=new byte[LINE_PREFIX];
        private int prefixLen,state=STATE_START;
        private boolean previous,pendingCr,done,candidate,lineNonEmpty;
        boolean isDone() { return done; }
        boolean isCandidate() { return candidate; }
        void feed(byte[] buf,int off,int len,BooleanSupplier cancelled) throws IOException {
            for(int i=0;i<len && !done;i++) {
                if((i&4095)==0) check(cancelled);
                final byte b=buf[off+i];
                if(b=='\n') {
                    pendingCr=false;
                    flushLine();
                } else {
                    if(pendingCr) {
                        consumeByte((byte)'\r');
                        pendingCr=false;
                        if(done) break;
                    }
                    if(b=='\r') pendingCr=true;
                    else consumeByte(b);
                }
            }
        }
        private void consumeByte(byte b) throws IOException {
            lineNonEmpty=true;
            if(prefixLen<LINE_PREFIX) {
                linePrefix[prefixLen++]=b;
                if(prefixLen==LINE_PREFIX) {
                    final int boundary=recognizedNameBoundary(linePrefix,0,LINE_PREFIX);
                    if(boundary>=0) {
                        if(linePrefix[boundary]!=':') throw new Refused(Refusal.AMBIGUOUS);
                        done=true;candidate=true;return;
                    }
                }
            }
            if(state==STATE_START) {
                if(b==' ' || b=='\t') state=STATE_CONT;
                else if(b==':' || !fieldNameByte(b)) state=STATE_NOT_HEADER;
                else state=STATE_NAME;
            } else if(state==STATE_NAME) {
                if(b==':') state=STATE_HEADER_OK;
                else if(!fieldNameByte(b)) state=STATE_NOT_HEADER;
            }
            if(prefixLen==LINE_PREFIX && state==STATE_NOT_HEADER) {
                done=true;candidate=false;
            }
        }
        private void flushLine() throws IOException {
            if(!lineNonEmpty) { done=true;candidate=false;return; }
            final int boundary=recognizedNameBoundary(linePrefix,0,prefixLen);
            if(boundary>=0) {
                if(boundary>=prefixLen || linePrefix[boundary]!=':') throw new Refused(Refusal.AMBIGUOUS);
                done=true;candidate=true;return;
            }
            if(state==STATE_CONT) {
                if(!previous) { done=true;candidate=false;return; }
            } else if(state==STATE_HEADER_OK) {
                previous=true;
            } else {
                done=true;candidate=false;return;
            }
            prefixLen=0;lineNonEmpty=false;state=STATE_START;
        }
        void finish() throws IOException {
            if(!done && lineNonEmpty) flushLine();
            done=true;
        }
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
