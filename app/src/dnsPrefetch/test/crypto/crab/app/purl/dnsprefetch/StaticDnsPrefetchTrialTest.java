package crypto.crab.app.purl.dnsprefetch;

import static org.junit.Assert.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public final class StaticDnsPrefetchTrialTest {
    private static final String PREFIX = "<!doctype html><html><head>";
    private static final String SUFFIX = "</head><body>Čeština 日本語 🙂</body></html>";

    private static String filter(String source) throws IOException {
        return new String(StaticDnsPrefetchTrial.filter(source.getBytes(StandardCharsets.UTF_8), () -> false).bytes,
                StandardCharsets.UTF_8);
    }

    @Test public void changesOnlyActualRelAttributePreservingSurroundingBytes() throws Exception {
        final String before = PREFIX + "\r\n<LINK id='hint' ReL = 'DNS-PREFETCH' href='//fresh.example.com'>\r\n" + SUFFIX;
        assertEquals(PREFIX + "\r\n<LINK id='hint' ReL=\"\" href='//fresh.example.com'>\r\n" + SUFFIX, filter(before));
    }

    @Test public void preservesStylesheetAndOtherRelationsOnSameElement() throws Exception {
        assertEquals(PREFIX + "<link rel=\"stylesheet alternate\" href='/style.css'>" + SUFFIX,
                filter(PREFIX + "<link rel='stylesheet DNS-prefetch alternate' href='/style.css'>" + SUFFIX));
    }

    @Test public void supportsUnquotedAndEntityEncodedRelations() throws Exception {
        assertEquals(PREFIX + "<link rel=\"\" href=//fresh.example.com>" + SUFFIX,
                filter(PREFIX + "<link rel=dns-prefetch href=//fresh.example.com>" + SUFFIX));
        assertEquals(PREFIX + "<link rel=\"stylesheet\" href=x>" + SUFFIX,
                filter(PREFIX + "<link rel='dns&#45;prefetch&#x20;stylesheet' href=x>" + SUFFIX));
    }

    @Test public void preservesUnsafeCharactersAsAttributeTextWithoutCreatingMarkup() throws Exception {
        assertEquals(PREFIX + "<link rel=\"x&amp;&quot;&lt;&gt;\" href=x>" + SUFFIX,
                filter(PREFIX + "<link rel='dns-prefetch x&amp;&quot;&lt;&gt;' href=x>" + SUFFIX));
    }

    @Test public void leavesScriptsJsonStylesCommentsAndTextUnchanged() throws Exception {
        final String source = PREFIX + "<!-- <link rel=dns-prefetch href=//comment.example.com> -->"
                + "<script>const s=\"<link rel='dns-prefetch' href='//script.example.com'>\";</script>"
                + "<script type='application/json'>{\"key\":\"<link rel=dns-prefetch>\"}</script>"
                + "<style>/* <link rel=dns-prefetch> */</style>" + SUFFIX;
        assertEquals(source, filter(source));
    }

    @Test public void preservesCspProtectedScriptBytesExactly() throws Exception {
        final String script = "<script nonce='a'>\r\nwindow.fixture = 'č';\n</script>";
        final String source = PREFIX + "<meta http-equiv='Content-Security-Policy' content=\"script-src 'sha256-fixture'\">"
                + script + "<link rel=dns-prefetch href=//x.example.com>" + SUFFIX;
        assertEquals(source.replace("rel=dns-prefetch", "rel=\"\""), filter(source));
    }

    @Test public void doesNotTouchOtherElementsOrSimilarRelationNames() throws Exception {
        final String source = PREFIX + "<link rel='preconnect preload x-dns-prefetch' href=x>"
                + "</head><body><a rel=dns-prefetch href=x>link</a><textarea><link rel=dns-prefetch></textarea></body></html>";
        assertEquals(source, filter(source));
    }

    @Test public void preservesBomAndNonAsciiBytesOutsidePatch() throws Exception {
        final String source = "\ufeff" + PREFIX + "<link title='🙂' rel='dns-prefetch' href=x>" + SUFFIX;
        assertEquals(source.replace("rel='dns-prefetch'", "rel=\"\""), filter(source));
    }

    @Test public void removesEveryRepeatedHintTokenWithoutDroppingOtherTokens() throws Exception {
        assertEquals(PREFIX + "<link rel=\"stylesheet\" href=x>" + SUFFIX,
                filter(PREFIX + "<link rel='DNS-prefetch\tstylesheet\ndns-prefetch' href=x>" + SUFFIX));
    }

    @Test public void dynamicMarkupRemainsAnExplicitUncoveredPath() throws Exception {
        final String source = PREFIX + "<script>let l=document.createElement('link');l.rel='dns-prefetch';"
                + "l.href='//dynamic.example.com';document.head.append(l);"
                + "document.write('<link rel=dns-prefetch href=//write.example.com>');</script>" + SUFFIX;
        assertEquals(source, filter(source));
        assertEquals(0, StaticDnsPrefetchTrial.filter(source.getBytes(StandardCharsets.UTF_8), () -> false).changedAttributes);
    }

    @Test public void refusesMalformedDuplicateAttributesRatherThanClaimingCoverage() {
        assertThrows(IOException.class, () -> filter(PREFIX + "<link rel='dns-prefetch' rel=stylesheet href=x>" + SUFFIX));
        assertThrows(IOException.class, () -> filter(PREFIX + "<link rel='dns-prefetch href=x>" + SUFFIX));
    }

    @Test public void rejectsInvalidUtf8AndOverBoundBeforeParsing() {
        assertThrows(IOException.class, () -> StaticDnsPrefetchTrial.filter(new byte[]{(byte) 0xc3, 0x28}, () -> false));
        assertThrows(IOException.class, () -> StaticDnsPrefetchTrial.filter(new byte[StaticDnsPrefetchTrial.MAX_BYTES + 1], () -> false));
    }

    @Test public void cancellationDoesNotReturnPartiallyFilteredDocument() {
        final var calls = new AtomicInteger();
        assertThrows(IOException.class, () -> StaticDnsPrefetchTrial.filter(
                (PREFIX + "<link rel=dns-prefetch href=x>" + SUFFIX).getBytes(StandardCharsets.UTF_8),
                () -> calls.incrementAndGet() >= 3));
    }

    @Test public void refusesTooManyPatches() {
        assertThrows(IOException.class, () -> filter(PREFIX + "<link rel=dns-prefetch href=x>".repeat(129) + SUFFIX));
    }
}
