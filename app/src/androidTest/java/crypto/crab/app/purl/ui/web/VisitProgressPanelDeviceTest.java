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
    /** Count visible polite text updates, not installed screen-reader speech. */
    @Test public void stableTunnelsAnnounceOnlyTheLossOfAnActiveAutomaticOpen() {
        try (var scenario = ActivityScenario.launch(VisitActivity.class)) {
            scenario.onActivity(host -> {
                final var stage = VisitProgressPanel.Stage.TUNNELS;
                final var manual = host.getString(R.string.vp_manual, host.getString(R.string.load_page));
                for (String mode : new String[]{"automatic", "plain", "cancelled", "retired"}) {
                    final var panel = new VisitProgressPanel(host, "I2P", "http://example.i2p/", () -> { });
                    host.addContentView(panel, new android.view.ViewGroup.LayoutParams(-1, -1));
                    final boolean automatic = !mode.equals("plain");
                    panel.render(stage, 119_999, automatic, false, "I2P");
                    visibleCopy(panel, host.getString(R.string.vp_tunnels));
                    final var footer = visibleCopy(panel, automatic ? host.getString(R.string.vp_auto) : manual);
                    assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_NONE, footer.getAccessibilityLiveRegion());
                    final var changes = new java.util.ArrayList<String>();
                    footer.addTextChangedListener(new android.text.TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                            if (footer.isShown() && footer.getAccessibilityLiveRegion()
                                    == android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE) changes.add(s.toString());
                        }
                        @Override public void afterTextChanged(android.text.Editable s) { }
                    });
                    if (mode.equals("cancelled")) panel.render(stage, 119_999, false, false, "I2P");
                    final var parent = (android.view.ViewGroup) panel.getParent();
                    if (mode.equals("retired")) parent.removeView(panel);
                    panel.render(stage, 120_000, false, true, "I2P");
                    if (mode.equals("automatic")) {
                        assertSame(footer, visibleCopy(panel, manual));
                        assertEquals(java.util.List.of(manual), changes);
                        assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE,
                                footer.createAccessibilityNodeInfo().getLiveRegion());
                    }
                    panel.setElapsed(121_000);
                    panel.render(stage, 122_000, false, true, "Updated details");
                    panel.render(VisitProgressPanel.Stage.VIEWER, 123_000, false, true, "I2P");
                    assertEquals(mode, mode.equals("automatic") ? java.util.List.of(manual) : java.util.List.of(), changes);
                    if (panel.getParent() != null) parent.removeView(panel);
                }
            });
        }
    }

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
