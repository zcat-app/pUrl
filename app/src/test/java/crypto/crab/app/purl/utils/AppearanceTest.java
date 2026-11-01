package crypto.crab.app.purl.utils;
import org.junit.Test;
import static org.junit.Assert.*;
public class AppearanceTest {
 @Test public void firstUseAndIndependentModes() {
  var b=Appearance.defaults(); assertEquals(Appearance.Skin.CLEAR,b.skin());
  assertEquals(Appearance.Mode.SYSTEM,b.mode());
  var e=b.select(Appearance.Skin.ZORRO); assertEquals(Appearance.Mode.DARK,e.mode());
  e=e.mode(Appearance.Mode.LIGHT); b=e.select(Appearance.Skin.CLEAR);
  assertEquals(Appearance.Mode.SYSTEM,b.mode());
  b=b.mode(Appearance.Mode.DARK); assertEquals(Appearance.Mode.LIGHT,b.select(Appearance.Skin.ZORRO).mode());
 }
 @Test public void fixedModesIgnoreSystemAndSystemFollowsBothDirections() {
  for(var skin:Appearance.Skin.values()) {
   var value=Appearance.defaults().select(skin);
   assertFalse(value.mode(Appearance.Mode.LIGHT).effective(true).dark());
   assertTrue(value.mode(Appearance.Mode.DARK).effective(false).dark());
   assertFalse(value.mode(Appearance.Mode.SYSTEM).effective(false).dark());
   assertTrue(value.mode(Appearance.Mode.SYSTEM).effective(true).dark());
  }
 }
 @Test public void selectionDefersAcrossEntireExistingStack() {
  var session=new AppearanceSession(); Object editor=new Object(), settings=new Object(), dialogOwner=new Object();
  var old=session.attach(editor,Appearance.defaults(),false);
  var desired=Appearance.defaults().select(Appearance.Skin.ZORRO);
  assertEquals(old,session.attach(settings,desired,true)); assertTrue(session.pending(desired,true));
  session.detach(settings,false); assertEquals(old,session.attach(dialogOwner,desired,true));
  session.detach(dialogOwner,false); session.detach(editor,false);
  assertEquals(desired.effective(true),session.attach(new Object(),desired,true));
 }
 @Test public void configurationGapNeverActivatesPendingChoice() {
  var session=new AppearanceSession();var owner=new Object();
  var old=session.attach(owner,Appearance.defaults(),false);session.detach(owner,true);
  var desired=Appearance.defaults().select(Appearance.Skin.ZORRO);var replacement=new Object();
  assertEquals(old,session.attach(replacement,desired,true));
  session.detach(owner,false);assertTrue(session.pending(desired,true));
  session.detach(replacement,false);assertEquals(desired.effective(true),session.attach(new Object(),desired,true));
 }
 @Test public void automaticSystemChangeDefersButFixedDoesNot() {
  var s=new AppearanceSession();s.attach(new Object(),Appearance.defaults(),false);
  assertTrue(s.pending(Appearance.defaults(),true));
  assertFalse(s.pending(Appearance.defaults().mode(Appearance.Mode.LIGHT),true));
 }
 @Test public void freshProcessUsesSavedModeAndCurrentSystemWithoutRestoringAuthority() {
  var desired=Appearance.defaults().select(Appearance.Skin.ZORRO).mode(Appearance.Mode.SYSTEM);
  assertEquals(desired.effective(true),new AppearanceSession().attach(new Object(),desired,true));
 }
}
