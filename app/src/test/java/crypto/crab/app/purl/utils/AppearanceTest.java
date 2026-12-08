package crypto.crab.app.purl.utils;
import java.util.Set;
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
 @Test public void exactIdleOwnersCanApplyOnceBeforeBothConfigurationReplacements() {
  var session = new AppearanceSession();
  var initial = Appearance.defaults();
  var desired = initial.select(Appearance.Skin.ZORRO);
  Object home = new Object(), settings = new Object(), unrelated = new Object();
  session.attach(home, initial, false);
  session.created(home, "home");
  session.attach(settings, initial, false);
  assertFalse(session.apply(Set.of(home, settings), desired.effective(false)));
  session.created(settings, "settings");
  session.attach(unrelated, initial, false);
  session.created(unrelated, "library");
  assertFalse(session.apply(Set.of(home, settings), desired.effective(false)));
  session.detach(unrelated, false);
  assertFalse(session.apply(Set.of(home, settings), initial.effective(false)));
  assertTrue(session.apply(Set.of(home, settings), desired.effective(false)));
  assertFalse(session.apply(Set.of(home, settings), desired.effective(false)));
  session.detach(home, true);
  session.detach(settings, true);
  Object newHome = new Object(), newSettings = new Object();
  assertEquals(desired.effective(false), session.attach(newHome, desired, false));
  session.created(newHome, "home");
  assertFalse(session.apply(Set.of(newHome), initial.effective(false)));
  assertEquals(desired.effective(false), session.attach(newSettings, desired, false));
  session.created(newSettings, "settings");
  assertTrue(session.apply(Set.of(newHome, newSettings), initial.effective(false)));
 }

 @Test public void unrelatedAttachAndNormalClosureCannotConsumeAnEditorsConfigurationGap() {
  var session = new AppearanceSession();
  var initial = Appearance.defaults();
  var desired = initial.select(Appearance.Skin.ZORRO);
  Object editor = new Object(), settings = new Object(), next = new Object();
  session.attach(editor, initial, false);
  session.created(editor, "editor");
  session.attach(settings, initial, false);
  session.created(settings, "settings");
  session.detach(editor, true);
  session.detach(settings, false);
  assertEquals(initial.effective(false), session.attach(next, desired, false));
  session.created(next, "other");
  assertFalse(session.apply(Set.of(next), desired.effective(false)));
  Object replacement = new Object();
  assertEquals(initial.effective(false), session.attach(replacement, desired, false));
  session.created(replacement, "editor");
  session.detach(next, false);
  session.detach(replacement, false);
  assertEquals(desired.effective(false), session.attach(new Object(), desired, false));
 }
}
