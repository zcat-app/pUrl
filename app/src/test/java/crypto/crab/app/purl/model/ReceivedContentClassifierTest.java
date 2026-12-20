package crypto.crab.app.purl.model;

import org.junit.Test;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.model.ReceivedContentClassifier.*;
import static crypto.crab.app.purl.model.OwnedContentJournal.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import crypto.crab.app.purl.ui.web.ArchiveDocument;

/** Synthetic received bytes + actual JVM owned files; synthetic registration/retirement only.
 * No Android/JNI, pixel validity, scanner, transport identity or publication assertion. */
public class ReceivedContentClassifierTest {
    private static byte[] bytes(String s) {return s.getBytes(StandardCharsets.UTF_8);}
    private static ContentClass classify(byte[] b)throws IOException {return identifyOwned(b,()->false);}
    private static void refused(Refusal reason,byte[] b) {assertEquals(reason,assertThrows(Refused.class,()->classify(b)).reason);}
    @Test public void completeMagicAndWholeTruncatedPrefixesNeverFallBackOpaque() throws Exception {
        final var magic=bytes("PURLPOST");
        for(int i=1;i<magic.length;i++)refused(Refusal.AMBIGUOUS,Arrays.copyOf(magic,i));
        refused(Refusal.INVALID_SELECTED_POST,magic);refused(Refusal.INVALID_SELECTED_POST,bytes("PURLPOST<html>not an envelope"));
        for(final var unrelated:new byte[][]{bytes("PURLPOSX"),bytes("PURLPOX"),bytes("xPURLPOST"),bytes("purlpost")})assertEquals(ContentClass.OPAQUE,classify(unrelated));
    }
    @Test public void completeSelectedTextIsValidatedWithoutNormalizationOrContentExposure() throws Exception {
        final var wire=SelectedPostCodec.create("https://saved.invalid/a?q=1","Sender","2026",List.of(SelectedPostCodec.text("line\n\ttext"))).getWireBytes();
        final var before=wire.clone();assertEquals(ContentClass.SELECTED_POST,classify(wire));assertArrayEquals(before,wire);
        final var cr=wire.clone();cr[cr.length-1]='\r';refused(Refusal.INVALID_SELECTED_POST,cr);
        final var nul=wire.clone();nul[nul.length-1]=0;refused(Refusal.INVALID_SELECTED_POST,nul);
        final var utf8=wire.clone();utf8[utf8.length-1]=(byte)0xff;refused(Refusal.INVALID_SELECTED_POST,utf8);
    }
    @Test public void laterRecordsVersionReservedTypesAndTrailingBytesRefuseWholePackage() throws Exception {
        final var wire=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.text("first"),SelectedPostCodec.text("later"))).getWireBytes();
        for(int offset:new int[]{9,11,15,28,41}) {final var invalid=wire.clone();invalid[offset]=(byte)0xff;refused(Refusal.INVALID_SELECTED_POST,invalid);}
        final var later=wire.clone();later[later.length-1]=(byte)0xff;refused(Refusal.INVALID_SELECTED_POST,later);
        final var trailing=Arrays.copyOf(wire,wire.length+1);refused(Refusal.INVALID_SELECTED_POST,trailing);
    }
    @Test public void canonicalPngEnvelopeAndEveryLaterImageRemainStrictWithoutPixelDecode() throws Exception {
        final var png=png();final var wire=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.png(1,1,png),SelectedPostCodec.text("later"))).getWireBytes();
        assertEquals(ContentClass.SELECTED_POST,classify(wire));final var bad=wire.clone();bad[bad.length-1]=(byte)0xff;refused(Refusal.INVALID_SELECTED_POST,bad);
        final var imageBad=wire.clone();imageBad[44+29]^=1;refused(Refusal.INVALID_SELECTED_POST,imageBad);
        // IDAT is structural here, not an assertion that these bytes produce decoded pixels.
    }
    @Test public void htmlSniffIsExactlySharedIncludingBomCommentsCaseAndUnrelatedFragments() throws Exception {
        for(final var s:new String[]{"<html>x","\uFEFF  <!--before-->\n<!DOCTYPE HTML>text","<HeAd>text","<BODY>text"}) {
            assertTrue(ArchiveDocument.identifiesHtmlSnapshot(bytes(s)));assertEquals(ContentClass.RAW_HTML,classify(bytes(s)));
        }
        for(final var s:new String[]{"<a>fragment","<!--unterminated","text\n<html>later","<htmlish>other"})assertEquals(ContentClass.OPAQUE,classify(bytes(s)));
    }
    @Test public void rawHtmlExactByteLimitRefusesInsteadOfTruncatingOrOpaqueFallback() throws Exception {
        final var html=new byte[ArchiveDocument.HTML_LIMIT];Arrays.fill(html,(byte)' ');System.arraycopy(bytes("<html>"),0,html,0,6);
        assertEquals(ContentClass.RAW_HTML,classify(html));refused(Refusal.INVALID_RAW_PAGE,Arrays.copyOf(html,html.length+1));
    }
    @Test public void actualMimeStructureAndDecodedHtmlDrainUseExistingAcceptance() throws Exception {
        for(final var encoding:new String[]{"7bit","quoted-printable","base64"}) {
            final var root=encoding.equals("base64")?java.util.Base64.getEncoder().encodeToString(bytes("<html>text")):"<html>text";
            final var file=mime("Content-Type: text/html\r\nContent-Transfer-Encoding: "+encoding+"\r\n\r\n"+root);
            assertEquals(ArchiveDocument.Format.MHT,ArchiveDocument.validateOwnedSnapshot(file,()->false));assertEquals(ContentClass.RAW_MHT,classify(file));
        }
        final var exact="<html>"+" ".repeat(ArchiveDocument.HTML_LIMIT-6);
        assertEquals(ContentClass.RAW_MHT,classify(mime("Content-Type: text/html\r\n\r\n"+exact)));
        refused(Refusal.INVALID_RAW_PAGE,mime("Content-Type: text/html\r\n\r\n"+exact+"x"));
    }
    @Test public void identifiedMimeUnsupportedMalformedAndDuplicateStructuresNeverBecomeOpaque() throws Exception {
        for(final var s:new String[]{"MIME-Version: 1.0\r\n\r\nplain", "MIME-Version: 9.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x--",
                "MIME-Version: 1.0\r\nMIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x--","Content-Type: multipart/related; boundary=x\r\n\r\n--x", "Content-Type: text/plain\r\n\r\ntext",
                "Content-Type: multipart/related; boundary=x; boundary=y\r\n\r\n--x--"})refused(Refusal.INVALID_RAW_PAGE,bytes(s));
        for(final var part:new String[]{"Content-Type: image/png\r\n\r\nbinary","Content-Type: text/html\r\nContent-Type: text/html\r\n\r\nx",
                "Content-Type: text/html\r\nContent-Transfer-Encoding: unknown\r\n\r\nx","Content-Type: multipart/related; boundary=y\r\n\r\n--y--"})refused(Refusal.INVALID_RAW_PAGE,mime(part));
        final var valid=new String(mime("Content-Type: text/html\r\n\r\n<html>valid"),StandardCharsets.UTF_8);
        assertEquals(ContentClass.RAW_MHT,classify(bytes(valid)));
        refused(Refusal.INVALID_RAW_PAGE,bytes(valid.replace("MIME-Version: 1.0","MIME-Version: 9.0")));
        refused(Refusal.INVALID_RAW_PAGE,bytes(valid.replace("MIME-Version: 1.0","MIME-Version: 1.0\r\nMIME-Version: 1.0")));
    }
    @Test public void leadingMimeFieldNameBoundariesAndBodyContinuationLimitsArePrecise() throws Exception {
        for(final var s:new String[]{"Content-Type", "MIME-Version 1.0", "CoNtEnT-TyPe\t text/html","MIME-Version\u0000: x"})refused(Refusal.AMBIGUOUS,bytes(s));
        for(final var s:new String[]{"Content-Typewriter: x\r\n\r\ntext","Content-Type!: unrelated\r\n\r\ntext","Subject: text\r\n\r\nContent-Type: text/html",
                "ordinary body\nMIME-Version: 1.0","X-Note: x\r\n Content-Type: text/html\r\n\r\nbody"})assertEquals(ContentClass.OPAQUE,classify(bytes(s)));
        refused(Refusal.INVALID_RAW_PAGE,bytes("cOnTeNt-TyPe: "+"x".repeat(4097)));
        refused(Refusal.INVALID_RAW_PAGE,bytes("MIME-Version: 1.0\r\n"+"X-a: b\r\n".repeat(65)+"\r\n"));
    }
    @Test public void opaqueEmptyBinaryAndOrdinaryTextHaveNoHintPromotion() throws Exception {
        for(final var b:new byte[][]{new byte[0],new byte[]{0,1,2},bytes("PK\u0003\u0004zip"),bytes("ordinary text"),bytes("https://saved.invalid/file.html"),png()})assertEquals(ContentClass.OPAQUE,classify(b));
        assertEquals(ContentClass.OPAQUE,classify(new byte[(int)OwnedContentLedger.ITEM_LIMIT]));
        refused(Refusal.LIMIT,new byte[(int)OwnedContentLedger.ITEM_LIMIT+1]);
    }
    @Test public void cancellationBeforeAndDuringMimeDrainCannotReturnClass() throws Exception {
        assertThrows(InterruptedIOException.class,()->identifyOwned(bytes("text"),()->true));
        final var counter=new AtomicInteger();final var file=mime("Content-Type: text/html\r\n\r\n<html>"+"x".repeat(65536));
        assertThrows(InterruptedIOException.class,()->identifyOwned(file,()->counter.incrementAndGet()>30));
    }
    @Test public void exactOwnedReceiptReaderAndScratchPrechargePrecedeClassificationResult() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var staged=stage(store,bytes("<html>saved"));final long before=store.status().pendingBytes;
            final var owner=store.classification(staged.receipt);assertEquals(before+workingBytes(staged.receipt.length()),store.status().pendingBytes);
            disk.onReopen=p->{assertEquals(2,disk.current().state.actors.size());assertTrue(disk.current().state.entries.stream().anyMatch(e->e.kind==OwnedContentLedger.Kind.SCANNER_SCRATCH.ordinal() && e.charged==workingBytes(staged.receipt.length())));};
            final var result=owner.inspect(()->false);assertEquals(ContentClass.RAW_HTML,result.contentClass());assertEquals(staged.receipt.allocationId(),result.allocationId());
            assertEquals(staged.receipt.operationId(),result.operationId());assertEquals(staged.receipt.generation(),result.generation());assertEquals(staged.receipt.ownerEpoch(),result.ownerEpoch());assertArrayEquals(staged.receipt.sha256(),result.sha256());
            assertEquals(0,disk.openHandles());assertEquals(1,store.status().scopes);assertThrows(IllegalStateException.class,()->owner.inspect(()->false));assertThrows(IllegalStateException.class,()->store.classification(staged.receipt));
            store.cancel(staged.action);assertThrows(OwnedContentLedger.Refused.class,result::contentClass);assertEquals(before+workingBytes(staged.receipt.length()),store.status().pendingBytes);
        }
    }
    @Test public void wrongOwnerCancellationMutationEarlyEofAndFailedCloseRetainCharges() throws Exception {
        try(final var one=new OwnedInboundStorageTest.Disk();final var two=new OwnedInboundStorageTest.Disk()) {
            final var a=new OwnedContentStore(one);final var b=new OwnedContentStore(two);final var staged=stage(a,bytes("plain"));final var before=two.bytes();
            assertThrows(IllegalArgumentException.class,()->b.classification(staged.receipt));assertArrayEquals(before,two.bytes());
        }
        for(int mode=0;mode<4;mode++)try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var staged=stage(store,bytes("plain"));final var owner=store.classification(staged.receipt);final long charge=store.status().pendingBytes;
            if(mode==0)disk.onReopen=p->java.nio.file.Files.write(p,bytes("other"));
            if(mode==1)disk.earlyReadEof=true;
            if(mode==2)disk.failReadClose=true;
            if(mode==3)disk.onPayloadRead=()->store.cancel(staged.action); // Reentrant, not another-thread cancellation proof.
            assertThrows(Exception.class,()->owner.inspect(()->false));assertEquals(charge,store.status().pendingBytes);assertTrue(store.status().scopes>=1);
            if(mode==2)assertEquals(1,disk.openHandles());
        }
    }
    @Test public void maximumOwnedOpaqueSourceRetainsTruthfulCommonCapAndExactDigest() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var action=store.operation();final var r=store.reserveInbound(action);store.registerWorker(r.worker);store.acceptInbound(r.worker,OwnedContentLedger.ITEM_LIMIT);
            final var writer=store.inboundWriter(r.worker);final var row=new byte[OwnedContentLedger.INBOUND_WRITER_BYTES];final var hash=sha256();
            for(long off=0;off<OwnedContentLedger.ITEM_LIMIT;off+=row.length){writer.write(off,row,0,row.length);hash.update(row);}
            final var received=writer.closeVerified(OwnedContentLedger.ITEM_LIMIT,hash.digest());writer.retireArena();store.completeWorker(r.worker);
            assertEquals(INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES+OwnedContentLedger.ITEM_LIMIT,store.status().pendingBytes);
            final var owner=store.classification(received);
            final long expected=INBOUND_CAPACITY+OwnedContentLedger.INBOUND_CONTROL_BYTES+OwnedContentLedger.ITEM_LIMIT+workingBytes(OwnedContentLedger.ITEM_LIMIT);
            assertEquals(44_155_592L,expected);assertEquals(expected,store.status().pendingBytes);
            final var entries=disk.current().state.entries;assertEquals(4,entries.size());
            assertEquals(OwnedContentLedger.ITEM_LIMIT,entries.stream().filter(e->e.kind==OwnedContentLedger.Kind.INBOUND_QUARANTINE.ordinal()).mapToLong(e->e.charged).sum());
            assertEquals(workingBytes(OwnedContentLedger.ITEM_LIMIT),entries.stream().filter(e->e.kind==OwnedContentLedger.Kind.SCANNER_SCRATCH.ordinal()).mapToLong(e->e.charged).sum());assertTrue(store.status().pendingBytes<OwnedContentLedger.PENDING_LIMIT);
            final var result=owner.inspect(()->false);assertEquals(ContentClass.OPAQUE,result.contentClass());assertEquals(OwnedContentLedger.ITEM_LIMIT,result.length());assertArrayEquals(received.sha256(),result.sha256());assertEquals(1,store.status().scopes);
        }
    }
    @Test public void commonCapRefusesClassifierBeforeReaderProducerOrJournalMutation() throws Exception {
        try(final var disk=new OwnedInboundStorageTest.Disk()) {
            final var store=new OwnedContentStore(disk);final var staged=stage(store,bytes("plain"));
            store.reserve(store.operation(),OwnedContentLedger.Kind.SCANNER_SCRATCH,
                    OwnedContentLedger.PENDING_LIMIT-store.status().pendingBytes-workingBytes(staged.receipt.length())+1);
            final var before=disk.bytes();final long charged=store.status().pendingBytes;final int readers=disk.reopened;
            final var refusal=assertThrows(OwnedContentLedger.Refused.class,()->store.classification(staged.receipt));assertEquals(OwnedContentLedger.Reason.LIMIT,refusal.reason);
            assertArrayEquals(before,disk.bytes());assertEquals(charged,store.status().pendingBytes);assertEquals(readers,disk.reopened);assertEquals(0,store.status().scopes);
        }
    }
    @Test public void lateMimeIdentityAfterHeaderCountAndLineLimitsRefusesInEitherOrder() throws Exception {
        final var valid=new String(mime("Content-Type: text/html\r\n\r\n<html>x"),StandardCharsets.UTF_8);
        for(final var prefix:new String[]{"X-a: b\r\n".repeat(65),"X-a: "+"x".repeat(4097)+"\r\n"}) {
            final var late=bytes(prefix+valid);final var first=bytes(valid.replace("MIME-Version: 1.0\r\n","MIME-Version: 1.0\r\n"+prefix));
            refused(Refusal.INVALID_RAW_PAGE,late);refused(Refusal.INVALID_RAW_PAGE,first);
            assertThrows(IOException.class,()->ArchiveDocument.validateOwnedSnapshot(late,()->false));
            assertThrows(IOException.class,()->ArchiveDocument.validateOwnedSnapshot(first,()->false));
        }
    }
    @Test public void aggregateHeaderExhaustionKeepsLateIdentityAndActualBodyBoundaryDistinct() throws Exception {
        final var prefix=("X-a: "+"a".repeat(2300)+"\r\n").repeat(60);
        final var valid=new String(mime("Content-Type: text/html\r\n\r\n<html>x"),StandardCharsets.UTF_8);
        refused(Refusal.INVALID_RAW_PAGE,bytes(prefix+valid));
        refused(Refusal.INVALID_RAW_PAGE,bytes(valid.replace("MIME-Version: 1.0\r\n","MIME-Version: 1.0\r\n"+prefix)));
        assertEquals(ContentClass.OPAQUE,classify(bytes(prefix+"\r\nplain")));
        assertEquals(ContentClass.OPAQUE,classify(bytes(prefix+"\r\n"+valid)));
        assertEquals(ContentClass.OPAQUE,classify(bytes("ordinary body\n"+valid)));
        assertEquals(ContentClass.OPAQUE,classify(bytes("X-a: b\r\n".repeat(65)+"\r\nContent-Type: multipart/related")));
    }
    @Test public void quotedPrintableLongInternalAndTrailingBlanksRefuseWithinRetainedProducerProfile() throws Exception {
        final var spaces=" ".repeat(3*1024*1024);
        for(final var body:new String[]{"<html>"+spaces+"x","<html>"+spaces+"\r\nx","<html>"+"x".repeat(3*1024*1024)}) {
            final var encoded=mime("Content-Type: text/html\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n"+body);
            allocatedWithinProfile(encoded,Refusal.INVALID_RAW_PAGE,null);
        }
    }
    @Test public void cumulativeQuotedPrintablePartsReuseBoundedCounterInsteadOfBlankPayloadBuffers() throws Exception {
        final var body="<html>"+" ".repeat(1024*1024)+"x";
        final var part="Content-Type: text/html\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n"+body;
        final var all="MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x\r\n"
                +(part+"\r\n--x\r\n").repeat(3)+part+"\r\n--x--\r\n";
        allocatedWithinProfile(bytes(all),null,ContentClass.RAW_MHT);
    }
    @Test public void cancellationWhileCountingLongPendingQuotedPrintableBlanksReturnsNoClass() {
        final var file=mime("Content-Type: text/html\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n<html>"+" ".repeat(3*1024*1024)+"x");
        final var checks=new AtomicInteger();
        assertThrows(InterruptedIOException.class,()->identifyOwned(file,()->checks.incrementAndGet()>40));
    }
    private static void allocatedWithinProfile(byte[] file,Refusal expected,ContentClass accepted)throws Exception {
        // Regression for observed upstream payload producers; not a VM-heap or Android admission claim.
        // Public host interfaces only: Android's compile image deliberately lacks these classes.
        final var factory=Class.forName("java.lang.management.ManagementFactory");
        final var api=Class.forName("com.sun.management.ThreadMXBean");
        final var bean=factory.getMethod("getThreadMXBean").invoke(null);
        assertTrue("Exact host allocation-counter interface required",api.isInstance(bean));
        assertEquals(Boolean.TRUE,api.getMethod("isThreadAllocatedMemorySupported").invoke(bean));
        final var enabled=api.getMethod("isThreadAllocatedMemoryEnabled");
        if(!Boolean.TRUE.equals(enabled.invoke(bean)))
            api.getMethod("setThreadAllocatedMemoryEnabled",boolean.class).invoke(bean,true);
        assertEquals(Boolean.TRUE,enabled.invoke(bean));
        final var allocatedBytes=api.getMethod("getThreadAllocatedBytes",long.class);
        for(int i=0;i<20;i++)classify(mime("Content-Type: text/html\r\n\r\n<html>x"));
        final long id=Thread.currentThread().threadId(),before=(Long)allocatedBytes.invoke(bean,id);
        assertTrue("Available nonnegative allocation counter required",before>=0);
        if(expected!=null)refused(expected,file);else assertEquals(accepted,classify(file));
        final long after=(Long)allocatedBytes.invoke(bean,id);
        assertTrue("Available monotonic allocation counter required",after>=before);
        final long allocated=after-before;
        assertTrue("Known parser-producer regression allocated "+allocated,allocated<=PARSER_PAYLOAD_BYTES);
    }
    @Test public void streamingMatchesInMemoryAcrossShortReadsAndHtmlHeaderOrdering() throws Exception {
        final var post=SelectedPostCodec.create("https://saved.invalid/p","Author","2026",
                List.of(SelectedPostCodec.text("hello"),SelectedPostCodec.png(1,1,png()))).getWireBytes();
        assertEquals(ContentClass.SELECTED_POST,classifyShortStream(post,ArchiveLimits.current()));
        // HTML starting with header-shaped syntax followed by ambiguous MIME name must still classify as RAW_HTML.
        final var htmlTricky=bytes("<html>:foo\r\nContent-Type\r\n");
        assertEquals(ContentClass.RAW_HTML,classify(htmlTricky));
        assertEquals(ContentClass.RAW_HTML,classifyShortStream(htmlTricky,ArchiveLimits.current()));
        final var validMht=mime("Content-Type: text/html\r\n\r\n<html>ok");
        assertEquals(ContentClass.RAW_MHT,classifyShortStream(validMht,ArchiveLimits.current()));
        assertEquals(ContentClass.OPAQUE,classifyShortStream(new byte[0],ArchiveLimits.current()));
        assertEquals(ContentClass.OPAQUE,classifyShortStream(bytes("PURLPOSX"),ArchiveLimits.current()));
        assertEquals(ContentClass.OPAQUE,classifyShortStream(bytes("https://saved.invalid/archive.mht"),ArchiveLimits.current()));
        assertEquals(Refusal.AMBIGUOUS,assertThrows(Refused.class,()->classifyShortStream(bytes("PURL"),ArchiveLimits.current())).reason);
        assertEquals(Refusal.AMBIGUOUS,assertThrows(Refused.class,()->classifyShortStream(bytes("Content-Type text/html\r\n"),ArchiveLimits.current())).reason);
        assertEquals(Refusal.INVALID_RAW_PAGE,assertThrows(Refused.class,()->classifyShortStream(bytes("Content-Type: text/plain\r\n\r\nplain"),ArchiveLimits.current())).reason);
    }
    @Test public void streamingArchiveProfilesAdmit64And128MiBWhileRefusingOversizedPostsAndMalformedSpecials() throws Exception {
        final int mib=1024*1024;
        assertEquals(STREAMING_WORKING_BYTES,streamingWorkingBytes(0));
        assertEquals(workingBytes(SelectedPostCodec.MAX_PACKAGE_BYTES),streamingWorkingBytes(SelectedPostCodec.MAX_PACKAGE_BYTES));
        assertEquals(STREAMING_WORKING_BYTES,streamingWorkingBytes(SelectedPostCodec.MAX_PACKAGE_BYTES+1L));
        assertEquals(STREAMING_WORKING_BYTES,streamingWorkingBytes(64L*mib));
        assertEquals(STREAMING_WORKING_BYTES,streamingWorkingBytes(128L*mib));
        assertThrows(IllegalArgumentException.class,()->streamingWorkingBytes(128L*mib+1L));

        final var current=ArchiveLimits.LEGACY;
        final var cap64=ArchiveLimits.current();
        final var cap128=ArchiveLimits.future(128);
        assertEquals(ContentClass.RAW_MHT,identifyStream(()->syntheticMhtStream(16*mib,"binary"),16L*mib,current,()->false));
        assertEquals(Refusal.LIMIT,assertThrows(Refused.class,()->identifyStream(()->syntheticMhtStream(16*mib+1,"binary"),16L*mib+1L,current,()->false)).reason);
        assertEquals(ContentClass.RAW_MHT,identifyStream(()->syntheticMhtStream(64*mib,"binary"),64L*mib,cap64,()->false));
        assertEquals(Refusal.LIMIT,assertThrows(Refused.class,()->identifyStream(()->syntheticMhtStream(64*mib+1,"binary"),64L*mib+1L,cap64,()->false)).reason);
        assertEquals(ContentClass.RAW_MHT,identifyStream(()->syntheticMhtStream(128*mib,"binary"),128L*mib,cap128,()->false));
        assertEquals(Refusal.LIMIT,assertThrows(Refused.class,()->identifyStream(()->syntheticMhtStream(128*mib+1,"binary"),128L*mib+1L,cap128,()->false)).reason);

        // Oversized PURLPOST (>16 MiB) must fail as INVALID_SELECTED_POST without reading/allocating full payload or falling back to OPAQUE.
        final var postReads=new AtomicLong();
        final long overPost=SelectedPostCodec.MAX_PACKAGE_BYTES+1L;
        for(final var profile:new ArchiveLimits[]{cap64,cap128}) {
            postReads.set(0);
            assertEquals(Refusal.INVALID_SELECTED_POST,assertThrows(Refused.class,()->identifyStream(
                    ()->prefixThenZeroStream(bytes("PURLPOST"),overPost,postReads),overPost,profile,()->false)).reason);
            assertEquals(8L,postReads.get());
        }
        // Standalone HTML above 2 MiB still refuses in 128 MiB profile without relabeling opaque.
        assertEquals(Refusal.INVALID_RAW_PAGE,assertThrows(Refused.class,()->identifyStream(
                ()->prefixThenZeroStream(bytes("<html>"),ArchiveDocument.HTML_LIMIT+1L,new AtomicLong()),
                ArchiveDocument.HTML_LIMIT+1L,cap128,()->false)).reason);
        // Malformed base64 in a non-HTML resource part refuses in future archive profile.
        final var badBase64=bytes("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n"
                +"--x\r\nContent-Type: text/html\r\n\r\n<html>ok\r\n"
                +"--x\r\nContent-Type: image/png\r\nContent-Transfer-Encoding: base64\r\n\r\n!!!bad!!!\r\n--x--\r\n");
        assertEquals(Refusal.INVALID_RAW_PAGE,assertThrows(Refused.class,()->identifyStream(
                ()->new ByteArrayInputStream(badBase64),badBase64.length,cap64,()->false)).reason);
        // Huge ambiguous header line fails boundedly at byte 13 without scanning the full 64 MiB stream.
        final var headerReads=new AtomicLong();
        assertEquals(Refusal.AMBIGUOUS,assertThrows(Refused.class,()->identifyStream(
                ()->prefixThenZeroStream(bytes("Content-Type bad"),64L*mib,headerReads),64L*mib,cap64,()->false)).reason);
        assertTrue("Ambiguous header should stop within sniff prefix, read "+headerReads.get(),headerReads.get()<=4096L);
    }
    private static ContentClass classifyShortStream(byte[] data,ArchiveLimits limits)throws IOException {
        return identifyStream(()->new InputStream() {
            int pos;
            @Override public int read() { return pos>=data.length?-1:(data[pos++]&0xff); }
            @Override public int read(byte[] b,int off,int len) {
                if(len==0)return 0;if(pos>=data.length)return -1;
                final int n=Math.min(Math.min(len,3),data.length-pos);
                System.arraycopy(data,pos,b,off,n);pos+=n;return n;
            }
        },data.length,limits,()->false);
    }
    private static InputStream syntheticMhtStream(int totalLength,String partEncoding) {
        final var head=bytes("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n"
                +"--x\r\nContent-Type: text/html\r\n\r\n<html>ok\r\n"
                +"--x\r\nContent-Type: application/octet-stream\r\nContent-Transfer-Encoding: "+partEncoding+"\r\n\r\n");
        final var tail=bytes("\r\n--x--\r\n");
        final int bodyLen=totalLength-head.length-tail.length;
        if(bodyLen<0)throw new IllegalArgumentException("MHT length too small");
        return new InputStream() {
            int pos;
            @Override public int read() { final var one=new byte[1];return read(one,0,1)==-1?-1:(one[0]&0xff); }
            @Override public int read(byte[] b,int off,int len) {
                if(len==0)return 0;if(pos>=totalLength)return -1;
                int written=0;
                while(written<len && pos<totalLength) {
                    if(pos<head.length) {
                        final int n=Math.min(len-written,head.length-pos);
                        System.arraycopy(head,pos,b,off+written,n);pos+=n;written+=n;
                    } else if(pos<head.length+bodyLen) {
                        final int bodyPos=pos-head.length;
                        final int n=Math.min(len-written,head.length+bodyLen-pos);
                        Arrays.fill(b,off+written,off+written+n,(byte)'A');
                        for(int i=0;i<n;i++) {
                            final int bp=bodyPos+i;
                            if((bp&1023)==1023 && bp<bodyLen-1)b[off+written+i]='\n';
                        }
                        pos+=n;written+=n;
                    } else {
                        final int tailPos=pos-head.length-bodyLen;
                        final int n=Math.min(len-written,tail.length-tailPos);
                        System.arraycopy(tail,tailPos,b,off+written,n);pos+=n;written+=n;
                    }
                }
                return written;
            }
        };
    }
    private static InputStream prefixThenZeroStream(byte[] prefix,long totalLength,AtomicLong readCounter) {
        return new InputStream() {
            long pos;
            @Override public int read() { final var one=new byte[1];return read(one,0,1)==-1?-1:(one[0]&0xff); }
            @Override public int read(byte[] b,int off,int len) {
                if(len==0)return 0;if(pos>=totalLength)return -1;
                final int n=(int)Math.min(len,totalLength-pos);
                int out=0;
                if(pos<prefix.length) {
                    final int take=(int)Math.min(n,prefix.length-pos);
                    System.arraycopy(prefix,(int)pos,b,off,take);out+=take;pos+=take;
                }
                if(out<n) {
                    Arrays.fill(b,off+out,off+n,(byte)' ');pos+=(n-out);out=n;
                }
                readCounter.addAndGet(out);return out;
            }
        };
    }
    private record Staged(OwnedContentStore.InboundReceipt receipt,OwnedContentLedger.Operation action) { }
    private static Staged stage(OwnedContentStore store,byte[] b)throws Exception {
        final var action=store.operation();final var r=store.reserveInbound(action);store.registerWorker(r.worker);store.acceptInbound(r.worker,b.length);final var writer=store.inboundWriter(r.worker);
        for(int off=0;off<b.length;) {final int n=Math.min(OwnedContentLedger.INBOUND_WRITER_BYTES,b.length-off);writer.write(off,b,off,n);off+=n;}
        final var receipt=writer.closeVerified(b.length,sha256().digest(b));writer.retireArena();store.completeWorker(r.worker);return new Staged(receipt,action);
    }
    private static byte[] mime(String part) {return bytes("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x\r\n"+part+"\r\n--x--\r\n");}
    private static byte[] png()throws IOException {
        final var out=new ByteArrayOutputStream();out.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
        final var header=new ByteArrayOutputStream();final var d=new DataOutputStream(header);d.writeInt(1);d.writeInt(1);d.write(new byte[]{8,6,0,0,0});chunk(out,"IHDR",header.toByteArray());chunk(out,"IDAT",new byte[]{1});chunk(out,"IEND",new byte[0]);return out.toByteArray();
    }
    private static void chunk(ByteArrayOutputStream out,String kind,byte[] value)throws IOException {final var d=new DataOutputStream(out);final var type=bytes(kind);d.writeInt(value.length);d.write(type);d.write(value);final var crc=new CRC32();crc.update(type);crc.update(value);d.writeInt((int)crc.getValue());}
}
