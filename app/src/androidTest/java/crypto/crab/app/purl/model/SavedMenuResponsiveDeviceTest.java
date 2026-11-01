package crypto.crab.app.purl.model;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import io.realm.Realm;
import io.realm.RealmConfiguration;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class) public class SavedMenuResponsiveDeviceTest {
 /** The device runner can opt into landscape without changing the device's rotation setting. */
 static void enterRequestedLandscape(ActivityScenario<AddressBookActivity> sc){
  if(!"true".equals(InstrumentationRegistry.getArguments().getString("purlLandscape")))return;
  BoundedActivityAction.onActivity(sc,a->a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
  long until=SystemClock.uptimeMillis()+10000;AtomicBoolean landscape=new AtomicBoolean();
  while(SystemClock.uptimeMillis()<until&&!landscape.get()){BoundedActivityAction.onActivity(sc,a->landscape.set(a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE));if(!landscape.get())SystemClock.sleep(80);}
  assertTrue("activity entered landscape",landscape.get());
 }
 private static Dialog dialog(AddressBookActivity a){try{var af=AddressBookActivity.class.getDeclaredField("addressAdapter");af.setAccessible(true);Object adapter=af.get(a);assertNotNull(adapter);var f=adapter.getClass().getDeclaredField("deleteDialog");f.setAccessible(true);return (Dialog)f.get(adapter);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
 private static void awaitRow(ActivityScenario<AddressBookActivity> sc){long until=SystemClock.uptimeMillis()+10000;AtomicBoolean ok=new AtomicBoolean();while(SystemClock.uptimeMillis()<until){BoundedActivityAction.onActivity(sc,a->{RecyclerView r=a.findViewById(R.id.address_list);ok.set(r.getAdapter()!=null&&r.getAdapter().getItemCount()==1&&r.findViewHolderForAdapterPosition(0)!=null);});if(ok.get())return;SystemClock.sleep(50);}fail("synthetic saved row shown");}
 private static Dialog menu(AddressBookActivity a){try{var af=AddressBookActivity.class.getDeclaredField("addressAdapter");af.setAccessible(true);Object adapter=af.get(a);var f=adapter.getClass().getDeclaredField("menuDialog");f.setAccessible(true);return (Dialog)f.get(adapter);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
 @Test public void menuClosesOnRowRebindAndBackground() throws Exception {
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();Appearance originalAppearance=SharedPreferencesUtils.getAppearance(c);String originalLanguage=SharedPreferencesUtils.getAppLanguage(c);
  File dir=Files.createTempDirectory(c.getCacheDir().toPath(),"p054-menu-lifecycle-").toFile();RealmConfiguration old=Realm.getDefaultConfiguration(),cfg=AddressBookDatabase.configuration(dir,"fixture.realm");Realm.setDefaultConfiguration(cfg);
  try{UrlRecord rec=new UrlRecord();rec.url="https://example.invalid/lifecycle";rec.name="Synthetic lifecycle";rec.topic="Synthetic";assertEquals(UrlRecordDao.SaveResult.SAVED,UrlRecordDao.create(rec));
   for(Appearance.Skin skin:Appearance.Skin.values()){
    assertTrue(SharedPreferencesUtils.setAppLanguage(c,"en"));assertTrue(SharedPreferencesUtils.updateAppearance(c,a->a.select(skin).mode(Appearance.Mode.LIGHT)));
    try(var sc=ActivityScenario.<AddressBookActivity>launch(new Intent(c,AddressBookActivity.class));var cleanup=BoundedActivityAction.finishBeforeClose(sc)){
     enterRequestedLandscape(sc);awaitRow(sc);
     BoundedActivityAction.onActivity(sc,a->{RecyclerView r=a.findViewById(R.id.address_list);assertTrue(r.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.address_more).performClick());assertNotNull(menu(a));assertTrue(menu(a).isShowing());r.getAdapter().notifyItemChanged(0);});
     long deadline=SystemClock.uptimeMillis()+5000;AtomicBoolean closed=new AtomicBoolean();while(SystemClock.uptimeMillis()<deadline&&!closed.get()){BoundedActivityAction.onActivity(sc,a->closed.set(menu(a)==null));if(!closed.get())SystemClock.sleep(50);}assertTrue("row rebind closes old menu",closed.get());
     BoundedActivityAction.onActivity(sc,a->{RecyclerView r=a.findViewById(R.id.address_list);assertTrue(r.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.address_more).performClick());assertNotNull(menu(a));assertTrue(menu(a).isShowing());});
     sc.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);sc.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);awaitRow(sc);BoundedActivityAction.onActivity(sc,a->assertNull("background closes old menu",menu(a)));assertNotNull(UrlRecordDao.findByUrl(rec.url));Log.i("PurlSavedMenuResponsive","skin="+skin+" row rebind and background retired menu");
    }
   }
  }finally{Realm.setDefaultConfiguration(old);Realm.deleteRealm(cfg);File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();assertTrue(SharedPreferencesUtils.updateAppearance(c,ignored->originalAppearance));assertTrue(SharedPreferencesUtils.setAppLanguage(c,originalLanguage));}
 }
 @Test public void menuAndDeleteCancelRemainReachable() throws Exception {
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();Appearance originalAppearance=SharedPreferencesUtils.getAppearance(c);String originalLanguage=SharedPreferencesUtils.getAppLanguage(c);
  File dir=Files.createTempDirectory(c.getCacheDir().toPath(),"p054-saved-menu-").toFile();RealmConfiguration old=Realm.getDefaultConfiguration(),cfg=AddressBookDatabase.configuration(dir,"fixture.realm");Realm.setDefaultConfiguration(cfg);
  try{UrlRecord rec=new UrlRecord();rec.url="https://example.invalid/saved";rec.name="Synthetic saved";rec.topic="Synthetic";assertEquals(UrlRecordDao.SaveResult.SAVED,UrlRecordDao.create(rec));
   for(Appearance.Skin skin:Appearance.Skin.values()){
    assertTrue(SharedPreferencesUtils.setAppLanguage(c,"en"));assertTrue(SharedPreferencesUtils.updateAppearance(c,a->a.select(skin).mode(Appearance.Mode.LIGHT)));
    try(var sc=ActivityScenario.<AddressBookActivity>launch(new Intent(c,AddressBookActivity.class));var cleanup=BoundedActivityAction.finishBeforeClose(sc)){
     enterRequestedLandscape(sc);
     for(String lang:new String[]{"en","cs","es","ru"}){
      assertTrue(SharedPreferencesUtils.setAppLanguage(c,lang));sc.recreate();awaitRow(sc);
      BoundedActivityAction.onActivity(sc,a->{assertEquals(lang,a.getResources().getConfiguration().getLocales().get(0).getLanguage());var configuration=a.getResources().getConfiguration();if("true".equals(InstrumentationRegistry.getArguments().getString("purlLarge")))assertTrue("actual activity uses 200% text",configuration.fontScale>=1.99f);if("true".equals(InstrumentationRegistry.getArguments().getString("purlLandscape")))assertEquals("recreated activity remains landscape",android.content.res.Configuration.ORIENTATION_LANDSCAPE,configuration.orientation);Log.i("PurlSavedMenuResponsive","skin="+skin+" locale="+lang+" font="+configuration.fontScale+" orientation="+configuration.orientation);RecyclerView r=a.findViewById(R.id.address_list);View row=r.findViewHolderForAdapterPosition(0).itemView;assertEquals(rec.url,((TextView)row.findViewById(R.id.address_url)).getText().toString());assertTrue(row.findViewById(R.id.address_more).performClick());});
      for(int id:new int[]{R.id.address_menu_visit,R.id.address_menu_copy,R.id.address_menu_edit,R.id.address_menu_delete})onView(withId(id)).inRoot(isDialog()).perform(androidx.test.espresso.action.ViewActions.scrollTo()).check((v,no)->{assertNull(no);assertNotNull(v);assertTrue(v.isClickable());assertTrue(v.isFocusable());assertTrue(v.getHeight()>=Math.round(48*v.getResources().getDisplayMetrics().density));android.graphics.Rect r=new android.graphics.Rect();assertTrue("menu action visible",v.getGlobalVisibleRect(r));assertTrue("menu action fully visible",r.width()+2>=v.getWidth()&&r.height()+2>=v.getHeight());});
      onView(withId(R.id.address_menu_delete)).inRoot(isDialog()).perform(click());
      BoundedActivityAction.onActivity(sc,a->{Dialog d=dialog(a);assertNotNull(d);assertTrue(d.isShowing());assertEquals(rec.url,((TextView)d.findViewById(R.id.address_remove_url)).getText().toString());});
      for(int id:new int[]{R.id.address_remove_yes,R.id.address_remove_no}){BoundedActivityAction.onActivity(sc,a->{View v=dialog(a).findViewById(id);assertNotNull(v);v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true);});InstrumentationRegistry.getInstrumentation().waitForIdleSync();BoundedActivityAction.onActivity(sc,a->{View v=dialog(a).findViewById(id);android.graphics.Rect r=new android.graphics.Rect();assertTrue("confirmation action visible",v.getGlobalVisibleRect(r));assertTrue("confirmation action fully visible",r.width()+2>=v.getWidth()&&r.height()+2>=v.getHeight());assertTrue("confirmation action >=48dp",v.getHeight()>=Math.round(48*v.getResources().getDisplayMetrics().density));});}
      BoundedActivityAction.onActivity(sc,a->{Dialog d=dialog(a);assertTrue(d.findViewById(R.id.address_remove_no).performClick());assertFalse(d.isShowing());});
      assertNotNull("cancel retains record",UrlRecordDao.findByUrl(rec.url));sc.recreate();awaitRow(sc);assertNotNull("recreation retains record",UrlRecordDao.findByUrl(rec.url));Log.i("PurlSavedMenuResponsive","skin="+skin+" locale="+lang+" menu actions and delete cancel passed");
     }
    }
   }
  }finally{Realm.setDefaultConfiguration(old);Realm.deleteRealm(cfg);File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();assertTrue(SharedPreferencesUtils.updateAppearance(c,ignored->originalAppearance));assertTrue(SharedPreferencesUtils.setAppLanguage(c,originalLanguage));}
 }
}
