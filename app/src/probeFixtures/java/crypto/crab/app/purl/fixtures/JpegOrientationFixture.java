package crypto.crab.app.purl.fixtures;
import java.nio.*;
import java.util.Base64;
/** Synthetic16x8 four-quadrant baseline/progressive JPEG, JDK25 ImageIO quality1.
 * Shared only by JVM/device tests. No camera/provider bytes. */
public final class JpegOrientationFixture {
 private JpegOrientationFixture(){}
 private static final String BASELINE="/9j/4AAQSkZJRgABAgAAAQABAAD/2wBDAAEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/2wBDAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/wAARCAAIABADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD89/7d/wCnX/yP/wDaa/pM/wCGKf8Aqpf/AJZv/wCFdFFfzz+3M8L+Bvogf8Su/wDEu2R/8Q8/4iH/AMRs/wBcP+FPOOLf7Y/1S/4hH/q//wAlzmHE39n/ANn/AOs2d/8AIr+pfW/rv+2/Wfq2E+r+RwjxBm/7RP8AtD/icbF/8Rh/4g99U/4hz/s+F8Pv9Xf+Ig/Wf9b/APk1tHgj+1/7X/1I4X/5Hv8Aaf1D+zP+Ez6l9dzD63//2Q==";
 private static final String PROGRESSIVE="/9j/4AAQSkZJRgABAgAAAQABAAD/2wBDAAEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/2wBDAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQH/wgARCAAIABADASIAAhEBAxEB/8QAFgABAQEAAAAAAAAAAAAAAAAAAAgJ/8QAFQEBAQAAAAAAAAAAAAAAAAAABAf/2gAMAwEAAhADEAAAAZ70mJ4P/8QAFhABAQEAAAAAAAAAAAAAAAAAABMW/9oACAEBAAEFArsU/8QAIhEAAAQEBwAAAAAAAAAAAAAABRMUFgIDBBUGCBcjJDQ2/9oACAEDAQE/AQgQq8xKjWOa8GeU3NuVh+3OAy7+WgBFauyBfeUkJuMSdUG//8QAIhEAAAQEBwAAAAAAAAAAAAAABBMVFgMFFBcGBwgjJDQ1/9oACAECAQE/Adc2F5HlBa63YFvOF7LHJGTasSWin+4ImdPTqY3qkmnbxhcIv//EABoQAAEFAQAAAAAAAAAAAAAAAAAyNaGk4eT/2gAIAQEABj8CTODlT6j/xAAUEAEAAAAAAAAAAAAAAAAAAAAQ/9oACAEBAAE/IR//AP/aAAwDAQACAAMAAAAQB//EABQRAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQMBAT8QGeLnv7//xAAUEQEAAAAAAAAAAAAAAAAAAAAA/9oACAECAQE/EBrKkF/f/8QAFBABAAAAAAAAAAAAAAAAAAAAEP/aAAgBAQABPxApf//Z";
 public static byte[] jpeg(boolean progressive){return Base64.getDecoder().decode(progressive?PROGRESSIVE:BASELINE);}
 public static byte[] tagged(boolean progressive,int orientation,boolean little){
  final var exif=new byte[32];exif[0]='E';exif[1]='x';exif[2]='i';exif[3]='f';
  final var t=ByteBuffer.wrap(exif,6,26).slice().order(little?ByteOrder.LITTLE_ENDIAN:ByteOrder.BIG_ENDIAN);
  t.put((byte)(little?'I':'M')).put((byte)(little?'I':'M')).putShort((short)42).putInt(8);
  t.putShort((short)1).putShort((short)0x0112).putShort((short)3).putInt(1).putShort((short)orientation).putShort((short)0).putInt(0);
  return prepend(jpeg(progressive),exif);
 }
 public static byte[] prepend(byte[] jpeg,byte[] exif){
  final var out=new byte[jpeg.length+exif.length+4];System.arraycopy(jpeg,0,out,0,2);
  out[2]=(byte)255;out[3]=(byte)225;out[4]=(byte)((exif.length+2)>>>8);out[5]=(byte)(exif.length+2);
  System.arraycopy(exif,0,out,6,exif.length);System.arraycopy(jpeg,2,out,exif.length+6,jpeg.length-2);return out;
 }
}
