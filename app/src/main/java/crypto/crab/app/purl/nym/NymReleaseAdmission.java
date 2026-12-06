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
    record Platform(int androidApi, String architecture, boolean is64Bit, long pageSize) { }
    record Provider(String packageName, long version, long lastUpdateTime) { }
    record ProviderBuild(String packageName, long version) { }

    record ReleaseEvidence(Set<Platform> platforms, Set<ProviderBuild> excludedProviders) {
        boolean covers(Platform platform, int appFlags, boolean nativeWorkerPresent) {
            return (appFlags & ApplicationInfo.FLAG_DEBUGGABLE) == 0
                    && nativeWorkerPresent && platforms.contains(platform);
        }

        Provider eligibleProvider(Provider provider) {
            return provider != null && !excludedProviders.contains(buildOf(provider)) ? provider : null;
        }
    }

    // See docs/verification/P-063-nym-release-qualification.md for the evidence and its scope.
    static final ReleaseEvidence BASIC_RELEASE = new ReleaseEvidence(
            Set.of(new Platform(34, "aarch64", true, 4096L)), Set.of());

    private static final ProxySupport WEBVIEW_PROXY = new ProxySupport(NymReleaseAdmission::eligibleProvider,
            () -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));

    // Optional native paths require evidence beyond the provider's proxy API.
    private static final ProviderBuild VERIFIED_GOOGLE_WEBVIEW =
            new ProviderBuild("com.google.android.webview", 810305003L);
    private static final Set<ProviderBuild> VERIFIED_NATIVE_FORMS = Set.of(VERIFIED_GOOGLE_WEBVIEW);
    private static final Set<ProviderBuild> VERIFIED_SCRIPT_NETWORK = Set.of(VERIFIED_GOOGLE_WEBVIEW);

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

    private static boolean permitsCapability(Context context, Set<ProviderBuild> verified) {
        if (!qualifiedPlatform(context)) return false;
        final var provider = eligibleProvider();
        return provider != null && verified.contains(buildOf(provider));
    }

    private static boolean qualifiedPlatform(Context context) {
        try {
            final var platform = new Platform(Build.VERSION.SDK_INT, Os.uname().machine, Process.is64Bit(),
                    Os.sysconf(OsConstants._SC_PAGESIZE));
            final boolean nativeWorkerPresent = context.getClassLoader() instanceof BaseDexClassLoader loader
                    && loader.findLibrary("purl_nym_native") != null;
            return BASIC_RELEASE.covers(platform, context.getApplicationInfo().flags, nativeWorkerPresent);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static ProviderBuild buildOf(Provider provider) {
        return new ProviderBuild(provider.packageName(), provider.version());
    }

    private static Provider eligibleProvider() {
        return BASIC_RELEASE.eligibleProvider(observedProvider());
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
