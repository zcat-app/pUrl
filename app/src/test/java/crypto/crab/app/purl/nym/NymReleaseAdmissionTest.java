package crypto.crab.app.purl.nym;

import android.content.pm.ApplicationInfo;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NymReleaseAdmissionTest {
    @Test public void requiresA64BitArm64ReleaseProcess() {
        final String[] armAbis = {"arm64-v8a", "armeabi-v7a"};
        assertTrue(NymReleaseAdmission.arm64Release(true, armAbis, 0));
        assertFalse(NymReleaseAdmission.arm64Release(false, armAbis, 0));
        assertFalse(NymReleaseAdmission.arm64Release(true, armAbis, ApplicationInfo.FLAG_DEBUGGABLE));
        assertFalse(NymReleaseAdmission.arm64Release(true, new String[]{"x86_64", "arm64-v8a"}, 0));
        assertFalse(NymReleaseAdmission.arm64Release(true, new String[0], 0));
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
        assertFalse(proxy.permits());
        assertFalse(proxy.permits());
        assertFalse(proxy.canOffer());
        installed.set(null);
        assertFalse(proxy.canOffer());
        assertFalse(proxy.permits());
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
        assertFalse(proxy.permits());
        assertFalse(proxy.permits());
        assertFalse(proxy.permits());
        assertEquals(2, checks.get());
    }

    @Test public void transientCapabilityProbeFailureIsNotCached() {
        final var provider = new NymReleaseAdmission.Provider("fixture.webview", 100, 1);
        final var checks = new AtomicInteger();
        final var proxy = new NymReleaseAdmission.ProxySupport(() -> provider, () -> {
            if (checks.incrementAndGet() == 1) throw new IllegalStateException("Provider startup interrupted");
            return true;
        });
        assertFalse(proxy.permits());
        assertTrue(proxy.permits());
        assertTrue(proxy.permits());
        assertEquals(2, checks.get());
    }
}
