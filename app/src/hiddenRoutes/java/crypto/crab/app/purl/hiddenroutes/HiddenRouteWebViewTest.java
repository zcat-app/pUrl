package crypto.crab.app.purl.hiddenroutes;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import crypto.crab.app.purl.BoundedActivityAction;

/** One native TCP boundary observation. No real Tor, DNS, UDP or cookie-isolation claim. */
@RunWith(AndroidJUnit4.class)
public final class HiddenRouteWebViewTest {
    private final Handler main = new Handler(Looper.getMainLooper());

    @Test public void nativeHostnameAdmissionPrecedesLoopbackForwarding() throws Exception {
        assertEquals("Explicit isolated diagnostic argument required", "true",
                InstrumentationRegistry.getArguments().getString("purlHiddenRouteProbe"));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Opt-in fixture overlay absent", context.getResources().getIdentifier(
                "p045_fixture_network_security", "xml", context.getPackageName()) != 0);
        assertTrue(android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(HiddenRouteDiagnosticActivity.HOST));
        assertTrue(android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(HiddenRouteDiagnosticActivity.DENIED));
        assertFalse(android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("example.com"));
        assertTrue("Unsupported native SOCKS proxy seam", WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));

        try (final var fixture = new HiddenRouteFixture();
             final var broker = new HiddenRouteBroker(HiddenRouteDiagnosticActivity.HOST, fixture.port())) {
            boolean proxyReady = false;
            try {
                final var installed = new CountDownLatch(1);
                final var config = new ProxyConfig.Builder().addProxyRule("socks://127.0.0.1:" + broker.port())
                        .removeImplicitRules().build();
                onMain(() -> ProxyController.getInstance().setProxyOverride(config, main::post, installed::countDown));
                assertTrue("Proxy setup deadline", installed.await(5, TimeUnit.SECONDS)); proxyReady = true;
                HiddenRouteDiagnosticActivity.destroyed = false;
                final var intent = new Intent(context, HiddenRouteDiagnosticActivity.class);
                try (final var scenario = ActivityScenario.<HiddenRouteDiagnosticActivity>launch(intent);
                     final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        assertFalse(activity.webView.getSettings().getSafeBrowsingEnabled());
                        activity.loadFixture(fixture.port(), "/page");
                    });
                    title(scenario, "page-ready"); assertEquals(1, fixture.page.get());
                    BoundedActivityAction.onActivity(scenario, activity -> activity.webView.evaluateJavascript("document.forms[0].submit()", null));
                    title(scenario, "form-ready"); assertEquals(1, fixture.post.get());

                    script(scenario, "window.fixtureSocket=new WebSocket('ws://" + HiddenRouteDiagnosticActivity.HOST + ":" + fixture.port()
                            + "/ws');fixtureSocket.onopen=()=>fixtureSocket.send('ping');fixtureSocket.onmessage=e=>{if(e.data==='p045-ack')document.title='ws-ack';fixtureSocket.close()}");
                    title(scenario, "ws-ack"); assertEquals(1, fixture.websocket.get());

                    script(scenario, "window.fixtureImage=new Image();fixtureImage.onload=()=>document.title='image-ok';fixtureImage.src='/pixel';document.body.appendChild(fixtureImage)");
                    title(scenario, "image-ok"); assertEquals(1, fixture.image.get());
                    await(() -> broker.active.get() == 0, 5000);

                    final int connectors = broker.connectorCalls.get(), denials = broker.denied.get();
                    script(scenario, "window.deniedImage=new Image();deniedImage.onerror=()=>document.title='image-denied';deniedImage.src='http://"
                            + HiddenRouteDiagnosticActivity.DENIED + ":" + fixture.port() + "/deny';document.body.appendChild(deniedImage)");
                    title(scenario, "image-denied"); await(() -> broker.denied.get() > denials, 5000);
                    assertEquals("Denied native resource reached connector", connectors, broker.connectorCalls.get());

                    final int beforeRedirect = broker.connectorCalls.get(), beforeRedirectDenials = broker.denied.get();
                    BoundedActivityAction.onActivity(scenario, activity -> activity.loadFixture(fixture.port(), "/redirect"));
                    await(() -> fixture.redirect.get() == 1 && broker.denied.get() > beforeRedirectDenials, 5000);
                    await(() -> broker.active.get() == 0, 5000);
                    assertEquals("Only admitted redirect source may connect", beforeRedirect + 1, broker.connectorCalls.get());
                    assertEquals("Native test destinations must be supplied as SOCKS domains", 0, broker.ipv4Requests.get() + broker.ipv6Requests.get());
                    assertTrue(broker.domainRequests.get() >= 6);
                    assertNull("Loopback fixture failed", fixture.failure.get());
                    assertEquals(0, broker.malformed.get()); assertEquals(0, broker.saturated.get());
                    final var provider = WebView.getCurrentWebViewPackage();
                    Log.i("PurlHidden045", new JSONObject().put("event", "native_boundary")
                            .put("sdk", Build.VERSION.SDK_INT).put("process_arch", System.getProperty("os.arch"))
                            .put("process_64bit", android.os.Process.is64Bit()).put("provider", provider == null ? "unavailable" : provider.packageName)
                            .put("provider_version", provider == null ? "unavailable" : provider.versionName)
                            .put("domain_requests", broker.domainRequests.get()).put("connectors", broker.connectorCalls.get())
                            .put("denials", broker.denied.get()).put("http", fixture.page.get()).put("post", fixture.post.get())
                            .put("ws_ack", fixture.websocket.get()).put("redirect", fixture.redirect.get())
                            .put("real_hidden_network", false).put("dns_containment_measured", false).toString());
                }
            } finally {
                if (proxyReady) {
                    assertTrue("Destroy WebView before clearing process-wide route", HiddenRouteDiagnosticActivity.destroyed);
                    final var cleared = new CountDownLatch(1);
                    onMain(() -> ProxyController.getInstance().clearProxyOverride(main::post, cleared::countDown));
                    assertTrue("Proxy clear deadline", cleared.await(5, TimeUnit.SECONDS));
                }
                broker.close(); fixture.close();
                assertTrue("Broker workers survived destruction", broker.awaitStopped(3000));
                assertTrue("Fixture workers survived destruction", fixture.awaitStopped());
            }
        }
    }

    private static void script(final ActivityScenario<HiddenRouteDiagnosticActivity> scenario, final String script) {
        BoundedActivityAction.onActivity(scenario, activity -> activity.webView.evaluateJavascript(script, null));
    }
    private static void title(final ActivityScenario<HiddenRouteDiagnosticActivity> scenario, final String expected) throws Exception {
        final var found = new AtomicBoolean();
        await(() -> {
            BoundedActivityAction.onActivity(scenario, activity -> found.set(expected.equals(activity.webView.getTitle())));
            return found.get();
        }, 5000);
    }
    private static void await(final BooleanSupplier condition, final long timeoutMs) throws Exception {
        final long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        while (!condition.getAsBoolean() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(25);
        assertTrue("Bounded native observation missing", condition.getAsBoolean());
    }
    private static void onMain(final Runnable action) throws Exception {
        final var done = new java.util.concurrent.FutureTask<Void>(() -> { action.run(); return null; });
        new Handler(Looper.getMainLooper()).post(done);
        try { done.get(5, TimeUnit.SECONDS); }
        finally { done.cancel(false); }
    }
}
