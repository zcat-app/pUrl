package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.os.SystemClock;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.SettingsActivity;

/** Two individually selected phases. The caller MUST force-stop between them; never simulate restart. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ScreenCaptureRestartDeviceTest {
    private static Context context() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Disposable package required before any file or preference writes", context.getPackageName().endsWith(".screencapture"));
        return context;
    }
    private static boolean oldChoice() {
        final String argument = InstrumentationRegistry.getArguments().getString("purlCapturePrevious");
        assertTrue("Select each old choice explicitly", "true".equals(argument) || "false".equals(argument));
        return Boolean.parseBoolean(argument);
    }
    private static File receipt(Context context) { return new File(context.getFilesDir(), "p050-restart.receipt"); }

    @Test public void freshColdStartDefaultsOnBeforeAnyPreferenceWrite() throws Exception {
        final Context context = context();
        final File authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
        assertFalse("Host must provide a genuinely fresh isolated installation", authority.exists());
        assertTrue("Application startup defaults to protection", SharedPreferencesUtils.isAppProtectScreenContent(context));
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
             BoundedActivityAction.Cleanup finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertTrue(((CompoundButton)activity.findViewById(R.id.screen_capture_switch)).isChecked());
                assertTrue((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
            });
        }
        assertFalse("Reading the fresh default does not create a preference", authority.exists());
    }

    @Test public void phaseOneRejectChangeAndCommitUnrelatedPreference() throws Exception {
        final Context context = context(); final boolean old = oldChoice();
        assertFalse("Do not overwrite an unfinished restart attempt", receipt(context).exists());
        final File authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, old));
        final byte[] accepted = Files.readAllBytes(authority.toPath());
        final File pending = ScreenCaptureStore.pending(authority);
        assertTrue(pending.mkdir()); Files.write(new File(pending, "blocker").toPath(), new byte[]{1});
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
             BoundedActivityAction.Cleanup finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(old, ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked());
                // Screen protection is a focused page: enter it from Home first, so the refused toggle below acts on a shown control.
                assertTrue(activity.findViewById(R.id.settings_protection_open).performClick());
                assertTrue(activity.findViewById(R.id.screen_capture_switch).isShown());
                activity.findViewById(R.id.screen_capture_switch).performClick();
            });
            final long deadline = SystemClock.elapsedRealtime() + 5000;
            while (read(scenario, activity -> ScreenCapturePolicy.isPending()) && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(30);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse(ScreenCapturePolicy.isPending()); assertTrue(ScreenCapturePolicy.didSaveFail());
                assertEquals(old, ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked());
                assertEquals(old, (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
                assertEquals(activity.getString(R.string.screen_capture_save_failed), ((TextView) activity.findViewById(R.id.screen_capture_status)).getText().toString());
            });
            assertArrayEquals(accepted, Files.readAllBytes(authority.toPath()));
            assertEquals(old, SharedPreferencesUtils.isAppProtectScreenContent(context));
            final boolean unrelated = !SharedPreferencesUtils.isAppUseSafeBrowsing(context);
            assertTrue("Real unrelated SharedPreferences disk commit", SharedPreferencesUtils.setAppUseSafeBrowsing(context, unrelated));
            assertEquals(old, ScreenCaptureStore.read(new File(authority.getPath())));
            try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(receipt(context).toPath()))) {
                output.writeInt(0x50303530); output.writeInt(Process.myPid()); output.writeBoolean(old); output.writeBoolean(unrelated);
            }
        }
        // Leave only the bounded rejected candidate and receipt for the next ACTUAL process.
    }

    @Test public void phaseTwoProveOldPolicyAfterRealProcessRestart() throws Exception {
        final Context context = context(); final boolean expected = oldChoice();
        final int beforePid; final boolean old, unrelated;
        try (DataInputStream input = new DataInputStream(Files.newInputStream(receipt(context).toPath()))) {
            assertEquals(0x50303530, input.readInt()); beforePid = input.readInt(); old = input.readBoolean(); unrelated = input.readBoolean();
            assertEquals(-1, input.read());
        }
        assertEquals(expected, old);
        assertNotEquals("Root must stop the previous target process between selected phases", beforePid, Process.myPid());
        assertEquals("Rejected choice must not emerge during Application startup", old, SharedPreferencesUtils.isAppProtectScreenContent(context));
        assertEquals("Unrelated real preference persisted independently", unrelated, SharedPreferencesUtils.isAppUseSafeBrowsing(context));
        final File authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
        assertEquals(old, ScreenCaptureStore.read(new File(authority.getPath())));
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(new Intent(context, SettingsActivity.class));
             BoundedActivityAction.Cleanup finish = BoundedActivityAction.finishBeforeClose(scenario)) {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(old, ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked());
                assertEquals(old, (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0);
                assertFalse(ScreenCapturePolicy.isPending());
            });
        }
        final File pending = ScreenCaptureStore.pending(authority);
        Files.delete(new File(pending, "blocker").toPath()); Files.delete(pending.toPath()); Files.delete(receipt(context).toPath());
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, true));
    }
    private static <T> T read(ActivityScenario<SettingsActivity> scenario, Function<SettingsActivity,T> query) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> result.set(query.apply(activity))); return result.get();
    }
}
