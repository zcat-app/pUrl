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
 @Test public void originalSendOwnerFitsOnlyPrechargedRemainder() throws Exception {
  final var owner=new OwnedTransferMetadata();owner.control();owner.control();
  owner.charge(OwnedTransferMetadata.SEND_OWNER); // Before fixed owner and one bounded code producers.
  for(int i=0;i<516;i++)owner.sourceCall();
  assertEquals(524288,owner.charged());
  owner.charge(65536); // Original Tor route metadata, before its captured lease.
  for(int i=0;i<OwnedTransferService.MAX_LIVE_CONTROLS+1;i++)owner.charge(OwnedTransferService.LIVE_CONTROL_BACKING); // Finite UI controls coexist with maximum Source replies.
  assertTrue(owner.charged()<=OwnedTransferMetadata.LIMIT);
  owner.charge(OwnedTransferMetadata.LIMIT-owner.charged());
  try{owner.charge(1);fail();}catch(java.io.IOException retained){}
  assertEquals(OwnedTransferMetadata.LIMIT,owner.charged());
 }
}
