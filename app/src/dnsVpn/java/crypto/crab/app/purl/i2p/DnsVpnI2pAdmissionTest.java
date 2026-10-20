package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.dnsvpn.DnsVpnDeviceTest;
import crypto.crab.app.purl.dnsvpn.DnsVpnTrialActivity;
import crypto.crab.app.purl.dnsvpn.DnsVpnTrialService;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Actual unchanged admission discriminator; no router Start or DNS-containment claim. */
@IsolatedTorProbe
public final class DnsVpnI2pAdmissionTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/";

    @Test public void originalStartAdmissionHasBeforeGuardedAndAfterControls() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit disposable I2P/VPN admission trial", "true".equals(args.getString("purlDnsVpnI2pAdmission")));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(Integer.parseInt(args.getString("purlDnsVpnExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        DnsVpnDeviceTest.emit(new JSONObject().put("event", "i2p_admission_identity").put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName)
                .put("version", provider.versionName).put("uid", android.os.Process.myUid()));
        final var cm = context.getSystemService(ConnectivityManager.class);
        assertFalse("Never replace an existing VPN", DnsVpnDeviceTest.hasVpn(cm));
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context), oldTor = SharedPreferencesUtils.isAppUseTor(context);
        DnsVpnTrialService.Session session = null;
        final var guarded = new AtomicReference<I2pController.StartRefusal>();
        try {
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseJavascript(context, true);
            observe("before", null, true);
            try (final var binding = new DnsVpnDeviceTest.TrialBinding(context.getApplicationContext());
                 final ActivityScenario<DnsVpnTrialActivity> trial = ActivityScenario.launch(new Intent(context, DnsVpnTrialActivity.class))) {
                DnsVpnDeviceTest.awaitTrial(trial, DnsVpnTrialActivity::connected, "Original trial binding");
                assertNotNull("Fresh disposable consent required", android.net.VpnService.prepare(context));
                BoundedActivityAction.onActivity(trial, DnsVpnTrialActivity::prepareTrial);
                DnsVpnDeviceTest.chooseConsent(true);
                DnsVpnDeviceTest.awaitTrial(trial, activity -> activity.prepared, "Actual system VPN consent");
                final var original = new AtomicReference<DnsVpnTrialService.Session>();
                BoundedActivityAction.onActivity(trial, activity -> {
                    try { activity.beginTrial(); original.set(activity.session); }
                    catch (Exception failure) { throw new AssertionError(failure); }
                });
                session = original.get(); assertNotNull(session);
                final long ready = SystemClock.elapsedRealtime() + 5000;
                while (!DnsVpnDeviceTest.hasVpn(cm) && SystemClock.elapsedRealtime() < ready) SystemClock.sleep(50);
                assertTrue("Actual VPN network", DnsVpnDeviceTest.hasVpn(cm));
                DnsVpnDeviceTest.networks(cm, "i2p_guarded");
                guarded.set(observe("guarded", session, false));
                DnsVpnDeviceTest.assertHealthy(session);
                session.stop(); assertTrue("Original TUN reader/FD retirement", session.awaitRetired(2000));
                DnsVpnDeviceTest.receipts(session, "i2p_admission_guard_retired");
                final long removed = SystemClock.elapsedRealtime() + 5000;
                while (DnsVpnDeviceTest.hasVpn(cm) && SystemClock.elapsedRealtime() < removed) SystemClock.sleep(50);
                assertFalse("Original VPN removed", DnsVpnDeviceTest.hasVpn(cm));
            }
            observe("after", null, true);
            DnsVpnDeviceTest.emit(new JSONObject().put("event", "i2p_admission_complete")
                    .put("guarded_refusal", guarded.get().name()).put("router_started", false)
                    .put("dns_containment_verified", false));
            assertEquals("Unchanged actual I2P Start admission must remain usable with the guard", I2pController.StartRefusal.NONE, guarded.get());
        } finally {
            try {
                if (session != null) {
                    session.stop(); assertTrue("Final original TUN retirement", session.awaitRetired(2000));
                }
            } finally {
                SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
            }
        }
    }

    private static I2pController.StartRefusal observe(String phase, DnsVpnTrialService.Session session,
                                                     boolean requirePositive) throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var result = new AtomicReference<I2pController.StartRefusal>();
        try (final ActivityScenario<I2pVisitActivity> viewer = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
             final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
            I2pBrowsingDeviceTest.chooseScriptsOff(viewer);
            if (requirePositive) I2pBrowsingDeviceTest.await(viewer, activity ->
                    I2pController.get().startRefusal(activity, I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE,
                    15000, "Actual unguarded I2P admission positive: " + phase);
            else SystemClock.sleep(3000); // Observe a settled real callback interval, never manufacture capability facts.
            if (session != null) DnsVpnDeviceTest.assertHealthy(session);
            BoundedActivityAction.onActivity(viewer, activity -> {
                final var controller = I2pController.get();
                result.set(controller.startRefusal(activity, I2pVisitDestination.parse(URL)));
                assertNull("No private router preparation or automatic Start", I2pBrowsingDeviceTest.field(controller, "active"));
                final var parent = (AndroidI2pParentAdmission) I2pBrowsingDeviceTest.field(controller, "parentFacts");
                assertNotNull(parent);
                final var facts = parent.snapshot();
                final var network = parent.networkFor(facts);
                try {
                    DnsVpnDeviceTest.emit(new JSONObject().put("event", "i2p_admission").put("phase", phase)
                            .put("start_refusal", result.get().name()).put("parent_refusal", facts.refusal.name())
                            .put("internet", facts.network.internet.name()).put("validated", facts.network.validated.name())
                            .put("unmetered", facts.network.unmetered.name()).put("unblocked", facts.network.unblocked.name())
                            .put("unsuspended", facts.network.unsuspended.name()).put("revision", facts.revision)
                            .put("admitted_network", network == null ? JSONObject.NULL : network.toString())
                            .put("active_network", String.valueOf(context.getSystemService(ConnectivityManager.class).getActiveNetwork()))
                            .put("guard_live", session != null && !session.snapshot().closed).put("router_started", false));
                } catch (org.json.JSONException failure) { throw new AssertionError(failure); }
            });
            if (session != null) DnsVpnDeviceTest.assertHealthy(session);
        }
        return result.get();
    }
}
