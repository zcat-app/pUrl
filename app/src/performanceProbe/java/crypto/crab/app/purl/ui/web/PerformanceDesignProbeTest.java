package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorFixtureController;
import crypto.crab.app.purl.ui.MainActivity;
import crypto.crab.app.purl.ui.PurlActivity;
import crypto.crab.app.purl.ui.SettingsActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.addressbook.BookmarkTransferActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;

/** P-044 opt-in observations. No production profiler, no whole-app idle measurements. */
@RunWith(AndroidJUnit4.class)
public class PerformanceDesignProbeTest {
    private static final String TAG = "PurlP044";
    private static final String NORMAL = "https://www.youtube.com/watch?v=clip&v=duplicate&utm_source=fixture&flag&empty=#section";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final UiAutomation automation = instrumentation.getUiAutomation();
    @Rule public final TestName testName = new TestName();
    private File directory;
    private String evidenceNamespace;
    private String oldLanguage;
    private Locale oldLocale;
    private boolean oldTor, oldJs, oldSafe;
    private boolean initialized;
    private int touchSequence;
    private final java.util.List<Throwable> captureFailures=new java.util.ArrayList<>();
    private boolean guestResponsive=true;
    private android.accessibilityservice.AccessibilityServiceInfo oldServiceInfo;

    @Before public void prepare() throws Exception {
        Bundle arguments = InstrumentationRegistry.getArguments();
        assertEquals("Explicit opt-in required", "true", arguments.getString("purlPerformanceProbe"));
        assertEquals("Use non-debuggable release", 0,
                context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        String profile = arguments.getString("purlPerformanceProfile", "unspecified");
        assertTrue("Safe output profile", profile.matches("[A-Za-z0-9_-]{1,64}"));
        String token=arguments.getString("purlPerformanceOutputToken","");
        assertTrue("Unique root-owned evidence token required",token.matches("[A-Za-z0-9_-]{1,80}"));
        evidenceNamespace="/data/local/tmp/purl-P044-"+token;
        File base = context.getExternalFilesDir(null);
        assertNotNull("Owned external evidence directory", base);
        directory = new File(base, "P044/" + profile + "/" + testName.getMethodName());
        assertTrue(directory.mkdirs() || directory.isDirectory());
        oldLanguage = SharedPreferencesUtils.getAppLanguage(context); oldLocale = Locale.getDefault();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        initialized = true;
        oldServiceInfo=automation.getServiceInfo();
        var serviceInfo=automation.getServiceInfo();
        serviceInfo.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        automation.setServiceInfo(serviceInfo);
        assertTrue(SharedPreferencesUtils.setAppLanguage(context, arguments.getString("purlPerformanceLocale", "en")));
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        write("environment.txt", "sdk=" + Build.VERSION.SDK_INT + " abi=" + String.join(",", Build.SUPPORTED_ABIS)
                + " config=" + context.getResources().getConfiguration()
                + " metrics=" + context.getResources().getDisplayMetrics()
                + " debuggable=false\nprovider=" + WebView.getCurrentWebViewPackage()
                + "\nlocale=" + SharedPreferencesUtils.getAppLanguage(context)
                + "\naccessibilityEnabled=" + Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED)
                + "\naccessibilityServices=" + Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                + "\nime=" + Settings.Secure.getString(context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD));
        shell("dumpsys package com.google.android.marvin.talkback", "talkback-package.txt");
        shell("dumpsys webviewupdate", "webview-provider.txt");
        shell("wm size", "display-size.txt"); shell("wm density", "display-density.txt");
    }

    @After public void restore() {
        if (!initialized) return;
        try {
            // AGP may uninstall the target after instrumentation. Preserve each method before
            // that teardown, using shell-owned storage outside the target package directories.
            String target=evidenceNamespace+"/"+testName.getMethodName();
            String script="mkdir -p "+quote(target)+" && cp -R "+quote(directory.getAbsolutePath()+"/.")+" "+quote(target)+"; copy_result=$?; "
                    +"printf 'P044_EVIDENCE_COPY_EXIT:%s\\n' \"$copy_result\" > "+quote(target+"/copy-receipt.txt")
                    +"; cat "+quote(target+"/copy-receipt.txt")+"; exit \"$copy_result\"";
            // UiAutomation's String command uses Runtime.exec tokenization, not shell parsing.
            // Execute a saved script as one whitespace-free path instead of a quoted sh -c body.
            File copyScript=new File(directory,"evidence-copy.sh");
            write(copyScript.getName(),script+"\n");
            assertTrue("Shell script path has no token separators",copyScript.getAbsolutePath().matches("[A-Za-z0-9_./-]+"));
            String receipt=shell("sh "+copyScript.getAbsolutePath(),"evidence-copy-shell.txt");
            assertTrue("Evidence copy must positively finish before AGP teardown: "+receipt,
                    receipt.trim().equals("P044_EVIDENCE_COPY_EXIT:0"));
        } finally {
            SharedPreferencesUtils.setAppUseTor(context, oldTor);
            SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
            SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
            SharedPreferencesUtils.setAppLanguage(context, oldLanguage); Locale.setDefault(oldLocale);
            if(oldServiceInfo!=null)automation.setServiceInfo(oldServiceInfo);
        }
    }

    @Test public void measureLocalEditingAndRows() throws Exception {
        shell("dumpsys meminfo " + context.getPackageName(), "memory-before.txt");
        run(new Intent(context, PurlActivity.class), PurlActivity.class, scenario -> {
            for (int repeat = 0; repeat < 5; repeat++) {
                final String label = "ordinary-" + repeat;
                stage(scenario, label + "-source", a -> ((EditText)a.findViewById(R.id.original_url)).setText(NORMAL));
                assertEquals("https://www.youtube.com/watch?v=clip#section", read(scenario, a -> text(a, R.id.base_url)));
                stage(scenario, label + "-append", a -> ((EditText)a.findViewById(R.id.original_url)).append("x"));
                stage(scenario, label + "-delete", a -> ((EditText)a.findViewById(R.id.original_url)).getText().delete(NORMAL.length(), NORMAL.length()+1));
                touch(scenario, a -> a.findViewById(R.id.action_detail));
                touch(scenario, a -> firstAction(a));
                assertEquals("https://www.youtube.com/watch#section", read(scenario, a -> text(a, R.id.base_url)));
                touch(scenario, a -> a.findViewById(R.id.action_undo));
                assertEquals("https://www.youtube.com/watch?v=clip#section", read(scenario, a -> text(a, R.id.base_url)));
                capture(label + "-restored");
                stage(scenario, label + "-clear", a -> ((EditText)a.findViewById(R.id.original_url)).setText(""));
            }
            for (int count : new int[]{1, 50, 200}) {
                String source = rows(count);
                stage(scenario, "rows-" + count + "-source-detail-open", a -> ((EditText)a.findViewById(R.id.original_url)).setText(source));
                assertEquals(source, read(scenario, a -> text(a, R.id.original_url)));
                assertEquals("https://example.org/", read(scenario, a -> text(a, R.id.base_url)));
                capture("rows-" + count + "-initial");
                // One real scroll is a positive gesture observation, not a claim of reaching row200.
                int before = read(scenario, a -> a.findViewById(R.id.cleaning_scroll).getScrollY());
                swipe(scenario, true);
                int after = read(scenario, a -> a.findViewById(R.id.cleaning_scroll).getScrollY());
                note("rows-" + count + " scrollY " + before + " -> " + after);
                if (count > 1) assertTrue("Real outer scroll moved", after > before);
                capture("rows-" + count + "-after-scroll");
            }
        });
        shell("dumpsys meminfo " + context.getPackageName(), "memory-after.txt");
    }

    @Test public void measureGiantWordStages() throws Exception {
        // Paired structured control goes first so an original-shape failure cannot erase it.
        String prefix = "https://example.org/?a=";
        final String structured = prefix + ("x/".repeat(25000)).substring(0, 50000-prefix.length());
        run(new Intent(context, PurlActivity.class), PurlActivity.class, scenario -> {
            stage(scenario, "structured-50000-set-detail-hidden", a -> ((EditText)a.findViewById(R.id.original_url)).setText(structured));
            assertExact(scenario, structured, "https://example.org/");
            touch(scenario, a -> a.findViewById(R.id.action_detail));
            capture("structured-detail");
            stage(scenario, "structured-50000-replace-detail-open", a -> ((EditText)a.findViewById(R.id.original_url)).setText("https://example.org/?a=small"));
            touch(scenario, a -> a.findViewById(R.id.action_undo));
            assertExact(scenario, structured, "https://example.org/");
        });
        for (int length : new int[]{1000, 50000}) {
            final String word = "x".repeat(length);
            run(new Intent(context, PurlActivity.class), PurlActivity.class, scenario -> {
                stage(scenario, "word-" + length + "-set-detail-hidden", a -> ((EditText)a.findViewById(R.id.original_url)).setText(word));
                assertExact(scenario, word, word);
                stage(scenario, "word-" + length + "-replace", a -> ((EditText)a.findViewById(R.id.original_url)).setText("https://example.org/?a=small"));
                touch(scenario, a -> a.findViewById(R.id.action_undo));
                assertExact(scenario, "", ""); // All same-field edits form one group.
                capture("word-" + length + "-undo");
            });
        }
    }

    @Test public void captureDesignScreensAndIme() throws Exception {
        observe(new Intent(context, MainActivity.class), MainActivity.class, s -> {
            capture("main");
            // Empty Clean stays on Home with inline empty-input refusal; populate a synthetic link before opening cleaner.
            touch(s, a -> a.findViewById(R.id.manual));
            assertEquals("Empty Clean stays on Home with inline refusal",
                    View.VISIBLE, (int) read(s, a -> a.findViewById(R.id.url_edit_message).getVisibility()));
            stage(s, "main-populate", a -> ((EditText) a.findViewById(R.id.home_field)).setText(NORMAL));
            // Menu entry is a real touch, then wait for/close the child through an Activity monitor.
            var monitor = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
            try {
                touch(s, a -> a.findViewById(R.id.manual));
                Activity child = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
                assertNotNull("Manual entry opened cleaner", child);
                capture("main-manual-entry");
                key(KeyEvent.KEYCODE_BACK);
                await(() -> s.getState()==androidx.lifecycle.Lifecycle.State.RESUMED,
                        "Real Back returned the Main scenario to RESUMED");
            } finally { instrumentation.removeMonitor(monitor); }
        });
        observe(new Intent(context, SettingsActivity.class), SettingsActivity.class, s -> capture("settings"));
        observe(new Intent(context, AddressBookActivity.class), AddressBookActivity.class, s -> capture("address-book"));
        observe(new Intent(context, BookmarkTransferActivity.class), BookmarkTransferActivity.class, s -> capture("bookmark-transfer-entry"));
        observe(new Intent(context, AddressBookDetailActivity.class), AddressBookDetailActivity.class, s -> {
            stage(s, "bookmark-draft", a -> {
                ((EditText)a.findViewById(R.id.add_name)).setText("Synthetic saved-link draft");
                ((EditText)a.findViewById(R.id.add_url)).setText("https://example.org/?raw=%2f&flag#section");
            });
            capture("bookmark-draft");
            showIme(s, R.id.add_url); capture("bookmark-ime");
            reveal(s, a -> a.findViewById(R.id.add_save)); capture("bookmark-save-ime-reachable");
            key(KeyEvent.KEYCODE_BACK); // Dismiss keyboard; do not save the draft.
        });
        for (boolean incoming : new boolean[]{false, true}) {
            Intent intent = new Intent(context, PurlActivity.class);
            if (incoming) intent.putExtra(URL_TO_PROCESS, NORMAL);
            observe(intent, PurlActivity.class, s -> {
                if (!incoming) {
                    capture("cleaner-standalone-empty");
                    stage(s, "manual-populate", a -> ((EditText)a.findViewById(R.id.original_url)).setText(NORMAL));
                }
                capture(incoming ? "cleaner-incoming" : "cleaner-manual");
                if (!incoming) touch(s, a -> a.findViewById(R.id.action_detail));
                touch(s, PerformanceDesignProbeTest::firstAction);
                capture(incoming ? "incoming-choice" : "manual-choice");
                showIme(s, incoming ? R.id.base_url : R.id.original_url);
                capture(incoming ? "incoming-ime" : "manual-ime");
                reveal(s, a -> a.findViewById(R.id.action_share));
                capture(incoming ? "incoming-share-ime-reachable" : "manual-share-ime-reachable");
                key(KeyEvent.KEYCODE_BACK);
                await(() -> !imeVisible(s),"Back dismissed cleaner IME");
                // Hardware navigation leaves touch mode, as in existing P-038/P-040 tests.
                reveal(s, a -> a.findViewById(R.id.action_undo));
                key(KeyEvent.KEYCODE_TAB);
                await(() -> read(s,a -> !a.findViewById(R.id.action_undo).isInTouchMode()),"Hardware navigation left touch mode");
                BoundedActivityAction.onActivity(s, a -> assertTrue("Undo accepted hardware focus",a.findViewById(R.id.action_undo).requestFocus()));
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(() -> "https://www.youtube.com/watch?v=clip#section".equals(read(s, a -> text(a, R.id.base_url))), "Keyboard Undo restored choice");
                capture(incoming ? "incoming-keyboard-undo" : "manual-keyboard-undo");
            });
        }
        observe(new Intent(context, WebActivity.class), WebActivity.class, s -> capture("archive-import-entry"));
        assertTrue("Captured screen/action failures (see individual evidence): "+captureFailures,captureFailures.isEmpty());
    }

    @Test public void measureControlledViewerAndFrames() throws Exception {
        var field = TorUtils.class.getDeclaredField("httpClientNoTor"); field.setAccessible(true);
        Object oldClient = field.get(null);
        final boolean oldProtection = SharedPreferencesUtils.isAppProtectScreenContent(context);
        assertTrue("Enable capture of the controlled viewer fixture",
                SharedPreferencesUtils.setAppProtectScreenContent(context, false));
        try (var fixture = new ArchivePolicyFixture()) {
            field.set(null, fixture.client);
            StringBuilder html = new StringBuilder("<!doctype html><title>P044-READY</title><link rel='icon' href='data:,'><body style='background:#224466;color:white'><h1>P044 rendered marker</h1>");
            for (int i=0;i<100;i++) html.append("<p>Controlled local content row ").append(i).append("</p>");
            html.append("<form method='post' action='/submitted'><input name='q' value='fixture'><button>Submit</button></form>");
            fixture.html("/page", html.toString());
            for (int repeat=0;repeat<2;repeat++) {
                final int pass = repeat;
                long start = SystemClock.elapsedRealtime();
                run(new Intent(context, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, fixture.url("/page")), WebActivity.class, s -> {
                    await(() -> fixture.receipts().stream().filter("GET /page"::equals).count() >= pass+1, "Fixture GET receipt");
                    note("viewer-"+pass+" receiptElapsedMs="+(SystemClock.elapsedRealtime()-start));
                    await(() -> "P044-READY".equals(read(s, a -> ((WebView)a.findViewById(R.id.activity_web_view)).getTitle())), "Viewer title commit");
                    note("viewer-"+pass+" titleElapsedMs="+(SystemClock.elapsedRealtime()-start));
                    await(() -> renderedMarker(s),"Actual controlled background pixels");
                    note("viewer-"+pass+" renderedMarkerElapsedMs="+(SystemClock.elapsedRealtime()-start));
                    shell("dumpsys activity processes "+context.getPackageName(),"viewer-"+pass+"-live-processes.txt");
                    shell("dumpsys meminfo "+context.getPackageName(),"viewer-"+pass+"-live-app-memory.txt");
                    capture("viewer-"+pass+"-compact");
                    shell("dumpsys gfxinfo "+context.getPackageName()+" reset", "viewer-"+pass+"-scroll-reset.txt");
                    int before=read(s,a -> a.findViewById(R.id.activity_web_view).getScrollY());
                    final Rect page = read(s, a -> visibleBounds(a.findViewById(R.id.activity_web_view)));
                    drag(page, page.centerX(), true);
                    await(() -> read(s, a -> a.findViewById(R.id.activity_web_view).getScrollY()) > before,
                            "Real touch scrolls the controlled page");
                    int after=read(s,a -> a.findViewById(R.id.activity_web_view).getScrollY());
                    note("viewer scrollY "+before+" -> "+after);
                    assertTrue("Viewer actual page scroll",after>before);
                    capture("viewer-"+pass+"-scrolled");
                    shell("dumpsys gfxinfo "+context.getPackageName()+" framestats", "viewer-"+pass+"-scroll-frames.txt");
                    touch(s, a -> a.findViewById(R.id.advanced));
                    await(() -> read(s, a -> a.findViewById(R.id.debugger_heading).isShown()
                            && !a.findViewById(R.id.advanced).isShown()), "Inspect opens and hides the dock");
                    capture("viewer-" + pass + "-advanced");
                    touch(s, a -> a.findViewById(R.id.debugger_heading));
                    await(() -> read(s, a -> !a.findViewById(R.id.debugger_heading).isShown()
                            && a.findViewById(R.id.advanced).isShown()), "Inspect closes and restores the dock");
                    capture("viewer-" + pass + "-collapsed");
                });
            }
            fixture.healthy();
            write("viewer-receipts.txt",String.join("\n",fixture.receipts()));
        } finally {
            try {
                field.set(null, oldClient);
            } finally {
                assertTrue("Restore the fixture's screen protection preference",
                        SharedPreferencesUtils.setAppProtectScreenContent(context, oldProtection));
            }
        }
        shell("dumpsys meminfo "+context.getPackageName(),"viewer-memory.txt");
    }

    @Test public void captureTorScriptConsentGeometry() throws Exception {
        SharedPreferencesUtils.setAppUseTor(context,true);
        SharedPreferencesUtils.setAppUseJavascript(context,true);
        // Positive controller state and intercepted TLS fixture only; no native Tor/privacy claim.
        try (var fixture = new ArchivePolicyFixture();
             var controller = new TorFixtureController(new InetSocketAddress("127.0.0.1",19050),
                     endpoint -> fixture.client.newBuilder().proxy(new Proxy(Proxy.Type.SOCKS,endpoint))
                             .addInterceptor(chain -> {
                                 if (!fixture.owns(chain.request().url().toString())) throw new java.io.IOException("Unexpected destination");
                                 return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                                         .code(200).message("Fixture").header("Content-Type","text/html")
                                         .body(okhttp3.ResponseBody.create(okhttp3.MediaType.parse("text/html"),"<title>P044-CHOICE</title><p>Choice fixture</p>" )).build();
                             }).build())) {
            for (int choice : new int[]{android.R.id.button1,android.R.id.button2,android.R.id.button3}) {
                run(new Intent(context,WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,fixture.url("/choice")),WebActivity.class,s -> {
                    await(() -> nodeBounds("android:id/"+(choice==android.R.id.button1?"button1":choice==android.R.id.button2?"button2":"button3"))!=null,"Script consent foreground");
                    var previous=new AtomicReference<Rect>();
                    var stable=new AtomicReference<Rect>();
                    String nodeId="android:id/"+(choice==android.R.id.button1?"button1":choice==android.R.id.button2?"button2":"button3");
                    await(() -> {
                        Rect screen=read(s,a -> {
                            try {
                                var field=WebActivity.class.getDeclaredField("torJavaScriptDialog");field.setAccessible(true);
                                android.app.Dialog dialog=(android.app.Dialog)field.get(a);
                                if(dialog==null)return null;
                                View button=dialog.findViewById(choice);
                                if(button==null || !button.hasWindowFocus() || button.isLayoutRequested())return null;
                                return screenVisibleBounds(button);
                            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
                        });
                        Rect node=nodeBounds(nodeId);
                        if(screen==null || node==null || !screen.equals(node)){previous.set(null);return false;}
                        if(screen.equals(previous.get())){stable.set(screen);return true;}
                        previous.set(screen);return false;
                    },"Dialog screen/node bounds stable across two observations");
                    capture("consent-"+choice+"-before");
                    Rect visible=read(s,a -> {
                        try {
                            var field=WebActivity.class.getDeclaredField("torJavaScriptDialog");field.setAccessible(true);
                            View button=((android.app.Dialog)field.get(a)).findViewById(choice);
                            Rect rect=visibleBounds(button);
                            note("consent choice="+choice+" measuredWidth="+button.getWidth()+" measuredHeight="+button.getHeight()
                                    +" globalVisible="+rect+" visibleAreaFraction="+((double)rect.width()*rect.height()/(button.getWidth()*button.getHeight()))
                                    +" focused="+button.hasWindowFocus()+" layoutRequested="+button.isLayoutRequested());
                            return rect;
                        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
                    });
                    assertEquals("Stable active-node and View screen coordinates",stable.get(),visible);
                    tap(visible.centerX(),visible.centerY());
                    await(() -> nodeBounds("android:id/button1")==null,"Script consent dismissed by real touch");
                    await(() -> read(s,a -> ((WebView)a.findViewById(R.id.activity_web_view)).getSettings().getJavaScriptEnabled())
                            == (choice==android.R.id.button2),"Actual selected script state");
                    capture("consent-"+choice+"-after");
                });
            }
        }
    }

    private <A extends Activity> void run(Intent intent,Class<A> type,Consumer<ActivityScenario<A>> body) {
        ActivityScenario<A> scenario=ActivityScenario.launch(intent);
        Throwable originalFailure=null;
        try {
            await(() -> context.getPackageName().equals(activePackage()) && read(scenario,a -> a.getWindow().getDecorView().getWidth()>0
                    && !a.getWindow().getDecorView().isLayoutRequested()),"Foreground settled "+type.getSimpleName());
            note("activity="+type.getSimpleName()+" actualConfiguration="+read(scenario,a -> a.getResources().getConfiguration().toString()));
            body.accept(scenario);
        } catch (Throwable failure) {
            originalFailure=failure;
            try { capture("failure-"+type.getSimpleName()); } catch(Throwable captureFailure) { failure.addSuppressed(captureFailure); }
            throw failure;
        } finally {
            // Resolve finish through bounded dispatch first. If main remains stuck, leave ownership
            // to root's runner diagnostics/guest cleanup rather than enter an unlimited idle wait.
            boolean finished=false;
            try { BoundedActivityAction.onActivity(scenario,Activity::finish); finished=true; }
            catch(Throwable finishFailure) {
                guestResponsive=false;note("boundedFinishFailed="+finishFailure);
                if(originalFailure!=null)originalFailure.addSuppressed(finishFailure);
                else throw new AssertionError("Bounded Activity finish failed",finishFailure);
            }
            if(finished) scenario.close();
        }
    }
    private <A extends Activity> void observe(Intent intent,Class<A> type,Consumer<ActivityScenario<A>> body){
        try{run(intent,type,body);}catch(Throwable failure){
            captureFailures.add(failure);
            var trace=new java.io.StringWriter();failure.printStackTrace(new java.io.PrintWriter(trace));
            note("screenFailure "+type.getSimpleName()+" "+trace);
            capture("screen-failure-"+captureFailures.size());
            if(!guestResponsive)throw failure;
        }
    }

    private <A extends Activity> void stage(ActivityScenario<A> scenario,String label,Consumer<A> action) {
        shell("dumpsys gfxinfo "+context.getPackageName()+" reset",label+"-frames-reset.txt");
        var draw=new CountDownLatch(1);
        var drawAt=new AtomicLong();
        var armed=new AtomicBoolean(false);
        var samples=new StringBuilder();
        var stop=new AtomicBoolean(false);
        Thread sampler=new Thread(() -> {
            long start=SystemClock.elapsedRealtime();
            for(int i=0;i<200 && !stop.get();i++) {
                if(armed.get()) {
                    samples.append("sample elapsedMs=").append(SystemClock.elapsedRealtime()-start).append('\n');
                    for(var frame:Looper.getMainLooper().getThread().getStackTrace()) samples.append(frame).append('\n');
                }
                SystemClock.sleep(40);
            }
        },"p044-main-stack-sampler");
        AtomicReference<android.view.ViewTreeObserver.OnDrawListener> listener=new AtomicReference<>();
        BoundedActivityAction.onActivity(scenario,a -> {
            android.view.ViewTreeObserver.OnDrawListener onDraw=() -> {if(armed.get() && drawAt.compareAndSet(0,SystemClock.elapsedRealtime()))draw.countDown();};
            listener.set(onDraw);a.getWindow().getDecorView().getViewTreeObserver().addOnDrawListener(onDraw);
        });
        sampler.start();long start=SystemClock.elapsedRealtime();
        try {
            BoundedActivityAction.onActivity(scenario,a -> {armed.set(true);action.accept(a);a.getWindow().getDecorView().invalidate();});
            long completed=SystemClock.elapsedRealtime();
            boolean drawn;
            try { drawn=draw.await(5,TimeUnit.SECONDS); }
            catch(InterruptedException error) {Thread.currentThread().interrupt();throw new AssertionError(error);}
            note(label+" dispatchToCompletionMs="+(completed-start)+" drawObserved="+drawn+" dispatchToDrawMs="+(drawn?drawAt.get()-start:-1));
            assertTrue("Actual draw after action: "+label,drawn);
        } catch(Throwable error) {
            note(label+" FAILED elapsedMs="+(SystemClock.elapsedRealtime()-start)+" "+error);
            capture(label+"-timeout-or-failure");
            throw error;
        } finally {
            stop.set(true);
            try {sampler.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}
            write(label+"-main-stacks.txt",samples.toString());
            try {BoundedActivityAction.onActivity(scenario,a -> a.getWindow().getDecorView().getViewTreeObserver().removeOnDrawListener(listener.get()));}
            catch(Throwable error){note(label+" draw-listener-cleanup="+error);}
            shell("dumpsys gfxinfo "+context.getPackageName()+" framestats",label+"-frames.txt");
        }
    }

    private <A extends Activity,T> T read(ActivityScenario<A> scenario,Function<A,T> getter) {
        var result=new AtomicReference<T>();BoundedActivityAction.onActivity(scenario,a -> result.set(getter.apply(a)));return result.get();
    }
    private static String text(Activity a,int id){return ((TextView)a.findViewById(id)).getText().toString();}
    private static View firstAction(PurlActivity a){
        ViewGroup rows=a.findViewById(R.id.dynamicLayout);
        for(int i=0;i<rows.getChildCount();i++) {
            // Production assigns generated action IDs; use the stable heading container.
            ViewGroup heading=rows.getChildAt(i).findViewById(R.id.parameter_background);
            if(heading==null)continue; // A notice row has no parameter action.
            for(int j=0;j<heading.getChildCount();j++) {
                View action=heading.getChildAt(j);
                if(action instanceof android.widget.ImageView && action.isClickable()) {
                    assertTrue("Generated parameter action identity",action.getId()>0);
                    return action;
                }
            }
        }
        throw new AssertionError("No parameter action");
    }
    private <A extends Activity> void touch(ActivityScenario<A> scenario,Function<A,View> target) {
        long revealStart=SystemClock.elapsedRealtime();
        reveal(scenario,target);
        long revealed=SystemClock.elapsedRealtime();
        Rect rect=read(scenario,a -> visibleBounds(target.apply(a)));
        String identity=read(scenario,a -> target.apply(a).getId()+" "+shortText(target.apply(a).getContentDescription()));
        String label="touch-"+(touchSequence++);
        shell("dumpsys gfxinfo "+context.getPackageName()+" reset",label+"-frames-reset.txt");
        long injectStart=SystemClock.elapsedRealtime();
        tap(rect.centerX(),rect.centerY());SystemClock.sleep(120);
        note(label+" realTouch target="+identity+" bounds="+rect+" revealMs="+(revealed-revealStart)
                +" injectPlus120msObservation="+(SystemClock.elapsedRealtime()-injectStart));
        shell("dumpsys gfxinfo "+context.getPackageName()+" framestats",label+"-frames.txt");
    }
    private <A extends Activity> void reveal(ActivityScenario<A> scenario,Function<A,View> target) {
        for(int i=0;i<14;i++) {
            Boolean visible=read(scenario,a -> fullyVisible(target.apply(a)));
            if(visible)return;
            boolean up=read(scenario,a -> {int[] location=new int[2];target.apply(a).getLocationOnScreen(location);Rect viewport=new Rect();a.getWindow().getDecorView().getWindowVisibleDisplayFrame(viewport);return location[1]>=viewport.top;});
            revealSwipe(scenario,target,up);
        }
        capture("unreachable-target");fail("Target could not be fully revealed by bounded genuine scrolling");
    }
    private static Rect visibleBounds(View view){
        Rect r=screenVisibleBounds(view);assertNotNull("Target visible in current window frame",r);return r;
    }
    private static Rect screenVisibleBounds(View view){
        Rect r=new Rect();if(!view.getGlobalVisibleRect(r))return null;
        // getGlobalVisibleRect is root-relative; injected input uses screen coordinates.
        int[] origin=new int[2];view.getRootView().getLocationOnScreen(origin);r.offset(origin[0],origin[1]);
        Rect safe=new Rect();view.getWindowVisibleDisplayFrame(safe);
        return r.intersect(safe) && !r.isEmpty()?r:null;
    }
    private static android.widget.ScrollView nearestScroll(View target){
        var parent=target.getParent();
        while(parent instanceof View){if(parent instanceof android.widget.ScrollView)return (android.widget.ScrollView)parent;parent=parent.getParent();}
        return null;
    }
    private <A extends Activity> void revealSwipe(ActivityScenario<A> scenario,Function<A,View> target,boolean up){
        Rect viewport=read(scenario,a -> {
            var scroll=nearestScroll(target.apply(a));
            if(scroll==null){Rect r=new Rect();a.getWindow().getDecorView().getWindowVisibleDisplayFrame(r);return r;}
            Rect r=visibleBounds(scroll),safe=new Rect();a.getWindow().getDecorView().getWindowVisibleDisplayFrame(safe);
            assertTrue("Scrollable visible viewport",r.intersect(safe));return r;
        });
        int before=read(scenario,a -> {var scroll=nearestScroll(target.apply(a));return scroll==null?-1:scroll.getScrollY();});
        // The visible edge remains inside the ScrollView and outside nested editable fields.
        drag(viewport,viewport.left+4,up);
        int after=read(scenario,a -> {var scroll=nearestScroll(target.apply(a));return scroll==null?-1:scroll.getScrollY();});
        note("revealScroll bounds="+viewport+" scrollY="+before+" -> "+after);
    }
    private static boolean fullyVisible(View view){Rect r=screenVisibleBounds(view);return view.isShown() && view.isEnabled() && r!=null
            && r.width()>=view.getWidth() && r.height()>=view.getHeight() && view.getWidth()>0 && view.getHeight()>0;}
    private <A extends Activity> void swipe(ActivityScenario<A> scenario,boolean up){
        Rect viewport=read(scenario,a -> {Rect r=new Rect();a.getWindow().getDecorView().getWindowVisibleDisplayFrame(r);return r;});
        drag(viewport,viewport.centerX(),up);
    }
    private void drag(Rect viewport,float x,boolean up){
        float from=up?viewport.bottom-35:viewport.top+35,to=up?viewport.top+35:viewport.bottom-35;
        assertTrue("Useful scroll viewport",viewport.height()>160);
        long down=SystemClock.uptimeMillis();
        event(down,MotionEvent.ACTION_DOWN,x,from);
        for(int i=1;i<=12;i++){SystemClock.sleep(16);event(down,MotionEvent.ACTION_MOVE,x,from+(to-from)*i/12);}
        event(down,MotionEvent.ACTION_UP,x,to);SystemClock.sleep(160);
    }
    private void event(long down,int action,float x,float y){var e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try{assertTrue("Actual injected touch",automation.injectInputEvent(e,true));}finally{e.recycle();}}
    private void tap(float x,float y){long down=SystemClock.uptimeMillis();event(down,MotionEvent.ACTION_DOWN,x,y);SystemClock.sleep(35);event(down,MotionEvent.ACTION_UP,x,y);}
    private void key(int key){assertTrue(automation.injectInputEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key),true));assertTrue(automation.injectInputEvent(new KeyEvent(KeyEvent.ACTION_UP,key),true));SystemClock.sleep(150);}
    private <A extends Activity> void showIme(ActivityScenario<A> scenario,int id){
        // The editable URL fields now own their bounded scrolling viewports.
        if(id==R.id.original_url || id==R.id.base_url) {
            reveal(scenario, a -> a.findViewById(id));
            Rect visible=read(scenario,a -> {View field=a.findViewById(id);assertTrue(field.isEnabled());return visibleBounds(field);});
            tap(visible.centerX(),visible.centerY());
        } else touch(scenario,a -> a.findViewById(id));
        await(() -> read(scenario,a -> a.findViewById(id).isFocused()),"Actual touched editor focused");
        await(() -> read(scenario,a -> ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).isActive(a.findViewById(id))),"Served editor");
        if(!imeVisible(scenario)) BoundedActivityAction.onActivity(scenario,a -> {
            boolean accepted=((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(a.findViewById(id),InputMethodManager.SHOW_IMPLICIT);
            note("singleImeShow accepted="+accepted+" focused="+a.findViewById(id).isFocused()+" windowFocus="+a.hasWindowFocus());
        });
        await(() -> imeVisible(scenario),"Real IME visible");
    }
    private <A extends Activity> boolean imeVisible(ActivityScenario<A> scenario){return read(scenario,a -> {var insets=androidx.core.view.ViewCompat.getRootWindowInsets(a.getWindow().getDecorView());return insets!=null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());});}
    private Rect nodeBounds(String id){
        if(Build.VERSION.SDK_INT>=34)automation.clearCache();
        var root=automation.getRootInActiveWindow();if(root==null)return null;
        try{var nodes=root.findAccessibilityNodeInfosByViewId(id);try{for(var node:nodes)if(node.isVisibleToUser()){Rect r=new Rect();node.getBoundsInScreen(r);return r;}return null;}
            finally{for(var node:nodes)node.recycle();}}finally{root.recycle();}
    }
    private String activePackage(){var root=automation.getRootInActiveWindow();if(root==null)return null;try{return String.valueOf(root.getPackageName());}finally{root.recycle();}}
    private boolean renderedMarker(ActivityScenario<WebActivity> scenario){
        Rect bounds=read(scenario,a -> {
            View web=a.findViewById(R.id.activity_web_view);Rect rect=new Rect();
            if(!web.isShown() || !web.getGlobalVisibleRect(rect) || rect.isEmpty())return null;
            return screenVisibleBounds(web);
        });
        if(bounds==null)return false; // Title may precede onPageFinished/visible content.
        Bitmap screen=automation.takeScreenshot();if(screen==null)return false;
        try{int found=0;for(int y=1;y<=4;y++)for(int x=1;x<=4;x++){
            int px=bounds.left+bounds.width()*x/5,py=bounds.top+bounds.height()*y/5;
            if(px>=0 && py>=0 && px<screen.getWidth() && py<screen.getHeight()
                    && (screen.getPixel(px,py)&0xffffff)==0x224466)found++;
        }return found>=3;}finally{screen.recycle();}
    }
    private void assertExact(ActivityScenario<PurlActivity> s,String source,String output){
        assertEquals(source,read(s,a -> text(a,R.id.original_url)));assertEquals(output,read(s,a -> text(a,R.id.base_url)));
        note("exact sourceLength="+source.length()+" sourceSha256="+hash(source)+" outputLength="+output.length()+" outputSha256="+hash(output));
    }
    private static String rows(int count){StringBuilder s=new StringBuilder("https://example.org/?");for(int i=0;i<count;i++){if(i>0)s.append('&');s.append("parameter_").append(i).append("=value_").append(i);}return s.toString();}
    private static String hash(String value){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}catch(Exception e){throw new AssertionError(e);}}
    private void await(BooleanSupplier condition,String label){long until=SystemClock.elapsedRealtime()+5000;while(SystemClock.elapsedRealtime()<until){if(condition.getAsBoolean())return;SystemClock.sleep(40);}capture("await-failed");fail(label);}
    private synchronized void note(String value){Log.i(TAG,value);try{Files.writeString(new File(directory,"observations.txt").toPath(),value+"\n",StandardCharsets.UTF_8,java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);}catch(Exception e){throw new AssertionError(e);}}
    private void write(String name,String value){try{Files.writeString(new File(directory,name).toPath(),value,StandardCharsets.UTF_8);}catch(Exception e){throw new AssertionError(e);}}
    private void capture(String name){
        try {
            Bitmap screenshot=automation.takeScreenshot();assertNotNull("Foreground screenshot",screenshot);
            try(var out=new FileOutputStream(new File(directory,name+".png"))){assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG,100,out));}finally{screenshot.recycle();}
            StringBuilder nodes=new StringBuilder("elapsedMs="+SystemClock.elapsedRealtime()+"\n");
            for(var window:automation.getWindows()) {Rect bounds=new Rect();window.getBoundsInScreen(bounds);nodes.append("WINDOW id=").append(window.getId()).append(" type=").append(window.getType()).append(" active=").append(window.isActive()).append(" focused=").append(window.isFocused()).append(" bounds=").append(bounds).append('\n');
                var root=window.getRoot();if(root!=null){try{dumpNode(root,nodes,0,new int[]{0});}finally{root.recycle();}}window.recycle();}
            write(name+"-nodes.txt",nodes.toString());
        }catch(Exception e){throw new AssertionError("Capture "+name,e);}
    }
    private static void dumpNode(AccessibilityNodeInfo node,StringBuilder out,int depth,int[] count){
        if(depth>24 || count[0]++>2000)return;Rect bounds=new Rect();node.getBoundsInScreen(bounds);
        out.append("  ".repeat(depth)).append(node.getClassName()).append(" id=").append(node.getViewIdResourceName()).append(" pkg=").append(node.getPackageName()).append(" bounds=").append(bounds).append(" visible=").append(node.isVisibleToUser()).append(" clickable=").append(node.isClickable()).append(" enabled=").append(node.isEnabled()).append(" focusable=").append(node.isFocusable()).append(" focused=").append(node.isFocused()).append(" checked=").append(node.isChecked()).append(" text=").append(shortText(node.getText())).append(" desc=").append(shortText(node.getContentDescription()));
        if(Build.VERSION.SDK_INT>=30)out.append(" state=").append(shortText(node.getStateDescription()));out.append('\n');
        for(int i=0;i<node.getChildCount();i++){var child=node.getChild(i);if(child!=null){try{dumpNode(child,out,depth+1,count);}finally{child.recycle();}}}
    }
    private static String shortText(CharSequence value){if(value==null)return "null";String s=value.toString().replace('\n',' ');return s.length()>256?s.substring(0,256)+"…[length="+s.length()+"]":s;}
    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    private String shell(String command,String name){
        var descriptor=new AtomicReference<ParcelFileDescriptor>();var executor=Executors.newSingleThreadExecutor();
        var future=executor.submit(() -> {var fd=automation.executeShellCommand(command);descriptor.set(fd);try(var input=new ParcelFileDescriptor.AutoCloseInputStream(fd);var bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int read;while((read=input.read(buffer))!=-1){bytes.write(buffer,0,read);if(bytes.size()>2*1024*1024)throw new java.io.IOException("Diagnostic bound");}return bytes.toString("UTF-8");}});
        String result;
        try{result=future.get(5,TimeUnit.SECONDS);}catch(Exception error){result="UNAVAILABLE: "+error;future.cancel(true);try{var fd=descriptor.get();if(fd!=null)fd.close();}catch(Exception ignored){}}
        finally{executor.shutdownNow();}
        write(name,result);return result;
    }
}
