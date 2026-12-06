package crypto.crab.app.purl.nym;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;

import androidx.webkit.WebViewFeature;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import dalvik.system.BaseDexClassLoader;

/** Release evidence is separate from the public requester and resolver qualification. */
final class NymReleaseAdmission {
    record Provider(String packageName, long version, long lastUpdateTime) { }
    private record VerifiedProvider(String packageName, long version) { }

    private static final ProxySupport WEBVIEW_PROXY = new ProxySupport(NymReleaseAdmission::observedProvider,
            () -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));

    // Optional native paths require evidence beyond the provider's proxy API.
    private static final VerifiedProvider VERIFIED_GOOGLE_WEBVIEW =
            new VerifiedProvider("com.google.android.webview", 810305003L);
    private static final Set<VerifiedProvider> VERIFIED_NATIVE_FORMS = Set.of(VERIFIED_GOOGLE_WEBVIEW);
    private static final Set<VerifiedProvider> VERIFIED_SCRIPT_NETWORK = Set.of(VERIFIED_GOOGLE_WEBVIEW);

    private NymReleaseAdmission() { }

    /** Inspect package metadata without initializing WebView in Home or Settings. */
    static boolean canOffer(Context context) {
        return qualifiedPlatform(context) && WEBVIEW_PROXY.canOffer();
    }

    /** Called after viewer startup. Proxy support grants no network or renderer lease. */
    static boolean permits(Context context) {
        return qualifiedPlatform(context) && WEBVIEW_PROXY.permits();
    }

    static boolean permitsNativeForms(Context context) {
        return permitsCapability(context, VERIFIED_NATIVE_FORMS);
    }

    static boolean permitsScriptNetwork(Context context) {
        return permitsCapability(context, VERIFIED_SCRIPT_NETWORK);
    }

    private static boolean permitsCapability(Context context, Set<VerifiedProvider> verified) {
        if (!qualifiedPlatform(context)) return false;
        final var provider = observedProvider();
        return provider != null && verified.contains(new VerifiedProvider(provider.packageName(), provider.version()));
    }

    private static boolean qualifiedPlatform(Context context) {
        if (Build.VERSION.SDK_INT != 34 || !arm64ReleaseWithNative(context)) return false;
        try {
            return Os.sysconf(OsConstants._SC_PAGESIZE) == 4096L;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static Provider observedProvider() {
        try {
            final var provider = WebView.getCurrentWebViewPackage();
            return provider == null ? null
                    : new Provider(provider.packageName, provider.getLongVersionCode(), provider.lastUpdateTime);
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

    /** Process-local observation. A missing or replaced provider cannot inherit the last result. */
    static final class ProxySupport {
        private final Supplier<Provider> observe;
        private final BooleanSupplier check;
        private Provider checkedProvider;
        private boolean supported;

        ProxySupport(Supplier<Provider> observe, BooleanSupplier check) {
            this.observe = observe;
            this.check = check;
        }

        synchronized boolean canOffer() {
            final var current = observe.get();
            if (current == null || !current.equals(checkedProvider)) checkedProvider = null;
            return current != null && (checkedProvider == null || supported);
        }

        synchronized boolean permits() {
            final var current = observe.get();
            if (current != null && current.equals(checkedProvider)) return supported;
            checkedProvider = null;
            if (current == null) return false;
            try {
                final boolean result = check.getAsBoolean();
                if (!current.equals(observe.get())) return false;
                supported = result;
                checkedProvider = current;
                return result;
            } catch (RuntimeException | LinkageError unavailable) {
                return false;
            }
        }
    }
}
