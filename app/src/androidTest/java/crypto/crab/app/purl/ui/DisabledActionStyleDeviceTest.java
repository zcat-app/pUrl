package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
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
}
