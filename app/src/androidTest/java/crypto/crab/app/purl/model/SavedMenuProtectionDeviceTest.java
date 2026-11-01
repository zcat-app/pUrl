package crypto.crab.app.purl.model;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class) public class SavedMenuProtectionDeviceTest {
 private static boolean marker(android.app.Instrumentation inst,int x,int y){Bitmap shot=inst.getUiAutomation().takeScreenshot();assertNotNull(shot);int pixel=shot.getPixel(x,y);shot.recycle();return Color.red(pixel)>225&&Color.blue(pixel)>225&&Color.green(pixel)<30;}
 private static void awaitFlag(boolean expected){long until=SystemClock.uptimeMillis()+5000;AtomicBoolean reached=new AtomicBoolean();while(SystemClock.uptimeMillis()<until&&!reached.get()){onView(withId(R.id.address_menu_visit)).inRoot(isDialog()).check((v,no)->{assertNull(no);var lp=(WindowManager.LayoutParams)v.getRootView().getLayoutParams();reached.set(((lp.flags&WindowManager.LayoutParams.FLAG_SECURE)!=0)==expected);});if(!reached.get())SystemClock.sleep(50);}assertTrue("live menu secure flag changed",reached.get());}
 @Test public void menuProtectionFollowsSettingBeforeAndAfterShow() throws Exception {
  var inst=InstrumentationRegistry.getInstrumentation();Context c=inst.getTargetContext();boolean oldPolicy=SharedPreferencesUtils.isAppProtectScreenContent(c);Appearance oldAppearance=SharedPreferencesUtils.getAppearance(c);String oldLanguage=SharedPreferencesUtils.getAppLanguage(c);assertTrue(SharedPreferencesUtils.setAppLanguage(c,"en"));
  File dir=Files.createTempDirectory(c.getCacheDir().toPath(),"p054-secure-popup-").toFile();RealmConfiguration old=Realm.getDefaultConfiguration(),cfg=AddressBookDatabase.configuration(dir,"fixture.realm");Realm.setDefaultConfiguration(cfg);
  try{UrlRecord rec=new UrlRecord();rec.url="https://example.invalid/saved";rec.name="Synthetic saved";rec.topic="Synthetic";assertEquals(UrlRecordDao.SaveResult.SAVED,UrlRecordDao.create(rec));
   for(Appearance.Skin skin:Appearance.Skin.values())for(boolean protect:new boolean[]{false,true}){
    assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c,protect));assertTrue(SharedPreferencesUtils.updateAppearance(c,a->a.select(skin).mode(Appearance.Mode.LIGHT)));
    try(var sc=ActivityScenario.<AddressBookActivity>launch(new Intent(c,AddressBookActivity.class));var cleanup=BoundedActivityAction.finishBeforeClose(sc)){
     SavedMenuResponsiveDeviceTest.enterRequestedLandscape(sc);AtomicBoolean ready=new AtomicBoolean();long until=SystemClock.uptimeMillis()+10000;while(SystemClock.uptimeMillis()<until&&!ready.get()){BoundedActivityAction.onActivity(sc,a->{RecyclerView r=a.findViewById(R.id.address_list);ready.set(r.getAdapter()!=null&&r.getAdapter().getItemCount()==1&&r.findViewHolderForAdapterPosition(0)!=null);});if(!ready.get())SystemClock.sleep(50);}assertTrue(ready.get());
     BoundedActivityAction.onActivity(sc,a->{assertEquals(protect,(a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);RecyclerView r=a.findViewById(R.id.address_list);assertTrue(r.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.address_more).performClick());});
     AtomicInteger x=new AtomicInteger(),y=new AtomicInteger(),flags=new AtomicInteger();onView(withId(R.id.address_menu_visit)).inRoot(isDialog()).check((v,no)->{assertNull(no);v.setBackgroundColor(Color.MAGENTA);int[] xy=new int[2];v.getLocationOnScreen(xy);x.set(xy[0]+v.getWidth()/2);y.set(xy[1]+Math.max(3,v.getHeight()/8));var lp=v.getRootView().getLayoutParams();assertTrue(lp instanceof WindowManager.LayoutParams);flags.set(((WindowManager.LayoutParams)lp).flags);});inst.waitForIdleSync();SystemClock.sleep(700);boolean marker=false;int pixel=0;for(int attempt=0;attempt<5;attempt++){Bitmap screenshot=inst.getUiAutomation().takeScreenshot();assertNotNull(screenshot);assertTrue(x.get()>=0&&x.get()<screenshot.getWidth()&&y.get()>=0&&y.get()<screenshot.getHeight());pixel=screenshot.getPixel(x.get(),y.get());screenshot.recycle();marker=Color.red(pixel)>225&&Color.blue(pixel)>225&&Color.green(pixel)<30;if(marker)break;SystemClock.sleep(200);}Log.i("PurlSavedMenuProtection","skin="+skin+" protect="+protect+" popupSecure="+((flags.get()&WindowManager.LayoutParams.FLAG_SECURE)!=0)+" syntheticMarkerVisible="+marker+" xy="+x.get()+","+y.get()+" rgba="+Integer.toHexString(pixel));
     assertEquals("dialog window follows protection setting",protect,(flags.get()&WindowManager.LayoutParams.FLAG_SECURE)!=0);if(protect)assertFalse("protected menu does not appear in screenshot",marker);else assertTrue("unprotected positive control shows synthetic popup marker",marker);
     if(!protect){assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c,true));awaitFlag(true);SystemClock.sleep(700);assertFalse("open menu protected after setting enabled",marker(inst,x.get(),y.get()));assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c,false));awaitFlag(false);SystemClock.sleep(700);assertTrue("open menu visible after protection disabled",marker(inst,x.get(),y.get()));Log.i("PurlSavedMenuProtection","skin="+skin+" live protection enabled and disabled while menu remained open");}
     inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
    }
   }
  }finally{assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c,oldPolicy));Realm.setDefaultConfiguration(old);Realm.deleteRealm(cfg);File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();assertTrue(SharedPreferencesUtils.updateAppearance(c,ignored->oldAppearance));assertTrue(SharedPreferencesUtils.setAppLanguage(c,oldLanguage));}
 }
}
