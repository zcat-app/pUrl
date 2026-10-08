#!/usr/bin/env python3
"""Exact P-036 selections and XML receipts; no ADB or subprocess side effects."""
from collections import Counter
from pathlib import Path
import argparse
import xml.etree.ElementTree as ET

PREFIX = "crypto.crab.app.purl."
REGULAR = (
    "DeviceCompatibilityTest#environmentMatchesRequestedMatrixCell",
    "ui.CleaningActivityTest#clipboardAndOpenLinkRoutesAgreeWithEditorDefaults",
    "ui.CleaningActivityTest#flagsAndDuplicateSelectionsKeepTheirOriginalOrder",
    "ui.CleaningActivityTest#emptySelectionSurvivesRecreationAndResetRestoresDefaults",
    "ui.CleaningActivityTest#queryAndFragmentRowsAreIndependentlySelectable",
    "model.RealmUpgradeTest#legacyRecordsSurviveUpgradeAndReopen",
    "model.AddressBookPreservationTest#productionPolicyRetainsLegacyRecordsAndDetachedDaoWrites",
    "ui.web.WebActivityJavaScriptTest#javascriptOffBlocksScriptsOnInitialLoadReloadAndRecreation",
    "ui.web.ArchiveSnapshotDeviceTest#htmlBlocksMissingResourcesLocalFilesProvidersAndRefresh",
    "ui.web.ArchiveSnapshotDeviceTest#realSavedEmbeddedImageRendersWithGlobalScriptsOffWithoutRefetch",
    "ui.web.ArchiveSnapshotDeviceTest#touchCancelThenConfirmOpensExactUrlAndBackKeepsSnapshot",
    "ui.web.TorContainmentFallbackTest#unsupportedProxyOverrideBlocksTorViewerWithoutAnyRequest",
    "ui.web.TorContainmentFallbackTest#missingDocumentStartScriptsKeepTorScriptsOffWithExplanation",
)
NATIVE = ("tor.TorNativeCompatibilityTest#disabledNetworkExecutesNativeTorAndAnswersControl",)


def selectors(profile):
    return tuple(PREFIX + item for item in (REGULAR if profile == "regular" else NATIVE))


def validate(directory, profile, started_ns):
    reports = list(Path(directory).glob("TEST*.xml"))
    if not reports:
        raise ValueError("No connected-test XML result was produced")
    actual = []
    for report in reports:
        if report.stat().st_mtime_ns < started_ns:
            raise ValueError("Stale connected-test XML: " + report.name)
        root = ET.parse(report).getroot()
        cases = list(root.iter("testcase"))
        if int(root.get("tests", -1)) != len(cases):
            raise ValueError("XML declared count differs from actual testcases")
        if any(int(element.get(kind, 0)) for element in root.iter()
               for kind in ("failures", "errors", "skipped")):
            raise ValueError("Selected device checks did not all pass")
        for case in cases:
            if any(element.tag in ("failure", "error", "skipped") for element in case.iter()):
                raise ValueError("Selected device checks did not all pass")
            actual.append(case.get("classname", "") + "#" + case.get("name", ""))
    expected = selectors(profile)
    if Counter(actual) != Counter(expected):
        raise ValueError("Compatibility XML selection mismatch: expected exact "
                         + str(len(expected)) + " classname/method pairs; observed " + repr(actual))
    print(f"Compatibility results: exact {len(expected)} selected methods passed; no skips/errors/failures.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("profile", choices=("regular", "native"))
    parser.add_argument("--selectors", action="store_true")
    parser.add_argument("--instrumentation-class", action="store_true")
    parser.add_argument("--results")
    parser.add_argument("--started-ns", type=int)
    args = parser.parse_args()
    if args.instrumentation_class:
        print(PREFIX + "CompatibilitySuite" if args.profile == "regular" else selectors("native")[0])
    elif args.selectors:
        print(",".join(selectors(args.profile)))
    elif args.results and args.started_ns is not None:
        try:
            validate(args.results, args.profile, args.started_ns)
        except (ValueError, ET.ParseError, OSError) as error:
            parser.exit(1, "ERROR: " + str(error) + "\n")
    else:
        parser.error("require --instrumentation-class, --selectors or both --results and --started-ns")


if __name__ == "__main__":
    main()
