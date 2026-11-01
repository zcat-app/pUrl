package crypto.crab.app.purl.utils;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.file.*;
import static org.junit.Assert.*;
public class AppearanceStoreTest {
 @Rule public TemporaryFolder directory=new TemporaryFolder();
 private File file(){return new File(directory.getRoot(),"appearance-v1");}
 @Test public void freshUpgradeAbsentRecordUsesDefaults() throws Exception {assertEquals(Appearance.defaults(),AppearanceStore.read(file()));}
 @Test public void everySkinAndModePairSurvivesFreshRead() throws Exception {
  for(var skin:Appearance.Skin.values())for(var b:Appearance.Mode.values())for(var e:Appearance.Mode.values()) {
   var value=new Appearance(skin,b,e);assertTrue(AppearanceStore.write(file(),value));assertEquals(value,AppearanceStore.read(file()));
  }
 }
 @Test public void malformedUnknownTruncatedAndOversizeValuesDefault() throws Exception {
  for(String bytes:new String[]{"","1:","2:002\n","1:902\n","1:032\n","1:009\n","1:002","1:002\nx","1:002\r","1:00\n", "x".repeat(8192)}) {
   Files.writeString(file().toPath(),bytes);assertEquals(bytes,Appearance.defaults(),AppearanceStore.read(file()));
  }
 }
 @Test public void stagingFailurePreservesOriginalAndUnrelatedData() throws Exception {
  assertTrue(AppearanceStore.write(file(),Appearance.defaults()));
  var other=directory.newFile("unrelated");Files.writeString(other.toPath(),"keep");
  assertFalse(AppearanceStore.write(file(),Appearance.defaults().select(Appearance.Skin.ZORRO),
    (p,b)->{Files.write(p,b);throw new IOException("force failed");},(p,t)->fail("must not install"),Files::deleteIfExists));
  assertEquals(Appearance.defaults(),AppearanceStore.read(file()));assertEquals("keep",Files.readString(other.toPath()));
 }
 @Test public void atomicInstallationFailureNeverPublishesCandidate() throws Exception {
  var old=Appearance.defaults().mode(Appearance.Mode.DARK);assertTrue(AppearanceStore.write(file(),old));
  assertFalse(AppearanceStore.write(file(),Appearance.defaults(),ScreenCaptureStore::writePending,
   (p,t)->{throw new IOException("install failed");},Files::deleteIfExists));assertEquals(old,AppearanceStore.read(file()));
 }
 @Test public void cleanupFailureAfterInstallCannotRejectDurableChoice() throws Exception {
  var value=Appearance.defaults().select(Appearance.Skin.ZORRO);
  assertTrue(AppearanceStore.write(file(),value,ScreenCaptureStore::writePending,
   (p,t)->Files.move(p,t,StandardCopyOption.ATOMIC_MOVE),p->{throw new IOException("cleanup");}));
  assertEquals(value,AppearanceStore.read(file()));
 }
 @Test public void abandonedPendingRecordHasNoAuthority() throws Exception {
  Files.writeString(ScreenCaptureStore.pending(file()).toPath(),"1:102\n");assertEquals(Appearance.defaults(),AppearanceStore.read(file()));
 }
 @Test public void interruptedWritePreservesOldRecord() throws Exception {
  assertTrue(AppearanceStore.write(file(),Appearance.defaults()));Thread.currentThread().interrupt();
  try {assertFalse(AppearanceStore.write(file(),Appearance.defaults().select(Appearance.Skin.ZORRO)));}
  finally {Thread.interrupted();}assertEquals(Appearance.defaults(),AppearanceStore.read(file()));
 }
}
