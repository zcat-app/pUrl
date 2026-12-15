package crypto.crab.app.purl.nym;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.R;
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
