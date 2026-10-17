package crypto.crab.app.purl.ui.web;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.runner.Request;
import org.junit.runner.RunWith;
import org.junit.runners.Suite;
import org.junit.runners.model.InitializationError;

import java.util.Arrays;
import java.util.Collections;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

/** Instrumentation-only, explicitly opted-in nine-method preservation batch. */
@IsolatedTorProbe
@RunWith(P052PreservationSuite.ExactMethods.class)
public final class P052PreservationSuite {
    public static final class ExactMethods extends Suite {
        public ExactMethods(Class<?> klass) throws InitializationError {
            super(klass, "true".equals(InstrumentationRegistry.getArguments()
                    .getString("purlP052PreservationProbe")) ? Arrays.asList(
                    Request.method(crypto.crab.app.purl.ui.web.TorContainmentFallbackTest.class, "unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest").getRunner(),
                    Request.method(crypto.crab.app.purl.ui.web.TorContainmentFallbackTest.class, "missingDocumentStartScriptsKeepTorScriptsOffWithExplanation").getRunner(),
                    Request.method(crypto.crab.app.purl.tor.TorStartupTest.class, "retryAfterTimeoutRequiresSeparateLoadPageAction").getRunner(),
                    Request.method(crypto.crab.app.purl.ui.web.WebActivityJavaScriptTest.class, "javascriptOnExecutesScriptsAndPreservesPostBodyInspection").getRunner(),
                    Request.method(crypto.crab.app.purl.tor.TorJavaScriptChoiceTest.class, "reviewingChoiceReusesInspectorWithoutReloadOrDuplicatePost").getRunner(),
                    Request.method(crypto.crab.app.purl.utils.NativeFormForwardingTest.class, "defaultAndDeclinedConsentReturnBlockedResponseWithoutSendingPost").getRunner(),
                    Request.method(crypto.crab.app.purl.utils.NativeFormForwardingTest.class, "acceptedScriptsOffPostUsesVerifiedControllerSocksWithoutDirectConnections").getRunner(),
                    Request.method(crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest.class, "localRecreationWithTorUnavailableDoesNotWaitForOrBootstrapRecovery").getRunner(),
                    Request.method(crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest.class, "sameGenerationReplacedExactClientRefusesLateRendererCallbackWithoutSend").getRunner()
            ) : Collections.emptyList());
        }
    }
}
