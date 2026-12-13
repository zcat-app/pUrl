package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;

/** A button that waited in the disabled look must paint its own enabled fill again (not the style list's disabled branch). */
@RunWith(AndroidJUnit4.class)
public final class DisabledActionStyleDeviceTest {
    @Test public void filledButtonPaintsItsEnabledFillAfterAWait() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final ViewGroup host = new FrameLayout(activity);
                activity.getLayoutInflater().inflate(R.layout.i2p_visit_activity, host, true);
                // i2p_visit_start is the Clear skin's B.Btn.Filled; i2p_visit_load is the same style.
                for (int id : new int[] {R.id.i2p_visit_start, R.id.i2p_visit_load}) {
                    final MaterialButton button = host.findViewById(id);
                    button.setEnabled(false);
                    DisabledActionStyle.apply(button, false, DisabledActionStyle.Kind.LATER);
                    assertEquals(activity.getColor(R.color.b_disabled_container),
                            button.getBackgroundTintList().getColorForState(new int[0], 0));
                    button.setEnabled(true);
                    DisabledActionStyle.apply(button, false, DisabledActionStyle.Kind.LATER);
                    // The shape drawable resolves the fill with an empty state set, never with state_enabled.
                    assertEquals(activity.getColor(R.color.b_primary),
                            button.getBackgroundTintList().getColorForState(new int[0], 0));
                    assertEquals(activity.getColor(R.color.b_on_primary), button.getCurrentTextColor());
                    assertTrue(button.isEnabled());
                }
            });
        }
    }

    @Test public void zorroVisitPaintsEnabledFillAndLabelAfterWaiting() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
             var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final FrameLayout host = new FrameLayout(activity);
                activity.getLayoutInflater().inflate(R.layout.e_i2p_visit_activity, host, true);
                final MaterialButton start = host.findViewById(R.id.i2p_visit_start);
                for (int label : new int[] {R.string.i2p_names_refresh, R.string.i2p_address_add, R.string.i2p_visit_start}) {
                    start.setText(label);
                    checkTransition(start, R.color.e_primary, R.color.e_on_primary);
                }
                checkTransition(host.findViewById(R.id.i2p_visit_load), R.color.e_surface, R.color.e_ink);
            });
        }
    }

    private static void checkTransition(MaterialButton button, int fill, int ink) {
        button.setEnabled(false);
        DisabledActionStyle.apply(button, true, DisabledActionStyle.Kind.LATER);
        assertPaint(button, R.color.e_paper, R.color.e_disabled_text);
        button.setEnabled(true);
        DisabledActionStyle.apply(button, true, DisabledActionStyle.Kind.LATER);
        assertPaint(button, fill, ink);
    }

    private static void assertPaint(MaterialButton button, int fill, int ink) {
        final int width = Math.round(320 * button.getResources().getDisplayMetrics().density);
        button.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int height = button.getMeasuredHeight();
        button.layout(0, 0, width, height);
        button.jumpDrawablesToCurrentState();
        final Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            button.draw(new Canvas(image));
            assertEquals(button.getText().toString(), button.getContext().getColor(fill),
                    image.getPixel(width - button.getPaddingRight() / 2, height / 2));
            // Exclude the icon, outline and padding when looking for painted label pixels.
            final int expected = button.getContext().getColor(ink);
            for (int y = button.getCompoundPaddingTop(); y < height - button.getCompoundPaddingBottom(); y++) {
                for (int x = width / 2; x < width - button.getCompoundPaddingRight(); x++) {
                    if (image.getPixel(x, y) == expected) return;
                }
            }
            throw new AssertionError("Missing label ink for " + button.getText());
        } finally {
            image.recycle();
        }
    }
}
