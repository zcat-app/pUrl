package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Actual viewer notice dispatch/lifecycle; transport/filter behavior has separate wire tests. */
@RunWith(AndroidJUnit4.class)
public class RedirectCookieNoticeTest {
    private static final String URL = "https://purl.invalid/cookie-notice";
    private Context context;
    private boolean oldTor, oldJs, oldSafe;
    private Field clientField;
    private OkHttpClient oldClient;
    private final AtomicInteger pageCount = new AtomicInteger();

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        oldTor = SharedPreferencesUtils.isAppUseTor(context);
        oldJs = SharedPreferencesUtils.isAppUseJavascript(context);
        oldSafe = SharedPreferencesUtils.isAppUseSafeBrowsing(context);
        SharedPreferencesUtils.setAppUseTor(context, false);
        SharedPreferencesUtils.setAppUseJavascript(context, false);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, false);
        clientField = TorUtils.class.getDeclaredField("httpClientNoTor");
        clientField.setAccessible(true);
        oldClient = (OkHttpClient) clientField.get(null);
        clientField.set(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            if (!chain.request().url().toString().equals(URL)) throw new java.io.IOException("Outside fixture");
            final var html = "<!doctype html><html><head><link rel='icon' href='data:,'><title>notice-"
                    + pageCount.incrementAndGet() + "</title></head><body>Fixture</body></html>";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("Content-Type", "text/html; charset=UTF-8")
                    .body(ResponseBody.create(MediaType.parse("text/html"), html)).build();
        }).build());
    }

    @After public void tearDown() throws Exception {
        clientField.set(null, oldClient);
        SharedPreferencesUtils.setAppUseTor(context, oldTor);
        SharedPreferencesUtils.setAppUseJavascript(context, oldJs);
        SharedPreferencesUtils.setAppUseSafeBrowsing(context, oldSafe);
    }

    @Test public void latePageStartedDoesNotResetNoticeAndNewNavigationRejectsOldCallback() {
        try (final var scenario = launch()) {
            awaitPage(scenario, 1);
            final var activity = new AtomicReference<WebActivity>();
            final var original = new AtomicReference<RedirectCookieNoticeState.Token>();
            scenario.onActivity(value -> {
                activity.set(value);
                original.set(state(value).requestStarted(URL + "/resource", false, false));
                assertEquals(View.GONE, notice(value).getVisibility());
            });
            // Runs from the instrumentation thread, like the network-thread callback.
            blocked(activity.get(), original.get());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(value -> {
                assertEquals(View.VISIBLE, notice(value).getVisibility());
                final TextView text = notice(value).findViewById(R.id.info_view);
                assertEquals(value.getString(R.string.redirect_cookies_blocked), text.getText().toString());
                assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, text.getAccessibilityLiveRegion());
                final WebView web = value.findViewById(R.id.activity_web_view);
                // Exercise the problematic ordering: interception's notification
                // has already happened when the page-start callback arrives.
                web.getWebViewClient().onPageStarted(web, URL, null);
                invoke(value, "hideCookieNotice", new Class<?>[0]);
            });
            blocked(activity.get(), original.get());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(value -> {
                assertEquals("A late page-start cannot allow another notice", View.GONE, notice(value).getVisibility());
                value.findViewById(R.id.tor_load_page).performClick();
            });
            awaitPage(scenario, 2);
            blocked(activity.get(), original.get());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(value -> {
                assertEquals(View.GONE, notice(value).getVisibility());
                blocked(value, state(value).requestStarted(URL + "/fresh-resource", false, false));
                assertEquals(View.VISIBLE, notice(value).getVisibility());
            });
        }
    }

    @Test public void queuedBackgroundAndDestroyedCallbacksNeverShowAfterResume() {
        final var scenario = launch();
        final var activity = new AtomicReference<WebActivity>();
        final var old = new AtomicReference<RedirectCookieNoticeState.Token>();
        final var background = new AtomicReference<RedirectCookieNoticeState.Token>();
        try {
            awaitPage(scenario, 1);
            scenario.onActivity(value -> {
                activity.set(value);
                old.set(state(value).requestStarted(URL + "/old", false, false));
            });
            scenario.moveToState(Lifecycle.State.STARTED);
            blocked(activity.get(), old.get());
            scenario.onActivity(value -> {
                assertEquals(View.GONE, notice(value).getVisibility());
                background.set(state(value).requestStarted(URL + "/background", false, false));
            });
            scenario.moveToState(Lifecycle.State.RESUMED);
            blocked(activity.get(), old.get());
            blocked(activity.get(), background.get());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(value -> {
                assertEquals(View.GONE, notice(value).getVisibility());
                blocked(value, state(value).requestStarted(URL + "/current", false, false));
                assertEquals(View.VISIBLE, notice(value).getVisibility());
            });
            scenario.moveToState(Lifecycle.State.STARTED);
            scenario.onActivity(value -> assertEquals("Pausing dismisses a visible notice", View.GONE, notice(value).getVisibility()));
        } finally { scenario.close(); }
        blocked(activity.get(), old.get());
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertNull(state(activity.get()).requestStarted(URL, true, false));
    }

    @Test public void issuedNoticeUsesItsTextAndCannotHideTheBlockingNotice() {
        try (final var scenario = launch()) {
            awaitPage(scenario, 1);
            scenario.onActivity(activity -> {
                final var token = state(activity).requestStarted(URL + "/session", false, false);
                invoke(activity, "onRedirectCookiesUsed", new Class<?>[]{RedirectCookieNoticeState.Token.class}, token);
                assertEquals(View.VISIBLE, notice(activity).getVisibility());
                final TextView text = notice(activity).findViewById(R.id.info_view);
                assertEquals(activity.getString(R.string.redirect_cookies_used), text.getText().toString());
                blocked(activity, token);
                assertEquals(activity.getString(R.string.redirect_cookies_blocked), text.getText().toString());
                invoke(activity, "onRedirectCookiesUsed", new Class<?>[]{RedirectCookieNoticeState.Token.class}, token);
                assertEquals(activity.getString(R.string.redirect_cookies_blocked), text.getText().toString());
            });
        }
    }

    @Test public void issuedNoticeHasExplicitTranslationsInEveryShippedLanguage() {
        final String[][] expected = {
            {"en", "Cookies set by this site were used during a redirect."},
            {"cs", "Při přesměrování byly použity soubory cookie nastavené tímto webem."},
            {"es", "Durante una redirección se usaron cookies establecidas por este sitio."},
            {"ru", "При перенаправлении использованы файлы cookie, установленные этим сайтом."}
        };
        for (final var entry : expected) {
            final var configuration = new Configuration(context.getResources().getConfiguration());
            configuration.setLocale(Locale.forLanguageTag(entry[0]));
            assertEquals(entry[1], context.createConfigurationContext(configuration).getString(R.string.redirect_cookies_used));
        }
    }

    @Test public void noticeHasExplicitTranslationsInEveryShippedLanguage() {
        final String[][] expected = {
                {"en", "Some cookies were blocked during a redirect. You may need to sign in again."},
                {"cs", "Při přesměrování byly některé soubory cookie zablokovány. Možná se budete muset znovu přihlásit."},
                {"es", "Se bloquearon algunas cookies durante una redirección. Puede que tengas que volver a iniciar sesión."},
                {"ru", "При перенаправлении некоторые файлы cookie были заблокированы. Возможно, потребуется снова войти в аккаунт."}
        };
        for (final var entry : expected) {
            final var configuration = new Configuration(context.getResources().getConfiguration());
            configuration.setLocale(Locale.forLanguageTag(entry[0]));
            assertEquals(entry[1], context.createConfigurationContext(configuration).getString(R.string.redirect_cookies_blocked));
        }
    }

    private ActivityScenario<WebActivity> launch() {
        final var intent = new Intent(context, WebActivity.class);
        intent.putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, URL);
        return ActivityScenario.launch(intent);
    }
    private static RedirectCookieNoticeState state(final WebActivity activity) {
        try {
            final var field = WebActivity.class.getDeclaredField("redirectCookieNotices");
            field.setAccessible(true);
            return (RedirectCookieNoticeState) field.get(activity);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static View notice(final WebActivity activity) { return activity.findViewById(R.id.redirect_cookie_notice); }
    private static void blocked(final WebActivity activity, final RedirectCookieNoticeState.Token token) {
        invoke(activity, "onRedirectCookiesBlocked", new Class<?>[]{RedirectCookieNoticeState.Token.class}, token);
    }
    private static void invoke(final WebActivity activity, final String name, final Class<?>[] types, final Object... args) {
        try {
            final var method = WebActivity.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(activity, args);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void awaitPage(final ActivityScenario<WebActivity> scenario, final int number) {
        final var title = new AtomicReference<String>();
        final long deadline = SystemClock.elapsedRealtime() + 10000;
        do {
            scenario.onActivity(activity -> title.set(((WebView) activity.findViewById(R.id.activity_web_view)).getTitle()));
            if (("notice-" + number).equals(title.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Fixture page did not finish");
    }
}
