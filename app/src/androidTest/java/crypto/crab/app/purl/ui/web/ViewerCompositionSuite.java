package crypto.crab.app.purl.ui.web;

import org.junit.runner.Description;
import org.junit.runner.RunWith;
import org.junit.runner.manipulation.Filter;
import org.junit.runner.manipulation.NoTestsRemainException;
import org.junit.runners.Suite;
import org.junit.runners.model.InitializationError;

import java.util.HashSet;
import java.util.Set;

import crypto.crab.app.purl.tor.IsolatedTorProbe;

/** One selector avoids AGP's lossy comma serialization; XML still verifies every real child result. */
@IsolatedTorProbe
@RunWith(ViewerCompositionSuite.FocusedRunner.class)
public final class ViewerCompositionSuite {
    private static final Set<String> METHODS = selectedMethods();
    private static Set<String> selectedMethods() {
        String sdk = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("purlExpectedSdk");
        if ("26".equals(sdk)) return Set.of(
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualProviderCapabilityControlsOnlineAdmission",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#scopedHttpRetainsOrdinaryPolicyAndSpecialEntriesNeverLaunchExternally",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#readyCandidateCancellationRetainsExactAAndItsIndexAcrossActualRecreation",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#recreationWhileReadyBCancelsBAndRetainsAWithoutProviderReplay",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#savedBundleWithoutRetainedReceiptRequiresImportAgainAndCannotAutoload",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#localRecreationWithTorUnavailableDoesNotWaitForOrBootstrapRecovery"
        );
        if ("36".equals(sdk)) return Set.of(
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualProviderCapabilityControlsOnlineAdmission",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualDirectCohortOwnsBothScriptlessRenderersAndRejectsTor",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualTorCohortUsesSameProxyAndRejectsDirectWithoutStealing",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#samePortNewGenerationRevokesOldLeaseAndRetryCannotReplay",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#sameGenerationReplacedExactClientRefusesLateRendererCallbackWithoutSend",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualDestroyCompletesBeforeNativeMemberReleaseAndProxyDrain",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#unsupportedFailedAndLateProxyCompletionNeverSendDirect",
                "crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#scopedHttpRetainsOrdinaryPolicyAndSpecialEntriesNeverLaunchExternally",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#readyCandidateCancellationRetainsExactAAndItsIndexAcrossActualRecreation",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#recreationWhileReadyBCancelsBAndRetainsAWithoutProviderReplay",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#savedBundleWithoutRetainedReceiptRequiresImportAgainAndCannotAutoload",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#localRecreationWithTorUnavailableDoesNotWaitForOrBootstrapRecovery",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#differentRouteSuspendsDestroyedParentThenCurrentChildUsesReceiptAndLocalRecovery",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#canceledPausedAndRecreatedPendingChildNeverLaunchesOrSendsLate",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#pendingChildCannotUseSamePortGenerationWithReplacedExactClient",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#actualArchiveOnlineRecreationKeepsFixedRouteAndOnlyExplicitReloadUsesFreshTransport",
                "crypto.crab.app.purl.ui.web.ViewerArchiveRetentionDeviceTest#actualParentSuspensionThenLaunchFailureKeepsLocalAAndNeverQueuesChild"
        );
        throw new IllegalArgumentException("Exact API26 or API36 profile required");
    }

    public static final class FocusedRunner extends Suite {
        public FocusedRunner(final Class<?> suiteClass) throws InitializationError {
            super(suiteClass, new Class<?>[]{ViewerRouteOwnershipDeviceTest.class, ViewerArchiveRetentionDeviceTest.class});
            final var available = new HashSet<String>();
            collectSelected(getDescription(), available, false);
            if (!available.equals(METHODS)) {
                throw new InitializationError("Viewer composition Suite is missing required method identities");
            }
            try {
                filter(new Filter() {
                    @Override public boolean shouldRun(final Description description) {
                        if (description.isTest()) return METHODS.contains(identity(description));
                        for (final var child : description.getChildren()) if (shouldRun(child)) return true;
                        return false;
                    }
                    @Override public String describe() { return "Exact P-049 exact viewer composition methods"; }
                });
            } catch (NoTestsRemainException missing) {
                throw new InitializationError(missing);
            }
            final var selected = new HashSet<String>();
            collectSelected(getDescription(), selected, true);
            if (!selected.equals(METHODS)) {
                throw new InitializationError("Viewer composition Suite filter lost required method identities");
            }
        }

        private static String identity(final Description description) {
            return description.getClassName() + "#" + description.getMethodName();
        }

        private static void collectSelected(final Description description, final Set<String> result,
                                            final boolean rejectUnselected)
                throws InitializationError {
            if (description.isTest()) {
                final var identity = identity(description);
                if (rejectUnselected && !METHODS.contains(identity)) {
                    throw new InitializationError("Viewer composition Suite filter retained an unselected method");
                }
                if (METHODS.contains(identity) && !result.add(identity)) {
                    throw new InitializationError("Viewer composition Suite has duplicate selected method identity");
                }
            } else {
                for (final var child : description.getChildren()) collectSelected(child, result, rejectUnselected);
            }
        }
    }
}
