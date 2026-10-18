package crypto.crab.app.purl.model;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

/** Actual production binding, isolated decoding, exact final pixels and product publication.
 * Own generated items only; never clear application data or remove prior user items.
 */
@RunWith(AndroidJUnit4.class)
public class OwnedLibraryDeviceTest {
    @Test public void realRasterExactFinalPlaneKeepAndDeleteUseOriginalStorageOwner() throws Exception {
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(Build.VERSION.SDK_INT>=26);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        try(final var client=new OwnedLibraryClient(context);final var memory=client.reserveMemory(8L*1024*1024)) {
            exercise(client,memory);
        }
    }
    private static void exercise(OwnedLibraryClient client,OwnedLibraryClient.Memory memory) throws Exception {
        final var generated=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
        final var fixturePixels=new int[]{Color.RED,Color.GREEN,Color.BLUE,Color.WHITE};
        final byte[] original;
        try {
            generated.setPixels(fixturePixels,0,2,0,0,2,2);
            // Fixed bounded backing, scrubbed before the UI memory actor can retire.
            final var buffer=new byte[4096];
            final int[] used={0};
            final var output=new java.io.OutputStream(){
                @Override public void write(int b) throws java.io.IOException {if(used[0]==buffer.length)throw new java.io.IOException("Fixture bound");buffer[used[0]++]=(byte)b;}
                @Override public void write(byte[] b,int off,int n) throws java.io.IOException {
                    if(n>buffer.length-used[0])throw new java.io.IOException("Fixture bound");System.arraycopy(b,off,buffer,used[0],n);used[0]+=n;
                }
            };
            try {assertTrue(generated.compress(Bitmap.CompressFormat.PNG,100,output));original=Arrays.copyOf(buffer,used[0]);}
            finally {Arrays.fill(buffer,(byte)0);}
        } finally {generated.recycle();Arrays.fill(fixturePixels,0);}
        byte[] png=null,wire=null,readBack=null;int[] row=null;
        try {
            final var prior=client.list();final var ours=new ArrayList<OwnedLibraryClient.Item>();
            final long beforeAbandon=client.refresh().pending();
            final long abandoned=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,128);
            client.write(abandoned,new byte[]{1},0,1);client.discard(abandoned);
            assertEquals(beforeAbandon,client.refresh().pending());assertEquals(prior.size(),client.list().size());
            Throwable failure=null;
            try {
                final var source=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,original);ours.add(source);
                final var derived=client.derive(source,"image/png",2,2);ours.add(derived);
                png=client.read(derived,memory);
                wire=SelectedPostCodec.create("https://example.invalid/saved","Unverified","",List.of(
                    SelectedPostCodec.text("complete first text"),SelectedPostCodec.png(2,2,png),SelectedPostCodec.text("complete last text"))).getWireBytes();
                final long composed=client.begin(OwnedLibraryClient.Kind.SELECTED_POST,wire.length);
                try {
                    append(client,composed,SelectedPostCodec.frameHeader("https://example.invalid/saved","Unverified","",3));
                    append(client,composed,SelectedPostCodec.frameText("complete first text"));
                    append(client,composed,SelectedPostCodec.framePng(2,2,derived.length()));
                    client.copyToWriter(derived,composed,memory,()->false);
                    append(client,composed,SelectedPostCodec.frameText("complete last text"));
                } catch(Exception|Error failed){try{client.discard(composed);}catch(Exception|Error retained){failed.addSuppressed(retained);}throw failed;}
                final var item=client.finish(composed);ours.add(item);
                final var review=client.review(item,7);assertEquals(item.id(),review.item().id());
                final var description=client.description(review,memory);
                assertEquals(3,description.records().size());assertEquals("complete first text",description.records().get(0).text());
                assertEquals("complete last text",description.records().get(2).text());
                final var shape=client.openPixels(review,1);assertArrayEquals(new int[]{2,2},shape);
                row=new int[2];client.row(review,0,row);assertArrayEquals(new int[]{Color.RED,Color.GREEN},row);
                client.row(review,1,row);assertArrayEquals(new int[]{Color.BLUE,Color.WHITE},row);client.closePixels(review);
                assertEquals(item.id(),client.keep(review));assertEquals(item.id(),client.keep(review));
                assertEquals(prior.size()+1,client.list().size());readBack=client.read(item,memory);assertArrayEquals(wire,readBack);
                client.delete(item);ours.remove(item);assertEquals(prior.size(),client.list().size());
                assertThrows(OwnedLibraryClient.Refused.class,()->client.keep(review));
                assertTrue(client.isAlive());assertTrue(client.storagePid()>0);
            } catch(Exception|Error primary) {failure=primary;throw primary;}
            finally {
                Collections.reverse(ours);
                for(final var item:ours) {
                    try{client.discard(item.id());}
                    catch(Exception|Error cleanup){if(failure!=null)failure.addSuppressed(cleanup);else throw cleanup;}
                }
            }
        } finally {
            Arrays.fill(original,(byte)0);if(png!=null)Arrays.fill(png,(byte)0);
            if(wire!=null)Arrays.fill(wire,(byte)0);if(readBack!=null)Arrays.fill(readBack,(byte)0);if(row!=null)Arrays.fill(row,0);
        }
    }
    @Test public void jpegCommentsAreRemovedBeforeCompleteFinalPixelReview() throws Exception {
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        try(final var client=new OwnedLibraryClient(context);final var memory=client.reserveMemory(8L*1024*1024)) {
            final var bitmap=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888);
            final var out=new java.io.ByteArrayOutputStream();
            try{bitmap.eraseColor(Color.rgb(80,120,160));assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,100,out));}
            finally{bitmap.recycle();}
            // Fixed synthetic16x16 RGB progressive control, generated by JDK25 ImageIO (no provider/camera data).
            for(final var encoded:new byte[][]{out.toByteArray(),android.util.Base64.decode("/9j/4AAQSkZJRgABAgAAAQABAAD/2wBDAAEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/2wBDAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/wgARCAAQABADASIAAhEBAxEB/8QAFQABAQAAAAAAAAAAAAAAAAAAAAb/xAAUAQEAAAAAAAAAAAAAAAAAAAAH/9oADAMBAAIQAxAAAAGDDYR//8QAFBABAAAAAAAAAAAAAAAAAAAAIP/aAAgBAQABBQIf/8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAgBAwEBPwF//8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAgBAgEBPwF//8QAFBABAAAAAAAAAAAAAAAAAAAAIP/aAAgBAQAGPwIf/8QAFBABAAAAAAAAAAAAAAAAAAAAIP/aAAgBAQABPyEf/9oADAMBAAIAAwAAABAD/8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAgBAwEBPxB//8QAFBEBAAAAAAAAAAAAAAAAAAAAAP/aAAgBAgEBPxB//8QAFBABAAAAAAAAAAAAAAAAAAAAIP/aAAgBAQABPxAf/9k=",android.util.Base64.DEFAULT)}) {
            final var marker="PRIVATE-GPS-COMMENT".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            final var tagged=new byte[encoded.length+marker.length+4];
            System.arraycopy(encoded,0,tagged,0,2);tagged[2]=(byte)255;tagged[3]=(byte)254;
            tagged[4]=0;tagged[5]=(byte)(marker.length+2);System.arraycopy(marker,0,tagged,6,marker.length);
            System.arraycopy(encoded,2,tagged,marker.length+6,encoded.length-2);
            final var ours=new ArrayList<OwnedLibraryClient.Item>();byte[] png=null,wire=null;final var row=new int[16];
            try {
                final var source=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,tagged);ours.add(source);
                final var derived=client.derive(source,"image/jpeg",16,16);ours.add(derived);png=client.read(derived,memory);
                // Strict final decoder accepts only IHDR/IDAT/IEND; original comments cannot pass this parser.
                SelectedPostCodec.png(16,16,png);
                assertFalse(new String(png,java.nio.charset.StandardCharsets.ISO_8859_1).contains("PRIVATE-GPS-COMMENT"));
                wire=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.png(16,16,png))).getWireBytes();
                final var item=client.store(OwnedLibraryClient.Kind.SELECTED_POST,wire);ours.add(item);
                final var review=client.review(item,23);assertArrayEquals(new int[]{16,16},client.openPixels(review,0));
                try {for(int y=0;y<16;y++){client.row(review,y,row);for(final int pixel:row){
                    assertEquals(255,Color.alpha(pixel));assertTrue(Math.abs(80-Color.red(pixel))<=3);
                    assertTrue(Math.abs(120-Color.green(pixel))<=3);assertTrue(Math.abs(160-Color.blue(pixel))<=3);
                }}}finally{client.closePixels(review);}
                assertEquals(item.id(),client.keep(review));assertEquals(item.id(),client.keep(review));
                client.delete(item);ours.remove(item);
            } finally {
                Collections.reverse(ours);for(final var item:ours)client.discard(item.id());
                Arrays.fill(encoded,(byte)0);Arrays.fill(tagged,(byte)0);Arrays.fill(marker,(byte)0);Arrays.fill(row,0);
                if(png!=null)Arrays.fill(png,(byte)0);if(wire!=null)Arrays.fill(wire,(byte)0);
            }
            }
        }
    }

    @Test public void malformedPngJpegAndFinalPackageRefuseThenAllowNewBinding() throws Exception {
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        try(final var client=new OwnedLibraryClient(context)) {
            final long baseline=client.refresh().pending();final var out=new java.io.ByteArrayOutputStream();
            out.write(new byte[]{(byte)137,80,78,71,13,10,26,10});
            chunk(out,"IHDR",new byte[]{0,0,0,2,0,0,0,2,8,6,0,0,0});chunk(out,"IDAT",new byte[]{0,0,0,0});chunk(out,"IEND",new byte[0]);
            final var source=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,out.toByteArray());
            assertThrows(java.io.IOException.class,()->client.derive(source,"image/png",2,2));
            assertEquals(baseline,client.refresh().pending());assertFalse(client.refresh().recoveryBlocked());
            assertThrows(java.io.IOException.class,()->client.info(source.id()));
            client.discard(source.id());client.discard(source.id()); // Exact absence is an idempotent abandon, never a read/publication receipt.
            final var invalidFinal=SelectedPostCodec.create("","","",List.of(SelectedPostCodec.png(2,2,out.toByteArray()))).getWireBytes();
            try {
                final var bad=client.store(OwnedLibraryClient.Kind.SELECTED_POST,invalidFinal);
                try{assertThrows(java.io.IOException.class,()->client.review(bad,900));assertFalse(client.refresh().recoveryBlocked());}
                finally{client.discard(bad.id());}
                assertEquals(baseline,client.refresh().pending());
            }finally{Arrays.fill(invalidFinal,(byte)0);}
            final var bitmap=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888);final var jpeg=new java.io.ByteArrayOutputStream();
            try{bitmap.eraseColor(Color.rgb(80,120,160));assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,95,jpeg));}finally{bitmap.recycle();}
            final var full=jpeg.toByteArray();byte[] incomplete=null;
            try {
                int sos=-1;for(int at=2;at+3<full.length;at++)if((full[at]&255)==255 && (full[at+1]&255)==218){sos=at;break;}
                assertTrue(sos>0);final int entropy=sos+2+((full[sos+2]&255)<<8)+(full[sos+3]&255);assertTrue(entropy<full.length-2);
                incomplete=Arrays.copyOf(full,entropy+3);incomplete[entropy]=0;incomplete[entropy+1]=(byte)255;incomplete[entropy+2]=(byte)217;
                crypto.crab.app.purl.ui.web.SelectedPostRaster.inspectSource(incomplete,"image/jpeg",()->false); // Valid envelope, incomplete MCU entropy.
                final var broken=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,incomplete);
                assertThrows(java.io.IOException.class,()->client.derive(broken,"image/jpeg",16,16));
                assertFalse(client.refresh().recoveryBlocked());assertEquals(baseline,client.refresh().pending());client.discard(broken.id());
            }finally{Arrays.fill(full,(byte)0);if(incomplete!=null)Arrays.fill(incomplete,(byte)0);}
        }
        // A different original product binding must not inherit a stale Java bookkeeping entry.
        try(final var next=new OwnedLibraryClient(context);final var memory=next.reserveMemory(8L*1024*1024)){exercise(next,memory);}
    }
    @Test public void admittedLibraryBoundaryPreservesExplicitI2pEntryAndNamingAuthority() throws Exception {
        final var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        try(final var client=new OwnedLibraryClient(context)){assertTrue(client.isAlive());}
        final var adjacent=new crypto.crab.app.purl.i2p.I2pVisitActivityTest();adjacent.before();
        try {
            adjacent.supportedHttpsEntryStillRequiresExplicitStartAndLoad();
            adjacent.privateNamingReaderCannotDisturbTheMainProcessWriter();
        } finally {adjacent.after();}
    }

    private static void chunk(java.io.ByteArrayOutputStream output,String type,byte[] bytes) throws Exception {
        final var data=new java.io.DataOutputStream(output);final var name=type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        data.writeInt(bytes.length);data.write(name);data.write(bytes);final var crc=new java.util.zip.CRC32();crc.update(name);crc.update(bytes);data.writeInt((int)crc.getValue());
    }

    private static void append(OwnedLibraryClient client,long target,byte[] frame) throws Exception {
        try{for(int offset=0;offset<frame.length;offset+=32768)client.write(target,frame,offset,Math.min(32768,frame.length-offset));}
        finally{Arrays.fill(frame,(byte)0);}
    }

}
