package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.StartChoiceChecks;
import crypto.crab.app.purl.i2p.I2pController;
import crypto.crab.app.purl.i2p.I2pBrowsingDeviceTest;
import crypto.crab.app.purl.i2p.I2pVisitActivity;
import crypto.crab.app.purl.tor.TorActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Actual shared launch receipts/local entry only. No fake ready route or router Start. */
@RunWith(AndroidJUnit4.class)
public final class ArchiveChildGrantDeviceTest {
    private static final String URL = "http://demo.i2p/a?q=1#section";
    @Before public void recordActualCell() throws Exception {
        android.util.Log.i("P053ArchiveGrantCell", "sdk=" + android.os.Build.VERSION.SDK_INT
                + ",abi=" + android.os.Build.SUPPORTED_ABIS[0] + ",is64Bit=" + android.os.Process.is64Bit()
                + ",page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + ",hardware=" + android.os.Build.HARDWARE);
    }
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private Intent mint() throws IOException { return ArchiveOnlineActivity.intent(context(), URL, NativeRouteIdentity.Policy.I2P_ONLY, null); }

    @Test public void actualI2pGrantIsExactAndSingleUse() throws Exception {
        main(() -> {
            final var intent = mint();
            assertEquals(I2pVisitActivity.class.getName(), intent.getComponent().getClassName());
            final var entry = ArchiveOnlineActivity.consumeI2pEntry(intent); assertNotNull(entry);
            assertTrue(entry.matches(intent));
            assertFalse(entry.matches(new Intent(intent).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL + "changed")));
            assertFalse(entry.matches(new Intent(intent).setClass(context(), ArchiveOnlineActivity.class)));
            assertNull(ArchiveOnlineActivity.consumeI2pEntry(intent)); return null;
        });
    }
    @Test public void tamperedDestinationOrTargetConsumesWithoutGrantingEntry() throws Exception {
        main(() -> {
            for (int variation = 0; variation < 2; variation++) {
                final var original = mint();
                try {
                    final var altered = new Intent(original);
                    if (variation == 0) altered.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://other.i2p/");
                    else altered.setClass(context(), ArchiveOnlineActivity.class);
                    assertNull(ArchiveOnlineActivity.consumeI2pEntry(altered));
                    assertNull(ArchiveOnlineActivity.consumeI2pEntry(original));
                } finally { ArchiveOnlineActivity.revoke(original); }
            }
            return null;
        });
    }
    @Test public void wrongPolicyRevocationAndControlledExpiryRefuseEntry() throws Exception {
        main(() -> {
            final var direct = ArchiveOnlineActivity.intent(context(), "https://example.com/", false, null);
            try { assertNull(ArchiveOnlineActivity.consumeI2pEntry(direct)); }
            finally { ArchiveOnlineActivity.revoke(direct); }
            final var revoked = mint(); ArchiveOnlineActivity.revoke(revoked);
            assertNull(ArchiveOnlineActivity.consumeI2pEntry(revoked));
            final var expired = mint();
            try {
                final var map = grants();
                final String token = expired.getStringExtra(key("RECEIPT"));
                final Object original = map.get(token); assertNotNull(original);
                final var deadline = original.getClass().getDeclaredField("expires"); deadline.setAccessible(true);
                deadline.setLong(original, SystemClock.uptimeMillis() - 1);
                assertNull(ArchiveOnlineActivity.consumeI2pEntry(expired));
                assertFalse(grants().containsKey(token));
            } finally { ArchiveOnlineActivity.revoke(expired); }
            assertThrows(IOException.class, () -> ArchiveOnlineActivity.intent(context(), URL, true, null));
            return null;
        });
    }
    @Test public void sharedCapacityRefusesBothI2pAndDirectWithoutAnotherQueue() throws Exception {
        main(() -> {
            final var held = new ArrayList<Intent>();
            final int previous = grants().size();
            assertTrue(previous < 16);
            try {
                for (int i = previous; i < 16; i++) held.add(mint());
                assertThrows(IOException.class, this::mint);
                assertThrows(IOException.class, () -> ArchiveOnlineActivity.intent(context(), "https://example.com/", false, null));
            } finally { for (final var intent : held) ArchiveOnlineActivity.revoke(intent); }
            assertEquals(previous, grants().size()); return null;
        });
    }
    @Test public void actualEntryRetainsTicketThroughRecreationButStartsNothingAndConsentCanCancel() throws Exception {
        checkEntry(true);
    }
    @Test public void readableChildRetainsExactTicketAndCannotBypassMissingMapping() throws Exception {
        checkEntry(false);
    }
    private void checkEntry(boolean full) throws Exception {
        if (!full) I2pBrowsingDeviceTest.requireUnmapped("demo.i2p");
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context()), oldTor = SharedPreferencesUtils.isAppUseTor(context());
        final boolean nativeTor = TorActivity.isServiceRunning(context(), org.torproject.jni.TorService.class);
        final Object previous = main(() -> field(controller(), "active"));
        SharedPreferencesUtils.setAppUseJavascript(context(), false); SharedPreferencesUtils.setAppUseTor(context(), true);
        final var intent = full ? main(() -> ArchiveOnlineActivity.intent(context(),
                "http://" + "a".repeat(52) + ".b32.i2p/a?q=1#section", NativeRouteIdentity.Policy.I2P_ONLY, null)) : main(this::mint);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(intent);
             final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, full ? R.string.i2p_visit_start : R.string.i2p_address_add);
            final var entry = new java.util.concurrent.atomic.AtomicReference<Object>();
            BoundedActivityAction.onActivity(scenario, activity -> { assertLocalEntry(activity, previous); entry.set(field(activity, "archiveEntry")); assertNotNull(entry.get()); });
            scenario.recreate();
            I2pBrowsingDeviceTest.awaitAction(scenario, full ? R.string.i2p_visit_start : R.string.i2p_address_add);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertLocalEntry(activity, previous); assertSame(entry.get(), field(activity, "archiveEntry"));
                final TextView start = activity.findViewById(R.id.i2p_visit_start);
                if (!full) {
                    assertEquals(activity.getString(R.string.i2p_address_add), start.getText().toString());
                    assertNull(field(activity, "confirmation"));
                    assertEquals(activity.getString(R.string.i2p_address_missing),
                            activity.<TextView>findViewById(R.id.viewer_route_reason).getText().toString());
                    return;
                }
                assertTrue(start.performClick());
            });
            if (full) I2pBrowsingDeviceTest.awaitConfirmation(scenario);
            if (full) BoundedActivityAction.onActivity(scenario, activity -> {
                final var confirmation = (AlertDialog) field(activity, "confirmation"); assertNotNull(confirmation);
                StartChoiceChecks.plain(confirmation, R.string.i2p_visit_start_confirm);
                confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
                assertLocalEntry(activity, previous);
            });
            assertEquals(nativeTor, TorActivity.isServiceRunning(context(), org.torproject.jni.TorService.class));
        } finally {
            main(() -> { ArchiveOnlineActivity.revoke(intent); return null; });
            SharedPreferencesUtils.setAppUseJavascript(context(), oldJs); SharedPreferencesUtils.setAppUseTor(context(), oldTor);
        }
    }
    @Test public void changedIntentCannotStartEvenWithTheRetainedEntryObject() throws Exception {
        I2pBrowsingDeviceTest.requireUnmapped("demo.i2p");
        final boolean oldJs = SharedPreferencesUtils.isAppUseJavascript(context()); SharedPreferencesUtils.setAppUseJavascript(context(), false);
        final Object previous = main(() -> field(controller(), "active")); final var intent = main(this::mint);
        try (final ActivityScenario<I2pVisitActivity> scenario = ActivityScenario.launch(intent);
             final var finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            I2pBrowsingDeviceTest.awaitAction(scenario, R.string.i2p_address_add);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertLocalEntry(activity, previous);
                activity.setIntent(new Intent(intent).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, "http://other.i2p/"));
                assertFalse((Boolean) invoke(activity, "initialEntryAllowed"));
                assertTrue(activity.findViewById(R.id.i2p_visit_start).performClick());
                assertNull(field(activity, "confirmation")); assertSame(previous, field(controller(), "active"));
                activity.setIntent(intent);
            });
        } finally { SharedPreferencesUtils.setAppUseJavascript(context(), oldJs); main(() -> { ArchiveOnlineActivity.revoke(intent); return null; }); }
    }
    @Test public void revokedActualActivityEntryFinishesWithoutPreparationOrRequest() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final Object previous = main(() -> field(controller(), "active")); final Intent intent = main(this::mint);
        main(() -> { ArchiveOnlineActivity.revoke(intent); return null; });
        final var monitor = instrumentation.addMonitor(I2pVisitActivity.class.getName(), null, false);
        Activity child = null;
        try {
            context().startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            child = instrumentation.waitForMonitorWithTimeout(monitor, 10000); assertNotNull("Actual revoked child was created", child);
            final Activity original = child;
            main(() -> {
                assertTrue(original.isFinishing() || original.isDestroyed());
                assertFalse((Boolean) field(original, "entryAdmitted"));
                assertNull(field(original, "archiveEntry")); assertNull(field(original, "preparation"));
                assertSame(previous, field(controller(), "active"));
                assertEquals("0", ((TextView) original.findViewById(R.id.request_counter_value)).getText().toString());
                return null;
            });
        } finally {
            final Activity original = child;
            if (original != null) main(() -> { if (!original.isDestroyed()) original.finish(); return null; });
            instrumentation.removeMonitor(monitor);
        }
    }
    private static void assertLocalEntry(I2pVisitActivity activity, Object previous) {
        assertTrue((Boolean) field(activity, "entryAdmitted"));
        assertFalse("The I2P specialization grants no initial navigation", (Boolean) invoke(activity, "initialNavigationAllowed"));
        try {
            final var automatic = WebActivity.class.getDeclaredMethod("loadInitialPageIfReady");
            automatic.setAccessible(true); automatic.invoke(activity);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        assertNull(field(activity, "preparation")); assertSame(previous, field(controller(), "active"));
        assertFalse(activity.findViewById(R.id.i2p_visit_load).isEnabled());
        final WebView view = activity.findViewById(R.id.activity_web_view);
        assertFalse(view.getSettings().getJavaScriptEnabled()); assertTrue(view.getSettings().getBlockNetworkLoads());
        assertEquals("0", ((TextView) activity.findViewById(R.id.request_counter_value)).getText().toString());
    }
    private static String key(String name) { return (String) field(ArchiveOnlineActivity.class, name); }
    private static Object controller() {
        try { final var method = I2pController.class.getDeclaredMethod("get"); method.setAccessible(true); return method.invoke(null); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    @SuppressWarnings("unchecked") private static Map<String,Object> grants() { return (Map<String,Object>) field(ArchiveOnlineActivity.class, "grants"); }
    private static Object field(Object owner, String name) {
        for (Class<?> type = owner instanceof Class<?> value ? value : owner.getClass(); type != null; type = type.getSuperclass()) {
            try { final var field = type.getDeclaredField(name); field.setAccessible(true); return field.get(owner instanceof Class<?> ? null : owner); }
            catch (NoSuchFieldException absent) { } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        }
        throw new AssertionError("Missing field " + name);
    }
    private static Object invoke(Object owner, String name) {
        try { final var method = I2pVisitActivity.class.getDeclaredMethod(name); method.setAccessible(true); return method.invoke(owner); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static <T> T main(Callable<T> action) throws Exception {
        final var task = new FutureTask<T>(action); final var handler = new Handler(Looper.getMainLooper());
        assertTrue(handler.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (ExecutionException failure) {
            if (failure.getCause() instanceof Error error) throw error;
            if (failure.getCause() instanceof Exception error) throw error;
            throw new AssertionError(failure.getCause());
        } finally { task.cancel(false); handler.removeCallbacks(task); }
    }
}
