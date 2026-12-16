package crypto.crab.app.purl.ui;

import android.app.Dialog;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsEditor;
import crypto.crab.app.purl.nym.WebDnsPreferences;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class WebDnsSaveLifecycleTest {
    private static final String ADDRESS = "https://resolver.purl-fixture.org/dns-query";

    @Test public void recreationReceivesOneSuccessfulSave() throws Exception { exercise(false); }
    @Test public void recreationAndBackgroundReceiveOneFailedSave() throws Exception { exercise(true); }

    private static Object pending(SettingsActivity host) {
        try {
            var state = new ViewModelProvider(host).get(WebDnsPicker.SaveState.class);
            var field = state.getClass().getDeclaredField("pending");
            field.setAccessible(true);
            return field.get(state);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Dialog boundDialog(Object pending, SettingsActivity expected) {
        try {
            var owner = pending.getClass().getDeclaredField("owner");
            owner.setAccessible(true);
            var picker = ((java.lang.ref.WeakReference<?>) owner.get(pending)).get();
            assertNotNull(picker);
            var host = WebDnsPicker.class.getDeclaredField("host");
            host.setAccessible(true);
            assertSame(expected, host.get(picker));
            var dialog = WebDnsPicker.class.getDeclaredField("dialog");
            dialog.setAccessible(true);
            return (Dialog) dialog.get(picker);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private void exercise(boolean refuse) throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String original = SharedPreferencesUtils.getAppLanguage(context);
        var originalLocale = java.util.Locale.getDefault();
        try {
            exercise(refuse, original);
            if (!"es".equals(original)) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, "es"));
                exercise(refuse, "es");
            }
        } finally {
            java.util.Locale.setDefault(originalLocale);
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, original));
        }
    }

    private void exercise(boolean refuse, String language) throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (var record = new WebDnsTestRecord(context);
             var scenario = ActivityScenario.launch(SettingsActivity.class)) {
            var original = new AtomicReference<Object>();
            var replacement = new AtomicReference<Dialog>();
            // Block only the writer's compare-and-swap. Reads and lifecycle dispatch stay live.
            synchronized (WebDnsPreferences.class) {
                scenario.onActivity(host -> {
                    var dialog = WebDnsPicker.show(host, WebDnsEditor.Scope.SETTINGS, null,
                            () -> fail("Discarded owner received a Save"));
                    assertEquals(language, host.getResources().getConfiguration().getLocales().get(0).getLanguage());
                    String summary = host.<TextView>findViewById(R.id.web_dns_summary).getText().toString();
                    assertEquals(host.getString(R.string.web_dns_defaults_summary), summary);
                    String label = host.getString(R.string.web_dns_defaults);
                    if ("es".equals(language)) {
                        assertEquals("Por defecto", summary);
                        assertEquals("Usar valores predeterminados", label);
                    }
                    var rows = new java.util.ArrayList<View>();
                    dialog.getWindow().getDecorView().findViewsWithText(rows, label, View.FIND_VIEWS_WITH_TEXT);
                    assertEquals(1, rows.size());
                    assertEquals(label, ((TextView) rows.get(0)).getText().toString());
                    dialog.findViewById(R.id.web_dns_advanced).performClick();
                    dialog.<EditText>findViewById(R.id.web_dns_address).setText(ADDRESS);
                    dialog.<EditText>findViewById(R.id.web_dns_ip).setText("11.0.0.82");
                    assertTrue(dialog.findViewById(R.id.web_dns_save).performClick());
                    assertFalse(dialog.findViewById(R.id.web_dns_save).isEnabled());
                    original.set(pending(host));
                    assertNotNull(original.get());
                });
                scenario.recreate();
                scenario.onActivity(host -> {
                    assertSame(original.get(), pending(host));
                    var dialog = boundDialog(original.get(), host);
                    assertTrue(dialog.isShowing());
                    replacement.set(dialog);
                    assertFalse(dialog.findViewById(R.id.web_dns_save).isEnabled());
                    assertEquals(ADDRESS, dialog.<EditText>findViewById(R.id.web_dns_address).getText().toString());
                });
                if (refuse) {
                    Files.createDirectory(record.staging);
                    scenario.moveToState(Lifecycle.State.CREATED);
                }
            }
            if (refuse) {
                long until = SystemClock.elapsedRealtime() + 5000;
                while (Files.exists(record.staging) && SystemClock.elapsedRealtime() < until) SystemClock.sleep(10);
                assertFalse(Files.exists(record.staging));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.moveToState(Lifecycle.State.RESUMED);
            }
            long until = SystemClock.elapsedRealtime() + 5000;
            var current = new AtomicReference<>(original.get());
            do {
                scenario.onActivity(host -> current.set(pending(host)));
                if (current.get() == null) break;
                SystemClock.sleep(10);
            } while (SystemClock.elapsedRealtime() < until);
            assertNull(current.get());
            scenario.onActivity(host -> {
                var dialog = replacement.get();
                assertEquals(refuse, dialog.isShowing());
                if (refuse) {
                    assertTrue(dialog.findViewById(R.id.web_dns_save).isEnabled());
                    assertEquals(ADDRESS, dialog.<EditText>findViewById(R.id.web_dns_address).getText().toString());
                    var errors = new java.util.ArrayList<View>();
                    dialog.getWindow().getDecorView().findViewsWithText(errors, host.getString(R.string.web_dns_failed),
                            View.FIND_VIEWS_WITH_TEXT);
                    assertEquals(1, errors.size());
                    assertEquals(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE, errors.get(0).getAccessibilityLiveRegion());
                    dialog.dismiss();
                }
                TextView summary = host.findViewById(R.id.web_dns_summary);
                assertEquals(language, host.getResources().getConfiguration().getLocales().get(0).getLanguage());
                assertEquals(host.getString(refuse ? R.string.web_dns_defaults_summary : R.string.web_dns_custom),
                        summary.getText().toString());
            });
            scenario.recreate();
            scenario.onActivity(host -> assertNull(pending(host)));
            var editor = new WebDnsEditor(context, WebDnsEditor.Scope.SETTINGS);
            assertEquals(refuse ? WebDnsEditor.Item.DEFAULTS : WebDnsEditor.Item.CUSTOM, editor.selected());
            assertEquals(refuse ? "" : ADDRESS, editor.address());
        }
    }
}
