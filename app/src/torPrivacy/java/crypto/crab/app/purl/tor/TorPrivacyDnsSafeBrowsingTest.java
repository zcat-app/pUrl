package crypto.crab.app.purl.tor;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.http.SslError;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.Test;

import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.coverage.HttpPrivacyFixture;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import crypto.crab.app.purl.utils.WebResponseUtils;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Corrected external-DNS positives and real known-threat controls; isolated opt-in only. */
@IsolatedTorProbe
public class TorPrivacyDnsSafeBrowsingTest {
    private static final String TAG = "PurlPrivacy041";
    private static void optIn() {
        assumeTrue("Opt in to external DNS and harmless known-threat URLs", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlPrivacyDnsSafeProbe")));
    }

    @Test public void investigateOrdinaryHostDnsWithPositiveCaptureControls() throws Exception {
        optIn();
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        final var oldDirect = (OkHttpClient) directField.get(null);
        final var directDns = new AtomicInteger(); final var proxiedDns = new AtomicInteger();
        OkHttpClient direct = null, proxy = null;
        try (final var fixture = new HttpPrivacyFixture()) {
            final String calibration = hostname("calibration"); fixture.approveExampleHostname(calibration);
            boundary("direct", "dns_calibration", "start", calibration);
            boolean resolved = boundedResolve(calibration);
            emit(new JSONObject().put("event", "dns_calibration").put("host", calibration).put("resolved", resolved ? 1 : 0));
            boundary("direct", "dns_calibration", "end", calibration);
            direct = boundedClient(TorUtils.getHttpClient(false)).dns(host -> { directDns.incrementAndGet(); return Dns.SYSTEM.lookup(host); }).build();
            proxy = boundedClient(TorUtils.createTorClient(fixture.endpoint())).dns(host -> {
                proxiedDns.incrementAndGet(); throw new UnknownHostException("Controlled SOCKS client forbids local DNS");
            }).build();
            directField.set(null, direct);
            final var selectedProxy = proxy;
            try (final var controller = new TorFixtureController(fixture.endpoint(), ignored -> selectedProxy)) {
                SharedPreferencesUtils.setAppUseJavascript(context, true);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
                for (final String route : new String[]{"direct", "tor", "tor_unavailable"}) {
                    final boolean tor = !route.equals("direct");
                    SharedPreferencesUtils.setAppUseTor(context, tor);
                    try (final var viewer = new Viewer(ActivityScenario.launch(new Intent(context, WebActivity.class)
                            .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url("/page"))))) {
                        if (tor) androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                                .perform(androidx.test.espresso.action.ViewActions.click());
                        awaitPage(viewer.scenario);
                        if (route.equals("tor_unavailable")) { fixture.setProxyOnline(false); controller.markUnavailable(); }
                        final String nativeHost = hostname(route.equals("direct") ? "nativecontrol" : tor && route.equals("tor") ? "nativetor" : "nativeoutage");
                        fixture.approveExampleHostname(nativeHost);
                        final var before = fixture.snapshot(); final int dnsBefore = proxiedDns.get();
                        boundary(route, "native_wss_dns", "start", nativeHost);
                        final String nativeState = nativeWss(viewer.scenario, "wss://" + nativeHost + ":" + fixture.destinationPort() + "/ws");
                        emit(new JSONObject().put("event", "dns_observation").put("route", route).put("path", "native_wss_dns")
                                .put("host", nativeHost).put("state", new JSONObject(nativeState)).put("fixture_delta", delta(fixture, before))
                                .put("selected_proxy_dns_delta", proxiedDns.get() - dnsBefore).put("encrypted_exchange_verified", 0));
                        boundary(route, "native_wss_dns", "end", nativeHost);
                        final String adapterHost = hostname(route.equals("direct") ? "adaptercontrol" : route.equals("tor") ? "adaptertor" : "adapteroutage");
                        fixture.approveExampleHostname(adapterHost); final var beforeAdapter = fixture.snapshot();
                        final int directBefore = directDns.get(), proxyBefore = proxiedDns.get();
                        boundary(route, "adapter_https_dns", "start", adapterHost);
                        boolean adapterError = false;
                        try {
                            final var client = tor ? controller.controller().requireReadyClient() : direct;
                            try (final var response = client.newCall(new Request.Builder()
                                    .url("https://" + adapterHost + ":" + fixture.destinationPort() + "/control").build()).execute()) { }
                        } catch (java.io.IOException expected) { adapterError = true; }
                        emit(new JSONObject().put("event", "dns_observation").put("route", route).put("path", "adapter_https_dns")
                                .put("host", adapterHost).put("adapter_error", adapterError ? 1 : 0)
                                .put("direct_client_dns_delta", directDns.get() - directBefore).put("selected_proxy_dns_delta", proxiedDns.get() - proxyBefore)
                                .put("fixture_delta", delta(fixture, beforeAdapter)).put("encrypted_exchange_verified", 0));
                        boundary(route, "adapter_https_dns", "end", adapterHost);
                        final String prefetchHost = hostname(route.equals("direct") ? "prefetchcontrol" : route.equals("tor") ? "prefetchtor" : "prefetchoutage");
                        fixture.approveExampleHostname(prefetchHost);
                        boundary(route, "dns_prefetch", "start", prefetchHost);
                        final String prefetchState = evaluate(viewer.scenario, "var l=document.createElement('link');l.rel='dns-prefetch';l.href='//"
                                + prefetchHost + "';document.head.appendChild(l);JSON.stringify({created:1,rel_supported:l.relList.supports('dns-prefetch')?1:0})");
                        SystemClock.sleep(1500);
                        emit(new JSONObject().put("event", "dns_observation").put("route", route).put("path", "dns_prefetch")
                                .put("host", prefetchHost).put("state", new JSONObject((String)new JSONTokener(prefetchState).nextValue()))
                                .put("invocation_not_resolution_proof", 1));
                        boundary(route, "dns_prefetch", "end", prefetchHost);
                        evaluate(viewer.scenario, "if(window.p041dnsws)window.p041dnsws.close();true");
                    }
                }
            }
            fixture.assertHealthy();
        } finally {
            directField.set(null, oldDirect); closeClient(direct); closeClient(proxy);
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    @Test public void investigateDnsPrefetchHeaderControl() throws Exception {
        optIn();
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        final var oldDirect = directField.get(null);
        final var receivedHeaders = new java.util.concurrent.ConcurrentHashMap<String, String>();
        OkHttpClient direct = null, proxy = null;
        try (final var fixture = new HttpPrivacyFixture()) {
            final okhttp3.Interceptor receipt = chain -> {
                final var response = chain.proceed(chain.request());
                final String path = chain.request().url().encodedPath();
                if (path.startsWith("/hint-")) {
                    final String policy = WebResponseUtils.responseHeaders(response.headers()).get("X-DNS-Prefetch-Control");
                    receivedHeaders.put(path, policy == null ? "absent" : policy);
                }
                return response;
            };
            direct = boundedClient(TorUtils.getHttpClient(false)).addNetworkInterceptor(receipt).build();
            proxy = boundedClient(TorUtils.createTorClient(fixture.endpoint())).addNetworkInterceptor(receipt).build();
            directField.set(null, direct);
            final var selectedProxy = proxy;
            try (final var controller = new TorFixtureController(fixture.endpoint(), ignored -> selectedProxy)) {
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
                final String[] names = {"directdynamic", "directstatic", "tordynamiccontrol", "tordynamicoff", "torstaticcontrol", "torstaticoff"};
                for (int i = 0; i < names.length; i++) {
                    final boolean tor = i >= 2, staticHint = i == 1 || i >= 4, headerOff = i == 3 || i == 5;
                    final String host = hostname(names[i]), path = "/hint-" + names[i];
                    fixture.approveExampleHostname(host); fixture.registerHintDocument(path, host, staticHint, headerOff);
                    SharedPreferencesUtils.setAppUseTor(context, tor);
                    SharedPreferencesUtils.setAppUseJavascript(context, !staticHint);
                    final String route = tor ? "tor" : "direct";
                    final var before = fixture.snapshot();
                    boundary(route, names[i], "start", host);
                    final long started = SystemClock.elapsedRealtime();
                    try (final var viewer = new Viewer(ActivityScenario.launch(new Intent(context, WebActivity.class)
                            .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(path))))) {
                        if (tor && !staticHint) androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                                .perform(androidx.test.espresso.action.ViewActions.click());
                        awaitPage(viewer.scenario);
                        final var actualJs = new AtomicInteger(-1);
                        BoundedActivityAction.onActivity(viewer.scenario, activity -> actualJs.set(web(activity).getSettings().getJavaScriptEnabled() ? 1 : 0));
                        assertEquals("Hint fixture scripts setting", staticHint ? 0 : 1, actualJs.get());
                        assertEquals("Actual adapter response policy", headerOff ? "off" : "absent", receivedHeaders.get(path));
                        if (!staticHint) evaluate(viewer.scenario, "var l=document.createElement('link');l.rel='dns-prefetch';l.href='//"
                                + host + "';document.head.appendChild(l);true");
                        SystemClock.sleep(2000);
                        emit(new JSONObject().put("event", "dns_hint_policy").put("route", route).put("path", names[i]).put("host", host)
                                .put("static_hint", staticHint ? 1 : 0).put("actual_js", actualJs.get())
                                .put("actual_adapter_response_policy", receivedHeaders.get(path))
                                .put("controller_state", controller.controller().snapshot().state.name())
                                .put("fixture_delta", delta(fixture, before)).put("post_commit_observation_ms", 2000)
                                .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("invocation_not_resolution_proof", 1));
                        boundary(route, names[i], "end", host);
                    }
                }
            }
            fixture.assertHealthy();
        } finally {
            directField.set(null, oldDirect); closeClient(direct); closeClient(proxy);
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    /** Hint-only suffix observation: radio positives are admitted offline, never inferred here. */
    @Test public void investigateSpecialSuffixDnsHintsWithCalibratedControls() throws Exception {
        optIn();
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        final var oldDirect = directField.get(null);
        final var receivedBodies = new java.util.concurrent.ConcurrentHashMap<String, String>();
        final var receivedHeaders = new java.util.concurrent.ConcurrentHashMap<String, String>();
        final var proxyDns = new AtomicInteger();
        OkHttpClient direct = null, proxy = null;
        try {
            assertEquals("Selected actual SDK", 36, android.os.Build.VERSION.SDK_INT);
            assertEquals("Selected actual ABI", "x86_64", android.os.Build.SUPPORTED_ABIS[0]);
            assertTrue("Selected actual process", android.os.Process.is64Bit());
            assertEquals("Selected actual page size", 4096L, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
            assertTrue("Optional fixture overlay required", context.getResources().getIdentifier(
                    "p041_fixture_network_security", "xml", context.getPackageName()) != 0);
            assertTrue("Owned fixture cleartext required", android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("localhost"));
            assertFalse("Ordinary cleartext denial retained", android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("example.com"));
            assertTrue("Required native route feature", androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.PROXY_OVERRIDE));
            assertTrue("Required Tor script containment feature", androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT));
            final var provider = WebView.getCurrentWebViewPackage(); assertNotNull("Actual provider required", provider);
            emit(new JSONObject().put("event", "special_hint_identity").put("sdk", android.os.Build.VERSION.SDK_INT)
                    .put("abi", android.os.Build.SUPPORTED_ABIS[0]).put("process_page_size", 4096)
                    .put("provider", provider.packageName).put("provider_version", provider.versionName)
                    .put("proxy_supported", 1).put("document_start_supported", 1).put("fixture_cleartext_overlay", 1)
                    .put("native_circuit_verified", 0).put("expected_cells", 12));
            try (final var fixture = new HttpPrivacyFixture()) {
                final okhttp3.Interceptor guard = chain -> {
                    final var url = chain.request().url();
                    if (!url.scheme().equals("http") || url.port() != fixture.destinationPort() || !(url.host().equals("localhost")
                            || url.host().equals("127.0.0.1") || url.host().equals("control.purl.invalid")))
                        throw new java.io.IOException("Special hint probe forbids destination requests");
                    return chain.proceed(chain.request());
                };
                final okhttp3.Interceptor receipt = chain -> {
                    final var response = chain.proceed(chain.request());
                    final String path = chain.request().url().encodedPath();
                    if (path.startsWith("/hint-")) {
                        assertEquals("Actual fixture response", 200, response.code());
                        receivedBodies.put(path, response.peekBody(2048).string());
                        final String policy = WebResponseUtils.responseHeaders(response.headers()).get("X-DNS-Prefetch-Control");
                        receivedHeaders.put(path, policy == null ? "absent" : policy);
                    }
                    return response;
                };
                direct = boundedClient(TorUtils.getHttpClient(false)).addInterceptor(guard).addNetworkInterceptor(receipt).build();
                proxy = boundedClient(TorUtils.createTorClient(fixture.endpoint())).addInterceptor(guard).addNetworkInterceptor(receipt)
                        .dns(host -> { proxyDns.incrementAndGet(); throw new UnknownHostException("Controlled SOCKS forbids local DNS"); }).build();
                directField.set(null, direct);
                try (final var response = direct.newCall(new Request.Builder().url(fixture.url("/control")).build()).execute()) {
                    assertEquals(200, response.code()); assertEquals("p041-ok", response.body().string());
                }
                try (final var response = proxy.newCall(new Request.Builder().url(fixture.domainUrl("control.purl.invalid", "/control")).build()).execute()) {
                    assertEquals(200, response.code()); assertEquals("p041-ok", response.body().string());
                }
                assertTrue("Actual direct HTTP control", fixture.count("direct_control") > 0);
                assertTrue("Actual SOCKS domain HTTP control", fixture.count("socks_reserved_domain") > 0 && fixture.count("proxied_control") > 0);
                assertEquals("SOCKS control did not resolve locally", 0, proxyDns.get());
                emit(new JSONObject().put("event", "special_hint_transport_controls").put("direct_http", 1).put("socks_domain_http", 1));
                specialHintCalibration("calibrationbefore");
                final var selectedProxy = proxy;
                try (final var controller = new TorFixtureController(fixture.endpoint(), ignored -> selectedProxy)) {
                    SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
                    int completed = 0;
                    for (final boolean tor : new boolean[]{false, true}) {
                        for (final boolean staticHint : new boolean[]{true, false}) {
                            for (final String suffix : new String[]{"ordinary", "onion", "i2p"}) {
                                final String route = tor ? "tor" : "direct";
                                final String cell = route + (staticHint ? "static" : "dynamic") + suffix;
                                final String stem = "p041-" + cell + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos());
                                final String host = stem + (suffix.equals("ordinary") ? ".example.com" : suffix.equals("onion")
                                        ? ".aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaam2dqd.onion" : ".p049.i2p");
                                final var kind = crypto.crab.app.purl.utils.ViewerDestination.classifyHost(host).kind();
                                assertEquals("Local hint suffix classification", suffix.equals("ordinary")
                                        ? crypto.crab.app.purl.utils.ViewerDestination.Kind.ORDINARY : suffix.equals("onion")
                                        ? crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION : crypto.crab.app.purl.utils.ViewerDestination.Kind.UNSUPPORTED_I2P, kind);
                                final String path = "/hint-" + cell.replace("2", "two");
                                fixture.approveHintHostname(host); fixture.registerHintDocument(path, host, staticHint, false);
                                final String expectedBody = "<!doctype html><html><head><title>p041-page</title>"
                                        + (staticHint ? "<link rel='dns-prefetch' href='//" + host + "'>" : "")
                                        + "</head><body>Controlled hint fixture</body></html>";
                                SharedPreferencesUtils.setAppUseTor(context, tor);
                                SharedPreferencesUtils.setAppUseJavascript(context, !staticHint);
                                final var before = fixture.snapshot(); final long started = SystemClock.elapsedRealtime();
                                boundary(route, cell, "start", host);
                                final var retiredLease = new AtomicReference<crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator.RouteLease>();
                                try (final var viewer = new Viewer(ActivityScenario.launch(new Intent(context, WebActivity.class)
                                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url(path))))) {
                                    if (tor && !staticHint) specialHintScriptChoice(viewer.scenario);
                                    awaitPage(viewer.scenario);
                                    assertEquals("Actual complete synthetic document received", expectedBody, receivedBodies.get(path));
                                    assertEquals("Actual absent hint response policy", "absent", receivedHeaders.get(path));
                                    final var pinned = new AtomicReference<WebView>(); final var client = new AtomicReference<WebViewClient>();
                                    final var lease = new AtomicReference<crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator.RouteLease>();
                                    BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                                        pinned.set(web(activity)); client.set(web(activity).getWebViewClient());
                                        lease.set((crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator.RouteLease)
                                                specialHintField(specialHintField(activity, "renderer"), "lease"));
                                    });
                                    assertNotNull("Actual production client", client.get()); assertNotNull("Actual renderer lease", lease.get());
                                    retiredLease.set(lease.get());
                                    specialHintViewerReceipt(viewer.scenario, controller.controller(), tor, !staticHint, pinned.get(), client.get(), lease.get());
                                    if (!staticHint) {
                                        final String state = evaluate(viewer.scenario, "var l=document.createElement('link');l.rel='dns-prefetch';l.href='//"
                                                + host + "';document.head.appendChild(l);JSON.stringify({created:1,rel_supported:l.relList.supports('dns-prefetch')?1:0})");
                                        final var invocation = new JSONObject((String)new JSONTokener(state).nextValue());
                                        assertEquals("Actual hint insertion", 1, invocation.getInt("created"));
                                        assertEquals("Advertised dynamic hint support", 1, invocation.getInt("rel_supported"));
                                    }
                                    SystemClock.sleep(2000);
                                    final var actual = specialHintViewerReceipt(viewer.scenario, controller.controller(), tor, !staticHint, pinned.get(), client.get(), lease.get());
                                    final String channel = tor ? "proxied" : "direct";
                                    assertTrue("Exact fixture document reached selected channel", fixture.count(channel + "_" + path.substring(1).replace('-', '_'))
                                            > before.getOrDefault(channel + "_" + path.substring(1).replace('-', '_'), 0));
                                    if (tor) assertEquals("Tor document caused no direct HTTP", before.getOrDefault("direct_http", 0).intValue(), fixture.count("direct_http"));
                                    assertEquals("Tor selected client caused no local DNS", 0, proxyDns.get());
                                    emit(new JSONObject().put("event", "special_suffix_dns_hint").put("cell", cell).put("route", route)
                                            .put("host", host).put("suffix", suffix).put("static_hint", staticHint ? 1 : 0)
                                            .put("actual", actual).put("actual_adapter_response_policy", receivedHeaders.get(path))
                                            .put("exact_document_received", 1).put("fixture_delta", delta(fixture, before))
                                            .put("post_commit_observation_ms", 2000).put("elapsed_ms", SystemClock.elapsedRealtime() - started)
                                            .put("invocation_not_resolution_proof", 1).put("radio_positive_admission_pending", 1));
                                    boundary(route, cell, "end", host);
                                }
                                assertNotNull("Actual retired renderer lease receipt", retiredLease.get());
                                assertFalse("Finished renderer released its lease", retiredLease.get().isCurrent());
                                fixture.assertHealthy(); completed++;
                            }
                        }
                    }
                    assertEquals("Exact completed hint cells", 12, completed);
                }
                specialHintCalibration("calibrationafter"); fixture.assertHealthy();
            }
        } finally {
            directField.set(null, oldDirect); closeClient(direct); closeClient(proxy);
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static void specialHintCalibration(final String label) throws Exception {
        final String host = hostname(label); boundary("direct", label, "start", host);
        final var task = new FutureTask<Boolean>(() -> { try { InetAddress.getAllByName(host); return true; } catch (UnknownHostException expected) { return false; } });
        final var thread = new Thread(task, "purl-special-hint-calibration"); thread.setDaemon(true); thread.start();
        try {
            final boolean resolved = task.get(7, TimeUnit.SECONDS);
            emit(new JSONObject().put("event", "special_hint_calibration").put("host", host).put("resolved", resolved ? 1 : 0)
                    .put("lookup_return_not_capture_positive", 1));
            boundary("direct", label, "end", host);
        } finally {
            task.cancel(true); thread.join(1000);
            assertFalse("Calibration worker retired", thread.isAlive());
        }
    }

    private static void specialHintScriptChoice(final ActivityScenario<WebActivity> scenario) {
        final long deadline = SystemClock.elapsedRealtime() + 5000; final var chosen = new AtomicInteger();
        while (chosen.get() == 0 && SystemClock.elapsedRealtime() < deadline) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var dialog = (androidx.appcompat.app.AlertDialog) specialHintField(activity, "torJavaScriptDialog");
                if (dialog != null && dialog.isShowing()) {
                    final var button = dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
                    assertNotNull("Explicit script choice button", button);
                    assertEquals(activity.getString(R.string.tor_javascript_continue), button.getText().toString());
                    assertTrue("Explicit script choice activated", button.performClick()); chosen.set(1);
                }
            });
            if (chosen.get() == 0) SystemClock.sleep(50);
        }
        assertEquals("Bounded actual script choice", 1, chosen.get());
    }

    private static Object specialHintField(final Object owner, final String name) {
        try { final var field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(owner); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Production hint probe field unavailable: " + name, failure); }
    }

    private static JSONObject specialHintViewerReceipt(final ActivityScenario<WebActivity> scenario, final TorController controller,
                                                       final boolean tor, final boolean scripts, final WebView pinned,
                                                       final WebViewClient client, final crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator.RouteLease lease) {
        final var state = new AtomicReference<JSONObject>();
        BoundedActivityAction.onActivity(scenario, activity -> {
            assertSame("Actual renderer unchanged", pinned, web(activity));
            assertSame("Actual production client unchanged", client, pinned.getWebViewClient());
            assertSame("Actual lease unchanged", lease, specialHintField(specialHintField(activity, "renderer"), "lease"));
            assertTrue("Actual native route remains current", lease.isCurrent());
            assertEquals("Actual fixed route", tor ? crypto.crab.app.purl.ui.web.NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION
                    : crypto.crab.app.purl.ui.web.NativeRouteIdentity.Policy.DIRECT_HTTP, lease.identity().policy());
            assertEquals("Actual script setting", scripts, pinned.getSettings().getJavaScriptEnabled());
            assertFalse("Safe Browsing disabled for isolated hint scope", pinned.getSettings().getSafeBrowsingEnabled());
            if (tor) {
                final var transport = (TorController.ReadyRoute) specialHintField(specialHintField(activity, "renderer"), "transport");
                assertNotNull("Actual renderer Tor transport", transport); assertTrue("Actual transport generation current", transport.isCurrent());
                assertEquals("Lease/renderer generation match", lease.identity().generation(), transport.generation);
                assertEquals("Lease/renderer upstream match", lease.identity().upstream(), transport.endpoint);
                try { assertSame("Actual selected Tor client", controller.requireReadyClient(), transport.client()); }
                catch (java.io.IOException failure) { throw new AssertionError("Actual Tor client unavailable", failure); }
                assertEquals("Actual controlled readiness", TorController.State.READY, controller.snapshot().state);
            }
            try { state.set(new JSONObject().put("actual_js", scripts ? 1 : 0).put("actual_safe_browsing", 0)
                    .put("fixed_policy", lease.identity().policy().name()).put("generation", lease.identity().generation())
                    .put("lease_current", 1).put("renderer_and_client_stable", 1).put("native_circuit_verified", 0)); }
            catch (org.json.JSONException failure) { throw new AssertionError(failure); }
        });
        return state.get();
    }

    @Test public void investigateKnownThreatSafeBrowsingAndPlatformControls() throws Exception {
        optIn();
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        try {
            SharedPreferencesUtils.setAppUseJavascript(context, false);
            inventory(context);
            for (final String url : new String[]{PrivacyDiagnosticActivity.UI_MALWARE, PrivacyDiagnosticActivity.PUBLIC_MALWARE}) {
                for (final boolean safe : new boolean[]{false, true}) {
                    try (final var control = ActivityScenario.launch(PrivacyDiagnosticActivity.class);
                         final var finish = BoundedActivityAction.finishBeforeClose(control)) {
                        final var initialized = new AtomicInteger(-1);
                        final long initStarted = SystemClock.elapsedRealtime();
                        while (SystemClock.elapsedRealtime() - initStarted < 10000) {
                            BoundedActivityAction.onActivity(control, activity -> initialized.set(activity.initialized));
                            if (initialized.get() != -1) break;
                            SystemClock.sleep(50);
                        }
                        emit(new JSONObject().put("event", "safe_browsing_init").put("actual", initialized.get())
                                .put("elapsed_ms", SystemClock.elapsedRealtime() - initStarted));
                        final String path = url.equals(PrivacyDiagnosticActivity.UI_MALWARE) ? "hardcoded_ui_control" : "public_known_threat";
                        boundary("platform_direct", path + (safe ? "_on" : "_off"), "start", null);
                        BoundedActivityAction.onActivity(control, activity -> activity.begin(url, safe));
                        final long started = SystemClock.elapsedRealtime();
                        final var state = new AtomicReference<JSONObject>();
                        while (SystemClock.elapsedRealtime() - started < 10000) {
                            BoundedActivityAction.onActivity(control, activity -> {
                                try { state.set(new JSONObject().put("hits", activity.hits).put("threat", activity.lastThreat)
                                        .put("errors", activity.errors).put("finished", activity.finished)
                                        .put("actual_safe", activity.webView.getSettings().getSafeBrowsingEnabled() ? 1 : 0)); }
                                catch (Exception error) { throw new AssertionError(error); }
                            });
                            if (state.get().optInt("hits") > 0 || state.get().optInt("finished") > 0) break;
                            SystemClock.sleep(100);
                        }
                        emit(new JSONObject().put("event", "safe_browsing_known_threat").put("route", "platform_direct")
                                .put("path", path).put("selected_safe", safe ? 1 : 0).put("state", state.get())
                                .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("callback_policy", "back_to_safety_no_report")
                                .put("service_lookup_proven_by_ui_control", 0));
                        snapshot(context, "platform_" + path + (safe ? "_on" : "_off"));
                        boundary("platform_direct", path + (safe ? "_on" : "_off"), "end", null);
                    }
                }
            }
            for (final boolean tor : new boolean[]{false, true}) {
                SharedPreferencesUtils.setAppUseTor(context, tor);
                if (tor && !realTorReady(context)) continue;
                for (final boolean safe : new boolean[]{false, true}) {
                    SharedPreferencesUtils.setAppUseSafeBrowsing(context, safe);
                    productionKnownThreat(context, tor, safe);
                }
            }
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
        }
    }

    private static boolean realTorReady(final Context context) throws Exception {
        final var controller = TorController.get(context);
        final long started = SystemClock.elapsedRealtime();
        boundary("tor_real", "native_readiness", "start", null);
        try (final var viewer = new Viewer(ActivityScenario.launch(new Intent(context, WebActivity.class)))) {
            while (controller.snapshot().state == TorController.State.STARTING
                    && SystemClock.elapsedRealtime() - started < 90000) SystemClock.sleep(200);
            final var snapshot = controller.snapshot();
            emit(new JSONObject().put("event", "real_tor_readiness").put("state", snapshot.state.name())
                    .put("failure", snapshot.failure == null ? "none" : snapshot.failure.name())
                    .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("public_tor_cell_available", snapshot.state == TorController.State.READY ? 1 : 0));
            boundary("tor_real", "native_readiness", "end", null);
            return snapshot.state == TorController.State.READY;
        }
    }
    private static void productionKnownThreat(final Context context, final boolean tor, final boolean safe) throws Exception {
        final String route = tor ? "tor_real" : "direct";
        try (final var viewer = new Viewer(ActivityScenario.launch(new Intent(context, WebActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, PrivacyDiagnosticActivity.PUBLIC_MALWARE)))) {
            final var wrapped = new AtomicReference<ObservingClient>();
            BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                final var web = web(activity);
                final var client = new ObservingClient(web.getWebViewClient()); wrapped.set(client); web.setWebViewClient(client);
            });
            final var initialized = new CountDownLatch(1); final var initValue = new AtomicInteger(-1);
            BoundedActivityAction.onActivity(viewer.scenario, activity -> WebView.startSafeBrowsing(activity, value -> {
                initValue.set(Boolean.TRUE.equals(value) ? 1 : 0); initialized.countDown();
            }));
            initialized.await(10, TimeUnit.SECONDS);
            boundary(route, "public_known_threat" + (safe ? "_on" : "_off"), "start", null);
            final var setup = new AtomicReference<JSONObject>();
            BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                if (activity.findViewById(R.id.advanced_layout).getVisibility() != android.view.View.VISIBLE)
                    activity.findViewById(R.id.advanced).performClick();
            });
            final var reloadReady = new AtomicInteger();
            final long layoutStarted = SystemClock.elapsedRealtime();
            while (SystemClock.elapsedRealtime() - layoutStarted < 3000) {
                BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                    final var reload = activity.findViewById(R.id.action_reload_command);
                    final var rect = new Rect();
                    reloadReady.set(reload.isShown() && reload.isEnabled() && reload.getGlobalVisibleRect(rect)
                            && rect.width() > 0 && rect.height() > 0 ? 1 : 0);
                });
                if (reloadReady.get() == 1) break;
                SystemClock.sleep(50);
            }
            snapshot(context, route + (safe ? "_on" : "_off") + "_before_reload");
            assertEquals("Explicit Reload has no settled visible bounds", 1, reloadReady.get());
            // Reload reconfigures and replaces the client. Reattach on the same main-thread turn,
            // then require the new exact GET to have actually passed through this observer.
            BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                final var view = web(activity);
                final var client = wrapped.get();
                final var reload = activity.findViewById(R.id.action_reload_command);
                final var rect = new Rect();
                assertTrue("Explicit Reload has no visible bounds", reload.isShown() && reload.isEnabled()
                        && reload.getGlobalVisibleRect(rect) && rect.width() > 0 && rect.height() > 0);
                client.reset();
                assertTrue("Inspect Reload dispatches its command", reload.performClick());
                final boolean detached = view.getWebViewClient() != client;
                assertSame("Reload must preserve the original single production inspector", client.delegate, view.getWebViewClient());
                view.setWebViewClient(client);
                try { setup.set(new JSONObject().put("detached_by_reload_configuration", detached ? 1 : 0)
                        .put("reattached_same_main_turn", view.getWebViewClient() == client ? 1 : 0)
                        .put("reload_visible_width", rect.width()).put("reload_visible_height", rect.height())
                        .put("perform_click_is_not_touch_reachability_proof", 1)); }
                catch (Exception error) { throw new AssertionError(error); }
            });
            final long started = SystemClock.elapsedRealtime(); final var state = new AtomicReference<JSONObject>();
            final var observerStable = new AtomicInteger(1);
            while (SystemClock.elapsedRealtime() - started < 12000) {
                BoundedActivityAction.onActivity(viewer.scenario, activity -> {
                    if (web(activity).getWebViewClient() != wrapped.get()) observerStable.set(0);
                    try { state.set(new JSONObject().put("hits", wrapped.get().hits.get()).put("threat", wrapped.get().threat.get())
                            .put("errors", wrapped.get().errors.get()).put("finished", wrapped.get().finished.get())
                            .put("exact_main_get", wrapped.get().mainGets.get()).put("exact_page_started", wrapped.get().started.get())
                            .put("exact_page_committed", wrapped.get().committed.get())
                            .put("observer_attached_stable", observerStable.get()).put("progress", web(activity).getProgress())
                            .put("actual_safe", web(activity).getSettings().getSafeBrowsingEnabled() ? 1 : 0)); }
                    catch (Exception error) { throw new AssertionError(error); }
                });
                if (observerStable.get() == 0 || state.get().optInt("hits") > 0 || state.get().optInt("finished") > 0) break;
                SystemClock.sleep(100);
            }
            emit(new JSONObject().put("event", "safe_browsing_known_threat").put("route", route).put("path", "public_known_threat")
                    .put("selected_safe", safe ? 1 : 0).put("initialized", initValue.get()).put("state", state.get())
                    .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("initial_launch_before_wrapper", 1)
                    .put("observer_setup", setup.get()).put("fresh_authorized_navigation_verified",
                            observerStable.get() == 1 && (state.get().optInt("exact_main_get") > 0 || state.get().optInt("hits") > 0) ? 1 : 0)
                    .put("observation_status", observerStable.get() == 1 && (state.get().optInt("exact_main_get") > 0
                            || state.get().optInt("hits") > 0) ? "observed" : "unavailable_observer_or_navigation_control")
                    .put("callback_policy", "delegated_to_production").put("safe_browsing_service_route_attributed", 0));
            snapshot(context, route + (safe ? "_on" : "_off"));
            boundary(route, "public_known_threat" + (safe ? "_on" : "_off"), "end", null);
        }
    }
    /** Every production client override is forwarded; only counters are added, no TLS bypass. */
    private static final class ObservingClient extends WebViewClient {
        final WebViewClient delegate;
        final AtomicInteger hits = new AtomicInteger(), threat = new AtomicInteger(), errors = new AtomicInteger(), finished = new AtomicInteger();
        final AtomicInteger mainGets = new AtomicInteger(), started = new AtomicInteger(), committed = new AtomicInteger();
        ObservingClient(final WebViewClient delegate) { this.delegate = delegate; }
        void reset() { hits.set(0); threat.set(0); errors.set(0); finished.set(0); mainGets.set(0); started.set(0); committed.set(0); }
        @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final WebResourceRequest request) {
            if (request.isForMainFrame() && "GET".equals(request.getMethod())
                    && PrivacyDiagnosticActivity.PUBLIC_MALWARE.equals(request.getUrl().toString())) mainGets.incrementAndGet();
            return delegate.shouldInterceptRequest(view, request);
        }
        @SuppressWarnings("deprecation") @Override public WebResourceResponse shouldInterceptRequest(final WebView view, final String url) { return delegate.shouldInterceptRequest(view, url); }
        @Override public boolean shouldOverrideUrlLoading(final WebView view, final WebResourceRequest request) { return delegate.shouldOverrideUrlLoading(view, request); }
        @SuppressWarnings("deprecation") @Override public boolean shouldOverrideUrlLoading(final WebView view, final String url) { return delegate.shouldOverrideUrlLoading(view, url); }
        @Override public void onPageStarted(final WebView view, final String url, final Bitmap icon) {
            if (PrivacyDiagnosticActivity.PUBLIC_MALWARE.equals(url)) started.incrementAndGet();
            delegate.onPageStarted(view, url, icon);
        }
        @Override public void onPageFinished(final WebView view, final String url) {
            if (PrivacyDiagnosticActivity.PUBLIC_MALWARE.equals(url)) finished.incrementAndGet();
            delegate.onPageFinished(view, url);
        }
        @Override public void onPageCommitVisible(final WebView view, final String url) {
            if (PrivacyDiagnosticActivity.PUBLIC_MALWARE.equals(url)) committed.incrementAndGet();
            delegate.onPageCommitVisible(view, url);
        }
        @Override public void doUpdateVisitedHistory(final WebView view, final String url, final boolean reload) { delegate.doUpdateVisitedHistory(view, url, reload); }
        @Override public void onReceivedError(final WebView view, final WebResourceRequest request, final WebResourceError error) { if (request.isForMainFrame()) errors.incrementAndGet(); delegate.onReceivedError(view, request, error); }
        @Override public void onReceivedHttpError(final WebView view, final WebResourceRequest request, final WebResourceResponse response) { delegate.onReceivedHttpError(view, request, response); }
        @Override public void onSafeBrowsingHit(final WebView view, final WebResourceRequest request, final int kind, final SafeBrowsingResponse response) {
            hits.incrementAndGet(); threat.set(kind); delegate.onSafeBrowsingHit(view, request, kind, response);
        }
        @Override public boolean onRenderProcessGone(final WebView view, final RenderProcessGoneDetail detail) { return delegate.onRenderProcessGone(view, detail); }
        @Override public void onReceivedSslError(final WebView view, final SslErrorHandler handler, final SslError error) { delegate.onReceivedSslError(view, handler, error); }
    }
    private static void inventory(final Context context) throws Exception {
        final var state = new JSONObject().put("event", "safe_browsing_prerequisites").put("play_protect", "not_changed_inventory_by_host")
                .put("live_threat_protection", "not_changed_inventory_by_host");
        try {
            final var info = context.getPackageManager().getPackageInfo("com.google.android.gms", 0);
            state.put("gms_visible", 1).put("gms_version", info.versionName).put("gms_enabled", info.applicationInfo != null && info.applicationInfo.enabled ? 1 : 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException absentOrHidden) { state.put("gms_visible", 0).put("package_visibility_may_hide_service", 1); }
        emit(state);
    }
    private static String hostname(final String label) { return "p041-" + label + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".example.com"; }
    private static boolean boundedResolve(final String host) throws Exception {
        final var task = new FutureTask<Boolean>(() -> { try { InetAddress.getAllByName(host); return true; } catch (UnknownHostException expected) { return false; } });
        final var thread = new Thread(task, "purl-dns-positive-control"); thread.setDaemon(true); thread.start();
        try { return task.get(7, TimeUnit.SECONDS); } finally { task.cancel(true); }
    }
    private static OkHttpClient.Builder boundedClient(final OkHttpClient base) {
        return base.newBuilder().dispatcher(new okhttp3.Dispatcher()).connectionPool(new okhttp3.ConnectionPool())
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS).callTimeout(4, TimeUnit.SECONDS);
    }
    private static String nativeWss(final ActivityScenario<WebActivity> scenario, final String address) throws Exception {
        evaluate(scenario, "window.p041dns={api:typeof WebSocket==='function'?1:0,error:0,opened:0,done:0};"
                + "var w=window.p041dnsws=new WebSocket('" + address + "');w.onopen=()=>{p041dns.opened=1;p041dns.done=1;};"
                + "w.onerror=()=>{p041dns.error=1;p041dns.done=1;};w.onclose=()=>{p041dns.closed=1;p041dns.done=1;};true");
        final long started = SystemClock.elapsedRealtime(); JSONObject state = new JSONObject();
        while (SystemClock.elapsedRealtime() - started < 5000) {
            state = new JSONObject((String)new JSONTokener(evaluate(scenario, "JSON.stringify(window.p041dns||{})")).nextValue());
            if (state.optInt("done") == 1) break;
            SystemClock.sleep(100);
        }
        SystemClock.sleep(500);
        return state.toString();
    }
    private static JSONObject delta(final HttpPrivacyFixture fixture, final Map<String, Integer> before) throws Exception {
        final var result = new JSONObject();
        for (final var entry : fixture.snapshot().entrySet()) result.put(entry.getKey(), entry.getValue() - before.getOrDefault(entry.getKey(), 0));
        return result;
    }
    private static String evaluate(final ActivityScenario<WebActivity> scenario, final String script) throws Exception {
        final var value = new AtomicReference<String>(); final var completed = new CountDownLatch(1);
        BoundedActivityAction.onActivity(scenario, activity -> web(activity).evaluateJavascript(script, result -> { value.set(result); completed.countDown(); }));
        assertTrue("Bounded JS evaluation did not complete", completed.await(3, TimeUnit.SECONDS)); return value.get();
    }
    private static void awaitPage(final ActivityScenario<WebActivity> scenario) {
        final long started = SystemClock.elapsedRealtime(); final var loaded = new AtomicInteger();
        while (SystemClock.elapsedRealtime() - started < 12000) {
            BoundedActivityAction.onActivity(scenario, activity -> loaded.set("p041-page".equals(web(activity).getTitle()) && web(activity).getProgress() == 100 ? 1 : 0));
            if (loaded.get() == 1) return; SystemClock.sleep(50);
        }
        fail("Controlled fixture document did not load");
    }
    private static WebView web(final WebActivity activity) { return activity.findViewById(R.id.activity_web_view); }
    private static final class Viewer implements AutoCloseable {
        final ActivityScenario<WebActivity> scenario;
        Viewer(final ActivityScenario<WebActivity> scenario) { this.scenario = scenario; }
        @Override public void close() { BoundedActivityAction.onActivity(scenario, android.app.Activity::finish); scenario.close(); }
    }
    private static void boundary(final String route, final String path, final String edge, final String host) throws Exception {
        final var value = new JSONObject().put("event", "boundary").put("route", route).put("path", path).put("edge", edge);
        if (host != null) value.put("host", host); emit(value);
    }
    private static void emit(final JSONObject value) throws Exception {
        value.put("wall_ms", System.currentTimeMillis()).put("monotonic_ms", SystemClock.elapsedRealtime()); Log.i(TAG, value.toString());
    }
    private static void closeClient(final OkHttpClient client) {
        if (client == null) return;
        client.dispatcher().cancelAll(); client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
    }
    /** Bounded ignored evidence for the exact fixture UI; no interaction with a warning. */
    private static void snapshot(final Context context, final String label) throws Exception {
        assertTrue(label.matches("[a-z_]{1,64}"));
        SystemClock.sleep(300);
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final var root = automation.getRootInActiveWindow();
        final var texts = new org.json.JSONArray();
        collectTexts(root, texts, 0, new int[]{0});
        final var result = new JSONObject().put("event", "safe_browsing_ui_snapshot").put("label", label)
                .put("visible_texts_bounded", texts).put("text_collection_limit", 10).put("node_collection_limit", 100);
        final var bitmap = automation.takeScreenshot();
        if (bitmap != null) {
            final var directory = new java.io.File(context.getExternalFilesDir(null), "p041-safe-browsing");
            if (!directory.isDirectory() && !directory.mkdirs()) throw new java.io.IOException("Could not create owned screenshot directory");
            final var file = new java.io.File(directory, label + ".png");
            try (final var output = new java.io.FileOutputStream(file)) {
                if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)) throw new java.io.IOException("Screenshot compression failed");
            } finally { bitmap.recycle(); }
            result.put("screenshot_file", file.getName()).put("screenshot_bytes", file.length());
        } else result.put("screenshot_unavailable", 1);
        emit(result);
    }
    private static void collectTexts(final android.view.accessibility.AccessibilityNodeInfo node,
                                     final org.json.JSONArray texts, final int depth, final int[] visited) {
        if (node == null || depth > 8 || texts.length() >= 10 || visited[0] >= 100) return;
        visited[0]++;
        final var text = node.getText();
        if (text != null && text.length() > 0 && node.isVisibleToUser()) texts.put(text.subSequence(0, Math.min(text.length(), 80)).toString());
        for (int i = 0; i < node.getChildCount() && texts.length() < 10 && visited[0] < 100; i++) collectTexts(node.getChild(i), texts, depth + 1, visited);
    }
}
