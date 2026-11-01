package crypto.crab.app.purl.ui;

import android.app.Application;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/**
 * The shared disabled-action look is derived from the owner's enabled flag in both directions: disabled draws the skin's
 * boundary (B: 2dp, at least 3:1 against the page; E: dashed, dimmer) and a state icon; enabled restores the exact original look,
 * and the flag, id and listener are never touched by the helper.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class DisabledActionStyleHostTest {
    @Test public void disabledLooksFollowTheEnabledFlagBothWaysInEverySkinAndMode() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h800dp-port-notnight-xhdpi");
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(skin).mode(mode)));
            final var owner = Robolectric.buildActivity(MainActivity.class).setup();
            try {
                final var activity = owner.get();
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                for (var kind : DisabledActionStyle.Kind.values()) {
                    final var button = new MaterialButton(activity);
                    button.setText("Action");
                    button.setId(R.id.live_send);
                    final boolean[] clicked = {false};
                    button.setOnClickListener(v -> clicked[0] = true);
                    final var icon = button.getIcon();
                    final int stroke = button.getStrokeWidth();
                    final var background = button.getBackground();
                    final var tint = button.getBackgroundTintList();
                    final var text = button.getTextColors();
                    final String where = skin + "/" + mode + "/" + kind;

                    button.setEnabled(false);
                    DisabledActionStyle.apply(button, zorro, kind);
                    assertFalse(where + " flag is the owner's", button.isEnabled());
                    assertNotNull(where + " draws a state icon", button.getIcon());
                    assertNotSame(where + " icon differs from the original", icon, button.getIcon());
                    if (zorro) {
                        assertEquals(where + " dashed outline is the background drawable", 0, button.getStrokeWidth());
                        assertNotNull(where, button.getBackground());
                    } else {
                        assertEquals(where + " 2dp boundary", Math.round(2 * activity.getResources().getDisplayMetrics().density), button.getStrokeWidth());
                        final int page = AppearanceResources.color(activity, R.attr.purlBackground);
                        final double ratio = ColorUtils.calculateContrast(button.getStrokeColor().getDefaultColor(), page);
                        assertTrue(where + " boundary contrast " + ratio, ratio >= 3.0);
                    }
                    // Idempotent while disabled.
                    DisabledActionStyle.apply(button, zorro, kind);
                    assertNotNull(where, button.getIcon());

                    button.setEnabled(true);
                    DisabledActionStyle.apply(button, zorro, kind);
                    assertTrue(where + " flag is the owner's", button.isEnabled());
                    assertSame(where + " original icon restored", icon, button.getIcon());
                    // MaterialButton reports stroke 0 once a skin drawable replaced its own background; the restored background IS the original
                    // drawable, which draws its own stroke, so the identity is the contract there and the width is asserted where it is reported.
                    assertSame(where + " original background restored", background, button.getBackground());
                    if (!zorro) assertEquals(where + " original stroke restored", stroke, button.getStrokeWidth());
                    assertEquals(where + " original tint restored", tint, button.getBackgroundTintList());
                    assertEquals(where + " original text colours restored", text, button.getTextColors());
                    assertTrue(where + " listener intact", button.performClick() && clicked[0]);
                    assertEquals(where + " id intact", R.id.live_send, button.getId());
                }
                // A plain view is never repainted.
                DisabledActionStyle.apply(new android.view.View(activity), zorro, DisabledActionStyle.Kind.LATER);
            } finally { owner.pause().stop().destroy(); }
        }
    }
}
