package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.Test;
import java.util.concurrent.*;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.OwnedLibraryTest;
import static org.junit.Assert.*;

/** Source/stream policy only. These tests cannot attest WebView or a backup transport. */
public class RawSavedPageTest {
    @Test public void sourceCategoryStaysWithOriginalBytesRatherThanTheVirtualRendererHost() throws Exception {
        final var bytes = ArchiveLinksCorpus.archive("<p>Saved source</p>", "https://site.i2p/page");
        final var before = bytes.clone();
        try (final var page = RawSavedPage.read(bytes, () -> false)) {
            assertTrue(okhttp3.HttpUrl.get(page.base).host().endsWith(".purl-snapshot.invalid"));
            assertEquals(crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P, page.document.sourceKind);
        }
        assertArrayEquals("A display label cannot rewrite the retained archive", before, bytes);
    }
    private static final byte[] HTML="<!doctype html><html><body><p hidden>whole raw content</p><script>inert()</script><img src='cid:pixel'><a href='next'>Next</a></body></html>".getBytes(StandardCharsets.UTF_8);
    private static String part(String mime,String id,String location,byte[] bytes){return "Content-Type: "+mime+"\r\nContent-ID: <"+id+">\r\nContent-Location: "+location+"\r\nContent-Transfer-Encoding: base64\r\n\r\n"+Base64.getMimeEncoder(76,new byte[]{13,10}).encodeToString(bytes)+"\r\n";}
    private static byte[] mime(String... parts){return ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=R\r\n\r\n--R\r\n"+String.join("--R\r\n",parts)+"--R--\r\n").getBytes(StandardCharsets.US_ASCII);}
    private static RawSavedPage saved(String... resources) throws IOException {
        final var all=new String[resources.length+1];all[0]=part("text/html; charset=UTF-8","root","https://saved.invalid/folder/page",HTML);
        System.arraycopy(resources,0,all,1,resources.length);return RawSavedPage.read(mime(all),()->false);
    }
    @Test public void exactOriginalRootSurvivesCallerScrubAndIsOneUsePerRenderer() throws Exception {
        final var original=HTML.clone();try(final var page=RawSavedPage.read(original,()->false)){
            java.util.Arrays.fill(original,(byte)0);final long renderer=page.beginRenderer();
            try(final var root=page.main(renderer,"GET",page.base)){assertNotNull(root);assertArrayEquals(HTML,root.readAllBytes());}
            assertNull(page.main(renderer,"GET",page.base));assertNull(page.main(renderer,"GET","https://other.invalid/"));
            page.rendererDestroyed(renderer);assertThrows(IOException.class,()->page.main(renderer,"GET",page.base));
            final long replacement=page.beginRenderer();try(final var root=page.main(replacement,"GET",page.base)){assertArrayEquals(HTML,root.readAllBytes());}page.rendererDestroyed(replacement);
        }
    }
    @Test public void savedCidAndHttpAliasesShareOnlyTheOriginalBytes() throws Exception {
        final var pixel=new byte[]{4,3,2,1};try(final var page=saved(part("image/png","pixel","pixel",pixel))){
            final long renderer=page.beginRenderer();
            for(final var name:new String[]{"cid:pixel","https://saved.invalid/folder/pixel#fragment"})try(final var resource=page.open(renderer,"GET",name)){assertNotNull(resource);assertEquals("image/png",resource.mime);assertArrayEquals(pixel,resource.readAllBytes());}
            assertEquals("https://saved.invalid/folder/next",page.document.index.links.get(0).url);page.rendererDestroyed(renderer);
        }
    }
    @Test public void canonicalAliasCollisionIsRefusedWithoutHidingIndependentCid() throws Exception {
        try(final var page=saved(part("image/png","first","https://saved.invalid:443/pixel",new byte[]{1}),part("image/png","second","https://saved.invalid/pixel",new byte[]{2}))){
            final long renderer=page.beginRenderer();assertNull(page.open(renderer,"GET","https://saved.invalid/pixel"));
            try(final var first=page.open(renderer,"GET","cid:first")){assertEquals(1,first.read());}page.rendererDestroyed(renderer);
        }
    }
    @Test public void unknownMethodsProvidersFilesFramesAndExecutablePartsNeverBecomeResources() throws Exception {
        try(final var page=saved(part("application/javascript","script","script.js",new byte[]{1}),part("text/html","frame","frame",HTML))){
            final long renderer=page.beginRenderer();
            for(final var target:new String[]{"file:///private/path","content://another/provider","https://missing.invalid/pixel","cid:missing","cid:script","cid:frame"})assertNull(page.open(renderer,"GET",target));
            assertNull(page.open(renderer,"POST",page.base));assertNull(page.main(renderer,"POST",page.base));page.rendererDestroyed(renderer);
        }
    }
    @Test public void destructionFencesOriginalOpenReadersBeforeReleasingOwner() throws Exception {
        final var page=saved(part("image/png","pixel","pixel",new byte[]{1,2}));final long renderer=page.beginRenderer();
        final var reader=page.open(renderer,"GET","cid:pixel");assertEquals(1,reader.read());
        assertThrows(IOException.class,page::close);assertThrows(IOException.class,page::beginRenderer);
        page.rendererDestroyed(renderer);assertFalse(page.hasRenderer());assertThrows(IOException.class,reader::read);
        page.close();page.close();assertThrows(IOException.class,page::beginRenderer);
    }
    @Test public void activeResourceAdmissionIsFiniteAndClosedSlotsCanBeReused() throws Exception {
        try(final var page=saved(part("image/png","pixel","pixel",new byte[]{1}))){
            final long renderer=page.beginRenderer();final var readers=new java.util.ArrayList<RawSavedPage.Resource>();
            for(int i=0;i<32;i++){final var resource=page.open(renderer,"GET","cid:pixel");assertNotNull(resource);readers.add(resource);}
            assertThrows(RawSavedPage.Limit.class,()->page.open(renderer,"GET","cid:pixel"));readers.remove(0).close();assertNotNull(page.open(renderer,"GET","cid:pixel"));page.rendererDestroyed(renderer);
        }
    }
    @Test public void malformedOrCancelledPreparationNeverReturnsAnOwner() {
        assertThrows(IOException.class,()->RawSavedPage.read(new byte[]{1,2,3},()->false));
        assertThrows(IOException.class,()->RawSavedPage.read(HTML,()->true));
    }
    @Test public void nonHtmlCharsetBelongsOnlyToNewResourceMetadata() throws Exception {
        byte[] data = mime(part("text/html; charset=UTF-8", "root", "https://saved.invalid/", HTML),
                part("text/css; charset=windows-1252", "style", "sheet.css", new byte[]{'a'}));
        for (var legacy : new ArchiveDocument.Source[]{ArchiveDocument.source(data, () -> false),
                ArchiveDocument.rawSource(data, () -> false)}) {
            assertEquals("UTF-8", legacy.root.charset);
            assertNull(legacy.parts.get(1).charset);
        }
        try (var page = RawSavedPage.read(data, () -> false)) {
            long renderer = page.beginRenderer();
            try (var sheet = page.open(renderer, "GET", "https://saved.invalid/sheet.css")) {
                assertNotNull(sheet);
                assertNull(sheet.charset);
            } finally { page.rendererDestroyed(renderer); }
        }
        var streamed = ArchiveDocument.stream(new java.io.ByteArrayInputStream(data),
                crypto.crab.app.purl.model.ArchiveLimits.current(), ArchiveDocument.INPUT_LIMIT,
                new java.io.ByteArrayOutputStream(), () -> false);
        assertEquals("UTF-8", streamed.charset);
        assertEquals("windows-1252", streamed.resources.get(0).charset);
    }

    @Test public void rootCharsetAndBytesAreNotReencodedToMakeAnIndexAvailable() throws Exception {
        final byte[] legacy="<html><meta charset=windows-1252><body>Café</body></html>".getBytes(java.nio.charset.Charset.forName("windows-1252"));
        try(final var page=RawSavedPage.read(mime(part("text/html; charset=windows-1252","root","https://saved.invalid/",legacy)),()->false)){
            final long renderer=page.beginRenderer();try(final var root=page.main(renderer,"GET",page.base)){assertEquals("windows-1252",root.charset);assertArrayEquals(legacy,root.readAllBytes());}page.rendererDestroyed(renderer);
        }
    }
    @Test public void freshVirtualOriginMapsOnlyItsExactSavedRootSchemePortAndRelativePath() throws Exception {
        try(final var page=saved(part("image/png","pixel","pixel",new byte[]{7}))){
            final long renderer=page.beginRenderer();final var virtual=okhttp3.HttpUrl.get(page.base);
            assertNotEquals("saved.invalid",virtual.host());assertTrue(virtual.host().endsWith(".purl-snapshot.invalid"));
            final var relative=virtual.resolve("pixel");assertNotNull(relative);
            try(final var resource=page.open(renderer,"GET",relative.toString())){assertNotNull(resource);assertEquals(7,resource.read());}
            assertNull(page.open(renderer,"GET",relative.newBuilder().scheme("http").build().toString()));
            assertNull(page.open(renderer,"GET",relative.newBuilder().port(444).build().toString()));
            assertNull(page.open(renderer,"GET",relative.newBuilder().host("other.invalid").build().toString()));page.rendererDestroyed(renderer);
        }
        try(final var page=RawSavedPage.read(HTML,()->false)){
            final long renderer=page.beginRenderer();assertNull(page.open(renderer,"GET",okhttp3.HttpUrl.get(page.base).resolve("pixel").toString()));page.rendererDestroyed(renderer);
        }
    }
    @Test public void closedStreamsNeverRefundCumulativeRendererGrantsOrReturnATruncatedPart() throws Exception {
        final var pixels=new byte[16384];
        try(final var page=saved(part("image/png","pixel","pixel",pixels))){
            final long renderer=page.beginRenderer();
            for(int i=0;i<2;i++)try(final var resource=page.open(renderer,"GET","cid:pixel")){assertEquals(pixels.length,resource.readAllBytes().length);}
            assertThrows(RawSavedPage.Limit.class,()->page.open(renderer,"GET","cid:pixel"));
            page.rendererDestroyed(renderer);final long replacement=page.beginRenderer();
            try(final var resource=page.open(replacement,"GET","cid:pixel")){assertEquals(pixels.length,resource.readAllBytes().length);}page.rendererDestroyed(replacement);
        }
    }
    @Test public void rawPartBoundsDoNotSilentlyApplySelectedRasterLimits() throws Exception {
        final byte[] large=new byte[4*1024*1024+1];final var wire=mime(part("text/html; charset=UTF-8","root","https://saved.invalid/",HTML),part("image/png","pixel","pixel",large));
        assertThrows(IOException.class,()->ArchiveDocument.source(wire,()->false));
        try(final var page=RawSavedPage.read(wire,()->false)){
            final long renderer=page.beginRenderer();try(final var resource=page.open(renderer,"GET","cid:pixel")){assertEquals(large.length,resource.readAllBytes().length);}page.rendererDestroyed(renderer);
        }
    }

    private static RawSavedPage restored(ThreadPoolExecutor owner,RawSavedPage.Frames frames,String... parts)throws IOException{
        var bytes=mime(parts);
        var item=new OwnedLibraryClient.Item(1,OwnedLibraryClient.Kind.RAW_PAGE,bytes.length,ArchiveWalk.sha256().digest(bytes));
        return RawSavedPage.restore(OwnedLibraryTest.rawIndex(new String(bytes,StandardCharsets.US_ASCII)),item,owner,frames,()->true,()->false);
    }
    @Test public void virtualOriginOverheadIsNotChargedToSavedRelativeLocations()throws Exception{
        String origin="https://a.com";
        String root=part("text/html","root",origin+"/page",HTML);
        for(int length:new int[]{2034,2048,2049}){
            String path="/"+"x".repeat(length-origin.length()-1);
            var worker=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
            try(var page=restored(worker,i->new byte[]{7},root,part("image/png","image",path,new byte[]{7}))){
                long token=page.beginRenderer();
                String virtual=page.base.substring(0,page.base.length()-5);
                String host=virtual.substring("https://".length());
                if(length>2048)assertNull(page.open(token,"GET",virtual+path));
                else{
                    try(var stream=page.open(token,"GET",virtual+path)){assertEquals(7,stream.read());}
                    for(String bad:new String[]{"http://"+host,virtual+":444",virtual+":",virtual+":0443",
                            "https://user@"+host,"https://@"+host,"https://"+host+".evil","https://%"+host})
                        assertNull(bad,page.open(token,"GET",bad+path));
                }
                page.rendererDestroyed(token);
            }finally{worker.shutdownNow();}
        }
    }
    @Test public void omittedAndRootAliasesStillDisqualifyAmbiguousResources()throws Exception{
        var root=part("text/html","root","https://saved.invalid/page",HTML);
        String image=part("image/png","image","https://saved.invalid:443/pixel",new byte[]{7});
        String video=part("video/mp4","video","pixel",new byte[]{9});
        String conflict=part("image/png","alias","page",new byte[]{4});
        for(boolean reverse:new boolean[]{true,false}){
            var worker=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
            try(var page=restored(worker,i->new byte[]{7,4},root,reverse?image:video,reverse?video:image,conflict)){
                long token=page.beginRenderer();
                assertNull(page.open(token,"GET","https://saved.invalid/pixel"));
                assertNull(page.open(token,"GET","https://saved.invalid/page"));
                assertNull(page.open(token,"GET","cid:video"));
                try(var data=page.open(token,"GET","cid:image")){assertEquals(7,data.read());}
                page.rendererDestroyed(token);
            }finally{worker.shutdownNow();}
        }
    }
    @Test public void blockedRpcCannotPublishAfterDestructionOrBeOvertakenByCleanup()throws Exception{
        var start=new CountDownLatch(1);var gate=new CountDownLatch(1);
        var worker=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
        var renderer=Executors.newSingleThreadExecutor();
        try(var page=restored(worker,i->{
            start.countDown();
            try{if(!gate.await(10,TimeUnit.SECONDS))throw new IOException("test timeout");}
            catch(InterruptedException e){throw new IOException(e);}
            return new byte[]{7};
        },part("text/html","root","https://saved.invalid/page",HTML),part("image/png","image","pixel",new byte[]{7}))){
            long token=page.beginRenderer();var stream=page.open(token,"GET","cid:image");
            var result=renderer.submit(()->assertThrows(IOException.class,()->stream.read()));
            assertTrue(start.await(5,TimeUnit.SECONDS));
            page.revoke(token);result.get(2,TimeUnit.SECONDS);
            assertTrue(page.hasRenderer());assertThrows(IOException.class,page::close);
            page.rendererDestroyed(token);
            var retirement=worker.submit(()->{page.close();return true;});
            assertFalse(retirement.isDone());gate.countDown();assertTrue(retirement.get(2,TimeUnit.SECONDS));
        }finally{gate.countDown();worker.shutdownNow();renderer.shutdownNow();}
    }
    @Test public void changedAndTruncatedRepliesCannotSupplyAnyPrefix()throws Exception{
        for(byte[] reply:new byte[][]{{9,8},{7}}){
            var owner=(ThreadPoolExecutor)Executors.newFixedThreadPool(1);
            try(var page=restored(owner,i->reply,part("text/html","root","https://saved.invalid/page",HTML),
                    part("image/png","image","pixel",new byte[]{7,8}))){
                long token=page.beginRenderer();var data=page.open(token,"GET","cid:image");
                byte[] target={1,2};
                assertThrows(IOException.class,()->data.read(target));assertArrayEquals(new byte[]{1,2},target);
                assertFalse(page.current(token));page.rendererDestroyed(token);
            }finally{owner.shutdownNow();}
        }
    }
    @Test public void retirementEpochAdvancesAcrossRendererCyclesAndClose()throws Exception{
        var page=saved(part("image/png","pixel","pixel",new byte[]{1}));
        long initial=page.retirementEpoch();
        long first=page.beginRenderer();
        long active=page.retirementEpoch();
        assertTrue(active>initial);
        page.rendererDestroyed(first);
        long retiredFirst=page.retirementEpoch();
        assertTrue(retiredFirst>active);
        assertEquals(retiredFirst,page.retirementEpoch());
        long second=page.beginRenderer();
        assertTrue(page.retirementEpoch()>retiredFirst);
        page.rendererDestroyed(second);
        long retiredSecond=page.retirementEpoch();
        assertTrue(retiredSecond>retiredFirst);
        page.close();
        assertTrue(page.retirementEpoch()>retiredSecond);
    }
}
