package crypto.crab.app.purl.ui.web;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsEditor;
import crypto.crab.app.purl.nym.WebDnsPreferences;
import crypto.crab.app.purl.ui.WebDnsTestRecord;
import okhttp3.HttpUrl;

import static org.junit.Assert.*;

/** Offline policy checks before a call or socket can be opened. */
@RunWith(AndroidJUnit4.class)
public final class DirectDnsProxyPolicyTest {
    @Test public void distinguishSiteAndResolverRefusalBeforeLookupAndSkipResolverForLiterals() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var previous = ProxySelector.getDefault();
        var site = HttpUrl.get("https://site.purl-fixture.org/");
        try (var record = new WebDnsTestRecord(context)) {
            assertEquals(WebDnsEditor.Status.READY, new WebDnsEditor(context, WebDnsEditor.Scope.DIRECT)
                    .save(WebDnsEditor.Item.GOOGLE, "", ""));
            var selected = WebDnsPreferences.direct(context);
            assertEquals("dns.google", selected.host());
            var visit = new DirectDnsVisit(context, selected);
            var reason = DirectDnsVisit.class.getDeclaredField("failure");
            reason.setAccessible(true);
            var reported = (AtomicInteger) reason.get(visit);
            var queries = new ArrayList<String>();
            for (String blocked : List.of(site.host(), selected.host())) {
                ProxySelector.setDefault(new ProxySelector() {
                    @Override public List<Proxy> select(URI uri) {
                        if (!site.host().equals(uri.getHost()) && !selected.host().equals(uri.getHost())
                                && !"11.0.0.82".equals(uri.getHost())) return previous.select(uri);
                        queries.add(uri.getHost());
                        if (!blocked.equals(uri.getHost())) return List.of(Proxy.NO_PROXY);
                        return List.of(new Proxy(Proxy.Type.HTTP,
                                InetSocketAddress.createUnresolved("proxy.invalid", 8080)), Proxy.NO_PROXY);
                    }
                    @Override public void connectFailed(URI uri, SocketAddress address, IOException failure) {
                        fail("Policy refusal must precede connection");
                    }
                });
                int before = reported.get();
                assertThrows(IOException.class, () -> visit.checkHop(site, () -> false));
                assertEquals(before, reported.get());
                queries.clear();
                assertThrows(IOException.class, () -> visit.checkHop(site));
                if (blocked.equals(site.host())) {
                    assertEquals(List.of(site.host()), queries);
                    assertEquals(R.string.web_dns_proxy_destination, reported.get());
                } else {
                    assertEquals(List.of(site.host(), site.host(), selected.host()), queries);
                    assertEquals(R.string.web_dns_proxy_resolver, reported.get());
                    queries.clear();
                    visit.checkHop(HttpUrl.get("https://11.0.0.82/"));
                    assertEquals(List.of("11.0.0.82", "11.0.0.82"), queries);
                }
            }
        } finally { ProxySelector.setDefault(previous); }
    }
}
