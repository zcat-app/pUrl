package crypto.crab.app.purl.nym;

import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.os.FileObserver;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.WebDnsPicker;
import crypto.crab.app.purl.ui.WebDnsTestRecord;
import crypto.crab.app.purl.utils.RequestUtils;

import static org.junit.Assert.*;

/** Offline, release-only. Open the production confirmation and cancel it without accepting Start. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class NymDnsStartChoiceTest {
    private static final String DESTINATION = "https://site.purl-fixture.org/";

    @Test public void changedProviderRequiresFreshConfirmationAndCancelDiscardsStart() throws Exception {
        exercise(false);
    }

    @Test public void rotationDuringSaveRestoresOnlyPickerUntilFreshStart() throws Exception {
        exercise(true);
    }

    private void exercise(boolean rotate) throws Exception {
        Assume.assumeTrue("Explicit offline Start choice check required", "true".equals(
                InstrumentationRegistry.getArguments().getString("purlNymDnsStartChoice")));
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        var moves = new AtomicInteger();
        var observer = new FileObserver(context.getNoBackupFilesDir(), FileObserver.MOVED_TO) {
            @Override public void onEvent(int event, String path) {
                if ((event & MOVED_TO) != 0 && "nym-dns-v1".equals(path)) moves.incrementAndGet();
            }
        };
        try (var record = new WebDnsTestRecord(context)) {
            var store = WebDnsPreferences.from(context);
            assertEquals(WebDnsPreferences.Result.SAVED, store.save(store.read(), WebDnsPreferences.Choice.defaults(null)));
            try (var scenario = ActivityScenario.<NymVisitActivity>launch(RequestUtils.nymViewerIntent(context, DESTINATION));
                 var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                openStart(scenario);
                var original = new AtomicReference<AlertDialog>();
                scenario.onActivity(activity -> {
                    var dialog = checkConfirmation(activity, "dns.quad9.net");
                    original.set(dialog);
                    assertTrue(StartChoiceChecks.visibleCopy(dialog, activity.getString(R.string.web_dns_change)).performClick());
                });
                await(scenario, a -> picker() != null && picker().hasWindowFocus(), "Change opened the picker");
                observer.startWatching();
                synchronized (WebDnsPreferences.class) {
                    var operation = new AtomicReference<Object>();
                    var first = new AtomicReference<View>();
                    var owner = new AtomicReference<NymVisitActivity>();
                    var orientation = new AtomicInteger();
                    scenario.onActivity(activity -> {
                        owner.set(activity);
                        first.set(picker());
                        var option = googleRow(first.get());
                        assertTrue(option.isEnabled());
                        assertTrue(option.performClick());
                        assertTrue(option.createAccessibilityNodeInfo().isChecked());
                        var save = first.get().findViewById(R.id.web_dns_save);
                        assertTrue(save.performClick());
                        assertFalse(save.isEnabled());
                        operation.set(pendingSave(activity));
                        assertNotNull(operation.get());
                        assertSame(original.get(), confirmation(activity));
                        assertIdle(activity);
                        if (rotate) {
                            boolean portrait = activity.getResources().getConfiguration().orientation
                                    == Configuration.ORIENTATION_PORTRAIT;
                            orientation.set(portrait ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT);
                            activity.setRequestedOrientation(portrait ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                        }
                    });
                    if (rotate) {
                        awaitReplacement(first.get());
                        scenario.onActivity(activity -> {
                            assertNotSame(owner.get(), activity);
                            assertEquals(orientation.get(), activity.getResources().getConfiguration().orientation);
                            assertFalse(original.get().isShowing());
                            assertSame(operation.get(), pendingSave(activity));
                            assertNoDecision(activity);
                            assertFalse(picker().findViewById(R.id.web_dns_save).isEnabled());
                            assertTrue(googleRow(picker()).createAccessibilityNodeInfo().isChecked());
                        });
                    }
                    assertEquals(0, moves.get());
                }
                await(scenario, a -> pendingSave(a) == null && picker() == null && moves.get() > 0,
                        "One provider Save delivered");
                if (rotate) {
                    scenario.onActivity(activity -> {
                        assertNoDecision(activity);
                        assertEquals("Google Public DNS", activity.nymResolverSummary());
                    });
                    openStart(scenario);
                }
                await(scenario, a -> confirmation(a) != original.get() && StartChoiceChecks.ready(confirmation(a)),
                        "Fresh confirmation for the changed provider");
                scenario.onActivity(activity -> {
                    assertFalse(original.get().isShowing());
                    var replacement = checkConfirmation(activity, "dns.google");
                    assertTrue(replacement.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
                });
                await(scenario, a -> confirmation(a) == null && field(a, "pendingStart") == null,
                        "Cancel discarded the Start decision");
                scenario.onActivity(NymDnsStartChoiceTest::assertNoDecision);
                assertEquals(NymRequesterPolicy.Provider.GOOGLE_PUBLIC, store.read().provider());
                assertEquals(1, moves.get());
            } finally { observer.stopWatching(); }
        }
    }

    private static void openStart(ActivityScenario<NymVisitActivity> scenario) {
        await(scenario, activity -> {
            View start = activity.findViewById(R.id.nym_visit_start);
            return activity.hasWindowFocus() && start.isShown() && start.isEnabled();
        }, "Start is available under ordinary release admission");
        scenario.onActivity(activity -> {
            assertNoDecision(activity);
            assertTrue(activity.findViewById(R.id.nym_visit_start).performClick());
        });
        await(scenario, a -> StartChoiceChecks.ready(confirmation(a)), "Start confirmation");
    }

    private static AlertDialog checkConfirmation(NymVisitActivity activity, String host) {
        var dialog = confirmation(activity);
        assertTrue(StartChoiceChecks.ready(dialog));
        assertEquals(DESTINATION, dialog.<TextView>findViewById(R.id.nym_start_destination).getText().toString());
        assertEquals(activity.getString(R.string.start_resolver, host),
                dialog.<TextView>findViewById(R.id.nym_start_disclosure).getText().toString());
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        assertNotNull(field(activity, "pendingStart"));
        assertIdle(activity);
        return dialog;
    }

    private static void assertNoDecision(NymVisitActivity activity) {
        assertNull(confirmation(activity));
        assertNull(field(activity, "pendingStart"));
        assertIdle(activity);
    }

    private static void assertIdle(NymVisitActivity activity) {
        assertNull(field(activity, "controller"));
        assertNull(field(activity, "initialOpen"));
        assertEquals("0", activity.<TextView>findViewById(R.id.request_counter_value).getText().toString());
        assertFalse(activity.findViewById(R.id.nym_visit_load).isEnabled());
        WebView view = activity.findViewById(R.id.activity_web_view);
        if (view != null) {
            assertNull(view.getUrl());
            assertTrue(view.getSettings().getBlockNetworkLoads());
        }
    }

    private static View googleRow(View root) {
        View option = StartChoiceChecks.visibleCopy(root, root.getContext().getString(R.string.web_dns_google));
        while (!option.isClickable() && option.getParent() instanceof View parent) option = parent;
        assertTrue(option.createAccessibilityNodeInfo().isCheckable());
        return option;
    }

    private static View picker() {
        View found = null;
        for (var window : WindowInspector.getGlobalWindowViews()) {
            if (!window.isAttachedToWindow() || window.findViewById(R.id.web_dns_save) == null) continue;
            assertNull("Only one DNS picker may own the Save", found);
            found = window;
        }
        return found;
    }

    private static Object pendingSave(NymVisitActivity activity) {
        return field(new ViewModelProvider(activity).get(WebDnsPicker.SaveState.class), "pending");
    }

    private static AlertDialog confirmation(NymVisitActivity activity) {
        return (AlertDialog) field(activity, "confirmation");
    }

    private static Object field(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void awaitReplacement(View original) {
        long end = SystemClock.elapsedRealtime() + 15000;
        var ready = new AtomicBoolean();
        do {
            // The old Activity may already be gone before the new one reaches RESUMED.
            BoundedActivityAction.onMain(() -> ready.set(!original.isAttachedToWindow()
                    && picker() != null && picker().hasWindowFocus()), 5000);
            if (ready.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < end);
        fail("No replacement picker after physical orientation change");
    }

    private static void await(ActivityScenario<NymVisitActivity> scenario,
                              Predicate<NymVisitActivity> condition, String reason) {
        var ready = new AtomicBoolean();
        long end = SystemClock.elapsedRealtime() + 20000;
        do {
            BoundedActivityAction.onActivity(scenario, activity -> ready.set(condition.test(activity)));
            if (ready.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < end);
        fail(reason);
    }
}
