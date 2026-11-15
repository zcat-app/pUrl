package crypto.crab.app.purl.model;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;
public final class OwnedLibraryClientItemTest {
    private static byte[] frame(int kind,long length)throws Exception {
        final var bytes=new ByteArrayOutputStream();final var out=new DataOutputStream(bytes);
        out.writeLong(17);out.writeInt(kind);out.writeLong(length);out.write(new byte[32]);return bytes.toByteArray();
    }
    @Test public void emptyOpaqueIsARealPendingItemButNeverAnEmptyPreview()throws Exception {
        final var item=OwnedLibraryClient.item(new DataInputStream(new ByteArrayInputStream(frame(16,0))));
        assertEquals(OwnedLibraryClient.Kind.OPAQUE,item.kind());assertEquals(0,item.length());assertEquals(17,item.id());
        for(final int kind:new int[]{0,1,4,5})try {OwnedLibraryClient.item(new DataInputStream(new ByteArrayInputStream(frame(kind,0))));fail("Empty typed preview");}catch(IOException expected){}
        assertEquals(16777217,OwnedLibraryClient.item(new DataInputStream(new ByteArrayInputStream(frame(16,16777217)))).length());
        assertEquals(OwnedLibraryClient.Kind.OPAQUE,OwnedLibraryClient.item(new DataInputStream(new ByteArrayInputStream(frame(17,0)))).kind());
        for(final long length:new long[]{-1,crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES+1})try {OwnedLibraryClient.item(new DataInputStream(new ByteArrayInputStream(frame(16,length))));fail("Opaque bounds");}catch(IOException expected){}
    }
}
