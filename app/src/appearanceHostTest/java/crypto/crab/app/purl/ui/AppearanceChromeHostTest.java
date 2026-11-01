package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/** App-drawn inset background versus requested icon tone; not a capture of Android's system UI. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class AppearanceChromeHostTest {
    @Test public void statusInsetBackgroundContrastsWithRequestedIconsForEverySkinAndMode() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h800dp-port-notnight-xhdpi");
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(skin).mode(mode)));
            final var owner = Robolectric.buildActivity(MainActivity.class).setup();
            final var bitmap = Bitmap.createBitmap(822, 1600, Bitmap.Config.ARGB_8888);
            try {
                final var activity = owner.get();
                final View outer = ((ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
                ViewCompat.dispatchApplyWindowInsets(outer, new WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 48, 0, 0)).build());
                outer.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY));
                outer.layout(0, 0, 822, 1600);
                outer.draw(new Canvas(bitmap));
                final boolean darkIcons = WindowCompat.getInsetsController(activity.getWindow(),
                        activity.getWindow().getDecorView()).isAppearanceLightStatusBars();
                final int background = bitmap.getPixel(411, 12);
                assertEquals("App owns an opaque status-inset background", 255, Color.alpha(background));
                final double contrast = ColorUtils.calculateContrast(darkIcons ? Color.BLACK : Color.WHITE, background);
                assertTrue(skin + "/" + mode + " app-drawn status-inset contrast=" + contrast, contrast >= 4.5);
            } finally { bitmap.recycle(); owner.pause().stop().destroy(); }
        }
    }
}
