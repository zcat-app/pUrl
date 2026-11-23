package crypto.crab.app.purl.nym;

import android.content.pm.ApplicationInfo;

import org.junit.Test;

import java.util.Set;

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

    @Test public void requiresTheWholeVerifiedConfiguration() {
        final var supported = new NymReleaseAdmission.Configuration(34, 4096, "fixture.webview", 100);
        final var verified = Set.of(supported);

        assertTrue(NymReleaseAdmission.matches(verified, supported));
        assertFalse(NymReleaseAdmission.matches(Set.of(), supported));
        assertFalse(NymReleaseAdmission.matches(verified, null));
        assertFalse(NymReleaseAdmission.matches(verified,
                new NymReleaseAdmission.Configuration(35, 4096, "fixture.webview", 100)));
        assertFalse(NymReleaseAdmission.matches(verified,
                new NymReleaseAdmission.Configuration(34, 16384, "fixture.webview", 100)));
        assertFalse(NymReleaseAdmission.matches(verified,
                new NymReleaseAdmission.Configuration(34, 4096, "different.webview", 100)));
        assertFalse(NymReleaseAdmission.matches(verified,
                new NymReleaseAdmission.Configuration(34, 4096, "fixture.webview", 101)));
    }
}
