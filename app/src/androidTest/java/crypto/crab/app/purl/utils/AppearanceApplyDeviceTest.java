package crypto.crab.app.purl.utils;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.SettingsActivity;

/** P-076 product checks in an explicitly selected owned disposable guest. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class AppearanceApplyDeviceTest {
    private static final Appearance INITIAL = Appearance.defaults().mode(Appearance.Mode.LIGHT);
    private static final Appearance CHOSEN = INITIAL.select(Appearance.Skin.ZORRO);
    private static final String DRAFT = "https://example.invalid/p076?utm_source=fixture";
    private static final long WAIT_MS = 5_000;

    private Context context;
    private Path appearanceFile;
    private Appearance originalAppearance;
    private byte[] originalBytes;
    private int task = -1;

    private interface TaskProbe { void run() throws Exception; }

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("Only the owned consolidated run may seed the private appearance fixture",
                "true", InstrumentationRegistry.getArguments().getString("purlP076OwnedCombined"));
        assertEquals("crypto.crab.app.purl", context.getPackageName());
        assertEquals("ranchu", android.os.Build.HARDWARE);
        assertEquals("x86_64", android.os.Build.SUPPORTED_ABIS[0]);
        assertTrue(android.os.Build.VERSION.SDK_INT == 30 || android.os.Build.VERSION.SDK_INT == 36);
        assertNull("Only the offline grouped guest may run these fixtures",
                context.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork());
        assertTrue("Only a debug build may run this fixture",
                (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        assertTrue("Start with no original pURL Activity owner in this process",
                onMain(() -> liveActivities().stream().noneMatch(AppearanceActivity.class::isInstance)));
        appearanceFile = context.getFilesDir().toPath().resolve("appearance-v1");
        assertFalse("An original pending file must be left alone",
                Files.exists(ScreenCaptureStore.pending(appearanceFile.toFile()).toPath()));
        originalBytes = Files.exists(appearanceFile) ? Files.readAllBytes(appearanceFile) : null;
        originalAppearance = SharedPreferencesUtils.getAppearance(context);
        assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> INITIAL));
    }

    @After public void restoreAppearance() throws Exception {
        if (originalAppearance == null) return;
        assertTrue("Restore the accepted appearance in the process cache",
                SharedPreferencesUtils.updateAppearance(context, current -> originalAppearance));
        if (originalBytes == null) {
            Files.delete(appearanceFile);
            return;
        }
        final var pending = Files.createTempFile(appearanceFile.getParent(), "p076-restore-", ".tmp");
        try {
            Files.write(pending, originalBytes);
            Files.move(pending, appearanceFile, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(pending);
        }
        assertArrayEquals(originalBytes, Files.readAllBytes(appearanceFile));
    }

    @Test public void idleHomeAppearanceAppliesBeforeBackAndKeepsTheDraft() throws Exception {
        inHomeTask(() -> {
            final var home = awaitResumed(MainActivity.class);
            final int override = SharedPreferencesUtils.isAppUseTor(context) ? R.id.visit_route_direct : R.id.visit_route_tor;
            reveal(home, R.id.home_route_toggle);
            onMain(() -> click(home, R.id.home_route_toggle));
            reveal(home, override);
            onMain(() -> click(home, override));
            assertHomeDraft(home, override);
            onMain(() -> click(home, R.id.design_settings, R.id.nav_settings, R.id.home_settings));
            final var originalSettings = openAppearanceAbove(home);
            selectAppearance(originalSettings, CHOSEN);

            final var settings = appliedOrCurrent(SettingsActivity.class);
            final var settingsAppearance = onMain(settings::presentation);
            assertNotSame("The existing Settings Activity was recreated", originalSettings, settings);
            onMain(() -> {
                assertFalse(settings.findViewById(R.id.appearance_pending_notice).isShown());
                assertFalse(settings.findViewById(R.id.appearance_status).isShown());
                assertEquals(settings.getString(R.string.settings_section_mode_help),
                        settings.findViewById(R.id.settings_appearance_message).getTag());
            });
            final var landing = backToSettings();
            assertSame("First Back keeps the replacement Settings owner", settings, landing);
            assertEquals(CHOSEN.effective(false), onMain(landing::presentation));
            onMain(() -> click(landing, R.id.back_arrow));

            final var returned = appliedOrCurrent(MainActivity.class);
            final var homeAppearance = onMain(returned::presentation);
            assertHomeDraft(returned, override);
            assertNotSame("The original stopped Home was recreated", home, returned);
            assertEquals("Settings and Back to Home use the accepted appearance",
                    List.of(CHOSEN.effective(false), CHOSEN.effective(false)),
                    List.of(settingsAppearance, homeAppearance));
            onMain(() -> assertFalse(returned.findViewById(R.id.appearance_pending_notice).isShown()));
            assertEquals("Back retains the accepted preference", CHOSEN, SharedPreferencesUtils.getAppearance(context));
        });
    }

    @Test public void hardwareBackBeforeAppearanceSaveAppliesOnTheSameIdleHome() throws Exception {
        inHomeTask(() -> {
            final var home = awaitResumed(MainActivity.class);
            final int override = SharedPreferencesUtils.isAppUseTor(context) ? R.id.visit_route_direct : R.id.visit_route_tor;
            reveal(home, R.id.home_route_toggle);
            onMain(() -> click(home, R.id.home_route_toggle));
            reveal(home, override);
            onMain(() -> click(home, override));
            assertHomeDraft(home, override);
            onMain(() -> click(home, R.id.design_settings, R.id.nav_settings, R.id.home_settings));
            final var settings = openAppearanceAbove(home);
            final var writerField = SettingsActivity.class.getDeclaredField("APPEARANCE_WRITER");
            writerField.setAccessible(true);
            final var writer = (ExecutorService) writerField.get(null);
            final var queued = new CountDownLatch(1);
            final var release = new CountDownLatch(1);
            final var block = writer.submit(() -> {
                queued.countDown();
                assertTrue("The held writer is eventually released", release.await(25, TimeUnit.SECONDS));
                return null;
            });
            try {
                assertTrue("The production appearance writer is occupied", queued.await(5, TimeUnit.SECONDS));
                pressAppearanceRadio(settings, R.id.skin_zorro);
                assertEquals(INITIAL, AppearanceStore.read(appearanceFile.toFile()));

                final var instrumentation = InstrumentationRegistry.getInstrumentation();
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                assertSame(settings, awaitSettingsLanding());
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                final var beforeSave = awaitResumed(MainActivity.class);
                assertSame("Back returns before the held save completes", home, beforeSave);
                assertEquals(INITIAL.effective(false), onMain(beforeSave::presentation));
                assertHomeDraft(beforeSave, override);
                assertEquals(INITIAL, AppearanceStore.read(appearanceFile.toFile()));

                release.countDown();
                final var returned = appliedOrCurrent(MainActivity.class, CHOSEN);
                assertNotSame("The accepted save recreates the original idle Home", home, returned);
                assertEquals(task, onMain(returned::getTaskId).intValue());
                assertEquals(CHOSEN.effective(false), onMain(returned::presentation));
                assertFalse(onMain(() -> returned.findViewById(R.id.appearance_pending_notice).isShown()));
                assertHomeDraft(returned, override);
                assertEquals(CHOSEN, AppearanceStore.read(appearanceFile.toFile()));
            } finally {
                release.countDown();
                block.get(5, TimeUnit.SECONDS);
                writer.submit(() -> {}).get(5, TimeUnit.SECONDS);
                BoundedActivityAction.onMain(() -> {}, WAIT_MS);
            }
        });
    }

    @Test public void stoppedCleaningDraftKeepsTheOriginalOwnerAndPendingAppearance() throws Exception {
        inHomeTask(() -> {
            final var home = awaitResumed(MainActivity.class);
            onMain(() -> click(home, R.id.manual));
            final var editor = awaitResumed(PurlActivity.class);
            assertEquals(DRAFT, onMain(() -> AppearanceTestViews.originalEditor(editor).getText().toString()));
            onMain(() -> click(editor, R.id.design_settings, R.id.nav_settings));
            final var settings = selectZorroAbove(editor);

            onMain(() -> {
                assertEquals(INITIAL.effective(false), settings.presentation());
                assertSame(settings.findViewById(R.id.appearance_status),
                        AppearanceTestViews.exactVisibleText(settings, R.string.appearance_deferred));
            });
            final var landing = backToSettings();
            assertSame("Blocked Settings retains its original owner", settings, landing);
            assertEquals(INITIAL.effective(false), onMain(landing::presentation));
            onMain(() -> click(landing, R.id.back_arrow));

            final var returned = awaitResumed(PurlActivity.class);
            assertSame("The stopped Cleaning owner was not relaunched", editor, returned);
            onMain(() -> {
                assertEquals(INITIAL.effective(false), returned.presentation());
                assertEquals(DRAFT, AppearanceTestViews.originalEditor(returned).getText().toString());
                assertSame(returned.findViewById(R.id.appearance_pending_notice),
                        AppearanceTestViews.exactVisibleText(returned, R.string.appearance_deferred));
            });
            assertEquals("Back retains the accepted pending preference", CHOSEN, SharedPreferencesUtils.getAppearance(context));
            assertEquals(CHOSEN, AppearanceStore.read(appearanceFile.toFile()));

            onMain(() -> click(returned, R.id.design_settings, R.id.nav_settings));
            final var exitSettings = awaitResumed(SettingsActivity.class);
            onMain(() -> click(exitSettings, R.id.settings_sections_menu));
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.exit))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
        });

        await(() -> liveActivities().stream().noneMatch(AppearanceActivity.class::isInstance)
                ? Boolean.TRUE : null, "All original presentation owners actually closed");
        try (var next = ActivityScenario.launch(MainActivity.class)) {
            BoundedActivityAction.onActivity(next, home -> {
                assertEquals("Fresh Home applies the accepted pending theme", CHOSEN.effective(false), home.presentation());
                assertFalse(home.findViewById(R.id.appearance_pending_notice).isShown());
            });
        }
    }

    @Test public void failedReverseSaveKeepsTheAcceptedThemeThenHardwareBackPreservesTheNewChoice() throws Exception {
        assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> CHOSEN));
        inHomeTask(CHOSEN, () -> {
            final var home = awaitResumed(MainActivity.class);
            onMain(() -> click(home, R.id.design_settings, R.id.nav_settings, R.id.home_settings));
            final var settings = openAppearanceAbove(home);
            final var committed = Files.readAllBytes(appearanceFile);
            final var pending = ScreenCaptureStore.pending(appearanceFile.toFile()).toPath();
            final var blocker = Files.createDirectory(pending).resolve("fixture");
            try {
                Files.createFile(blocker);
                pressAppearanceRadio(settings, R.id.skin_clear);
                final var settled = await(() -> {
                    final var current = resumed(SettingsActivity.class);
                    if (current == null) return null;
                    final View message = current.findViewById(R.id.settings_appearance_message);
                    if (message == null || !current.getString(R.string.appearance_failed).equals(message.getTag()))
                        return null;
                    final CompoundButton accepted = current.findViewById(R.id.skin_zorro);
                    return accepted.isChecked() && accepted.isEnabled() ? current : null;
                }, "The failed write leaves a visible failure on the accepted Zorro choice");
                assertSame(settings, settled);
                onMain(() -> {
                    assertEquals(CHOSEN.effective(false), settled.presentation());
                    assertTrue(((CompoundButton) settled.findViewById(R.id.mode_dark)).isChecked());
                    assertTrue(AppearanceTestViews.exactVisibleText(settled, R.string.appearance_failed).isShown());
                });
                assertSame(home, onMain(() -> liveActivities().stream()
                        .filter(a -> a instanceof MainActivity && a.getTaskId() == task).findFirst().orElse(null)));
                assertEquals(CHOSEN, SharedPreferencesUtils.getAppearance(context));
                assertArrayEquals("The failed reverse write leaves the accepted file intact",
                        committed, Files.readAllBytes(appearanceFile));
            } finally {
                Files.deleteIfExists(blocker);
                Files.deleteIfExists(pending);
            }

            selectAppearance(settings, INITIAL);
            final var applied = appliedOrCurrent(SettingsActivity.class, INITIAL);
            assertNotSame(settings, applied);
            assertEquals(INITIAL.effective(false), onMain(applied::presentation));
            onMain(() -> assertTrue(((CompoundButton) applied.findViewById(R.id.mode_light)).isChecked()));
            assertEquals(INITIAL, AppearanceStore.read(appearanceFile.toFile()));

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            assertSame(applied, awaitSettingsLanding());
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            final var returned = appliedOrCurrent(MainActivity.class, INITIAL);
            assertNotSame(home, returned);
            assertEquals(INITIAL.effective(false), onMain(returned::presentation));
            assertDraft(returned, R.id.home_field);
            assertEquals("Hardware Back retains both accepted skin modes",
                    INITIAL, AppearanceStore.read(appearanceFile.toFile()));
        });
    }

    private static void assertHomeDraft(MainActivity home, int route) {
        assertDraft(home, R.id.home_field);
        onMain(() -> assertEquals(route, ((RadioGroup) home.findViewById(R.id.home_route_choices)).getCheckedRadioButtonId()));
    }

    private static void assertDraft(Activity owner, int field) {
        onMain(() -> assertEquals(DRAFT, ((EditText) owner.findViewById(field)).getText().toString()));
    }

    private static void reveal(Activity owner, int id) {
        await(() -> {
            final View view = owner.findViewById(id);
            if (view == null || !view.isShown() || view.getWidth() == 0 || view.getHeight() == 0) return null;
            final var bounds = new Rect(0, 0, view.getWidth(), view.getHeight());
            view.requestRectangleOnScreen(bounds, true);
            return view.getGlobalVisibleRect(new Rect()) ? Boolean.TRUE : null;
        }, "Target is present in the visible viewport id=" + id);
    }

    private SettingsActivity selectZorroAbove(Activity caller) {
        return selectAppearance(openAppearanceAbove(caller), CHOSEN);
    }

    private SettingsActivity openAppearanceAbove(Activity caller) {
        await(() -> ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(caller) == Stage.STOPPED
                        && resumed(SettingsActivity.class) != null ? Boolean.TRUE : null,
                "The actual caller stops beneath Settings in the same task");
        final var settings = awaitResumed(SettingsActivity.class);
        reveal(settings, R.id.settings_appearance_open);
        onMain(() -> click(settings, R.id.settings_appearance_open));
        return settings;
    }

    private SettingsActivity selectAppearance(SettingsActivity owner, Appearance selected) {
        final int radioId = skinRadio(selected);
        pressAppearanceRadio(owner, radioId);
        return await(() -> {
            final var current = resumed(SettingsActivity.class);
            if (current == null || !selected.equals(SharedPreferencesUtils.getAppearance(context))) return null;
            final CompoundButton radio = current.findViewById(radioId);
            return radio.isShown() && radio.isChecked() && radio.isEnabled() ? current : null;
        }, "The original writer accepts the new skin and the Appearance page shows the settled choice");
    }

    private void pressAppearanceRadio(SettingsActivity owner, int radioId) {
        reveal(owner, radioId);
        await(() -> {
            final var settings = resumed(SettingsActivity.class);
            if (settings == null) return null;
            final CompoundButton radio = settings.findViewById(radioId);
            if (!radio.isShown() || !radio.getGlobalVisibleRect(new Rect())) return null;
            assertTrue("The visible native radio is enabled and clickable", radio.isEnabled() && radio.isClickable());
            assertFalse("The new skin is not selected before the action", radio.isChecked());
            // CompoundButton toggles before View reports whether a separate OnClickListener ran.
            radio.performClick();
            assertTrue("The radio action reaches the checked listener", radio.isChecked() || !radio.isEnabled());
            return Boolean.TRUE;
        }, "The new skin radio is visible in the actual Appearance viewport");
    }

    private static int skinRadio(Appearance value) {
        return value.skin() == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro;
    }

    private SettingsActivity backToSettings() {
        onMain(() -> click(resumed(SettingsActivity.class), R.id.back_arrow));
        return awaitSettingsLanding();
    }

    private SettingsActivity awaitSettingsLanding() {
        return await(() -> {
            final var settings = resumed(SettingsActivity.class);
            return settings != null && settings.findViewById(R.id.settings_appearance_open).isShown()
                    ? settings : null;
        }, "The first Back returns to the Settings landing page");
    }

    private void inHomeTask(TaskProbe probe) throws Exception {
        inHomeTask(INITIAL, probe);
    }

    private void inHomeTask(Appearance starting, TaskProbe probe) throws Exception {
        final var launch = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        try (var scenario = ActivityScenario.<MainActivity>launch(launch)) {
            BoundedActivityAction.onActivity(scenario, home -> {
                task = home.getTaskId();
                assertEquals(starting.effective(false), home.presentation());
                final EditText field = home.findViewById(R.id.home_field);
                field.setText(DRAFT);
            });
            try {
                probe.run();
            } finally {
                BoundedActivityAction.onMain(() -> children().forEach(Activity::finish), WAIT_MS);
                await(() -> children().isEmpty() ? Boolean.TRUE : null, "The fixture's child Activities close");
            }
        }
    }

    private List<Activity> children() {
        return liveActivities().stream()
                .filter(activity -> activity.getTaskId() == task && !(activity instanceof MainActivity))
                .toList();
    }

    private static List<Activity> liveActivities() {
        final var monitor = ActivityLifecycleMonitorRegistry.getInstance();
        final var activities = new ArrayList<Activity>();
        for (Stage stage : Stage.values()) {
            if (stage != Stage.DESTROYED) activities.addAll(monitor.getActivitiesInStage(stage));
        }
        return activities;
    }

    private <A extends Activity> A resumed(Class<A> type) {
        for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
            if (activity.getTaskId() == task && type.isInstance(activity) && activity.hasWindowFocus()) {
                return type.cast(activity);
            }
        }
        return null;
    }

    private <A extends Activity> A awaitResumed(Class<A> type) {
        return await(() -> resumed(type), "Same task resumes " + type.getSimpleName());
    }

    private <A extends AppearanceActivity> A appliedOrCurrent(Class<A> type) {
        return appliedOrCurrent(type, CHOSEN);
    }

    private <A extends AppearanceActivity> A appliedOrCurrent(Class<A> type, Appearance desired) {
        final var applied = poll(() -> {
            final var activity = resumed(type);
            return activity != null && desired.effective(false).equals(activity.presentation()) ? activity : null;
        });
        return applied == null ? awaitResumed(type) : applied;
    }

    private static void click(Activity activity, int... ids) {
        assertNotNull("The actual task owner is foreground", activity);
        for (int id : ids) {
            final View view = activity.findViewById(id);
            if (view == null || !view.isShown()) continue;
            assertTrue("The visible command is enabled", view.isEnabled());
            assertTrue("Activate the real command " + activity.getResources().getResourceEntryName(id),
                    view.performClick());
            return;
        }
        throw new AssertionError("No actual visible command on " + activity.getClass().getSimpleName());
    }

    private static <T> T await(Supplier<T> read, String reason) {
        final var result = poll(read);
        assertNotNull(reason, result);
        return result;
    }

    private static <T> T poll(Supplier<T> read) {
        final long deadline = SystemClock.uptimeMillis() + WAIT_MS;
        do {
            final var result = onMain(read);
            if (result != null) return result;
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        return null;
    }

    private static <T> T onMain(Supplier<T> read) {
        final var result = new AtomicReference<T>();
        BoundedActivityAction.onMain(() -> result.set(read.get()), WAIT_MS);
        return result.get();
    }

    private static void onMain(Runnable command) {
        BoundedActivityAction.onMain(command, WAIT_MS);
    }
}
