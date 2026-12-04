package crypto.crab.app.purl.model;
import android.content.Context;
import android.content.Intent;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.os.SystemClock;
import android.util.Log;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class) public class SavedMenuProtectionDeviceTest {
 private static void assertCapture(Instrumentation instrumentation, Point marker, boolean secure) {
  instrumentation.waitForIdleSync();
  SystemClock.sleep(700); // Let the window and its updated security flag reach the compositor.
  for (int attempt = 0; attempt < 5; attempt++) {
   awaitFlag(secure);
   final Bitmap shot = instrumentation.getUiAutomation().takeScreenshot();
   if (shot == null) {
    assertTrue("Capture may be denied only with the menu window secured", secure);
    return;
   }
   final boolean visible;
   try {
    assertTrue(marker.x >= 0 && marker.x < shot.getWidth() && marker.y >= 0 && marker.y < shot.getHeight());
    final int pixel = shot.getPixel(marker.x, marker.y);
    visible = Color.red(pixel) > 225 && Color.blue(pixel) > 225 && Color.green(pixel) < 30;
   } finally {
    shot.recycle();
   }
   if (secure) assertFalse("Protected menu marker appears in a screenshot", visible);
   else if (visible) return;
   SystemClock.sleep(200);
  }
  assertTrue("Unprotected positive control must show the synthetic menu marker", secure);
 }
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
     final var marker = new AtomicReference<Point>();
     onView(withId(R.id.address_menu_visit)).inRoot(isDialog()).check((view, error) -> {
      if (error != null) throw error;
      view.setBackgroundColor(Color.MAGENTA);
      final var location = new int[2];
      view.getLocationOnScreen(location);
      marker.set(new Point(location[0] + view.getWidth() / 2, location[1] + Math.max(3, view.getHeight() / 8)));
     });
     assertCapture(inst, marker.get(), protect);
     if (!protect) {
      assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c, true));
      assertCapture(inst, marker.get(), true);
      assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c, false));
      assertCapture(inst, marker.get(), false);
      Log.i("PurlSavedMenuProtection", "skin=" + skin + " live protection enabled and disabled while menu remained open");
     }
     inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
    }
   }
  }finally{assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(c,oldPolicy));Realm.setDefaultConfiguration(old);Realm.deleteRealm(cfg);File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();assertTrue(SharedPreferencesUtils.updateAppearance(c,ignored->oldAppearance));assertTrue(SharedPreferencesUtils.setAppLanguage(c,oldLanguage));}
 }
}
