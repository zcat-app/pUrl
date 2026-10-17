package crypto.crab.app.purl.tor;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.security.NetworkSecurityPolicy;
import android.util.Log;
import android.webkit.WebView;
import android.view.View;
import android.widget.TextView;
import android.widget.CompoundButton;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import net.freehaven.tor.control.TorControlConnection;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.torproject.jni.TorService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.security.cert.CertPathValidatorException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSocket;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteConnector;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.utils.ViewerDestination;
import okhttp3.Request;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;

/** Opt-in real native service proof. No public site, trusted test CA, or fake SOCKS route. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class PublicOnionNativeTest {
    private static final String TITLE = "PURL owned onion fixture";
    private static final byte[] BODY = ("<!doctype html><html><head><meta charset=\"utf-8\">"
            + "<title>" + TITLE + "</title><link rel=\"icon\" href=\"data:,\"></head>"
            + "<body><p>purl owned onion exact bytes</p></body></html>\n").getBytes(StandardCharsets.UTF_8);
    private static final byte[] WIRE = ("HTTP/1.1 200 OK\r\nContent-Length: " + BODY.length
            + "\r\nConnection: close\r\nCache-Control: no-store\r\nContent-Type: text/html; charset=utf-8\r\n\r\n"
            + new String(BODY, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);

    @Test public void realEmbeddedTorOwnedOnionHttpAndUntrustedHttpsAreBounded() {
        final var run = new Probe();
        String failure = null;
        try { run.execute(); }
        catch (Exception | AssertionError rejected) { failure = run.phase; }
        finally {
            try { if (!run.cleanup()) failure = failure == null ? "cleanup" : failure + "; cleanup"; }
            catch (Exception | AssertionError rejected) { failure = failure == null ? "cleanup" : failure + "; cleanup"; }
        }
        // Never attach network/control causes: JUnit would serialize URLs or control replies.
        if (failure != null) throw new AssertionError("Native onion probe failed at " + failure);
        Log.i("PurlNativeOnion", "httpExact=true; nativeWarmExact=true; untrustedTlsRefused=true"
                + "; tlsAttempt=true; tlsHttp=0; preconnectRefused=true; deletedOwnedService=true"
                + "; viewerCancelNoNewRequests=true; viewerConfirmedRendered=true; viewerWarm=true"
                + "; viewerReceipt=1; viewerFixedCurrentTor=true; viewerDestroyedBeforeManualRelease=true"
                + "; viewerCloseActivated=true; observerUnboundBeforeClose=true; webViewDestroyObserved=true"
                + "; viewerMemberRemoved=true; productionAppBinding=true; sameNativeServicePid=true"
                + "; authenticatedControlAfterClose=true; resourcesStopped=true; coldNativeExact=" + run.coldNative
                + "; elapsedMs=" + (SystemClock.elapsedRealtime() - run.started));
    }

    @Test public void realEmbeddedTorCloseWithPausedUnsentRequestPreservesService() {
        final var run = new Probe();
        run.pausedCloseOnly = true;
        String failure = null;
        try { run.execute(); }
        catch (Exception | AssertionError rejected) { failure = run.phase; }
        finally {
            try { if (!run.cleanup()) failure = failure == null ? "cleanup" : failure + "; cleanup"; }
            catch (Exception | AssertionError rejected) { failure = failure == null ? "cleanup" : failure + "; cleanup"; }
        }
        if (failure != null) throw new AssertionError("Native paused Close probe failed at " + failure);
        Log.i("PurlNativeClose", "readyNativeTor=true; currentViewerTorLease=true; firstRequestPausedUnsent=true"
                + "; httpCallCreated=false; originRequests=0; pausedWorkCancelled=true; viewerCloseActivated=true"
                + "; observerUnboundBeforeClose=true; webViewDestroyObserved=true; viewerMemberRemoved=true"
                + "; productionAppBinding=true; sameNativeServicePid=true; authenticatedControlAfterClose=true"
                + "; resourcesStopped=true; elapsedMs=" + (SystemClock.elapsedRealtime() - run.started));
    }

    private static final class Probe {
        final long started = SystemClock.elapsedRealtime();
        final long deadline = started + 300_000;
        final long workDeadline = deadline - 15_000;
        final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext().getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        final AtomicReference<TorService> service = new AtomicReference<>();
        final CountDownLatch bound = new CountDownLatch(1);
        final AtomicBoolean controlBusy = new AtomicBoolean();
        final ThreadPoolExecutor controlWorker = pool(1, 1, "purl-onion-control");
        // Framework launch/close may wait for global idle. One retained slot bounds our wait,
        // without a replacement worker or late new navigation after a failed launch.
        final ThreadPoolExecutor lifecycleWorker = pool(1, 1, "purl-onion-lifecycle");
        final AtomicBoolean lifecycleBusy = new AtomicBoolean();
        volatile ActivityScenario<WebActivity> viewer;
        volatile boolean viewerMayExist;
        boolean lifecycleUncertain;
        NativeFormProxyCoordinator.RouteLease viewerLease;
        WebView renderedViewer;
        Object renderedOwner;
        final AtomicInteger viewerDestroyEvents = new AtomicInteger();
        final Consumer<WebView> viewerDestroyObserver = web -> {
            if (web == renderedViewer) viewerDestroyEvents.incrementAndGet();
        };
        boolean viewerDestroyObserverOwned, observerUnboundBeforeClose;
        String nativeVersion;
        int nativeServicePid;
        boolean pausedCloseOnly;
        Object pausedDebugger, pausedCheckpoint, pausedScope, pausedWork;
        boolean preferencesSaved, oldTor, oldJs, oldSafe, viewerConfirmed;
        int viewerBaseline = -1;
        final TorController.Listener listener = snapshot -> { };
        final AtomicReference<NativeFormProxyCoordinator.RouteLease> lease = new AtomicReference<>();
        final AtomicBoolean routeFailed = new AtomicBoolean();
        final ServiceConnection observer = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                if (binder instanceof TorService.LocalBinder) service.set(((TorService.LocalBinder) binder).getService());
                bound.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) { service.set(null); }
        };
        String phase = "opt-in";
        boolean observerBound, listenerAdded, configured, controlUncertain, coldNative, acquireAttempted;
        Path torrc;
        byte[] previousConfig;
        TorController controller;
        TorController.ReadyRoute route;
        TorService capturedService;
        TorControlConnection control;
        volatile String ownedId;
        String host;
        Origin origin;
        WebView owner;
        NativeFormProxyCoordinator coordinator;

        void execute() throws Exception {
            final var args = InstrumentationRegistry.getArguments();
            require("true".equals(args.getString("purlNativeOnionProbe")));
            final String sdk = args.getString("purlExpectedSdk");
            require(("26".equals(sdk) || "36".equals(sdk)) && Integer.toString(Build.VERSION.SDK_INT).equals(sdk));
            require(!TorActivity.isServiceRunning(app, TorService.class));
            phase = "native-start";
            torrc = TorService.getTorrc(app).toPath();
            previousConfig = Files.exists(torrc) ? Files.readAllBytes(torrc) : null;
            configured = true;
            Files.write(torrc, "DisableNetwork 0\n".getBytes(StandardCharsets.UTF_8));
            controller = TorController.get(app);
            onMain(() -> { controller.addListener(listener); listenerAdded = true; controller.start(); return null; }, workDeadline);
            observerBound = app.bindService(new Intent(app, TorService.class), observer, Context.BIND_AUTO_CREATE);
            require(observerBound && bound.await(limit(workDeadline, 5000), TimeUnit.MILLISECONDS));
            final long startupEnd = Math.min(workDeadline, started + 110_000);
            boolean retried = false;
            while (controller.snapshot().state != TorController.State.READY) {
                require(SystemClock.elapsedRealtime() < startupEnd);
                if (controller.snapshot().state == TorController.State.FAILED) {
                    require(!retried && controller.snapshot().failure == TorController.Failure.TIMEOUT);
                    retried = true;
                    onMain(() -> { controller.retry(); return null; }, startupEnd);
                }
                pause(startupEnd, 100);
            }
            route = controller.requireReadyRoute();
            require(route.isCurrent() && route.client().proxy() != null
                    && route.client().proxy().type() == Proxy.Type.SOCKS
                    && route.endpoint.equals(route.client().proxy().address()));
            capturedService = service.get();
            require(capturedService != null && capturedService.getSocksPort() >= 0);
            control = capturedService.getTorControlConnection();
            require(control != null);
            phase = "native-control";
            require("1".equals(command(() -> control.getInfo("status/circuit-established"), workDeadline)));
            final String version = command(() -> control.getInfo("version"), workDeadline);
            require(version != null && version.matches("[A-Za-z0-9. ()_-]{1,120}"));
            nativeVersion = version;
            nativeServicePid = command(this::runningServicePid, workDeadline);
            onMain(() -> { productionBinding(); return null; }, workDeadline);
            // Record only nonidentifying facts, never endpoint/control data.
            Log.i("PurlNativeOnion", "ready=true; sdk=" + Build.VERSION.SDK_INT + "; nativeVersion=" + version);
            origin = new Origin();
            phase = "add-owned-service";
            final var ports = new LinkedHashMap<Integer, String>();
            ports.put(80, "127.0.0.1:" + origin.http.getLocalPort());
            ports.put(443, "127.0.0.1:" + origin.tls.getLocalPort());
            command(() -> {
                final var reply = control.addOnion("NEW:ED25519-V3", ports, true, false);
                final String id = reply.get("onionAddress");
                // Save the exact deletable ID before any later assertion can fail.
                require(id != null && id.matches("[a-z2-7]{56}"));
                ownedId = id;
                require(!reply.containsKey("onionPrivKey"));
                return null;
            }, workDeadline);
            host = ownedId + ".onion";
            phase = "admission-and-scoped-policy";
            for (final String scheme : new String[]{"http", "https"}) {
                final var target = ViewerDestination.classifyUrl(scheme + "://" + host + "/adapter");
                require(target.kind() == ViewerDestination.Kind.ONION && host.equals(target.host())
                        && target.permits(true) && !target.permits(false));
            }
            final var policy = NetworkSecurityPolicy.getInstance();
            require(policy.isCleartextTrafficPermitted(host) && policy.isCleartextTrafficPermitted("sub." + host));
            final String ordinaryArgument = args.getString("purlOrdinaryCleartextBaseline");
            require("true".equals(ordinaryArgument) || "false".equals(ordinaryArgument));
            final boolean ordinaryBaseline = Boolean.parseBoolean(ordinaryArgument);
            require(policy.isCleartextTrafficPermitted() == ordinaryBaseline
                    && policy.isCleartextTrafficPermitted("unsupported.i2p") == ordinaryBaseline
                    && policy.isCleartextTrafficPermitted("example.com") == ordinaryBaseline
                    && policy.isCleartextTrafficPermitted("127.0.0.1") == ordinaryBaseline);
            origin.start(host, workDeadline);
            phase = "coordinator-grant";
            onMain(() -> {
                coordinator = NativeFormProxyCoordinator.getInstance(app);
                require(coordinator.availability() == NativeFormProxyCoordinator.Availability.IDLE);
                owner = new WebView(app);
                owner.getSettings().setJavaScriptEnabled(false);
                owner.getSettings().setBlockNetworkLoads(true);
                acquireAttempted = true;
                coordinator.acquire(owner, NativeRouteIdentity.tor(route.generation, route.endpoint),
                        new NativeFormProxyCoordinator.RouteCallback() {
                            @Override public void acquired(NativeFormProxyCoordinator.RouteLease value) { lease.set(value); }
                            @Override public void failed(NativeFormProxyCoordinator.Failure reason) { routeFailed.set(true); }
                            @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) { routeFailed.set(true); }
                        });
                return null;
            }, workDeadline);
            final long grantEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 10_000);
            while (lease.get() == null) { require(!routeFailed.get()); pause(grantEnd, 50); }
            current();
            if (pausedCloseOnly) { actualPausedViewer(); require(origin.healthy.get()); return; }
            phase = "cold-native-observation";
            try { nativeHttp("/cold"); coldNative = true; }
            catch (IOException unavailable) { current(); } // Bounded cold failure is not warmed success.
            Log.i("PurlNativeOnion", "coldNativeExact=" + coldNative);
            phase = "descriptor-setup";
            final long setupEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 90_000);
            boolean warm = false;
            for (int attempt = 0; attempt < 3 && !warm; attempt++) {
                current();
                try { http("/setup", false, setupEnd); warm = true; }
                catch (IOException unavailable) { current(); if (attempt < 2) pause(setupEnd, 500); }
            }
            require(warm);
            phase = "http-exact";
            http("/adapter", false, workDeadline);
            require(origin.adapter.get() == 1);
            phase = "native-warm-exact";
            nativeHttp("/native");
            require(origin.nativeHits.get() == 1);
            phase = "untrusted-https";
            boolean certificateRejected = false;
            try { http("/tls", true, workDeadline); }
            catch (SSLHandshakeException rejected) { certificateRejected = certificateCause(rejected); }
            require(certificateRejected && origin.tlsAttempts.get() > 0 && origin.tlsHttp.get() == 0);
            phase = "wrong-network-preconnect";
            refused(NativeRouteConnector.direct(), host);
            for (final NativeRouteBroker.Connector connector : new NativeRouteBroker.Connector[]{
                    NativeRouteConnector.direct(), NativeRouteConnector.tor(route.endpoint)}) {
                refused(connector, "unsupported.i2p");
                refused(connector, "invalid.onion");
                refused(connector, "3g2upl4pq6kufc4m.onion");
                // Flip a checksum symbol (not public-key bytes) so mutation cannot accidentally validate.
                final String invalid = ownedId.substring(0, 52) + (ownedId.charAt(52) == 'a' ? 'b' : 'a')
                        + ownedId.substring(53) + ".onion";
                require(ViewerDestination.classifyHost(invalid).kind() == ViewerDestination.Kind.INVALID);
                refused(connector, invalid);
            }
            current();
            require(origin.healthy.get());
            actualViewer();
            current();
            require(origin.healthy.get());
        }

        void actualViewer() throws Exception {
            phase = "viewer-preferences";
            oldTor = SharedPreferencesUtils.isAppUseTor(app);
            oldJs = SharedPreferencesUtils.isAppUseJavascript(app);
            oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(app);
            preferencesSaved = true;
            require(SharedPreferencesUtils.setAppUseTor(app, false));
            require(SharedPreferencesUtils.setAppUseJavascript(app, false));
            require(SharedPreferencesUtils.setAppUseSafeBrowsing(app, false));
            final String destination = "http://" + host + "/viewer";
            // Earlier transport requests were separately authorized. This is the baseline for
            // zero ADDITIONAL requests by the pending visit; the service is already warmed.
            final int before = origin.requests();
            viewerBaseline = before;
            require(origin.viewerRequests.get() == 0);
            phase = "viewer-cancel-confirmation";
            launchViewer(destination);
            confirmation(destination, before);
            viewerRead(activity -> {
                require(origin.requests() == before && origin.viewerRequests.get() == 0);
                require(dialog(activity).getButton(DialogInterface.BUTTON_NEGATIVE).performClick());
                return true;
            }, workDeadline);
            require(stopViewer(workDeadline));
            require(origin.requests() == before && origin.viewerRequests.get() == 0);
            current(); // Cancel must neither stop the existing service nor replace its transport.
            require(service.get() == capturedService && capturedService.getTorControlConnection() == control);
            phase = "viewer-open-confirmation";
            launchViewer(destination);
            confirmation(destination, before);
            viewerRead(activity -> {
                require(origin.requests() == before && origin.viewerRequests.get() == 0);
                origin.viewerAllowed.set(true);
                require(dialog(activity).getButton(DialogInterface.BUTTON_POSITIVE).performClick());
                return true;
            }, workDeadline);
            phase = "viewer-rendered-current-route";
            final long renderedEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 30_000);
            boolean rendered = false;
            while (SystemClock.elapsedRealtime() < renderedEnd) {
                current();
                if (viewerRead(activity -> {
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    if (web == null || !TITLE.equals(web.getTitle()) || !web.isShown()) return false;
                    require(destination.equals(web.getUrl()));
                    require(((TorActivity) activity).isTorEnabled && ((TorActivity) activity).torController == controller);
                    require(!web.getSettings().getJavaScriptEnabled() && !web.getSettings().getSafeBrowsingEnabled());
                    final Object renderer = field(activity, WebActivity.class, "renderer");
                    require(renderer != null && !((Boolean) field(renderer, renderer.getClass(), "retired")));
                    require(field(renderer, renderer.getClass(), "view") == web);
                    final var acquired = (NativeFormProxyCoordinator.RouteLease) field(renderer, renderer.getClass(), "lease");
                    final var transport = (TorController.ReadyRoute) field(renderer, renderer.getClass(), "transport");
                    require(acquired != null && acquired.isCurrent() && coordinator.isRouteReady(web, acquired));
                    require(acquired.identity().equals(NativeRouteIdentity.tor(route.generation, route.endpoint))
                            && acquired.endpoint().equals(lease.get().endpoint()));
                    require(transport != null && transport.isCurrent() && transport.client() == route.client()
                            && transport.generation == route.generation && transport.endpoint.equals(route.endpoint));
                    viewerLease = acquired; renderedViewer = web; renderedOwner = renderer;
                    return true;
                }, renderedEnd)) { rendered = true; break; }
                pause(renderedEnd, 50);
            }
            require(rendered && origin.viewerRequests.get() == 1 && origin.prematureViewerRequests.get() == 0);
            require(origin.requests() == before + 1 && !SharedPreferencesUtils.isAppUseTor(app));
            require(!SharedPreferencesUtils.isAppUseJavascript(app) && !SharedPreferencesUtils.isAppUseSafeBrowsing(app));
            viewerConfirmed = true;
            closeViewerThroughControl(before);
        }

        void closeViewerThroughControl(int before) throws Exception { closeViewerThroughControl(before, 1); }

        void closeViewerThroughControl(int before, int viewerReceipts) throws Exception {
            phase = "viewer-close-unbind-observer";
            onMain(() -> {
                productionBinding();
                require(observerBound && renderedViewer != null && renderedOwner != null);
                final var members = (Map<?, ?>) field(coordinator, NativeFormProxyCoordinator.class, "members");
                require(members.size() == 2 && members.containsKey(renderedViewer) && members.containsKey(owner));
                require(field(null, WebActivity.class, "afterRendererDestroyForTests") == null);
                setField(null, WebActivity.class, "afterRendererDestroyForTests", viewerDestroyObserver);
                viewerDestroyObserverOwned = true;
                // Retain no test binding across Close: only the production app-context owner may keep the service alive.
                app.unbindService(observer); observerBound = false; observerUnboundBeforeClose = true;
                return null;
            }, workDeadline);
            require(command(() -> nativeVersion.equals(control.getInfo("version"))
                    && runningServicePid() == nativeServicePid, workDeadline));
            phase = "viewer-close-control";
            viewerRead(activity -> {
                require(observerUnboundBeforeClose && !observerBound && viewerLease.isCurrent());
                if (pausedCloseOnly) require(pausedState(false));
                final TextView close = activity.findViewById(R.id.viewer_close);
                require(close != null && close.isShown() && close.isEnabled()
                        && close.getText().toString().equals(activity.getString(R.string.viewer_close)));
                require(close.performClick());
                return true;
            }, workDeadline);
            final long destroyEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 10_000);
            while (viewer.getState() != Lifecycle.State.DESTROYED) pause(destroyEnd, 50);
            require(viewerDestroyEvents.get() == 1);
            onMain(() -> {
                require((Boolean) field(renderedOwner, renderedOwner.getClass(), "retired"));
                require(!viewerLease.isCurrent() && !coordinator.isRouteReady(renderedViewer, viewerLease));
                final var members = (Map<?, ?>) field(coordinator, NativeFormProxyCoordinator.class, "members");
                require(members.size() == 1 && !members.containsKey(renderedViewer) && members.containsKey(owner));
                productionBinding();
                return null;
            }, workDeadline);
            // Only close ActivityScenario after its observed destruction; this cannot substitute finish() for the button.
            require(stopViewer(workDeadline));
            phase = "viewer-close-native-alive";
            require(observerUnboundBeforeClose && !observerBound);
            require(command(() -> nativeVersion.equals(control.getInfo("version"))
                    && runningServicePid() == nativeServicePid, workDeadline));
            current(); // Close retires the viewer member, preserving the manual compatible member and native service.
            require(origin.requests() == before + viewerReceipts && origin.viewerRequests.get() == viewerReceipts);
        }

        void actualPausedViewer() throws Exception {
            phase = "paused-viewer-preferences";
            oldTor = SharedPreferencesUtils.isAppUseTor(app);
            oldJs = SharedPreferencesUtils.isAppUseJavascript(app);
            oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(app);
            preferencesSaved = true;
            require(SharedPreferencesUtils.setAppUseTor(app, false));
            require(SharedPreferencesUtils.setAppUseJavascript(app, false));
            require(SharedPreferencesUtils.setAppUseSafeBrowsing(app, false));
            final String destination = "http://" + host + "/viewer";
            require(origin.requests() == 0 && origin.viewerRequests.get() == 0);
            phase = "paused-viewer-launch";
            launchViewer(destination);
            phase = "paused-viewer-confirmation";
            confirmation(destination, 0);
            phase = "paused-viewer-enable-before-confirmation";
            viewerRead(activity -> {
                final CompoundButton debug = activity.findViewById(R.id.enable_debug_switch);
                require(debug != null && !debug.isChecked());
                debug.setChecked(true); // Invoke the real production Switch listener, before any confirmed navigation.
                final Object debugger = field(activity, WebActivity.class, "debugger");
                synchronized (field(debugger, debugger.getClass(), "lock")) {
                    require(debug.isChecked() && (Boolean) field(debugger, debugger.getClass(), "pausing"));
                }
                require(origin.requests() == 0 && dialog(activity).isShowing());
                require(dialog(activity).getButton(DialogInterface.BUTTON_POSITIVE).performClick());
                return true;
            }, workDeadline);
            phase = "paused-viewer-current-lease-first-unsent";
            final long pausedEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 30_000);
            boolean captured = false;
            while (SystemClock.elapsedRealtime() < pausedEnd) {
                current(); require(origin.requests() == 0 && origin.viewerRequests.get() == 0);
                if (viewerRead(activity -> captureFirstUnsent(activity, destination), pausedEnd)) { captured = true; break; }
                pause(pausedEnd, 50);
            }
            require(captured && pausedState(false));
            closeViewerThroughControl(0, 0);
            phase = "paused-work-retirement";
            final long retiredEnd = Math.min(workDeadline, SystemClock.elapsedRealtime() + 5000);
            while (!pausedState(true)) pause(retiredEnd, 50);
            require(origin.requests() == 0 && origin.viewerRequests.get() == 0);
        }

        boolean captureFirstUnsent(WebActivity activity, String destination) {
            final WebView web = activity.findViewById(R.id.activity_web_view);
            final Object renderer = field(activity, WebActivity.class, "renderer");
            require(web != null && renderer != null && !((Boolean) field(renderer, renderer.getClass(), "retired")));
            final var acquired = (NativeFormProxyCoordinator.RouteLease) field(renderer, renderer.getClass(), "lease");
            final var transport = (TorController.ReadyRoute) field(renderer, renderer.getClass(), "transport");
            if (acquired == null || transport == null) return false;
            require(((TorActivity) activity).isTorEnabled && ((TorActivity) activity).torController == controller);
            require(!web.getSettings().getJavaScriptEnabled() && !web.getSettings().getSafeBrowsingEnabled());
            require(field(renderer, renderer.getClass(), "view") == web && acquired.isCurrent()
                    && coordinator.isRouteReady(web, acquired)
                    && acquired.identity().equals(NativeRouteIdentity.tor(route.generation, route.endpoint))
                    && acquired.endpoint().equals(lease.get().endpoint()));
            require(transport.isCurrent() && transport.client() == route.client()
                    && transport.generation == route.generation && transport.endpoint.equals(route.endpoint));
            final Object debug = field(activity, WebActivity.class, "debugger");
            synchronized (field(debug, debug.getClass(), "lock")) {
                final var pauses = (List<?>) field(debug, debug.getClass(), "paused");
                if (pauses.isEmpty()) return false;
                require(pauses.size() == 1 && (Boolean) field(debug, debug.getClass(), "pausing"));
                final Object checkpoint = pauses.get(0);
                require(!(Boolean) field(checkpoint, checkpoint.getClass(), "sent")
                        && ("GET " + destination).equals(field(checkpoint, checkpoint.getClass(), "label"))
                        && field(checkpoint, checkpoint.getClass(), "decision") == null);
                final var order = (Map<?, ?>) field(debug, debug.getClass(), "requestOrder");
                require(order.size() == 1);
                final Object work = order.keySet().iterator().next();
                require(field(checkpoint, checkpoint.getClass(), "request").equals(order.get(work)));
                final Object scope = field(renderer, renderer.getClass(), "scope");
                require(field(work, work.getClass(), "this$0") == scope);
                pausedDebugger = debug; pausedCheckpoint = checkpoint; pausedScope = scope; pausedWork = work;
                require(pausedState(false));
                viewerLease = acquired; renderedViewer = web; renderedOwner = renderer;
                return true;
            }
        }

        boolean pausedState(boolean retired) {
            require(pausedDebugger != null && pausedCheckpoint != null && pausedScope != null && pausedWork != null);
            // Same lock order as debugger.await's currentness check: debugger, then request scope.
            synchronized (field(pausedDebugger, pausedDebugger.getClass(), "lock")) {
                final var pauses = (List<?>) field(pausedDebugger, pausedDebugger.getClass(), "paused");
                final var order = (Map<?, ?>) field(pausedDebugger, pausedDebugger.getClass(), "requestOrder");
                require((Boolean) field(pausedDebugger, pausedDebugger.getClass(), "pausing")
                        && field(pausedCheckpoint, pausedCheckpoint.getClass(), "decision") == null);
                synchronized (field(pausedScope, pausedScope.getClass(), "lock")) {
                    final var active = (Set<?>) field(pausedScope, pausedScope.getClass(), "active");
                    require(field(pausedWork, pausedWork.getClass(), "call") == null
                            && field(pausedWork, pausedWork.getClass(), "response") == null);
                    final boolean currentWork = ((BooleanSupplier) field(pausedCheckpoint,
                            pausedCheckpoint.getClass(), "current")).getAsBoolean();
                    if (retired) return pauses.isEmpty() && order.isEmpty() && active.isEmpty() && !currentWork
                            && (Boolean) field(pausedScope, pausedScope.getClass(), "closed")
                            && (Boolean) field(pausedWork, pausedWork.getClass(), "terminal");
                    return pauses.size() == 1 && pauses.get(0) == pausedCheckpoint && order.size() == 1
                            && order.containsKey(pausedWork) && active.size() == 1 && active.contains(pausedWork)
                            && currentWork && !(Boolean) field(pausedScope, pausedScope.getClass(), "closed")
                            && !(Boolean) field(pausedWork, pausedWork.getClass(), "terminal");
                }
            }
        }

        void productionBinding() {
            require(Looper.myLooper() == Looper.getMainLooper() && TorController.get(app) == controller);
            final Object backend = field(controller, TorController.class, "backend");
            require(backend != null && backend.getClass().getName().equals(TorController.class.getName() + "$NativeBackend"));
            require(field(backend, backend.getClass(), "app") == app
                    && (Boolean) field(backend, backend.getClass(), "bound")
                    && !(Boolean) field(backend, backend.getClass(), "engineFailed")
                    && field(backend, backend.getClass(), "service") == capturedService
                    && field(backend, backend.getClass(), "ownedConnection") == control);
        }

        int runningServicePid() {
            final var manager = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            require(manager != null);
            final var running = manager.getRunningServices(Integer.MAX_VALUE);
            require(running != null);
            int matches = 0, pid = -1;
            for (final var candidate : running) {
                if (new ComponentName(app, TorService.class).equals(candidate.service)) {
                    require(candidate.pid > 0 && candidate.pid == Process.myPid() && candidate.uid == Process.myUid());
                    matches++; pid = candidate.pid;
                }
            }
            require(matches == 1);
            return pid;
        }

        void launchViewer(String destination) throws Exception {
            require(viewer == null && !viewerMayExist);
            viewerMayExist = true;
            lifecycle(() -> {
                viewer = ActivityScenario.launch(new Intent(app, WebActivity.class)
                        .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, destination));
                return null;
            }, workDeadline);
        }

        void confirmation(String destination, int before) throws Exception {
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 10_000);
            long shownAt = -1;
            while (true) {
                current();
                require(origin.requests() == before && origin.viewerRequests.get() == 0);
                final boolean shown = viewerRead(activity -> {
                    final var confirmation = dialog(activity);
                    if (confirmation == null || !confirmation.isShowing()) return false;
                    phase = "viewer-confirmation-title";
                    final TextView title = confirmation.findViewById(androidx.appcompat.R.id.alertTitle);
                    require(title != null && title.getText().toString().equals(
                            activity.getString(R.string.onion_route_confirmation_title)));
                    phase = "viewer-confirmation-message";
                    final TextView message = confirmation.findViewById(android.R.id.message);
                    require(message != null && message.getText().toString().equals(
                            activity.getString(R.string.onion_route_confirmation_message, destination)
                                    + "\n\n" + activity.getString(R.string.tor_network_privacy_limits)));
                    // Require the exact localized destination/route choice and its full privacy limitations.
                    phase = "viewer-confirmation-buttons";
                    require(confirmation.getButton(DialogInterface.BUTTON_POSITIVE) != null
                            && confirmation.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString()
                            .equals(activity.getString(R.string.onion_route_open)));
                    require(confirmation.getButton(DialogInterface.BUTTON_NEGATIVE) != null
                            && confirmation.getButton(DialogInterface.BUTTON_NEGATIVE).getText().toString()
                            .equals(activity.getString(android.R.string.cancel)));
                    phase = "viewer-confirmation-preconsent-web-settings";
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    require(web != null && !web.getSettings().getJavaScriptEnabled()
                            && web.getSettings().getBlockNetworkLoads());
                    phase = "viewer-confirmation-preconsent-route";
                    require(!((TorActivity) activity).isTorEnabled && !SharedPreferencesUtils.isAppUseTor(app));
                    return true;
                }, end);
                if (shown) {
                    if (shownAt < 0) shownAt = SystemClock.elapsedRealtime();
                    // A bounded quiet interval catches pre-consent startup work, without loading.
                    phase = "viewer-confirmation-quiet-origin";
                    if (SystemClock.elapsedRealtime() - shownAt >= 400) break;
                }
                pause(end, 50);
            }
            require(origin.requests() == before && origin.viewerRequests.get() == 0);
        }

        <T> T viewerRead(Function<WebActivity, T> action, long end) {
            // Public BoundedActivityAction has a five-second dispatch bound. Only enter when
            // that whole bound fits the existing common deadline; no initial whole-app idle wait.
            require(limit(end, 5000) == 5000 && viewer != null);
            final var result = new AtomicReference<T>();
            final var ran = new AtomicBoolean();
            BoundedActivityAction.onActivity(viewer, activity -> { result.set(action.apply(activity)); ran.set(true); });
            require(ran.get() && SystemClock.elapsedRealtime() < end);
            return result.get();
        }

        <T> T lifecycle(Callable<T> operation, long end) throws Exception {
            require(!lifecycleUncertain && lifecycleBusy.compareAndSet(false, true));
            try {
                final var future = lifecycleWorker.submit(() -> {
                    try { return operation.call(); } finally { lifecycleBusy.set(false); }
                });
                return future.get(limit(end, 10_000), TimeUnit.MILLISECONDS);
            } catch (Exception failure) {
                lifecycleUncertain = true; // Retain a late framework operation; never replace it.
                throw failure;
            }
        }

        boolean stopViewer(long end) {
            if (!viewerMayExist) return true;
            if (lifecycleUncertain || lifecycleBusy.get() || viewer == null) return false;
            try {
                if (viewer.getState() != Lifecycle.State.DESTROYED) {
                    try { viewerRead(activity -> { activity.finish(); return true; }, end); }
                    catch (AssertionError finishedDuringDispatch) {
                        if (viewer.getState() != Lifecycle.State.DESTROYED) throw finishedDuringDispatch;
                    }
                    while (viewer.getState() != Lifecycle.State.DESTROYED) pause(end, 50);
                }
                lifecycle(() -> { viewer.close(); return null; }, end);
                viewer = null; viewerMayExist = false;
                return true;
            } catch (Exception | AssertionError failure) { return false; }
        }

        void current() { require(route != null && route.isCurrent() && !routeFailed.get()
                && lease.get() != null && lease.get().isCurrent()); }

        void http(String path, boolean tls, long end) throws IOException {
            current();
            final String url = (tls ? "https://" : "http://") + host + path;
            require(ViewerDestination.classifyUrl(url).permits(true));
            // Preserve production trust, hostname verifier, proxy, DNS, and redirect behavior.
            final var client = route.client().newBuilder().callTimeout(limit(end, 25_000), TimeUnit.MILLISECONDS).build();
            try (final var response = client.newCall(new Request.Builder().url(url).build()).execute()) {
                require(response.code() == 200 && response.body() != null);
                final byte[] bytes = response.body().source().readByteArray(BODY.length);
                require(Arrays.equals(BODY, bytes) && response.body().source().exhausted());
            }
            current();
        }

        void nativeHttp(String path) throws IOException {
            current();
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 12_000);
            try (final var socket = new Socket(Proxy.NO_PROXY)) {
                socket.connect(lease.get().endpoint(), (int) limit(end, 2000));
                socket.getOutputStream().write(new byte[]{5, 1, 0});
                require(read(socket, end) == 5 && read(socket, end) == 0);
                final byte[] name = host.getBytes(StandardCharsets.US_ASCII);
                final var request = new ByteArrayOutputStream();
                request.write(new byte[]{5, 1, 0, 3, (byte) name.length});
                request.write(name); request.write(new byte[]{0, 80});
                socket.getOutputStream().write(request.toByteArray());
                if (read(socket, end) != 5 || read(socket, end) != 0) throw new IOException("Native route refused");
                require(read(socket, end) == 0);
                final int type = read(socket, end);
                final int count = type == 1 ? 4 : type == 4 ? 16 : type == 3 ? read(socket, end) : -1;
                require(count > 0);
                for (int i = 0; i < count + 2; i++) require(read(socket, end) >= 0);
                current();
                socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: " + host
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                final var bytes = new ByteArrayOutputStream();
                int value;
                while ((value = read(socket, end)) >= 0) { require(bytes.size() < 1024); bytes.write(value); }
                require(Arrays.equals(WIRE, bytes.toByteArray()));
            }
            current();
        }

        <T> T command(Callable<T> action, long end) throws Exception {
            require(!controlUncertain && service.get() == capturedService
                    && capturedService.getTorControlConnection() == control && controlBusy.compareAndSet(false, true));
            try {
                final var future = controlWorker.submit(() -> { try { return action.call(); } finally { controlBusy.set(false); } });
                final T result = future.get(limit(end, 5000), TimeUnit.MILLISECONDS);
                require(SystemClock.elapsedRealtime() < end);
                return result;
            } catch (Exception failure) {
                // Unknown ADD completion is terminal. Keep actual busy ownership, never replace the worker.
                controlUncertain = true;
                throw failure;
            }
        }

        <T> T onMain(Callable<T> action, long end) throws Exception {
            final var task = new FutureTask<T>(action);
            require(main.post(task));
            try { return task.get(limit(end, 5000), TimeUnit.MILLISECONDS); }
            finally { task.cancel(false); main.removeCallbacks(task); }
        }

        boolean cleanup() {
            boolean ok = stopViewer(Math.min(deadline, SystemClock.elapsedRealtime() + 7000));
            final boolean viewerStopped = ok;
            // Keep enough total budget for origins/control after renderer retirement.
            final long retirementEnd = Math.min(deadline, SystemClock.elapsedRealtime() + 7000);
            try {
                onMain(() -> {
                    if (viewerDestroyObserverOwned) {
                        require(field(null, WebActivity.class, "afterRendererDestroyForTests") == viewerDestroyObserver);
                        setField(null, WebActivity.class, "afterRendererDestroyForTests", null);
                        viewerDestroyObserverOwned = false;
                    }
                    if (viewerStopped && owner != null) {
                        owner.getSettings().setBlockNetworkLoads(true); owner.stopLoading(); owner.destroy();
                        if (acquireAttempted) coordinator.releaseAfterDestroy(owner);
                        owner = null;
                    }
                    return null;
                }, retirementEnd);
                if (viewerStopped && acquireAttempted) {
                    boolean idle = false, retried = false;
                    while (SystemClock.elapsedRealtime() < retirementEnd) {
                        final var state = onMain(() -> coordinator.availability(), retirementEnd);
                        if (state == NativeFormProxyCoordinator.Availability.IDLE) { idle = true; break; }
                        if (state == NativeFormProxyCoordinator.Availability.QUARANTINED) break;
                        if (state == NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED && !retried) {
                            retried = true;
                            onMain(() -> { coordinator.retryRetirement(); return null; }, retirementEnd);
                        }
                        pause(retirementEnd, 50);
                    }
                    ok &= idle;
                }
            } catch (Exception | AssertionError failed) { ok = false; }
            // Delete only this test's service through its exact creating connection.
            if (viewerStopped && ownedId != null && !controlUncertain && !controlBusy.get()) {
                try { command(() -> { control.delOnion(ownedId); return null; }, deadline); ownedId = null; }
                catch (Exception | AssertionError failed) { ok = false; }
            } else if (ownedId != null || controlUncertain || controlBusy.get()) ok = false;
            if (origin != null) {
                ok &= origin.close(deadline);
                if (pausedCloseOnly) ok &= origin.healthy.get() && origin.requests() == 0
                        && origin.viewerRequests.get() == 0 && origin.prematureViewerRequests.get() == 0
                        && origin.adapter.get() == 0 && origin.nativeHits.get() == 0
                        && origin.tlsAttempts.get() == 0 && origin.tlsHttp.get() == 0;
                if (pausedCloseOnly && pausedDebugger != null) ok &= pausedState(true);
                if (viewerConfirmed) ok &= origin.healthy.get() && origin.viewerRequests.get() == 1
                        && origin.prematureViewerRequests.get() == 0 && origin.requests() == viewerBaseline + 1
                        && origin.adapter.get() == 1 && origin.nativeHits.get() == 1 && origin.tlsHttp.get() == 0;
            }
            lifecycleWorker.shutdown();
            try { ok &= lifecycleWorker.awaitTermination(limit(deadline, 1000), TimeUnit.MILLISECONDS); }
            catch (Exception | AssertionError failed) { ok = false; }
            controlWorker.shutdown();
            try { ok &= controlWorker.awaitTermination(limit(deadline, 1000), TimeUnit.MILLISECONDS); }
            catch (Exception | AssertionError failed) { ok = false; }
            try {
                if (listenerAdded) onMain(() -> { controller.removeListener(listener); return null; }, deadline);
            } catch (Exception | AssertionError failed) { ok = false; }
            try { if (observerBound) { app.unbindService(observer); observerBound = false; } }
            catch (RuntimeException failed) { ok = false; }
            try {
                if (configured) {
                    if (previousConfig == null) Files.deleteIfExists(torrc); else Files.write(torrc, previousConfig);
                }
            } catch (IOException failed) { ok = false; }
            // A still-running framework launch may not have read the global choice yet.
            // Restoring Tor=true before its destruction could authorize a late unconfirmed GET.
            // Failed/unknown destruction therefore quarantines these test settings until the
            // host ends the isolated process; it must restore the fixture baseline afterward.
            if (preferencesSaved && viewerStopped) {
                ok &= SharedPreferencesUtils.setAppUseTor(app, oldTor);
                ok &= SharedPreferencesUtils.setAppUseJavascript(app, oldJs);
                ok &= SharedPreferencesUtils.setAppUseSafeBrowsing(app, oldSafe);
            }
            // Borrowed service/control stay alive until isolated process exit. A timed-out ADD
            // may still complete; parent runner must end the owned app/test processes/emulator.
            return ok && SystemClock.elapsedRealtime() < deadline;
        }
    }

    private static Object field(Object target, Class<?> declared, String name) {
        try { final Field field = declared.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Viewer observation unavailable"); }
    }

    private static void setField(Object target, Class<?> declared, String name, Object value) {
        try { final Field field = declared.getDeclaredField(name); field.setAccessible(true); field.set(target, value); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Viewer observation unavailable"); }
    }

    private static AlertDialog dialog(WebActivity activity) {
        return (AlertDialog) field(activity, WebActivity.class, "onionOverrideDialog");
    }

    private static void refused(NativeRouteBroker.Connector connector, String host) throws IOException {
        final var owned = new AtomicInteger();
        boolean rejected = false;
        try (final var unexpected = connector.connect(host, 80, new NativeRouteBroker.SocketOwner() {
            @Override public boolean own(Socket socket) { owned.incrementAndGet(); try { socket.close(); } catch (IOException ignored) { } return false; }
            @Override public boolean isCurrent() { return true; }
        })) { require(unexpected == null); }
        catch (IOException expected) { rejected = true; }
        require(rejected && owned.get() == 0);
    }

    private static boolean certificateCause(Throwable error) {
        for (int i = 0; error != null && i < 8; i++, error = error.getCause()) {
            if (error instanceof CertificateException || error instanceof CertPathValidatorException) return true;
        }
        return false;
    }

    private static final class Origin {
        final ServerSocket http, tls;
        final Object lock = new Object();
        final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
        final ThreadPoolExecutor workers = pool(2, 4, "purl-onion-origin");
        final AtomicBoolean healthy = new AtomicBoolean(true);
        final AtomicInteger adapter = new AtomicInteger(), nativeHits = new AtomicInteger();
        final AtomicInteger httpRequests = new AtomicInteger(), viewerRequests = new AtomicInteger();
        final AtomicInteger prematureViewerRequests = new AtomicInteger();
        final AtomicBoolean viewerAllowed = new AtomicBoolean();
        final AtomicInteger tlsAttempts = new AtomicInteger(), tlsHttp = new AtomicInteger();
        volatile boolean closed;
        Thread httpThread, tlsThread;
        String host;
        HandshakeCertificates serverTls;

        Origin() throws IOException {
            final var loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
            http = new ServerSocket(0, 4, loopback);
            try { tls = new ServerSocket(0, 4, loopback); }
            catch (IOException failed) { http.close(); workers.shutdown(); throw failed; }
        }

        void start(String name, long end) throws Exception {
            host = name;
            final var certificate = workers.submit(() -> new HandshakeCertificates.Builder().heldCertificate(
                    new HeldCertificate.Builder().commonName("Owned onion test").addSubjectAlternativeName(name).build()).build());
            serverTls = certificate.get(limit(end, 5000), TimeUnit.MILLISECONDS);
            httpThread = listen(http, false); tlsThread = listen(tls, true);
        }

        Thread listen(ServerSocket server, boolean encrypted) {
            final var thread = new Thread(() -> {
                while (!closed) {
                    Socket socket = null;
                    try {
                        socket = server.accept();
                        synchronized (lock) {
                            if (closed || sockets.size() >= 6) { socket.close(); continue; }
                            sockets.add(socket);
                        }
                        final Socket accepted = socket;
                        workers.execute(() -> serve(accepted, encrypted));
                    } catch (Exception failed) {
                        if (socket != null) { sockets.remove(socket); try { socket.close(); } catch (IOException ignored) { } }
                        if (!closed) healthy.set(false);
                    }
                }
            }, "purl-onion-origin-listener");
            thread.setDaemon(true); thread.start(); return thread;
        }

        void serve(Socket raw, boolean encrypted) {
            try (final var owned = raw) {
                final long end = SystemClock.elapsedRealtime() + 3000;
                if (encrypted) {
                    try (final var ssl = (SSLSocket) serverTls.sslSocketFactory().createSocket(raw, host, 443, true)) {
                        ssl.setUseClientMode(false); ssl.setSoTimeout((int) limit(end, 3000));
                        tlsAttempts.incrementAndGet();
                        ssl.startHandshake();
                        if (header(ssl, end) != null) tlsHttp.incrementAndGet();
                    }
                } else {
                    final String request = header(raw, end);
                    if (request != null) httpRequests.incrementAndGet();
                    require(request != null && request.contains("\r\nHost: " + host + "\r\n"));
                    if (request.startsWith("GET /adapter HTTP/1.1\r\n")) adapter.incrementAndGet();
                    else if (request.startsWith("GET /native HTTP/1.1\r\n")) nativeHits.incrementAndGet();
                    else if (request.startsWith("GET /viewer HTTP/1.1\r\n")) {
                        viewerRequests.incrementAndGet();
                        if (!viewerAllowed.get()) prematureViewerRequests.incrementAndGet();
                    }
                    else require(request.startsWith("GET /setup HTTP/1.1\r\n") || request.startsWith("GET /cold HTTP/1.1\r\n"));
                    raw.getOutputStream().write(WIRE);
                }
            } catch (IOException expected) {
                // TLS trust rejection and setup/cancelled connections are expected transport outcomes.
            } catch (Exception | AssertionError failed) { if (!closed) healthy.set(false); }
            finally { sockets.remove(raw); }
        }

        int requests() { return httpRequests.get() + tlsHttp.get(); }

        boolean close(long end) {
            synchronized (lock) {
                closed = true;
                try { http.close(); } catch (IOException ignored) { }
                try { tls.close(); } catch (IOException ignored) { }
                for (final Socket socket : sockets) try { socket.close(); } catch (IOException ignored) { }
            }
            // Queued sockets were closed above. Running IO has a socket-close and read deadline.
            workers.shutdown();
            try {
                if (httpThread != null) httpThread.join(limit(end, 1000));
                if (tlsThread != null) tlsThread.join(limit(end, 1000));
                return workers.awaitTermination(limit(end, 1000), TimeUnit.MILLISECONDS)
                        && (httpThread == null || !httpThread.isAlive()) && (tlsThread == null || !tlsThread.isAlive())
                        && sockets.isEmpty();
            } catch (Exception | AssertionError failed) { return false; }
        }
    }

    private static String header(Socket socket, long end) throws IOException {
        final var out = new ByteArrayOutputStream();
        int tail = 0;
        while (out.size() < 8192) {
            final int value = read(socket, end);
            if (value < 0) return null;
            out.write(value); tail = (tail << 8) | value;
            if (tail == 0x0d0a0d0a) return out.toString(StandardCharsets.US_ASCII.name());
        }
        throw new IOException("Fixture header bound");
    }

    private static int read(Socket socket, long end) throws IOException {
        socket.setSoTimeout((int) limit(end, 6000));
        return socket.getInputStream().read();
    }

    private static long limit(long end, long maximum) {
        final long remaining = end - SystemClock.elapsedRealtime();
        require(remaining > 0);
        return Math.min(remaining, maximum);
    }

    private static void pause(long end, long milliseconds) throws InterruptedException {
        Thread.sleep(limit(end, milliseconds));
    }

    private static ThreadPoolExecutor pool(int threads, int capacity, String name) {
        return new ThreadPoolExecutor(threads, threads, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(capacity), runnable -> {
                    final var thread = new Thread(runnable, name); thread.setDaemon(true); return thread;
                });
    }

    private static void require(boolean condition) { if (!condition) throw new AssertionError("Fixture requirement refused"); }
}
