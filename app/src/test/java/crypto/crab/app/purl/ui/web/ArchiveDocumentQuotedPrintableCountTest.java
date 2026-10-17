package crypto.crab.app.purl.ui.web;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Counter length AND refusal oracle is the unchanged configured strict MIME path, not a lenient codec. */
public class ArchiveDocumentQuotedPrintableCountTest {
    @Test public void counterMatchesConfiguredStrictDecoderLengthOrErrorForTerminalAndLiteralCases() throws Exception {
        for(final var body:new String[]{"","<html>","=","=A","=G","=20","=0d=0A","=41=ff","=GZ","=AG","==","===","==x","==\r\n","==\n","=\r\n","=\n","= \r\n","\r","\n","\r\n"," \r\n"," \t","x \t","x\r\ny","x\ry","x\ny","a =\r\nb","a\t=\r\nb","a\u000b=\r\nb"," =\r\n","x =\r\n","\t=41","\u000b\u000c=41","x\u001cy"}) {
            for(int chunk:new int[]{1,2,3,7,4096})parity(body,chunk);
        }
    }
    @Test public void exactLookaheadAndArenaBoundaryCasesMatchActualStrictDecodedSize() throws Exception {
        for(int offset:new int[]{4093,4094,4095,4096,8190,8191})for(final var suffix:new String[]{"=41","=A","=","\r","\r\n","=\r\nx","==\r\nx"," \r\n"," x"," =\r\nx","\t=\r\nx"}) {
            parity("x".repeat(offset)+suffix,1);parity("x".repeat(offset)+suffix,4096);
        }
    }
    @Test public void rootSizeBoundaryUsesDecodedCountAndStrictErrorsWithoutExtraFormatLimits() throws Exception {
        for(final var body:new String[]{"x".repeat(ArchiveDocument.HTML_LIMIT),"x".repeat(ArchiveDocument.HTML_LIMIT-1)+"=41",
                "x".repeat(ArchiveDocument.HTML_LIMIT)+"=41","x".repeat(ArchiveDocument.HTML_LIMIT)+" \t",
                "x".repeat(ArchiveDocument.HTML_LIMIT-2)+"\r\n","x".repeat(ArchiveDocument.HTML_LIMIT-1)+"\r\n","x".repeat(ArchiveDocument.HTML_LIMIT-1)+" =\r\n",
                "x".repeat(ArchiveDocument.HTML_LIMIT-2)+" =\r\nx","x".repeat(ArchiveDocument.HTML_LIMIT-1)+" =\r\nx"})parity(body,4096);
    }
    private static void parity(String body,int chunk)throws Exception {
        final var encoded=body.getBytes(StandardCharsets.ISO_8859_1);
        Long original=null,counter=null;boolean originalFailed=false,counterFailed=false;
        try {original=(long)ArchiveDocument.source(mime(body),()->false).root.html.length;}catch(IOException error){originalFailed=true;}
        final var originalArena=new byte[4096];
        try {
            counter=ArchiveDocument.countQuotedPrintable(new ByteArrayInputStream(encoded) {
                @Override public synchronized int read(byte[] target,int start,int n) {assertSame(originalArena,target);assertTrue(n<=4096);return super.read(target,start,Math.min(n,chunk));}
            },originalArena,()->false);
        }catch(IOException error){counterFailed=true;}
        assertEquals("Configured strict refusal parity",originalFailed,counterFailed);
        if(!originalFailed)assertEquals("Configured strict decoded-length parity",original,counter);
    }
    private static byte[] mime(String body) {
        return ("MIME-Version: 1.0\r\nContent-Type: multipart/related; boundary=x\r\n\r\n--x\r\n"
                +"Content-Type: text/html\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n"+body+"\r\n--x--\r\n").getBytes(StandardCharsets.ISO_8859_1);
    }
}
