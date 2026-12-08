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
import crypto.crab.app.purl.ui.web.TorBrowserContainment;
import dalvik.system.BaseDexClassLoader;

/** Runtime platform and WebView capability admission, separate from requester/resolver policy. */
final class NymReleaseAdmission {
    static final int MIN_ANDROID_API = 30; // Android 11 (Build.VERSION_CODES.R)
    static final long PAGE_SIZE_4K = 4096L;
    static final long PAGE_SIZE_16K = 16384L;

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
    record Observation(Provider provider, Result result) { }

    record ReleaseEvidence(Set<ProviderBuild> excludedProviders) {
        Result platformResult(Platform platform, int appFlags, boolean nativeWorkerPresent) {
            if ((appFlags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 || !supportsPlatform(platform)) {
                return Result.PLATFORM_UNQUALIFIED;
            }
            return nativeWorkerPresent ? Result.AVAILABLE : Result.WORKER_MISSING;
        }

        static boolean supportsPlatform(Platform platform) {
            if (platform == null || platform.androidApi() < MIN_ANDROID_API
                    || platform.architecture() == null || platform.architecture().isBlank()) {
                return false;
            }
            return platform.pageSize() == PAGE_SIZE_4K
                    || (platform.is64Bit() && platform.pageSize() == PAGE_SIZE_16K);
        }

        boolean excludes(Provider provider) {
            return excludedProviders.contains(buildOf(provider));
        }
    }

    // Optional denylist for known-broken WebView builds only; empty by default.
    // See docs/verification/P-063-nym-release-qualification.md for runtime scope and directly exercised cells.
    static final ReleaseEvidence BASIC_RELEASE = new ReleaseEvidence(Set.of());

    private static final ProxySupport WEBVIEW_PROXY = new ProxySupport(NymReleaseAdmission::observedProvider,
            BASIC_RELEASE::excludes, () -> WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE));
    private static final ProxySupport WEBVIEW_DOCUMENT_START = new ProxySupport(NymReleaseAdmission::observedProvider,
            BASIC_RELEASE::excludes, () -> WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT));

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

    /** Called after viewer startup. Admits consented scripts-off native forms under basic Nym admission. */
    static boolean permitsNativeForms(Context context) {
        return permits(context);
    }

    /** Called after viewer startup. Requires basic Nym admission plus document-start WebRTC removal. */
    static boolean permitsScriptNetwork(Context context) {
        if (TorBrowserContainment.isDocumentStartDisabledForTests()) return false;
        return platformResult(context) == Result.AVAILABLE
                && permitsScriptNetwork(WEBVIEW_PROXY, WEBVIEW_DOCUMENT_START);
    }

    static boolean permitsScriptNetwork(ProxySupport proxy, ProxySupport documentStart) {
        final var proxyCheck = proxy.probeObservation();
        if (proxyCheck.result() != Result.AVAILABLE || proxyCheck.provider() == null) return false;
        final var scriptCheck = documentStart.probeObservation();
        return scriptCheck.result() == Result.AVAILABLE
                && proxyCheck.provider().equals(scriptCheck.provider());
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

        Result probeResult() {
            return probeObservation().result();
        }

        synchronized Observation probeObservation() {
            final var current = observe.get();
            if (current != null && current.equals(checkedProvider)) return new Observation(current, checkedResult);
            checkedProvider = null;
            final var eligibility = providerResult(current);
            if (eligibility != Result.AVAILABLE) return new Observation(current, eligibility);
            try {
                final var result = check.getAsBoolean() ? Result.AVAILABLE : Result.PROXY_UNSUPPORTED;
                if (!current.equals(observe.get())) return new Observation(current, Result.PROBE_INCONCLUSIVE);
                checkedProvider = current;
                checkedResult = result;
                return new Observation(current, result);
            } catch (RuntimeException | LinkageError unavailable) {
                return new Observation(current, Result.PROBE_INCONCLUSIVE);
            }
        }

        private Result providerResult(Provider provider) {
            if (provider == null) return Result.PROVIDER_MISSING;
            return excludes.test(provider) ? Result.PROVIDER_EXCLUDED : Result.AVAILABLE;
        }
    }
}
