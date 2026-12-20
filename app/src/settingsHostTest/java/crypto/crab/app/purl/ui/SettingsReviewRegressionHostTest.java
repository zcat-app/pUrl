package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;

/** Earlier Settings regressions adapted to the approved P-065 pages/sheets and native radios.
 * The retired two-column/inline-Details geometry is not the approved design. These checks
 * retain label truth, one heading/selection owner, actual language callbacks, dialog state,
 * no-write presentation, divider placement, readable wide content and navigation. No speech claim. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class SettingsReviewRegressionHostTest {
 private interface Check{void run(SettingsActivity a,SettingsPresentation p)throws Exception;}
 private void each(int width,int height,Check check)throws Exception{
  for(String locale:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values()){
   configure(locale,skin,Appearance.Mode.LIGHT,1);RuntimeEnvironment.setQualifiers(locale+"-w"+width+"dp-h"+height+"dp-"+(width>height?"land":"port")+"-notnight-xhdpi");var c=Robolectric.buildActivity(SettingsActivity.class).setup();
   try{var a=c.get();measure(a,width,height);check.run(a,settings(a));}finally{c.pause().stop().destroy();}
  }
 }
 private static void measure(SettingsActivity a,int width,int height){View v=root(a);float d=a.getResources().getDisplayMetrics().density;int w=Math.round(width*d),h=Math.round(height*d);v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);}
 private static List<View> views(View v){List<View> all=new ArrayList<>();all.add(v);if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)all.addAll(views(g.getChildAt(i)));return all;}
 @Test public void appearanceHasDistinctSectionHeadingsAndTheApprovedGuidance()throws Exception{
  each(411,891,(a,p)->{p.show(SettingsPresentation.Page.APPEARANCE);measure(a,411,891);String all=visibleText(root(a));
   for(int title:new int[]{R.string.appearance_title,R.string.settings_section_style,R.string.settings_section_mode}){long count=views(root(a)).stream().filter(v->v.isShown()&&v instanceof TextView t&&t.getText().toString().equals(a.getString(title))).count();assertEquals(a.getString(title),1,count);}
   assertNotEquals(a.getString(R.string.appearance_title),a.getString(R.string.settings_section_style));assertTrue(all.contains(a.getString(R.string.settings_section_mode_help)));assertEquals(a.getString(R.string.appearance_clear),((TextView)a.findViewById(R.id.skin_clear)).getText().toString());assertEquals(a.getString(R.string.appearance_zorro),((TextView)a.findViewById(R.id.skin_zorro)).getText().toString());
  });
 }
 @Test public void languageRowsAreNativeRadioChoicesWithOneTruthfulSelection()throws Exception{
  each(411,891,(a,p)->{p.language();dialogLayout(p.ui.dialog);String locale=SharedPreferencesUtils.getAppLanguage(a);String[] codes={"en","cs","es","ru"};int[] ids={R.id.english,R.id.czech,R.id.spanish,R.id.russian};int checked=0;
   for(int i=0;i<ids.length;i++){RadioButton row=p.languages.findViewById(ids[i]);var node=row.createAccessibilityNodeInfo();assertTrue(row.isShown());assertEquals(RadioButton.class.getName(),node.getClassName().toString());assertTrue(node.isCheckable());assertEquals(codes[i].equals(locale),node.isChecked());if(node.isChecked())checked++;assertEquals(row.getText().toString(),node.getText().toString());assertNotEquals(a.getString(R.string.appearance_destination),String.valueOf(node.getStateDescription()));for(View child:views(row))if(child!=row&&child instanceof RadioButton)fail("No second radio node");}assertEquals(1,checked);
  });
 }
 @org.junit.Before public void resetWriter() throws Exception { SettingsWriterFixture.reset(); }
 @Test public void rotationDuringSaveKeepsTheReplacementDisabledUntilCompletion() throws Exception {
  configure("en", Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, 1);
  var c=Robolectric.buildActivity(SettingsActivity.class).setup();
  var release=new java.util.concurrent.CountDownLatch(1);
  try {
   var original=c.get();
   settings(original).show(SettingsPresentation.Page.BROWSING);
   boolean initial=SharedPreferencesUtils.isAppUseTor(original);
   var hold=SettingsWriterFixture.writer().submit(()->{
    assertTrue(release.await(10, java.util.concurrent.TimeUnit.SECONDS));
    return null;
   });
   CompoundButton toggle=original.findViewById(R.id.tor_switch);
   assertTrue(toggle.isShown() && toggle.isEnabled() && toggle.isClickable());
   assertEquals(initial,toggle.isChecked());
   toggle.performClick(); // A checked-change listener owns this write, not an OnClickListener.
   assertFalse(toggle.isEnabled());
   assertEquals(initial,toggle.isChecked());
   assertEquals(initial,SharedPreferencesUtils.isAppUseTor(original));
   c.recreate();
   assertNotSame(original,c.get());
   assertEquals(SettingsPresentation.Page.BROWSING,settings(c.get()).page);
   CompoundButton replacement=c.get().findViewById(R.id.tor_switch);
   assertFalse(replacement.isEnabled());
   assertEquals(initial,replacement.isChecked());
   release.countDown();
   hold.get(5, java.util.concurrent.TimeUnit.SECONDS);
   SettingsWriterFixture.settle();
   assertTrue(replacement.isEnabled());
   assertEquals(!initial,replacement.isChecked());
   assertEquals(!initial,SharedPreferencesUtils.isAppUseTor(c.get()));
  } finally { release.countDown();SettingsWriterFixture.settle();c.pause().stop().destroy(); }
 }
 @Test public void eachLanguageRefreshesOnceOnlyForChangesInBothSkins()throws Exception{
  String[] codes={"cs","es","ru","en"};int[] ids={R.id.czech,R.id.spanish,R.id.russian,R.id.english};
  for(var skin:Appearance.Skin.values())for(String locale:codes)for(int i=0;i<ids.length;i++){
   configure(locale,skin,Appearance.Mode.LIGHT,1);
   SettingsWriterFixture.chooseLanguage(ids[i], codes[i]);
  }
 }
 @Test public void everyModeAndSkinRadioNameContainsItsVisibleLabel()throws Exception{
  each(411,891,(a,p)->{p.show(SettingsPresentation.Page.APPEARANCE);for(int id:new int[]{R.id.skin_clear,R.id.skin_zorro,R.id.mode_system,R.id.mode_light,R.id.mode_dark}){RadioButton radio=a.findViewById(id);var node=radio.createAccessibilityNodeInfo();String name=node.getContentDescription()==null?node.getText().toString():node.getContentDescription().toString();assertTrue(name.contains(radio.getText()));assertTrue(node.isCheckable());assertEquals(radio.isChecked(),node.isChecked());}});
 }
 @Test public void contextualHelpControlsRetainTheirModalStateWithoutWritingPreferences()throws Exception{
  for(String locale:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values())for(String key:new String[]{"tor","js","safe"}){
   configure(locale,skin,Appearance.Mode.LIGHT,1);var c=Robolectric.buildActivity(SettingsActivity.class).setup();
   try{var a=c.get();var before=SharedPreferencesUtils.getAppearance(a);boolean tor=SharedPreferencesUtils.isAppUseTor(a),js=SharedPreferencesUtils.isAppUseJavascript(a),safe=SharedPreferencesUtils.isAppUseSafeBrowsing(a);var p=settings(a);p.show(SettingsPresentation.Page.BROWSING);int id=key.equals("tor")?R.id.tor_switch:key.equals("js")?R.id.js_switch:R.id.safe_browsing_switch;View help=root(a).findViewWithTag("settings.help."+id);assertTrue(help.isFocusable());assertTrue(help.isClickable());assertEquals(ImageButton.class.getName(),help.createAccessibilityNodeInfo().getClassName().toString());help.performClick();assertEquals(key,p.ui.modal);c.recreate();a=c.get();layout(root(a));p=settings(a);assertEquals(key,p.ui.modal);assertNotNull(p.ui.dialog);p.ui.dismiss();assertEquals(SettingsPresentation.Page.BROWSING,p.page);assertEquals(before,SharedPreferencesUtils.getAppearance(a));assertEquals(tor,SharedPreferencesUtils.isAppUseTor(a));assertEquals(js,SharedPreferencesUtils.isAppUseJavascript(a));assertEquals(safe,SharedPreferencesUtils.isAppUseSafeBrowsing(a));
   }finally{c.pause().stop().destroy();}
  }
 }
 @Test public void clearLandingDividersReachTheirApprovedInnerCardEdge()throws Exception{
  each(411,891,(a,p)->{int count=0;for(View line:views(root(a)))if("settings.row.divider".equals(line.getTag())){ViewGroup parent=(ViewGroup)line.getParent();assertEquals(parent.getWidth()-parent.getPaddingRight(),line.getRight());assertEquals(parent.getPaddingLeft()+p.ui.dp(40),line.getLeft());count++;}assertEquals(7,count);SettingsFidelityHostTest.assertLandingOrder(a);});
 }
 @Test public void wideLandingGroupsShareAReadableColumnAndRetainNavigation()throws Exception{
  each(900,600,(a,p)->{ViewGroup body=p.root.findViewWithTag("settings.body.HOME");assertTrue(body.getWidth()<=p.ui.dp(720));assertTrue(body.getWidth()>p.ui.dp(400));List<View> sections=new ArrayList<>();for(View v:views(body))if("settings.group.heading".equals(v.getTag()))sections.add(v);assertEquals(3,sections.size());
   SettingsFidelityHostTest.assertLandingOrder(a);
   int[] first=new int[2],next=new int[2];
   sections.get(0).getLocationInWindow(first);
   int previous=first[1];
   for(int i=1;i<sections.size();i++){
    sections.get(i).getLocationInWindow(next);
    assertEquals(first[0],next[0]);assertTrue(next[1]>previous);previous=next[1];
   }
   if(!p.ui.zorro){View clean=a.findViewById(R.id.nav_clean);assertNotNull(clean);assertTrue(clean.isShown());}});
 }
 @Test public void zorroKeepsApprovedRowOrderSeparatorsAndMenuWithoutExtraRules()throws Exception{
  each(411,891,(a,p)->{if(!p.ui.zorro)return;View names=a.findViewById(R.id.i2p_names_open),servers=a.findViewById(R.id.sharing_servers_open);ViewGroup list=(ViewGroup)names.getParent();assertSame(list,servers.getParent());assertEquals(list.indexOfChild(names)+2,list.indexOfChild(servers));assertEquals("settings.row.divider",list.getChildAt(list.indexOfChild(names)+1).getTag());a.findViewById(R.id.settings_sections_menu).performClick();View decor=p.ui.dialog.getWindow().getDecorView();assertNotNull(decor.findViewById(R.id.exit));for(View v:views(decor))assertNotEquals("settings.row.divider",v.getTag());});
 }
}
