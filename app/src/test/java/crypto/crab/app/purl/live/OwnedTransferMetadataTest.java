package crypto.crab.app.purl.live;
import org.junit.Test;
import static org.junit.Assert.*;
public final class OwnedTransferMetadataTest {
 @Test public void fullFileChunksFitButTinyRepeatedRepliesCannotRecreateMetadata() throws Exception {
  final var owner=new OwnedTransferMetadata();owner.control();owner.control();
  // OPEN + ceil(16MiB/32KiB) reads + EOF + FINISH + one uncertain CANCEL.
  for(int i=0;i<516;i++) owner.sourceCall();
  assertEquals(522752,owner.charged());
  assertEquals(24576,OwnedTransferMetadata.WORKSPACE_WITNESS);
  assertTrue(owner.charged()<=OwnedTransferMetadata.LIMIT);
  owner.charge(OwnedTransferMetadata.LIMIT-owner.charged());
  final long previous=owner.charged();
  try { owner.sourceCall();fail(); } catch(java.io.IOException expected) { }
  assertEquals(previous,owner.charged());
  try { owner.charge(-1);fail(); } catch(java.io.IOException expected) { }
  assertEquals(previous,owner.charged());
 }
}
