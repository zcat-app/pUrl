package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.CompoundButton;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pRequestTiming;
import crypto.crab.app.purl.i2p.RedirectTimingFixture;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import okhttp3.*;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Production viewer adapter/debugger/retained delivery with controlled socket timing inputs.
 * Direct viewer ownership; no I2P preparation, native readiness or worker-clock claim. */
@RunWith(AndroidJUnit4.class)
public final class RedirectTimingHandoffDeviceTest {
    @Test public void sameConnectionRedirectInspectsAndDeliversOriginalFinalBytesWithoutRefetch() throws Exception { exercise(false); }
    @Test public void replacedConnectionRedirectInspectsCurrentTimingAndDeliversWithoutRefetch() throws Exception { exercise(true); }
    private void exercise(boolean replace) throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final boolean oldTor=SharedPreferencesUtils.isAppUseTor(context), oldJs=SharedPreferencesUtils.isAppUseJavascript(context), oldSafe=SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        final Field clientField=TorUtils.class.getDeclaredField("httpClientNoTor"); clientField.setAccessible(true);
        final var previous=(OkHttpClient)clientField.get(null);
        try (final var fixture = RedirectTimingFixture.forViewerReload(replace)) {
            SharedPreferencesUtils.setAppUseTor(context,false); SharedPreferencesUtils.setAppUseJavascript(context,false); SharedPreferencesUtils.setAppUseSafeBrowsing(context,false);
            // Direct snapshots the client at launch. Only the initial document is synthetic.
            // OkHttp creates the listener before interceptors run, so identify that same Call here.
            final var bootstrap = new AtomicReference<Call>();
            final var client = fixture.client.newBuilder()
                    .eventListenerFactory(call -> {
                        if (bootstrap.compareAndSet(null, call)) {
                            assertEquals("GET", call.request().method());
                            assertEquals(RedirectTimingFixture.ORIGIN + "/start", call.request().url().toString());
                            return EventListener.NONE;
                        }
                        return fixture.client.eventListenerFactory().create(call);
                    })
                    .addInterceptor(chain -> {
                        if (chain.call() != bootstrap.get()) return chain.proceed(chain.request());
                        return new Response.Builder()
                                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .header("Content-Type","text/html; charset=UTF-8").header("Cache-Control","no-store")
                                .body(ResponseBody.create("<!doctype html><title>timing-bootstrap</title><link rel='icon' href='data:,'>",MediaType.get("text/html"))).build();
                    }).build();
            clientField.set(null, client);
            try (final ActivityScenario<WebActivity> scenario=ActivityScenario.launch(new Intent(context,WebActivity.class)
                         .putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,RedirectTimingFixture.ORIGIN+"/start"));
                 final var finish=BoundedActivityAction.finishBeforeClose(scenario)) {
                await(scenario, a -> {
                    final WebView view = a.findViewById(R.id.activity_web_view);
                    return view != null && "timing-bootstrap".equals(view.getTitle());
                }, "Initial controlled document");
                assertNull("Only explicit reload may start the timing fixture", fixture.original.get());
                BoundedActivityAction.onActivity(scenario,a -> { if(a.findViewById(R.id.advanced_layout).getVisibility()!=View.VISIBLE)assertTrue(a.findViewById(R.id.advanced).performClick()); });
                click(scenario,R.id.enable_debug_switch);
                click(scenario, R.id.action_reload_command, fixture::startPeer);
                final var requestId=new AtomicReference<Long>();
                for(int i=0;i<2;i++) {
                    final var before=new AtomicReference<RequestDebugger.Pause>();
                    await(scenario,a -> { final var pause=debugger(a).head(); if(pause==null)return false;
                        assertFalse(pause.sent); if(requestId.get()==null)requestId.set(pause.request); else assertEquals(requestId.get().longValue(),pause.request);
                        before.set(pause); return true; },"Original pre-send checkpoint");
                    click(scenario,R.id.action_step);
                    await(scenario,a -> debugger(a).head()!=before.get(),"Original checkpoint advanced");
                }
                await(scenario,a -> { final var pause=debugger(a).head(); if(pause==null || !pause.sent)return false;
                    assertEquals(requestId.get().longValue(),pause.request); return true; },"Original final-response checkpoint");
                fixture.verify(replace);
                final var held=fixture.connection(); assertEquals(fixture.hops.get(1).incarnation,held.incarnation);
                if(replace)assertNotEquals(fixture.hops.get(0).incarnation,held.incarnation);
                final var responsePause=new AtomicReference<RequestDebugger.Pause>();
                BoundedActivityAction.onActivity(scenario,a -> responsePause.set(debugger(a).head()));
                click(scenario,R.id.action_step);
                await(scenario,a -> { final var pause=debugger(a).head(); if(pause==null || pause==responsePause.get())return false;
                    assertTrue(pause.sent); assertEquals(requestId.get().longValue(),pause.request);
                    return ((TextView)a.findViewById(R.id.response_code)).getText().toString().startsWith("200"); },"Original final status inspected");
                assertEquals(held.incarnation,fixture.connection().incarnation);
                fixture.releaseBody.countDown(); click(scenario,R.id.action_run);
                await(scenario,a -> { final WebView view=a.findViewById(R.id.activity_web_view);
                    return view != null && (RedirectTimingFixture.ORIGIN+"/final").equals(view.getUrl()) && "retained-timing-final".equals(view.getTitle())
                            && debugger(a).pendingCount()==0 && ((ViewerRequestScope)field(a,"requestScope")).activeCount()==0;
                },"Retained final bytes delivered once at destination URL");
                assertEquals(I2pRequestTiming.Kind.RELEASED,fixture.timing.get().snapshot().kind);
                fixture.verify(replace);
                android.util.Log.i("P053RedirectTiming","sdk="+android.os.Build.VERSION.SDK_INT+",abi="+android.os.Build.SUPPORTED_ABIS[0]
                        +",is64Bit="+android.os.Process.is64Bit()+",hardware="+android.os.Build.HARDWARE+",page="+android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)+",replace="+replace
                        +",original_call=true,original_debugger_request=true,final_inspected=true,retained_no_refetch=true");
            }
        } finally {
            clientField.set(null,previous);
            SharedPreferencesUtils.setAppUseTor(context,oldTor); SharedPreferencesUtils.setAppUseJavascript(context,oldJs); SharedPreferencesUtils.setAppUseSafeBrowsing(context,oldSafe);
        }
    }
    @Test public void currentArchiveCapabilitiesAreReachableInDetailsInAllLocales() throws Exception {
        final var target=InstrumentationRegistry.getInstrumentation().getTargetContext(); final String old=SharedPreferencesUtils.getAppLanguage(target);
        final var locale=java.util.Locale.getDefault();
        final String[] languages={"en","cs","es","ru"};
        final String[] capabilities={"save an online I2P page", "stránku I2P", "página I2P", "страницу I2P"};
        final String[] confirmation={"requires confirmation", "vyžaduje potvrzení", "requiere confirmación", "требует подтверждения"};
        try {
            for(int i=0;i<languages.length;i++) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(target,languages[i]));
                final int selected=i;
                try(final ActivityScenario<crypto.crab.app.purl.i2p.I2pVisitActivity> scenario=ActivityScenario.launch(new Intent(target,crypto.crab.app.purl.i2p.I2pVisitActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW,"http://"+"a".repeat(52)+".b32.i2p/"));final var cleanup=BoundedActivityAction.finishBeforeClose(scenario)) {
                    await(scenario, activity -> activity.findViewById(R.id.i2p_connection_privacy) != null,
                            "I2P Details controls mounted");
                    BoundedActivityAction.onActivity(scenario,activity -> {
                        assertEquals(languages[selected],activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                        assertTrue(activity.findViewById(R.id.viewer_network_details_toggle).performClick());
                    });
                    await(scenario, activity -> {
                        final var dialog = i2pDetailsDialog(activity);
                        if (dialog == null || !dialog.isShowing()) return false;
                        final TextView text = dialog.findViewById(R.id.i2p_connection_facts_text);
                        return text != null && text.getLayout() != null && text.getHeight() > 0;
                    }, "I2P Facts sheet text is laid out in " + languages[selected]);
                    final var targetLines = new Rect();
                    BoundedActivityAction.onActivity(scenario, activity -> {
                        final TextView text = i2pDetailsDialog(activity).findViewById(R.id.i2p_connection_facts_text);
                        final String shown = text.getText().toString();
                        assertTrue(shown, shown.contains(capabilities[selected]));
                        final int confirmationStart = shown.indexOf(confirmation[selected]);
                        assertTrue(shown, confirmationStart >= 0);
                        assertTrue(shown, shown.contains("16"));
                        assertTrue(shown, shown.contains(activity.getString(R.string.i2p_visit_details_text)));
                        final var layout = text.getLayout();
                        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(0, layout.getEllipsisCount(line));
                        final int first = layout.getLineForOffset(confirmationStart);
                        final int last = layout.getLineForOffset(confirmationStart + confirmation[selected].length() - 1);
                        final int padding = text.getTotalPaddingTop();
                        targetLines.set(0, padding + layout.getLineTop(first), 1, padding + layout.getLineBottom(last));
                        // The framework mutates the argument while walking ancestor coordinates.
                        text.requestRectangleOnScreen(new Rect(targetLines), true);
                    });
                    await(scenario, activity -> {
                        final TextView text = i2pDetailsDialog(activity).findViewById(R.id.i2p_connection_facts_text);
                        final var visible = new Rect();
                        return text.isShown() && text.getLocalVisibleRect(visible)
                                && visible.top <= targetLines.top && visible.bottom >= targetLines.bottom;
                    }, "Current localized I2P archive capability can scroll into view in " + languages[selected]);
                }
            }
            android.util.Log.i("P053ReviewDetails","sdk="+android.os.Build.VERSION.SDK_INT+",abi="+android.os.Build.SUPPORTED_ABIS[0]+",is64Bit="+android.os.Process.is64Bit()+",page="+android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)+",hardware="+android.os.Build.HARDWARE+",locales=en,cs,es,ru");
        } finally { assertTrue(SharedPreferencesUtils.setAppLanguage(target,old)); java.util.Locale.setDefault(locale); }
    }
    private static android.app.Dialog i2pDetailsDialog(crypto.crab.app.purl.i2p.I2pVisitActivity activity) {
        final Object sheets = field(activity.getClass(), activity, "sheets");
        return (android.app.Dialog) field(sheets.getClass(), sheets, "dialog");
    }

    private static Object field(Object owner,String name) { return field(WebActivity.class, owner, name); }
    private static Object field(Class<?> type, Object owner, String name) {
        try { final var f=type.getDeclaredField(name); f.setAccessible(true); return f.get(owner); }
        catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }
    private static RequestDebugger debugger(WebActivity a){return (RequestDebugger)field(a,"debugger");}
    private static void click(ActivityScenario<WebActivity> scenario,int id) {
        click(scenario, id, () -> {});
    }
    private static void click(ActivityScenario<WebActivity> scenario, int id, Runnable beforeClick) {
        await(scenario,a -> { final View v=a.findViewById(id); if(!v.isShown()||!v.isEnabled()||v.getWidth()==0||v.getHeight()==0||v.isLayoutRequested())return false;
            v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),true); return v.getGlobalVisibleRect(new Rect()); },"Reachable control "+id);
        BoundedActivityAction.onActivity(scenario, a -> {
            final View v = a.findViewById(id);
            beforeClick.run();
            if (v instanceof CompoundButton) v.performClick();
            else assertTrue(v.performClick());
        });
    }
    private static <A extends WebActivity> void await(ActivityScenario<A> scenario,Predicate<A> condition,String message) {
        final long until=SystemClock.elapsedRealtime()+15000;
        do { final var pass=new java.util.concurrent.atomic.AtomicBoolean(); BoundedActivityAction.onActivity(scenario,a -> pass.set(condition.test(a)));
            if(pass.get())return; SystemClock.sleep(25); } while(SystemClock.elapsedRealtime()<until);
        fail(message);
    }
}
