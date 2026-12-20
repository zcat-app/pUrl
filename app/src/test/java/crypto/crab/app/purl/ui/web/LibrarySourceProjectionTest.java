package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.utils.ViewerDestination.Kind.*;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.ViewerDestination;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public final class LibrarySourceProjectionTest {
    private static OwnedLibraryClient.Item item(long id,long length,int digest,OwnedLibraryClient.Kind kind) {
        final byte[] bytes=new byte[32];bytes[0]=(byte)digest;return new OwnedLibraryClient.Item(id,kind,length,bytes);
    }
    private static OwnedLibraryClient.Item raw(long id,int digest){return item(id,80,digest,OwnedLibraryClient.Kind.RAW_PAGE);}
    @Test public void exactDigestContentReusesButChangedAndRemovedItemsDoNot() throws Exception {
        final var calls=new AtomicInteger();final var a=raw(1,1);final var b=raw(2,2);
        final var first=LibrarySourceProjection.refresh(List.of(a,b),Map.of(),null,null,true,false,v->{calls.incrementAndGet();return ORDINARY;});
        assertEquals(2,calls.get());
        final var same=raw(1,1);final var changed=raw(2,3);
        final var second=LibrarySourceProjection.refresh(List.of(same,changed),first,null,null,true,false,v->{calls.incrementAndGet();return UNSUPPORTED_I2P;});
        assertEquals(3,calls.get());assertSame(first.get(1L),second.get(1L));
        assertEquals(ORDINARY,LibrarySourceProjection.source(second,same));assertEquals(UNSUPPORTED_I2P,LibrarySourceProjection.source(second,changed));
        assertNull(LibrarySourceProjection.source(second,b));
        final var removed=LibrarySourceProjection.refresh(List.of(changed),second,null,null,false,false,v->{throw new AssertionError("No scan");});
        assertFalse(removed.containsKey(1L));
        try{removed.clear();fail();}catch(UnsupportedOperationException expected){ }
    }
    @Test public void rawSeedMustMatchExactIdentityAndNeverReadsItAgain() throws Exception {
        final var a=raw(1,1);final var other=raw(2,2);final var calls=new AtomicInteger();
        final var entries=LibrarySourceProjection.refresh(List.of(raw(1,1),other),Map.of(),a,ONION,true,false,v->{calls.incrementAndGet();return ORDINARY;});
        assertEquals(1,calls.get());assertEquals(ONION,LibrarySourceProjection.source(entries,a));
        assertEquals(ORDINARY,LibrarySourceProjection.source(entries,other));
        final var different=LibrarySourceProjection.refresh(List.of(raw(1,9)),Map.of(),a,ONION,true,false,v->UNSUPPORTED_I2P);
        assertEquals(UNSUPPORTED_I2P,LibrarySourceProjection.source(different,raw(1,9)));
    }
    @Test public void unavailableIsDistinctFromParsedUnknownAndExplicitReloadMayRetry() throws Exception {
        final var a=raw(1,1);final var b=raw(2,2);final var calls=new AtomicInteger();
        final var first=LibrarySourceProjection.refresh(List.of(a,b),Map.of(),null,null,true,false,v->v.id()==1?null:INVALID);
        assertNull(LibrarySourceProjection.source(first,a));assertEquals(INVALID,LibrarySourceProjection.source(first,b));
        final var held=LibrarySourceProjection.refresh(List.of(a,b),first,null,null,true,false,v->{throw new AssertionError("Unavailable cached until explicit Reload");});
        final var retried=LibrarySourceProjection.refresh(List.of(a,b),held,null,null,true,true,v->{calls.incrementAndGet();return ORDINARY;});
        assertEquals(1,calls.get());assertEquals(ORDINARY,LibrarySourceProjection.source(retried,a));assertEquals(INVALID,LibrarySourceProjection.source(retried,b));
    }
    @Test public void cancelledMetadataRefreshNeverStartsPayloadScansAndPostAttributionStaysInert() throws Exception {
        final var a=raw(1,1);final var b=raw(2,2);final var post=item(3,80,3,OwnedLibraryClient.Kind.SELECTED_POST);
        final var first=LibrarySourceProjection.refresh(List.of(a),Map.of(),null,null,true,false,v->ONION);
        final var cancelled=LibrarySourceProjection.refresh(List.of(a,b,post),first,null,null,false,true,v->{throw new AssertionError("Cancellation cannot restart a scan");});
        assertEquals(2,cancelled.size());assertEquals(ONION,LibrarySourceProjection.source(cancelled,a));assertNull(LibrarySourceProjection.source(cancelled,b));assertNull(LibrarySourceProjection.source(cancelled,post));
        final var empty=LibrarySourceProjection.refresh(List.of(post),Map.of(),post,ONION,true,true,v->{throw new AssertionError("Attribution is inert");});assertTrue(empty.isEmpty());
    }
    @Test public void originalReadAndCancellationFailuresPropagateRatherThanFabricatingLabels() throws Exception {
        final var original=new IOException("Original reader failed");
        try{LibrarySourceProjection.refresh(List.of(raw(1,1)),Map.of(),null,null,true,false,v->{throw original;});fail();}
        catch(IOException observed){assertSame(original,observed);}
    }
    @Test public void boundsAndDuplicateMetadataRefuseBeforeReads() throws Exception {
        final var calls=new AtomicInteger();final LibrarySourceProjection.Reader reader=v->{calls.incrementAndGet();return ORDINARY;};
        for(final var invalid:List.of(List.of(raw(1,1),raw(1,2)),List.of(item(1,0,1,OwnedLibraryClient.Kind.RAW_PAGE)),List.of(item(1,crypto.crab.app.purl.model.ArchiveLimits.current().supportedBytes+1L,1,OwnedLibraryClient.Kind.RAW_PAGE)),
                java.util.stream.LongStream.rangeClosed(1,129).mapToObj(id->raw(id,1)).toList())){
            try{LibrarySourceProjection.refresh(invalid,Map.of(),null,null,true,false,reader);fail();}catch(IOException expected){ }
        }
        assertEquals(0,calls.get());
    }
    @Test public void existingLargeRawDoesNotHideSmallerItemsAfterLowering() throws Exception {
        final var limits = crypto.crab.app.purl.model.ArchiveLimitsTest.lowerAllowance();
        final var large = item(1, 128L*1024*1024, 1, OwnedLibraryClient.Kind.RAW_PAGE);
        final var small = raw(2, 2);
        final var rows = LibrarySourceProjection.refresh(List.of(large, small), Map.of(), null, null,
                true, false, value -> value == large ? null : ORDINARY, limits);
        assertEquals(2, rows.size());
        assertNull(LibrarySourceProjection.source(rows, large));
        assertEquals(ORDINARY, LibrarySourceProjection.source(rows, small));
        final var invalid = item(3, large.length() + 1, 3, OwnedLibraryClient.Kind.RAW_PAGE);
        assertThrows(IOException.class, () -> LibrarySourceProjection.refresh(List.of(small, invalid),
                Map.of(), null, null, true, false, value -> {throw new AssertionError();}, limits));
    }
    @Test public void actualParserUsesOnlyDeclaredMainSourceNeverFilenameOrOutgoingLinks() throws Exception {
        final String onion="pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion";
        for(final var example:List.of(new String[]{"https://example.com/",ORDINARY.name()},new String[]{"http://"+onion+"/",ONION.name()},new String[]{"http://demo.i2p/",UNSUPPORTED_I2P.name()})){
            final byte[] bytes=mht(example[0]);
            final var parsed=ArchiveDocument.read(new ByteArrayInputStream(bytes),()->false);
            assertEquals(ViewerDestination.Kind.valueOf(example[1]),parsed.sourceKind);
        }
        final byte[] html="<!doctype html><html><a href='http://demo.i2p/'>Outgoing, not source</a></html>".getBytes(StandardCharsets.UTF_8);
        assertEquals(INVALID,ArchiveDocument.read(new ByteArrayInputStream(html),()->false).sourceKind);
    }
    private static byte[] mht(String source){return ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=owned\r\n\r\n--owned\r\nContent-Type: text/html; charset=utf-8\r\nContent-Location: "+source+"\r\n\r\n<html><a href='http://outgoing.i2p/'>link</a></html>\r\n--owned--\r\n").getBytes(StandardCharsets.UTF_8);}
}
