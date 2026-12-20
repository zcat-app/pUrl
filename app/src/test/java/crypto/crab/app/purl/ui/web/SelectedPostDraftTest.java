package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import static org.junit.Assert.*;

public class SelectedPostDraftTest {
    private static SelectedPostDraft draft(String body) throws Exception {
        return new SelectedPostDraft(SelectedPostSource.read(("<!doctype html><html><body>"+body+"</body></html>")
                .getBytes(StandardCharsets.UTF_8), () -> false));
    }
    @Test public void savedTextAndImagesStartUnselectedWithNoInferredMetadata() throws Exception {
        final var d=draft("<p>Saved text</p><img src='data:image/png;base64,"+Base64.getEncoder().encodeToString(png())+"'>");
        assertEquals(2,d.candidates().size()); assertTrue(d.candidates().get(1).image());
        assertEquals(0,d.count()); assertEquals("",d.source()); assertEquals("",d.author()); assertEquals("",d.date());
        assertThrows(IllegalArgumentException.class,()->d.freeze(null));
    }
    @Test public void explicitRangesEditReorderRemoveProduceExactCompleteFinalRecords() throws Exception {
        final var d=draft("<p>prefix chosen suffix</p><p>second</p>");
        d.addText(0,7,13);d.addText(1,0,6);d.editText(1,"edited\ncomplete");d.move(1,0);
        final var first=d.freeze(null);assertEquals(List.of("edited\ncomplete","chosen"),texts(first));
        d.remove(1);final var next=d.freeze(null);assertEquals(List.of("edited\ncomplete"),texts(next));
        assertThrows(IllegalStateException.class,()->d.requireDecision(first));d.requireDecision(next);
    }
    @Test public void editingInvalidatesPriorDecisionButItsImmutableBytesRemainExact() throws Exception {
        final var d=draft("<p>original</p>");d.addText(0,0,8);final var first=d.freeze(null);
        final byte[] before=first.bytes();d.editText(0,"replacement");assertNull(d.decision());
        final var second=d.freeze(null);assertNotEquals(first.id(),second.id());assertArrayEquals(before,first.bytes());
        assertEquals(List.of("original"),texts(first));assertEquals(List.of("replacement"),texts(second));
        assertThrows(IllegalStateException.class,()->d.requireDecision(first));
    }
    @Test public void repeatPreviewRetainsOneDecisionForIdempotentKeep() throws Exception {
        final var d=draft("<p>chosen</p>");d.addText(0,0,6);final var a=d.freeze(null);
        assertSame(a,d.freeze(null));assertSame(a,d.decision());d.requireDecision(a);
        final byte[] b=a.bytes();b[0]=0;final byte[] h=a.digest();h[0]^=1;
        assertEquals('P',a.bytes()[0]);d.requireDecision(a);
    }
    @Test public void invalidEditsInvalidatePriorDecisionWithoutReplacingLastValidSelection() throws Exception {
        final var d=draft("<p>chosen</p>");d.addText(0,0,6);final var ready=d.freeze(null);
        assertThrows(IllegalArgumentException.class,()->d.editText(0,""));
        assertThrows(IllegalArgumentException.class,()->d.editText(0,"\u0000"));
        assertThrows(IllegalArgumentException.class,()->d.metadata("https://user:pass@example.org/","", ""));
        assertNull(d.decision());assertThrows(IllegalStateException.class,()->d.requireDecision(ready));
        assertEquals(List.of("chosen"),texts(d.freeze(null)));
    }
    @Test public void completeMetadataStaysInertAndChangingItInvalidatesPreview() throws Exception {
        final var d=draft("<p>chosen</p>");d.addText(0,0,6);final var old=d.freeze(null);
        d.metadata("https://example.invalid/post?q=a#b","unverified author","sender date");
        final var e=d.freeze(null).envelope();assertEquals("https://example.invalid/post?q=a#b",e.getSource());
        assertEquals("unverified author",e.getAuthor());assertEquals("sender date",e.getDate());
        assertThrows(IllegalStateException.class,()->d.requireDecision(old));
    }
    @Test public void senderNormalizationIsVisibleInExactFinalBytes() throws Exception {
        final var d=draft("<p>chosen</p>");d.addText(0,0,6);d.editText(0,"one\r\ntwo\rthree\u202E");
        assertEquals(List.of("one\ntwo\nthree\\u202e"),texts(d.freeze(null)));
    }
    @Test public void textRangeCannotSplitASupplementaryCharacter() throws Exception {
        final var d=draft("<p>a😀b</p>");
        assertThrows(IllegalArgumentException.class,()->d.addText(0,1,2));
        assertThrows(IllegalArgumentException.class,()->d.addText(0,2,3));
        d.addText(0,1,3);assertEquals(List.of("😀"),texts(d.freeze(null)));
    }
    @Test public void selectedTextLimitsRefuseWithoutTruncatingOrLosingPreviousRecords() throws Exception {
        final var text="x".repeat(32768);final var d=draft("<p>"+text+"</p>");
        for(int i=0;i<8;i++)d.addText(0,0,text.length());
        assertThrows(IllegalArgumentException.class,()->d.addText(0,0,1));assertEquals(8,d.count());
        assertThrows(IllegalArgumentException.class,()->d.editText(0,text+"x"));
        assertEquals(8,texts(d.freeze(null)).size());assertEquals(text,texts(d.freeze(null)).get(0));
    }
    @Test public void recordLimitAndInvalidRangeDoNotMutateSelection() throws Exception {
        final var d=draft("<p>x</p>");for(int i=0;i<64;i++)d.addText(0,0,1);
        final long generation=d.generation();assertThrows(IllegalArgumentException.class,()->d.addText(0,0,1));
        assertThrows(IllegalArgumentException.class,()->d.addText(0,0,2));
        assertEquals(generation,d.generation());assertEquals(64,d.freeze(null).envelope().getRecords().size());
    }
    @Test public void unsupportedAndMissingImagesCannotBeSelected() throws Exception {
        final var d=draft("<img src='https://missing.invalid/a.png'><img src='data:image/png;base64,AQID'>");
        assertEquals(2,d.candidates().size());assertFalse(d.candidates().get(0).image());assertFalse(d.candidates().get(1).image());
        assertThrows(IllegalArgumentException.class,()->d.addImage(0));assertThrows(IllegalArgumentException.class,()->d.addImage(1));
        assertEquals(0,d.count());
    }
    @Test public void failedImageDerivationLeavesSelectionAndAllowsExplicitFreshPreview() throws Exception {
        final var d=imageDraft();d.addImage(0);
        assertThrows(java.io.IOException.class,()->d.freeze((i,m,b)->{throw new java.io.IOException("decode refused");}));
        assertEquals(1,d.count());assertNull(d.decision());
        assertThrows(IllegalArgumentException.class,()->d.addImage(0));
    }
    @Test public void concurrentEditFencesALateDerivationResult() throws Exception { lateResult(false); }
    @Test public void cancellationFencesALateDerivationResult() throws Exception { lateResult(true); }
    private static void lateResult(boolean close) throws Exception {
        final var d=imageDraft();d.addImage(0);final var entered=new CountDownLatch(1);final var release=new CountDownLatch(1);
        final var error=new AtomicReference<Throwable>();
        final var t=new Thread(()->{try{d.freeze((i,m,b)->{
            entered.countDown();try{if(!release.await(2,TimeUnit.SECONDS))throw new java.io.IOException("test deadline");}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException(e);}
            return SelectedPostCodec.png(1,1,png());
        });}catch(Throwable e){error.set(e);}});
        t.start();try{assertTrue(entered.await(2,TimeUnit.SECONDS));if(close)d.close();else d.remove(0);}
        finally{release.countDown();t.join(2500);}
        assertFalse(t.isAlive());assertTrue(error.get() instanceof IllegalStateException);
        if(!close)assertNull(d.decision());
    }
    @Test public void retainingTheOwnerDoesNotReplayWorkAndNewOwnerRestoresNoDecision() throws Exception {
        final var retained=draft("<p>chosen</p>");retained.addText(0,0,6);final var exact=retained.freeze(null);
        final var reattached=retained;assertSame(exact,reattached.decision());
        final var afterLoss=draft("<p>chosen</p>");assertEquals(0,afterLoss.count());assertNull(afterLoss.decision());
        retained.close();assertThrows(IllegalStateException.class,()->retained.requireDecision(exact));
    }
    @Test public void streamingSourceBorrowIsScrubbedAndLateGenerationCannotUseIt() throws Exception {
        final var d=imageDraft();d.addImage(0);final var content=d.snapshot();final var held=new byte[1][];
        assertEquals("image/png",d.withSource(content,0,(mime,w,h,bytes)->{
            assertEquals(1,w);assertEquals(1,h);assertTrue(bytes.length>8);held[0]=bytes;return mime;
        }));
        assertArrayEquals(new byte[held[0].length],held[0]);d.edited();
        assertThrows(IllegalStateException.class,()->d.withSource(content,0,(m,w,h,b)->{fail("Stale source consumed");return null;}));
        assertThrows(IllegalStateException.class,()->d.copySource(content,0,(b,o,l)->fail("Stale stream consumed"),()->false));
    }
    @Test public void streamingCopySourceReportsExactLengthAndValidatesGeneration() throws Exception {
        final var d=imageDraft();d.addImage(0);final var content=d.snapshot();
        final int expected=d.sourceLength(content,0);assertTrue(expected>8);
        final var out=new ByteArrayOutputStream();
        d.copySource(content,0,out::write,()->false);
        assertEquals(expected,out.size());
        assertArrayEquals(png(),out.toByteArray());
        d.edited();
        assertThrows(IllegalStateException.class,()->d.sourceLength(content,0));
    }
    @Test public void explicitReeditRestoresOnlyRetainedSelectionAndNewOwnerStartsEmpty() throws Exception {
        final var original=draft("<p>chosen text</p>");original.addText(0,0,6);original.editText(0,"chosen edit");
        original.metadata("https://example.invalid/","sender","date");final var retained=original.snapshot();original.close();
        final var next=draft("<p>chosen text</p>");assertEquals(0,next.count());next.restore(retained);
        assertEquals(List.of("chosen edit"),texts(next.freeze(null)));assertEquals("sender",next.author());
        assertThrows(IllegalStateException.class,()->next.requireContent(retained));
        assertThrows(IllegalStateException.class,()->next.restore(retained));
    }
    @Test public void retiredQuarantineRejectsAllNewCopiesWithoutChangingCallerOriginal() throws Exception {
        final var original="<!doctype html><html><body><p>original</p></body></html>".getBytes(StandardCharsets.UTF_8);
        final var before=original.clone();final var q=SelectedPostSource.read(original,()->false);final var part=q.parts().get(0);
        q.close();q.close();assertArrayEquals(before,original);
        assertThrows(IllegalStateException.class,q::original);assertThrows(IllegalStateException.class,q::parts);
        assertThrows(IllegalStateException.class,q::entries);assertThrows(IllegalStateException.class,part::bytes);
    }
    private static SelectedPostDraft imageDraft() throws Exception {
        return draft("<img src='data:image/png;base64,"+Base64.getEncoder().encodeToString(png())+"'>");
    }
    private static List<String> texts(SelectedPostDraft.Decision d){return d.envelope().getRecords().stream().map(SelectedPostCodec.Record::getText).toList();}
    private static byte[] png() throws java.io.IOException {
        final var out=new ByteArrayOutputStream();final var d=new DataOutputStream(out);
        d.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
        final var ihdr=new ByteArrayOutputStream();final var h=new DataOutputStream(ihdr);h.writeInt(1);h.writeInt(1);h.write(new byte[]{8,6,0,0,0});
        chunk(d,"IHDR",ihdr.toByteArray());final var data=new ByteArrayOutputStream();
        try(final var z=new DeflaterOutputStream(data)){z.write(new byte[]{0,(byte)255,0,0,(byte)255});}
        chunk(d,"IDAT",data.toByteArray());chunk(d,"IEND",new byte[0]);return out.toByteArray();
    }
    private static void chunk(DataOutputStream out,String name,byte[] data) throws java.io.IOException {
        final byte[] type=name.getBytes(StandardCharsets.US_ASCII);out.writeInt(data.length);out.write(type);out.write(data);
        final var crc=new CRC32();crc.update(type);crc.update(data);out.writeInt((int)crc.getValue());
    }
}
