package crypto.crab.app.purl.ui.web;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;

import static crypto.crab.app.purl.StartChoiceChecks.visibleCopy;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class VisitProgressPanelDeviceTest {
    @Test public void elapsedTimeChangesCopyWithoutStartingOrCancellingAVisit() {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<VisitActivity> scenario = ActivityScenario.launch(new Intent(context, VisitActivity.class))) {
            scenario.onActivity(host -> {
                final var calls = new java.util.concurrent.atomic.AtomicInteger();
                final boolean zorro = AppearanceActivity.isZorro(host);
                for (String route : new String[]{"I2P", "Tor", "Nym"}) {
                    final var panel = new VisitProgressPanel(host, route, "https://example.invalid/", calls::incrementAndGet);
                    host.addContentView(panel, new android.view.ViewGroup.LayoutParams(-1, -1));
                    if (route.equals("Nym")) {
                        panel.setNymWarning(null);
                        visibleCopy(panel, host.getString(R.string.vp_nym_dns));
                        panel.setNymWarning("");
                        visibleCopy(panel, host.getString(R.string.vp_requester));
                        panel.setNymWarning("resolver.invalid");
                        visibleCopy(panel, host.getString(R.string.vp_resolver, "resolver.invalid"));
                    } else visibleCopy(panel, host.getString(R.string.vp_dns, route));
                    panel.render(VisitProgressPanel.Stage.VIEWER, 59_999, true, false, route);
                    visibleCopy(panel, host.getString(R.string.vp_auto));
                    visibleCopy(panel, host.getString(R.string.vp_connect, route));
                    visibleCopy(panel, "00:59");
                    if (route.equals("I2P")) {
                        panel.setElapsed(60_000);
                        visibleCopy(panel, host.getString(R.string.vp_still));
                        visibleCopy(panel, host.getString(R.string.vp_viewer));
                        panel.render(VisitProgressPanel.Stage.VIEWER, 120_000, false, true, route);
                        visibleCopy(panel, host.getString(zorro ? R.string.vp_z_expired : R.string.vp_expired));
                        visibleCopy(panel, host.getString(R.string.vp_manual, host.getString(R.string.load_page)));
                    }
                    panel.render(VisitProgressPanel.Stage.PAGE, 24_999, false, false, route);
                    visibleCopy(panel, host.getString(R.string.vp_page));
                    final var stop = visibleCopy(panel, host.getString(R.string.viewer_stop_loading));
                    panel.setElapsed(25_000);
                    visibleCopy(panel, host.getString(zorro ? R.string.vp_z_slow : R.string.vp_slow));
                    assertSame(stop, visibleCopy(panel, host.getString(R.string.viewer_stop_loading)));
                    assertEquals(0, calls.get());
                    assertTrue(stop.performClick());
                    assertEquals(1, calls.getAndSet(0));
                    ((android.view.ViewGroup) panel.getParent()).removeView(panel);
                }
            });
        }
    }
}
