package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;

import android.content.Intent;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Hold the real writer until its caller is again the focused Activity. */
public final class DelayedSettings {
    private static boolean confirmed(android.content.Context context, int id) {
        if (id == R.id.tor_switch) return SharedPreferencesUtils.isAppUseTor(context);
        if (id == R.id.js_switch) return SharedPreferencesUtils.isAppUseJavascript(context);
        if (id == R.id.safe_browsing_switch) return SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        throw new AssertionError("Unexpected browsing switch " + id);
    }

    private static ExecutorService writer() throws Exception {
        var field = SettingsActivity.class.getDeclaredField("writer");
        field.setAccessible(true);
        return (ExecutorService) field.get(null);
    }

    public static <A extends AppearanceActivity> void change(ActivityScenario<A> owner, Class<A> type,
            boolean reject, int... ids) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var directory = instrumentation.getTargetContext().getFilesDir().toPath();
        var pending = directory.resolve("browsing-v1.new");
        var blocker = pending.resolve("blocker");
        var original = NavigationDeviceTest.resumed(type);
        var initial = new java.util.LinkedHashMap<Integer, Boolean>();
        for (int id : ids) initial.put(id, confirmed(instrumentation.getTargetContext(), id));
        assertEquals(ids.length, initial.size());
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var writer = writer();
        var hold = writer.submit(() -> {
            entered.countDown();
            assertTrue(release.await(15, TimeUnit.SECONDS));
            return null;
        });
        boolean created = false;
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            if (reject) {
                Files.createDirectory(pending);
                created = true;
                Files.createFile(blocker);
            }
            owner.onActivity(a -> a.startActivity(new Intent(a, SettingsActivity.class)));
            var screen = NavigationDeviceTest.resumed(SettingsActivity.class);
            instrumentation.runOnMainSync(() -> {
                try {
                    assertTrue(screen.findViewById(R.id.settings_browsing_open).performClick());
                    for (int id : ids) {
                        android.widget.CompoundButton toggle = screen.findViewById(id);
                        assertTrue(toggle.isShown() && toggle.isEnabled() && toggle.isClickable());
                        boolean before = initial.get(id);
                        assertEquals(before, toggle.isChecked());
                        toggle.performClick(); // Check the actual pending transition and the worker's outcome.
                        assertFalse(toggle.isEnabled());
                        assertEquals(before, toggle.isChecked());
                        assertEquals(before, confirmed(screen, id));
                    }
                } finally { screen.finish(); }
            });
            assertSame(original, NavigationDeviceTest.resumed(type));
        } finally {
            release.countDown();
            try {
                hold.get(5, TimeUnit.SECONDS);
                writer.submit(() -> {}).get(5, TimeUnit.SECONDS);
                instrumentation.waitForIdleSync();
            } finally {
                if (created) {
                    Files.deleteIfExists(blocker);
                    Files.deleteIfExists(pending);
                }
            }
        }
        for (int id : ids) {
            boolean before = initial.get(id);
            assertEquals(reject ? before : !before, confirmed(instrumentation.getTargetContext(), id));
        }
        // A newly required private script choice may now hold window focus.
        owner.onActivity(a -> {
            assertSame(original, a);
            assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, a.getLifecycle().getCurrentState());
        });
    }

    public static <A extends AppearanceActivity> void language(ActivityScenario<A> owner, Class<A> type,
            int id, String code) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var original = NavigationDeviceTest.resumed(type);
        owner.onActivity(a -> a.startActivity(new Intent(a, SettingsActivity.class)));
        var screen = (SettingsActivity) NavigationDeviceTest.resumed(SettingsActivity.class);
        var sections = SettingsActivity.class.getDeclaredField("sections");
        sections.setAccessible(true);
        var pages = (SettingsPresentation) sections.get(screen);
        instrumentation.runOnMainSync(() -> {
            assertTrue(screen.findViewById(R.id.settings_language_open).performClick());
            assertTrue(pages.languages.findViewById(id).performClick());
        });
        writer().submit(() -> {}).get(5, TimeUnit.SECONDS);
        instrumentation.waitForIdleSync();
        var replacement = NavigationDeviceTest.resumedAfter(SettingsActivity.class, screen);
        assertNotSame(screen, replacement);
        instrumentation.runOnMainSync(() -> {
            assertEquals(code, replacement.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertTrue(replacement.findViewById(R.id.back_arrow).performClick());
        });
        var returned = NavigationDeviceTest.resumedAfter(type, original);
        assertNotSame(original, returned);
        instrumentation.runOnMainSync(() ->
                assertEquals(code, returned.getResources().getConfiguration().getLocales().get(0).getLanguage()));
    }

    private DelayedSettings() { }
}
