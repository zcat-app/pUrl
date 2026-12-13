package crypto.crab.app.purl.ui.web;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import static crypto.crab.app.purl.StartChoiceChecks.visibleCopy;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class VisitProgressPanelDeviceTest {
    private static void visibleCount(View panel, String text, int expected) {
        final var matches = new java.util.ArrayList<View>();
        panel.findViewsWithText(matches, text, View.FIND_VIEWS_WITH_TEXT);
        int count = 0;
        for (var match : matches) {
            if (match instanceof TextView label && label.isShown()
                    && label.getText().toString().contains(text)) count++;
        }
        assertEquals(text, expected, count);
    }

    @Test public void onlyManagedRoutesOfferWebDnsWhileWarningsStayVisible() {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean original = SharedPreferencesUtils.isAppUseTor(context);
        try {
            // No destination opens the offline shell without starting Tor or loading a page.
            for (boolean tor : new boolean[]{true, false}) {
                SharedPreferencesUtils.setAppUseTor(context, tor);
                try (var scenario = ActivityScenario.launch(WebActivity.class)) {
                    scenario.onActivity(host -> {
                        assertEquals(tor ? WebActivity.ViewerRoute.TOR : WebActivity.ViewerRoute.DIRECT,
                                host.viewerRoute());
                        if (tor) assertNull(host.webDnsAction());
                        else assertEquals(host.getString(R.string.web_dns_change), host.webDnsAction().getText().toString());
                        for (String route : new String[]{"Tor", "I2P"}) {
                            final var panel = new VisitProgressPanel(host, route, "https://example.invalid/", () -> {});
                            host.addContentView(panel, new ViewGroup.LayoutParams(-1, -1));
                            visibleCopy(panel, host.getString(R.string.vp_dns, route));
                            visibleCount(panel, host.getString(R.string.web_dns_change), 0);
                            ((ViewGroup) panel.getParent()).removeView(panel);
                        }
                    });
                }
            }
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, original);
        }
    }

    @Test public void toolsNeedNoDisclosureAndDetailsContainOnlyAdditionalFacts() {
        try (var scenario = ActivityScenario.launch(VisitActivity.class)) {
            scenario.onActivity(host -> {
                final var page = VisitProgressPanel.Stage.PAGE;
                final var more = host.getString(R.string.vp_details);
                for (String route : new String[]{"Tor", "I2P", "Nym"}) {
                    final var calls = new java.util.concurrent.atomic.AtomicInteger();
                    final var panel = new VisitProgressPanel(host, route, "https://example.invalid/",
                            () -> fail("Tools or details cancelled page work"));
                    host.addContentView(panel, new ViewGroup.LayoutParams(-1, -1));
                    panel.setTools(calls::incrementAndGet);
                    if (route.equals("Nym")) {
                        panel.render(VisitProgressPanel.Stage.STARTING, 1000, false, false, "");
                        visibleCopy(panel, host.getString(R.string.vp_manual, host.getString(R.string.nym_viewer_load)));
                    }
                    panel.render(page, 32_000, false, false, "");
                    final var ready = host.getString(switch (route) {
                        case "Tor" -> R.string.wait_tor_page;
                        case "I2P" -> R.string.wait_i2p_page;
                        default -> R.string.wait_nym_page;
                    });
                    visibleCount(panel, ready, 1);
                    visibleCount(panel, more, 0);
                    final var tools = visibleCopy(panel, host.getString(R.string.visit_more));
                    assertTrue(tools.isEnabled() && tools.isClickable());
                    assertTrue(tools.performClick());
                    assertEquals(1, calls.get());
                    if (route.equals("Nym")) {
                        panel.setNymWarning("resolver.invalid");
                        final var lookup = host.getString(R.string.nym_start_managed_lookup, "resolver.invalid")
                                + " " + host.getString(R.string.nym_start_resolver_visibility);
                        visibleCopy(panel, host.getString(R.string.vp_resolver, "resolver.invalid"));
                        visibleCount(panel, lookup, 0);
                        final var toggle = visibleCopy(panel, more);
                        assertTrue(tools.isShown());
                        assertTrue(toggle.performClick());
                        visibleCopy(panel, lookup);
                        visibleCount(panel, ready, 1);
                        panel.setNymWarning("");
                        visibleCopy(panel, host.getString(R.string.nym_start_requester_resolves));
                        visibleCount(panel, lookup, 0);
                        panel.setNymWarning(null);
                        visibleCopy(panel, host.getString(R.string.vp_nym_dns));
                        visibleCount(panel, more, 0);
                        visibleCount(panel, host.getString(R.string.nym_start_requester_resolves), 0);
                    } else if (route.equals("I2P")) {
                        final var time = host.getString(R.string.i2p_visit_elapsed, 42, 558);
                        final var traffic = host.getString(R.string.i2p_visit_traffic_inline, "123", "45", 2, 8);
                        panel.render(page, 32_000, false, false, time + "\n" + traffic);
                        visibleCount(panel, time, 0);
                        assertTrue(tools.isShown());
                        assertTrue(visibleCopy(panel, more).performClick());
                        visibleCopy(panel, time + "\n" + traffic);
                        visibleCount(panel, ready, 1);
                        panel.render(page, 33_000, false, false, "");
                        visibleCount(panel, more, 0);
                        visibleCount(panel, traffic, 0);
                    }
                    assertSame(tools, visibleCopy(panel, host.getString(R.string.visit_more)));
                    assertEquals(1, calls.get());
                    ((ViewGroup) panel.getParent()).removeView(panel);
                }
            });
        }
    }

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
                    final boolean expired = mode.equals("automatic") || mode.equals("retired");
                    panel.render(stage, 120_000, false, expired, "");
                    if (!expired) visibleCopy(panel, host.getString(R.string.vp_long_manual));
                    if (mode.equals("automatic")) {
                        assertSame(footer, visibleCopy(panel, manual));
                        assertEquals(java.util.List.of(manual), changes);
                        assertEquals(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE,
                                footer.createAccessibilityNodeInfo().getLiveRegion());
                    }
                    panel.setElapsed(121_000);
                    panel.render(stage, 122_000, false, expired, "Updated details");
                    panel.render(VisitProgressPanel.Stage.VIEWER, 123_000, false, expired, "");
                    assertEquals(mode, mode.equals("automatic") ? java.util.List.of(manual) : java.util.List.of(), changes);
                    if (panel.getParent() != null) parent.removeView(panel);
                }
            });
        }
    }

    @Test public void localChecksShowPreparationUntilNetworkStartupForBothChoices() {
        try (var scenario = ActivityScenario.launch(VisitActivity.class)) {
            scenario.onActivity(host -> {
                for (boolean open : new boolean[]{true, false}) {
                    final var panel = new VisitProgressPanel(host, "I2P", "https://example.invalid/", () -> fail("Cancelled"));
                    host.addContentView(panel, new ViewGroup.LayoutParams(-1, -1));
                    for (int ms : new int[]{0, 59_999, 60_000, 119_999, 120_000}) {
                        final boolean expired = open && ms >= 120_000;
                        panel.render(VisitProgressPanel.Stage.LOCAL, ms, open && !expired, expired, "");
                        visibleCopy(panel, host.getString(ms < 60_000 ? R.string.i2p_check_preparing : R.string.i2p_check_still));
                        visibleCopy(panel, host.getString(ms < 60_000 ? R.string.i2p_check_before_network
                                : ms < 120_000 ? R.string.i2p_check_running
                                : expired ? R.string.i2p_check_expired : R.string.i2p_check_long));
                        visibleCopy(panel, host.getString(R.string.i2p_check_local));
                        visibleCopy(panel, open && !expired ? host.getString(R.string.vp_auto)
                                : host.getString(R.string.vp_manual, host.getString(R.string.load_page)));
                        assertTrue(visibleCopy(panel, host.getString(R.string.i2p_visit_cancel)).isEnabled());
                        visibleCount(panel, host.getString(R.string.vp_still), 0);
                        visibleCount(panel, host.getString(R.string.vp_router), 0);
                    }
                    panel.render(VisitProgressPanel.Stage.STARTING, 120_001, false, open, "");
                    visibleCopy(panel, host.getString(R.string.vp_still));
                    visibleCount(panel, host.getString(R.string.i2p_check_local), 0);
                    ((ViewGroup) panel.getParent()).removeView(panel);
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
