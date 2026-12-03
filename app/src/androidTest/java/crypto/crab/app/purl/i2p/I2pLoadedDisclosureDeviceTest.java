package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

/** Opt-in owned guest. The real I2P owner controls admission, notices and retirement.
 * The document response is local and only the parent's deadline observation uses a test clock.
 */
@IsolatedTorProbe
public final class I2pLoadedDisclosureDeviceTest {
    private static final String URL = "http://udhdrtrcetjm5sxzskjyr5ztpeszydbh4dpl3pl4utgqqw2v4jna.b32.i2p/purl-owned-warning-proof";
    private static final String TITLE = "I2P loaded disclosure fixture";

    @Test public void actualLoadedOwnerUpdatesNoticesAndRetiresWithoutReplay() throws Exception {
        assertEquals("36", InstrumentationRegistry.getArguments().getString("purlExpectedSdk"));
        assertEquals("true", InstrumentationRegistry.getArguments().getString("purlI2pLoadedDisclosure"));
        assertEquals(36, android.os.Build.VERSION.SDK_INT);
        I2pRunAdmission.requireAvailable();
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var routerKey = context.getNoBackupFilesDir().toPath().resolve("i2p-router-v1/router.keys.dat");
        final boolean previousScripts = SharedPreferencesUtils.isAppUseJavascript(context);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        final var original = new AtomicReference<I2pController.Preparation>();
        final var previousOwner = I2pLifetimeDeviceTest.main(() -> (I2pController.Preparation)
                I2pBrowsingDeviceTest.field(I2pController.get(), "active"));
        assertTrue(previousOwner == null || I2pLifetimeDeviceTest.main(() ->
                previousOwner.owner.snapshot().retirement == I2pGenerationOwner.Retirement.COMPLETE));
        final var route = new AtomicReference<I2pController.RendererRoute>();
        final var requests = new AtomicInteger();
        try (final var naming = AndroidI2pNamingFiles.open(context)) {
            final var accepted = naming.refresh();
            if (accepted.status == I2pNamingStore.Status.NEVER_INITIALIZED) {
                assertEquals(I2pNamingStore.CommitStatus.COMMITTED,
                        naming.commitAccepted(naming.prepare(accepted, List.of())).status);
            } else assertEquals(I2pNamingStore.Status.PRESENT, accepted.status);
        }
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(new Intent(context, I2pVisitActivity.class)
                .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL));
             final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, a -> a.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            I2pBrowsingDeviceTest.await(scenario, a -> I2pController.get().startRefusal(a,
                    I2pVisitDestination.parse(URL)) == I2pController.StartRefusal.NONE, 15000, "Owned foreground I2P admission");
            I2pBrowsingDeviceTest.start(scenario, !Files.exists(routerKey));
            I2pBrowsingDeviceTest.awaitReady(scenario, 8 * 60 * 1000L);
            BoundedActivityAction.onActivity(scenario, a -> {
                original.set(I2pBrowsingDeviceTest.preparation(a));
                final WebView view = a.findViewById(R.id.activity_web_view);
                route.set(a.i2pRendererRoute(view));
                assertNotNull(route.get());
                assertTrue(route.get().isCurrent());
                assertFalse(view.getSettings().getJavaScriptEnabled());
                assertEquals("Start does not load", "0", ((TextView) a.findViewById(R.id.request_counter_value)).getText().toString());
                try {
                    assign(route.get(), "client", route.get().client().newBuilder().addInterceptor(chain -> {
                        if (!chain.request().url().toString().equals(URL) || !"GET".equals(chain.request().method()))
                            throw new IOException("Unexpected I2P verification fixture request");
                        requests.incrementAndGet();
                        return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                                .code(200).message("OK").header("Content-Type", "text/html")
                                .body(ResponseBody.create(MediaType.parse("text/html"), "<!doctype html><title>" + TITLE
                                        + "</title><link rel='icon' href='data:,'><p>Owned page</p>")).build();
                    }).build());
                } catch (IOException failure) { throw new AssertionError(failure); }
                assertTrue(a.findViewById(R.id.i2p_visit_load).performClick());
            });
            I2pBrowsingDeviceTest.await(scenario, a -> {
                final WebView view = a.findViewById(R.id.activity_web_view);
                return view != null && TITLE.equals(view.getTitle())
                        && !a.findViewById(R.id.viewer_notices).isShown() && route.get().isCurrent();
            }, 20000, "Explicit I2P Load in the real renderer and collapsed notices");
            assertEquals(1, requests.get());
            enableForms(scenario);
            final var staleDisable = new AtomicReference<View>();
            BoundedActivityAction.onActivity(scenario, a -> {
                final View forms = preview(a, R.id.i2p_connection_forms_notice);
                assertTrue(forms.isShown() && forms.performClick());
                final var dialog = disclosure(forms);
                final TextView message = dialog.findViewById(R.id.viewer_notice_details_text);
                assertEquals(a.getString(R.string.native_forms_enabled), message.getText().toString());
                assertTrue(clickLabeled(dialog, a.getString(R.string.native_forms_javascript)));
                final var explanation = (AlertDialog) I2pBrowsingDeviceTest.field(a, "nativeScriptDialog");
                assertTrue(explanation != null && explanation.isShowing());
                explanation.dismiss();
                final View disable = formsAction(a);
                assertEquals(R.string.native_forms_disable, a.formsActionLabel());
                staleDisable.set(disable);
                assertTrue(disable.isShown() && disable.performClick());
                assertFalse((Boolean) I2pBrowsingDeviceTest.field(a, "nativeFormsConsent"));
            });
            I2pBrowsingDeviceTest.await(scenario, a -> !a.findViewById(R.id.i2p_connection_forms_notice).isShown(),
                    8000, "Disable removes the loaded Forms warning");
            assertEquals("Forms disclosures and Disable never replay", 1, requests.get());
            enableForms(scenario);

            final var simulatedTime = new AtomicLong();
            I2pLifetimeDeviceTest.main(() -> {
                final var owner = original.get().owner;
                final var current = owner.snapshot();
                assertNotNull(current.firstReady);
                final long expiry = I2pPreparationProtocol.firstReadyAt(current.firstReady) + 30 * 60 * 1000L;
                simulatedTime.set(expiry - 270000L);
                assertTrue(simulatedTime.get() >= SystemClock.elapsedRealtime());
                assign(I2pBrowsingDeviceTest.field(owner, "deadlines"), "elapsedRealtimeMs",
                        (LongSupplier) simulatedTime::get);
                return null;
            });
            I2pBrowsingDeviceTest.await(scenario, a -> timerText(a, R.string.i2p_visit_five_minutes)
                    && preview(a, R.id.i2p_visit_limit_panel).isShown(), 8000, "Five-minute notice from exact loaded owner");
            final var timer = new AtomicReference<AlertDialog>();
            BoundedActivityAction.onActivity(scenario, a -> {
                final View warning = preview(a, R.id.i2p_visit_limit_panel);
                assertTrue(warning.performClick());
                timer.set(disclosure(warning));
                assertNotNull(timer.get());
                assertEquals(a.getString(R.string.i2p_visit_five_minutes), modalText(timer.get()));
                simulatedTime.addAndGet(235000L);
            });
            I2pBrowsingDeviceTest.await(scenario, a -> timerText(a, R.string.i2p_visit_one_minute)
                    && timer.get().isShowing() && a.getString(R.string.i2p_visit_one_minute).equals(modalText(timer.get())),
                    8000, "Original open disclosure receives the one-minute owner update");
            BoundedActivityAction.onActivity(scenario, a -> {
                assertSame(original.get(), I2pBrowsingDeviceTest.preparation(a));
                assertTrue(route.get().isCurrent());
                // Deliver the existing Stop action while the warning is open,
                // to check owner withdrawal independently of modal navigation.
                a.stopI2pFromSheet();
            });
            I2pBrowsingDeviceTest.awaitRetired(scenario);
            BoundedActivityAction.onActivity(scenario, a -> {
                assertFalse("Stop closes the open timer", timer.get().isShowing());
                assertFalse("Stop removes the timer", a.findViewById(R.id.i2p_visit_limit_panel).isShown());
                assertFalse("The loaded warning row is withdrawn", a.findViewById(R.id.viewer_active_warnings).isShown());
                assertFalse("The loaded Options button is withdrawn", a.findViewById(R.id.i2p_loaded_options).isShown());
                assertFalse("The stopped view offers no Forms or script action", a.formsActionEnabled());
                assertFalse(a.findViewById(R.id.i2p_connection_forms_script).isShown());
                final TextView inactiveForms = a.findViewById(R.id.i2p_connection_forms_limits);
                assertEquals(a.getString(R.string.native_forms_fact_inspection) + " "
                        + a.getString(R.string.native_forms_fact_rules), inactiveForms.getText().toString());
                assertFalse("The original route is no longer current", route.get().isCurrent());
                assertFalse(a.findViewById(R.id.i2p_visit_load).isEnabled());
                assertTrue(a.findViewById(R.id.i2p_visit_start).isEnabled());
                assertNull(staleDisable.get().getWindowToken());
                staleDisable.get().performClick();
                assertNull(I2pBrowsingDeviceTest.field(a, "nativeFormsDialog"));
            });
            assertEquals(I2pGenerationOwner.Cause.STOP, original.get().owner.snapshot().cause);
            assertEquals("Owner withdrawal and stale action never replay", 1, requests.get());
            android.util.Log.i("PurlI2pLoadedVerification", "five-to-one-open,forms-enable-action-disable,original-stop-retired,one-get");
        } finally {
            try {
                I2pLifetimeDeviceTest.awaitControllerRetirement(previousOwner);
            } finally {
                SharedPreferencesUtils.setAppUseJavascript(context, previousScripts);
            }
        }
    }

    private static void enableForms(ActivityScenario<I2pVisitActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, a -> {
            assertEquals(R.string.native_forms_enable, a.formsActionLabel());
            assertTrue(formsAction(a).performClick());
            final var confirmation = (AlertDialog) I2pBrowsingDeviceTest.field(a, "nativeFormsDialog");
            assertTrue(confirmation != null && confirmation.isShowing());
            assertTrue(confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
        });
        I2pBrowsingDeviceTest.await(scenario, a -> a.formsActionLabel() == R.string.native_forms_disable
                && preview(a, R.id.i2p_connection_forms_notice).isShown(), 8000, "Consent opens loaded Forms limitation");
    }

    private static View formsAction(I2pVisitActivity activity) {
        final View options = activity.findViewById(R.id.i2p_loaded_options);
        assertTrue(options.isShown() && options.performClick());
        final var sheets = I2pBrowsingDeviceTest.field(activity, "sheets");
        final var dialog = (android.app.Dialog) I2pBrowsingDeviceTest.field(sheets, "dialog");
        assertTrue(dialog.findViewById(R.id.i2p_connection_scripts).performClick());
        final View action = dialog.findViewById(R.id.i2p_connection_forms_action);
        assertNotNull(action);
        assertTrue(action.isShown() && action.isEnabled());
        return action;
    }

    private static boolean timerText(I2pVisitActivity activity, int notice) {
        final TextView text = activity.findViewById(R.id.i2p_visit_notice);
        return activity.getString(notice).contentEquals(text.getText());
    }

    private static View preview(I2pVisitActivity activity, int sourceId) {
        final View source = activity.findViewById(sourceId);
        if (!(source.getParent() instanceof ViewGroup card) || card.getChildCount() != 2) return source;
        return card.getChildAt(1);
    }

    private static AlertDialog disclosure(View preview) {
        return (AlertDialog) I2pBrowsingDeviceTest.field(preview, "details");
    }

    private static String modalText(AlertDialog dialog) {
        return ((TextView) dialog.findViewById(R.id.viewer_notice_details_text)).getText().toString();
    }

    private static boolean clickLabeled(AlertDialog dialog, String label) {
        final var matches = new ArrayList<View>();
        dialog.getWindow().getDecorView().findViewsWithText(matches, label, View.FIND_VIEWS_WITH_TEXT);
        return matches.stream().filter(view -> view instanceof TextView text && label.contentEquals(text.getText())
                && view.isShown() && view.isEnabled() && view.isClickable()).findFirst().orElseThrow().performClick();
    }

    private static void assign(Object owner, String name, Object value) {
        try {
            final var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(owner, value);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(name, failure); }
    }
}
