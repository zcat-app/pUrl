package crypto.crab.app.purl.ui.web;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.ResponsiveIllustrationRow;
import crypto.crab.app.purl.ui.UserGuideActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import static org.junit.Assert.*;

/** Exercises production drawables in pinned Activity resources without starting a transfer or route. */
@RunWith(AndroidJUnit4.class)
public final class ZorroSpeechDeviceTest {
    @Test public void speechReflowsAndRouteInkCoversLabelAndGlyph() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var original = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(Appearance.Skin.ZORRO).mode(mode)));
                try (var scenario = ActivityScenario.launch(UserGuideActivity.class)) {
                    scenario.onActivity(activity -> {
                        assertTrue(LibraryViews.zorro(activity));
                        boolean dark = mode == Appearance.Mode.DARK;
                        assertEquals(dark, activity.presentation().dark());
                        int ink = activity.getColor(R.color.e_on_primary);
                        int fill = activity.getColor(R.color.e_primary);
                        assertTrue(ColorUtils.calculateContrast(ink, fill) >= 7);
                        for (boolean tor : new boolean[]{false, true}) {
                            var pill = LibraryViews.routePill(activity, tor);
                            assertEquals(activity.getString(tor ? R.string.live_tor : R.string.live_direct), pill.getText().toString());
                            assertEquals(ink, pill.getCurrentTextColor());
                            assertEquals(fill, draw(pill.getBackground()).getPixel(60, 60));
                            var glyph = draw(pill.getCompoundDrawablesRelative()[0]);
                            boolean found = false;
                            for (int x = 0; x < 120 && !found; x++)
                                for (int y = 0; y < 120; y++) if (glyph.getPixel(x, y) == ink) found = true;
                            assertTrue(found);
                        }
                        var parent = new LinearLayout(activity);
                        var refused = activity.getLayoutInflater().inflate(R.layout.e_nym_route_refusal, parent, false);
                        TextView reason = refused.findViewById(R.id.nym_mixnet_explanation);
                        assertEquals(activity.getColor(R.color.e_on_bubble), reason.getCurrentTextColor());
                        for (int layout : new int[]{R.layout.e_nym_mixnet_guidance, R.layout.e_received_file_save_guidance,
                                R.layout.e_clean_shared_row, R.layout.e_guide_page_clean, R.layout.e_guide_page_live,
                                R.layout.e_guide_page_routes}) {
                            var root = (LinearLayout) activity.getLayoutInflater().inflate(layout, parent, false);
                            var row = root instanceof ResponsiveIllustrationRow ? root : (LinearLayout) root.getChildAt(0);
                            var text = (TextView) row.getChildAt(1);
                            assertEquals(0xff1c1517, text.getCurrentTextColor());
                            for (int width : new int[]{4096, 160, 4096}) {
                                int pixels = Math.round(width * activity.getResources().getDisplayMetrics().density);
                                row.measure(View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY), 0);
                                assertEquals(width == 160 ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL, row.getOrientation());
                                if (layout == R.layout.e_guide_page_clean || layout == R.layout.e_guide_page_live
                                        || layout == R.layout.e_guide_page_routes) {
                                    assertEquals("Guide backdrop", 0xffc7b790,
                                            draw(row.getChildAt(0).getBackground()).getPixel(60, 60));
                                }
                                var background = draw(text.getBackground());
                                assertEquals(dark ? 0xffe4e2df : 0xfffffcf5, background.getPixel(60, 60));
                            }
                        }
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> original));
        }
    }

    private static Bitmap draw(Drawable drawable) {
        var bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, 120, 120);
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }
}
