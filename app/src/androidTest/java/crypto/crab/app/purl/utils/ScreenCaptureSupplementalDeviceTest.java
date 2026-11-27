package crypto.crab.app.purl.utils;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.UiAutomation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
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
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.preprocess.ClipboardActivity;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** Opt-in synthetic checks on the explicitly selected API30/current cell; no network. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public class ScreenCaptureSupplementalDeviceTest {
    private static final int OFF_A = Color.rgb(17, 231, 139);
    private static final int ON_B = Color.rgb(231, 23, 73);
    private static final int OFF_C = Color.rgb(33, 141, 239);
    private Context context;
    private UiAutomation automation;
    private AccessibilityServiceInfo oldService;
    private int oldServiceFlags;
    private boolean prepared, oldPolicy, oldTor;
    private String oldLanguage;
    private ClipData oldClip;
    private boolean clipTouched;
    private File blockedPending;
    private RealmConfiguration oldRealm, fixtureRealm;
    private final List<ActivityScenario<Activity>> scenarios = new ArrayList<>();

    @Before public void before() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Disposable package required before writes", context.getPackageName().endsWith(".screencapture"));
        final String sdk = InstrumentationRegistry.getArguments().getString("purlCaptureSdk");
        assertTrue("Explicit API30/current cell required", "30".equals(sdk) || "36".equals(sdk));
        assertEquals(Integer.parseInt(sdk), Build.VERSION.SDK_INT);
        automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        oldService = automation.getServiceInfo();
        assertNotNull("Missing UiAutomation admission is not an app/capture verdict", oldService);
        oldServiceFlags = oldService.flags;
        final var info = oldService;
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(info);
        final var provider = main(WebView::getCurrentWebViewPackage);
        assertNotNull(provider);
        assertNotNull("Record the actual provider; do not relabel it as the historical154 cell", provider.versionName);
        android.util.Log.i("PurlCaptureSupplement", "SDK=" + Build.VERSION.SDK_INT + " provider=" + provider.packageName + " version=" + provider.versionName);
        oldPolicy = SharedPreferencesUtils.isAppProtectScreenContent(context);
        oldTor = SharedPreferencesUtils.isAppUseTor(context); oldLanguage = SharedPreferencesUtils.getAppLanguage(context);
        prepared = true;
        assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
        assertTrue(SharedPreferencesUtils.setAppLanguage(context, "en"));
        policy(true);
    }

    @After public void after() throws Exception {
        final List<Throwable> failures = new ArrayList<>();
        try {
            if (clipTouched && !scenarios.isEmpty()) read(scenarios.get(scenarios.size()-1), activity -> { restoreClip(activity); return true; });
        } catch (Throwable failure) { failures.add(failure); }
        for (int i = scenarios.size()-1; i >= 0; i--) {
            try { close(scenarios.get(i)); } catch (Throwable failure) { failures.add(failure); }
        }
        try {
            if (blockedPending != null) {
                Files.deleteIfExists(new File(blockedPending, "blocker").toPath()); Files.deleteIfExists(blockedPending.toPath());
            }
        } catch (Throwable failure) { failures.add(failure); }
        try {
            if (oldRealm != null) Realm.setDefaultConfiguration(oldRealm);
            if (fixtureRealm != null) Realm.deleteRealm(fixtureRealm);
        } catch (Throwable failure) { failures.add(failure); }
        if (prepared) {
            try { assertTrue(SharedPreferencesUtils.setAppProtectScreenContent(context, oldPolicy)); }
            catch (Throwable failure) { failures.add(failure); }
            try { assertTrue(SharedPreferencesUtils.setAppUseTor(context, oldTor)); }
            catch (Throwable failure) { failures.add(failure); }
            try { assertTrue(SharedPreferencesUtils.setAppLanguage(context, oldLanguage)); }
            catch (Throwable failure) { failures.add(failure); }
        }
        try {
            if (oldService != null) {
                assertNotNull("UiAutomation service disappeared; cleanup is not capture evidence", automation.getServiceInfo());
                oldService.flags = oldServiceFlags;
                automation.setServiceInfo(oldService);
            }
        } catch (Throwable failure) { failures.add(failure); }
        if (!failures.isEmpty()) {
            final AssertionError error = new AssertionError("Supplemental fixture restoration failed");
            for (Throwable failure : failures) error.addSuppressed(failure);
            throw error;
        }
    }


    @Test public void recordingThenOverviewSupplyTheMissingCaptureEvidence() throws Exception {
        actualRecordingHasOffControlsAndProtectsBeforeAndDuringCapture();
        for (int i=scenarios.size()-1;i>=0;i--) close(scenarios.get(i));
        scenarios.clear();
        actualOverviewShowsOffControlsButNeverTheNewProtectedTaskContent();
    }

    /** MP4 frame controls are evaluated independently by the host; this method alone is not a capture pass. */
    @Test public void actualRecordingHasOffControlsAndProtectsBeforeAndDuringCapture() throws Exception {
        final var editor = launch(new Intent(context, PurlActivity.class));
        final Activity original = read(editor, Function.identity());
        final TextView marker = read(editor, this::addMarker);
        policy(false); mark(editor, marker, ON_B, "P050_RED_POSITIVE");
        SystemClock.sleep(500);
        final Bitmap positive=automation.takeScreenshot();assertNotNull(positive);
        try {assertTrue("Red marker has an actual OFF capture positive control",colored(positive,ON_B)>200);}finally{positive.recycle();}
        read(editor,activity->{final int[] xy=new int[2];marker.getLocationOnScreen(xy);final android.graphics.Point size=new android.graphics.Point();activity.getWindowManager().getDefaultDisplay().getRealSize(size);
            try{write("recording-bounds.txt","{\"marker\":["+xy[0]+","+xy[1]+","+(xy[0]+marker.getWidth())+","+(xy[1]+marker.getHeight())+"],\"screen\":["+size.x+","+size.y+"]}");}catch(Exception e){throw new AssertionError(e);}return true;});
        policy(false); mark(editor, marker, OFF_A, "P050_RECORD_OFF");
        SystemClock.sleep(700);
        final var capture = startRecording("/data/local/tmp/p050-transition.mp4", 9);
        try {
            SystemClock.sleep(2200);
            policy(true); SystemClock.sleep(700);
            mark(editor, marker, ON_B, "P050_RECORD_PROTECTED");
            SystemClock.sleep(2500);
            mark(editor, marker, OFF_C, "P050_RECORD_OFF_AGAIN");
            SystemClock.sleep(700); policy(false);
            capture.get(13, TimeUnit.SECONDS);
        } finally { capture.cancel(true); }
        policy(true); mark(editor, marker, ON_B, "P050_RECORD_ALREADY_PROTECTED");
        SystemClock.sleep(700);
        final var protectedCapture = startRecording("/data/local/tmp/p050-on-before.mp4", 3);
        try { protectedCapture.get(8, TimeUnit.SECONDS); }
        finally { protectedCapture.cancel(true); }
        assertSame("Display changes retain original Activity", original, read(editor, Function.identity()));
        write("recording-phases.txt", "Transition has OFF green, protected red, OFF blue; separate capture begins protected red. Host must decode both MP4s and require positive OFF frames and zero protected-red pixels.\n");
    }
    private java.util.concurrent.FutureTask<Void> startRecording(String path, int seconds) {
        assertTrue(path.equals("/data/local/tmp/p050-transition.mp4") || path.equals("/data/local/tmp/p050-on-before.mp4"));
        final android.os.ParcelFileDescriptor pipe = automation.executeShellCommand("screenrecord --bit-rate 2000000 --time-limit " + seconds + " " + path);
        final var task = new java.util.concurrent.FutureTask<Void>(() -> {
            try (var input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(pipe)) {
                final var bytes = new java.io.ByteArrayOutputStream();
                final byte[] chunk = new byte[512]; int count;
                while ((count=input.read(chunk)) != -1) { assertTrue("Bounded recorder diagnostics",bytes.size()+count<=8192);bytes.write(chunk,0,count); }
                final byte[] diagnostics=bytes.toByteArray();
                assertEquals("screenrecord must finish without an error message", "", new String(diagnostics, StandardCharsets.UTF_8).trim());
            }
            return null;
        }) { @Override public boolean cancel(boolean interrupt) { try { pipe.close(); } catch (java.io.IOException ignored) { } return super.cancel(interrupt); } };
        final Thread thread = new Thread(task, "P050-bounded-recording"); thread.setDaemon(true); thread.start();
        return task;
    }

    @Test public void actualOverviewShowsOffControlsButNeverTheNewProtectedTaskContent() throws Exception {
        final var editor = launch(new Intent(context, PurlActivity.class));
        final Activity original = read(editor, Function.identity());
        final int task = read(editor, Activity::getTaskId);
        final String draft = "https://example.invalid/P050_RECENTS_DRAFT";
        final AtomicReference<TextView> marker = new AtomicReference<>();
        read(editor, activity -> {
            ((EditText) activity.findViewById(R.id.original_url)).setText(draft);
            activity.findViewById(R.id.original_url).clearFocus();
            ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(), 0);
            marker.set(addMarker(activity)); return true;
        });
        policy(false); mark(editor, marker.get(), OFF_A, "P050_RECENTS_OFF_A");
        bringBack(editor, task, overview(editor, task, OFF_A, true, "recents-off-a"));
        assertSame(original, read(editor, Function.identity()));
        policy(true); mark(editor, marker.get(), ON_B, "P050_RECENTS_ON_B");
        bringBack(editor, task, overview(editor, task, ON_B, false, "recents-on-b"));
        assertSame(original, read(editor, Function.identity()));
        assertEquals(draft, read(editor, activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
        editor.recreate();
        read(editor, activity -> { marker.set(addMarker(activity)); return true; });
        mark(editor, marker.get(), ON_B, "P050_RECENTS_RECREATED_B");
        assertEquals(task, (int) read(editor, Activity::getTaskId));
        bringBack(editor, task, overview(editor, task, ON_B, false, "recents-on-recreated-b"));
        policy(false);
        assertFalse("Turning off restores ordinary Window policy",read(editor,a -> (a.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0));
        mark(editor, marker.get(), OFF_C, "P050_RECENTS_OFF_C");
        // U-2.4 does not promise immediate replacement of an existing task preview.
        // Observe its current pixels; OFF-A and both protected assertions above remain strict.
        bringBack(editor, task, overview(editor, task, OFF_C, null, "recents-off-c"));
        assertEquals(draft, read(editor, activity -> ((EditText) activity.findViewById(R.id.original_url)).getText().toString()));
    }

    @Test public void fourLocaleSettingsTextIsUnclippedAndEveryLineIsReachableInTheAdmittedProfile() throws Exception {
        final String profile = InstrumentationRegistry.getArguments().getString("purlCaptureProfile");
        assertTrue("Select a profile explicitly", profile != null && java.util.Set.of("narrow1", "narrow2", "landscape2", "wide2").contains(profile));
        policy(false);
        blockedPending = ScreenCaptureStore.pending(new File(context.getFilesDir(), SharedPreferencesUtils.APP_PROTECT_SCREEN_CONTENT));
        assertTrue(blockedPending.mkdir()); Files.write(new File(blockedPending, "blocker").toPath(), new byte[]{1});
        for (String language : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
            final var settings = launch(new Intent(context, SettingsActivity.class));
            await(() -> read(settings, Activity::hasWindowFocus), "Actual Settings focus");
            // Screen protection is a focused page. Home no longer shows the switch, so the page is entered through its own entry.
            // That entry is the last Home row and lies below the fold in the admitted landscape profile: a real scroll brings it
            // into the viewport first (as ScreenCapturePolicyDeviceTest does), then a real tap opens it. Nothing on the page is
            // read or toggled before that.
            onView(withId(R.id.settings_protection_open)).perform(scrollTo(), click());
            await(() -> read(settings, activity -> activity.hasWindowFocus() && activity.findViewById(R.id.screen_capture_switch).isShown()), "Actual Screen protection page entered from Home");
            await(() -> read(settings, activity -> {
                final TextView control = activity.findViewById(R.id.screen_capture_switch);
                return control.getLayout() != null && control.getHeight() > 0;
            }), "Actual laid-out protection control");
            final TextView title = read(settings, activity -> {
                final var cfg = activity.getResources().getConfiguration();
                android.util.Log.i("PurlCaptureSupplement", "profile="+profile+" language="+language+" dp="+cfg.screenWidthDp+"x"+cfg.screenHeightDp+" font="+cfg.fontScale);
                assertEquals(profile.endsWith("1") ? 1f : 2f, cfg.fontScale, .01f);
                if ("wide2".equals(profile)) assertTrue(cfg.screenWidthDp >= 600);
                else if ("landscape2".equals(profile)) assertTrue(cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenHeightDp <= 420);
                else assertTrue(cfg.screenWidthDp >= 320 && cfg.screenWidthDp <= 420 && cfg.screenHeightDp > cfg.screenWidthDp);
                final CompoundButton control = activity.findViewById(R.id.screen_capture_switch);
                // The page names the setting with its approved title, which is also the control's spoken name.
                final TextView label = AppearanceTestViews.exactVisibleText(activity, R.string.settings_section_protect_content);
                assertEquals(activity.getString(R.string.settings_section_protect_content), control.getText().length() == 0
                        ? String.valueOf(control.getContentDescription()) : control.getText().toString());
                assertFalse(control.isChecked()); assertTrue(control.isEnabled());
                assertTrue(control.getHeight() >= 48*activity.getResources().getDisplayMetrics().density);
                assertFullLayout(control);
                assertFullLayout(label);
                // The complete warning is beside its switch, split into parts: every part is laid out whole, and together they are
                // the complete wording once (no part dropped, none repeated).
                final List<TextView> parts = protectionWarning(activity);
                final StringBuilder joined = new StringBuilder(); for (TextView part : parts) { assertFullLayout(part); joined.append(part.getText()); }
                // Together the parts are the complete wording, and each paragraph appears once, in reading order. Whitespace is
                // ignored on both sides: in Java 15+ the escape "\s" is one ordinary space, so the pattern must be written "\\s".
                final String description = activity.getString(R.string.screen_capture_description);
                assertEquals("The split parts are the complete protection warning", description.replaceAll("\\s", ""), joined.toString().replaceAll("\\s", ""));
                final String shown = joined.toString();
                int from = 0;
                for (String paragraph : description.split("\n")) {
                    if (paragraph.trim().isEmpty()) continue;
                    final String lead = paragraph.trim().split("(?<=\\.) ", 2)[0];
                    final int at = shown.indexOf(lead, from);
                    assertTrue("Paragraph in order: '" + lead + "' in '" + shown + "'", at >= 0);
                    from = at + lead.length();
                }
                return label;
            });
            final BitSet titleLines = new BitSet();
            final Rect control = reachableCaptureControl(settings, title, titleLines);
            tap(control.centerX(), control.centerY());
            await(() -> !main(ScreenCapturePolicy::isPending), "Actual failed Settings save settles");
            await(() -> read(settings, activity -> {
                final TextView status = activity.findViewById(R.id.screen_capture_status);
                return status.getVisibility() == View.VISIBLE && status.getLayout() != null && status.getHeight() > 0;
            }), "Actual laid-out failed-save status");
            read(settings, activity -> {
                assertTrue(ScreenCapturePolicy.didSaveFail());
                assertFalse(((CompoundButton) activity.findViewById(R.id.screen_capture_switch)).isChecked());
                final TextView status = activity.findViewById(R.id.screen_capture_status);
                assertEquals(View.VISIBLE, status.getVisibility());
                assertEquals(activity.getString(R.string.screen_capture_save_failed), status.getText().toString());
                assertFullLayout(status); return true;
            });
            final Bitmap initial = ScreenCapturePixelProbe.capture(context, "layout-"+profile+"-"+language+"-off-top");
            assertNotNull("Off top layout capture is a required visual control", initial); initial.recycle();
            // Every line of the title, of each part of the split warning and of the failed-save status must enter the real viewport.
            final List<TextView> warning = read(settings, ScreenCaptureSupplementalDeviceTest::protectionWarning);
            final ScrollView warningScroll = read(settings, activity -> scroll(activity.findViewById(R.id.screen_capture_switch)));
            final BitSet statusLines = new BitSet();
            final List<BitSet> warningLines = new ArrayList<>();
            for (int i = 0; i < warning.size(); i++) warningLines.add(new BitSet());
            int partLines = 0; for (TextView part : warning) partLines += part.getLayout().getLineCount();
            android.util.Log.i("PurlCaptureSupplement", "profile="+profile+" language="+language+" warning parts="+warning.size()+" lines="+partLines);
            assertTrue("The warning is really split: "+warning.size()+" parts in "+profile+"/"+language, warning.size() >= 3);
            boolean complete = false;
            for (int step=0; step<64; step++) {
                complete = read(settings, activity -> {
                    boolean all = true;
                    for (int i = 0; i < warning.size(); i++) {
                        final TextView part = warning.get(i);
                        recordVisibleLines(part, bounds(scroll(part)), warningLines.get(i));
                        all &= warningLines.get(i).cardinality() == part.getLayout().getLineCount();
                    }
                    assertSame("Continue reading the same Settings window", activity.getWindow().getDecorView(), title.getRootView());
                    recordVisibleLines(title, bounds(scroll(title)), titleLines);
                    all &= titleLines.cardinality() == title.getLayout().getLineCount();
                    final TextView failed = activity.findViewById(R.id.screen_capture_status);
                    recordVisibleLines(failed, bounds(scroll(failed)), statusLines);
                    all &= statusLines.cardinality() == failed.getLayout().getLineCount();
                    return all;
                });
                if (complete || step % 8 == 0 || step == 63) {
                    final String geometry = read(settings, activity -> "offset=" + warningScroll.getScrollY()
                            + " viewport=" + bounds(warningScroll) + " content=" + warningScroll.getChildAt(0).getHeight());
                    android.util.Log.i("PurlCaptureSupplement", "profile=" + profile + " language=" + language
                            + " step=" + step + " " + geometry + " complete=" + complete);
                }
                if (complete) break;
                swipeSmall(read(settings, activity -> bounds(warningScroll)), true);
                SystemClock.sleep(80);
            }
            assertTrue("Every complete glyph line of the split warning, the title and the status must actually enter the scroll viewport: "
                    + profile + "/" + language + " seen " + warningLines + " title " + titleLines + " status " + statusLines, complete);
            final Bitmap evidence = ScreenCapturePixelProbe.capture(context, "layout-"+profile+"-"+language+"-off-status");
            assertNotNull("Off layout capture is a required visual control", evidence); evidence.recycle();
            close(settings); scenarios.remove(settings);
        }
        assertFalse("Rejected enables preserve OFF authority", SharedPreferencesUtils.isAppProtectScreenContent(context));
    }

    @Test public void bothActualCopyRoutesEmitLocalizedFeedbackAndPreserveExactClipboardBytes() throws Exception {
        oldRealm = Realm.getDefaultConfiguration();
        final File directory = Files.createTempDirectory(context.getCacheDir().toPath(), "p050-copy-realm-").toFile();
        fixtureRealm = new RealmConfiguration.Builder().directory(directory).name("fixture.realm").schemaVersion(1).allowWritesOnUiThread(true).build();
        Realm.setDefaultConfiguration(fixtureRealm);
        for (String language : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
            final String cleaned = "https://example.invalid/p050";
            final String recordUrl = "https://example.invalid/saved-"+language;
            final String visible = "https://example.invalid/"+language+"?x=%2f";
            final UrlRecord record = new UrlRecord(); record.url = recordUrl; record.name = "Synthetic P050"; record.topic="P050"; record.description="Synthetic";
            assertEquals(UrlRecordDao.SaveResult.SAVED, UrlRecordDao.create(record));
            // AndroidX launch always clears the target task. Never launch a second scenario
            // while claiming that the preceding scenario/Activity is retained.
            final var host = launch(new Intent(context, MainActivity.class));
            await(() -> read(host, Activity::hasWindowFocus), "Actual copy host focus");
            read(host, activity -> { oldClip = clipboard(activity).getPrimaryClip(); clipTouched = true; return true; });
            try {
                for (boolean enabled : new boolean[]{false, true}) {
                    policy(enabled);
                    final String expected = enabled ? read(host, activity -> activity.getString(R.string.url_copied_private)) : cleaned;
                    toast(host, language+"-clipboard-"+enabled, enabled, expected, cleaned, activity -> activity.startActivity(new Intent(activity, ClipboardActivity.class)
                            .setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, cleaned+"?utm_source=fixture")));
                }
            } finally { read(host, activity -> { restoreClip(activity); return true; }); close(host); scenarios.remove(host); }
            for (boolean enabled : new boolean[]{false, true}) {
                policy(enabled);
                final var detail = launch(new Intent(context, AddressBookDetailActivity.class).putExtra(AddressBookDetailActivity.EDIT_EXISTING,true)
                        .putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL,recordUrl));
                await(() -> read(detail, Activity::hasWindowFocus), "Actual bookmark copy focus");
                read(detail, activity -> { oldClip = clipboard(activity).getPrimaryClip(); clipTouched = true; ((EditText)activity.findViewById(R.id.add_url)).setText(visible); return true; });
                try {
                    final String feedback = read(detail, activity -> activity.getString(enabled ? R.string.url_copied_private : R.string.copied_clipboard,visible));
                    toast(detail, language+"-bookmark-"+enabled, enabled, feedback, visible, activity -> activity.findViewById(R.id.add_clipboard).performClick());
                    assertEquals("Copy must not save the visible draft", recordUrl, UrlRecordDao.findByUrl(recordUrl).url);
                    assertNull(UrlRecordDao.findByUrl(visible));
                } finally { read(detail, activity -> { restoreClip(activity); return true; }); close(detail); scenarios.remove(detail); }
            }
        }
    }

    private void toast(ActivityScenario<Activity> host, String name, boolean enabled, String expected, String copied,
                       java.util.function.Consumer<Activity> action) throws Exception {
        SystemClock.sleep(2300); // Prior LENGTH_SHORT toast must finish before an identical generic message is selected.
        await(() -> read(host, Activity::hasWindowFocus), "Foreground clipboard access");
        read(host, activity -> { clipboard(activity).setPrimaryClip(ClipData.newPlainText("P050", "P050_NOT_COPIED")); return true; });
        final AccessibilityEvent event = automation.executeAndWaitForEvent(() -> BoundedActivityAction.onActivity(host, action::accept),
                candidate -> candidate.getEventType()==AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                        && context.getPackageName().contentEquals(candidate.getPackageName()==null ? "" : candidate.getPackageName())
                        && "android.widget.Toast".contentEquals(candidate.getClassName()==null ? "" : candidate.getClassName())
                        && candidate.getText().stream().anyMatch(text -> text != null && expected.contentEquals(text)), 8000);
        try {
            assertTrue(event.getText().stream().anyMatch(text -> text != null && expected.contentEquals(text)));
            await(() -> read(host, activity -> activity.hasWindowFocus() && clipboard(activity).getPrimaryClip()!=null
                    && copied.contentEquals(clipboard(activity).getPrimaryClip().getItemAt(0).getText())), "Actual exact clipboard result");
            final boolean secure = read(host, activity -> (activity.getWindow().getAttributes().flags
                    & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0);
            assertEquals("Foreground window must apply the original capture choice", enabled, secure);
            SystemClock.sleep(150);
            final Bitmap screen = ScreenCapturePixelProbe.capture(context, "toast-"+name);
            if (!enabled) assertNotNull("Unprotected Toast screenshot control must be captured", screen);
            if (screen != null) screen.recycle();
            write("toast-"+name+".txt", "package="+event.getPackageName()+"\nclass="+event.getClassName()+"\ntext="+expected
                    +"\nsecureWindow="+secure+"\nscreenshot="+(screen != null ? "captured" : "unavailable")+"\n");
        } finally { event.recycle(); }
    }

    private Rect overview(ActivityScenario<Activity> editor, int task, int color, Boolean visible, String name) throws Exception {
        await(() -> read(editor, Activity::hasWindowFocus), "Editor foreground before Overview");
        final ActivityManager manager = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        final long ownTasks = manager.getAppTasks().stream().filter(item -> item.getTaskInfo().topActivity!=null).count();
        assertEquals("Recents fixture must have one live owned task", 1, ownTasks);
        assertTrue(manager.getAppTasks().stream().anyMatch(item -> item.getTaskInfo().id==task && item.getTaskInfo().topActivity!=null));
        // The target's narrow package visibility may return the Settings resolver.
        // Admit the selected guest's actual default HOME through shell, without expanding app queries.
        final String launcher;
        try(var input=new android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"))) {
            final var bytes=new java.io.ByteArrayOutputStream();final byte[] part=new byte[512];int n;
            while((n=input.read(part))!=-1){assertTrue(bytes.size()+n<=8192);bytes.write(part,0,n);}
            final String text=new String(bytes.toByteArray(),StandardCharsets.UTF_8).trim();
            final String[] lines=text.split("\\s+");final String component=lines[lines.length-1];assertTrue("Actual default home component required: "+text,component.contains("/"));
            launcher=component.substring(0,component.indexOf('/'));
        }
        assertTrue("Global Recents action is accepted",automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS));
        SystemClock.sleep(1000);
        recordOverviewWindows(editor, launcher, name+"-admission.txt");
        try {
            await(() -> !read(editor, Activity::hasWindowFocus) && overviewCard(launcher)!=null,
                    "Actual launcher Overview and owned card admission (missing is not capture proof)");
        } catch (AssertionError | Exception failure) {
            try { recordOverviewWindows(editor, launcher, name+"-admission-final.txt"); }
            catch (AssertionError | Exception diagnostic) { failure.addSuppressed(diagnostic); }
            throw failure;
        }
        // Let actual Overview animation settle before fixing card bounds or counting absence.
        SystemClock.sleep(1000);
        final Rect card = overviewCard(launcher); assertNotNull(card);
        int last = -1, consecutive = 0; boolean observed = false;
        final long deadline = SystemClock.elapsedRealtime()+5000;
        while (SystemClock.elapsedRealtime()<deadline) {
            final Rect current = overviewCard(launcher);
            assertEquals("The same admitted owned card stays visible", card, current);
            final Bitmap capture = croppedCapture(card,name);
            try {
                last = colored(capture,color);
                consecutive = (visible == null || (visible && last>40) || (!visible && last==0)) ? consecutive+1 : 0;
                if (consecutive >= 3) { observed=true; break; }
            }
            finally { capture.recycle(); }
            SystemClock.sleep(80);
        }
        assertTrue("Actual owned thumbnail control "+name+" visible="+visible+" pixels="+last,observed);
        assertEquals(task,(int)read(editor,Activity::getTaskId));
        mirrorEvidence(name+".png");
        write(name+".txt","task="+task+" launcher="+launcher+" card="+card.toShortString()+" markerPixels="+last+" visible="+visible+"\n");
        return card;
    }
    private void recordOverviewWindows(ActivityScenario<Activity> editor, String launcher, String name) throws Exception {
        final StringBuilder admission = new StringBuilder("editorFocus=" + read(editor, Activity::hasWindowFocus)
                + " launcher=" + launcher + "\n");
        for (var window : automation.getWindows()) {
            try {
                admission.append("window ").append(window.getId()).append(" type=").append(window.getType())
                        .append(" focused=").append(window.isFocused()).append(" active=").append(window.isActive()).append('\n');
                final var root = window.getRoot();
                if (root != null) try { dumpNode(root, admission, 0); } finally { root.recycle(); }
            } finally { window.recycle(); }
        }
        write(name, admission.toString());
    }
    private void dumpNode(AccessibilityNodeInfo node,StringBuilder text,int depth) {
        if(depth>16 || text.length()>100000)return;
        final Rect bounds=new Rect();node.getBoundsInScreen(bounds);
        text.append(depth).append(" ").append(node.getPackageName()).append(" ").append(node.getViewIdResourceName()).append(" ").append(node.getText()).append(" ").append(node.getContentDescription()).append(" ").append(bounds).append("\n");
        for(int i=0;i<node.getChildCount();i++){var child=node.getChild(i);if(child!=null){try{dumpNode(child,text,depth+1);}finally{child.recycle();}}}
    }
    private Rect overviewCard(String launcher) {
        final AccessibilityNodeInfo root = automation.getRootInActiveWindow(); if (root==null) return null;
        try {
            if (!launcher.contentEquals(root.getPackageName()==null?"":root.getPackageName())) return null;
            final var panels = root.findAccessibilityNodeInfosByViewId(launcher+":id/overview_panel");
            boolean overview=false; Rect area=null;
            for(var panel:panels) { try { if(panel.isVisibleToUser()) { overview=true; area=new Rect();panel.getBoundsInScreen(area); } } finally { panel.recycle(); } }
            if(!overview || area==null || area.isEmpty()) return null;
            final var owners=root.findAccessibilityNodeInfosByText(context.getString(R.string.app_name));
            Rect result=null;
            for(var owner:owners) {
                AccessibilityNodeInfo current=AccessibilityNodeInfo.obtain(owner);
                try {
                    for(int depth=0;current!=null && depth<5;depth++) {
                        final Rect candidate=new Rect();current.getBoundsInScreen(candidate);
                        if(current.isVisibleToUser() && !((launcher+":id/overview_panel").equals(current.getViewIdResourceName()))
                                && candidate.width()>area.width()/3 && candidate.height()>area.height()/3
                                && candidate.width() < area.width() && candidate.height() < area.height() && area.contains(candidate)) {
                            if (result != null && !result.equals(candidate)) throw new AssertionError("Owned Overview card is ambiguous");
                            result=candidate;break;
                        }
                        final AccessibilityNodeInfo parent=current.getParent();current.recycle();current=parent;
                    }
                } finally { if(current!=null)current.recycle();owner.recycle(); }
            }
            return result;
        } finally { root.recycle(); }
    }
    private void bringBack(ActivityScenario<Activity> editor, int task, Rect card) throws Exception {
        tap(card.centerX(), card.centerY());
        await(() -> read(editor, activity -> activity.getTaskId() == task && activity.hasWindowFocus()
                && androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity)
                        == androidx.test.runner.lifecycle.Stage.RESUMED), "Return through the measured Overview card to the resumed editor task");
        await(() -> {
            final var root = automation.getRootInActiveWindow();
            if (root == null) return false;
            try { return context.getPackageName().contentEquals(String.valueOf(root.getPackageName())); }
            finally { root.recycle(); }
        }, "The original editor's accessible window regains activity");
    }
    private TextView addMarker(Activity activity) {
        final var marker=new TextView(activity); marker.setTextColor(Color.WHITE); marker.setTextSize(20);
        final int height=(int)(90*activity.getResources().getDisplayMetrics().density);
        ((FrameLayout)activity.findViewById(android.R.id.content)).addView(marker,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,height)); return marker;
    }
    private void mark(ActivityScenario<Activity> editor,TextView marker,int color,String text) {
        read(editor,activity -> { marker.setBackgroundColor(color);marker.setText(text);assertTrue(marker.isShown());return true; });
    }
    private Bitmap croppedCapture(Rect card,String name) throws Exception {
        final Bitmap full=automation.takeScreenshot();assertNotNull("Overview capture itself must work",full);
        try {
            assertTrue(new Rect(0,0,full.getWidth(),full.getHeight()).contains(card));
            final Bitmap subset=Bitmap.createBitmap(full,card.left,card.top,card.width(),card.height());
            final Bitmap crop=subset == full ? full.copy(Bitmap.Config.ARGB_8888, false) : subset;
            assertNotNull(crop);
            boolean returned = false;
            try {
                try(FileOutputStream out=new FileOutputStream(new File(evidence(),name+".png"))) { assertTrue(crop.compress(Bitmap.CompressFormat.PNG,100,out)); }
                returned = true; return crop;
            } finally { if (!returned) crop.recycle(); }
        } finally { full.recycle(); }
    }
    private static int colored(Bitmap bitmap,int expected) {
        int count=0;for(int y=0;y<bitmap.getHeight();y+=2)for(int x=0;x<bitmap.getWidth();x+=2) {
            final int pixel=bitmap.getPixel(x,y);if(Math.abs(Color.red(pixel)-Color.red(expected))<8
                    && Math.abs(Color.green(pixel)-Color.green(expected))<8 && Math.abs(Color.blue(pixel)-Color.blue(expected))<8)count++;
        } return count;
    }
    private static void assertFullLayout(TextView view) {
        final Layout layout=view.getLayout();assertNotNull(layout);assertEquals(view.getText().length(),layout.getLineEnd(layout.getLineCount()-1));
        assertTrue("Full layout height belongs to the TextView",layout.getHeight()+view.getTotalPaddingTop()+view.getTotalPaddingBottom()<=view.getHeight()+1);
        for(int line=0;line<layout.getLineCount();line++) { assertEquals(0,layout.getEllipsisCount(line));assertTrue(layout.getLineLeft(line)>=-1);assertTrue(layout.getLineRight(line)<=layout.getWidth()+1); }
    }
    /**
     * The shown parts of the complete protection warning on the Screen protection page, in reading order: Clear shows its three
     * paragraphs each under a heading; Zorro shows the lead sentence of the first paragraph in the speech bubble, then the rest.
     */
    private static List<TextView> protectionWarning(Activity activity) {
        final String description = activity.getString(R.string.screen_capture_description);
        final List<TextView> parts = new ArrayList<>();
        collectWarningParts(scroll(activity.findViewById(R.id.screen_capture_switch)), description, parts);
        return parts;
    }
    private static void collectWarningParts(View view, String description, List<TextView> parts) {
        if (!view.isShown()) return;
        if (view instanceof TextView text && view.getId() != R.id.screen_capture_status && view.getId() != R.id.screen_capture_switch) {
            final String value = text.getText().toString().trim();
            if (!value.isEmpty() && !value.equals(description) && description.contains(value)) parts.add(text);
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collectWarningParts(group.getChildAt(i), description, parts);
    }
    private static void recordVisibleLines(TextView view,Rect viewport,BitSet seen) {
        final Rect visible = new Rect();
        if (!view.getGlobalVisibleRect(visible) || !visible.intersect(viewport)) return;
        final int[] location=new int[2];view.getLocationOnScreen(location);final Layout layout=view.getLayout();
        final int top=location[1]+view.getTotalPaddingTop()-view.getScrollY();
        for(int line=0;line<layout.getLineCount();line++)if(top+layout.getLineTop(line)>=visible.top && top+layout.getLineBottom(line)<=visible.bottom)seen.set(line);
    }
    private static ScrollView scroll(View view) { for(int depth=0;view!=null && depth<12;depth++) { if(view instanceof ScrollView)return(ScrollView)view;view=view.getParent() instanceof View?(View)view.getParent():null; } throw new AssertionError("Actual Settings ScrollView missing"); }
    private Rect reachableCaptureControl(ActivityScenario<Activity> settings, TextView title, BitSet titleLines) {
        // The skins place this group among their real Settings sections. Reach the
        // actual title and toggle with native scrolling, without assuming it is first.
        boolean reached = false;
        for (int step = 0; step < 60; step++) {
            final int direction = read(settings, activity -> {
                final View control = activity.findViewById(R.id.screen_capture_switch);
                final Rect viewport = bounds(scroll(control));
                assertSame("Use the title belonging to the active protection page", scroll(control), scroll(title));
                recordVisibleLines(title, viewport, titleLines);
                final int[] position = new int[2]; control.getLocationOnScreen(position);
                final Rect full = new Rect(position[0], position[1], position[0] + control.getWidth(), position[1] + control.getHeight());
                title.getLocationOnScreen(position);
                if (viewport.contains(full) && position[1] >= viewport.top && position[1] < viewport.bottom) return 0;
                return position[1] < viewport.top ? -1 : 1;
            });
            if (direction == 0) { reached = true; break; }
            swipeSmall(read(settings, activity -> bounds(scroll(activity.findViewById(R.id.screen_capture_switch)))), direction > 0);
            SystemClock.sleep(80);
        }
        assertTrue("Bounded native scrolling reaches the actual title and complete toggle", reached);
        return read(settings, activity -> {
            final CompoundButton control = activity.findViewById(R.id.screen_capture_switch);
            final Rect visible = bounds(control);
            assertTrue(visible.intersect(bounds(scroll(control))));
            final int target = (int)Math.ceil(48 * activity.getResources().getDisplayMetrics().density);
            assertTrue("An actual >=48dp touch region is visible", visible.width() >= target && visible.height() >= target);
            assertTrue(control.isEnabled()); return visible;
        });
    }
    private void swipeSmall(Rect viewport, boolean forward) {
        final float x=viewport.centerX();
        final float shift = Math.min(viewport.height() / 3f, 70f);
        final float halfShift = forward ? shift / 2 : -shift / 2;
        final float from = viewport.exactCenterY() + halfShift;
        final float to = viewport.exactCenterY() - halfShift;
        final long down=SystemClock.uptimeMillis();touch(down,MotionEvent.ACTION_DOWN,x,from);
        for(int step=1;step<=5;step++){SystemClock.sleep(30);touch(down,MotionEvent.ACTION_MOVE,x,from+(to-from)*step/5);}
        SystemClock.sleep(120);touch(down,MotionEvent.ACTION_MOVE,x,to);touch(down,MotionEvent.ACTION_UP,x,to);
    }
    private void tap(float x,float y) { final long down=SystemClock.uptimeMillis();touch(down,MotionEvent.ACTION_DOWN,x,y);touch(down,MotionEvent.ACTION_UP,x,y); }
    private void touch(long down,int action,float x,float y) { final var event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);try { assertTrue(automation.injectInputEvent(event,true)); }finally{event.recycle();} }
    private void key(int code){InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code);}
    private static Rect bounds(View view){final Rect bounds=new Rect();assertTrue(view.getGlobalVisibleRect(bounds));return bounds;}
    private static ClipboardManager clipboard(Activity activity){return(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);}
    private void restoreClip(Activity activity){if(oldClip!=null)clipboard(activity).setPrimaryClip(oldClip);else if(Build.VERSION.SDK_INT>=28)clipboard(activity).clearPrimaryClip();else clipboard(activity).setPrimaryClip(ClipData.newPlainText("",""));clipTouched=false;}
    private void policy(boolean enabled)throws Exception {assertTrue(main(() -> ScreenCapturePolicy.requestChange(context,enabled)));await(() -> !main(ScreenCapturePolicy::isPending),"Policy worker settles");assertFalse(main(ScreenCapturePolicy::didSaveFail));assertEquals(enabled,SharedPreferencesUtils.isAppProtectScreenContent(context));}
    private ActivityScenario<Activity> launch(Intent intent){final ActivityScenario<Activity> scenario=ActivityScenario.launch(intent);scenarios.add(scenario);return scenario;}
    private static <T>T read(ActivityScenario<Activity> scenario,Function<Activity,T> query){final var value=new AtomicReference<T>();BoundedActivityAction.onActivity(scenario,activity -> value.set(query.apply(activity)));return value.get();}
    private static <T>T main(Callable<T> query){
        final var task=new FutureTask<T>(query);final var handler=new Handler(Looper.getMainLooper());assertTrue(handler.post(task));
        try{return task.get(5,TimeUnit.SECONDS);}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new AssertionError("Interrupted main action",interrupted);}
        catch(TimeoutException timeout){throw new AssertionError("Bounded main action",timeout);}
        catch(ExecutionException failure){final var cause=failure.getCause();if(cause instanceof Error)throw(Error)cause;if(cause instanceof RuntimeException)throw(RuntimeException)cause;throw new AssertionError("Main action failed",cause);}
        finally{task.cancel(false);handler.removeCallbacks(task);}
    }
    private static void close(ActivityScenario<Activity> scenario){BoundedActivityAction.finishBeforeClose(scenario).close();scenario.close();}
    private static void await(BooleanSupplier condition,String label)throws Exception{final long until=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<until){if(condition.getAsBoolean())return;SystemClock.sleep(40);}fail(label);}
    private File evidence(){final File directory=new File(context.getCacheDir(),"p050-supplemental-evidence");assertTrue(directory.isDirectory()||directory.mkdir());return directory;}
    private void write(String name,String text)throws Exception{Files.write(new File(evidence(),name).toPath(),text.getBytes(StandardCharsets.UTF_8));mirrorEvidence(name);}
    private void mirrorEvidence(String name) throws Exception {
        assertTrue(name.matches("[a-z0-9-]+\\.(png|txt)"));
        final byte[] data=Files.readAllBytes(new File(evidence(),name).toPath());
        assertTrue("Bounded synthetic evidence",data.length<=1024*1024);
        final byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(data);
        final StringBuilder digest=new StringBuilder();for(byte value:hash)digest.append(String.format(java.util.Locale.ROOT,"%02x",value&255));
        final String encoded=android.util.Base64.encodeToString(data,android.util.Base64.NO_WRAP);
        final int size=1800,total=Math.max(1,(encoded.length()+size-1)/size);
        for(int i=0;i<total;i++)android.util.Log.i("P050Evidence",name+"|"+i+"/"+total+"|"+digest+"|"+encoded.substring(i*size,Math.min(encoded.length(),(i+1)*size)));
    }
}
