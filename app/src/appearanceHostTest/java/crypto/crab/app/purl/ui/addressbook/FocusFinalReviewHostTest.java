package crypto.crab.app.purl.ui.addressbook;
import android.app.Application;
import android.graphics.drawable.RippleDrawable;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=36,application=Application.class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FocusFinalReviewHostTest {
    @Test public void clearDarkIconFocusMustBeVisible(){
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-night-xhdpi");
        Application a=ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppLanguage(a,"en");
        SharedPreferencesUtils.updateAppearance(a,x->x.select(Appearance.Skin.CLEAR).mode(Appearance.Mode.DARK));
        var owner=Robolectric.buildActivity(AddressBookDetailActivity.class).setup();
        try{
            var act=owner.get();
            var back=act.findViewById(R.id.back_arrow);
            assertTrue(back.getBackground() instanceof RippleDrawable);
            RippleDrawable ripple=(RippleDrawable)back.getBackground();
            int bg=act.getColor(R.color.b_bg);
            ripple.setBounds(0,0,96,96);
            ripple.setState(new int[]{
                android.R.attr.state_enabled,android.R.attr.state_focused
            }
            );
            ripple.jumpToCurrentState();
            android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas=new android.graphics.Canvas(image);
            canvas.drawColor(bg);
            ripple.draw(canvas);
            double contrast=1;
            for(int y=0;y<96;y++)for(int x=0;x<96;x++)contrast=Math.max(contrast,ColorUtils.calculateContrast(image.getPixel(x,y),bg));
            image.recycle();
            assertTrue("Focused background needs a visible indicator, contrast="+contrast,contrast>=3);
        }
        finally{
            owner.pause().stop().destroy();
        }
    }
}
