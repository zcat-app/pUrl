package crypto.crab.app.purl.nym;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;

import androidx.annotation.StringRes;
import androidx.webkit.WebViewFeature;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import crypto.crab.app.purl.R;
import dalvik.system.BaseDexClassLoader;

/** Release evidence is separate from the public requester and resolver qualification. */
final class NymReleaseAdmission {
    enum Result {
        AVAILABLE(0),
        PLATFORM_UNQUALIFIED(R.string.nym_platform_unqualified),
        WORKER_MISSING(R.string.nym_worker_missing),
        PROVIDER_MISSING(R.string.nym_provider_missing),
        PROVIDER_EXCLUDED(R.string.nym_provider_excluded),
        PROXY_UNSUPPORTED(R.string.nym_provider_proxy_unsupported),
        PROBE_INCONCLUSIVE(R.string.nym_provider_probe_inconclusive);

        @StringRes final int message;

        Result(@StringRes int message) {
            this.message = message;
        }
    }

    record Platform(int androidApi, String architecture, boolean is64Bit, long pageSize) { }
    record Provider(String packageName, long version, long lastUpdateTime) { }
    record ProviderBuild(String packageName, long version) { }

    record ReleaseEvidence(Set<Platform> platforms, Set<ProviderBuild> excludedProviders) {
        Result platformResult(Platform platform, int appFlags, boolean nativeWorkerPresent) {
            if ((appFlags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 || !platforms.contains(platform)) {
                return Result.PLATFORM_UNQUALIFIED;
            }
            return nativeWorkerPresent ? Result.AVAILABLE : Result.WORKER_MISSING;
        }

        boolean excludes(Provider provider) {
            return excludedProviders.contains(buildOf(provider));
        }
    }

    // See docs/verification/P-063-nym-release-qualification.md for the evidence and its scope.
    static final ReleaseEvidence BASIC_RELEASE = new ReleaseEvidence(
            Set.of(new Platform(34, "aarch64", true, 4096L)), Set.of());

    private static final ProxySupport WEBVIEW_PROXY = new ProxySupport(NymReleaseAdmission::observedProvider,
            BASIC_RELEASE::excludes, () -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));

    // Optional native paths require evidence beyond the provider's proxy API.
    private static final ProviderBuild VERIFIED_GOOGLE_WEBVIEW =
            new ProviderBuild("com.google.android.webview", 810305003L);
    private static final Set<ProviderBuild> VERIFIED_NATIVE_FORMS = Set.of(VERIFIED_GOOGLE_WEBVIEW);
    private static final Set<ProviderBuild> VERIFIED_SCRIPT_NETWORK = Set.of(VERIFIED_GOOGLE_WEBVIEW);

    private NymReleaseAdmission() { }

    /** Inspect package metadata without initializing WebView in Home or Settings. */
    static boolean canOffer(Context context) {
        return offerResult(context) == Result.AVAILABLE;
    }

    static Result offerResult(Context context) {
        final var platform = platformResult(context);
        return platform == Result.AVAILABLE ? WEBVIEW_PROXY.offerResult() : platform;
    }

    /** Called after viewer startup. Proxy support grants no network or renderer lease. */
    static boolean permits(Context context) {
        return startResult(context) == Result.AVAILABLE;
    }

    static Result startResult(Context context) {
        final var platform = platformResult(context);
        return platform == Result.AVAILABLE ? WEBVIEW_PROXY.probeResult() : platform;
    }

    static boolean permitsNativeForms(Context context) {
        return permitsCapability(context, VERIFIED_NATIVE_FORMS);
    }

    static boolean permitsScriptNetwork(Context context) {
        return permitsCapability(context, VERIFIED_SCRIPT_NETWORK);
    }

    private static boolean permitsCapability(Context context, Set<ProviderBuild> verified) {
        if (platformResult(context) != Result.AVAILABLE) return false;
        final var provider = observedProvider();
        return provider != null && !BASIC_RELEASE.excludes(provider) && verified.contains(buildOf(provider));
    }

    private static Result platformResult(Context context) {
        try {
            final var platform = new Platform(Build.VERSION.SDK_INT, Os.uname().machine, Process.is64Bit(),
                    Os.sysconf(OsConstants._SC_PAGESIZE));
            final boolean nativeWorkerPresent = context.getClassLoader() instanceof BaseDexClassLoader loader
                    && loader.findLibrary("purl_nym_native") != null;
            return BASIC_RELEASE.platformResult(platform, context.getApplicationInfo().flags, nativeWorkerPresent);
        } catch (RuntimeException | LinkageError unavailable) {
            return Result.PLATFORM_UNQUALIFIED;
        }
    }

    private static ProviderBuild buildOf(Provider provider) {
        return new ProviderBuild(provider.packageName(), provider.version());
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
        private final Predicate<Provider> excludes;
        private final BooleanSupplier check;
        private Provider checkedProvider;
        private Result checkedResult;

        ProxySupport(Supplier<Provider> observe, Predicate<Provider> excludes, BooleanSupplier check) {
            this.observe = observe;
            this.excludes = excludes;
            this.check = check;
        }

        ProxySupport(Supplier<Provider> observe, BooleanSupplier check) {
            this(observe, provider -> false, check);
        }

        boolean canOffer() { return offerResult() == Result.AVAILABLE; }
        boolean permits() { return probeResult() == Result.AVAILABLE; }

        synchronized Result offerResult() {
            final var current = observe.get();
            if (current != null && current.equals(checkedProvider)) return checkedResult;
            checkedProvider = null;
            return providerResult(current);
        }

        synchronized Result probeResult() {
            final var current = observe.get();
            if (current != null && current.equals(checkedProvider)) return checkedResult;
            checkedProvider = null;
            final var eligibility = providerResult(current);
            if (eligibility != Result.AVAILABLE) return eligibility;
            try {
                final var result = check.getAsBoolean() ? Result.AVAILABLE : Result.PROXY_UNSUPPORTED;
                if (!current.equals(observe.get())) return Result.PROBE_INCONCLUSIVE;
                checkedProvider = current;
                checkedResult = result;
                return result;
            } catch (RuntimeException | LinkageError unavailable) {
                return Result.PROBE_INCONCLUSIVE;
            }
        }

        private Result providerResult(Provider provider) {
            if (provider == null) return Result.PROVIDER_MISSING;
            return excludes.test(provider) ? Result.PROVIDER_EXCLUDED : Result.AVAILABLE;
        }
    }
}
