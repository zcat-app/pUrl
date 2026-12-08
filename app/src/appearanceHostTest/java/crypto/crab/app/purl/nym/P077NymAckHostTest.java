package crypto.crab.app.purl.nym;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.P077ControlledProxy;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowNetworkInfo;
import org.robolectric.util.ReflectionHelpers;

/** Real Activity Load path with controlled original worker replies and a simulated native proxy. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class P077NymAckHostTest {
    private static final String URL = "https://example.com/p077-confirmed";
    private static final String NEXT_URL = "https://example.org/p077-cleaned";

    @Test public void onlyOriginalAcknowledgementActivatesAndDispatchesOnce() throws Exception {
        try (final var fixture = new Fixture()) {
            fixture.armCombined();
            fixture.reply(NymWorkerService.LOAD_ARMED, fixture.worker, "other-generation");
            fixture.reply(NymWorkerService.LOAD_ARMED, new Messenger(new Handler(Looper.getMainLooper())), fixture.epoch);
            fixture.assertEmpty();
            fixture.reply(NymWorkerService.LOAD_ARMED, fixture.worker, fixture.epoch);
            assertTrue(fixture.route.permitsRequests());
            assertEquals(URL, Shadows.shadowOf(fixture.view).getLastLoadedUrl());
            final Object scope = ReflectionHelpers.getField(fixture.activity, "redirectCookieNotices");
            final Object page = ReflectionHelpers.getField(scope, "page");
            assertNotNull(page);
            fixture.reply(NymWorkerService.LOAD_ARMED, fixture.worker, fixture.epoch);
            assertSame(page, ReflectionHelpers.getField(scope, "page"));
            assertEquals(1, fixture.armCommands.get());
        }
    }

    @Test public void lateOriginalAcknowledgementCannotActivateOrDispatch() throws Exception {
        try (final var fixture = new Fixture()) {
            fixture.armCombined();
            // The original timeout is already due while its scheduled handler callback waits.
            ReflectionHelpers.setField(fixture.session, "loadUntil", SystemClock.uptimeMillis());
            fixture.reply(NymWorkerService.LOAD_ARMED, fixture.worker, fixture.epoch);
            assertEquals(NymVisitController.Failure.LOAD_TIMEOUT, fixture.session.failure());
            fixture.assertEmpty();
        }
    }

    @Test public void pauseDiscardsCombinedDispatchAndExplicitLoadUsesTheOriginalAck() throws Exception {
        try (final var fixture = new Fixture()) {
            fixture.armCombined();
            fixture.window.pause();
            fixture.reply(NymWorkerService.LOAD_ARMED, fixture.worker, fixture.epoch);
            fixture.assertEmpty();
            fixture.window.resume();
            fixture.assertEmpty();
            ReflectionHelpers.callInstanceMethod(fixture.activity, "load", from(boolean.class, false));
            assertTrue(fixture.route.permitsRequests());
            assertEquals(URL, Shadows.shadowOf(fixture.view).getLastLoadedUrl());
            assertEquals(1, fixture.armCommands.get());
        }
    }

    @Test public void connectAndOpenButtonConsumesInitialEligibilityAndOpenCleanedLinkRequiresSeparateStart() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, "en"));
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        final var connectivity = app.getSystemService(ConnectivityManager.class);
        final var shadow = Shadows.shadowOf(connectivity);
        shadow.setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_WIFI, 0, true, true));
        final var network = connectivity.getActiveNetwork();
        assertNotNull(network);
        final var capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
        final var capabilitiesShadow = Shadows.shadowOf(capabilities);
        capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
        shadow.setNetworkCapabilities(network, capabilities);

        final var proxy = P077ControlledProxy.create();
        final var prior = P077ControlledProxy.install(proxy);
        final var window = Robolectric.buildActivity(NymVisitActivity.class, RequestUtils.nymViewerIntent(app, URL))
                .create().start().resume().visible();
        try {
            final NymVisitActivity activity = window.get();
            ReflectionHelpers.setField(activity, "foreground", true);
            assertTrue((boolean) ReflectionHelpers.getField(activity, "mayOfferInitialOpen"));

            // Fresh Nym viewer shows structured Start with R.id.viewer_connect_and_open, disabled on uncertified debug host.
            final var profile = NymRequesterPolicy.PRODUCTION.chooseForStart(NymRequesterPolicy.DEFAULT_RESOLVER);
            Class<?> pendingType = null;
            for (Class<?> candidate : NymVisitActivity.class.getDeclaredClasses()) {
                if ("PendingStart".equals(candidate.getSimpleName())) { pendingType = candidate; break; }
            }
            assertNotNull(pendingType);
            final Object pending = ReflectionHelpers.callConstructor(pendingType,
                    from(String.class, URL), from(String.class, URL), from(String.class, null),
                    from(String.class, null), from(NymRequesterPolicy.Profile.class, profile));
            ReflectionHelpers.setField(activity, "pendingStart", pending);
            ReflectionHelpers.callInstanceMethod(activity, "showStartConfirmation");
            final AlertDialog dialog = ReflectionHelpers.getField(activity, "confirmation");
            assertNotNull(dialog);
            final View connect = dialog.findViewById(R.id.viewer_connect_and_open);
            assertNotNull(connect);
            assertFalse("Uncertified debug host refuses starting Nym", connect.isEnabled());

            // Accepting Connect and open consumes one-use initial eligibility and never loads on uncertified host.
            ReflectionHelpers.callInstanceMethod(activity, "acceptStart",
                    from(android.content.DialogInterface.class, dialog), from(pendingType, pending), from(boolean.class, true));
            assertFalse("One-use Connect and open eligibility is consumed on acceptance",
                    (boolean) ReflectionHelpers.getField(activity, "mayOfferInitialOpen"));
            dialog.dismiss();
            final WebView view = activity.findViewById(R.id.activity_web_view);
            assertTrue("No page loads without release admission, readiness and Load acknowledgement",
                    view == null || Shadows.shadowOf(view).getLastLoadedUrl() == null);

            // openCleanedLink launches a viewer whose intent carries CREDENTIAL_CLEANED, omitting Connect and open.
            NymVisitActivity.openCleanedLink(activity, NEXT_URL);
            final var launched = Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull(launched);
            final var cleanedWindow = Robolectric.buildActivity(NymVisitActivity.class, launched)
                    .create().start().resume().visible();
            try {
                final NymVisitActivity cleaned = cleanedWindow.get();
                assertFalse("openCleanedLink requires separate Start and Load",
                        (boolean) ReflectionHelpers.getField(cleaned, "mayOfferInitialOpen"));
                final Object cleanedPending = ReflectionHelpers.callConstructor(pendingType,
                        from(String.class, NEXT_URL), from(String.class, NEXT_URL), from(String.class, null),
                        from(String.class, null), from(NymRequesterPolicy.Profile.class, profile));
                ReflectionHelpers.setField(cleaned, "foreground", true);
                ReflectionHelpers.setField(cleaned, "pendingStart", cleanedPending);
                ReflectionHelpers.callInstanceMethod(cleaned, "showStartConfirmation");
                final AlertDialog second = ReflectionHelpers.getField(cleaned, "confirmation");
                assertNotNull(second);
                try {
                    assertNull("Plain Start omits Connect and open on openCleanedLink",
                            second.findViewById(R.id.viewer_connect_and_open));
                } finally {
                    second.dismiss();
                }
            } finally {
                cleanedWindow.pause().stop().destroy();
            }
        } finally {
            window.pause().stop().destroy();
            idle();
            P077ControlledProxy.install(prior);
        }
    }

    private static void idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static final class Fixture implements AutoCloseable {
        final AtomicInteger armCommands = new AtomicInteger();
        final NativeFormProxyCoordinator proxy = P077ControlledProxy.create();
        final NativeFormProxyCoordinator prior = P077ControlledProxy.install(proxy);
        final ActivityController<NymVisitActivity> window;
        final NymVisitActivity activity;
        final WebView view;
        final NymVisitController session;
        final Messenger worker = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            if (message.what == NymWorkerService.ARM_LOAD) armCommands.incrementAndGet();
            return true;
        }));
        final String epoch;
        final NymVisitController.RendererRoute route;

        Fixture() throws Exception {
            final Application app = ApplicationProvider.getApplicationContext();
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, "en"));
            SharedPreferencesUtils.setAppUseJavascript(app, false);
            final var connectivity = app.getSystemService(ConnectivityManager.class);
            final var shadow = Shadows.shadowOf(connectivity);
            shadow.setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                    ConnectivityManager.TYPE_WIFI, 0, true, true));
            final var network = connectivity.getActiveNetwork();
            assertNotNull(network);
            final var capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
            final var capabilitiesShadow = Shadows.shadowOf(capabilities);
            capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            capabilitiesShadow.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
            shadow.setNetworkCapabilities(network, capabilities);
            window = Robolectric.buildActivity(NymVisitActivity.class, RequestUtils.nymViewerIntent(app, URL))
                    .create().start().resume().visible();
            activity = window.get();
            view = activity.findViewById(R.id.activity_web_view);
            final var policy = NymRequesterPolicy.PRODUCTION;
            final var qualification = policy.authorize(policy.select(NymRequesterPolicy.DEFAULT_RESOLVER), SystemClock::elapsedRealtime);
            assertNotNull(qualification);
            session = ReflectionHelpers.callConstructor(NymVisitController.class,
                    from(android.content.Context.class, app), from(NativeFormProxyCoordinator.class, proxy),
                    from(ConnectivityManager.class, connectivity), from(Network.class, network),
                    from(NymRequesterPolicy.Qualification.class, qualification), from(String.class, URL),
                    from(String.class, null), from(Runnable.class, () -> { }));
            epoch = ReflectionHelpers.getField(session, "epoch");
            ReflectionHelpers.setField(session, "worker", worker.getBinder());
            ReflectionHelpers.setField(session, "startUntil", SystemClock.uptimeMillis() + 100_000L);
            final NymCommandAdmission admission = ReflectionHelpers.getField(session, "admission");
            assertTrue(admission.claimStart());
            final var reservation = proxy.reservePreparation(session);
            assertNotNull(reservation);
            ReflectionHelpers.setField(session, "reservation", reservation);
            reply(NymWorkerService.READY, worker, epoch);
            assertEquals(NymVisitController.State.WORKER_READY, session.state());
            final NativeFormProxyCoordinator.PrivateCohort cohort = ReflectionHelpers.getField(session, "cohort");
            assertNotNull(cohort);
            final var lease = new AtomicReference<NativeFormProxyCoordinator.RouteLease>();
            proxy.acquirePrivate(view, cohort, new NativeFormProxyCoordinator.RouteCallback() {
                @Override public void acquired(NativeFormProxyCoordinator.RouteLease value) { lease.set(value); }
                @Override public void failed(NativeFormProxyCoordinator.Failure reason) { fail(reason.name()); }
                @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) { }
            });
            idle();
            assertNotNull(lease.get());
            assertTrue(proxy.isRouteReady(view, lease.get()));
            route = ReflectionHelpers.callConstructor(NymVisitController.RendererRoute.class,
                    from(NymVisitController.class, session), from(Object.class, view),
                    from(NativeFormProxyCoordinator.RouteLease.class, lease.get()));
            // The fixture supplies the original renderer receipt, never production release admission.
            ReflectionHelpers.setField(session, "claimedRenderer", view);
            ReflectionHelpers.setField(session, "route", route);
            ReflectionHelpers.setField(activity, "controller", session);
            ReflectionHelpers.setField(activity, "confirmedDestination", URL);
            ReflectionHelpers.setField(activity, "nativeFormsReady", true);
            final Object shared = ReflectionHelpers.getField(activity, "renderer");
            ReflectionHelpers.setField(shared, "lease", lease.get());
            assertEmpty();
        }

        void armCombined() throws Exception {
            ReflectionHelpers.callInstanceMethod(activity, "load", from(boolean.class, true));
            assertNotNull(ReflectionHelpers.getField(session, "pendingLoad"));
            final long expires = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            do {
                idle();
                if (armCommands.get() > 0) break;
                Thread.sleep(10);
            } while (System.nanoTime() < expires);
            assertEquals("The actual Load path asked its original worker to arm once", 1, armCommands.get());
            assertEmpty();
        }

        void reply(int command, Messenger sender, String receiptEpoch) {
            final var reply = Message.obtain(null, command);
            reply.sendingUid = Process.myUid();
            reply.replyTo = sender;
            reply.getData().putLong(NymWorkerService.GENERATION, 1);
            reply.getData().putString(NymWorkerService.EPOCH, receiptEpoch);
            reply.getData().putInt(NymWorkerService.BROKER_PORT, 49050);
            ReflectionHelpers.callInstanceMethod(session, "onReply", from(Message.class, reply));
        }

        void assertEmpty() {
            assertFalse(route.permitsRequests());
            assertNull(Shadows.shadowOf(view).getLastLoadedUrl());
        }

        @Override public void close() {
            try {
                ReflectionHelpers.setField(session, "binderDead", true);
                ReflectionHelpers.setField(session, "ownershipRetired", true);
                window.pause().stop().destroy();
                idle();
            } finally { P077ControlledProxy.install(prior); }
        }
    }
}
