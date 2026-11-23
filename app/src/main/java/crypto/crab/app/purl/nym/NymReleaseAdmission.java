package crypto.crab.app.purl.nym;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;

import java.util.Set;

import dalvik.system.BaseDexClassLoader;

/** Release evidence is separate from the public requester and resolver qualification. */
final class NymReleaseAdmission {
    record Configuration(int androidApi, long pageSize, String webViewPackage, long webViewVersion) { }

    // Register measured release configurations only after their B-13 evidence is accepted.
    private static final Configuration API_34_GOOGLE_WEBVIEW_810305003 =
            new Configuration(34, 4096L, "com.google.android.webview", 810305003L);
    private static final Set<Configuration> VERIFIED_RELEASES = Set.of(API_34_GOOGLE_WEBVIEW_810305003);
    // B-1 also requires positive TLS and refusal evidence for Chromium's native form path.
    private static final Set<Configuration> VERIFIED_NATIVE_FORMS = Set.of(API_34_GOOGLE_WEBVIEW_810305003);
    private static final Set<Configuration> VERIFIED_SCRIPT_NETWORK = Set.of(API_34_GOOGLE_WEBVIEW_810305003);

    private NymReleaseAdmission() { }

    static boolean permits(Context context) {
        if (VERIFIED_RELEASES.isEmpty() || !arm64ReleaseWithNative(context)) return false;
        return matches(VERIFIED_RELEASES, observedConfiguration());
    }

    static boolean permitsNativeForms(Context context) {
        return permitsCapability(context, VERIFIED_NATIVE_FORMS);
    }

    static boolean permitsScriptNetwork(Context context) {
        return permitsCapability(context, VERIFIED_SCRIPT_NETWORK);
    }

    private static boolean permitsCapability(Context context, Set<Configuration> verified) {
        if (verified.isEmpty() || !arm64ReleaseWithNative(context)) return false;
        final var observed = observedConfiguration();
        return matches(VERIFIED_RELEASES, observed) && matches(verified, observed);
    }

    private static Configuration observedConfiguration() {
        try {
            final var provider = WebView.getCurrentWebViewPackage();
            return provider == null ? null : new Configuration(Build.VERSION.SDK_INT,
                    Os.sysconf(OsConstants._SC_PAGESIZE), provider.packageName, provider.getLongVersionCode());
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    static boolean arm64ReleaseWithNative(Context context) {
        try {
            return arm64Release(Process.is64Bit(), Build.SUPPORTED_ABIS, context.getApplicationInfo().flags)
                    && context.getClassLoader() instanceof BaseDexClassLoader loader
                    && loader.findLibrary("purl_nym_native") != null;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static boolean arm64Release(boolean is64Bit, String[] orderedAbis, int appFlags) {
        return is64Bit && orderedAbis != null && orderedAbis.length > 0 && "arm64-v8a".equals(orderedAbis[0])
                && (appFlags & ApplicationInfo.FLAG_DEBUGGABLE) == 0;
    }

    static boolean matches(Set<Configuration> verified, Configuration observed) {
        return observed != null && verified.contains(observed);
    }
}
