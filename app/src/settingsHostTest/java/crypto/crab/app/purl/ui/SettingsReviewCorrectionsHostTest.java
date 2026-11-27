package crypto.crab.app.purl.ui;
import android.app.Application;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.SettingsSectionsHostTest.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SettingsReviewCorrectionsHostTest {
 @Test public void helpButtonNodesIdentifyTheirSettingInEveryLocale()throws Exception{
  for(String locale:new String[]{"en","cs","es","ru"})for(var skin:Appearance.Skin.values()){
   configure(locale,skin,Appearance.Mode.LIGHT,1);var c=Robolectric.buildActivity(SettingsActivity.class).setup();
   try{var a=c.get();var p=settings(a);p.show(SettingsPresentation.Page.BROWSING);layout(root(a));var names=new java.util.HashSet<String>();
    int[] switches={R.id.tor_switch,R.id.js_switch,R.id.safe_browsing_switch},titles={R.string.settings_tor_title,R.string.enable_javascript,R.string.settings_section_web_checks};String[] keys={"tor","js","safe"};
    for(int i=0;i<switches.length;i++){View help=root(a).findViewWithTag("settings.help."+switches[i]);String label=help.createAccessibilityNodeInfo().getContentDescription().toString();assertTrue(label,label.contains(a.getString(titles[i])));assertTrue(names.add(label));help.performClick();assertEquals(keys[i],p.ui.modal);p.ui.dismiss();}
   }finally{c.pause().stop().destroy();}
  }
 }
 @Test public void serverModalRecreationRetainsExactDraftAndReadingPositionWithoutSaving()throws Exception{
  for(var skin:Appearance.Skin.values()){
   configure("cs",skin,Appearance.Mode.LIGHT,2);Application app=ApplicationProvider.getApplicationContext();assertTrue(SharedPreferencesUtils.setSharingServerConfig(app,SharingServerConfig.official()));var before=SharedPreferencesUtils.getSharingServerConfig(app);var c=Robolectric.buildActivity(SharingServersActivity.class).setup();
   try{var a=c.get();await(a,"loading");var p=servers(a);((CompoundButton)a.findViewById(R.id.sharing_custom)).setChecked(true);((EditText)a.findViewById(R.id.sharing_mailbox)).setText("wss://draft.example.invalid/exact?x=1&x=2");((EditText)a.findViewById(R.id.sharing_host)).setText("file.example.invalid");((EditText)a.findViewById(R.id.sharing_port)).setText("40x01");a.findViewById(R.id.sharing_selector).performClick();c.recreate();a=c.get();await(a,"loading");layout(root(a));p=servers(a);assertEquals("servers",p.ui.modal);assertNotNull(p.ui.dialog);p.ui.dismiss();p.info();dialogLayout(p.ui.dialog);var s=scroll(p.ui.dialog.getWindow().getDecorView());assertTrue(range(s)>0);s.scrollTo(0,range(s));int at=s.getScrollY();c.recreate();a=c.get();await(a,"loading");layout(root(a));p=servers(a);assertEquals("server-info",p.ui.modal);dialogLayout(p.ui.dialog);assertEquals(at,scroll(p.ui.dialog.getWindow().getDecorView()).getScrollY());assertEquals("40x01",((EditText)a.findViewById(R.id.sharing_port)).getText().toString());assertEquals("wss://draft.example.invalid/exact?x=1&x=2",((EditText)a.findViewById(R.id.sharing_mailbox)).getText().toString());assertEquals(before.mode(),SharedPreferencesUtils.getSharingServerConfig(a).mode());assertEquals(before.mailboxUrl(),SharedPreferencesUtils.getSharingServerConfig(a).mailboxUrl());assertFalse(SharingServerSaveGate.isBusy());
   }finally{c.pause().stop().destroy();}
  }
 }
 @Test public void browsingInfoRecreationRetainsReadingPosition()throws Exception{
  for(var skin:Appearance.Skin.values()){
   configure("cs",skin,Appearance.Mode.LIGHT,2);RuntimeEnvironment.setQualifiers("cs-w411dp-h480dp-port-notnight-xhdpi");var c=Robolectric.buildActivity(SettingsActivity.class).setup();
   try{var a=c.get();var p=settings(a);p.show(SettingsPresentation.Page.BROWSING);p.info("tor");dialogLayout(p.ui.dialog);var s=scroll(p.ui.dialog.getWindow().getDecorView());assertTrue(range(s)>0);s.scrollTo(0,range(s));int at=s.getScrollY();c.recreate();a=c.get();layout(root(a));p=settings(a);assertEquals("tor",p.ui.modal);dialogLayout(p.ui.dialog);assertEquals(at,scroll(p.ui.dialog.getWindow().getDecorView()).getScrollY());
   }finally{c.pause().stop().destroy();}
  }
 }
 static void boundary(View button,int colour)throws Exception{
  Bitmap b=Bitmap.createBitmap(button.getWidth(),button.getHeight(),Bitmap.Config.ARGB_8888);button.draw(new Canvas(b));int count=0;for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)if(b.getPixel(x,y)==colour)count++;b.recycle();assertTrue("Visible disabled outline pixels: "+count,count>100);
 }
 @Test public void clearDisabledSaveHasBoundaryForInvalidAndPendingThenRestoresEnabled()throws Exception{
  for(var mode:new Appearance.Mode[]{Appearance.Mode.LIGHT,Appearance.Mode.DARK}){
   configure("cs",Appearance.Skin.CLEAR,mode,1);var c=Robolectric.buildActivity(SharingServersActivity.class).setup();
   try{var a=c.get();await(a,"loading");((CompoundButton)a.findViewById(R.id.sharing_custom)).setChecked(true);((EditText)a.findViewById(R.id.sharing_port)).setText("0");layout(root(a));View save=a.findViewById(R.id.sharing_save);assertFalse(save.isEnabled());boundary(save,a.getColor(R.color.b_disabled_outline));assertEquals(Math.round(2*a.getResources().getDisplayMetrics().density),((com.google.android.material.button.MaterialButton)save).getStrokeWidth());assertEquals(View.VISIBLE,a.findViewById(R.id.sharing_save_reason_row).getVisibility());((EditText)a.findViewById(R.id.sharing_port)).setText("4001");layout(root(a));assertTrue(save.isEnabled());boundary(save,servers(a).ui.primary);
    try(var lease=SharingServerSaveGate.tryAcquire()){assertNotNull(lease);layout(root(a));assertFalse(save.isEnabled());boundary(save,a.getColor(R.color.b_disabled_outline));}layout(root(a));assertTrue(save.isEnabled());assertEquals(View.GONE,a.findViewById(R.id.sharing_save_reason_row).getVisibility());
   }finally{c.pause().stop().destroy();}
  }
 }
}
