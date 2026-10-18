package crypto.crab.app.purl.ui.web;
import crypto.crab.app.purl.fixtures.JpegOrientationFixture;
import org.junit.Test;
import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
public class SelectedPostOrientationTest {
 @Test public void bothEndianOrdersAndAllOrientationsKeepEncodedAndDisplayDimensionsDistinct()throws Exception{
  for(boolean progressive:new boolean[]{false,true})for(boolean little:new boolean[]{false,true})for(int orientation=1;orientation<=8;orientation++){
   final var bytes=JpegOrientationFixture.tagged(progressive,orientation,little);
   final var s=SelectedPostRaster.inspectSource(bytes,"image/jpeg",()->false);
   assertEquals(16,s.encodedWidth());assertEquals(8,s.encodedHeight());assertEquals(orientation>=5?8:16,s.width());assertEquals(orientation>=5?16:8,s.height());
   final var d=new SelectedPostDraft(SelectedPostSource.read(("<html><body><img src='data:image/jpeg;base64,"+Base64.getEncoder().encodeToString(bytes)+"'></body></html>").getBytes(StandardCharsets.UTF_8),()->false));
   assertEquals(1,d.candidates().size());assertTrue(d.candidates().get(0).image());assertEquals(s.width(),d.candidates().get(0).width());assertEquals(s.height(),d.candidates().get(0).height());assertEquals(0,d.count());
  }
 }
 @Test public void malformedOffsetsTypesCountsAndAmbiguousOrientationRefuseBeforeSelection()throws Exception{
  final var valid=JpegOrientationFixture.tagged(false,6,true);
  for(int change=0;change<7;change++){
   final var bad=valid.clone();final var t=ByteBuffer.wrap(bad).order(ByteOrder.LITTLE_ENDIAN);
   switch(change){case 0:t.putInt(16,-1);break;case 1:t.putShort(20,(short)65535);break;case 2:t.putShort(24,(short)4);break;case 3:t.putInt(26,2);break;case 4:t.putShort(30,(short)0);break;case 5:t.putShort(30,(short)9);break;case 6:bad[12]='X';break;default:throw new AssertionError();}
   assertThrows(IOException.class,()->SelectedPostRaster.inspectSource(bad,"image/jpeg",()->false));
  }
  final var exif=Arrays.copyOfRange(valid,6,38);
  assertThrows(IOException.class,()->SelectedPostRaster.inspectSource(JpegOrientationFixture.prepend(valid,exif),"image/jpeg",()->false));
  final var duplicate=Arrays.copyOf(exif,44);final var t=ByteBuffer.wrap(duplicate).order(ByteOrder.LITTLE_ENDIAN);t.putShort(14,(short)2);System.arraycopy(exif,16,duplicate,28,12);
  assertThrows(IOException.class,()->SelectedPostRaster.inspectSource(JpegOrientationFixture.prepend(JpegOrientationFixture.jpeg(false),duplicate),"image/jpeg",()->false));
 }
}
