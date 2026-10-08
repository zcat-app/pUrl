package crypto.crab.app.purl;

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
@CompatibilityProbe
@IsolatedTorProbe
@RunWith(CompatibilitySuite.FocusedRunner.class)
public final class CompatibilitySuite {
    private static final Set<String> METHODS = Set.of(
            "crypto.crab.app.purl.DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell",
            "crypto.crab.app.purl.ui.CleaningActivityTest#clipboardAndOpenLinkRoutesAgreeWithEditorDefaults",
            "crypto.crab.app.purl.ui.CleaningActivityTest#flagsAndDuplicateSelectionsKeepTheirOriginalOrder",
            "crypto.crab.app.purl.ui.CleaningActivityTest#emptySelectionSurvivesRecreationAndResetRestoresDefaults",
            "crypto.crab.app.purl.ui.CleaningActivityTest#queryAndFragmentRowsAreIndependentlySelectable",
            "crypto.crab.app.purl.model.RealmUpgradeTest#legacyRecordsSurviveUpgradeAndReopen",
            "crypto.crab.app.purl.model.AddressBookPreservationTest#productionPolicyRetainsLegacyRecordsAndDetachedDaoWrites",
            "crypto.crab.app.purl.ui.web.WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation",
            "crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest#htmlBlocksMissingResourcesLocalFilesProvidersAndRefresh",
            "crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest#realSavedEmbeddedImageRendersWithGlobalScriptsOffWithoutRefetch",
            "crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest#touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot",
            "crypto.crab.app.purl.ui.web.TorContainmentFallbackTest#unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest",
            "crypto.crab.app.purl.ui.web.TorContainmentFallbackTest#missingDocumentStartScriptsKeepTorScriptsOffWithExplanation"
    );

    public static final class FocusedRunner extends Suite {
        public FocusedRunner(final Class<?> suiteClass) throws InitializationError {
            super(suiteClass, new Class<?>[]{
                    DeviceCompatibilityTest.class,
                    crypto.crab.app.purl.ui.CleaningActivityTest.class,
                    crypto.crab.app.purl.model.RealmUpgradeTest.class,
                    crypto.crab.app.purl.model.AddressBookPreservationTest.class,
                    crypto.crab.app.purl.ui.web.WebActivityJavaScriptTest.class,
                    crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest.class,
                    crypto.crab.app.purl.ui.web.TorContainmentFallbackTest.class
            });
            final var available = new HashSet<String>();
            collectSelected(getDescription(), available, false);
            if (!available.equals(METHODS)) {
                throw new InitializationError("Compatibility Suite is missing required method identities");
            }
            try {
                filter(new Filter() {
                    @Override public boolean shouldRun(final Description description) {
                        if (description.isTest()) return METHODS.contains(identity(description));
                        for (final var child : description.getChildren()) if (shouldRun(child)) return true;
                        return false;
                    }
                    @Override public String describe() { return "Exact P-036 compatibility methods"; }
                });
            } catch (NoTestsRemainException missing) {
                throw new InitializationError(missing);
            }
            final var selected = new HashSet<String>();
            collectSelected(getDescription(), selected, true);
            if (!selected.equals(METHODS)) {
                throw new InitializationError("Compatibility Suite filter lost required method identities");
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
                    throw new InitializationError("Compatibility Suite filter retained an unselected method");
                }
                if (METHODS.contains(identity) && !result.add(identity)) {
                    throw new InitializationError("Compatibility Suite has duplicate selected method identity");
                }
            } else {
                for (final var child : description.getChildren()) collectSelected(child, result, rejectUnselected);
            }
        }
    }
}
