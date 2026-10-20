package crypto.crab.app.purl.ui.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.Test;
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
}
