package crypto.crab.app.purl.nym;

import android.app.Dialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.ui.WebDnsPicker;
import crypto.crab.app.purl.ui.WebDnsTestRecord;
import crypto.crab.app.purl.ui.web.NativeFormProxyCoordinator;
import crypto.crab.app.purl.utils.RequestUtils;

import static org.junit.Assert.*;

/** Controlled presentation transitions only. No worker, network, proxy reservation or Load. */
@RunWith(AndroidJUnit4.class)
public final class NymDnsRetirementTest {
    private static final String DESTINATION = "https://site.purl-fixture.org/";

    @Test public void activeChoiceStaysFixedUntilTheSameViewerReceivesRetirement() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var record = new WebDnsTestRecord(context);
             var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, DESTINATION))) {
            save(context, WebDnsEditor.Item.CLOUDFLARE);
            scenario.onActivity(activity -> {
                activity.onWebDnsSaved();
                assertProvider(activity, "Cloudflare");
            });
            save(context, WebDnsEditor.Item.QUAD9);
            scenario.onActivity(activity -> {
                activity.onWebDnsSaved();
                assertProvider(activity, "Quad9");
                try {
                    var controller = controlledVisit(activity);
                    field(activity, "controller").set(activity, controller);
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
            save(context, WebDnsEditor.Item.GOOGLE);
            scenario.onActivity(activity -> {
                activity.onWebDnsSaved();
                assertProvider(activity, "Quad9");
                try {
                    var controller = (NymVisitController) field(activity, "controller").get(activity);
                    controller.stop();
                    assertEquals(NymVisitController.State.STOPPING, controller.state());
                    assertProvider(activity, "Quad9");
                    invoke(controller, "finish");
                    assertEquals(NymVisitController.State.STOPPED, controller.state());
                    assertProvider(activity, "Google Public DNS");
                    assertNull(activity.activeNymDns());
                    assertNull(field(activity, "pendingStart").get(activity));
                    assertNull(field(controller, "worker").get(controller));
                    assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
        }
    }

    private static final String ADDRESS = "https://resolver.purl-fixture.org/dns-query";
    private static final String NUMERIC = "11.0.0.82";

    private record OpenEditor(NymVisitActivity activity, NymVisitController controller, Dialog dialog,
                              TextView provider, TextView future, EditText address, EditText ip) {
        void check(int visibility, String draft) {
            assertTrue(dialog.isShowing());
            assertEquals(visibility, provider.getVisibility());
            assertEquals(visibility, future.getVisibility());
            assertSame(address, dialog.findViewById(R.id.web_dns_address));
            assertEquals(draft, address.getText().toString());
            assertEquals(NUMERIC, ip.getText().toString());
            assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
            assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
            try {
                assertSame(controller, field(activity, "controller").get(activity));
                assertNull(field(controller, "worker").get(controller));
                assertNull(field(activity, "pendingStart").get(activity));
                assertNull(field(activity, "initialOpen").get(activity));
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
    }

    private static OpenEditor openEditor(ActivityScenario<NymVisitActivity> scenario) {
        var result = new AtomicReference<OpenEditor>();
        var opened = new AtomicReference<Dialog>();
        var owner = new AtomicReference<NymVisitController>();
        scenario.onActivity(activity -> {
            try {
                owner.set(controlledVisit(activity));
                field(activity, "controller").set(activity, owner.get());
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            opened.set(WebDnsPicker.show(activity, WebDnsEditor.Scope.NYM,
                    activity.activeNymDns(), activity::onWebDnsSaved));
        });
        scenario.onActivity(activity -> {
            var dialog = opened.get();
            var root = dialog.getWindow().getDecorView();
            var provider = StartChoiceChecks.visibleCopy(root, activity.getString(R.string.web_dns_nym, "Quad9"));
            var future = StartChoiceChecks.visibleCopy(root, activity.getString(R.string.web_dns_future));
            assertTrue(dialog.findViewById(R.id.web_dns_advanced).performClick());
            EditText address = dialog.findViewById(R.id.web_dns_address);
            EditText ip = dialog.findViewById(R.id.web_dns_ip);
            address.setText(ADDRESS);
            ip.setText(NUMERIC);
            result.set(new OpenEditor(activity, owner.get(), dialog, provider, future, address, ip));
        });
        return result.get();
    }

    @Test public void foregroundRouteLossKeepsDraftFocusAndFieldErrorUntilAndAfterRetirement() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var record = new WebDnsTestRecord(context);
             var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, DESTINATION))) {
            var editor = openEditor(scenario);
            String invalid = ADDRESS + "?invalid";
            scenario.onActivity(activity -> {
                editor.address.requestFocus();
                assertTrue(editor.address.hasFocus());
                editor.address.setText(invalid);
                editor.address.setSelection(6);
                assertTrue(editor.dialog.findViewById(R.id.web_dns_save).performClick());
                TextView error = editor.dialog.findViewById(R.id.web_dns_address_error);
                assertEquals(View.VISIBLE, error.getVisibility());
                invoke(editor.controller, "connectionLost");
                assertEquals(NymVisitController.Failure.ROUTE_LOST, editor.controller.failure());
                assertEquals(NymVisitController.State.STOPPING, editor.controller.state());
                editor.check(View.VISIBLE, invalid);
                invoke(editor.controller, "finish");
                assertEquals(NymVisitController.State.STOPPED, editor.controller.state());
                editor.check(View.GONE, invalid);
            });
            scenario.onActivity(activity -> {
                editor.check(View.GONE, invalid);
                TextView error = editor.dialog.findViewById(R.id.web_dns_address_error);
                assertTrue(editor.address.hasFocus());
                assertEquals(6, editor.address.getSelectionStart());
                assertEquals(View.VISIBLE, error.getVisibility());
                assertEquals(activity.getString(R.string.web_dns_query_error), error.getText().toString());
                assertTrue(editor.address.createAccessibilityNodeInfo().isContentInvalid());
                editor.dialog.cancel();
            });
            assertEquals(WebDnsEditor.Item.DEFAULTS, new WebDnsEditor(context, WebDnsEditor.Scope.NYM).selected());
        }
    }

    @Test public void failedSaveAcrossBackgroundRetirementKeepsOneEditableDraftWithoutReplay() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var record = new WebDnsTestRecord(context);
             var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, DESTINATION))) {
            var editor = openEditor(scenario);
            var staging = context.getNoBackupFilesDir().toPath().resolve("nym-dns-v1.pending");
            synchronized (WebDnsPreferences.class) {
                Files.createDirectory(staging);
                scenario.onActivity(activity -> {
                    var save = editor.dialog.findViewById(R.id.web_dns_save);
                    assertTrue(save.performClick());
                    assertFalse(save.isEnabled());
                    editor.check(View.VISIBLE, ADDRESS);
                });
                scenario.moveToState(Lifecycle.State.CREATED);
                BoundedActivityAction.onMain(() -> {
                    assertEquals(NymVisitController.State.STOPPING, editor.controller.state());
                    editor.check(View.VISIBLE, ADDRESS);
                    invoke(editor.controller, "finish");
                    assertEquals(NymVisitController.State.STOPPED, editor.controller.state());
                    editor.check(View.GONE, ADDRESS);
                    assertFalse(editor.dialog.findViewById(R.id.web_dns_save).isEnabled());
                }, 5000);
            }
            // Observe the failed original operation while the owner is still stopped.
            var outcome = new AtomicReference<Object>();
            long deadline = SystemClock.elapsedRealtime() + 5000;
            do {
                BoundedActivityAction.onMain(() -> {
                    var state = new ViewModelProvider(editor.activity).get(WebDnsPicker.SaveState.class);
                    try {
                        var pending = field(state, "pending").get(state);
                        assertNotNull(pending);
                        outcome.set(field(pending, "result").get(pending));
                        assertFalse(editor.dialog.findViewById(R.id.web_dns_save).isEnabled());
                    } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                }, 5000);
                if (outcome.get() != null) break;
                SystemClock.sleep(10);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals(WebDnsEditor.Status.FAILED, outcome.get());
            assertFalse("The original writer must have retired staging", Files.exists(staging));
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(activity -> {
                assertSame(editor.activity, activity);
                editor.check(View.GONE, ADDRESS);
                var errors = new java.util.ArrayList<View>();
                editor.dialog.getWindow().getDecorView().findViewsWithText(errors, activity.getString(R.string.web_dns_failed),
                        View.FIND_VIEWS_WITH_TEXT);
                assertEquals(1, errors.size());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE, errors.get(0).getAccessibilityLiveRegion());
                assertTrue(editor.dialog.findViewById(R.id.web_dns_save).isEnabled());
                assertTrue(editor.address.isEnabled());
                assertTrue(editor.ip.isEnabled());
                editor.address.setText(ADDRESS + "/corrected");
                editor.check(View.GONE, ADDRESS + "/corrected");
                editor.dialog.cancel();
            });
            assertEquals(WebDnsEditor.Item.DEFAULTS, new WebDnsEditor(context, WebDnsEditor.Scope.NYM).selected());
        }
    }

    private static void save(Context context, WebDnsEditor.Item item) {
        assertEquals(WebDnsEditor.Status.READY, new WebDnsEditor(context, WebDnsEditor.Scope.NYM).save(item, "", ""));
    }

    private static NymVisitController controlledVisit(NymVisitActivity activity) throws ReflectiveOperationException {
        var policy = NymRequesterPolicy.PRODUCTION;
        var qualification = policy.authorize(policy.select(NymRequesterPolicy.Resolver.QUAD9_SECURE),
                SystemClock::elapsedRealtime);
        assertNotNull(qualification);
        var constructor = NymVisitController.class.getDeclaredConstructor(Context.class,
                NativeFormProxyCoordinator.class, ConnectivityManager.class, Network.class,
                NymRequesterPolicy.Qualification.class, String.class, String.class, Runnable.class);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(activity.getApplicationContext(), NativeFormProxyCoordinator.getInstance(),
                null, null, qualification, DESTINATION, null, (Runnable) () -> invoke(activity, "changed"));
        field(controller, "availability").set(controller, (NativeFormProxyCoordinator.Observation) () -> {});
        // No service or route admission. The controller supplies only its fixed confirmation and Stop callbacks.
        field(controller, "state").set(controller, NymVisitController.State.WORKER_READY);
        return controller;
    }

    private static void assertProvider(NymVisitActivity activity, String provider) {
        assertEquals(provider, activity.nymResolverSummary());
        ViewGroup card = (ViewGroup) activity.findViewById(R.id.nym_network_connection).getParent();
        var values = new java.util.ArrayList<View>();
        card.findViewsWithText(values, provider, View.FIND_VIEWS_WITH_TEXT);
        assertTrue(values.stream().anyMatch(v -> v instanceof TextView text && provider.contentEquals(text.getText())));
    }

    private static java.lang.reflect.Field field(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void invoke(Object owner, String name) {
        try {
            var method = owner.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(owner);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
