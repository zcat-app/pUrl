package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.withDecorView;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.view.Surface;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ViewTapReadiness;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.SharingServersActivity;

/** Opt-in disposable package. Actual Settings/UI/local persistence; no TLS/dial/transfer/scanner proof. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class SharingServersDeviceTest {
    /** The checked mode radio in either skin (Zorro's group or Clear's two radios in their cards); 0 when none. */
    private static int checkedMode(Activity activity) {
        return ((CompoundButton) activity.findViewById(R.id.sharing_official)).isChecked() ? R.id.sharing_official
                : ((CompoundButton) activity.findViewById(R.id.sharing_custom)).isChecked() ? R.id.sharing_custom : 0;
    }

    /**
     * The screen's one status text owner. While the quiet local/draft notice is current, that view is out of the window, so
     * {@code findViewById(R.id.sharing_status)} is null; a non-quiet status (Saving, Saved, a failure) is shown by this same view.
     */
    static TextView statusOwner(Activity activity) {
        try { final var field = SharingServersActivity.class.getDeclaredField("status"); field.setAccessible(true); return (TextView) field.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    static String statusText(Activity activity) { return statusOwner(activity).getText().toString(); }

    /** The visible error of a field in either skin: Clear's TextInputLayout error, or Zorro's Error row. Null when none is shown. */
    private static CharSequence fieldError(Activity activity, int field) {
        final int box = field == R.id.sharing_mailbox ? R.id.sharing_mailbox_layout : field == R.id.sharing_host ? R.id.sharing_host_layout : R.id.sharing_port_layout;
        final View layout = activity.findViewById(box);
        if (layout instanceof com.google.android.material.textfield.TextInputLayout til) return til.getError();
        final int row = field == R.id.sharing_mailbox ? R.id.sharing_mailbox_error_row : field == R.id.sharing_host ? R.id.sharing_host_error_row : R.id.sharing_port_error_row;
        final int text = field == R.id.sharing_mailbox ? R.id.sharing_mailbox_error : field == R.id.sharing_host ? R.id.sharing_host_error : R.id.sharing_port_error;
        return activity.findViewById(row).getVisibility() == View.VISIBLE ? ((TextView) activity.findViewById(text)).getText() : null;
    }

    private Context context; private File authority; private byte[] previous; private String language; private boolean tor, prepared;
    private final ArrayList<ActivityScenario<Activity>> scenarios = new ArrayList<>();
    private ActivityScenario<Activity> retiredSettingsParent;
    private android.content.ClipData previousClip; private boolean pasted;
    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Only disposable sharing Settings package", context.getPackageName().endsWith(".sharingservers"));
        final var expected = InstrumentationRegistry.getArguments().getString("purlSharingSdk", "");
        // API 26 is below the app's API 30 minimum; only the minimum and the current cell are admitted.
        assertTrue("Choose actual API30 or36 explicitly", expected.equals("30") || expected.equals("36"));
        assertEquals(Integer.parseInt(expected), Build.VERSION.SDK_INT);
        assertEquals("x86_64", Build.SUPPORTED_64_BIT_ABIS[0]); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_SHARING_SERVERS);
        if (authority.exists()) previous = Files.readAllBytes(authority.toPath());
        language = SharedPreferencesUtils.getAppLanguage(context); tor = SharedPreferencesUtils.isAppUseTor(context);
        prepared = true; assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en")); Files.deleteIfExists(authority.toPath());
    }
    @After public void after() throws Exception {
        for (int i = scenarios.size() - 1; i >= 0; i--) {
            final var scenario = scenarios.get(i);
            if (scenario != retiredSettingsParent) BoundedActivityAction.finishBeforeClose(scenario).close();
            scenario.close();
        }
        if (prepared && context != null && context.getPackageName().endsWith(".sharingservers")) {
            final var pending = SharingServerStore.pending(authority);
            Files.deleteIfExists(new File(pending, "blocker").toPath()); Files.deleteIfExists(pending.toPath());
            if (previous == null) Files.deleteIfExists(authority.toPath()); else Files.write(authority.toPath(), previous);
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
            assertEquals("Settings did not change route preference", tor, SharedPreferencesUtils.isAppUseTor(context));
            if (pasted) onMain(() -> {
                final var clipboard = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (previousClip != null) clipboard.setPrimaryClip(previousClip); else clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", ""));
            });
        }
    }
    @Test public void actualSettingsEntryOpensTheNonExportedLocalScreen() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var monitor = instrumentation.addMonitor(SharingServersActivity.class.getName(), null, false);
        Activity child = null; ActivityScenario<Activity> parentScenario = null;
        final var parentActivity = new AtomicReference<Activity>();
        try {
            parentScenario = launch(SettingsActivity.class);
            BoundedActivityAction.onActivity(parentScenario, parentActivity::set);
            onView(withId(R.id.sharing_servers_open)).perform(scrollTo(), click());
            child = monitor.waitForActivityWithTimeout(5000); assertNotNull(child);
            final var info = context.getPackageManager().getActivityInfo(new android.content.ComponentName(context, SharingServersActivity.class), 0);
            assertFalse(info.exported); onView(withId(R.id.sharing_main)).check(matches(isDisplayed()));
            assertFalse(authority.exists());
        } finally {
            instrumentation.removeMonitor(monitor);
            try {
                if (child != null) finishAndAwaitDestroyed(child);
            } finally {
                if (parentActivity.get() != null) {
                    finishAndAwaitDestroyed(parentActivity.get()); retiredSettingsParent = parentScenario;
                }
                if (parentScenario != null) { parentScenario.close(); scenarios.remove(parentScenario); }
            }
        }
    }
    @Test public void canonicalDraftAppearsBeforeSaveAndActualPairSurvivesReopen() throws Exception {
        final var scenario = launch(SharingServersActivity.class); ready(scenario);
        draft(scenario, "WSS://MAIL.Example.:08443/session", "TRANSIT.Example.", "04001");
        assertTrue(read(scenario, activity -> ((TextView) activity.findViewById(R.id.sharing_effective)).getText().toString()).contains("wss://mail.example:8443/session"));
        assertFalse(authority.exists()); observeCanonicalSave(scenario, "before-physical-scroll-click");
        try { onView(withId(R.id.sharing_save)).perform(revealSave(), click()); }
        catch (RuntimeException | Error failure) { observeCanonicalSave(scenario, "physical-scroll-click-failed"); throw failure; }
        finally { observeCanonicalSave(scenario, "after-physical-scroll-click"); }
        saved(scenario);
        final var captured = SharedPreferencesUtils.getSharingServerConfig(context); assertEquals("transit.example:4001", captured.fileRelay().authority());
        scenario.recreate(); ready(scenario);
        assertEquals("wss://mail.example:8443/session", read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_mailbox)).getText().toString()));
        assertEquals("4001", read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_port)).getText().toString()));
    }
    @Test public void invalidPartialDraftShowsAFieldErrorWithoutChangingSavedPair() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
        final var before = Files.readAllBytes(authority.toPath()); final var scenario = launch(SharingServersActivity.class); ready(scenario);
        draft(scenario, "wss://custom.example/v1", "transit.example", "0");
        assertNotNull(read(scenario, activity -> fieldError(activity, R.id.sharing_port)));
        assertFalse(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
        assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
    }
    @Test public void explicitRestoreChangesBothEndpointsAndNeverMutatesAnEarlierSnapshot() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.custom("wss://custom.example:8443/custom", "file.example", "5001")));
        final var captured = SharedPreferencesUtils.getSharingServerConfig(context); final var scenario = launch(SharingServersActivity.class); ready(scenario);
        onView(withId(R.id.sharing_restore)).perform(scrollTo(), click()); saved(scenario);
        final var current = SharedPreferencesUtils.getSharingServerConfig(context);
        assertEquals(SharingServerConfig.Mode.OFFICIAL, current.mode()); assertEquals("transit.magic-wormhole.io:4001", current.fileRelay().authority());
        assertEquals("wss://custom.example:8443/custom", captured.mailboxUrl()); assertEquals("file.example:5001", captured.fileRelay().authority());
    }
    @Test public void corruptPersistedRecordIsVisibleAndOpeningDoesNotRewriteIt() throws Exception {
        final byte[] corrupt = {1, 2, 3}; Files.write(authority.toPath(), corrupt);
        final var scenario = launch(SharingServersActivity.class);
        await(() -> read(scenario, activity -> statusText(activity)).equals(context.getString(R.string.sharing_load_failed)), "Visible load refusal");
        assertArrayEquals(corrupt, Files.readAllBytes(authority.toPath()));
        assertEquals(R.id.sharing_custom, (int) read(scenario, activity -> checkedMode(activity)));
    }
    @Test public void saveIoFailureIsVisibleAndKeepsThePreviousCompletePair() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official())); final var before = Files.readAllBytes(authority.toPath());
        final var pending = SharingServerStore.pending(authority); assertTrue(pending.mkdir()); Files.write(new File(pending, "blocker").toPath(), new byte[]{1});
        final var scenario = launch(SharingServersActivity.class); ready(scenario); draft(scenario, "wss://custom.example/v1", "file.example", "5001");
        onView(withId(R.id.sharing_save)).perform(revealSave(), click());
        await(() -> read(scenario, activity -> statusText(activity)).equals(context.getString(R.string.sharing_save_failed)), "Visible failed save");
        assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        await(() -> !SharingServerSaveGate.isBusy(), "Actual failed IO worker retirement");
        Files.delete(new File(pending, "blocker").toPath()); Files.delete(pending.toPath());
        onView(withId(R.id.sharing_save)).perform(revealSave(), click()); saved(scenario);
        assertEquals("file.example:5001", SharedPreferencesUtils.getSharingServerConfig(context).fileRelay().authority());
    }
    @Test public void recreationPreservesOnlyAnUnsavedDraftAndDoesNotReplaySave() throws Exception {
        final var scenario = launch(SharingServersActivity.class); ready(scenario); draft(scenario, "wss://draft.example/v1", "file.example", "5001");
        scenario.recreate(); ready(scenario); assertFalse(authority.exists());
        assertEquals("wss://draft.example/v1", read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_mailbox)).getText().toString()));
        assertEquals("file.example", read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_host)).getText().toString()));
    }
    @Test public void allFourLocalesKeepCompleteLabelsHelpAndKeyboardSaveReachable() throws Exception {
        final String[] locales = new String[]{"en", "cs", "es", "ru"};
        for (int index = 0; index < locales.length; index++) {
            final var locale = locales[index];
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, locale));
            final var receipt = java.util.UUID.randomUUID().toString();
            final var intent = new android.content.Intent(context, SharingServersActivity.class)
                    .putExtra("purl.test.sharing.profile.receipt", receipt);
            // Locales share one store: after the first Save every later screen starts on the saved Custom pair.
            final boolean storedCustom;
            try { storedCustom = SharingServerStore.read(authority).mode() == SharingServerConfig.Mode.CUSTOM; }
            catch (java.io.IOException unreadable) { throw new AssertionError(unreadable); }
            final ActivityScenario<Activity> scenario = ActivityScenario.launch(intent); scenarios.add(scenario);
            ready(scenario); requestProfileOrientation(scenario, intent, receipt);
            assertEquals("The screen starts on the stored pair", storedCustom, read(scenario, activity -> checkedMode(activity) == R.id.sharing_custom));
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var profile = InstrumentationRegistry.getArguments().getString("purlSharingProfile", "");
                assertTrue(profile.equals("baseline") || profile.equals("large-portrait") || profile.equals("large-landscape"));
                assertEquals(profile.equals("baseline") ? 1.0f : 1.5f, activity.getResources().getConfiguration().fontScale, 0.02f);
                assertEquals(profile.equals("large-landscape") ? android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        : android.content.res.Configuration.ORIENTATION_PORTRAIT, activity.getResources().getConfiguration().orientation);
                for (final int id : new int[]{R.id.sharing_mailbox_label, R.id.sharing_host_label, R.id.sharing_port_label,
                        R.id.sharing_save, R.id.sharing_restore}) {
                    final TextView text = activity.findViewById(id);
                    assertNotNull("Both skins retain explicit field labels", text);
                    assertTrue(text.getText().length() > 0);
                    assertNull("Wrapping full labels", text.getEllipsize()); assertTrue(text.getMaxLines() > 1);
                }
                assertEquals(R.id.sharing_mailbox, ((TextView)activity.findViewById(R.id.sharing_mailbox_label)).getLabelFor());
            });
            final String infoLabel=read(scenario,activity->activity.getString(R.string.settings_section_info));
            final var modalRoot = withDecorView(hasDescendant(withTagValue(is("settings.modal.frame"))));
            final var infoWindow = new AtomicReference<View>();
            onView(withContentDescription(infoLabel)).perform(scrollTo(), click());
            for (int warning : new int[]{R.string.sharing_matching_help, R.string.sharing_roles_help}) {
                final String expected=read(scenario,activity->activity.getString(warning));
                onView(withText(expected)).inRoot(modalRoot).check((view, error) -> {
                    if (error != null) throw error;
                    assertTrue(view.isShown());
                    final TextView text = (TextView) view;
                    assertNull("Wrapping full warning", text.getEllipsize());
                    assertTrue(text.getMaxLines() > 1);
                    final View previous = infoWindow.getAndSet(view.getRootView());
                    if (previous != null) assertSame("Both warnings belong to the same Info window", previous, view.getRootView());
                });
            }
            final String closeLabel=read(scenario,activity->activity.getString(R.string.close));
            onView(withText(closeLabel)).inRoot(modalRoot).perform(click());
            await(() -> read(scenario, activity -> activity.hasWindowFocus() && !infoWindow.get().isAttachedToWindow()),
                    "Info closes before sharing server editing begins");
            // Every second locale holds the screen's own worker before the tap, so the real Save waits behind the holder and
            // Saving stays on screen until the holder is released. The other locales complete as fast as the device writes, which
            // may reach Saved before the click returns. Both keep the same physical tap, deadline and persisted-pair assertions.
            final boolean heldCompletion = index % 2 == 1;
            final var release = new CountDownLatch(1); final var entered = new CountDownLatch(1);
            java.util.concurrent.ExecutorService worker = null; java.util.concurrent.Future<?> holder = null;
            if (heldCompletion) {
                worker = read(scenario, activity -> executor((SharingServersActivity) activity));
                holder = worker.submit(() -> {
                    entered.countDown();
                    try { assertTrue("Finite test holder released", release.await(15, TimeUnit.SECONDS)); }
                    catch (InterruptedException stopped) { Thread.currentThread().interrupt(); throw new AssertionError(stopped); }
                });
                assertTrue("Real Activity worker entered holder", entered.await(3, TimeUnit.SECONDS));
            }
            try (final var evidence = new SaveEvidence(scenario, receipt, locale, authority, heldCompletion)) {
            try {
            // Custom is chosen through the visible selector. Its sheet holds the stored row. For the stored row RadioGroup reports
            // no check change, so the tap neither fires nor dismisses: that sheet is closed by its own visible Close. A new row is
            // accepted and dismisses the sheet itself. Choosing never saves; the physical Save below is the only write.
            final var selector = onView(withId(R.id.sharing_selector));
            selector.perform(scrollTo());
            selector.perform(evidence.settledTap("selector", activity -> activity.findViewById(R.id.sharing_selector)));
            final String customLabel=read(scenario,activity->activity.getString(R.string.settings_section_custom));
            final var customRow=allOf(withText(customLabel),isAssignableFrom(android.widget.RadioButton.class));
            final var custom = onView(customRow).inRoot(modalRoot);
            final var selectorWindow = new AtomicReference<View>();
            final var checkedRow = new AtomicReference<View>();
            custom.check((view, error) -> {
                if (error != null) throw error;
                assertTrue(view.isShown());
                assertEquals("The sheet holds the stored row", storedCustom, ((CompoundButton) view).isChecked());
                selectorWindow.set(view.getRootView());
                checkedRow.set(view);
            });
            custom.perform(scrollTo());
            custom.perform(evidence.settledTap("custom", activity -> {
                final View root = selectorWindow.get();
                if (!root.isAttachedToWindow() || checkedRow.get().getRootView() != root) return null;
                final View sheet = root.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                return sheet != null && BottomSheetBehavior.from(sheet).getState() == BottomSheetBehavior.STATE_EXPANDED
                        ? checkedRow.get() : null;
            }));
            if (storedCustom) {
                custom.check((view, error) -> {
                    if (error != null) throw error;
                    assertSame("The already-selected row keeps the same sheet open", selectorWindow.get(), view.getRootView());
                    assertTrue(view.isShown());
                });
                onView(allOf(withText(closeLabel), isDisplayed())).inRoot(modalRoot).perform(click());
            }
            await(() -> read(scenario, activity -> activity.hasWindowFocus() && !selectorWindow.get().isAttachedToWindow()),
                    "The selector window closes before the fields are edited");
            assertEquals("Custom is the chosen mode",R.id.sharing_custom,(int)read(scenario,activity->checkedMode(activity)));
            onView(withId(R.id.sharing_port)).perform(scrollTo(), replaceText("5001"), scrollTo(), click());
            if (Build.VERSION.SDK_INT >= 30) evidence.keyboardReady();
            else await(() -> read(scenario, activity -> {
                final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(activity.findViewById(R.id.sharing_main));
                return insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
            }), "Actual keyboard opens");
            evidence.capture("input-ready"); evidence.files("before-save");
                onView(withId(R.id.sharing_save)).perform(revealSave(), evidence.physicalClick());
                if (heldCompletion) {
                    // The real Save is queued behind the holder: its Saving status is on screen now.
                    assertTrue("Saving is shown while the real Save is held", evidence.savingShown());
                    release.countDown(); holder.get(5, TimeUnit.SECONDS);
                }
                evidence.savedByDeadline();
            } catch (Exception | AssertionError failure) {
                try { evidence.capture("failed-before-cleanup"); evidence.files("failed-before-cleanup"); }
                catch (Exception | AssertionError captureFailure) { failure.addSuppressed(captureFailure); }
                throw failure;
            } finally {
                release.countDown(); // Always release before lifecycle and fixture cleanup, even after a failing assertion.
            }
            }
            onView(withId(R.id.sharing_save)).perform(closeSoftKeyboard());
            BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); scenarios.remove(scenario);
        }
        // Root must repeat this method under the chosen actual large-font/landscape profile.
        assertEquals(tor, SharedPreferencesUtils.isAppUseTor(context));
    }
    /** Synthetic disposable-package evidence only. No product listener or real click is replaced. */
    private static final class SaveEvidence implements AutoCloseable {
        private static final String TAG = "SharingSettingsSaveEvidence";
        private final ActivityScenario<Activity> scenario;
        private final String receipt, locale;
        private final File target;
        private final AtomicReference<Activity> exact = new AtomicReference<>();
        private final AtomicReference<TextView> status = new AtomicReference<>();
        private final CountDownLatch saved = new CountDownLatch(1);
        private final java.util.concurrent.atomic.AtomicBoolean savingObserved = new java.util.concurrent.atomic.AtomicBoolean();
        private int transitionCount;
        private int droppedTransitions, snapshots;
        private final boolean held;
        // Set when the status owner is attached to the window while it reads Saving. Espresso's click pumps the main loop after
        // the tap, so a fast write can reach Saved before the click returns; a held write cannot.
        private final java.util.concurrent.atomic.AtomicBoolean savingShown = new java.util.concurrent.atomic.AtomicBoolean();
        boolean savingShown() { return savingShown.get(); }
        private final View.OnAttachStateChangeListener attachment = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                if (((TextView) view).getText().toString().equals(((TextView) view).getContext().getString(R.string.sharing_saving))) savingShown.set(true);
            }
            @Override public void onViewDetachedFromWindow(View view) { }
        };
        private long tapReturned, deadline;
        private final android.text.TextWatcher observer = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void afterTextChanged(android.text.Editable text) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                final var activity = exact.get(); final String value = text.toString();
                if (transitionCount < 16) {
                    final var item = item("status-transition"); put(item, "status", value);
                    transitionCount++; emit(item);
                } else droppedTransitions++;
                if (value.equals(activity.getString(R.string.sharing_saving))) savingObserved.set(true);
                if (value.equals(displayedSavedText(activity))) saved.countDown();
            }
        };
        private KeyboardReadiness keyboard;
        void keyboardReady() throws Exception { keyboard.await(scenario); }
        SaveEvidence(ActivityScenario<Activity> scenario, String receipt, String locale, File target, boolean held) {
            this.scenario = scenario; this.receipt = receipt; this.locale = locale; this.target = target; this.held = held;
            try {
                BoundedActivityAction.onActivity(scenario, activity -> {
                    // The quiet notice leaves the status view out of the window; hold the screen's one status owner itself.
                    exact.set(activity); status.set(statusOwner(activity));
                    assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.sharing.profile.receipt"));
                    status.get().addTextChangedListener(observer); status.get().addOnAttachStateChangeListener(attachment); snapshot(activity, "orientation-ready");
                    if (Build.VERSION.SDK_INT >= 30) keyboard = new KeyboardReadiness(activity);
                });
            } catch (RuntimeException | Error failure) {
                try { close(); } catch (Exception | AssertionError cleanupFailure) { failure.addSuppressed(cleanupFailure); }
                throw failure;
            }
        }
        private static Rect screenBounds(View view) {
            final int[] location = new int[2];
            view.getLocationOnScreen(location);
            return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
        }

        androidx.test.espresso.ViewAction settledTap(String stage, Function<Activity, View> target) {
            final var bounds = new AtomicReference<Rect>();
            final long startWait = SystemClock.uptimeMillis();
            final View settled = ViewTapReadiness.await(scenario, activity -> {
                assertSame(exact.get(), activity);
                // Window focus can return while the outgoing modal surface still occludes touch input.
                if (SystemClock.uptimeMillis() - startWait < activity.getResources()
                        .getInteger(android.R.integer.config_mediumAnimTime)) return null;
                final View view = target.apply(activity);
                if (view == null || !view.isClickable()) return null;
                bounds.set(screenBounds(view));
                return view;
            }, stage);
            return new androidx.test.espresso.ViewAction() {
                @Override public org.hamcrest.Matcher<View> getConstraints() { return click().getConstraints(); }
                @Override public String getDescription() { return "one settled physical tap on " + stage; }
                @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                    assertSame(settled, view);
                    assertSame(view, target.apply(exact.get()));
                    assertTrue(view.isAttachedToWindow() && view.isShown() && view.hasWindowFocus()
                            && view.isClickable() && view.isEnabled() && !view.isLayoutRequested()
                            && !view.getRootView().isLayoutRequested());
                    final var visible = new Rect();
                    assertTrue(view.getLocalVisibleRect(visible));
                    assertEquals(new Rect(0, 0, view.getWidth(), view.getHeight()), visible);
                    assertEquals(bounds.get(), screenBounds(view));
                    android.util.Log.i("PurlSharingUiProbe", stage + " tap bounds=" + bounds.get());
                    final float[] point=androidx.test.espresso.action.GeneralLocation.CENTER.calculateCoordinates(view);
                    final float[] precision=androidx.test.espresso.action.Press.FINGER.describePrecision();
                    // Espresso 3.7 Tap.SINGLE can oversleep after injecting DOWN and issue a long press.
                    // Schedule both events together on Espresso's injector, using its usual tap duration.
                    final long start = SystemClock.uptimeMillis();
                    final long end = start + android.view.ViewConfiguration.getTapTimeout() / 2;
                    final var down = android.view.MotionEvent.obtain(start, start, android.view.MotionEvent.ACTION_DOWN,
                            point[0], point[1], 1f, 1f, 0, precision[0], precision[1], 0, 0);
                    final var up = android.view.MotionEvent.obtain(start, end, android.view.MotionEvent.ACTION_UP,
                            point[0], point[1], 0f, 1f, 0, precision[0], precision[1], 0, 0);
                    try {
                        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        assertTrue("Both tap events injected", controller.injectMotionEventSequence(java.util.Arrays.asList(down, up)));
                    } catch (androidx.test.espresso.InjectEventSecurityException failure) {
                        throw new AssertionError(failure);
                    } finally {
                        up.recycle();
                        down.recycle();
                    }
                    controller.loopMainThreadUntilIdle();
                }
            };
        }

        androidx.test.espresso.ViewAction physicalClick() {
            final var delegate = click();
            return new androidx.test.espresso.ViewAction() {
                @Override public org.hamcrest.Matcher<View> getConstraints() { return delegate.getConstraints(); }
                @Override public String getDescription() { return delegate.getDescription(); }
                @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                    final var activity = exact.get(); assertSame(activity.findViewById(R.id.sharing_save), view);
                    snapshot(activity, "tap-before");
                    final var coordinates = androidx.test.espresso.action.GeneralLocation.CENTER.calculateCoordinates(view);
                    final var item = item("default-center-before-physical-click");
                    put(item, "x", coordinates[0]); put(item, "y", coordinates[1]);
                    put(item, "click_event_observation", "unavailable; no accessibility listener substituted"); emit(item);
                    delegate.perform(controller, view); // Exactly the existing default physical action, once.
                    tapReturned = SystemClock.elapsedRealtime(); deadline = tapReturned + 5000;
                    // The click pumps the main loop: a fast write may already be Saved here. Whether Saving was on screen is
                    // recorded by the attachment listener; the snapshot below records what the window shows now.
                    snapshot(activity, "tap-returned");
                }
            };
        }
        void savedByDeadline() throws Exception {
            long remaining = deadline - SystemClock.elapsedRealtime();
            assertTrue("Actual atomic save settled", tapReturned > 0 && remaining > 0 && saved.await(remaining, TimeUnit.MILLISECONDS));
            final var currentSaved = new java.util.concurrent.atomic.AtomicBoolean();
            remaining = deadline - SystemClock.elapsedRealtime(); assertTrue("Original Save deadline remains", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, activity -> {
                snapshot(activity, "settlement-current");
                assertSame("Exact current Save Activity", exact.get(), activity);
                assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.sharing.profile.receipt"));
                assertEquals(androidx.test.runner.lifecycle.Stage.RESUMED,
                        androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity));
                assertFalse(activity.isFinishing()); assertFalse(activity.isDestroyed());
                // Saved is shown by the same owner, back in the window.
                assertSame("Saved is shown by the status owner", status.get(), activity.findViewById(R.id.sharing_status));
                assertTrue(status.get().isShown());
                currentSaved.set(statusText(activity).equals(displayedSavedText(activity)));
            }, remaining);
            final byte[] bytes = bytes(target); // An absent target's Official default cannot prove a commit.
            final var installed = bytes == null ? null : SharingServerStore.read(target);
            files("settlement-record", bytes);
            final var expected = SharingServerConfig.custom(SharingServerConfig.official().mailboxUrl(),
                    SharingServerConfig.official().fileRelay().host(), "5001");
            assertTrue("Actual atomic save settled after the real Saving and Saved transitions on the status owner", currentSaved.get() && savingObserved.get());
            if (held) assertTrue("A held Save showed Saving before it completed", savingShown.get());
            assertNotNull("Actual atomic target exists", installed);
            assertEquals(SharingServerConfig.Mode.CUSTOM, installed.mode());
            assertEquals(expected.mailboxUrl(), installed.mailboxUrl());
            assertEquals(expected.mailbox().host(), installed.mailbox().host());
            assertEquals(expected.mailbox().port(), installed.mailbox().port());
            assertEquals(expected.fileRelay().host(), installed.fileRelay().host());
            assertEquals(expected.fileRelay().port(), installed.fileRelay().port());
            assertTrue("Complete pair and feedback observed by original Save deadline", SystemClock.elapsedRealtime() < deadline);
        }
        void capture(String stage) { BoundedActivityAction.onActivity(scenario, activity -> snapshot(activity, stage)); }
        private void snapshot(Activity activity, String stage) {
            assertTrue("Bounded UI evidence", snapshots++ < 6);
            final var item = item(stage); put(item, "same_instance", activity == exact.get());
            put(item, "intent_receipt", activity.getIntent().getStringExtra("purl.test.sharing.profile.receipt"));
            put(item, "lifecycle", androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity).name());
            put(item, "finishing", activity.isFinishing()); put(item, "destroyed", activity.isDestroyed());
            put(item, "orientation", activity.getResources().getConfiguration().orientation); put(item, "font", activity.getResources().getConfiguration().fontScale);
            put(item, "mode", checkedMode(activity));
            for (final int id : new int[]{R.id.sharing_mailbox, R.id.sharing_host, R.id.sharing_port}) {
                final EditText field = activity.findViewById(id); final var value = new org.json.JSONObject();
                put(value, "text", field.getText().toString()); put(value, "enabled", field.isEnabled());
                put(value, "error", fieldError(activity, id) == null ? org.json.JSONObject.NULL : fieldError(activity, id).toString()); put(item, Integer.toString(id), value);
            }
            final View button = activity.findViewById(R.id.sharing_save); final var bounds = new android.graphics.Rect();
            final int[] location = new int[2]; button.getLocationOnScreen(location);
            put(item, "save_enabled", button.isEnabled()); put(item, "save_has_listener", button.hasOnClickListeners());
            put(item, "save_global_visible", button.getGlobalVisibleRect(bounds)); put(item, "save_visible_rect", bounds.toShortString());
            put(item, "save_x", location[0]); put(item, "save_y", location[1]); put(item, "save_width", button.getWidth()); put(item, "save_height", button.getHeight());
            final View root = activity.findViewById(R.id.sharing_main); final View scroll = activity.findViewById(R.id.sharing_scroll);
            put(item, "root_width", root.getWidth()); put(item, "root_height", root.getHeight());
            put(item, "root_padding", root.getPaddingLeft()+","+root.getPaddingTop()+","+root.getPaddingRight()+","+root.getPaddingBottom());
            put(item, "scroll_height", scroll.getHeight()); put(item, "scroll_y", scroll.getScrollY());
            final View owner = ((android.view.ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(owner);
            put(item, "inset_owner_padding", owner.getPaddingLeft()+","+owner.getPaddingTop()+","+owner.getPaddingRight()+","+owner.getPaddingBottom());
            put(item, "ime_visible", insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()));
            put(item, "ime_insets", insets == null ? "unavailable" : insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).toString());
            put(item, "system_insets", insets == null ? "unavailable" : insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).toString());
            if (keyboard != null) {
                put(item, "keyboard_animation_observed", keyboard.animationObserved);
                put(item, "keyboard_animation_ended", keyboard.animationEnded);
                put(item, "keyboard_port_focused", keyboard.port.isFocused() && keyboard.port.hasWindowFocus());
                put(item, "keyboard_port_served", keyboard.portServed);
                put(item, "keyboard_explicit_show", keyboard.explicitShowAccepted == null ? "not requested" : keyboard.explicitShowAccepted);
                put(item, "keyboard_active_animations", keyboard.animations.size());
                put(item, "keyboard_stable_frames", keyboard.stableFrames);
                put(item, "keyboard_layout_generation", keyboard.layoutGeneration);
                put(item, "keyboard_owner_bottom_before", keyboard.ownerBottomBeforeKeyboard);
                put(item, "keyboard_owner_bottom", keyboard.bottomOnScreen(owner));
                put(item, "keyboard_viewport_bottom", keyboard.bottomOnScreen(scroll));
            }
            put(item, "status", statusText(activity));
            put(item, "status_in_window", activity.findViewById(R.id.sharing_status) == statusOwner(activity));
            put(item, "transition_count", transitionCount); put(item, "dropped_transitions", droppedTransitions);
            put(item, "saving_observed", savingObserved.get()); put(item, "saving_shown", savingShown.get()); put(item, "held_completion", held); put(item, "tap_returned", tapReturned); put(item, "deadline", deadline);
            emit(item);
        }
        void files(String stage) throws Exception { files(stage, bytes(target)); }
        private void files(String stage, byte[] targetBytes) throws Exception {
            final var item = item(stage); put(item, "target", record(targetBytes));
            final var pending = SharingServerStore.pending(target); put(item, "pending_directory", pending.isDirectory());
            put(item, "pending", pending.isDirectory() ? "directory; not read" : record(bytes(pending))); emit(item);
        }
        private static byte[] bytes(File file) throws Exception {
            final java.io.InputStream input;
            try { input = Files.newInputStream(file.toPath()); }
            catch (java.nio.file.NoSuchFileException absent) { return null; }
            try (final var stream = input; final var output = new java.io.ByteArrayOutputStream()) {
                final byte[] chunk = new byte[128]; int count;
                while ((count = stream.read(chunk, 0, Math.min(chunk.length, SharingServerStore.RECORD_LIMIT + 1 - output.size()))) != -1) {
                    assertTrue("Bounded actual record read", count > 0); output.write(chunk, 0, count);
                    assertTrue("Actual record respects RECORD_LIMIT", output.size() <= SharingServerStore.RECORD_LIMIT);
                }
                return output.toByteArray();
            }
        }
        private static Object record(byte[] bytes) throws Exception {
            if (bytes == null) return "absent; not a commit";
            final var item = new org.json.JSONObject(); put(item, "bytes", bytes.length);
            put(item, "base64", java.util.Base64.getEncoder().encodeToString(bytes));
            put(item, "sha256_base64", java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
            return item;
        }
        private org.json.JSONObject item(String stage) {
            final var item = new org.json.JSONObject(); put(item, "stage", stage); put(item, "locale", locale);
            put(item, "receipt", receipt); put(item, "elapsed", SystemClock.elapsedRealtime()); return item;
        }
        private static void put(org.json.JSONObject item, String key, Object value) {
            try { item.put(key, value); } catch (org.json.JSONException failure) { throw new AssertionError(failure); }
        }
        private static void emit(org.json.JSONObject item) {
            final byte[] bytes = item.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (bytes.length <= 3000) android.util.Log.i(TAG, item.toString());
            else {
                // Bounded ASCII chunks avoid Android Log's per-entry byte truncation.
                final String record = java.util.UUID.randomUUID().toString();
                final int parts = (bytes.length + 2099) / 2100;
                if (parts > 32) { android.util.Log.i(TAG, "unavailable oversized evidence record " + record + " bytes=" + bytes.length); return; }
                for (int part = 0; part < parts; part++) {
                    final byte[] chunk = java.util.Arrays.copyOfRange(bytes, part * 2100, Math.min(bytes.length, (part + 1) * 2100));
                    android.util.Log.i(TAG, "chunk " + record + " " + part + "/" + parts + " " + java.util.Base64.getEncoder().encodeToString(chunk));
                }
            }
        }
        @Override public void close() throws Exception {
            onMain(() -> {
                if (keyboard != null) keyboard.close();
                if (status.get() != null) { status.get().removeTextChangedListener(observer); status.get().removeOnAttachStateChangeListener(attachment); }
            });
        }
    }
    /** Readiness evidence only; the later physical action still enforces its unchanged90% constraint. */
    private static final class KeyboardReadiness {
        private final Activity activity;
        // The window-inset owner is the Activity's content container: AppearanceActivity applies system-bar and keyboard
        // insets as its padding (the top inset is the status band). The screen's own root has a header and may pin the Save
        // area, so readiness is measured as "the whole scroller viewport lies above the keyboard", not as root padding.
        private final View owner, root, scroll;
        private final EditText port;
        private final InputMethodManager input;
        private final int ownerBottomBeforeKeyboard;
        private final int[] screenPosition = new int[2];
        private final CountDownLatch settled = new CountDownLatch(1);
        private final java.util.Set<Object> animations = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        private boolean animationObserved, animationEnded, sampling, closed;
        private boolean portServed;
        private Boolean explicitShowAccepted;
        private int stableFrames, layoutGeneration;
        private String previousGeometry;
        private long deadline;
        private final View.OnLayoutChangeListener layout = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> layoutGeneration++;
        private final Runnable frame = this::sample;
        KeyboardReadiness(Activity activity) {
            this.activity = activity;
            owner = ((android.view.ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
            root = activity.findViewById(R.id.sharing_main); scroll = activity.findViewById(R.id.sharing_scroll);
            port = activity.findViewById(R.id.sharing_port);
            input = activity.getSystemService(InputMethodManager.class);
            ownerBottomBeforeKeyboard = bottomOnScreen(owner);
            owner.addOnLayoutChangeListener(layout); root.addOnLayoutChangeListener(layout); scroll.addOnLayoutChangeListener(layout);
            if (Build.VERSION.SDK_INT >= 30) Api30Keyboard.observe(owner, this);
        }
        void await(ActivityScenario<Activity> scenario) throws Exception {
            deadline = SystemClock.elapsedRealtime() + 5000;
            long remaining = deadline - SystemClock.elapsedRealtime(); assertTrue("Original keyboard deadline", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, current -> {
                assertSame(activity, current); sampling = true; root.postOnAnimation(frame);
            }, remaining);
            remaining = deadline - SystemClock.elapsedRealtime();
            assertTrue("Actual keyboard animation/layout settles within original five seconds", remaining > 0 && settled.await(remaining, TimeUnit.MILLISECONDS));
            remaining = deadline - SystemClock.elapsedRealtime(); assertTrue("Original keyboard deadline", remaining > 0);
            crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, current -> {
                assertSame(activity, current); assertFalse(closed); assertTrue(ready());
            }, remaining);
        }
        private boolean ready() {
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(owner);
            if (!portServed || !port.isFocused() || !port.hasWindowFocus()
                    || insets == null || !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                    || owner.isLayoutRequested() || root.isLayoutRequested() || scroll.isLayoutRequested()
                    || root.getHeight() <= 0 || scroll.getHeight() <= 0 || stableFrames < 2 || !animations.isEmpty()) return false;
            final var viewport = new android.graphics.Rect();
            if (!scroll.getGlobalVisibleRect(viewport) || viewport.height() != scroll.getHeight()) return false;
            if (Build.VERSION.SDK_INT == 30 && !animationObserved) {
                // Android 11 can resize the actual window without delivering an animation or padding to the owner.
                final int imeInset = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
                final int imeTop = activity.getWindowManager().getCurrentWindowMetrics().getBounds().bottom - imeInset;
                final int ownerBottom = bottomOnScreen(owner);
                return imeInset > 0 && ownerBottom < ownerBottomBeforeKeyboard && ownerBottom <= imeTop
                        && bottomOnScreen(scroll) <= imeTop;
            }
            final var space = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout() | androidx.core.view.WindowInsetsCompat.Type.ime());
            final var frame = new android.graphics.Rect();
            return animationObserved && animationEnded && owner.getPaddingLeft() == space.left
                    && owner.getPaddingRight() == space.right && owner.getPaddingBottom() == space.bottom
                    && owner.getGlobalVisibleRect(frame) && viewport.bottom <= frame.bottom - space.bottom;
        }
        private int bottomOnScreen(View view) {
            view.getLocationOnScreen(screenPosition);
            return screenPosition[1] + view.getHeight();
        }
        private void sample() {
            if (closed || !sampling || SystemClock.elapsedRealtime() >= deadline) return;
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
            portServed = port.hasWindowFocus() && port.isFocused() && input.isActive(port);
            if (portServed && explicitShowAccepted == null && animations.isEmpty()
                    && insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())) {
                explicitShowAccepted = input.showSoftInput(port, 0);
            }
            final String geometry = owner.getHeight()+":"+owner.getPaddingLeft()+":"+owner.getPaddingRight()+":"+owner.getPaddingBottom()+":"+root.getWidth()+":"+root.getHeight()+":"+scroll.getWidth()+":"+scroll.getHeight()+":"+bottomOnScreen(owner)+":"+bottomOnScreen(scroll)+":"+layoutGeneration+":"+(insets == null ? "missing" : insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())+":"+insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()));
            stableFrames = geometry.equals(previousGeometry) ? stableFrames + 1 : 1; previousGeometry = geometry;
            if (ready()) { sampling = false; settled.countDown(); }
            else root.postOnAnimation(frame);
        }
        void close() {
            closed = true; sampling = false; root.removeCallbacks(frame);
            owner.removeOnLayoutChangeListener(layout); root.removeOnLayoutChangeListener(layout); scroll.removeOnLayoutChangeListener(layout);
            if (Build.VERSION.SDK_INT >= 30) Api30Keyboard.clear(owner);
        }
    }
    @androidx.annotation.RequiresApi(30)
    private static final class Api30Keyboard {
        static void observe(View root, KeyboardReadiness state) {
            root.setWindowInsetsAnimationCallback(new android.view.WindowInsetsAnimation.Callback(android.view.WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                @Override public void onPrepare(android.view.WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & (android.view.WindowInsets.Type.ime() | android.view.WindowInsets.Type.systemBars())) != 0) {
                        assertTrue("Bounded actual animation identities", state.animations.size() < 16);
                        state.animations.add(animation);
                        if ((animation.getTypeMask() & android.view.WindowInsets.Type.ime()) != 0) state.animationObserved = true;
                    }
                }
                @Override public android.view.WindowInsets onProgress(android.view.WindowInsets insets, java.util.List<android.view.WindowInsetsAnimation> running) { return insets; }
                @Override public void onEnd(android.view.WindowInsetsAnimation animation) {
                    if (state.animations.remove(animation) && (animation.getTypeMask() & android.view.WindowInsets.Type.ime()) != 0) state.animationEnded = true;
                }
            });
        }
        static void clear(View root) { root.setWindowInsetsAnimationCallback(null); }
    }
    @Test public void ownSavedFeedbackSurvivesRealCallbackBeforeWorkerLeaseRelease() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
        final var scenario = launch(SharingServersActivity.class); ready(scenario);
        draft(scenario, "wss://callback-first.example/v1", "callback-first-file.example", "5001");
        final Activity screen = read(scenario, activity -> activity);
        final var lockField = SharingServerSaveGate.class.getDeclaredField("LOCK"); lockField.setAccessible(true);
        final Object lock = lockField.get(null); // Our own application field; no Android hidden API.
        final var executorField = SharingServersActivity.class.getDeclaredField("files"); executorField.setAccessible(true);
        final var executor = (java.util.concurrent.ExecutorService) executorField.get(screen);
        final var deadline = new java.util.concurrent.atomic.AtomicLong();
        final var physical = click();
        onView(withId(R.id.sharing_save)).perform(closeSoftKeyboard(), revealSave(), new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<View> getConstraints() { return physical.getConstraints(); }
            @Override public String getDescription() { return "Same physical Save; hold own gate release until real UI completion"; }
            @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                assertSame(screen.findViewById(R.id.sharing_save), view);
                synchronized (lock) {
                    physical.perform(controller, view); // Exactly one actual default physical click.
                    deadline.set(SystemClock.elapsedRealtime() + 5000);
                    final TextView status = statusOwner(screen);
                    while (!status.getText().toString().equals(displayedSavedText(screen))) {
                        final long remaining = deadline.get() - SystemClock.elapsedRealtime();
                        assertTrue("Original Save deadline", remaining > 0);
                        controller.loopMainThreadForAtLeast(Math.min(25, remaining));
                    }
                    assertTrue("Worker finally cannot close our held gate yet", SharingServerSaveGate.isBusy());
                    try {
                        final var feedback = SharingServersActivity.class.getDeclaredField("pendingFeedback"); feedback.setAccessible(true);
                        assertFalse("Own terminal feedback must not retain another-owner pending state", feedback.getBoolean(screen));
                        final var actual = SharedPreferencesUtils.getSharingServerConfig(context);
                        assertEquals("wss://callback-first.example:443/v1", actual.mailboxUrl());
                        assertEquals("callback-first-file.example:5001", actual.fileRelay().authority());
                    } catch (java.io.IOException | ReflectiveOperationException failure) { throw new AssertionError(failure); }
                    assertTrue("Complete actual pair while lease still owned", SystemClock.elapsedRealtime() < deadline.get());
                } // Always release Main-held lock before worker barrier/fixture cleanup.
            }
        });
        long remaining = deadline.get() - SystemClock.elapsedRealtime(); assertTrue("Original Save deadline", remaining > 0);
        executor.submit(() -> { }).get(remaining, TimeUnit.MILLISECONDS); // Actual save finally/release has completed.
        remaining = deadline.get() - SystemClock.elapsedRealtime(); assertTrue("Original Save deadline", remaining > 0);
        crypto.crab.app.purl.SharingServersDeadlineBridge.onActivity(scenario, activity -> {
            assertSame(screen, activity); assertFalse(SharingServerSaveGate.isBusy());
            assertEquals("Release observer preserves own terminal Saved", displayedSavedText(activity),
                    statusText(activity));
            assertTrue(activity.findViewById(R.id.sharing_save).isEnabled());
            assertTrue(activity.findViewById(R.id.sharing_restore).isEnabled());
        }, remaining);
        assertTrue("Stable terminal feedback by original deadline", SystemClock.elapsedRealtime() < deadline.get());
    }
    @Test public void realPastedOversizeEndpointNeverSavesAValidClippedPrefix() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
        final var before = Files.readAllBytes(authority.toPath()); final var scenario = launch(SharingServersActivity.class); ready(scenario);
        final var prefix = "wss://relay.example:443/";
        final var maximum = prefix + "a".repeat(SharingServerConfig.MAILBOX_LIMIT - prefix.length());
        draft(scenario, maximum, "file.example", "5001");
        assertTrue(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
        for (final var value : new String[]{maximum + "b", maximum + "b".repeat(10000), maximum + "b\ud83d\ude00tail"}) {
            paste(scenario, R.id.sharing_mailbox, value);
            assertTrue(read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_mailbox)).length()) > SharingServerConfig.MAILBOX_LIMIT);
            assertTrue(read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_mailbox)).length()) <= SharingServerConfig.MAILBOX_LIMIT + 2);
            assertNotNull(read(scenario, activity -> fieldError(activity, R.id.sharing_mailbox)));
            assertFalse(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
            assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        }
        draft(scenario, "wss://relay.example/v1", "file.example", "5001");
        for (final var value : new String[]{"a".repeat(256), "a".repeat(256) + "\ud83d\ude00tail", "a".repeat(10000)}) {
            paste(scenario, R.id.sharing_host, value);
            assertTrue(read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_host)).length()) > SharingServerConfig.FILE_HOST_LIMIT);
            assertTrue(read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_host)).length()) <= SharingServerConfig.FILE_HOST_LIMIT + 2);
            assertNotNull(read(scenario, activity -> fieldError(activity, R.id.sharing_host)));
            assertFalse(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
            assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        }
    }
    @Test public void pastedInvalidPortCharactersReachTheParserWithoutDigitStripping() throws Exception {
        assertTrue(SharedPreferencesUtils.setSharingServerConfig(context, SharingServerConfig.official()));
        final var before = Files.readAllBytes(authority.toPath()); final var scenario = launch(SharingServersActivity.class); ready(scenario);
        draft(scenario, "wss://relay.example/v1", "file.example", "5001");
        for (final var value : new String[]{"4x001", "+4001", "4.001", "4001 ", "４００１"}) {
            paste(scenario, R.id.sharing_port, value);
            assertEquals(value, read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_port)).getText().toString()));
            assertNotNull(read(scenario, activity -> fieldError(activity, R.id.sharing_port)));
            assertFalse(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
            assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        }
        paste(scenario, R.id.sharing_port, "0".repeat(10000) + "1");
        assertTrue(read(scenario, activity -> ((EditText) activity.findViewById(R.id.sharing_port)).length()) > SharingServerConfig.MAILBOX_LIMIT);
        assertNotNull(read(scenario, activity -> fieldError(activity, R.id.sharing_port)));
        assertFalse(read(scenario, activity -> activity.findViewById(R.id.sharing_save).isEnabled()));
        assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
    }
    private void observeCanonicalSave(ActivityScenario<Activity> scenario, String phase) {
        // One bounded view read per phase; no retry/scroll substitution or persistence-assertion waiver.
        try { read(scenario, activity -> {
            final View save = activity.findViewById(R.id.sharing_save);
            final android.widget.ScrollView scroll = activity.findViewById(R.id.sharing_scroll);
            final var visible = new android.graphics.Rect(); final boolean globallyVisible = save.getGlobalVisibleRect(visible);
            final View focus = activity.getCurrentFocus();
            final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(activity.findViewById(R.id.sharing_main));
            android.util.Log.i("PurlSharingUiProbe", "phase=" + phase + " elapsed=" + SystemClock.elapsedRealtime()
                    + " sdk=" + Build.VERSION.SDK_INT + " orientation=" + activity.getResources().getConfiguration().orientation
                    + " font=" + activity.getResources().getConfiguration().fontScale + " scrollY=" + scroll.getScrollY()
                    + " scrollHeight=" + scroll.getHeight() + " contentHeight=" + scroll.getChildAt(0).getHeight()
                    + " saveShown=" + save.isShown() + " saveEnabled=" + save.isEnabled() + " globalVisible=" + globallyVisible
                    + " visibleRect=" + visible.toShortString() + " focusId=" + (focus == null ? -1 : focus.getId())
                    + " ime=" + (insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())));
            return true;
        }); } catch (RuntimeException | Error observationFailure) {
            android.util.Log.w("PurlSharingUiProbe", "phase=" + phase + " observationFailure=" + observationFailure.getClass().getSimpleName());
        }
    }
    private void paste(ActivityScenario<Activity> scenario, int id, String value) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final EditText field = activity.findViewById(id);
            ((CompoundButton) activity.findViewById(R.id.sharing_custom)).setChecked(true);
            field.requestFocus(); field.selectAll();
            final var clipboard = (android.content.ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (!pasted) { previousClip = clipboard.getPrimaryClip(); pasted = true; }
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Sharing endpoint test", value));
            assertTrue("Actual EditText context-menu paste", field.onTextContextMenuItem(android.R.id.paste));
        });
    }
    static android.content.Intent profileIntent(Context context) {
        return new android.content.Intent(context, SharingServersActivity.class)
                .putExtra("purl.test.sharing.profile.receipt", java.util.UUID.randomUUID().toString());
    }
    private ActivityScenario<Activity> launch(Class<?> activity) throws Exception {
        final var intent = activity == SharingServersActivity.class ? profileIntent(context) : new android.content.Intent(context, activity);
        final ActivityScenario<Activity> scenario = ActivityScenario.launch(intent); scenarios.add(scenario);
        if (activity == SharingServersActivity.class) requestProfileOrientation(scenario, intent, intent.getStringExtra("purl.test.sharing.profile.receipt"));
        return scenario;
    }
    private static <T> T read(ActivityScenario<Activity> scenario, Function<Activity,T> function) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> result.set(function.apply(activity))); return result.get();
    }
    /** The screen's own single-thread worker (a private field of the real Activity), as the lifetime test reads it. */
    private static java.util.concurrent.ExecutorService executor(SharingServersActivity activity) {
        try { final var field = SharingServersActivity.class.getDeclaredField("files"); field.setAccessible(true); return (java.util.concurrent.ExecutorService) field.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    @Test public void backProtectsChangedServerAfterRotationWithoutWriting() throws Exception {
        final var scenario = launch(SharingServersActivity.class);
        ready(scenario);
        draft(scenario, "wss://draft.example/v1", "draft.example", "5001");
        scenario.recreate();
        ready(scenario);
        BoundedActivityAction.onActivity(scenario, a -> a.findViewById(R.id.sharing_back).performClick());
        onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                .check(matches(withText(R.string.draft_keep_editing))).perform(click());
        assertEquals("draft.example", read(scenario, a -> a.<EditText>findViewById(R.id.sharing_host).getText().toString()));
        assertFalse(authority.exists());
    }

    private static void ready(ActivityScenario<Activity> scenario) throws Exception {
        await(() -> read(scenario, activity -> activity.findViewById(R.id.sharing_restore).isEnabled()), "Settings load settled");
    }
    /** The Saved text each skin shows now: Zorro's saved composition, or Clear's short result under its Saved heading. */
    static String displayedSavedText(Activity activity) {
        return activity.getString(((crypto.crab.app.purl.ui.AppearanceActivity)activity).presentation().skin()==Appearance.Skin.ZORRO
                ?R.string.settings_section_server_saved:R.string.settings_section_saved_result);
    }
    private void saved(ActivityScenario<Activity> scenario) throws Exception {
        await(() -> read(scenario, activity -> statusText(activity).equals(displayedSavedText(activity))), "Actual atomic save settled");
    }
    private static void draft(ActivityScenario<Activity> scenario, String url, String host, String port) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            ((CompoundButton) activity.findViewById(R.id.sharing_custom)).setChecked(true);
            ((EditText) activity.findViewById(R.id.sharing_mailbox)).setText(url);
            ((EditText) activity.findViewById(R.id.sharing_host)).setText(host);
            ((EditText) activity.findViewById(R.id.sharing_port)).setText(port);
        });
    }
    private static void await(BooleanSupplier condition, String label) throws Exception {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) { if (condition.getAsBoolean()) return; SystemClock.sleep(40); }
        fail(label);
    }
    private static void finishAndAwaitDestroyed(Activity activity) throws Exception {
        final var destroyed = new CountDownLatch(1);
        final var monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance();
        final androidx.test.runner.lifecycle.ActivityLifecycleCallback observer = (changed, stage) -> {
            if (changed == activity && stage == androidx.test.runner.lifecycle.Stage.DESTROYED) destroyed.countDown();
        };
        try {
            onMain(() -> {
                monitor.addLifecycleCallback(observer);
                if (activity.isDestroyed()) {
                    assertEquals(androidx.test.runner.lifecycle.Stage.DESTROYED, monitor.getLifecycleStageOf(activity));
                    destroyed.countDown();
                } else if (!activity.isFinishing()) activity.finish();
            });
            assertTrue("Exact Activity must reach real destruction", destroyed.await(5, TimeUnit.SECONDS));
            // A later bounded main dispatch also passes the complete lifecycle callback dispatch.
            onMain(() -> {
                assertTrue("Exact Activity is destroyed", activity.isDestroyed());
                assertEquals(androidx.test.runner.lifecycle.Stage.DESTROYED, monitor.getLifecycleStageOf(activity));
            });
        } finally { onMain(() -> monitor.removeLifecycleCallback(observer)); }
    }
    static void requestProfileOrientation(ActivityScenario<Activity> scenario,
            android.content.Intent intent, String receipt) throws Exception {
        final var profile = InstrumentationRegistry.getArguments().getString("purlSharingProfile", "");
        assertTrue(profile.equals("baseline") || profile.equals("large-portrait") || profile.equals("large-landscape"));
        final int requested = profile.equals("large-landscape") ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        final int orientation = profile.equals("large-landscape") ? android.content.res.Configuration.ORIENTATION_LANDSCAPE
                : android.content.res.Configuration.ORIENTATION_PORTRAIT;
        final var resumed = new CountDownLatch(1);
        final var observed = new AtomicReference<Activity>();
        final var ambiguous = new java.util.concurrent.atomic.AtomicBoolean();
        final var monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance();
        final androidx.test.runner.lifecycle.ActivityLifecycleCallback observer = (changed, stage) -> {
            if (stage != androidx.test.runner.lifecycle.Stage.RESUMED || !(changed instanceof SharingServersActivity)
                    || changed.isFinishing() || changed.isDestroyed() || changed.getIntent() == null
                    || !intent.getComponent().equals(changed.getIntent().getComponent())
                    || !receipt.equals(changed.getIntent().getStringExtra("purl.test.sharing.profile.receipt"))
                    || changed.getResources().getConfiguration().orientation != orientation
                    || changed.getRequestedOrientation() != requested) return;
            if (!observed.compareAndSet(null, changed) && observed.get() != changed) ambiguous.set(true);
            resumed.countDown();
        };
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        try {
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.sharing.profile.receipt"));
                monitor.addLifecycleCallback(observer);
                activity.setRequestedOrientation(requested); // One request for this unique locale launch.
                observer.onActivityLifecycleChanged(activity, monitor.getLifecycleStageOf(activity));
            });
            final long remaining = deadline - SystemClock.elapsedRealtime();
            assertTrue("Matching orientation must arrive within five seconds", remaining > 0 && resumed.await(remaining, TimeUnit.MILLISECONDS));
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertFalse("Ambiguous matching profile Activity", ambiguous.get());
                assertSame("Exact resumed instance remains owned by Scenario", observed.get(), activity);
                assertFalse(activity.isFinishing()); assertFalse(activity.isDestroyed());
                assertEquals(receipt, activity.getIntent().getStringExtra("purl.test.sharing.profile.receipt"));
                assertEquals(androidx.test.runner.lifecycle.Stage.RESUMED, monitor.getLifecycleStageOf(activity));
                assertEquals(requested, activity.getRequestedOrientation());
                assertEquals(orientation, activity.getResources().getConfiguration().orientation);
                assertEquals(profile.equals("baseline") ? 1.0f : 1.5f, activity.getResources().getConfiguration().fontScale, 0.02f);
            });
            if (profile.equals("large-landscape")) {
                await(() -> read(scenario, activity -> {
                    final var decor = activity.getWindow().getDecorView();
                    final var bounds = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
                    final int rotation = activity.getDisplay().getRotation();
                    final boolean landscapeReady = activity == observed.get() && activity.hasWindowFocus()
                            && decor.isShown() && !decor.isLayoutRequested() && decor.getHeight() > 0
                            && decor.getWidth() > decor.getHeight() && bounds.width() > bounds.height()
                            && (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270);
                    if (landscapeReady) android.util.Log.i("PurlSharingUiProbe", "Landscape touch window ready: decor="
                            + decor.getWidth() + "x" + decor.getHeight() + " bounds=" + bounds + " rotation=" + rotation);
                    return landscapeReady;
                }), "Focused landscape touch window, display rotation and layout agree");
            }
        } finally { onMain(() -> monitor.removeLifecycleCallback(observer)); }
    }
    private static void onMain(Runnable action) throws Exception {
        final var main = new Handler(Looper.getMainLooper()); final var task = new FutureTask<Void>(() -> { action.run(); return null; });
        assertTrue(main.post(task)); try { task.get(5, TimeUnit.SECONDS); } finally { task.cancel(false); main.removeCallbacks(task); }
    }
    /** Clear pins Save unless a short window reparents it into the page; Zorro scrolls it. */
    private static androidx.test.espresso.ViewAction revealSave() {
        return new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<View> getConstraints() { return org.hamcrest.Matchers.isA(View.class); }
            @Override public String getDescription() { return "Reveal Save if it is outside the visible viewport"; }
            @Override public void perform(androidx.test.espresso.UiController controller, View view) {
                if (!androidx.test.espresso.matcher.ViewMatchers.isDisplayingAtLeast(90).matches(view))
                    scrollTo().perform(controller, view);
            }
        };
    }

}
