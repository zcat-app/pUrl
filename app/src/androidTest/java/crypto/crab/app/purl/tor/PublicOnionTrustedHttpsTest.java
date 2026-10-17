package crypto.crab.app.purl.tor;

import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;
import android.view.View;
import android.widget.TextView;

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
import java.net.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.function.Function;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLSocket;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import okhttp3.Request;

import android.webkit.CookieManager;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.net.ProtocolException;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.net.ssl.SNIHostName;
import crypto.crab.app.purl.utils.RedirectCookieUtils;
import okhttp3.Call;
import okhttp3.CookieJar;

/** Opt-in trusted public HTTPS observations; passive counter seam, no trust override or site search. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class PublicOnionTrustedHttpsTest {
    private static final String HOST = "duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion";
    private static final String DESTINATION = "https://" + HOST + "/robots.txt";
    private static final int BODY_LIMIT = 65536, HEADER_LIMIT = 16384;
    private static final Pattern ROBOTS_MARKER = Pattern.compile("(?im)^(User-agent[ \t]*:)[ \t]*\\S");

    @Test public void trustedPublicOnionHttpsAdapterNativeAndViewerAreBounded() {
        final var run = new Probe();
        String failure = null;
        try { run.execute(); }
        catch (Exception | AssertionError rejected) { failure = run.phase;
            // BEGIN selected render diagnosis
            run.recordFailureObservation();
            // END selected render diagnosis
        }
        finally {
            try { if (!run.cleanup()) failure = failure == null ? "cleanup" : failure + "; cleanup"; }
            catch (Exception | AssertionError rejected) { failure = failure == null ? "cleanup" : failure + "; cleanup"; }
        }
        // Never serialize remote bodies, headers, certificates, URLs, or control replies.
        if (failure != null) throw new AssertionError("Trusted onion probe failed at " + failure);
        Log.i("PurlTrustedOnion", "adapterTrustedHttps=true; adapterBodyBound=65536; adapterUtf8=true"
                + "; adapterPlain200=true; nativeStockTlsHandshake=true; nativeHostnameVerified=true"
                + "; nativeHead200=true; nativeHeaderBound=16384; viewerRealPlaintextMatch=true"
                + "; viewerExactUrl=true; viewerCurrentFixedTor=true; viewerScriptImageSafeOff=true"
                + "; viewerDestroyedBeforeManualRelease=true; resourcesStopped=true"
                + "; viewerWireByteCap=false; viewerStricterRedirectPolicy=false; fixtureActionRetries=0"
                + "; controllerRetries=" + run.controllerRetries
                + "; adapterBodyBytes=" + run.bodyBytes
                + "; elapsedMs=" + (SystemClock.elapsedRealtime() - run.started));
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
        final ThreadPoolExecutor controlWorker = pool(1, 1, "purl-trusted-control");
        final ThreadPoolExecutor lifecycleWorker = pool(1, 1, "purl-trusted-lifecycle");
        final AtomicBoolean lifecycleBusy = new AtomicBoolean();
        final Object networkLock = new Object();
        final AtomicBoolean watchdogClosed = new AtomicBoolean();
        Thread watchdog;
        long networkEnd;
        Call ownedCall;
        Socket ownedRaw, ownedTls;
        volatile ActivityScenario<WebActivity> viewer;
        volatile boolean viewerMayExist;
        boolean lifecycleUncertain;
        NativeFormProxyCoordinator.RouteLease viewerLease;
        WebView findOwner;
        // BEGIN selected visual readiness
        WebView visualOwner;
        final AtomicBoolean visualReady = new AtomicBoolean();
        boolean viewerLayoutReady;
        // END selected visual readiness
        final AtomicBoolean findDone = new AtomicBoolean();
        final AtomicInteger findMatches = new AtomicInteger();
        boolean preferencesSaved, oldTor, oldJs, oldSafe, cookiesSaved, oldAcceptCookies;
        // BEGIN selected render diagnosis
        boolean viewerReadySeen, viewerProgressComplete, viewerFindRequested;
        // BEGIN selected admitted-counter observation
        final int[] admittedEvents = new int[8], viewerAdmittedEvents = new int[8];
        int admittedCount, viewerAdmittedCount;
        boolean admittedOverflow, viewerAdmittedOverflow, admittedObserverInstalled, admittedSnapshotTaken;
        final java.util.function.Consumer<Object> admittedObserver = this::observeAdmitted;
        // END selected admitted-counter observation
        // BEGIN selected returned-main observation
        int returnedMainCount, returnedMainCategory;
        final java.util.function.Consumer<Object> returnedMainObserver = this::observeReturnedMain;
        // END selected returned-main observation
        int viewerRequestBucket = -1, viewerResponseBucket = -1;
        // END selected render diagnosis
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
        String phase = "opt-in", findToken;
        int bodyBytes, controllerRetries;
        boolean observerBound, listenerAdded, configured, controlUncertain, acquireAttempted;
        Path torrc;
        byte[] previousConfig;
        TorController controller;
        TorController.ReadyRoute route;
        TorService capturedService;
        TorControlConnection control;
        WebView owner;
        NativeFormProxyCoordinator coordinator;

        void execute() throws Exception {
            final var args = InstrumentationRegistry.getArguments();
            require("true".equals(args.getString("purlTrustedOnionProbe")));
            require("crypto.crab.app.purl.oniontrusted".equals(app.getPackageName())
                    && "crypto.crab.app.purl.oniontrusted.test".equals(
                    InstrumentationRegistry.getInstrumentation().getContext().getPackageName()));
            final String sdk = args.getString("purlExpectedSdk");
            require("36".equals(sdk) && Integer.toString(Build.VERSION.SDK_INT).equals(sdk));
            require(!TorActivity.isServiceRunning(app, TorService.class));
            phase = "fresh-cookie-profile";
            onMain(() -> {
                final var cookies = CookieManager.getInstance();
                oldAcceptCookies = cookies.acceptCookie(); cookiesSaved = true;
                require(cookies.getCookie(DESTINATION) == null);
                cookies.setAcceptCookie(false);
                require(!cookies.acceptCookie()); return null;
            }, workDeadline);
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
                    retried = true; controllerRetries++;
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
            // Record only nonidentifying facts, never endpoint/control data.
            Log.i("PurlTrustedOnion", "ready=true; sdk=" + Build.VERSION.SDK_INT + "; nativeVersion=" + version);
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
            phase = "bounded-network-owner";
            startWatchdog();
            phase = "trusted-adapter-get";
            adapterGet();
            phase = "trusted-native-tls-head";
            nativeTlsHead();
            phase = "trusted-viewer";
            actualViewer();
            current();
        }

        void adapterGet() throws Exception {
            current();
            require(route.client().cookieJar() == CookieJar.NO_COOKIES);
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 25_000);
            beginNetwork(end);
            final var request = new Request.Builder().url(DESTINATION)
                    .header("Accept-Encoding", "identity").build();
            final var admitted = new AtomicBoolean();
            final var call = RedirectCookieUtils.createCall(route.client(), request, true,
                    () -> { }, () -> { },
                    hop -> {
                        if (!admitted.compareAndSet(false, true)
                                || !DESTINATION.equals(hop.url().toString()) || !"GET".equals(hop.method()))
                            throw new ProtocolException("Diagnostic destination refused");
                    }, () -> { current(); require(SystemClock.elapsedRealtime() < end); });
            call.timeout().timeout(limit(end, 25_000), TimeUnit.MILLISECONDS);
            synchronized (networkLock) { ownedCall = call; }
            try (final var response = call.execute()) {
                require(response.code() == 200 && response.body() != null && response.priorResponse() == null
                        && DESTINATION.equals(response.request().url().toString())
                        && response.header("Location") == null && response.headers("Set-Cookie").isEmpty());
                plainIdentity(response.header("Content-Type"), response.header("Content-Encoding"));
                require(response.body().contentLength() < 0 || response.body().contentLength() <= BODY_LIMIT);
                final var bytes = new ByteArrayOutputStream();
                final byte[] buffer = new byte[4096];
                final var input = response.body().byteStream();
                int count;
                while ((count = input.read(buffer, 0, Math.min(buffer.length, BODY_LIMIT + 1 - bytes.size()))) >= 0) {
                    current(); require(SystemClock.elapsedRealtime() < end);
                    if (count == 0) continue;
                    bytes.write(buffer, 0, count); require(bytes.size() <= BODY_LIMIT);
                }
                require(bytes.size() > 0);
                final String text = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
                final var marker = ROBOTS_MARKER.matcher(text);
                require(marker.find());
                findToken = marker.group(1); // Actual spelling; public find need not execute JavaScript.
                bodyBytes = bytes.size();
            } finally {
                call.cancel();
                synchronized (networkLock) { if (ownedCall == call) ownedCall = null; networkEnd = 0; }
            }
            current();
        }

        void nativeTlsHead() throws Exception {
            current();
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 20_000);
            beginNetwork(end);
            final var raw = new Socket(Proxy.NO_PROXY);
            synchronized (networkLock) { ownedRaw = raw; }
            try (final var owned = raw) {
                raw.connect(lease.get().endpoint(), (int) limit(end, 2000));
                raw.getOutputStream().write(new byte[]{5, 1, 0});
                require(read(raw, end) == 5 && read(raw, end) == 0);
                final byte[] name = HOST.getBytes(StandardCharsets.US_ASCII);
                final var connect = new ByteArrayOutputStream();
                connect.write(new byte[]{5, 1, 0, 3, (byte) name.length});
                connect.write(name); connect.write(new byte[]{1, (byte) 187}); // port443
                raw.getOutputStream().write(connect.toByteArray());
                require(read(raw, end) == 5 && read(raw, end) == 0 && read(raw, end) == 0);
                final int type = read(raw, end);
                final int size = type == 1 ? 4 : type == 4 ? 16 : type == 3 ? read(raw, end) : -1;
                require(size > 0);
                for (int i = 0; i < size + 2; i++) require(read(raw, end) >= 0);
                current();
                // Wrap a connected broker socket. HOST is peer metadata, never a dial/DNS fallback.
                // Exact production client's stock platform factory retains normal NSC trust.
                try (final var ssl = (SSLSocket) route.client().sslSocketFactory().createSocket(raw, HOST, 443, true)) {
                    synchronized (networkLock) { ownedTls = ssl; }
                    ssl.setUseClientMode(true);
                    final var parameters = ssl.getSSLParameters();
                    parameters.setEndpointIdentificationAlgorithm("HTTPS");
                    parameters.setServerNames(Collections.singletonList(new SNIHostName(HOST)));
                    ssl.setSSLParameters(parameters);
                    require("HTTPS".equals(ssl.getSSLParameters().getEndpointIdentificationAlgorithm()));
                    ssl.setSoTimeout((int) limit(end, 20_000));
                    ssl.startHandshake();
                    require(ssl.getSession().getPeerCertificates().length > 0);
                    current();
                    ssl.getOutputStream().write(("HEAD /robots.txt HTTP/1.1\r\nHost: " + HOST
                            + "\r\nConnection: close\r\nAccept-Encoding: identity\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
                    final String headers = header(ssl, end);
                    require(headers != null);
                    final String[] lines = headers.split("\r\n", -1);
                    require(lines[0].matches("HTTP/1\\.[01] 200(?: .*)?"));
                    final var values = new LinkedHashMap<String, String>();
                    for (int i = 1; i < lines.length && !lines[i].isEmpty(); i++) {
                        final int colon = lines[i].indexOf(':');
                        require(colon > 0 && !Character.isWhitespace(lines[i].charAt(0)));
                        final String key = lines[i].substring(0, colon).toLowerCase(Locale.ROOT);
                        // Reject ambiguous singleton fields; ordinary repeatable headers are unused.
                        final String value = lines[i].substring(colon + 1).trim();
                        if (key.equals("content-type") || key.equals("content-length") || key.equals("content-encoding")
                                || key.equals("location") || key.equals("set-cookie")) require(values.put(key, value) == null);
                    }
                    require(!values.containsKey("location") && !values.containsKey("set-cookie"));
                    plainIdentity(values.get("content-type"), values.get("content-encoding"));
                    final String length = values.get("content-length");
                    if (length != null) require(length.matches("[0-9]{1,10}") && Long.parseLong(length) <= BODY_LIMIT);
                }
            } finally {
                synchronized (networkLock) {
                    close(ownedRaw); close(ownedTls); ownedTls = null; ownedRaw = null; networkEnd = 0;
                }
            }
            current();
        }

        void actualViewer() throws Exception {
            oldTor = SharedPreferencesUtils.isAppUseTor(app);
            oldJs = SharedPreferencesUtils.isAppUseJavascript(app);
            oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(app);
            preferencesSaved = true;
            require(SharedPreferencesUtils.setAppUseTor(app, false));
            require(SharedPreferencesUtils.setAppUseJavascript(app, false));
            require(SharedPreferencesUtils.setAppUseSafeBrowsing(app, false));
            phase = "viewer-open-confirmation";
            launchViewer(DESTINATION);
            confirmation(DESTINATION);
            viewerRead(activity -> {
                // BEGIN selected admitted-counter observation
                require(field(activity, WebActivity.class, "admittedRequestObserverForTests") == null);
                setField(activity, WebActivity.class, "admittedRequestObserverForTests", admittedObserver);
                admittedObserverInstalled = true;
                // END selected admitted-counter observation
                // BEGIN selected returned-main observation
                require(field(activity, WebActivity.class, "returnedMainResponseObserverForTests") == null);
                setField(activity, WebActivity.class, "returnedMainResponseObserverForTests", returnedMainObserver);
                // END selected returned-main observation
                require(dialog(activity).getButton(DialogInterface.BUTTON_POSITIVE).performClick());
                return true;
            }, workDeadline);
            phase = "viewer-real-render";
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 30_000);
            boolean rendered = false;
            while (SystemClock.elapsedRealtime() < end) {
                // BEGIN selected render diagnosis
                phase = "viewer-manual-current";
                // END selected render diagnosis
                current();
                // BEGIN selected render diagnosis
                phase = "viewer-dispatch";
                // END selected render diagnosis
                if (viewerRead(activity -> {
                    // BEGIN selected render diagnosis
                    phase = "viewer-ready";
                    // END selected render diagnosis
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    if (web == null || !web.isShown() || !Boolean.TRUE.equals(field(activity, WebActivity.class, "pageLoaded")))
                        return false;
                    // BEGIN selected render diagnosis
                    phase = "viewer-exact-url";
                    viewerReadySeen = true;
                    // END selected render diagnosis
                    require(DESTINATION.equals(web.getUrl()));
                    // BEGIN selected render diagnosis
                    phase = "viewer-progress";
                    // END selected render diagnosis
                    if (web.getProgress() != 100) return false;
                    // BEGIN selected render diagnosis
                    phase = "viewer-controller";
                    viewerProgressComplete = true;
                    // END selected render diagnosis
                    require(((TorActivity) activity).isTorEnabled && ((TorActivity) activity).torController == controller);
                    // BEGIN selected render diagnosis
                    phase = "viewer-settings";
                    // END selected render diagnosis
                    require(!web.getSettings().getJavaScriptEnabled() && !web.getSettings().getSafeBrowsingEnabled()
                            && !web.getSettings().getLoadsImagesAutomatically());
                    // BEGIN selected render diagnosis
                    phase = "viewer-counters";
                    final Object requestObservation = field(activity, WebActivity.class, "requestCounter");
                    final Object responseObservation = field(activity, WebActivity.class, "responseCounter");
                    viewerRequestBucket = requestObservation instanceof Integer
                            ? Math.max(-2, Math.min(2, (Integer) requestObservation)) : -2;
                    viewerResponseBucket = responseObservation instanceof Integer
                            ? Math.max(-2, Math.min(2, (Integer) responseObservation)) : -2;
                    // END selected render diagnosis
                    // BEGIN selected admitted-counter observation
                    System.arraycopy(admittedEvents, 0, viewerAdmittedEvents, 0, admittedEvents.length);
                    viewerAdmittedCount = admittedCount;
                    viewerAdmittedOverflow = admittedOverflow;
                    admittedSnapshotTaken = true;
                    // END selected admitted-counter observation
                    require(admittedObserverInstalled && admittedSnapshotTaken
                            && viewerCountersMatch(requestObservation, responseObservation,
                            viewerAdmittedEvents, viewerAdmittedCount, viewerAdmittedOverflow));
                    // BEGIN selected render diagnosis
                    phase = "viewer-status";
                    // END selected render diagnosis
                    // Shared response UI can belong to the favicon; use returned main metadata.
                    require(returnedMainCount >= 0 && returnedMainCount <= 1);
                    if (returnedMainCount == 0) return false;
                    // Category4 has the exact request identity/200, but a wrong MIME.
                    require(returnedMainCategory == 1 || returnedMainCategory == 4);
                    // BEGIN selected render diagnosis
                    phase = "viewer-media";
                    // END selected render diagnosis
                    require(returnedMainCategory == 1);
                    // BEGIN selected render diagnosis
                    phase = "viewer-renderer-state";
                    // END selected render diagnosis
                    final Object renderer = field(activity, WebActivity.class, "renderer");
                    require(renderer != null && !((Boolean) field(renderer, renderer.getClass(), "retired")));
                    // BEGIN selected render diagnosis
                    phase = "viewer-renderer-view";
                    // END selected render diagnosis
                    require(field(renderer, renderer.getClass(), "view") == web);
                    // BEGIN selected render diagnosis
                    phase = "viewer-lease-fields";
                    // END selected render diagnosis
                    final var acquired = (NativeFormProxyCoordinator.RouteLease) field(renderer, renderer.getClass(), "lease");
                    final var transport = (TorController.ReadyRoute) field(renderer, renderer.getClass(), "transport");
                    // BEGIN selected render diagnosis
                    phase = "viewer-lease-current";
                    // END selected render diagnosis
                    require(acquired != null && acquired.isCurrent() && coordinator.isRouteReady(web, acquired));
                    // BEGIN selected render diagnosis
                    phase = "viewer-lease-identity";
                    // END selected render diagnosis
                    require(acquired.identity().equals(NativeRouteIdentity.tor(route.generation, route.endpoint))
                            && acquired.endpoint().equals(lease.get().endpoint()));
                    // BEGIN selected render diagnosis
                    phase = "viewer-transport-current";
                    // END selected render diagnosis
                    require(transport != null && transport.isCurrent() && transport.client() == route.client()
                            && transport.generation == route.generation && transport.endpoint.equals(route.endpoint));
                    viewerLease = acquired;
                    // BEGIN selected visual readiness
                    phase = "viewer-visual-install";
                    if (visualOwner == null) {
                        visualOwner = web;
                        web.postVisualStateCallback(49, new WebView.VisualStateCallback() {
                            @Override public void onComplete(long id) {
                                // Observation only: no Find, navigation, or replacement-owner action.
                                if (id == 49 && visualOwner == web && viewerLease == acquired
                                        && acquired.isCurrent() && SystemClock.elapsedRealtime() < end)
                                    visualReady.set(true);
                            }
                        });
                    }
                    phase = "viewer-visual-result";
                    if (visualOwner != web || !visualReady.get()) return false;
                    viewerLayoutReady = web.isAttachedToWindow() && web.getWidth() > 0 && web.getHeight() > 0;
                    if (!viewerLayoutReady) return false;
                    // END selected visual readiness
                    // BEGIN selected render diagnosis
                    phase = "viewer-find-install";
                    // END selected render diagnosis
                    if (findOwner == null) {
                        findOwner = web;
                        web.setFindListener((active, matches, done) -> {
                            // Late observation can never authorize navigation or touch a replacement renderer.
                            if (findOwner == web && viewerLease != null && viewerLease.isCurrent() && done) {
                                findMatches.set(matches); findDone.set(true);
                            }
                        });
                        web.findAllAsync(findToken);
                        // BEGIN selected render diagnosis
                        viewerFindRequested = true;
                        // END selected render diagnosis
                    }
                    // BEGIN selected render diagnosis
                    phase = "viewer-find-result";
                    // END selected render diagnosis
                    return findDone.get() && findMatches.get() > 0;
                }, end)) { rendered = true; break; }
                // BEGIN selected render diagnosis
                phase = "viewer-render-wait";
                // END selected render diagnosis
                pause(end, 50);
            }
            // BEGIN selected render diagnosis
            phase = "viewer-render-complete";
            // END selected render diagnosis
            require(rendered && !SharedPreferencesUtils.isAppUseTor(app));
            phase = "viewer-destroy";
            require(stopViewer(workDeadline));
            require(viewerLease != null && !viewerLease.isCurrent());
            current();
            // Normal viewer controls are unchanged. These are later-response observations,
            // not a hard viewer stream cap or a stronger redirect policy from preflight.
        }

        // BEGIN selected render diagnosis
        // BEGIN selected admitted-counter observation
        private static boolean viewerCountersMatch(Object requests, Object responses,
                                                   int[] events, int count, boolean overflow) {
            if (!(requests instanceof Integer) || !(responses instanceof Integer)
                    || events == null || events.length != 8 || overflow || count < 1 || count > 2
                    || ((Integer) requests) != count
                    || ((Integer) responses) < 1 || ((Integer) responses) > count) return false;
            int main = 0, favicon = 0;
            for (int i = 0; i < events.length; i++) {
                if (i >= count) { if (events[i] != 0) return false; }
                else if (events[i] == 1) main++;
                else if (events[i] == 4) favicon++;
                else return false;
            }
            return main == 1 && favicon <= 1;
        }

        // BEGIN selected returned-main observation
        void observeReturnedMain(Object observation) {
            // Main thread only; retain categories/counts, never the immutable metadata snapshot.
            int category = 5;
            try {
                category = returnedMainCategory(
                        field(observation, observation.getClass(), "method"),
                        field(observation, observation.getClass(), "url"),
                        field(observation, observation.getClass(), "mainFrame"),
                        field(observation, observation.getClass(), "status"),
                        field(observation, observation.getClass(), "mime"),
                        field(observation, observation.getClass(), "charset"));
            } catch (RuntimeException | AssertionError unavailable) { category = 5; }
            returnedMainCategory = category;
            returnedMainCount = Math.min(2, returnedMainCount + 1);
        }

        private static int returnedMainCategory(Object method, Object address, Object mainFrame,
                                                Object status, Object mime, Object charset) {
            if (!(method instanceof String) || !(address instanceof String)
                    || !(mainFrame instanceof Boolean) || !(status instanceof Integer)
                    || (mime != null && !(mime instanceof String))
                    || (charset != null && !(charset instanceof String))) return 5;
            if (!"GET".equals(method) || !DESTINATION.equals(address) || !((Boolean) mainFrame)) return 2;
            if (!Integer.valueOf(200).equals(status)) return 3;
            if (mime == null || !"text/plain".equalsIgnoreCase(((String) mime).split(";", 2)[0].trim())) return 4;
            return 1;
        }
        // END selected returned-main observation

        void observeAdmitted(Object observation) {
            // Main thread only. Retain bounded categories, never the immutable URL/method snapshot.
            int category = 9;
            try {
                final Object method = field(observation, observation.getClass(), "method");
                final Object address = field(observation, observation.getClass(), "url");
                final Object frame = field(observation, observation.getClass(), "mainFrame");
                if (method instanceof String && address instanceof String && frame instanceof Boolean) {
                    final boolean mainFrame = (Boolean) frame;
                    if (!"GET".equals(method)) category = mainFrame ? 7 : 8;
                    else if (DESTINATION.equals(address)) category = mainFrame ? 1 : 2;
                    else if (("https://" + HOST + "/favicon.ico").equals(address)) category = mainFrame ? 3 : 4;
                    else category = mainFrame ? 5 : 6;
                }
            } catch (RuntimeException | AssertionError unavailable) { category = 9; }
            if (admittedCount < admittedEvents.length) admittedEvents[admittedCount] = category;
            else admittedOverflow = true;
            admittedCount = Math.min(9, admittedCount + 1);
        }
        // END selected admitted-counter observation
        void recordFailureObservation() {
            // Only fixed checkpoint strings and bounded primitives; no Throwable data.
            try {
                Log.i("PurlTrustedOnion", "failureCheckpoint=" + phase
                        + "; viewerReadySeen=" + viewerReadySeen
                        + "; viewerProgressComplete=" + viewerProgressComplete
                        + "; viewerRequestBucket=" + viewerRequestBucket
                        + "; viewerResponseBucket=" + viewerResponseBucket
                        // BEGIN selected visual readiness
                        + "; viewerVisualRequested=" + (visualOwner != null)
                        + "; viewerVisualReady=" + visualReady.get()
                        + "; viewerLayoutReady=" + viewerLayoutReady
                        // END selected visual readiness
                        + "; viewerFindRequested=" + viewerFindRequested
                        + "; viewerFindDone=" + findDone.get()
                        + "; viewerFindMatchBucket=" + Math.max(-2, Math.min(2, findMatches.get()))
                        // BEGIN selected returned-main observation
                        + "; returnedMainCountBucket=" + returnedMainCount
                        + "; returnedMainCategory=" + returnedMainCategory
                        // END selected returned-main observation
                        // BEGIN selected admitted-counter observation
                        + "; admittedObserverInstalled=" + admittedObserverInstalled
                        + "; admittedSnapshotTaken=" + admittedSnapshotTaken
                        + "; admittedCountBucket=" + viewerAdmittedCount
                        + "; admittedOverflow=" + viewerAdmittedOverflow
                        + "; admittedEvent0=" + viewerAdmittedEvents[0]
                        + "; admittedEvent1=" + viewerAdmittedEvents[1]
                        + "; admittedEvent2=" + viewerAdmittedEvents[2]
                        + "; admittedEvent3=" + viewerAdmittedEvents[3]
                        + "; admittedEvent4=" + viewerAdmittedEvents[4]
                        + "; admittedEvent5=" + viewerAdmittedEvents[5]
                        + "; admittedEvent6=" + viewerAdmittedEvents[6]
                        + "; admittedEvent7=" + viewerAdmittedEvents[7]
                        // END selected admitted-counter observation
                        );
            } catch (RuntimeException loggingUnavailable) { /* Original failure remains. */ }
        }
        // END selected render diagnosis
        void confirmation(String destination) throws Exception {
            final long end = Math.min(workDeadline, SystemClock.elapsedRealtime() + 10_000);
            while (true) {
                current();
                final boolean shown = viewerRead(activity -> {
                    final var confirmation = dialog(activity);
                    if (confirmation == null || !confirmation.isShowing()) return false;
                    final TextView message = confirmation.findViewById(android.R.id.message);
                    require(message != null && message.getText().toString().equals(
                            activity.getString(R.string.onion_route_confirmation_message, destination)));
                    final TextView title = confirmation.findViewById(androidx.appcompat.R.id.alertTitle);
                    require(title != null && title.getText().toString().equals(
                            activity.getString(R.string.onion_route_confirmation_title)));
                    require(confirmation.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString()
                            .equals(activity.getString(R.string.onion_route_open)));
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    require(web != null && !web.getSettings().getJavaScriptEnabled() && web.getSettings().getBlockNetworkLoads());
                    require(!((TorActivity) activity).isTorEnabled && !SharedPreferencesUtils.isAppUseTor(app));
                    return true;
                }, end);
                if (shown) return;
                pause(end, 50);
            }
        }

        void beginNetwork(long end) {
            synchronized (networkLock) {
                require(networkEnd == 0 && ownedCall == null && ownedRaw == null && ownedTls == null);
                networkEnd = end;
            }
        }

        void startWatchdog() {
            require(watchdog == null);
            watchdog = new Thread(() -> {
                while (!watchdogClosed.get()) {
                    synchronized (networkLock) {
                        if (networkEnd != 0 && SystemClock.elapsedRealtime() >= networkEnd) closeNetwork();
                    }
                    try { Thread.sleep(50); } catch (InterruptedException retired) { return; }
                }
            }, "purl-trusted-socket-retirement");
            watchdog.setDaemon(true); watchdog.start();
        }

        void closeNetwork() {
            // Caller owns networkLock. Closing exact retained handles bounds TLS/write stalls;
            // a timeout cannot create another request, worker, socket or route member.
            if (ownedCall != null) ownedCall.cancel();
            close(ownedRaw); close(ownedTls);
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
                    try { viewerRead(activity -> {
                        // BEGIN selected admitted-counter observation
                        setField(activity, WebActivity.class, "admittedRequestObserverForTests", null);
                        // END selected admitted-counter observation
                        // BEGIN selected returned-main observation
                        setField(activity, WebActivity.class, "returnedMainResponseObserverForTests", null);
                        // END selected returned-main observation
                        final WebView web = activity.findViewById(R.id.activity_web_view);
                        if (findOwner != null && findOwner == web) {
                            findOwner.setFindListener(null); findOwner.clearMatches(); findOwner = null;
                        }
                        // BEGIN selected visual readiness
                        visualOwner = null; visualReady.set(false);
                        // END selected visual readiness
                        activity.finish(); return true;
                    }, end); }
                    catch (AssertionError finishedDuringDispatch) {
                        if (viewer.getState() != Lifecycle.State.DESTROYED) throw finishedDuringDispatch;
                    }
                    while (viewer.getState() != Lifecycle.State.DESTROYED) pause(end, 50);
                }
                lifecycle(() -> { viewer.close(); return null; }, end);
                viewer = null; viewerMayExist = false; findOwner = null;
                // BEGIN selected visual readiness
                visualOwner = null; visualReady.set(false);
                // END selected visual readiness
                return true;
            } catch (Exception | AssertionError failure) { return false; }
        }

        void current() { require(route != null && route.isCurrent() && !routeFailed.get()
                && lease.get() != null && lease.get().isCurrent()); }

        <T> T command(Callable<T> action, long end) throws Exception {
            require(!controlUncertain && service.get() == capturedService
                    && capturedService.getTorControlConnection() == control && controlBusy.compareAndSet(false, true));
            try {
                final var future = controlWorker.submit(() -> { try { return action.call(); } finally { controlBusy.set(false); } });
                final T result = future.get(limit(end, 5000), TimeUnit.MILLISECONDS);
                require(SystemClock.elapsedRealtime() < end);
                return result;
            } catch (Exception failure) {
                // Unknown borrowed control completion is terminal; retain occupancy, never replace the worker.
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
            synchronized (networkLock) { closeNetwork(); }
            watchdogClosed.set(true);
            boolean ok = true;
            try { if (watchdog != null) { watchdog.interrupt(); watchdog.join(limit(deadline, 1000)); ok &= !watchdog.isAlive(); } }
            catch (Exception | AssertionError failed) { ok = false; }
            final boolean viewerStopped = stopViewer(Math.min(deadline, SystemClock.elapsedRealtime() + 7000));
            ok &= viewerStopped;
            final long retirementEnd = Math.min(deadline, SystemClock.elapsedRealtime() + 7000);
            try {
                onMain(() -> {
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
            lifecycleWorker.shutdown(); controlWorker.shutdown();
            try { ok &= lifecycleWorker.awaitTermination(limit(deadline, 1000), TimeUnit.MILLISECONDS); }
            catch (Exception | AssertionError failed) { ok = false; }
            try { ok &= controlWorker.awaitTermination(limit(deadline, 1000), TimeUnit.MILLISECONDS); }
            catch (Exception | AssertionError failed) { ok = false; }
            try { if (listenerAdded) onMain(() -> { controller.removeListener(listener); return null; }, deadline); }
            catch (Exception | AssertionError failed) { ok = false; }
            try { if (observerBound) app.unbindService(observer); }
            catch (RuntimeException failed) { ok = false; }
            try {
                if (configured) {
                    if (previousConfig == null) Files.deleteIfExists(torrc); else Files.write(torrc, previousConfig);
                }
            } catch (IOException failed) { ok = false; }
            if (preferencesSaved && viewerStopped) {
                ok &= SharedPreferencesUtils.setAppUseTor(app, oldTor);
                ok &= SharedPreferencesUtils.setAppUseJavascript(app, oldJs);
                ok &= SharedPreferencesUtils.setAppUseSafeBrowsing(app, oldSafe);
            }
            if (cookiesSaved && viewerStopped) {
                try { onMain(() -> { CookieManager.getInstance().setAcceptCookie(oldAcceptCookies); return null; }, deadline); }
                catch (Exception | AssertionError failed) { ok = false; }
            }
            synchronized (networkLock) { ok &= ownedCall == null && ownedRaw == null && ownedTls == null; }
            return ok && !controlBusy.get() && !lifecycleBusy.get() && !controlUncertain
                    && !lifecycleUncertain && SystemClock.elapsedRealtime() < deadline;
        }
    }

    private static Object field(Object target, Class<?> declared, String name) {
        try { final Field field = declared.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Viewer observation unavailable"); }
    }

    // BEGIN selected admitted-counter observation
    private static void setField(Object target, Class<?> declared, String name, Object value) {
        try { final Field field = declared.getDeclaredField(name); field.setAccessible(true); field.set(target, value); }
        catch (ReflectiveOperationException failure) { throw new AssertionError("Viewer observation unavailable"); }
    }
    // END selected admitted-counter observation
    private static AlertDialog dialog(WebActivity activity) {
        return (AlertDialog) field(activity, WebActivity.class, "onionOverrideDialog");
    }

    private static void plainIdentity(String type, String encoding) {
        require(type != null && "text/plain".equalsIgnoreCase(type.split(";", 2)[0].trim()));
        require(encoding == null || "identity".equalsIgnoreCase(encoding.trim()));
    }

    private static void plainIdentityUnchecked(String type) { plainIdentity(type, null); }

    private static void close(Socket socket) {
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }

    private static String header(Socket socket, long end) throws IOException {
        final var out = new ByteArrayOutputStream();
        int tail = 0;
        while (out.size() < HEADER_LIMIT) {
            final int value = read(socket, end);
            if (value < 0) return null;
            require(value == 9 || value == 10 || value == 13 || value >= 32 && value <= 126);
            out.write(value); tail = (tail << 8) | value;
            if (tail == 0x0d0a0d0a) return out.toString(StandardCharsets.US_ASCII.name());
        }
        throw new IOException("Diagnostic header bound");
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
