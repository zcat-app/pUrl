package crypto.crab.app.purl.nym;

import android.content.pm.ApplicationInfo;

import org.junit.Test;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.nym.NymReleaseAdmission.Result.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NymReleaseAdmissionTest {
    @Test public void requiresCoveredPlatformAndPackagedReleaseWorker() {
        final var observed = new NymReleaseAdmission.Platform(34, "aarch64", true, 4096L);
        final var release = NymReleaseAdmission.BASIC_RELEASE;
        assertEquals(AVAILABLE, release.platformResult(observed, 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(observed, ApplicationInfo.FLAG_DEBUGGABLE, true));
        assertEquals(WORKER_MISSING, release.platformResult(observed, 0, false));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", false, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "x86_64", true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(30, "aarch64", true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(36, "aarch64", true, 4096L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, 16384L), 0, true));
        assertEquals(PLATFORM_UNQUALIFIED, release.platformResult(new NymReleaseAdmission.Platform(34, "aarch64", true, -1), 0, true));
    }

    @Test public void excludesKnownIncompatibleBuildEvenWhenProxyWouldPass() {
        final var platform = new NymReleaseAdmission.Platform(34, "aarch64", true, 4096L);
        final var release = new NymReleaseAdmission.ReleaseEvidence(Set.of(platform),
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
}
