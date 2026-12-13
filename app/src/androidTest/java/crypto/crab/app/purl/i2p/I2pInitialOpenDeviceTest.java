package crypto.crab.app.purl.i2p;

import static crypto.crab.app.purl.i2p.I2pBrowsingDeviceTest.*;
import static org.junit.Assert.*;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

/** Real disposable router and native proxy. The page ends locally after the route's own interceptor. */
@IsolatedTorProbe
public final class I2pInitialOpenDeviceTest {
    private static final String URL = "http://" + "a".repeat(52) + ".b32.i2p/owned-initial";
    private enum Choice { OPEN, PLAIN, CANCEL, EXPIRE, REPLACE }

    @Test public void defaultOpensExactlyOnceThenStopRequiresPlainStart() throws Exception { exercise(Choice.OPEN); }
    @Test public void connectOnlyKeepsReadyRendererEmpty() throws Exception { exercise(Choice.PLAIN); }
    @Test public void cancelBeforeLeaseDeliveryRetiresWithoutOpening() throws Exception { exercise(Choice.CANCEL); }
    @Test public void expiredConfirmationKeepsReadyRendererEmpty() throws Exception { exercise(Choice.EXPIRE); }
    @Test public void replacedRendererCannotInheritInitialVisit() throws Exception { exercise(Choice.REPLACE); }

    private enum Interruption { BUSY, CANCEL, REPLACED_VISIT, RECOVERY_NETWORK }
    private enum Held { UNCHANGED, REPLACE_NETWORK, LOSS_RESTORE, TIMEOUT, CANCEL }
    private Held heldRead;
    private long confirmedAt;

    @Test public void heldReadKeepsOriginalNetworkAndClock() throws Exception {
        heldRead = Held.UNCHANGED;
        exercise(Choice.OPEN);
    }
    @Test public void heldReadRejectsReplacementBeforeExpiry() throws Exception {
        heldRead = Held.REPLACE_NETWORK;
        exercise(Choice.OPEN);
    }
    @Test public void heldReadRejectsLossAndRestorationBeforeExpiry() throws Exception {
        heldRead = Held.LOSS_RESTORE;
        exercise(Choice.OPEN);
    }
    @Test public void heldOpenUsesConfirmationBoundariesAndCannotStartLate() throws Exception {
        heldRead = Held.TIMEOUT;
        exercise(Choice.OPEN);
    }
    @Test public void heldPlainUsesConfirmationBoundariesAndCannotStartLate() throws Exception {
        heldRead = Held.TIMEOUT;
        exercise(Choice.PLAIN);
    }
    @Test public void heldReadCancelPreventsLateStart() throws Exception {
        heldRead = Held.CANCEL;
        exercise(Choice.OPEN);
    }
    @Test public void recreatedStartShowsNetworkRefusalsAndRequiresRetry() throws Exception {
        exercise(Choice.REPLACE, Interruption.RECOVERY_NETWORK);
    }
    @Test public void busyRecoveryRequiresExplicitRefreshBeforeAnotherStart() throws Exception {
        exercise(Choice.REPLACE, Interruption.BUSY);
    }
    @Test public void cancelledRecoveryReadCannotOpenALateDialog() throws Exception {
        exercise(Choice.REPLACE, Interruption.CANCEL);
    }

    @Test public void replacementVisitCannotReceiveTheOriginalStartDecision() throws Exception {
        exercise(Choice.REPLACE, Interruption.REPLACED_VISIT);
    }

    private final AtomicInteger requests = new AtomicInteger();
    private WebView original;
    private I2pController.Preparation generation;
    private I2pController.RendererRoute renderer;
    private NativeFormProxyCoordinator.RouteLease held;
    private NativeFormProxyCoordinator.RouteCallback pending;
    private long acceptedAt;
    private boolean flashed;
    private int observedFrames;

    private void exercise(Choice choice) throws Exception { exercise(choice, null); }

    private void exercise(Choice choice, Interruption interruption) throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        assertEquals("true", args.getString("purlI2pInitialOpen"));
        assertEquals("ranchu", Build.HARDWARE);
        assertTrue(Build.VERSION.SDK_INT == 30 || Build.VERSION.SDK_INT == 36);
        assertEquals(Integer.toString(Build.VERSION.SDK_INT), args.getString("purlExpectedSdk"));
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        I2pRunAdmission.requireAvailable();
        final var previous = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                field(I2pController.get(), "active"));
        assertTrue(previous == null || I2pLifetimeDeviceTest.main(() ->
                previous.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE));
        final var root = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1");
        final var key = root.resolve("router.keys.dat");
        final boolean create = !Files.exists(root);
        final var identity = create ? null : I2pLifetimeDeviceTest.boundedIdentity(key);
        try (final var store = AndroidI2pNamingFiles.open(context)) {
            final var state = store.refresh();
            if (state.status == I2pNamingStore.Status.NEVER_INITIALIZED)
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        store.commitAccepted(store.prepare(state, List.of())).status);
            else assertEquals(I2pNamingStore.Status.PRESENT, state.status);
        }
        final boolean scripts = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(
                new Intent(context, I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
             final var finish = BoundedActivityAction.finishBeforeClose(scenario);
             final var observer = observeFirstAcquisition(choice)) {
            awaitStart(scenario);
            await(scenario, a -> I2pController.get().startRefusal(a, I2pVisitDestination.parse(URL))
                    == I2pController.StartRefusal.NONE, 15000, "Unmetered foreground admission");
            BoundedActivityAction.onActivity(scenario, a -> {
                a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
            });
            awaitConfirmation(scenario);
            try (final var delay = choice == Choice.EXPIRE || heldRead != null ? new NamingDelay() : null) {
                BoundedActivityAction.onActivity(scenario, a -> confirm(a, choice, create));
                if (delay != null) {
                    await(scenario, a -> field(I2pController.get(), "namingObservation") != null
                            && field(a, "visitProgress") != null, 5000, "Held post-confirmation authority read");
                    BoundedActivityAction.onActivity(scenario, a -> {
                        final var panel = (View) field(a, "visitProgress");
                        StartChoiceChecks.visibleCopy(panel, a.getString(R.string.i2p_check_local));
                        assertTrue(StartChoiceChecks.visibleCopy(panel, a.getString(R.string.i2p_visit_cancel)).isEnabled());
                        empty(a);
                    });
                }
                if (heldRead != null && heldRead != Held.UNCHANGED) {
                    refuseHeld(scenario, delay, choice);
                    if (identity != null) assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
                    else assertTrue(Files.notExists(root));
                    return;
                }
                if (choice == Choice.EXPIRE) {
                    SystemClock.sleep(Math.max(0L, acceptedAt + 120_000L - SystemClock.elapsedRealtime()));
                    BoundedActivityAction.onActivity(scenario, a -> {
                        assertTrue(SystemClock.elapsedRealtime() - acceptedAt >= 120_000);
                        assertNull(preparation(a));
                        ((Runnable) field(a, "pendingStart")).run();
                        assertEquals(-1L, field(a, "initialOpenAcceptedAt"));
                        assertEquals(acceptedAt, field(field(a, "pendingStart"), "acceptedAt"));
                        empty(a);
                    });
                }
            }
            await(scenario, a -> {
                generation = preparation(a);
                if (generation == null) return false;
                assertEquals(confirmedAt, generation.confirmedStart);
                assertNull(generation.owner.snapshot().cause);
                empty(a);
                final var panel = (View) field(a, "visitProgress");
                if (panel == null || !panel.isShown()) return false;
                assertFalse(a.findViewById(R.id.main).isShown());
                final boolean manual = choice == Choice.PLAIN || choice == Choice.EXPIRE;
                assertEquals(manual ? a.getString(R.string.vp_manual, a.getString(R.string.load_page))
                        : a.getString(R.string.vp_auto), ((TextView) field(panel, "next")).getText().toString());
                if (choice == Choice.OPEN) {
                    final var decor = a.getWindow().getDecorView();
                    decor.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            observedFrames++;
                            if (requests.get() > 0) decor.getViewTreeObserver().removeOnPreDrawListener(this);
                            else if (a.findViewById(R.id.main).isShown()) flashed = true;
                            return true;
                        }
                    });
                }
                return true;
            }, 15000, "Confirmed preparation with the correct opening mode");
            if (choice == Choice.CANCEL || choice == Choice.REPLACE) {
                await(scenario, a -> {
                    assertNull(generation.owner.snapshot().cause);
                    empty(a);
                    return held != null;
                }, 120_000, "Original native lease pending delivery before expiry");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertTrue(held.isCurrent());
                    assertNotNull(field(renderer, "initialVisit"));
                    assertFalse(renderer.isCurrent());
                    assertTrue(SystemClock.elapsedRealtime() - acceptedAt < 120_000);
                    if (choice == Choice.CANCEL) {
                        final var stop = (View) field(field(a, "visitProgress"), "stop");
                        assertTrue(stop.isShown() && stop.isEnabled() && stop.performClick());
                    }
                });
                if (choice == Choice.REPLACE) scenario.recreate();
                await(scenario, a -> !held.isCurrent(), 5000, "Original lease revoked");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertFalse(held.isCurrent());
                    pending.acquired(held); // Deliver the actual, now revoked, completion late.
                    assertFalse(renderer.isCurrent());
                    empty(a);
                });
            }
            if (choice == Choice.OPEN) {
                await(scenario, a -> {
                    assertNull(generation.owner.snapshot().cause);
                    assertSame(original, a.findViewById(R.id.activity_web_view));
                    if (requests.get() == 0) {
                        assertFalse("No intervening blank viewer", a.findViewById(R.id.main).isShown());
                        return false;
                    }
                    assertEquals(1, requests.get());
                    assertFalse("No blank frame before the initial request", flashed);
                    assertTrue(observedFrames > 0);
                    return a.findViewById(R.id.i2p_visit_load).isEnabled() && original.isShown() && "Initial GET".equals(original.getTitle())
                            && original.getProgress() == 100 && URL.equals(original.getUrl());
                }, 140_000, "One automatic GET and the original visible page");
            }
            if (choice != Choice.CANCEL) {
                awaitReady(scenario, 600_000);
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertSame(generation, preparation(a));
                    final WebView web = a.findViewById(R.id.activity_web_view);
                    final var current = a.i2pRendererRoute(web);
                    assertTrue(current.isCurrent());
                    if (choice == Choice.REPLACE) {
                        assertNotSame(original, web);
                        assertNotSame(renderer, current);
                    } else assertSame(renderer, current);
                    assertNull(field(current, "initialVisit"));
                    assertFalse(web.getSettings().getJavaScriptEnabled());
                    if (choice != Choice.OPEN) empty(a);
                    else assertEquals("1", a.<TextView>findViewById(R.id.request_counter_value).getText().toString());
                });
                stop(scenario);
            }
            awaitRetired(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertSame(generation, preparation(a));
                assertEquals(choice == Choice.CANCEL ? I2pGenerationOwner.Cause.CANCEL : I2pGenerationOwner.Cause.STOP,
                        generation.owner.snapshot().cause);
                assertTrue(generation.binderDead.get() && generation.processAbsent && generation.namingReleased
                        && generation.retiredWriter != null && generation.renderers.isEmpty());
                assertFalse(renderer.isCurrent());
                if (choice != Choice.OPEN) empty(a);
            });
            assertTrue(I2pProcessIdentity.retired(generation.workerIdentity));
            if (identity != null) assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
            awaitStartControl(scenario);
            if (choice == Choice.REPLACE) {
                await(scenario, a -> a.hasWindowFocus() && canStart(a), 5000, "Focused post-retirement Start");
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertEquals(-1L, field(a, "checkedRevision"));
                    assertSame(generation, field(a, "deferredNames"));
                    noRestart(a);
                });
                if (interruption == Interruption.RECOVERY_NETWORK) {
                    recoveryNetwork(scenario);
                    if (identity != null) assertArrayEquals(identity, I2pLifetimeDeviceTest.boundedIdentity(key));
                } else if (interruption != null) interruptedReadRequiresRefresh(scenario, interruption);
            }
            // One fresh tap must reach plain confirmation even when recreation skipped the local read.
            BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.i2p_visit_start).performClick()));
            awaitConfirmation(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                if (choice == Choice.REPLACE) {
                    noRestart(a);
                    assertNull(field(a, "namingCheck"));
                    assertTrue(AndroidI2pNamingSession.get(a).stillObserved((long) field(a, "checkedRevision")));
                }
                final var dialog = (AlertDialog) field(a, "confirmation");
                StartChoiceChecks.plain(dialog, R.string.i2p_visit_start_confirm);
                consent(dialog, false);
                StartChoiceChecks.visibleCopy(dialog, a.getString(R.string.start_open_later));
                assertTrue(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
            });
        } finally {
            try { I2pLifetimeDeviceTest.awaitControllerRetirement(previous); }
            finally { SharedPreferencesUtils.setAppUseJavascript(context, scripts); }
        }
        assertEquals(choice == Choice.OPEN ? 1 : 0, requests.get());
    }

    // Synthetic callbacks only on a disposable guest. Restore the real default
    // after the physical read has drained, with no new Start or lifecycle change.
    private static final class ParentInterval implements AutoCloseable {
        final AndroidI2pParentAdmission parent = (AndroidI2pParentAdmission) field(I2pController.get(), "parentFacts");
        final I2pParentAdmissionFacts facts = (I2pParentAdmissionFacts) field(parent, "facts");
        final I2pParentAdmissionFacts.Snapshot before = parent.snapshot();
        final android.net.Network original = parent.networkFor(before);
        final android.net.ConnectivityManager.NetworkCallback callback =
                (android.net.ConnectivityManager.NetworkCallback) field(parent, "network");

        void publish(android.net.Network network, boolean metered) {
            callback.onAvailable(network);
            final var yes = I2pParentAdmissionFacts.Signal.YES;
            facts.capabilities((I2pParentAdmissionFacts.Registration) before.registration, network,
                    yes, yes, metered ? I2pParentAdmissionFacts.Signal.NO : yes, yes);
            callback.onBlockedStatusChanged(network, false);
        }

        void replace(boolean restore) {
            assertNotNull(original);
            if (restore) {
                callback.onLost(original);
                publish(original, false);
            } else {
                final var parcel = android.os.Parcel.obtain();
                try {
                    parcel.writeInt(Integer.MAX_VALUE);
                    parcel.setDataPosition(0);
                    publish(android.net.Network.CREATOR.createFromParcel(parcel), false);
                } finally { parcel.recycle(); }
            }
            assertFalse(before.fence.isCurrent());
            assertNotSame(before.network.token, parent.snapshot().network.token);
            assertNotNull(parent.networkFor(parent.snapshot()));
        }

        @Override public void close() {
            publish(original, false);
            assertEquals(original, parent.networkFor(parent.snapshot()));
        }
    }

    private void refuseHeld(ActivityScenario<I2pVisitActivity> scenario, NamingDelay delay, Choice choice) throws Exception {
        final var interval = I2pLifetimeDeviceTest.main(ParentInterval::new);
        try {
            BoundedActivityAction.onActivity(scenario, a -> {
                final var attempt = (Runnable) field(a, "pendingStart");
                assertTrue(SystemClock.elapsedRealtime() - confirmedAt < 120_000);
                if (heldRead == Held.TIMEOUT) {
                    // Advance only this pending deadline policy. Never alter a worker or dispatch clock.
                    final var now = new java.util.concurrent.atomic.AtomicLong(confirmedAt);
                    set(attempt, "deadlines", new I2pGenerationDeadlines(confirmedAt, now::get));
                    for (long ms : new long[]{59_000, 59_999, 60_000, 119_000, 119_999, 120_000, 599_999, 600_000}) {
                        now.set(confirmedAt + ms);
                        attempt.run();
                        assertNull(preparation(a));
                        empty(a);
                        if (ms == 600_000) break;
                        assertSame(attempt, field(a, "pendingStart"));
                        assertEquals(choice == Choice.OPEN && ms < 120_000 ? confirmedAt : -1L,
                                field(a, "initialOpenAcceptedAt"));
                        final var panel = (View) field(a, "visitProgress");
                        StartChoiceChecks.visibleCopy(panel, a.getString(R.string.i2p_check_local));
                        assertEquals(a.getString(R.string.i2p_visit_elapsed, ms / 1000, (600_000 - ms) / 1000),
                                ((TextView) field(panel, "details")).getText().toString());
                        final var explanation = (TextView) field(panel, "explanation");
                        assertTrue(explanation.isShown());
                        final String title = a.getString(ms < 60_000 ? R.string.i2p_check_preparing : R.string.i2p_check_still);
                        assertEquals(title, a.<TextView>findViewById(R.id.viewer_route_summary).getText().toString());
                        assertEquals(title, a.<TextView>findViewById(R.id.i2p_visit_stage).getText().toString());
                        final String copy = a.getString(ms < 60_000 ? R.string.i2p_check_before_network
                                : ms < 120_000 ? R.string.i2p_check_running
                                : choice == Choice.OPEN ? R.string.i2p_check_expired : R.string.i2p_check_long);
                        // Uptime can advance between the policy snapshot and the live panel tick.
                        // Test display copy with margin while keeping exact snapshot assertions.
                        if (ms != 59_999 && ms != 119_999) {
                            assertEquals(title, ((TextView) field(panel, "title")).getText().toString());
                            assertEquals(title, a.<TextView>findViewById(R.id.viewer_wait_phase).getText().toString());
                            assertEquals(copy, explanation.getText().toString());
                        }
                        final var manual = a.getString(R.string.vp_manual, a.getString(R.string.load_page));
                        StartChoiceChecks.visibleCopy(panel, choice == Choice.OPEN && ms < 120_000
                                ? a.getString(R.string.vp_auto) : manual);
                        final String expected = ms < 60_000 ? "" : ms < 120_000 ? copy : copy + " " + manual;
                        assertEquals(expected, a.<TextView>findViewById(R.id.i2p_visit_notice).getText().toString());
                    }
                    assertEquals(R.string.i2p_check_timeout, field(a, "localRefusal"));
                } else if (heldRead == Held.CANCEL) {
                    final var panel = (View) field(a, "visitProgress");
                    assertTrue(StartChoiceChecks.visibleCopy(panel, a.getString(R.string.i2p_visit_cancel)).performClick());
                    assertEquals(R.string.i2p_not_connected, field(a, "localRefusal"));
                } else interval.replace(heldRead == Held.LOSS_RESTORE);
            });
            delay.release.countDown();
            await(scenario, a -> {
                assertNull(preparation(a));
                assertFalse(I2pController.get().hasActivePreparation());
                empty(a);
                if ((boolean) field(a, "readingNaming")) return false;
                assertNull(field(a, "pendingStart"));
                assertNull(field(a, "initialOpen"));
                assertEquals(-1L, field(a, "initialOpenAcceptedAt"));
                if (heldRead == Held.REPLACE_NETWORK || heldRead == Held.LOSS_RESTORE)
                    assertEquals(R.string.i2p_check_network_changed, field(a, "localRefusal"));
                return true;
            }, 5000, "No generation after a late authority result");
        } finally {
            I2pLifetimeDeviceTest.main(() -> { interval.close(); return null; });
        }
        BoundedActivityAction.onActivity(scenario, a -> {
            assertFalse(I2pController.get().hasActivePreparation());
            assertNull(field(a, "confirmation"));
            empty(a);
        });
    }

    private void recoveryNetwork(ActivityScenario<I2pVisitActivity> scenario) throws Exception {
        for (boolean dialog : new boolean[]{false, true}) {
            for (boolean metered : new boolean[]{false, true}) {
                if (dialog) {
                    BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.i2p_visit_start).performClick()));
                    awaitConfirmation(scenario);
                }
                BoundedActivityAction.onActivity(scenario, a -> {
                    try (final var interval = new ParentInterval()) {
                        if (metered) interval.publish(interval.original, true);
                        else interval.callback.onLost(interval.original);
                        if (dialog) {
                            final var current = (AlertDialog) field(a, "confirmation");
                            StartChoiceChecks.plain(current, R.string.i2p_visit_start_confirm);
                            assertTrue(current.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
                        } else assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
                        final int expected = metered ? R.string.i2p_visit_unmetered_required : R.string.i2p_visit_network_required;
                        assertEquals(expected, field(a, "localRefusal"));
                        assertEquals(a.getString(expected), a.<TextView>findViewById(R.id.i2p_visit_load_reason).getText().toString());
                        noRestart(a);
                    }
                });
                await(scenario, a -> {
                    noRestart(a);
                    return field(a, "confirmation") == null && a.hasWindowFocus() && offers(a, R.string.i2p_visit_start);
                }, 5000, "Only explicit retry after network recovery");
            }
        }
    }

    private void noRestart(I2pVisitActivity a) {
        assertSame(generation, preparation(a));
        assertEquals(I2pGenerationOwner.Retirement.COMPLETE, generation.owner.snapshot().retirement);
        assertFalse(I2pController.get().hasActivePreparation());
        assertNull(field(a, "initialOpen"));
        assertEquals(-1L, field(a, "initialOpenAcceptedAt"));
        assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
        empty(a);
    }

    private void interruptedReadRequiresRefresh(ActivityScenario<I2pVisitActivity> scenario,
                                               Interruption interruption) throws Exception {
        final var session = AndroidI2pNamingSession.get(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try (var hold = new NamingDelay()) {
            final var other = interruption == Interruption.BUSY ? session.tryOpen() : null;
            try {
                if (interruption == Interruption.BUSY) assertNotNull(other);
                BoundedActivityAction.onActivity(scenario, a -> {
                    assertTrue(a.findViewById(R.id.i2p_visit_start).performClick());
                    if (interruption == Interruption.REPLACED_VISIT) {
                        // Same address, distinct visit. A URL comparison alone cannot reject this callback.
                        assertNotNull(field(a, "namingCheck"));
                        a.setIntent(new Intent(a.getIntent()));
                        noRestart(a);
                        return;
                    }
                    if (interruption == Interruption.CANCEL) {
                        assertNotNull(field(a, "namingCheck"));
                        final View cancel = a.findViewById(R.id.i2p_visit_cancel);
                        assertTrue(cancel.isShown() && cancel.isEnabled() && cancel.performClick());
                    }
                    assertNull(field(a, "namingCheck"));
                    assertNull(field(a, "confirmation"));
                    assertTrue(offers(a, R.string.i2p_names_refresh));
                    noRestart(a);
                });
            } finally { if (other != null) other.close(); }
        }
        await(scenario, a -> {
            noRestart(a);
            assertNull(field(a, "confirmation"));
            return session.isUnused() && offers(a, R.string.i2p_names_refresh);
        }, 5000, "Original reader released without delayed confirmation");
        BoundedActivityAction.onActivity(scenario, a -> assertTrue(a.findViewById(R.id.i2p_visit_start).performClick()));
        awaitStartControl(scenario);
        BoundedActivityAction.onActivity(scenario, a -> {
            noRestart(a);
            assertNull(field(a, "confirmation"));
            assertTrue(session.stillObserved((long) field(a, "checkedRevision")));
        });
    }

    private void confirm(I2pVisitActivity a, Choice choice, boolean create) {
        final var dialog = (AlertDialog) field(a, "confirmation");
        StartChoiceChecks.eligible(dialog);
        StartChoiceChecks.visibleCopy(dialog, URL);
        StartChoiceChecks.visibleCopy(dialog, a.getString(create ? R.string.start_store_identity : R.string.start_saved_identity));
        if (create) StartChoiceChecks.visibleCopy(dialog, a.getString(R.string.start_check_identity,
                a.getString(R.string.i2p_confirm_identity_label)));
        consent(dialog, create);
        StartChoiceChecks.visibleCopy(dialog, a.getString(R.string.start_auto_open));
        if (choice == Choice.PLAIN) {
            StartChoiceChecks.selectPlain(dialog, R.string.i2p_visit_start_confirm);
            StartChoiceChecks.visibleCopy(dialog, a.getString(R.string.start_open_later));
        }
        original = a.findViewById(R.id.activity_web_view);
        assertNotNull(original);
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        confirmedAt = (Long) field(field(a, "pendingStart"), "acceptedAt");
        acceptedAt = (Long) field(a, "initialOpenAcceptedAt");
        if (choice == Choice.PLAIN) assertEquals(-1L, acceptedAt);
        else assertTrue(acceptedAt >= 0);
        empty(a);
    }

    private void empty(I2pVisitActivity a) {
        assertEquals(0, requests.get());
        assertEquals("0", a.<TextView>findViewById(R.id.request_counter_value).getText().toString());
        final WebView view = a.findViewById(R.id.activity_web_view);
        assertTrue(view == null || view.getUrl() == null || "about:blank".equals(view.getUrl()));
    }

    // beginApply posts availability before Android posts its real proxy completion. Decorate
    // the queued callback, never a lease, readiness fact or worker. No polling race with loadUrl.
    private AutoCloseable observeFirstAcquisition(Choice choice) throws Exception {
        final var observation = I2pLifetimeDeviceTest.main(() -> {
            final var registry = NativeFormProxyCoordinator.getInstance();
            return registry.observeAvailability(() -> {
                if (original == null || renderer != null) return;
                final var member = ((Map<?, ?>) field(registry, "members")).get(original);
                if (member == null) return;
                pending = (NativeFormProxyCoordinator.RouteCallback) field(member, "routePending");
                assertNotNull(pending);
                renderer = generation.renderers.get(original);
                assertNotNull(renderer);
                assertFalse(renderer.isCurrent());
                assertEquals(choice != Choice.EXPIRE && choice != Choice.PLAIN, field(renderer, "initialVisit") != null);
                wrapReady(pending, choice);
                if (choice == Choice.CANCEL || choice == Choice.REPLACE) {
                    set(member, "routePending", new NativeFormProxyCoordinator.RouteCallback() {
                        @Override public void acquired(NativeFormProxyCoordinator.RouteLease lease) { held = lease; }
                        @Override public void failed(NativeFormProxyCoordinator.Failure reason) { pending.failed(reason); }
                        @Override public void invalidated(NativeFormProxyCoordinator.Failure reason) { pending.invalidated(reason); }
                    });
                }
            });
        });
        return () -> I2pLifetimeDeviceTest.main(() -> { observation.close(); return null; });
    }

    private void wrapReady(NativeFormProxyCoordinator.RouteCallback callback, Choice choice) {
        // Find the captured callback by its type, independent of javac/D8 synthetic names.
        for (final var capture : callback.getClass().getDeclaredFields()) {
            if (capture.getType() != I2pController.RendererCallback.class) continue;
            final var delegate = (I2pController.RendererCallback) field(callback, capture.getName());
            assertSame(field(renderer, "callback"), delegate);
            set(callback, capture.getName(), new I2pController.RendererCallback() {
                @Override public void refused(NativeFormProxyCoordinator.Failure reason) { delegate.refused(reason); }
                @Override public void ready(I2pController.RendererRoute route) {
                    assertSame(renderer, route);
                    assertTrue(route.owns(original) && route.isCurrent() && route.nativeLease().isCurrent());
                    assertSame(route, generation.renderers.get(original));
                    assertEquals(0, requests.get());
                    try {
                        set(route, "client", route.client().newBuilder().addInterceptor(chain -> {
                            final var request = chain.request();
                            if (requests.incrementAndGet() != 1 || choice != Choice.OPEN || !route.isCurrent()
                                    || field(route, "initialVisit") != null || !"GET".equals(request.method())
                                    || !URL.equals(request.url().toString()) || request.body() != null)
                                throw new IOException("Unexpected initial page request");
                            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                                    .code(200).message("OK").header("Content-Type", "text/html")
                                    .header("Cache-Control", "no-store")
                                    .body(ResponseBody.create(MediaType.parse("text/html"),
                                            "<title>Initial GET</title><link rel='icon' href='data:,'><p>Owned page</p>"))
                                    .build();
                        }).build());
                    } catch (IOException failure) { throw new AssertionError(failure); }
                    if (choice == Choice.OPEN) assertTrue(SystemClock.elapsedRealtime() - acceptedAt < 120_000);
                    delegate.ready(route);
                    assertNull(field(route, "initialVisit"));
                }
            });
            assertNotSame(delegate, field(callback, capture.getName()));
            return;
        }
        fail("Missing original renderer callback");
    }

    private static void set(Object owner, String name, Object value) {
        try {
            final var member = owner.getClass().getDeclaredField(name);
            member.setAccessible(true);
            member.set(owner, value);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(name, failure); }
    }

    /** Delay only the real name read. The confirmation clock and all router deadlines run normally. */
    private static final class NamingDelay implements AutoCloseable {
        private final CountDownLatch release = new CountDownLatch(1);
        private final CountDownLatch finished = new CountDownLatch(1);
        private volatile boolean released;
        NamingDelay() throws Exception {
            final var entered = new CountDownLatch(1);
            final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            final var worker = (Executor) field(AndroidI2pNamingSession.get(context), "worker");
            worker.execute(() -> {
                entered.countDown();
                try { released = release.await(135, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                finally { finished.countDown(); }
            });
            assertTrue(entered.await(5, TimeUnit.SECONDS));
        }
        @Override public void close() throws Exception {
            release.countDown();
            assertTrue(finished.await(5, TimeUnit.SECONDS));
            assertTrue(released);
        }
    }
}
