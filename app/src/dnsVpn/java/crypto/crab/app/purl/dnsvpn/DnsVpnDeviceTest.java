package crypto.crab.app.purl.dnsvpn;

import static org.junit.Assert.*;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.io.ByteArrayOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Stage-one discriminator, not I2P composition or general DNS containment acceptance. */
@IsolatedTorProbe
public final class DnsVpnDeviceTest {
    private static final String CONTROL = "https://control.purl.invalid/";

    @Test public void resolverAndDirectHintsHaveTunAndOutsideControls() throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit disposable DNS-VPN trial", "true".equals(args.getString("purlDnsVpn")));
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertTrue(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish"));
        assertEquals(Integer.parseInt(args.getString("purlDnsVpnExpectedSdk")), android.os.Build.VERSION.SDK_INT);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Process.is64Bit());
        assertEquals(4096, android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE));
        final var provider = WebView.getCurrentWebViewPackage(); assertNotNull(provider);
        emit(new JSONObject().put("event", "identity").put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("abi", "x86_64").put("page_size", 4096).put("provider", provider.packageName)
                .put("version", provider.versionName).put("uid", android.os.Process.myUid()));
        final var cm = context.getSystemService(ConnectivityManager.class);
        assertFalse("Never replace a preexisting VPN", hasVpn(cm));
        networks(cm, "before");
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context), oldJs = SharedPreferencesUtils.isAppUseJavascript(context),
                oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final var directField = TorUtils.class.getDeclaredField("httpClientNoTor"); directField.setAccessible(true);
        final var oldDirect = TorUtils.getHttpClient(false);
        final var html = new AtomicReference<String>();
        final var calls = new AtomicInteger();
        final var controlled = oldDirect.newBuilder().dispatcher(new okhttp3.Dispatcher())
                .connectionPool(new okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS)).addInterceptor(chain -> {
            if (!CONTROL.equals(chain.request().url().toString()) || !"GET".equals(chain.request().method()))
                throw new java.io.IOException("DNS trial forbids HTTP destinations");
            calls.incrementAndGet();
            return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200).message("Owned hint document").header("Content-Type", "text/html; charset=utf-8")
                    .header("Cache-Control", "no-store").body(okhttp3.ResponseBody.create(html.get(),
                            okhttp3.MediaType.get("text/html; charset=utf-8"))).build();
        }).build();
        DnsVpnTrialService.Session session = null;
        boolean recordedRetirement = false;
        try {
            SharedPreferencesUtils.setAppUseTor(context, false);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
            directField.set(null, controlled);
            resolve("before"); tcpControl("before");
            documents("unguarded", html, calls, null);
            try (final var binding = new TrialBinding(context.getApplicationContext());
                 final ActivityScenario<DnsVpnTrialActivity> trial = ActivityScenario.launch(new Intent(context, DnsVpnTrialActivity.class))) {
                awaitTrial(trial, activity -> activity.connected(), "Original trial service bound");
                assertNotNull("Disposable cell must start without an existing VPN grant", android.net.VpnService.prepare(context));
                BoundedActivityAction.onActivity(trial, DnsVpnTrialActivity::prepareTrial);
                chooseConsent(false);
                awaitTrial(trial, activity -> activity.denied, "Actual VPN denial result");
                assertFalse(hasVpn(cm));
                emit(new JSONObject().put("event", "denied").put("interface_created", false));
                BoundedActivityAction.onActivity(trial, DnsVpnTrialActivity::prepareTrial);
                chooseConsent(true);
                awaitTrial(trial, activity -> activity.prepared, "Actual system VPN consent result");
                final var original = new AtomicReference<DnsVpnTrialService.Session>();
                BoundedActivityAction.onActivity(trial, activity -> {
                    try { activity.beginTrial(); original.set(activity.session); }
                    catch (Exception failure) { throw new AssertionError(failure); }
                });
                session = original.get(); assertNotNull(session);
                observeGuardBeforeControls(cm, session);
                // Actual IPv4/IPv6 UDP packets exercise kernel/TUN response paths separately
                // from the resolver's own choice of address family.
                wireControl(session, 4); wireControl(session, 6);
                tcpControl("guarded");
                final String resolverHost = resolve("guarded");
                awaitReceipt(session, resolverHost);
                documents("guarded", html, calls, session);
                assertHealthy(session);
                session.stop(); assertTrue("Original TUN closed and reader joined", session.awaitRetired(2000));
                receipts(session, "guard_retired"); recordedRetirement = true;
                final long removed = SystemClock.elapsedRealtime() + 5000;
                while (hasVpn(cm) && SystemClock.elapsedRealtime() < removed) SystemClock.sleep(50);
                assertFalse("Original VPN removed after reader/FD closure", hasVpn(cm));
                networks(cm, "after_stop");
            }
            resolve("after"); tcpControl("after");
            emit(new JSONObject().put("event", "component_complete").put("outside_observer_required", true)
                    .put("i2p_composition_verified", false).put("revoke_window_verified", false)
                    .put("owner_observation_version", 1));
        } finally {
            try {
                if (session != null) {
                    session.stop(); assertTrue("Final original reader/FD retirement", session.awaitRetired(2000));
                    if (!recordedRetirement) receipts(session, "guard_cleanup");
                }
            } finally {
                directField.set(null, oldDirect);
                controlled.dispatcher().executorService().shutdownNow(); controlled.connectionPool().evictAll();
                SharedPreferencesUtils.setAppUseTor(context, oldTor); SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
                SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            }
        }
    }

    private static void documents(String phase, AtomicReference<String> html, AtomicInteger calls,
                                  DnsVpnTrialService.Session session) throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        for (String kind : new String[]{"static_off", "static_on", "dynamic_on"}) {
            final String cell = phase + "_" + kind, title = "owned_" + cell;
            final boolean scripts = !kind.equals("static_off"), dynamic = kind.equals("dynamic_on");
            final String stem = "purl-i2p-vpn-" + cell.replace('_', '-') + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos());
            final var names = List.of(stem + ".example.com", stem + ".aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaam2dqd.onion", stem + ".p046.i2p");
            final var content = new StringBuilder("<!doctype html><html><head><link rel=icon href='data:,'><title>")
                    .append(title).append("</title>");
            if (dynamic) {
                content.append("<script>window.__p053=0;");
                for (String name : names) content.append("{let l=document.createElement('link');l.rel='dns-prefetch';l.href='//")
                        .append(name).append("';document.head.appendChild(l);window.__p053++;}");
                content.append("</script>");
            } else for (String name : names) content.append("<link rel='dns-prefetch' href='//").append(name).append("'>");
            html.set(content.append("</head><body>Owned DNS trial</body></html>").toString());
            SharedPreferencesUtils.setAppUseJavascript(context, scripts);
            if (session != null) assertHealthy(session);
            boundary(cell, "start", names);
            try (final ActivityScenario<WebActivity> viewer = ActivityScenario.launch(new Intent(context, WebActivity.class)
                    .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, CONTROL));
                 final var cleanup = BoundedActivityAction.finishBeforeClose(viewer)) {
                final var done = new AtomicReference<Boolean>();
                final long until = SystemClock.elapsedRealtime() + 15000;
                do {
                    BoundedActivityAction.onActivity(viewer, activity -> {
                        final WebView web = activity.findViewById(R.id.activity_web_view);
                        if (web == null || !title.equals(web.getTitle()) || web.getProgress() != 100) return;
                        assertEquals(scripts, web.getSettings().getJavaScriptEnabled());
                        final var lease = lease(activity); assertTrue(lease.isCurrent());
                        assertEquals(NativeRouteIdentity.Policy.DIRECT_HTTP, lease.identity().policy());
                        if (scripts) web.evaluateJavascript(dynamic ? "window.__p053===3" : "document.querySelectorAll('link[rel=dns-prefetch]').length===3",
                                value -> done.set("true".equals(value)));
                        else done.set(true);
                    });
                    if (Boolean.TRUE.equals(done.get())) break;
                    SystemClock.sleep(50);
                } while (SystemClock.elapsedRealtime() < until);
                assertTrue("Actual hint document/scripts/native lease: " + cell, Boolean.TRUE.equals(done.get()));
                if (session != null) assertHealthy(session);
                final int before = calls.get();
                if (session != null) for (String name : names) {
                    awaitReceipt(session, name);
                    // Existing instrumentation thread only: never Binder IPC on the TUN reader.
                    for (final var receipt : session.snapshot().receipts) if (receipt.host.equals(name))
                        observeOwner(session, receipt, "page_hint");
                }
                SystemClock.sleep(2500);
                assertEquals("No HTTP destination fetch by hints", before, calls.get());
                boundary(cell, "end", names);
            }
        }
    }
    static NativeFormProxyCoordinator.RouteLease lease(WebActivity activity) {
        try {
            final var renderer = WebActivity.class.getDeclaredField("renderer"); renderer.setAccessible(true);
            final var owner = renderer.get(activity); assertNotNull(owner);
            final var field = owner.getClass().getDeclaredField("lease"); field.setAccessible(true);
            return (NativeFormProxyCoordinator.RouteLease) field.get(owner);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    public static void chooseConsent(boolean allow) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 5000;
        do {
            final var root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if (root != null && "com.android.vpndialogs".contentEquals(root.getPackageName())) {
                final var nodes = root.findAccessibilityNodeInfosByViewId(allow ? "android:id/button1" : "android:id/button2");
                for (final var node : nodes) if (node.isEnabled() && node.isClickable()) {
                    assertTrue("Actual system VPN consent button", node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));
                    return;
                }
            }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail("Exact system VPN consent dialog/button unavailable");
    }
    public static void awaitTrial(ActivityScenario<DnsVpnTrialActivity> trial,
                                   java.util.function.Predicate<DnsVpnTrialActivity> predicate, String message) throws Exception {
        final var ready = new java.util.concurrent.atomic.AtomicBoolean();
        final long until = SystemClock.elapsedRealtime() + 5000;
        do {
            BoundedActivityAction.onActivity(trial, activity -> ready.set(predicate.test(activity)));
            if (ready.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        fail(message);
    }
    /** Publication/settling observation only. The actual kernel controls still establish delivery. */
    static void observeGuardBeforeControls(ConnectivityManager cm, DnsVpnTrialService.Session session) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 5000;
        while (!hasVpn(cm) && SystemClock.elapsedRealtime() < until) SystemClock.sleep(50);
        assertTrue("Actual VPN network", hasVpn(cm));
        assertHealthy(session);
        networks(cm, "guarded");
        emit(new JSONObject().put("event", "guard_started").put("original_fd", session.originalFd)
                .put("session_started_ms", session.startedMs)
                .put("allowed_package_configuration", InstrumentationRegistry.getInstrumentation().getTargetContext().getPackageName()));
        SystemClock.sleep(1000);
        assertHealthy(session);
    }

    static void wireControl(DnsVpnTrialService.Session session, int family) throws Exception {
        final String host = "purl-i2p-vpn-wire" + family + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".example.com";
        final var query = new ByteArrayOutputStream();
        query.write(new byte[]{0x53, 0x53, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0});
        for (String label : host.split("\\.")) { query.write(label.length()); query.write(label.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); }
        query.write(new byte[]{0, 0, (byte) (family == 4 ? 1 : 28), 0, 1});
        try (final var socket = new DatagramSocket()) {
            socket.setSoTimeout(3000);
            socket.connect(new InetSocketAddress(InetAddress.getByName(family == 4 ? DnsRefusalPacket.DNS4 : DnsRefusalPacket.DNS6), 53));
            final byte[] bytes = query.toByteArray();
            socket.send(new DatagramPacket(bytes, bytes.length));
            final var reply = new DatagramPacket(new byte[1500], 1500); socket.receive(reply);
            assertEquals(53, reply.getPort()); assertEquals(bytes.length, reply.getLength());
            assertEquals(0x53, reply.getData()[0] & 255); assertEquals(0x53, reply.getData()[1] & 255);
            assertEquals(5, reply.getData()[3] & 15); assertTrue((reply.getData()[2] & 128) != 0);
            final var receipt = awaitReceipt(session, host);
            assertEquals(socket.getLocalPort(), receipt.sourcePort);
            assertArrayEquals(socket.getLocalAddress().getAddress(), receipt.sourceAddress());
            assertArrayEquals(socket.getInetAddress().getAddress(), receipt.destinationAddress());
            assertFalse(socket.isClosed()); assertTrue(socket.isConnected());
            assertEquals("Original connected UDP socket is the positive UID control",
                    android.os.Process.myUid(), observeOwner(session, receipt, "connected_udp_control"));
            assertFalse("Control socket stays owned across lookup", socket.isClosed());
        }
    }

    private static int observeOwner(DnsVpnTrialService.Session session, DnsVpnTrialService.Receipt receipt,
                                    String kind) throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var cm = context.getSystemService(ConnectivityManager.class);
        assertHealthy(session); assertTrue("Original active VPN during owner observation", hasVpn(cm));
        final var local = new InetSocketAddress(InetAddress.getByAddress(receipt.sourceAddress()), receipt.sourcePort);
        final var remote = new InetSocketAddress(InetAddress.getByAddress(receipt.destinationAddress()), receipt.destinationPort);
        int uid = android.os.Process.INVALID_UID;
        String reason = "connection_not_observable";
        try {
            uid = cm.getConnectionOwnerUid(android.system.OsConstants.IPPROTO_UDP, local, remote);
            if (uid >= 0) reason = "current_tuple_uid";
        } catch (SecurityException | IllegalArgumentException unavailable) {
            reason = unavailable.getClass().getSimpleName();
        }
        // A healthy snapshot fences this observation, without claiming an atomic revoke barrier.
        assertHealthy(session); assertTrue("VPN remains active after lookup", hasVpn(cm));
        emit(new JSONObject().put("event", "owner_observation").put("kind", kind)
                .put("receipt_ordinal", receipt.ordinal).put("host", receipt.host)
                .put("qtype", receipt.type).put("family", receipt.family)
                .put("local_address", local.getAddress().getHostAddress()).put("local_port", local.getPort())
                .put("remote_address", remote.getAddress().getHostAddress()).put("remote_port", remote.getPort())
                .put("received_elapsed_ms", receipt.elapsedMs).put("original_fd", session.originalFd)
                .put("session_started_ms", session.startedMs).put("status", uid >= 0 ? "available" : "unavailable")
                .put("uid", uid >= 0 ? uid : JSONObject.NULL).put("reason", reason)
                .put("query_incarnation_verified", false).put("query_retirement_verified", false));
        return uid;
    }
    static String resolve(String phase) throws Exception {
        final String host = "purl-i2p-vpn-resolver-" + phase + "-" + Long.toHexString(SystemClock.elapsedRealtimeNanos()) + ".example.com";
        boundary("resolver_" + phase, "start", List.of(host));
        final var task = new FutureTask<Boolean>(() -> {
            try { InetAddress.getAllByName(host); return true; } catch (UnknownHostException absent) { return false; }
        });
        final var thread = new Thread(task, "p053-resolver-control"); thread.setDaemon(true); thread.start();
        try { task.get(7, TimeUnit.SECONDS); }
        finally { task.cancel(true); thread.join(1000); assertFalse("Original resolver thread retired", thread.isAlive()); }
        boundary("resolver_" + phase, "end", List.of(host));
        return host;
    }
    static void tcpControl(String phase) throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        final String nonce = args.getString("purlDnsVpnNonce"); assertTrue(nonce.matches("[0-9a-f]{32}"));
        final byte[] expected = ("p053-" + nonce + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        try (final var socket = new Socket()) {
            socket.connect(new InetSocketAddress("10.0.2.2", Integer.parseInt(args.getString("purlDnsVpnPeerPort"))), 3000);
            socket.setSoTimeout(3000); socket.getOutputStream().write(expected);
            final byte[] echoed = new byte[expected.length];
            new java.io.DataInputStream(socket.getInputStream()).readFully(echoed);
            assertArrayEquals(expected, echoed);
        }
        emit(new JSONObject().put("event", "numeric_tcp").put("phase", phase).put("actual_echo", true));
    }
    public static boolean hasVpn(ConnectivityManager cm) {
        for (final var network : cm.getAllNetworks()) {
            final var caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
        }
        return false;
    }
    public static void networks(ConnectivityManager cm, String phase) throws Exception {
        final var networks = new JSONArray();
        for (final var network : cm.getAllNetworks()) {
            final var caps = cm.getNetworkCapabilities(network); final var links = cm.getLinkProperties(network);
            if (caps == null || links == null) continue;
            final boolean vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            final var dns = new JSONArray(); for (final var server : links.getDnsServers()) dns.put(server.getHostAddress());
            final var routes = new JSONArray();
            for (final var route : links.getRoutes()) {
                routes.put(route.getDestination().toString());
                if (vpn) assertNotEquals("DNS-only trial has no default route", 0, route.getDestination().getPrefixLength());
            }
            networks.put(new JSONObject().put("network", network.toString()).put("vpn", vpn).put("dns", dns)
                    .put("routes", routes).put("capabilities", caps.toString()));
        }
        emit(new JSONObject().put("event", "networks").put("phase", phase).put("active_network", String.valueOf(cm.getActiveNetwork())).put("networks", networks));
    }
    static DnsVpnTrialService.Receipt awaitReceipt(DnsVpnTrialService.Session session, String host) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 3000;
        do {
            assertHealthy(session);
            for (final var receipt : session.snapshot().receipts) if (receipt.host.equals(host)) return receipt;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < until);
        throw new AssertionError("Positive original TUN DNS receipt missing: " + host);
    }
    public static void assertHealthy(DnsVpnTrialService.Session session) {
        final var snapshot = session.snapshot();
        assertNull("Original TUN worker failure", snapshot.failure);
        assertFalse("No unexpected revoke", snapshot.revoked); assertFalse("No deadline termination", snapshot.deadline);
        assertFalse("Original reader still active", snapshot.closed);
    }
    public static void receipts(DnsVpnTrialService.Session session, String terminalEvent) throws Exception {
        final var snapshot = session.snapshot(); assertTrue(snapshot.closed);
        for (final var receipt : snapshot.receipts) emit(new JSONObject().put("event", "tun_question")
                .put("host", receipt.host).put("qtype", receipt.type).put("family", receipt.family)
                .put("receipt_ordinal", receipt.ordinal)
                .put("local_address", InetAddress.getByAddress(receipt.sourceAddress()).getHostAddress())
                .put("local_port", receipt.sourcePort)
                .put("remote_address", InetAddress.getByAddress(receipt.destinationAddress()).getHostAddress())
                .put("remote_port", receipt.destinationPort)
                .put("received_wall_ms", receipt.wallMs).put("received_elapsed_ms", receipt.elapsedMs));
        emit(new JSONObject().put("event", terminalEvent).put("packets", snapshot.packets).put("refused", snapshot.refused)
                .put("ignored", snapshot.ignored).put("closed", true).put("reader_joined", true)
                .put("failure", snapshot.failure == null ? JSONObject.NULL : snapshot.failure)
                .put("revoked", snapshot.revoked).put("deadline", snapshot.deadline));
        if (terminalEvent.equals("guard_retired")) {
            assertNull(snapshot.failure); assertFalse(snapshot.revoked); assertFalse(snapshot.deadline);
        }
    }
    private static void boundary(String cell, String state, List<String> hosts) throws Exception {
        emit(new JSONObject().put("event", "boundary").put("cell", cell).put("state", state).put("hosts", new JSONArray(hosts)));
    }
    public static void emit(JSONObject event) throws org.json.JSONException {
        event.put("wall_ms", System.currentTimeMillis()).put("elapsed_ms", SystemClock.elapsedRealtime());
        final var bundle = new android.os.Bundle(); bundle.putString("dns_vpn", event.toString());
        InstrumentationRegistry.getInstrumentation().sendStatus(2, bundle);
        android.util.Log.i("PurlDnsVpn053", event.toString());
    }

    public static final class TrialBinding implements AutoCloseable {
        private final android.content.Context context;
        private final java.util.concurrent.CountDownLatch connected = new java.util.concurrent.CountDownLatch(1);
        private final android.content.ServiceConnection connection = new android.content.ServiceConnection() {
            @Override public void onServiceConnected(android.content.ComponentName name, android.os.IBinder binder) {
                assertTrue(binder instanceof DnsVpnTrialService.LocalBinder); connected.countDown();
            }
            @Override public void onServiceDisconnected(android.content.ComponentName name) { }
        };
        public TrialBinding(android.content.Context context) throws Exception {
            this.context = context;
            assertTrue("Original application-context binding admitted", context.bindService(
                    new Intent(context, DnsVpnTrialService.class), connection, android.content.Context.BIND_AUTO_CREATE));
            final boolean ready;
            try { ready = connected.await(3000, TimeUnit.MILLISECONDS); }
            catch (InterruptedException cancelled) { context.unbindService(connection); throw cancelled; }
            if (!ready) {
                context.unbindService(connection);
                fail("Original application-context binding did not connect");
            }
        }
        @Override public void close() { context.unbindService(connection); }
    }
}
