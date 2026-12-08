package crypto.crab.app.purl.model;
import crypto.crab.app.purl.live.LiveFilePolicy;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;
public final class OwnedTransferWorkspaceGateTest {
 @Test public void reservationAndDispatchDoNotGrantSourceUntilSingleActualWitness() throws Exception {
  final var gate=new OwnedTransferWorkspaceGate();assertFalse(gate.current());
  gate.begin();assertFalse(gate.current());gate.enterWitness();assertFalse(gate.current());
  gate.confirm(4);assertTrue(gate.current());gate.fence();assertFalse(gate.current());
  assertThrows(IOException.class,gate::begin);
 }
 @Test public void cancellationBeforeDuringAndAfterWitnessNeverPromotesOrReplacesOwner() throws Exception {
  for(int stage=0;stage<4;stage++) {
   final var gate=new OwnedTransferWorkspaceGate();
   if(stage>0)gate.begin();if(stage>1)gate.enterWitness();if(stage>2)gate.confirm(7);
   gate.fence();assertFalse(gate.current());assertThrows(IOException.class,gate::begin);
   assertThrows(IOException.class,gate::enterWitness);assertThrows(IOException.class,()->gate.confirm(8));
  }
 }
 @Test public void prematureDuplicateZeroAndUnknownWitnessCannotReenterOrGrantSource() throws Exception {
  final var premature=new OwnedTransferWorkspaceGate();assertThrows(IOException.class,premature::enterWitness);
  assertThrows(IOException.class,premature::begin);assertFalse(premature.current());
  final var zero=new OwnedTransferWorkspaceGate();zero.begin();zero.enterWitness();
  assertThrows(IOException.class,()->zero.confirm(0));assertThrows(IOException.class,()->zero.confirm(9));assertFalse(zero.current());
  final var duplicate=new OwnedTransferWorkspaceGate();duplicate.begin();duplicate.enterWitness();duplicate.confirm(4);
  assertTrue(duplicate.current());assertThrows(IOException.class,duplicate::enterWitness);assertFalse(duplicate.current());
  final var unknown=new OwnedTransferWorkspaceGate();unknown.begin();unknown.enterWitness();
  assertFalse(unknown.current());assertThrows(IOException.class,unknown::enterWitness);assertThrows(IOException.class,()->unknown.confirm(5));
 }
 @Test public void fencedWitnessRefusesNewSourceWorkButRetainsOnlyOriginalTerminalClose() throws Exception {
  final var unknown=new OwnedTransferWorkspaceGate();unknown.begin();unknown.fence();
  assertFalse(unknown.sourceAllowed(false));assertFalse(unknown.sourceAllowed(true));
  final var original=new OwnedTransferWorkspaceGate();original.begin();original.enterWitness();original.confirm(17);
  assertTrue(original.sourceAllowed(false));assertTrue(original.sourceAllowed(true));
  original.fence();
  // Binding still independently checks exact job/incarnation/PID/UID and source
  // checks token/epoch/action/generation; this latch cannot cancel another reader.
  for(int command:new int[]{8,9,10}) assertFalse(original.sourceAllowed(command==11));
  assertTrue(original.sourceAllowed(11==11));assertFalse(original.current());
  assertThrows(IOException.class,original::begin);assertTrue(original.sourceAllowed(true));
 }

 @Test public void sourceAdmissionRetainsLengthDerivedCountsAndNeverReopensAfterFence() throws Exception {
  assertExhausted(0, 37);
  assertExhausted(32769, 39);
  assertExhausted(128L*1024*1024, 4096+128+36);
  assertExhausted(LiveFilePolicy.MAX_BYTES, 65536+2048+36);
  assertThrows(IOException.class,()->new OwnedTransferWorkspaceGate.SourceAttempts(-1));
  assertThrows(IOException.class,()->new OwnedTransferWorkspaceGate.SourceAttempts(LiveFilePolicy.MAX_BYTES+1));
  final var pending=new OwnedTransferWorkspaceGate.SourceAttempts(32769);
  assertTrue(pending.enter());pending.fence();assertFalse(pending.enter());assertFalse(pending.enter());
 }

 private static void assertExhausted(long bytes,int count) throws Exception {
  final var attempts=new OwnedTransferWorkspaceGate.SourceAttempts(bytes);
  for(int i=0;i<count;i++)assertTrue(attempts.enter());
  assertFalse(attempts.enter());assertFalse(attempts.enter());
 }

}
