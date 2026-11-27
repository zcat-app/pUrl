package crypto.crab.app.purl.ui;
import android.app.Application;
import android.os.*;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import java.io.File;
import java.util.concurrent.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class)
public class SettingsFinalReviewHostTest {
    private Application setup(){
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        Application a=ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(a,"en");
        SharedPreferencesUtils.updateAppearance(a,x->Appearance.defaults());
        return a;
    }
    private ExecutorService writer()throws Exception{
        var f=SettingsActivity.class.getDeclaredField("APPEARANCE_WRITER");
        f.setAccessible(true);
        return (ExecutorService)f.get(null);
    }
    private void settle()throws Exception{
        for(int i=0;i<3;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            writer().submit(()->{
            }
            ).get(5,TimeUnit.SECONDS);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void restoredOldWidgetsMustNotOverwriteAcceptedChoice()throws Exception{
        Application a=setup();
        CountDownLatch release=new CountDownLatch(1),entered=new CountDownLatch(1);
        writer().submit(()->{
            entered.countDown();try{
                release.await();
            }
            catch(InterruptedException e){
                throw new RuntimeException(e);
            }
        }
        );
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        var old=Robolectric.buildActivity(SettingsActivity.class).setup();
        try{
            old.get().findViewById(R.id.skin_zorro).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Bundle saved=new Bundle();
            old.pause().saveInstanceState(saved).stop().destroy();
            release.countDown();
            writer().submit(()->{
            }
            ).get(5,TimeUnit.SECONDS);
            assertEquals(Appearance.Skin.ZORRO,SharedPreferencesUtils.getAppearance(a).skin());
            var next=Robolectric.buildActivity(SettingsActivity.class).setup(saved);
            try{
                settle();
                assertEquals("restoring checked widget must not issue a preference command",Appearance.Skin.ZORRO,SharedPreferencesUtils.getAppearance(a).skin());
            }
            finally{
                next.pause().stop().destroy();
            }
        }
        finally{
            release.countDown();
        }
    }
    @Test public void replacementMustShowFailedExplicitSave()throws Exception{
        Application a=setup();
        File pending=new File(a.getFilesDir(),"appearance-v1.pending");
        assertTrue(pending.mkdir());
        File blocker=new File(pending,"fixture");
        assertTrue(blocker.createNewFile());
        CountDownLatch release=new CountDownLatch(1),entered=new CountDownLatch(1);
        writer().submit(()->{
            entered.countDown();try{
                release.await();
            }
            catch(InterruptedException e){
                throw new RuntimeException(e);
            }
        }
        );
        assertTrue(entered.await(5,TimeUnit.SECONDS));
        var old=Robolectric.buildActivity(SettingsActivity.class).setup();
        try{
            old.get().findViewById(R.id.skin_zorro).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Bundle saved=new Bundle();
            old.pause().saveInstanceState(saved).stop().destroy();
            var next=Robolectric.buildActivity(SettingsActivity.class).setup(saved);
            try{
                release.countDown();
                settle();
                assertEquals(Appearance.Skin.CLEAR,SharedPreferencesUtils.getAppearance(a).skin());
                assertEquals(next.get().getString(R.string.appearance_failed),((TextView)next.get().findViewById(R.id.appearance_status)).getText().toString());
            }
            finally{
                next.pause().stop().destroy();
            }
        }
        finally{
            release.countDown();
            writer().submit(()->{
            }
            ).get(5,TimeUnit.SECONDS);
            blocker.delete();
            pending.delete();
        }
    }
}
