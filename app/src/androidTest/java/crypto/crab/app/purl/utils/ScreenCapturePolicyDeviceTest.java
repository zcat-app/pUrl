package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.app.Activity;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Dialog;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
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
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.AboutActivity;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.UserGuideActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.addressbook.BookmarkTransferActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** Opt-in owned package only. Real system capture, not View.draw(Canvas). */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ScreenCapturePolicyDeviceTest {
    private static final int MARKER = Color.rgb(244, 19, 211);
    private Context context;
    private boolean oldPolicy, oldTor;
    private String oldLanguage;
    private RealmConfiguration oldRealm, fixtureRealm;
    private File pendingBlocker;
    private ClipData previousClipboard;
    private boolean clipboardTouched;
    private AccessibilityServiceInfo originalServiceInfo;
    private final List<ActivityScenario<Activity>> scenarios = new ArrayList<>();

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Only a disposable screen-capture test package may change settings", context.getPackageName().endsWith(".screencapture"));
        final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        originalServiceInfo = automation.getServiceInfo();
        final var info = automation.getServiceInfo(); info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
        oldPolicy = SharedPreferencesUtils.isAppProtectScreenContent(context);
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppLanguage(context, "en");
        assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, true));
        oldRealm = Realm.getDefaultConfiguration();
        final File directory = Files.createTempDirectory(context.getCacheDir().toPath(), "p050-realm-").toFile();
        fixtureRealm = new RealmConfiguration.Builder().directory(directory).name("fixture.realm")
                .schemaVersion(1).allowWritesOnUiThread(true).build();
        Realm.setDefaultConfiguration(fixtureRealm);
    }

    @After public void after() throws Exception {
        try {
            if (clipboardTouched && !scenarios.isEmpty()) BoundedActivityAction.onActivity(scenarios.get(scenarios.size()-1), this::restoreClipboard);
            for (int i = scenarios.size() - 1; i >= 0; i--) {
                final var scenario = scenarios.get(i);
                BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close();
            }
        } finally {
            if (originalServiceInfo != null) InstrumentationRegistry.getInstrumentation().getUiAutomation().setServiceInfo(originalServiceInfo);
            if (pendingBlocker != null) {
                Files.deleteIfExists(new File(pendingBlocker, "blocker").toPath());
                Files.deleteIfExists(pendingBlocker.toPath());
            }
            if (oldRealm != null) Realm.setDefaultConfiguration(oldRealm);
            if (fixtureRealm != null) Realm.deleteRealm(fixtureRealm);
            if (context != null && context.getPackageName().endsWith(".screencapture")) {
                assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldPolicy));
                SharedPreferencesUtils.setAppUseTor(context, oldTor);
                SharedPreferencesUtils.setAppLanguage(context, oldLanguage);
            }
        }
    }

    @Test public void renderedActivitiesStartProtectedAndRecreationUsesTheAcceptedChoice() throws Exception {
        for (Class<?> type : new Class<?>[]{MainActivity.class, PurlActivity.class,
                AddressBookActivity.class, AddressBookDetailActivity.class, BookmarkTransferActivity.class,
                SettingsActivity.class, UserGuideActivity.class, AboutActivity.class, WebActivity.class}) {
            final var scenario = launch(type);
            assertTrue(read(scenario, activity -> secure(activity.getWindow())));
            BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); scenarios.remove(scenario);
        }
        final var editor = launch(PurlActivity.class);
        final Activity original = read(editor, Function.identity());
        set(false, editor);
        assertSame(original, read(editor, Function.identity()));
        editor.recreate();
        assertFalse(read(editor, activity -> secure(activity.getWindow())));
        set(true, editor);
        assertTrue(read(editor, activity -> secure(activity.getWindow())));
    }

    @Test public void aRealSettingsActionUpdatesTwoExistingActivityOwnersWithoutRecreatingDraft() throws Exception {
        final var editor = launch(PurlActivity.class);
        final Activity owner = read(editor, Function.identity());
        BoundedActivityAction.onActivity(editor, activity -> ((EditText) activity.findViewById(R.id.original_url)).setText("https://example.invalid/P050_RETAINED"));
        // ActivityScenario adds CLEAR_TASK; MULTIPLE_TASK keeps the already-owned editor alive.
        final var settings = launch(new Intent(context, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        final Activity settingsOwner = read(settings, Function.identity());
        assertNotEquals(owner.getTaskId(), settingsOwner.getTaskId());
        assertSame(owner, read(editor, Function.identity()));
        BoundedActivityAction.onActivity(editor, activity -> {
            assertFalse(activity.isDestroyed()); assertFalse(activity.isFinishing());
            assertTrue(registered(activity.getWindow()));
            assertEquals("https://example.invalid/P050_RETAINED", ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
        });
        BoundedActivityAction.onActivity(settings, activity -> {
            assertFalse(activity.isDestroyed()); assertFalse(activity.isFinishing());
            assertTrue(registered(activity.getWindow()));
        });
        onView(withId(R.id.settings_protection_open)).perform(scrollTo(), click());
        onView(withId(R.id.screen_capture_switch)).perform(scrollTo(), click());
        await(() -> read(settings, activity -> !ScreenCapturePolicy.isPending()), "Actual Settings save settles");
        assertFalse(SharedPreferencesUtils.isAppProtectScreenContent(context));
        assertFalse(read(editor, activity -> secure(activity.getWindow())));
        assertFalse(read(settings, activity -> secure(activity.getWindow())));
        assertSame(owner, read(editor, Function.identity())); assertSame(settingsOwner, read(settings, Function.identity()));
        assertEquals("https://example.invalid/P050_RETAINED", read(editor, activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
        set(true, settings);
        assertTrue(read(editor, activity -> secure(activity.getWindow())));
        assertTrue(read(settings, activity -> secure(activity.getWindow())));
        // Two retained owners in distinct tasks; this is not a simultaneous split-screen observation.
        BoundedActivityAction.finishBeforeClose(settings).close(); settings.close(); scenarios.remove(settings);
        await(() -> read(editor, activity -> activity.hasWindowFocus()
                && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                    == androidx.test.runner.lifecycle.Stage.RESUMED), "Actual original editor resumes after Settings finishes");
        assertSame(owner, read(editor, Function.identity()));
        assertEquals("https://example.invalid/P050_RETAINED", read(editor,
                activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
        assertTrue(read(editor, activity -> secure(activity.getWindow())));
    }

    @Test public void actualBookmarkDialogUpdatesWithoutRecreationAndDetachesWithoutGc() throws Exception {
        final String url = "https://example.invalid/p050-dialog";
        final var record = new UrlRecord(); record.url = url; record.name = "Synthetic bookmark";
        record.topic = "P050"; record.description = "Synthetic description";
        assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record));
        final var intent = new Intent(context, AddressBookDetailActivity.class)
                .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL, url)
                .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true);
        final var scenario = launch(intent);
        final Activity owner = read(scenario, Function.identity());
        final Window ownerWindow = owner.getWindow();
        BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.remove_address).performClick());
        final Dialog dialog = read(scenario, activity -> dialog(activity, "deleteDialog"));
        assertNotNull(dialog);
        assertTrue(read(scenario, activity -> dialog.isShowing() && secure(dialog.getWindow())));
        set(false, scenario);
        assertSame(owner, read(scenario, Function.identity()));
        assertTrue(read(scenario, activity -> dialog.isShowing()));
        assertFalse(read(scenario, activity -> secure(dialog.getWindow()) || secure(activity.getWindow())));
        assertEquals("Synthetic bookmark", read(scenario, activity -> ((EditText) activity.findViewById(R.id.add_name)).getText().toString()));
        BoundedActivityAction.onActivity(scenario, activity -> dialog.dismiss());
        await(() -> read(scenario, activity -> !registered(dialog.getWindow())), "Actual dialog detach removes registry entry");
        BoundedActivityAction.onActivity(scenario, activity -> activity.findViewById(R.id.remove_address).performClick());
        final Dialog next = read(scenario, activity -> dialog(activity, "deleteDialog"));
        assertNotSame(dialog, next); assertFalse(read(scenario, activity -> secure(next.getWindow())));
        set(true, scenario);
        assertTrue(read(scenario, activity -> secure(next.getWindow())));
        BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); scenarios.remove(scenario);
        assertFalse(registeredOnMain(ownerWindow));
    }

    @Test public void realPendingWriteFailureKeepsOldOwnersAndANewViewerProtected() throws Exception {
        final var settings = launch(SettingsActivity.class);
        final Activity owner = read(settings, Function.identity());
        final int originalTask = read(settings, Activity::getTaskId);
        final File authority = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
        pendingBlocker = ScreenCaptureStore.pending(authority);
        assertTrue(pendingBlocker.mkdir()); Files.write(new File(pendingBlocker, "blocker").toPath(), new byte[]{1});
        final byte[] before = Files.readAllBytes(authority.toPath());
        BoundedActivityAction.onActivity(settings, activity -> ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).performClick());
        await(() -> read(settings, activity -> !ScreenCapturePolicy.isPending()), "Failed setting write settles");
        assertTrue(read(settings, activity -> ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked()));
        assertEquals(context.getString(R.string.screen_capture_save_failed), read(settings,
                activity -> ((TextView) activity.findViewById(R.id.screen_capture_status)).getText().toString()));
        assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        assertTrue(ScreenCaptureStore.read(new File(authority.getPath())));
        assertTrue(SharedPreferencesUtils.setAppUseSafeBrowsing(context, SharedPreferencesUtils.isAppUseSafeBrowsing(context)));
        // URL absent: local import, no online request. Keep the failed-write owner in its own task.
        final var viewer = launch(new Intent(context, WebActivity.class).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        assertNotEquals(owner.getTaskId(), read(viewer, Activity::getTaskId).intValue());
        assertSame(owner, read(settings, Function.identity()));
        BoundedActivityAction.onActivity(settings, activity -> {
            assertFalse(activity.isDestroyed()); assertFalse(activity.isFinishing());
            assertTrue(registered(activity.getWindow())); assertTrue(secure(activity.getWindow()));
            assertTrue(((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked());
        });
        BoundedActivityAction.onActivity(viewer, activity -> {
            assertFalse(activity.isDestroyed()); assertFalse(activity.isFinishing());
            assertTrue(registered(activity.getWindow())); assertTrue(secure(activity.getWindow()));
        });
        BoundedActivityAction.finishBeforeClose(viewer).close(); viewer.close(); scenarios.remove(viewer);
        await(() -> read(settings, activity -> activity.hasWindowFocus()
                && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                    == androidx.test.runner.lifecycle.Stage.RESUMED), "Actual failed-write Settings resumes before recreation");
        assertSame(owner, read(settings, Function.identity()));
        settings.recreate();
        final Activity recreated = read(settings, Function.identity());
        assertNotSame(owner, recreated);
        BoundedActivityAction.onActivity(settings, activity -> {
            assertTrue(owner.isDestroyed()); assertEquals(originalTask, activity.getTaskId());
        });
        assertTrue(read(settings, activity -> secure(activity.getWindow())));
        assertTrue(read(settings, activity -> ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked()));
        assertArrayEquals(before, Files.readAllBytes(authority.toPath()));
        assertTrue(SharedPreferencesUtils.isAppProtectScreenContent(context));
    }

    @Test public void systemScreenshotContainsOffControlAndExcludesProtectedPixelsWithoutLosingDraft() throws Exception {
        final var scenario = launch(PurlActivity.class);
        final Activity original = read(scenario, Function.identity());
        BoundedActivityAction.onActivity(scenario, activity -> {
            ((EditText) activity.findViewById(R.id.original_url)).setText("https://example.invalid/?x=1");
            activity.findViewById(R.id.original_url).clearFocus();
            final var marker = new View(activity); marker.setBackgroundColor(MARKER);
            final int height = (int) (80 * activity.getResources().getDisplayMetrics().density);
            ((FrameLayout) activity.findViewById(android.R.id.content)).addView(marker,
                    new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height));
        });
        set(false, scenario);
        await(() -> markerPixels() > 200, "Actual system screenshot off positive control");
        set(true, scenario);
        await(() -> markerPixels() == 0, "Actual system screenshot excludes secure surface");
        assertSame(original, read(scenario, Function.identity()));
        assertEquals("https://example.invalid/?x=1", read(scenario,
                activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
        set(false, scenario);
        await(() -> markerPixels() > 200, "Reversible capture positive control");
    }

    @Test public void actualEditorSelectionToolbarDoesNotRemainCapturableAfterEnabling() throws Exception {
        final var scenario = launch(PurlActivity.class);
        set(false, scenario);
        try {
            BoundedActivityAction.onActivity(scenario, activity -> {
                final var clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                previousClipboard = clipboard.getPrimaryClip(); clipboardTouched = true;
                clipboard.setPrimaryClip(ClipData.newPlainText("P050", "P050_PRIVATE_PASTE_HJQ482"));
                final EditText field = AppearanceTestViews.originalEditor(activity);
                field.setText("https://example.invalid/P050_PRIVATE_SELECTION");
                assertTrue(field.requestFocus());
                field.requestRectangleOnScreen(new android.graphics.Rect(0, 0, field.getWidth(), field.getHeight()), true);
            });
            await(() -> read(scenario, activity -> {
                final EditText field = activity.findViewById(R.id.original_url);
                return activity.hasWindowFocus() && field.isShown() && field.isFocused()
                        && field.getLayout() != null && field.getLayout().getText().toString().equals(field.getText().toString());
            }), "Actual focused editor text layout ready for native selection");
            final var automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            final var editorFocus = automation.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            assertNotNull("The real editor holds input focus", editorFocus);
            final int editorWindow;
            try {
                assertEquals(context.getPackageName(), String.valueOf(editorFocus.getPackageName()));
                assertTrue("Original editor owns the focused accessibility window",
                        String.valueOf(editorFocus.getViewIdResourceName()).endsWith(":id/original_url"));
                editorWindow = editorFocus.getWindowId();
            } finally { editorFocus.recycle(); }
            final float[] point = read(scenario, activity -> {
                final EditText field = activity.findViewById(R.id.original_url);
                assertTrue(field.isShown()); assertTrue(field.isFocused());
                final var layout = field.getLayout(); assertNotNull("Actual editor text layout", layout);
                final int offset = field.getText().toString().indexOf("PRIVATE_SELECTION") + 3;
                assertTrue(offset >= 3 && offset < field.length());
                final int line = layout.getLineForOffset(offset);
                final int[] position = new int[2]; field.getLocationOnScreen(position);
                final float x = position[0] + field.getCompoundPaddingLeft() + layout.getPrimaryHorizontal(offset) - field.getScrollX();
                final float y = position[1] + field.getExtendedPaddingTop()
                        + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f - field.getScrollY();
                final android.graphics.Rect visible = new android.graphics.Rect();
                assertTrue(field.getGlobalVisibleRect(visible)); assertTrue("Measured text point lies in the real viewport", visible.contains((int) x, (int) y));
                return new float[]{x, y};
            });
            ScreenCapturePixelProbe.touch(point[0], point[1], true);
            await(() -> read(scenario, activity -> {
                final EditText field = activity.findViewById(R.id.original_url);
                return field.isInTouchMode() && field.getSelectionEnd() > field.getSelectionStart();
            }), "Actual touch selects native editor text");
            final var measured = new AtomicReference<ScreenCapturePixelProbe.WindowLabel>();
            await(() -> {
                measured.set(ScreenCapturePixelProbe.exactPopupTextBounds(context, "Paste", editorWindow));
                return measured.get() != null;
            }, "The real selection toolbar exposes Paste in a separate window");
            final var paste = measured.get();
            final var bounds = paste.bounds();
            final Bitmap off = ScreenCapturePixelProbe.capture(context, "selection-off");
            try {
                final Bitmap positive = ScreenCapturePixelProbe.capture(context, "selection-off-positive");
                try { assertTrue(ScreenCapturePixelProbe.survivingTextEdges(off, positive, bounds) > .9); }
                finally { if (positive != null) positive.recycle(); }
                set(true, scenario);
                await(() -> paste.equals(ScreenCapturePixelProbe.exactPopupTextBounds(context, "Paste", editorWindow)),
                        "The original toolbar label remains accessible at the measured bounds under protection");
                ScreenCapturePixelProbe.awaitMatch(context, "selection-on", off, bounds, false);
                assertEquals(paste, ScreenCapturePixelProbe.exactPopupTextBounds(context, "Paste", editorWindow));
                assertEquals("https://example.invalid/P050_PRIVATE_SELECTION", read(scenario,
                        activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
                set(false, scenario);
                ScreenCapturePixelProbe.awaitMatch(context, "selection-off-restored", off, bounds, true);
                assertEquals(paste, ScreenCapturePixelProbe.exactPopupTextBounds(context, "Paste", editorWindow));
            } finally {
                if (off != null) off.recycle();
                BoundedActivityAction.onActivity(scenario, this::restoreClipboard);
            }
        } catch (AssertionError | Exception failure) {
            try {
                final boolean visible = read(scenario, activity -> !activity.isDestroyed()
                        && activity.getWindow().getDecorView().isShown()
                        && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                            == androidx.test.runner.lifecycle.Stage.RESUMED);
                ScreenCapturePixelProbe.recordFailure(context, "selection", visible, failure);
            } catch (AssertionError | Exception diagnostic) { failure.addSuppressed(diagnostic); }
            throw failure;
        }
    }

    @Test public void localizedControlRendersWithoutWritesAndSupportsKeyboardAndNodeActions() throws Exception {
        for (String language : new String[]{"en", "cs", "es", "ru"}) {
            SharedPreferencesUtils.setAppLanguage(context, language);
            final var scenario = launch(SettingsActivity.class);
            onView(withId(R.id.settings_protection_open)).perform(scrollTo(), click());
            final File file = new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT);
            final long modified = file.lastModified();
            BoundedActivityAction.onActivity(scenario, activity -> {
                final CompoundButton control = activity.findViewById(R.id.screen_capture_switch);
                assertNotNull(AppearanceTestViews.exactVisibleText(activity, R.string.settings_section_protect_content));
                assertEquals(activity.getString(R.string.settings_section_protect_content), control.getText().length() == 0
                        ? String.valueOf(control.getContentDescription()) : control.getText().toString());
                assertTrue(control.isChecked()); assertTrue(control.isEnabled());
                assertTrue(control.getHeight() >= 48 * activity.getResources().getDisplayMetrics().density);
                ((SettingsActivity) activity).renderScreenCaptureSetting();
                assertFalse(ScreenCapturePolicy.isPending());
            });
            assertEquals("Rendering must not write the setting", modified, file.lastModified());
            final var instrumentation = InstrumentationRegistry.getInstrumentation();
            await(() -> read(scenario, Activity::hasWindowFocus), "Actual Settings window has input focus");
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            await(() -> read(scenario, activity -> !activity.findViewById(R.id.screen_capture_switch).isInTouchMode()),
                    "Hardware keyboard leaves touch mode");
            BoundedActivityAction.onActivity(scenario, activity -> {
                final CompoundButton control = activity.findViewById(R.id.screen_capture_switch);
                assertTrue("Keyboard control accepts focus", control.requestFocus());
                assertTrue("Keyboard targets the actual capture control", control.isFocused());
            });
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            final var automation = instrumentation.getUiAutomation();
            await(() -> read(scenario, activity -> !ScreenCapturePolicy.isPending()
                    && !((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked()), "Real keyboard toggles off");
            final var root = automation.getRootInActiveWindow(); assertNotNull(root);
            final var nodes = root.findAccessibilityNodeInfosByViewId(context.getResources().getResourceName(R.id.screen_capture_switch));
            assertEquals(1, nodes.size()); final AccessibilityNodeInfo node = nodes.get(0);
            try {
                assertTrue(node.isCheckable()); assertFalse(node.isChecked());
                assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            } finally { node.recycle(); root.recycle(); }
            await(() -> read(scenario, activity -> !ScreenCapturePolicy.isPending()
                    && ((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked()), "Accessible node toggles on");
            assertTrue(read(scenario, activity -> secure(activity.getWindow())));
            BoundedActivityAction.finishBeforeClose(scenario).close(); scenario.close(); scenarios.remove(scenario);
        }
    }

    private void restoreClipboard(Activity activity) {
        final var clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (previousClipboard != null) clipboard.setPrimaryClip(previousClipboard);
        else if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip();
        else clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
        clipboardTouched = false;
    }

    private ActivityScenario<Activity> launch(Class<?> type) { return launch(new Intent(context, type)); }
    private ActivityScenario<Activity> launch(Intent intent) {
        final ActivityScenario<Activity> scenario = ActivityScenario.launch(intent); scenarios.add(scenario); return scenario;
    }
    private static <T> T read(ActivityScenario<Activity> scenario, Function<Activity,T> value) {
        final var result = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> result.set(value.apply(activity))); return result.get();
    }
    private void set(boolean enabled, ActivityScenario<Activity> scenario) throws Exception {
        BoundedActivityAction.onActivity(scenario, activity -> assertTrue(ScreenCapturePolicy.requestChange(activity, enabled)));
        await(() -> read(scenario, activity -> !ScreenCapturePolicy.isPending()), "Setting operation completed");
        assertEquals(enabled, SharedPreferencesUtils.isAppProtectScreenContent(context));
        assertFalse(read(scenario, activity -> ScreenCapturePolicy.didSaveFail()));
    }
    private static boolean secure(Window window) { return (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0; }
    private static Dialog dialog(Activity activity, String name) {
        try { Field field = activity.getClass().getDeclaredField(name); field.setAccessible(true); return (Dialog) field.get(activity); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static boolean registered(Window window) {
        try { Field field = ScreenCapturePolicy.class.getDeclaredField("WINDOWS"); field.setAccessible(true); return ((Map<?,?>) field.get(null)).containsKey(window); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static boolean registeredOnMain(Window window) {
        final var task = new FutureTask<Boolean>(() -> registered(window));
        final var main = new Handler(Looper.getMainLooper());
        assertTrue(main.post(task));
        try { return task.get(5, TimeUnit.SECONDS); }
        catch (Exception failure) { throw new AssertionError("Bounded registry observation", failure); }
        finally { task.cancel(false); main.removeCallbacks(task); }
    }
    private static int markerPixels() {
        final Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        if (bitmap == null) return 0;
        int found = 0;
        try {
            for (int y = 0; y < bitmap.getHeight(); y += 4) for (int x = 0; x < bitmap.getWidth(); x += 4) {
                final int pixel = bitmap.getPixel(x, y);
                if (Math.abs(Color.red(pixel)-244) < 6 && Math.abs(Color.green(pixel)-19) < 6 && Math.abs(Color.blue(pixel)-211) < 6) found++;
            }
        } finally { bitmap.recycle(); }
        return found;
    }
    private static void await(BooleanSupplier condition, String label) throws Exception {
        final long until = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < until) { if (condition.getAsBoolean()) return; SystemClock.sleep(40); }
        fail(label);
    }
}
