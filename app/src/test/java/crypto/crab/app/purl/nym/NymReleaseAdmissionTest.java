package crypto.crab.app.purl.nym;

import android.content.pm.ApplicationInfo;

import org.junit.Test;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.nym.NymReleaseAdmission.Result.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NymReleaseAdmissionTest {
    @Test public void admitsAllSupportedAndroid11PlatformsWithPackagedReleaseWorker() {
        final var api34 = new NymReleaseAdmission.Platform(34, "aarch64", true, 4096L);
        final var release = NymReleaseAdmission.BASIC_RELEASE;
        assertEquals(AVAILABLE, release.platformResult(api34, 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(30, "aarch64", true, 4096L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(36, "aarch64", true, 4096L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, 16384L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(35, "aarch64", true, 16384L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(30, "x86_64", true, 4096L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(36, "x86_64", true, 16384L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(30, "armv7l", false, 4096L), 0, true));
        assertEquals(AVAILABLE, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", false, 4096L), 0, true));

        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(api34, ApplicationInfo.FLAG_DEBUGGABLE, true));
        assertEquals(WORKER_MISSING, release.platformResult(api34, 0, false));
        assertEquals(WORKER_MISSING, release.platformResult(new NymReleaseAdmission.Platform(36, "x86_64", true, 4096L), 0, false));
        assertEquals(WORKER_MISSING, release.platformResult(new NymReleaseAdmission.Platform(30, "armv7l", false, 4096L), 0, false));

        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(null, 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(29, "aarch64", true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, null, true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "  ", true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "armv7l", false, 16384L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, 65536L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, 0L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, -1L), 0, true));
    }

    @Test public void excludesKnownIncompatibleBuildEvenWhenProxyWouldPass() {
        final var platform = new NymReleaseAdmission.Platform(34, "aarch64", true, 4096L);
        final var release = new NymReleaseAdmission.ReleaseEvidence(
                Set.of(new NymReleaseAdmission.ProviderBuild("fixture.webview", 101)));
        final var installed = new AtomicReference<>(new NymReleaseAdmission.Provider("fixture.webview", 100, 1));
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, release::excludes, () -> {
            checks.incrementAndGet();
            return true;
        });
        assertEquals(AVAILABLE, release.platformResult(platform, 0, true));
        assertTrue(proxy.canOffer());
        assertTrue(proxy.permits());
        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 101, 2));
        assertEquals(PROVIDER_EXCLUDED, proxy.offerResult());
        assertEquals(PROVIDER_EXCLUDED, proxy.probeResult());
        assertEquals(1, checks.get());

        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 102, 3));
        assertTrue(proxy.canOffer());
        assertTrue(proxy.permits());
        assertEquals(2, checks.get());

        installed.set(new NymReleaseAdmission.Provider("oem.webview", 101, 4));
        assertTrue(proxy.canOffer());
        assertTrue(proxy.permits());
        assertEquals(3, checks.get());
    }

    @Test public void offersWithoutLoadingWebViewAndChecksEachProviderBuildOnce() {
        final var installed = new AtomicReference<>(new NymReleaseAdmission.Provider("fixture.webview", 100, 1));
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, () -> {
            checks.incrementAndGet();
            return true;
        });
        assertTrue(proxy.canOffer());
        assertEquals(0, checks.get());
        assertTrue(proxy.permits());
        assertTrue(proxy.canOffer());
        assertTrue(proxy.permits());
        assertEquals(1, checks.get());

        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 101, 2));
        assertTrue(proxy.permits());
        assertTrue(proxy.permits());
        assertEquals(2, checks.get());

        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 101, 3));
        assertTrue(proxy.permits());
        installed.set(new NymReleaseAdmission.Provider("another.webview", 101, 3));
        assertTrue(proxy.permits());
        assertEquals(4, checks.get());
    }

    @Test public void unsupportedOrMissingProviderCannotBorrowEarlierSupport() {
        final var installed = new AtomicReference<>(new NymReleaseAdmission.Provider("fixture.webview", 100, 1));
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, () -> {
            checks.incrementAndGet();
            return installed.get().version() == 100;
        });
        assertTrue(proxy.permits());
        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 101, 2));
        assertEquals(PROXY_UNSUPPORTED, proxy.probeResult());
        assertEquals(PROXY_UNSUPPORTED, proxy.probeResult());
        assertEquals(PROXY_UNSUPPORTED, proxy.offerResult());
        installed.set(null);
        assertEquals(PROVIDER_MISSING, proxy.offerResult());
        assertEquals(PROVIDER_MISSING, proxy.probeResult());
        assertEquals(2, checks.get());
        installed.set(new NymReleaseAdmission.Provider("fixture.webview", 100, 1));
        assertTrue(proxy.permits());
        assertEquals(3, checks.get());
    }

    @Test public void providerReplacementDuringProbeDiscardsTheResult() {
        final var installed = new AtomicReference<>(new NymReleaseAdmission.Provider("fixture.webview", 100, 1));
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, () -> {
            if (checks.incrementAndGet() == 1) {
                installed.set(new NymReleaseAdmission.Provider("fixture.webview", 101, 2));
                return true;
            }
            return false;
        });
        assertEquals(PROBE_INCONCLUSIVE, proxy.probeResult());
        assertEquals(PROXY_UNSUPPORTED, proxy.probeResult());
        assertEquals(PROXY_UNSUPPORTED, proxy.probeResult());
        assertEquals(2, checks.get());
    }

    @Test public void transientCapabilityProbeFailureIsNotCached() {
        final var provider = new NymReleaseAdmission.Provider("fixture.webview", 100, 1);
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(() -> provider, () -> {
            if (checks.incrementAndGet() == 1) throw new IllegalStateException("Provider startup interrupted");
            return true;
        });
        assertEquals(PROBE_INCONCLUSIVE, proxy.probeResult());
        assertTrue(proxy.permits());
        assertTrue(proxy.permits());
        assertEquals(2, checks.get());
    }

    @Test public void scriptNetworkRequiresMatchingProxyAndDocumentStartCapabilities() {
        final var release = new NymReleaseAdmission.ReleaseEvidence(
                Set.of(new NymReleaseAdmission.ProviderBuild("broken.webview", 50)));
        final var installed = new AtomicReference<>(new NymReleaseAdmission.Provider("app.vanadium.webview", 151, 1));
        final var proxyChecks = new AtomicInteger();
        final var scriptChecks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, release::excludes, () -> {
            proxyChecks.incrementAndGet();
            return installed.get().version() >= 100;
        });
        final var documentStart = new NymReleaseAdmission.ProxySupport(installed::get, release::excludes, () -> {
            scriptChecks.incrementAndGet();
            return installed.get().version() >= 151;
        });

        assertTrue(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertTrue(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertEquals(1, proxyChecks.get());
        assertEquals(1, scriptChecks.get());

        // Provider supports PROXY_OVERRIDE (basic browsing and native forms) but not DOCUMENT_START_SCRIPT.
        installed.set(new NymReleaseAdmission.Provider("legacy.webview", 120, 2));
        assertTrue(proxy.permits());
        assertFalse(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertEquals(2, proxyChecks.get());
        assertEquals(2, scriptChecks.get());

        // Provider fails PROXY_OVERRIDE: script probe is skipped.
        installed.set(new NymReleaseAdmission.Provider("old.webview", 80, 3));
        assertFalse(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertEquals(3, proxyChecks.get());
        assertEquals(2, scriptChecks.get());

        // Excluded provider refuses both basic browsing/forms and scripts without probing.
        installed.set(new NymReleaseAdmission.Provider("broken.webview", 50, 4));
        assertFalse(proxy.permits());
        assertFalse(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertEquals(3, proxyChecks.get());
        assertEquals(2, scriptChecks.get());
    }

    @Test public void scriptNetworkRejectsProviderChangeBetweenProbesAndTransientErrors() {
        final var first = new NymReleaseAdmission.Provider("fixture.webview", 151, 1);
        final var second = new NymReleaseAdmission.Provider("fixture.webview", 152, 2);
        final var third = new NymReleaseAdmission.Provider("fixture.webview", 153, 3);
        final var installed = new AtomicReference<>(first);
        final var proxy = new NymReleaseAdmission.ProxySupport(installed::get, () -> true);
        final var scriptCalls = new AtomicInteger();
        final var documentStart = new NymReleaseAdmission.ProxySupport(() -> {
            if (scriptCalls.get() == 0) installed.set(second);
            return installed.get();
        }, () -> {
            final int call = scriptCalls.incrementAndGet();
            if (call == 2) throw new LinkageError("WebView provider restarting");
            return true;
        });

        // First call observes `first` in proxy and `second` in documentStart -> mismatch rejected.
        assertFalse(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        // Second call observes `second` in both and succeeds (reusing cached documentStart for `second`).
        assertTrue(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        // Provider updates to `third`: transient LinkageError in documentStart is refused and not cached.
        installed.set(third);
        assertFalse(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        // Next call retries documentStart for `third` and succeeds once the provider stabilizes.
        assertTrue(NymReleaseAdmission.permitsScriptNetwork(proxy, documentStart));
        assertEquals(3, scriptCalls.get());
    }
}
