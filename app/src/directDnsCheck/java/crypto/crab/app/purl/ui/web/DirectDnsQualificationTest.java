package crypto.crab.app.purl.ui.web;

import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.Test;
import org.junit.runner.RunWith;

import crypto.crab.app.purl.nym.DirectDnsCandidate;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import okhttp3.Request;

import static org.junit.Assert.*;

/** One authenticated GET, no renderer, redirect, alternate address, retry or user-supplied target. */
@RunWith(AndroidJUnit4.class)
@IsolatedTorProbe
public final class DirectDnsQualificationTest {
    @Test(timeout = 65_000) public void singleProviderHttps() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var args = InstrumentationRegistry.getArguments();
        assertEquals(getClass().getName() + "#singleProviderHttps", args.getString("class"));
        assertEquals("crypto.crab.app.purl.directdnscheck", context.getPackageName());
        assertEquals(0, context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE);
        var candidate = args.getString("purlDirectDnsPublic");
        assertNotNull(candidate);
        var visit = new DirectDnsVisit(context, DirectDnsCandidate.select(context, candidate));
        var request = new Request.Builder().url("https://example.org/").get().build();
        var live = new AtomicBoolean(true);
        long end = SystemClock.elapsedRealtime() + 50_000;
        var broker = visit.broker(() -> live.get() && SystemClock.elapsedRealtime() < end, () -> live.set(false));
        try {
            var client = DirectDnsVisit.managedClient(broker.endpoint(), live::get);
            assertFalse(client.followRedirects());
            assertFalse(client.followSslRedirects());
            assertFalse(client.retryOnConnectionFailure());
            visit.checkHop(request.url());
            var call = client.newCall(request);
            call.timeout().timeout(45, TimeUnit.SECONDS);
            try (var response = call.execute()) {
                assertTrue(live.get());
                assertEquals(200, response.code());
                assertEquals(request.url(), response.request().url());
                assertNotNull(response.handshake());
                assertNull(response.priorResponse());
                assertNull(response.cacheResponse());
                assertTrue(response.body().source().request(1));
            } finally {
                client.connectionPool().evictAll();
            }
        } finally {
            live.set(false);
            broker.close();
            assertTrue(broker.awaitStopped(5000));
        }
        var receipt = new Bundle();
        receipt.putString("direct_dns_candidate", candidate);
        receipt.putString("direct_dns_stage", "SINGLE_HTTPS_200_AND_BROKER_RETIRED");
        instrumentation.sendStatus(2, receipt);
    }
}
