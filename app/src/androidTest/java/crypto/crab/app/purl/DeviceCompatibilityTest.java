package crypto.crab.app.purl;

import static org.junit.Assert.*;

import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import android.webkit.WebView;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.webkit.WebViewFeature;

import org.junit.Test;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Explicit SDK/ABI/page-size receipt. No navigation or compatibility-assistance claim. */
@CompatibilityProbe
@IsolatedTorProbe
public class DeviceCompatibilityTest {
    private static final String TAG = "PurlCompatibility";

    @Test
    public void environmentMatchesRequestedMatrixCell() throws Exception {
        assertRequestedEnvironment();
    }

    /** Also used by the isolated native fixture so its result cannot fill a different cell. */
    public static void assertRequestedEnvironment() throws Exception {
        final var arguments = InstrumentationRegistry.getArguments();
        final int expectedSdk = Integer.parseInt(required(arguments, "purlExpectedSdk"));
        final String expectedAbi = required(arguments, "purlExpectedAbi");
        final long expectedPageSize = Long.parseLong(required(arguments, "purlExpectedPageSize"));
        assertTrue("Expected SDK must support the app", expectedSdk >= 26);
        assertTrue("Selected cells require a known 64-bit ABI",
                "x86_64".equals(expectedAbi) || "arm64-v8a".equals(expectedAbi));
        assertTrue("Expected page size must identify a supported matrix cell",
                expectedPageSize == 4096 || expectedPageSize == 16384);
        final String processArchitecture = System.getProperty("os.arch");
        final long processPageSize = Os.sysconf(OsConstants._SC_PAGESIZE);
        final boolean process64Bit = Process.is64Bit();
        Log.i(TAG, "sdk=" + Build.VERSION.SDK_INT + "; process64Bit=" + process64Bit
                + "; processArchitecture=" + processArchitecture + "; processPageSize=" + processPageSize
                + "; supportedAbis=" + Arrays.toString(Build.SUPPORTED_ABIS)
                + "; supported64BitAbis=" + Arrays.toString(Build.SUPPORTED_64_BIT_ABIS)
                + "; kernelArchitecture=" + Os.uname().machine + "; fingerprint=" + Build.FINGERPRINT);
        assertEquals("Wrong SDK for requested cell", expectedSdk, Build.VERSION.SDK_INT);
        assertTrue("Target process must actually be 64-bit", process64Bit);
        assertTrue("Requested ABI absent from 64-bit supported ABIs",
                Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains(expectedAbi));
        assertEquals("Target process architecture does not match requested ABI", expectedAbi,
                canonicalAbi(processArchitecture));
        assertEquals("Wrong target-process page size", expectedPageSize, processPageSize);
        assertNotNull("Build fingerprint unavailable", Build.FINGERPRINT);
        assertFalse("Build fingerprint empty", Build.FINGERPRINT.trim().isEmpty());
        final var ownedUi=arguments.getString("purlOwnedUiBoundary");
        assertTrue("purlOwnedUiBoundary must be true or false",ownedUi==null || "true".equals(ownedUi) || "false".equals(ownedUi));
        if("true".equals(ownedUi)){
            crypto.crab.app.purl.model.OwnedUiBoundary.initialize(InstrumentationRegistry.getInstrumentation().getTargetContext());
            Log.i(TAG,"Owned main UI boundary admitted before compatibility behavior checks");
        }
        inspectWebViewOnMain(arguments);
    }

    private static String canonicalAbi(final String architecture) {
        if ("x86_64".equals(architecture) || "amd64".equals(architecture)) return "x86_64";
        if ("aarch64".equals(architecture) || "arm64".equals(architecture)) return "arm64-v8a";
        return architecture;
    }

    private static void inspectWebViewOnMain(final Bundle arguments) throws Exception {
        final var handler = new Handler(Looper.getMainLooper());
        final var task = new FutureTask<Void>(() -> {
            // Force real provider initialization before querying its identity/features.
            final var webView = new WebView(InstrumentationRegistry.getInstrumentation().getTargetContext());
            try {
                final var provider = WebView.getCurrentWebViewPackage(); // API 26
                assertNotNull("WebView provider unavailable", provider);
                assertNotNull("WebView package unavailable", provider.packageName);
                assertFalse("WebView package empty", provider.packageName.trim().isEmpty());
                assertNotNull("WebView version unavailable", provider.versionName);
                assertFalse("WebView version empty", provider.versionName.trim().isEmpty());
                Log.i(TAG, "webViewPackage=" + provider.packageName + "; webViewVersion="
                        + provider.versionName + "; webViewVersionCode=" + provider.versionCode);
                optionalEquals(arguments, "purlExpectedWebViewPackage", provider.packageName);
                optionalEquals(arguments, "purlExpectedWebViewVersion", provider.versionName);
                inspectFeature(arguments, "purlExpectedProxyOverride", WebViewFeature.PROXY_OVERRIDE);
                inspectFeature(arguments, "purlExpectedDocumentStartScript", WebViewFeature.DOCUMENT_START_SCRIPT);
                inspectFeature(arguments, "purlExpectedSafeBrowsing", WebViewFeature.START_SAFE_BROWSING);
                inspectFeature(arguments, "purlExpectedServiceWorker", WebViewFeature.SERVICE_WORKER_BASIC_USAGE);
            } finally {
                webView.destroy();
            }
            return null;
        });
        assertTrue("Main thread rejected provider receipt", handler.post(task));
        try {
            task.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException failure) {
            final var cause = failure.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof Exception) throw (Exception) cause;
            throw new AssertionError("Provider receipt failed", cause);
        } finally {
            task.cancel(false);
            handler.removeCallbacks(task);
        }
    }

    private static void inspectFeature(final Bundle arguments, final String argument, final String feature) {
        final boolean supported = WebViewFeature.isFeatureSupported(feature);
        Log.i(TAG, "webViewFeature=" + feature + "; supported=" + supported);
        if (arguments.containsKey(argument)) {
            final String expected = required(arguments, argument);
            assertTrue(argument + " must be true or false", "true".equals(expected) || "false".equals(expected));
            assertEquals("Requested provider feature differs: " + feature,
                    Boolean.parseBoolean(expected), supported);
        }
    }

    private static void optionalEquals(final Bundle arguments, final String argument, final String actual) {
        if (arguments.containsKey(argument)) assertEquals(argument, required(arguments, argument), actual);
    }

    private static String required(final Bundle arguments, final String name) {
        final String value = arguments.getString(name);
        assertNotNull("Required compatibility argument absent: " + name, value);
        assertFalse("Required compatibility argument empty: " + name, value.trim().isEmpty());
        return value;
    }
}
