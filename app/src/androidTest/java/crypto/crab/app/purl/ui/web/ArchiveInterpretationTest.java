package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.ui.web.ArchiveLinksCorpus.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.MainActivity;

/** P-035 parser/renderer prerequisites, independent of production archive policy. */
@RunWith(AndroidJUnit4.class)
public class ArchiveInterpretationTest {
    private static final String ORIGIN = "https://saved.invalid/folder/page";

    @Test public void mainPartSelectionIsObservedBeforeChoosingAcceptance() throws Exception {
        String first = part("<first>", ORIGIN, page("FIRST", "<a href='/first'>First</a>"));
        String second = part("<second>", "https://saved.invalid/second", page("SECOND", "<a href='/second'>Second</a>"));
        for (String params : new String[]{"", "; start=\"<first>\"", "; start=\"<second>\""}) {
            byte[] bytes = multipart(params, first, second);
            var index = ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> false);
            try (var view = new Document(bytes, ".mht")) {
                String title = view.title();
                assertTrue("Known synthetic main content", "FIRST".equals(title) || "SECOND".equals(title));
                Log.i("PurlArchiveInterpret", "ROOT params=" + params + " displayed=" + title
                        + " extracted=" + index.links.get(0).url);
                if (!params.contains("second")) assertEquals("FIRST", title);
            }
        }
    }

    @Test public void supportedEncodingAndBaseInputsRender() throws Exception {
        String utf8 = page("Český Café", "<base href='https://saved.invalid/base/'><a href='#section'>Section</a>");
        try (var view = new Document(utf8.getBytes(StandardCharsets.UTF_8), ".html")) {
            assertEquals("Český Café", view.title());
        }
        try (var view = new Document(archive(utf8, ORIGIN), ".mht")) {
            assertEquals("Český Café", view.title());
        }
        String latin = "Content-Type: text/html; charset=windows-1252\r\nContent-Location: " + ORIGIN
                + "\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n"
                + "<html><head><title>Caf=E9</title></head><body><a href=3D'/caf=E9'>Caf=E9</a></body></html>";
        byte[] bytes = multipart("", latin);
        var parsed = ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> false);
        assertEquals("Café", parsed.links.get(0).label);
        try (var view = new Document(bytes, ".mht")) { assertEquals("Café", view.title()); }
    }

    @Test public void activeHtmlBaseMatchesScriptsOffRendererDespiteInertAndForeignBases() throws Exception {
        String inert = "<template><base href='https://template.invalid/'></template>";
        for (String bases : new String[]{
                inert + "<svg><base href='https://foreign.invalid/'/></svg><base href='https://active.invalid/'>",
                inert + "<svg><template><foreignObject><base href='https://active.invalid/'>"
                        + "</foreignObject></template></svg><base href='https://later.invalid/'>"}) {
            byte[] bytes = page("BASE", bases + "<a href='x' style='display:block;position:fixed;top:0;right:0;bottom:0;left:0'>Open</a>")
                    .getBytes(StandardCharsets.UTF_8);
            try (var view = new Document(bytes, ".html")) {
                assertEquals("BASE", view.title());
                String renderedDestination = view.activateLink();
                assertEquals("https://active.invalid/x", renderedDestination);
                var parsed = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false);
                assertEquals(ArchiveDocument.IndexState.READY, parsed.index.state);
                assertEquals(renderedDestination, parsed.index.links.get(0).url);
                Log.i("PurlArchiveInterpret", "ACTIVE_BASE destination=" + renderedDestination);
            }
        }
    }

    @Test public void noscriptBaseInterpretationIsObservedWithScriptsOff() throws Exception {
        for (boolean foreign : new boolean[]{true, false}) {
            String bases = foreign
                    ? "<noscript><svg><base href='https://wrong.invalid/'/></svg></noscript>"
                        + "<base href='https://right.invalid/'>"
                    : "<noscript><base href='https://legitimate.invalid/'></noscript>"
                        + "<base href='https://right.invalid/'>";
            byte[] bytes = page("NOSCRIPT", bases + "<a href='x' style='display:block;position:fixed;top:0;right:0;bottom:0;left:0'>Open</a>")
                    .getBytes(StandardCharsets.UTF_8);
            try (var view = new Document(bytes, ".html")) {
                assertEquals("NOSCRIPT", view.title());
                String rendered = view.activateLink();
                assertEquals(foreign ? "https://right.invalid/x" : "https://legitimate.invalid/x", rendered);
                var parsed = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false).index;
                assertEquals(ArchiveDocument.IndexState.UNAVAILABLE, parsed.state);
                assertTrue("Unsupported noscript interpretation publishes no destination", parsed.links.isEmpty());
                Log.i("PurlArchiveInterpret", "NOSCRIPT foreign=" + foreign + " rendered=" + rendered
                        + " index=" + parsed.state + " indexed=" + (parsed.links.isEmpty() ? "none" : parsed.links.get(0).url));
            }
        }
    }

    @Test public void legacyQueryInterpretationIsObservedWithScriptsOff() throws Exception {
        String[][] cases = {
                {"windows-1252", "?q=café", "https://saved.invalid/folder/page?q=caf%E9"},
                {"windows-1252", "?q=cafe", "https://saved.invalid/folder/page?q=cafe"},
                {"windows-1252", "?q=caf%E9", "https://saved.invalid/folder/page?q=caf%E9"},
                {"UTF-8", "?q=café", "https://saved.invalid/folder/page?q=caf%C3%A9"},
                {"windows-1252", "/café?q=1", "https://saved.invalid/caf%C3%A9?q=1"}
        };
        for (String[] test : cases) {
            String html = "<!doctype html><html><head><meta charset='" + test[0]
                    + "'><title>ENCODING</title></head><body><a href='" + test[1]
                    + "' style='display:block;position:fixed;top:0;right:0;bottom:0;left:0'>Open</a></body></html>";
            String part = "Content-Type: text/html; charset=" + test[0] + "\r\nContent-Location: " + ORIGIN
                    + "\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                    + java.util.Base64.getMimeEncoder(76, new byte[]{13, 10})
                    .encodeToString(html.getBytes(java.nio.charset.Charset.forName(test[0])));
            byte[] bytes = multipart("", part);
            try (var view = new Document(bytes, ".mht")) {
                assertEquals("ENCODING", view.title());
                String rendered = view.activateLink();
                assertEquals(test[2], rendered);
                var parsed = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false).index;
                assertEquals(ArchiveDocument.IndexState.READY, parsed.state);
                if (test[0].equals("windows-1252") && test[1].equals("?q=café")) {
                    assertTrue("Unverified legacy query is omitted", parsed.links.isEmpty());
                    assertEquals(1, parsed.omitted);
                } else assertEquals(rendered, parsed.links.get(0).url);
                Log.i("PurlArchiveInterpret", "LEGACY_QUERY charset=" + test[0] + " href=" + test[1]
                        + " rendered=" + rendered + " index=" + parsed.state
                        + " indexed=" + (parsed.links.isEmpty() ? "none" : parsed.links.get(0).url));
            }
        }
    }

    @Test public void hostlessAbsoluteReferencesAreOmittedDespiteBrowserBaseResolution() throws Exception {
        String[][] cases = {
                {"https:target.invalid", "https://saved.invalid/folder/target.invalid"},
                {"https:/target.invalid", "https://saved.invalid/target.invalid"},
                {"https://target.invalid/", "https://target.invalid/"},
                {"//target.invalid/", "https://target.invalid/"}
        };
        for (int i = 0; i < cases.length; i++) {
            byte[] bytes = archive(page("SCHEME", "<a href='" + cases[i][0]
                    + "' style='display:block;position:fixed;top:0;right:0;bottom:0;left:0'>Open</a>"), ORIGIN);
            try (var view = new Document(bytes, ".mht")) {
                assertEquals("SCHEME", view.title());
                String rendered = view.activateLink(); assertEquals(cases[i][1], rendered);
                var index = ArchiveDocument.read(new ByteArrayInputStream(bytes), () -> false).index;
                assertEquals(ArchiveDocument.IndexState.READY, index.state);
                if (i < 2) { assertTrue(index.links.isEmpty()); assertEquals(1, index.omitted); }
                else assertEquals(rendered, index.links.get(0).url);
                Log.i("PurlArchiveInterpret", "SCHEME href=" + cases[i][0] + " rendered=" + rendered
                        + " indexed=" + (index.links.isEmpty() ? "none" : index.links.get(0).url));
            }
        }
    }

    private static String page(String title, String body) {
        return "<!doctype html><html><head><meta charset='utf-8'><title>" + title
                + "</title></head><body>" + body + "</body></html>";
    }
    private static final class Document implements AutoCloseable {
        final ActivityScenario<MainActivity> scenario;
        final File file;
        final WebView[] web = new WebView[1];
        final CountDownLatch finished = new CountDownLatch(1);
        final AtomicReference<String> navigation = new AtomicReference<>();
        Document(byte[] bytes, String suffix) throws Exception {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            file = File.createTempFile("p035-interpret-", suffix, context.getCacheDir());
            Files.write(file.toPath(), bytes);
            String uri = Uri.fromFile(file).toString();
            scenario = ActivityScenario.launch(new Intent(context, MainActivity.class));
            BoundedActivityAction.onActivity(scenario, activity -> {
                web[0] = new WebView(activity);
                var settings = web[0].getSettings();
                settings.setJavaScriptEnabled(false);
                settings.setDomStorageEnabled(false);
                settings.setDefaultTextEncodingName("UTF-8");
                settings.setBlockNetworkLoads(true);
                settings.setAllowFileAccess(true);
                settings.setAllowContentAccess(false);
                settings.setAllowFileAccessFromFileURLs(false);
                settings.setAllowUniversalAccessFromFileURLs(false);
                settings.setSafeBrowsingEnabled(false);
                settings.setLoadsImagesAutomatically(true);
                web[0].setWebViewClient(new WebViewClient() {
                    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                        if (r.isForMainFrame() && uri.equals(r.getUrl().toString())) return null;
                        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        navigation.set(r.getUrl().toString());
                        return true;
                    }
                    @Override public void onPageFinished(WebView v, String url) { finished.countDown(); }
                });
                activity.setContentView(web[0]);
                web[0].loadUrl(uri);
            });
        }
        String title() throws Exception {
            assertTrue("Rendering completed", finished.await(10, TimeUnit.SECONDS));
            AtomicReference<String> result = new AtomicReference<>();
            BoundedActivityAction.onActivity(scenario, a -> result.set(web[0].getTitle()));
            return result.get();
        }
        String activateLink() {
            onView(isAssignableFrom(WebView.class)).perform(click());
            long deadline = SystemClock.elapsedRealtime() + 10000;
            while (navigation.get() == null && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(10);
            assertNotNull("Real scripts-off anchor navigation observed", navigation.get());
            return navigation.get();
        }
        @Override public void close() throws Exception {
            try {
                BoundedActivityAction.onActivity(scenario, a -> {
                    web[0].stopLoading();
                    ((ViewGroup) web[0].getParent()).removeView(web[0]);
                    web[0].destroy();
                });
            } finally { scenario.close(); Files.deleteIfExists(file.toPath()); }
        }
    }
}
