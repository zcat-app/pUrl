package crypto.crab.app.purl;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.WebView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.NativeRouteIdentity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Opt-in local synthetic plaintext/Find investigation; no public/TLS/Tor-render claim. */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public class LocalPlaintextFindDiagnosticTest {
    private static final String DESTINATION = "https://response.purl.invalid/status/200";
    private static final String FAVICON = "https://response.purl.invalid/favicon.ico";
    private static final String BODY = "Chyba: žluťoučký", NEEDLE = "Chyba:";

    @Test public void knownPlaintextFindBeforeAndAfterVisualStateIsBounded() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var arguments = InstrumentationRegistry.getArguments();
        require("true".equals(arguments.getString("purlLocalPlainFindProbe"))
                && "36".equals(arguments.getString("purlExpectedSdk")) && Build.VERSION.SDK_INT == 36);
        require("crypto.crab.app.purl.oniontrusted".equals(context.getPackageName())
                && "crypto.crab.app.purl.oniontrusted.test".equals(
                InstrumentationRegistry.getInstrumentation().getContext().getPackageName()));
        final var provider = WebView.getCurrentWebViewPackage();
        require(provider != null && "com.google.android.webview".equals(provider.packageName)
                && "154.0.8037.106".equals(provider.versionName));
        require(!TorActivity.isServiceRunning(context, org.torproject.jni.TorService.class));
        final boolean oldTor = SharedPreferencesUtils.isAppUseTor(context);
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        final boolean oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        final var oldClient = (OkHttpClient) clientField.get(null);
        final var mainOffers = new AtomicInteger();
        final var faviconOffers = new AtomicInteger();
        final var refused = new AtomicInteger();
        final var accepting = new AtomicBoolean(true);
        final var fixture = new OkHttpClient.Builder().addInterceptor(chain -> {
            final var request = chain.request();
            if (!accepting.get() || !"GET".equals(request.method())) {
                refused.incrementAndGet(); throw new IOException("Local diagnostic request refused");
            }
            final byte[] bytes;
            final String type;
            final int status;
            if (DESTINATION.equals(request.url().toString())) {
                mainOffers.incrementAndGet(); bytes = BODY.getBytes(StandardCharsets.UTF_8);
                type = "text/plain; charset=UTF-8"; status = 200;
            } else if (FAVICON.equals(request.url().toString())) {
                faviconOffers.incrementAndGet(); bytes = new byte[0]; type = "image/x-icon"; status = 404;
            } else {
                refused.incrementAndGet(); throw new IOException("Local diagnostic identity refused");
            }
            // Injected finite bytes through the production adapter; no chain.proceed/network.
            return new Response.Builder().request(request).protocol(Protocol.HTTP_2).code(status)
                    .message("").header("Content-Type", type).header("Cache-Control", "no-store")
                    .body(ResponseBody.create(null, bytes)).build();
        }).build();
        final var lifecycle = Executors.newSingleThreadExecutor();
        final var scenarioOwner = new AtomicReference<ActivityScenario<WebActivity>>();
        final var cancelled = new AtomicBoolean();
        final var viewOwner = new AtomicReference<WebView>();
        final var leaseOwner = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
        final var firstDone = new AtomicBoolean();
        final var secondDone = new AtomicBoolean();
        final var firstMatches = new AtomicInteger(-1);
        final var secondMatches = new AtomicInteger(-1);
        final var visualDone = new AtomicBoolean();
        final var visualInvalid = new AtomicBoolean();
        final int[] geometry = new int[10];
        boolean firstRequested = false, secondRequested = false, lifecycleUncertain = false;
        boolean destroyed = false, cleanupOkay = false;
        final long started = SystemClock.elapsedRealtime(), end = started + 30_000;
        try {
            require(SharedPreferencesUtils.setAppUseTor(context, false)
                    && SharedPreferencesUtils.setAppUseJavascript(context, false)
                    && SharedPreferencesUtils.setAppUseSafeBrowsing(context, false));
            clientField.set(null, fixture);
            final var intent = new Intent(context, WebActivity.class);
            intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, DESTINATION);
            final var launch = lifecycle.submit(() -> {
                final var scenario = ActivityScenario.<WebActivity>launch(intent);
                scenarioOwner.set(scenario); return scenario;
            });
            final ActivityScenario<WebActivity> scenario;
            try { scenario = launch.get(remaining(end, 5000), TimeUnit.MILLISECONDS); }
            catch (Exception uncertain) { lifecycleUncertain = true; throw uncertain; }
            final var ready = new AtomicBoolean();
            while (!ready.get()) {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView web = activity.findViewById(R.id.activity_web_view);
                    if (web == null || !web.isShown() || !Boolean.TRUE.equals(field(activity, WebActivity.class, "pageLoaded"))
                            || web.getProgress() != 100) return;
                    current(activity, web);
                    geometry(web, geometry, 0);
                    viewOwner.set(web);
                    final Object renderer = field(activity, WebActivity.class, "renderer");
                    leaseOwner.set((NativeFormProxyCoordinator.RouteLease) field(renderer, renderer.getClass(), "lease"));
                    web.setFindListener((active, matches, done) -> {
                        if (!cancelled.get() && viewOwner.get() == web && leaseOwner.get().isCurrent() && done) {
                            firstMatches.set(matches); firstDone.set(true);
                        }
                    });
                    web.findAllAsync(NEEDLE); ready.set(true);
                }, remaining(end, 1000));
                if (!ready.get()) pause(end);
            }
            firstRequested = true;
            while (!firstDone.get()) pause(end);
            if (firstMatches.get() == 0) {
                secondRequested = true;
                BoundedActivityAction.onActivity(scenario, activity -> {
                    final WebView web = viewOwner.get(); current(activity, web);
                    web.postVisualStateCallback(49, new WebView.VisualStateCallback() {
                        @Override public void onComplete(long id) {
                            if (id != 49 || cancelled.get() || SystemClock.elapsedRealtime() >= end) {
                                visualInvalid.set(true); return;
                            }
                            try {
                                current(activity, web); geometry(web, geometry, 5);
                                if (viewOwner.get() != web || geometry[5] != 1 || geometry[6] < 1
                                        || geometry[7] < 1) { visualInvalid.set(true); return; }
                                visualDone.set(true);
                                web.setFindListener((active, matches, done) -> {
                                    if (!cancelled.get() && viewOwner.get() == web && leaseOwner.get().isCurrent() && done) {
                                        secondMatches.set(matches); secondDone.set(true);
                                    }
                                });
                                web.findAllAsync(NEEDLE);
                            } catch (RuntimeException | AssertionError invalid) { visualInvalid.set(true); }
                        }
                    });
                }, remaining(end, 1000));
                while (!secondDone.get()) { require(!visualInvalid.get()); pause(end); }
                require(visualDone.get());
            }
            BoundedActivityAction.onActivity(scenario, activity -> current(activity, viewOwner.get()), remaining(end, 1000));
            // Initial geometry is observed, including a legitimate pre-layout height of zero.
            require(mainOffers.get() == 1 && faviconOffers.get() <= 1 && refused.get() == 0);
            require(firstMatches.get() > 0 || (firstMatches.get() == 0 && visualDone.get() && secondMatches.get() > 0));
        } finally {
            cancelled.set(true); accepting.set(false);
            final long cleanupEnd = SystemClock.elapsedRealtime() + 15_000;
            final var scenario = scenarioOwner.get();
            try {
                if (!lifecycleUncertain && scenario != null) {
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final var web = viewOwner.get();
                        if (web != null) { web.setFindListener(null); web.clearMatches(); }
                        activity.finish();
                    }, remaining(cleanupEnd, 2000));
                    while (scenario.getState() != Lifecycle.State.DESTROYED) pause(cleanupEnd);
                    final var lease = leaseOwner.get();
                    require(lease == null || !lease.isCurrent());
                    destroyed = true;
                    final var close = lifecycle.submit(() -> { scenario.close(); return null; });
                    try { close.get(remaining(cleanupEnd, 5000), TimeUnit.MILLISECONDS); }
                    catch (Exception uncertain) { lifecycleUncertain = true; throw uncertain; }
                    clientField.set(null, oldClient);
                    require(SharedPreferencesUtils.setAppUseTor(context, oldTor)
                            && SharedPreferencesUtils.setAppUseJavascript(context, oldJs)
                            && SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe));
                    fixture.dispatcher().cancelAll(); fixture.connectionPool().evictAll();
                    fixture.dispatcher().executorService().shutdownNow();
                    cleanupOkay = true;
                }
            } finally {
                lifecycle.shutdownNow();
                final long retirementBudget = Math.min(5000, cleanupEnd - SystemClock.elapsedRealtime());
                final boolean retired = retirementBudget > 0
                        ? lifecycle.awaitTermination(retirementBudget, TimeUnit.MILLISECONDS) : lifecycle.isTerminated();
                Log.i("PurlPlainFind", "firstRequested=" + firstRequested + "; firstDone=" + firstDone.get()
                        + "; firstMatchBucket=" + bucket(firstMatches.get()) + "; secondRequested=" + secondRequested
                        + "; visualDone=" + visualDone.get() + "; secondDone=" + secondDone.get()
                        + "; secondMatchBucket=" + bucket(secondMatches.get())
                        + "; firstAttached=" + geometry[0] + "; firstWidth=" + geometry[1]
                        + "; firstHeight=" + geometry[2] + "; firstContentHeight=" + geometry[3]
                        + "; firstVisibleRect=" + geometry[4] + "; visualAttached=" + geometry[5]
                        + "; visualWidth=" + geometry[6] + "; visualHeight=" + geometry[7]
                        + "; visualContentHeight=" + geometry[8] + "; visualVisibleRect=" + geometry[9]
                        + "; mainOfferBucket=" + bucket(mainOffers.get()) + "; faviconOfferBucket=" + bucket(faviconOffers.get())
                        + "; refusedBucket=" + bucket(refused.get()) + "; destroyed=" + destroyed
                        + "; cleanupOkay=" + cleanupOkay + "; lifecycleRetired=" + retired
                        + "; observationDeadlineMs=30000; publicResponseOrNativeTorProof=false");
                require(cleanupOkay && retired);
            }
        }
    }

    private static void current(WebActivity activity, WebView web) {
        require(web != null && DESTINATION.equals(web.getUrl())
                && activity.findViewById(R.id.activity_web_view) == web
                && !Boolean.TRUE.equals(field(activity, TorActivity.class, "isTorEnabled"))
                && !web.getSettings().getJavaScriptEnabled() && !web.getSettings().getSafeBrowsingEnabled()
                && !web.getSettings().getLoadsImagesAutomatically());
        final Object renderer = field(activity, WebActivity.class, "renderer");
        require(renderer != null && !Boolean.TRUE.equals(field(renderer, renderer.getClass(), "retired"))
                && field(renderer, renderer.getClass(), "view") == web);
        final var lease = (NativeFormProxyCoordinator.RouteLease) field(renderer, renderer.getClass(), "lease");
        final var visit = field(activity, WebActivity.class, "directVisit");
        require(visit != null && lease != null && lease.isCurrent()
                && lease.identity().policy() == NativeRouteIdentity.Policy.DIRECT_HTTP
                && Boolean.FALSE.equals(field(lease.identity(), NativeRouteIdentity.class, "legacy"))
                && field(lease.identity(), NativeRouteIdentity.class, "ownerEpoch") == visit
                && NativeFormProxyCoordinator.getInstance(activity).isRouteReady(web, lease));
    }
    private static void geometry(WebView web, int[] values, int at) {
        values[at] = web.isAttachedToWindow() ? 1 : 0;
        values[at + 1] = Math.min(16384, Math.max(0, web.getWidth()));
        values[at + 2] = Math.min(16384, Math.max(0, web.getHeight()));
        values[at + 3] = Math.min(16384, Math.max(0, web.getContentHeight()));
        values[at + 4] = web.getLocalVisibleRect(new Rect()) ? 1 : 0;
    }
    private static Object field(Object target, Class<?> owner, String name) {
        try { final var field = owner.getDeclaredField(name); field.setAccessible(true); return field.get(target); }
        catch (ReflectiveOperationException unavailable) { throw new AssertionError("Local diagnostic observation unavailable"); }
    }
    private static int bucket(int value) { return Math.max(-1, Math.min(2, value)); }
    private static long remaining(long end, long maximum) {
        final long value = Math.min(maximum, end - SystemClock.elapsedRealtime()); require(value > 0); return value;
    }
    private static void pause(long end) throws InterruptedException { Thread.sleep(remaining(end, 50)); }
    private static void require(boolean condition) { if (!condition) throw new AssertionError("Local plaintext diagnostic prerequisite refused"); }
}
