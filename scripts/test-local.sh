#!/usr/bin/env bash
# Linux/systemd runner for a resource-limited local Android test session.
set -euo pipefail

repo_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
cd "$repo_dir"
mode=${1:---full}
case "$mode" in
    --sharing-servers|--screen-capture) ;;
    --check|--live-delivery|--smoke|--i2p-browsing|--i2p-archive|--i2p-owned-tls|--i2p-lifetime|--i2p-adverse|--i2p-dns|--dns-vpn|--dns-vpn-i2p-admission|--dns-vpn-i2p-bootstrap|--dns-vpn-i2p-seed|--archive-capture|--i2p-first-use|--i2p-shared-owners|--i2p-write-fault|--i2p-parent-loss|--i2p-byte-fence|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--i2p-feasibility|--i2p-local-startup|--i2p-process-stop|--onion-classifier|--scanner-isolation|--owned-storage) ;;
    *) echo "Usage: $0 [--check|--live-delivery|--smoke|--i2p-browsing|--i2p-archive|--i2p-owned-tls|--i2p-lifetime|--i2p-adverse|--i2p-dns|--dns-vpn|--dns-vpn-i2p-admission|--dns-vpn-i2p-bootstrap|--dns-vpn-i2p-seed|--archive-capture|--i2p-first-use|--i2p-shared-owners|--i2p-write-fault|--i2p-parent-loss|--i2p-byte-fence|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--i2p-feasibility|--i2p-local-startup|--i2p-process-stop|--onion-classifier|--scanner-isolation|--owned-storage|--sharing-servers|--screen-capture]" >&2; exit 2 ;;
esac
[[ $# -le 1 ]] || { echo "Only one mode is supported." >&2; exit 2; }
seed_observation=false
case "${PURL_DNS_SEED_OBSERVATION:-}" in
    "") ;;
    1) [[ "$mode" == --dns-vpn-i2p-seed ]] || { echo 'PURL_DNS_SEED_OBSERVATION=1 requires --dns-vpn-i2p-seed.' >&2; exit 2; }; seed_observation=true ;;
    *) echo 'PURL_DNS_SEED_OBSERVATION must be unset or 1.' >&2; exit 2 ;;
esac
focused_class=${PURL_TEST_CLASS:-}
if [[ -n "$focused_class" ]]; then
    [[ "$mode" == --full || "$mode" == --release ]] || { echo 'PURL_TEST_CLASS requires --full or --release.' >&2; exit 2; }
    [[ "$focused_class" =~ ^[a-zA-Z_][a-zA-Z0-9_]*(\.[a-zA-Z_][a-zA-Z0-9_]*)+(#[a-zA-Z_][a-zA-Z0-9_]*)?$ ]] || { echo 'Invalid PURL_TEST_CLASS.' >&2; exit 2; }
fi


fail() { echo "ERROR: $*" >&2; exit 1; }
queue_sdk=${PURL_QUEUE_SDK:-}
if [[ -n "$queue_sdk" ]]; then
    [[ "$mode" == --full && "$focused_class" == *#* && "${PURL_TEST_READ_ONLY:-}" == 1 &&
        ( "$queue_sdk" == 30 || "$queue_sdk" == 36 ) &&
        "${PURL_TEST_AVD:-}" == "Purl_P053_API${queue_sdk}_ReadOnly" ]] ||
        fail 'Queue requires an exact method on its read-only API 30 or 36 guest.'
fi
live_recovery_sdk=
case "$focused_class" in
    crypto.crab.app.purl.model.OwnedLiveRecoveryDeviceTest\#exactOverLimitRefusalLeavesOriginalClientReadyForNewReservation|\
    crypto.crab.app.purl.model.OwnedLiveRecoveryDeviceTest\#registeredWorkerExitAllowsFreshClientAfterOriginalRetirement)
        [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail 'Library transfer recovery requires an exact --full read-only check.'
        case "${PURL_TEST_AVD:-}" in
            Purl_P053_API30_ReadOnly) live_recovery_sdk=30 ;;
            Purl_P053_API36_ReadOnly) live_recovery_sdk=36 ;;
            *) fail 'Library transfer recovery requires an owned API 30 or 36 read-only AVD.' ;;
        esac
        for key in class annotation notAnnotation purlLiveRecoveryProbe purlLiveRecoveryExpectedSdk; do
            [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Library transfer recovery owns $key."
        done ;;
    crypto.crab.app.purl.model.OwnedLiveRecoveryDeviceTest|crypto.crab.app.purl.model.OwnedLiveRecoveryDeviceTest\#*)
        fail 'Select an exact Library transfer recovery method.' ;;
esac
p065_suffix=
if [[ "$mode" == --sharing-servers || "$mode" == --screen-capture ]]; then
    p065_case=${PURL_P065_CASE:-}
    p065_sdk=${PURL_P065_SDK:-}
    p065_suffix=$(python3 scripts/p065-device.py select "${mode#--}" "$p065_case" "$p065_sdk") || fail 'P-065 selection refused.'
    case "$p065_sdk:${PURL_TEST_AVD:-}" in
        30:Purl_P064_Tor_API30|36:Purl_P064_Tor_API36|30:Purl_Ux_API30|36:Purl_P066_Offline_API36) ;;
        *) fail 'P-065 requires an existing owned AVD for the selected SDK.' ;;
    esac
    for key in class annotation notAnnotation package size purlSharingSdk purlSharingProfile purlCaptureSdk purlCaptureProfile purlCapturePrevious; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "P-065 owns $key."
    done
fi
i2p_names=false
i2p_names_sdk=
case "$focused_class" in
    crypto.crab.app.purl.i2p.I2pNamesDeviceTest|crypto.crab.app.purl.i2p.I2pNamesDeviceTest\#*|\
    crypto.crab.app.purl.i2p.I2pPresentationDeviceTest|crypto.crab.app.purl.i2p.I2pPresentationDeviceTest\#*)
        [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] ||
            fail "I2P address presentation tests require an explicit --full read-only emulator run."
        i2p_names_sdk=$(printenv PURL_I2P_NAMES_EXPECTED_SDK || true)
        [[ "$i2p_names_sdk" == 30 || "$i2p_names_sdk" == 36 ]] ||
            fail "I2P address tests require PURL_I2P_NAMES_EXPECTED_SDK=30 or 36."
        for key in class annotation notAnnotation purlNamingSdk purlNamingProfile purlPresentationProbe purlExpectedSdk; do
            [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] ||
                fail "I2P address tests own $key."
        done
        i2p_names=true ;;
esac
provider_admission=false
provider_sdk=
if [[ "$focused_class" == crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualProviderCapabilityControlsOnlineAdmission ]]; then
    [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "Provider admission requires its exact --full read-only method."
    provider_sdk=$(printenv ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk) || fail "Provider admission requires explicit purlExpectedSdk."
    [[ ( "$provider_sdk" == 30 && "${PURL_TEST_AVD:-}" == Purl_P053_API30_ReadOnly )
        || ( "$provider_sdk" == 36 && "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ) ]] || fail "Provider admission requires matching explicit SDK30/36 and owned AVD."
    provider_admission=true
fi
privacy_notice_check=false
privacy_notice_sdk=
if [[ "$focused_class" == crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#torPrivacyNoticeIsReachableWithScriptsOffAndChoicePendingAndHiddenInDirect ]]; then
    [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "Privacy notice check requires its exact --full read-only method."
    privacy_notice_sdk=$(printenv ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk) || fail "Privacy notice check requires explicit purlExpectedSdk."
    [[ "$privacy_notice_sdk" == 36 && "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] || fail "Privacy notice check requires explicit SDK36 and its owned AVD for the positive script-choice path."
    privacy_notice_check=true
fi
network_layout_check=false
network_layout_sdk=
if [[ "$focused_class" == crypto.crab.app.purl.ui.web.ViewerNetworkDisplayDeviceTest#largeTextLandscapeKeepsLocalizedStatusAndControlsReachable ]]; then
    [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "Network layout check requires its exact --full read-only method."
    network_layout_sdk=$(printenv ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlExpectedSdk) || fail "Network layout check requires explicit purlExpectedSdk."
    [[ "$network_layout_sdk" == 36 && "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] || fail "Network layout check requires explicit SDK36 and its owned AVD."
    [[ -z $(printenv ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlNetworkLayoutProbe || true) ]] || fail "Network layout check owns purlNetworkLayoutProbe."
    network_layout_check=true
fi
prefetch_trial=false
case "${PURL_DNS_PREFETCH_TRIAL:-}" in
    "") ;;
    1)
        [[ "$mode" == --full && "$focused_class" == crypto.crab.app.purl.ui.web.DnsPrefetchDeviceTest#staticFilteringAndDynamicHoldoutsHavePositiveDnsAndCompatibilityControls
            && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "DNS-prefetch trial requires its exact --full read-only method."
        case "${PURL_TEST_AVD:-}" in
            Purl_P053_API30_ReadOnly) prefetch_sdk=30 ;;
            Purl_P053_API36_ReadOnly) prefetch_sdk=36 ;;
            *) fail "DNS-prefetch trial requires an owned API30/36 read-only guest." ;;
        esac
        for key in class annotation notAnnotation purlDnsPrefetch purlDnsPrefetchNonce purlDnsPrefetchExpectedSdk; do
            [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "DNS-prefetch trial owns $key."
        done
        prefetch_trial=true ;;
    *) fail "PURL_DNS_PREFETCH_TRIAL must be unset or 1." ;;
esac
dns_vpn_case=${PURL_DNS_VPN_CASE-component}
case "$dns_vpn_case" in
    component|guard-loss) ;;
    *) fail "PURL_DNS_VPN_CASE must be component or guard-loss." ;;
esac
if [[ ${PURL_DNS_VPN_CASE+x} && "$mode" != --dns-vpn ]]; then
    fail "PURL_DNS_VPN_CASE requires --dns-vpn."
fi
if [[ "$dns_vpn_case" == guard-loss && "${PURL_DNS_VPN_EXPECTED_SDK:-}" != 36 ]]; then
    fail "The guard-loss discriminator requires its positive-hint SDK36 cell."
fi
case "${PURL_TEST_READ_ONLY:-}" in
    "") ;;
    1)
        if [[ "$mode" == --live-delivery ]]; then
            [[ "${PURL_TEST_AVD:-}" == Purl_P053_API30_ReadOnly || "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] \
                || fail "Read-only live delivery requires an owned P053 API30/36 guest."
        else
            [[ -n "$focused_class" ]] || fail "PURL_TEST_READ_ONLY=1 requires an ordinary focused method/class."
        fi ;;
    *) fail "PURL_TEST_READ_ONLY must be unset or 1." ;;
esac
i2p_debugger=false
if [[ "$focused_class" == crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest* ]]; then
    [[ "$mode" == --full && "$focused_class" == crypto.crab.app.purl.i2p.I2pDebuggerDeviceTest#actualWorkerTimesDriveVisibleControlsWithoutAutomaticSendAndStopRetires
        && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "I2P debugger composition requires its exact --full read-only method."
    case "${PURL_TEST_AVD:-}" in
        Purl_P053_API30_ReadOnly) i2p_debugger_sdk=30 ;;
        Purl_P053_API36_ReadOnly) i2p_debugger_sdk=36 ;;
        *) fail "I2P debugger composition requires an owned API30/36 read-only guest." ;;
    esac
    for key in class annotation notAnnotation purlI2pDebugger purlI2pDebuggerExpectedSdk; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "I2P debugger composition owns $key."
    done
    i2p_debugger=true
fi
owned_debugger=false
if [[ "$focused_class" == crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest* ]]; then
    [[ "$mode" == --full && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "Owned I2P debugger requires its exact --full read-only method."
    case "$focused_class" in
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsBodyAndExplicitStopUseOriginalWorkerAndDebugger|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestNetworkLossRetiresWithoutReplay|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsPausedRequestScreenOffRetiresWithoutReplay|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsExpiryWarnsAndStepRefusesWithoutReplay|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsSubresourcesKeepEpochsAcrossDropAndOffOnWithoutReplay|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsNativeFormConsentDropAndStepsForwardOnlyOriginalPost|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedLogicalCapacityRefusesSeventeenthAndStopDisposesOriginalCallbacks|\
        crypto.crab.app.purl.i2p.I2pOwnedDebuggerDeviceTest#ownedTlsWithoutDebuggerUsesOriginalTransportAndRetires) ;;
        *) fail "Owned I2P debugger requires one exact owned method." ;;
    esac
    case "${PURL_TEST_AVD:-}" in
        Purl_P053_API30_ReadOnly) i2p_debugger_sdk=30 ;;
        Purl_P053_API36_ReadOnly) i2p_debugger_sdk=36 ;;
        *) fail "Owned I2P debugger requires an owned API30/36 guest." ;;
    esac
    for key in class annotation notAnnotation purlI2pDebugger purlI2pDebuggerExpectedSdk purlI2pOwnedDebuggerNonce; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Owned I2P debugger owns $key."
    done
    [[ -f scripts/test-i2p-owned-debugger.init.gradle && -f scripts/probes/p053-owned-debugger-verify.py ]] || fail "Owned I2P debugger hooks unavailable."
    [[ -f "${PURL_I2P_DEBUGGER_PROFILE:-}/manifest.json" ]] || fail "Owned I2P debugger requires its fresh profile."
    python3 scripts/probes/p053-owned-debugger-verify.py profile "$PURL_I2P_DEBUGGER_PROFILE" > /dev/null
    owned_debugger=true; i2p_debugger=true
elif [[ -n ${PURL_I2P_DEBUGGER_PROFILE:-} ]]; then
    fail "Owned I2P debugger profile requires its exact selection."
fi
terminal_proxy=false
if [[ "$focused_class" == crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest* ]]; then
    [[ "$mode" == --full && "$focused_class" == crypto.crab.app.purl.ui.web.ArchiveQuarantinedChildDeviceTest#failedProxyClearRefusesI2pChildAndLateCallbackCannotReplay
        && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "Terminal proxy refusal requires its exact --full read-only focused method."
    [[ "${PURL_TEST_AVD:-}" == Purl_P053_API30_ReadOnly || "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] || fail "Terminal proxy refusal requires an owned API30/36 read-only guest."
    for key in class annotation notAnnotation purlTerminalProxyTrial; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Terminal proxy refusal owns $key."
    done
    terminal_proxy=true
fi
live_direct=false
case "${PURL_LIVE_DIRECT_ONLY:-}" in
    "") ;;
    1) [[ "$mode" == --live-delivery ]] || fail "PURL_LIVE_DIRECT_ONLY=1 requires --live-delivery."; live_direct=true ;;
    *) fail "PURL_LIVE_DIRECT_ONLY must be unset or 1." ;;
esac
live_general=false
case "${PURL_LIVE_GENERAL_ONLY:-}" in
    "") ;;
    1) [[ "$mode" == --live-delivery && "$live_direct" == true ]] || fail 'General-only requires the exact live Direct profile.'; live_general=true ;;
    *) fail 'PURL_LIVE_GENERAL_ONLY must be unset or 1.' ;;
esac
if [[ -n "${PURL_LIVE_PYTHON_CLIENT:-}" ]]; then
    [[ "$live_general" == true && -x "$PURL_LIVE_PYTHON_CLIENT" ]] || fail 'Independent Python peer requires exact general-only Direct selection and an executable client.'
    [[ $("$PURL_LIVE_PYTHON_CLIENT" --version) == 'magic-wormhole 0.24.0' ]] || fail 'Independent Python peer requires recorded version0.24.0.'
fi
live_tor=false
live_tor_sdk=
case "${PURL_LIVE_TOR_ONLY:-}" in
    "") ;;
    1)
        [[ "$mode" == --live-delivery && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "PURL_LIVE_TOR_ONLY=1 requires --live-delivery and read-only mode."
        case "${PURL_TEST_AVD:-}" in
            Purl_P053_API30_ReadOnly) live_tor_sdk=30 ;;
            Purl_P053_API36_ReadOnly) live_tor_sdk=36 ;;
            *) fail "Tor-only live delivery requires an owned API30/36 AVD." ;;
        esac
        [[ "$live_direct" == false ]] || fail "Live Direct-only and Tor-only selections are mutually exclusive."
        [[ -z $(printenv ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.purlNativeTorLiveExpectedSdk || true) ]] || fail "Tor-only live delivery owns purlNativeTorLiveExpectedSdk."
        live_tor=true ;;
    *) fail "PURL_LIVE_TOR_ONLY must be unset or 1." ;;
esac
live_tor_lifecycle=false
case "${PURL_LIVE_TOR_LIFECYCLE_ONLY:-}" in
    "") ;;
    1) [[ "$live_tor" == true ]] || fail 'Tor lifecycle-only requires the owned read-only Tor-only profile.'; live_tor_lifecycle=true ;;
    *) fail 'PURL_LIVE_TOR_LIFECYCLE_ONLY must be unset or 1.' ;;
esac
live_s5_case=${PURL_LIVE_S5_CASE:-}
if [[ -n "$live_s5_case" ]]; then
    [[ "$mode" == --live-delivery ]] || fail 'PURL_LIVE_S5_CASE requires --live-delivery.'
    [[ "$live_general" == false && -z "${PURL_LIVE_PYTHON_CLIENT:-}" && "$live_tor_lifecycle" == false ]] \
        || fail 'PURL_LIVE_S5_CASE cannot combine with general-only, Python peer, or Tor lifecycle-only.'
    case "$live_s5_case" in
        direct16DormantReceiveReviewKeepAndBoundaries|\
        direct16DormantColdReopenAndResend|\
        direct64ReceiveReviewKeepAndBoundaries|\
        direct64ColdReopenLowerLimitAndResend|\
        direct64SlowProgressBeyondFiveMinutesSucceeds|\
        direct128ReceiveReviewKeepAndBoundaries|\
        direct128ColdReopenAndResend|\
        oldU1ReceiverOverLimitFormatAndValidMhtDirect|\
        oldU1ColdReopenAndSenderDirect)
            [[ "$live_tor" == false ]] || fail 'Direct S5 live case cannot combine with PURL_LIVE_TOR_ONLY=1.' ;;
        tor64ReceiveReviewKeepAndSeed|\
        tor64ColdReopenAndResend|\
        tor128ReceiveReviewKeepAndSeed|\
        tor128ColdReopenAndResend|\
        oldU1TorOverLimitAndValidMht)
            [[ "$live_tor" == true ]] || fail 'Tor S5 live case requires PURL_LIVE_TOR_ONLY=1 and an owned API30/36 read-only AVD.' ;;
        *)
            fail "Unknown PURL_LIVE_S5_CASE: $live_s5_case" ;;
    esac
    for key in class annotation notAnnotation purlS5Live purlLiveNonce; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] \
            || fail "S5 live selection owns $key."
    done
fi
memory_receipt=false
case "${PURL_LIBRARY_MEMORY_RECEIPT:-}" in
    "") ;;
    1)
        [[ "$mode" == --full && "$focused_class" == crypto.crab.app.purl.model.OwnedLibraryMemoryDeviceTest#cancellationAfterOriginalReservationPreservesItsExactRetirementReceipt
            && "${PURL_TEST_READ_ONLY:-}" == 1 ]] || fail "PURL_LIBRARY_MEMORY_RECEIPT=1 requires its exact --full read-only focused method."
        [[ "${PURL_TEST_AVD:-}" == Purl_P053_API30_ReadOnly || "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] || fail "Memory receipt probe requires an owned API30/36 read-only guest."
        for key in class annotation notAnnotation purlLibraryMemoryReceipt purlLibraryMemoryNonce; do
            [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Memory receipt probe owns $key; remove conflicting instrumentation filter."
        done
        memory_receipt=true ;;
    *) fail "PURL_LIBRARY_MEMORY_RECEIPT must be unset or 1." ;;
esac
http_bounds=false
http_i2p=false
case "${PURL_HTTP_BOUNDS_TRIAL:-}" in
    "") ;;
    1|i2p)
        http_class=crypto.crab.app.purl.httpbounds.HttpBoundsDeviceTest
        if [[ "$PURL_HTTP_BOUNDS_TRIAL" == i2p ]]; then
            http_class=crypto.crab.app.purl.i2p.I2pHttpBoundsDeviceTest#selectedPrivateCallsUseOriginalI2pRouteAndRetire
            [[ -f "${PURL_HTTP_I2P_PROFILE:-}/manifest.json" ]] || fail "Owned I2P TLS profile required."
            http_i2p=true
        else
            [[ -z ${PURL_HTTP_I2P_PROFILE:-} ]] || fail "I2P fixture profile requires its exact composition selection."
        fi
        [[ "$mode" == --full && "$focused_class" == "$http_class"
            && "${PURL_TEST_READ_ONLY:-}" == 1 && "$memory_receipt" == false ]] || fail "HTTP bounds trial requires its exact --full read-only class."
        [[ "${PURL_TEST_AVD:-}" == Purl_P053_API30_ReadOnly || "${PURL_TEST_AVD:-}" == Purl_P053_API36_ReadOnly ]] || fail "HTTP bounds trial requires an owned API30/36 read-only guest."
        for key in class annotation notAnnotation purlHttpBoundsTrial purlHttpI2pTrial purlHttpI2pExpectedSdk purlHttpI2pNonce; do
            [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "HTTP bounds trial owns $key."
        done
        http_bounds=true ;;
    *) fail "PURL_HTTP_BOUNDS_TRIAL must be unset,1 or i2p." ;;
esac
if [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
    i2p_expected_sdk=${PURL_I2P_EXPECTED_SDK:-}
    [[ "$i2p_expected_sdk" =~ ^[1-9][0-9]*$ && "$i2p_expected_sdk" -ge 30 ]] || fail "PURL_I2P_EXPECTED_SDK must identify the I2P cell SDK >=30."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "I2P selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --onion-classifier ]]; then
    onion_expected_sdk=${PURL_ONION_EXPECTED_SDK:-}
    [[ "$onion_expected_sdk" == 30 || "$onion_expected_sdk" == 36 ]] || fail "PURL_ONION_EXPECTED_SDK must identify the onion classifier cell (30 or 36)."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Onion classifier selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --scanner-isolation ]]; then
    scanner_expected_sdk=${PURL_SCANNER_EXPECTED_SDK:-}
    [[ "$scanner_expected_sdk" == 30 || "$scanner_expected_sdk" == 36 ]] || fail "PURL_SCANNER_EXPECTED_SDK must identify the scanner isolation cell (30 or 36)."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Scanner isolation selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --live-delivery ]]; then
    [[ -n ${ORG_GRADLE_PROJECT_purlGoPath:-} && -x "$ORG_GRADLE_PROJECT_purlGoPath/bin/go" ]] || fail "Live peer requires ORG_GRADLE_PROJECT_purlGoPath set to the same pinned Go SDK root used by the native build."
fi
if [[ "$mode" == --owned-storage ]]; then
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Owned storage selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed ]]; then
    [[ "${PURL_DNS_VPN_EXPECTED_SDK:-}" == 30 || "${PURL_DNS_VPN_EXPECTED_SDK:-}" == 36 ]] || fail "PURL_DNS_VPN_EXPECTED_SDK must identify the disposable SDK30 or36 cell."
fi
if [[ "$mode" == --archive-capture ]]; then
    [[ "${PURL_CAPTURE_EXPECTED_SDK:-}" == 30 || "${PURL_CAPTURE_EXPECTED_SDK:-}" == 36 ]] || fail "PURL_CAPTURE_EXPECTED_SDK must identify the native capture SDK30 or36 cell."
fi
if [[ "$mode" == --i2p-archive ]]; then
    [[ "${PURL_I2P_ARCHIVE_EXPECTED_SDK:-}" == 30 || "${PURL_I2P_ARCHIVE_EXPECTED_SDK:-}" == 36 ]] || fail "PURL_I2P_ARCHIVE_EXPECTED_SDK must identify the actual I2P archive SDK30 or36 cell."
fi
compatibility=false
compatibility_profile=regular
compatibility_args=()
compatibility_strict=false
if [[ "$mode" == --compatibility || "$mode" == --tor-compatibility ]]; then
    compatibility=true
    [[ "$mode" != --tor-compatibility ]] || compatibility_profile=native
    argument_prefix=ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.
    for key in purlExpectedSdk purlExpectedAbi purlExpectedPageSize; do
        value=$(printenv "$argument_prefix$key") || fail "Required compatibility argument absent: $key"
        [[ -n "$value" ]] || fail "Required compatibility argument empty: $key"
        compatibility_args+=("-Pandroid.testInstrumentationRunnerArguments.$key=$value")
        case "$key" in
            purlExpectedSdk) expected_sdk=$value ;;
            purlExpectedAbi) expected_abi=$value ;;
            purlExpectedPageSize) expected_page_size=$value ;;
        esac
    done
    [[ "$expected_sdk" =~ ^[1-9][0-9]*$ && "$expected_sdk" -ge 30 ]] || fail "Expected compatibility SDK must be >=30."
    [[ "$expected_abi" == x86_64 ]] || fail "Owned compatibility emulator requires expected ABI x86_64. Physical ARM uses a separate procedure."
    [[ "$expected_page_size" == 4096 || "$expected_page_size" == 16384 ]] || fail "Expected compatibility page size must be 4096 or 16384."
    compatibility_strict=$(printenv "${argument_prefix}purlRequireStrictPageMode" || true)
    compatibility_strict=${compatibility_strict:-false}
    [[ "$compatibility_strict" == true || "$compatibility_strict" == false ]] || fail "purlRequireStrictPageMode must be true or false."
    [[ "$compatibility_strict" == false ]] || fail "Strict page mode unavailable: AGP owns installation; this runner cannot establish assistance off through instrumentation."
    [[ -z "${PURL_COMPATIBILITY_PRETEST:-}" ]] || fail "Compatibility observer hooks unavailable: AGP owns installation; pre/post hooks cannot establish assistance-off continuity."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "$argument_prefix$key" || true) ]] || fail "Compatibility selection owns $key; remove conflicting instrumentation filter."
    done
    for key in purlExpectedWebViewPackage purlExpectedWebViewVersion purlExpectedProxyOverride purlExpectedDocumentStartScript purlExpectedSafeBrowsing purlExpectedServiceWorker purlOwnedUiBoundary; do
        if value=$(printenv "$argument_prefix$key"); then
            [[ -n "$value" ]] || fail "Optional compatibility expectation empty: $key"
            [[ "$value" != *,* ]] || fail "Compatibility expectation cannot contain an instrumentation delimiter: $key"
            case "$key" in
                purlExpectedProxyOverride|purlExpectedDocumentStartScript|purlExpectedSafeBrowsing|purlExpectedServiceWorker|purlOwnedUiBoundary)
                    [[ "$value" == true || "$value" == false ]] || fail "$key must be true or false." ;;
            esac
            compatibility_args+=("-Pandroid.testInstrumentationRunnerArguments.$key=$value")
        fi
    done
fi
# The only optional guest profile is the previously authorized API36 usability cell.
# Host caps and the memory/device admission floor stay unchanged.
case "${PURL_TEST_GUEST_PROFILE:-}" in
    ""|3072x4) ;;
    *) fail "PURL_TEST_GUEST_PROFILE must be unset or 3072x4." ;;
esac
guest_cores=2
guest_memory_mib=2048
# API30's ordinary2GiB/two-vCPU cell already passed the archive lifecycle suite.
# Keep the larger established API36/native and DNS/I2P profiles explicit.
if [[ "$mode" == --dns-vpn-i2p-admission
        || ( "$mode" == --archive-capture && "${PURL_CAPTURE_EXPECTED_SDK:-}" == 36 )
        || "${PURL_TEST_GUEST_PROFILE:-}" == 3072x4 ]]; then
    guest_cores=4
    guest_memory_mib=3072
fi
gpu=${PURL_TEST_GPU-auto}
case "$gpu" in
    auto|host) ;;
    *) fail "PURL_TEST_GPU must be auto or host." ;;
esac
sdk_dir=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Android/Sdk"}}
export ANDROID_HOME="$sdk_dir"
export JAVA_HOME=${PURL_TEST_JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}
emulator="$sdk_dir/emulator/emulator"
adb="$sdk_dir/platform-tools/adb"
avd=${PURL_TEST_AVD:-Medium_Phone_API_36.0}
serial="emulator-5556"
min_available_mib=${PURL_MIN_AVAILABLE_MIB:-6144}
[[ "$min_available_mib" =~ ^[0-9]+$ && "$min_available_mib" -ge 6144 ]] || fail "Memory threshold must be at least 6144 MiB."
[[ "$memory_receipt" != true || "$min_available_mib" -ge 8192 ]] || fail "Memory receipt probe requires the unchanged 8192 MiB launch admission floor."
[[ "$http_bounds" != true || "$min_available_mib" -ge 8192 ]] || fail "HTTP bounds trial requires its8192 MiB launch admission floor."
[[ "$prefetch_trial" != true || "$min_available_mib" -ge 8192 ]] || fail "DNS-prefetch observation retains the8192 MiB DNS-trial admission floor."

available_mib() { awk '/^MemAvailable:/ {print int($2 / 1024)}' /proc/meminfo; }
check_memory() {
    local available
    available=$(available_mib)
    [[ "$available" -ge "$min_available_mib" ]] || fail "Only ${available} MiB available; need ${min_available_mib} MiB. Wait for memory to become available."
    echo "Available memory: ${available} MiB (minimum ${min_available_mib})."
}
check_devices() {
    [[ -z "$("$adb" devices | awk 'NR > 1 && NF {print $1}')" ]] || fail "An ADB device is already attached. Stop/disconnect it first; this runner owns only its test emulator."
}

for command in systemd-run flock timeout python3; do command -v "$command" >/dev/null || fail "Missing $command."; done
if [[ "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$seed_observation" == true || "$prefetch_trial" == true ]]; then
    command -v strace >/dev/null || fail "I2P DNS observation requires strace."
fi
[[ -x "$emulator" && -x "$adb" && -x "$JAVA_HOME/bin/java" ]] || fail "Configure ANDROID_HOME and PURL_TEST_JAVA_HOME (JDK 25)."
java_version=$("$JAVA_HOME/bin/java" -XshowSettings:properties -version 2>&1 | awk '$1 == "java.specification.version" {print $3}')
[[ "$java_version" == 25 ]] || fail "JDK 25 is required; PURL_TEST_JAVA_HOME resolves to Java $java_version."
"$emulator" -list-avds | grep -Fxq "$avd" || fail "AVD not found: $avd"
check_memory
check_devices
"$emulator" -accel-check
echo "Requested emulator GPU mode: $gpu (inspect emulator.log for the actual renderer)."
if [[ "$mode" == --check ]]; then
    echo "Preflight passed. No build or emulator was started."
    echo "Run limits: 5 GiB RAM high watermark / 6 GiB RAM hard limit / 512 MiB swap / 300% CPU; Gradle 1 worker, build heap 1536 MiB / device heap 512 MiB; emulator $guest_cores cores / requested $guest_memory_mib MiB / GPU $gpu (guest may enforce a higher floor)."
    exit 0
fi

# Scope descendants include the single-use Gradle daemon, test JVMs, and emulator.
# No reuse of an unbounded Gradle daemon from an earlier session.
live_run_seconds=7200
live_device_seconds=5400
run_limit=25min
# Measured API30 component runs exceed 45 minutes when combined: the Direct
# matrix plus its corrected picker path and native-Tor maximum receive/resend.
# A repeated Tor receive reached only45MiB in10 minutes while still progressing.
# Keep finite90-minute instrumentation/120-minute scope and peer headroom;
# large Tor fixture waits are35 minutes, with40-minute counterparts.
[[ "$mode" != --live-delivery ]] || run_limit="${live_run_seconds}s"
[[ -z "$p065_suffix" ]] || run_limit=45min
if [[ -z ${PURL_TEST_SCOPE:-} ]]; then
    scope="purl-test-$(date +%s)-$$"
    exec systemd-run --user --scope --quiet --unit="$scope" \
        -p MemoryHigh=5G -p MemoryMax=6G -p MemorySwapMax=512M \
        -p OOMPolicy=kill -p "RuntimeMaxSec=$run_limit" -p CPUQuota=300% -p CPUWeight=50 -p IOWeight=50 \
        env PURL_TEST_SCOPE="$scope" nice -n 10 "$0" "$mode"
fi
cgroup_path=$(awk -F: '$1 == "0" {print $3}' /proc/self/cgroup)
cgroup_dir="/sys/fs/cgroup$cgroup_path"
[[ "$cgroup_path" == *"/$PURL_TEST_SCOPE.scope" ]] || fail "Not running in the expected systemd scope."
[[ $(cat "$cgroup_dir/memory.max") == 6442450944 ]] || fail "Memory cap was not applied."

mkdir -p .scratch
exec 9>.scratch/local-test.lock
flock -n 9 || fail "Another local test run holds the repository lock."
run_dir=$(mktemp -d "$repo_dir/.scratch/local-test-XXXXXXXX")
echo "Logs: $run_dir"
if [[ "$prefetch_trial" == true ]]; then
    prefetch_nonce=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
    printf '%s\n' "$prefetch_nonce" > "$run_dir/dns-prefetch-nonce.txt"
    python3 scripts/dns-prefetch-results.py prepare "$run_dir"
fi
if [[ "$mode" == --dns-vpn ]]; then printf '%s\n' "$dns_vpn_case" > "$run_dir/dns-vpn-case.txt"; fi
for setting in memory.high memory.max memory.swap.max memory.oom.group cpu.max; do
    echo "$setting=$(cat "$cgroup_dir/$setting")"
done > "$run_dir/limits.txt"
lab_output="/data/local/tmp/purl-viewer-lab-${run_dir##*/}"
emulator_pid=
original_font_scale=
font_scale_owned=false
monitor_pid=
dns_tracer_pid=
dns_observer_pid=
fault_observer_pid=
live_peer_pid=
live_nonce=
fault_nonce=
dns_peer_pid=
dns_peer_nonce=
if [[ "$mode" == --i2p-write-fault || "$mode" == --i2p-byte-fence || "$memory_receipt" == true ]]; then
    fault_nonce=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
fi
capture_ui_diagnostics() {
    # Preserve failure evidence before the owned guest is stopped. Each call is bounded.
    timeout 3 "$adb" -s "$serial" shell dumpsys activity lastanr > "$run_dir/final-lastanr.txt" 2>&1 || true
    timeout 3 "$adb" -s "$serial" shell dumpsys input > "$run_dir/final-input.txt" 2>&1 || true
    timeout 3 "$adb" -s "$serial" shell dumpsys window windows > "$run_dir/final-windows.txt" 2>&1 || true
    timeout 5 "$adb" -s "$serial" logcat -d -b all -v threadtime \
        -s ActivityManager:I InputDispatcher:I am_anr:I > "$run_dir/final-system-log.txt" 2>&1 || true
    timeout 5 "$adb" -s "$serial" exec-out screencap -p > "$run_dir/final-screen.png" 2> "$run_dir/final-screen-error.txt" || true
}
restore_font_scale() {
    [[ -n "$emulator_pid" ]] && kill -0 "$emulator_pid" 2>/dev/null || return 1
    local restore_result=0 observed
    if [[ "$original_font_scale" == null ]]; then
        timeout 5 "$adb" -s "$serial" shell settings delete system font_scale || restore_result=1
    else
        timeout 5 "$adb" -s "$serial" shell settings put system font_scale "$original_font_scale" || restore_result=1
    fi
    observed=$(timeout 5 "$adb" -s "$serial" shell settings get system font_scale | tr -d '\r') || return 1
    printf '%s\n' "$observed" > "$run_dir/font-restored.txt"
    [[ "$observed" == "$original_font_scale" ]] || restore_result=1
    return "$restore_result"
}
cleanup() {
    local result=$?
    trap - EXIT INT TERM
    if [[ -n "$live_peer_pid" ]]; then
        kill -TERM "$live_peer_pid" 2>/dev/null || true
        wait "$live_peer_pid" 2>/dev/null || true
    fi
    if [[ -n "$dns_peer_pid" ]]; then
        kill -TERM "$dns_peer_pid" 2>/dev/null || true
        wait "$dns_peer_pid" 2>/dev/null || result=1
    fi
    if [[ -n "$fault_observer_pid" ]]; then
        kill -TERM "$fault_observer_pid" 2>/dev/null || true
        wait "$fault_observer_pid" 2>/dev/null || true
    fi
    if [[ "$font_scale_owned" == true ]]; then
        if restore_font_scale > "$run_dir/font-restoration.log" 2>&1; then
            echo PASS > "$run_dir/font-restoration-status.txt"
        else
            echo FAIL > "$run_dir/font-restoration-status.txt"
            result=1
        fi
    fi
    if [[ -n "$emulator_pid" ]] && kill -0 "$emulator_pid" 2>/dev/null; then
        if [[ "$result" -ne 0 ]]; then capture_ui_diagnostics; fi
        if [[ "$mode" == --tor-readiness || "$mode" == --tor-coverage ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlNativeReady:I PurlCoverage:I AndroidRuntime:E > "$run_dir/probe-logcat.txt" 2>&1 || true
        fi
        if [[ "$mode" == --hidden-routes ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlHidden045:I AndroidRuntime:E > "$run_dir/hidden-route-logcat.txt" 2>&1 || true
        fi
        if [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlI2pProbe:I AndroidRuntime:E > "$run_dir/i2p-feasibility-logcat.txt" 2>&1 || true
        fi
        if [[ "$mode" == --scanner-isolation ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlScannerIsolation:I AndroidRuntime:E > "$run_dir/scanner-isolation-logcat.txt" 2>&1 || true
        fi
        if [[ "$mode" == --owned-storage ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlOwnedStorage:I AndroidRuntime:E > "$run_dir/owned-storage-logcat.txt" 2>&1 || true
        fi
        if [[ "$compatibility" == true ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlCompatibility:I AndroidRuntime:E > "$run_dir/compatibility-logcat.txt" 2>&1 || true
        fi
        if [[ "$mode" == --viewer-lab ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s P018ViewerLab:I P019CdpGates:I P020GeckoGates:I P021PurlFit:I AndroidRuntime:E > "$run_dir/viewer-lab-logcat.txt" 2>&1 || true
            timeout 10 "$adb" -s "$serial" pull "$lab_output" \
                "$run_dir/viewer-lab-files" > "$run_dir/viewer-lab-pull.txt" 2>&1 || true
            timeout 5 "$adb" -s "$serial" shell rm -rf "$lab_output" >/dev/null 2>&1 || true
        fi
        if [[ "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v raw -s PurlDnsVpn053:I > "$run_dir/dns-vpn-events.log" 2>&1 || result=1
            timeout 5 "$adb" -s "$serial" shell dumpsys connectivity > "$run_dir/dns-vpn-network-after.txt" 2>&1 || result=1
        fi
        if [[ "$mode" == --i2p-archive ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v raw -s PurlI2pArchive053:I > "$run_dir/i2p-archive-events.log" 2>&1 || result=1
        fi
        if [[ "$prefetch_trial" == true ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v raw -s PurlDnsPrefetch053:I > "$run_dir/dns-prefetch-events.log" 2>&1 || result=1
        fi
        if [[ "$mode" == --archive-capture ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v raw -s PurlCapture053:I > "$run_dir/archive-capture-events.log" 2>&1 || result=1
        fi
        timeout 5 "$adb" -s "$serial" emu kill >/dev/null 2>&1 || true
        for ((i=0; i<10; i++)); do
            kill -0 "$emulator_pid" 2>/dev/null || break
            sleep 1
        done
        if kill -0 "$emulator_pid" 2>/dev/null; then
            kill "$emulator_pid" 2>/dev/null || true
            sleep 1
            kill -KILL "$emulator_pid" 2>/dev/null || true
        fi
        wait "$emulator_pid" 2>/dev/null || true
    fi
    if [[ ( -n "$p065_suffix" || -n "$queue_sdk" ) && -n "$emulator_pid" ]]; then
        # ADB can list its old transport briefly after the owned emulator exits.
        # Wait for removal before another matrix cell runs the normal device guard.
        p065_transport_gone=false
        for ((i=0; i<20; i++)); do
            if devices=$(timeout 3 "$adb" devices) && ! awk -v serial="$serial" '$1==serial {found=1} END {exit !found}' <<< "$devices"; then
                p065_transport_gone=true
                break
            fi
            sleep 1
        done
        printf 'owned_transport_retired=%s\n' "$p065_transport_gone" > "$run_dir/p065-adb-retirement.txt"
        [[ "$p065_transport_gone" == true ]] || result=1
    fi
    if [[ -n "$dns_tracer_pid" ]]; then
        # The tracer owns only this run's emulator descendants. kill-on-exit
        # retires any remaining owned Netsim child, never another emulator.
        kill -TERM "$dns_tracer_pid" 2>/dev/null || true
        for ((i=0; i<30; i++)); do
            kill -0 "$dns_tracer_pid" 2>/dev/null || break
            sleep 0.1
        done
        kill -KILL "$dns_tracer_pid" 2>/dev/null || true
        wait "$dns_tracer_pid" 2>/dev/null || true
        for ((i=0; i<30; i++)); do
            kill -0 "$dns_observer_pid" 2>/dev/null || break
            sleep 0.1
        done
        if kill -0 "$dns_observer_pid" 2>/dev/null; then
            kill -TERM "$dns_observer_pid" 2>/dev/null || true
            result=1
        fi
        wait "$dns_observer_pid" 2>/dev/null || result=1
    fi
    if [[ "$mode" == --dns-vpn && -f "$run_dir/dns-vpn-events.log" ]]; then
        dns_analyzer=scripts/dns-vpn-results.py
        [[ "$dns_vpn_case" != guard-loss ]] || dns_analyzer=scripts/dns-vpn-loss-results.py
        python3 "$dns_analyzer" "$run_dir" > "$run_dir/dns-vpn-analysis.log" 2>&1 || result=1
    fi
    if [[ "$seed_observation" == true && -f "$run_dir/dns-vpn-events.log" ]]; then
        python3 scripts/dns-seed-results.py "$run_dir" > "$run_dir/dns-seed-analysis.log" 2>&1 || result=1
    fi
    if [[ "$prefetch_trial" == true && -f "$run_dir/dns-prefetch-events.log" ]]; then
        python3 scripts/dns-prefetch-results.py analyze "$run_dir" > "$run_dir/dns-prefetch-analysis.log" 2>&1 || result=1
    fi
    if [[ -n "$monitor_pid" ]]; then
        kill "$monitor_pid" 2>/dev/null || true
        wait "$monitor_pid" 2>/dev/null || true
    fi
    if [[ -n "$p065_suffix" ]]; then
        # A monitor child can briefly retain its inherited descriptor after cleanup.
        flock -u 9 || result=1
    fi
    if [[ -n "$queue_sdk" ]]; then
        # A successful adb query and a reaped guest are required even after a failed test.
        if [[ -n "$emulator_pid" && "$p065_transport_gone" == true ]] && ! kill -0 "$emulator_pid" 2>/dev/null &&
            remaining=$(timeout 5 "$adb" devices) && [[ "$remaining" == "List of devices attached" ]]; then
            flock -u 9 && touch "$run_dir/queue-cleanup.ok" || result=1
        else
            echo "Queue cleanup unconfirmed." >&2
            result=1
        fi
    fi
    {
        echo "exit_code=$result"
        echo "gpu_mode_requested=$gpu"
        echo "cgroup_memory_peak_bytes=$(cat "$cgroup_dir/memory.peak")"
        echo "memory_events:"
        cat "$cgroup_dir/memory.events"
        awk -F, 'NR>1 {if (!n++ || $2<min) min=$2; if ($5>rss) rss=$5} END {print "min_available_mib=" min; print "emulator_peak_rss_kib=" rss+0}' "$run_dir/resources.csv"
    } | tee "$run_dir/summary.txt"
    echo "Test emulator stopped. Result: $result. Logs: $run_dir"
    exit "$result"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

printf 'timestamp,available_mib,cgroup_memory_bytes,cgroup_swap_bytes,emulator_rss_kib\n' > "$run_dir/resources.csv"
(
    while true; do
        rss=0
        if [[ -f "$run_dir/emulator.pid" ]]; then
            pid=$(cat "$run_dir/emulator.pid")
            rss=$(awk '/^VmRSS:/ {print $2}' "/proc/$pid/status" 2>/dev/null) || rss=0
        fi
        printf '%s,%s,%s,%s,%s\n' "$(date +%s)" "$(available_mib)" \
            "$(cat "$cgroup_dir/memory.current")" "$(cat "$cgroup_dir/memory.swap.current")" "${rss:-0}"
        sleep 1
    done
) >> "$run_dir/resources.csv" &
monitor_pid=$!

gradle=(./gradlew "-Dorg.gradle.java.home=$JAVA_HOME" --no-daemon --max-workers=1 --no-parallel -Dorg.gradle.priority=low)
unit_test_args=()
if [[ "$i2p_names" == true ]]; then
    gradle+=(--init-script scripts/test-i2p-names.init.gradle -PpurlI2pNamesTest=true)
fi
if [[ "$prefetch_trial" == true ]]; then
    gradle+=(--init-script scripts/test-dns-prefetch.init.gradle)
    unit_test_args+=(--tests crypto.crab.app.purl.dnsprefetch.StaticDnsPrefetchTrialTest)
fi
if [[ "$http_bounds" == true ]]; then
    gradle+=(--init-script scripts/test-http-bounds.init.gradle -PpurlHttpBoundsTrial=true)
    if [[ "$http_i2p" == true ]]; then gradle+=(--init-script scripts/test-http-bounds-i2p.init.gradle); fi
fi
if [[ "$mode" == --archive-capture ]]; then
    gradle+=(--init-script scripts/test-archive-capture.init.gradle)
    unit_test_args+=(--tests crypto.crab.app.purl.ui.web.ArchiveDocumentTest)
fi
if [[ "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed ]]; then
    if [[ "$mode" == --dns-vpn-i2p-seed ]]; then
        gradle+=(--init-script scripts/test-dns-seed.init.gradle)
    else
        gradle+=(--init-script scripts/test-dns-vpn.init.gradle)
    fi
    unit_test_args+=(--tests crypto.crab.app.purl.dnsvpn.DnsRefusalPacketTest)
fi
if [[ "$owned_debugger" == true ]]; then
    gradle+=(--init-script scripts/test-i2p-owned-debugger.init.gradle -PpurlI2pOwnedDebugger=true)
fi
if [[ "$mode" == --i2p-owned-tls ]]; then
    [[ -n ${PURL_I2P_TLS_PROFILE:-} && -f "$PURL_I2P_TLS_PROFILE" ]] || fail "Explicit generated owned TLS profile required."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Owned TLS selection owns $key."
    done
    gradle+=(--init-script "$PURL_I2P_TLS_PROFILE")
    unit_test_args+=(--tests crypto.crab.app.purl.i2p.I2pReseedBootstrapTest)
fi
if [[ "$mode" == --live-delivery || "$mode" == --i2p-archive || "$mode" == --i2p-lifetime || "$mode" == --i2p-adverse || "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed || "$mode" == --archive-capture || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Focused selection owns $key."
    done
fi
if [[ "$mode" == --hidden-routes ]]; then
    [[ -f scripts/test-hidden-routes.init.gradle ]] || fail "Hidden-route source-set init script unavailable."
    gradle+=(--init-script scripts/test-hidden-routes.init.gradle)
    unit_test_args+=(--tests crypto.crab.app.purl.hiddenroutes.HiddenRouteBrokerTest)
fi
if [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
    [[ -f scripts/test-i2p-feasibility.init.gradle ]] || fail "I2P source-set init script unavailable."
    gradle+=(--init-script scripts/test-i2p-feasibility.init.gradle -PpurlI2pFeasibility=true)
fi
if [[ "$mode" == --scanner-isolation ]]; then
    [[ -f scripts/test-scanner-isolation.init.gradle ]] || fail "Scanner isolation source-set init script unavailable."
    gradle+=(--init-script scripts/test-scanner-isolation.init.gradle -PpurlScannerIsolation=true)
fi
if [[ "$mode" == --owned-storage ]]; then
    [[ -f scripts/test-owned-storage.init.gradle ]] || fail "Owned storage test source-set init script unavailable."
    gradle+=(--init-script scripts/test-owned-storage.init.gradle)
    unit_test_args+=(--tests crypto.crab.app.purl.model.OwnedContentLedgerTest)
fi
if [[ "$compatibility" == true ]]; then
    [[ -f scripts/test-compatibility.init.gradle ]] || fail "Compatibility source-set init script unavailable."
    gradle+=(--init-script scripts/test-compatibility.init.gradle)
fi
# The build runs alone; the connected invocation shares RAM with the emulator.
# JVM flags are runner-local, leaving ordinary developer builds unchanged.
build_jvmargs='-Xmx1536m -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8'
device_jvmargs='-Xmx512m -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8'
variant=Debug
module=app
extra_build=()
if [[ "$mode" == --release ]]; then
    variant=Release
    gradle+=(--init-script scripts/test-release.init.gradle)
fi
if [[ "$mode" == --viewer-lab ]]; then
    module=viewerLab
    variant=Release
    gradle+=(-PpurlViewerLab=true)
    extra_build+=(:viewerLab:assembleDebug)
fi
printf 'expanded_seed_observation=%s\n' "$seed_observation" > "$run_dir/dns-seed-observation-mode.txt"
if [[ -n "$queue_sdk" ]]; then
    [[ "$prefetch_trial" == false && "$http_bounds" == false && "$owned_debugger" == false &&
        "$i2p_names" == false ]] || fail 'Use the dedicated runner for diagnostic source sets.'
    echo 'Phase 1: focused queue APK assembly only. JVM and lint evidence must be recorded separately.'
    gradle+=(--offline)
elif [[ -n "$p065_suffix" ]]; then
    echo 'Phase 1: build disposable Debug APKs and verify a clean ordinary APK; emulator is off.'
else
    echo "Phase 1: build ($variant), JVM tests, and lint; emulator is off."
fi
overlay_clean=()
if [[ "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed || "$mode" == --archive-capture ]]; then
    # Source-overlay transitions can otherwise retain stale diagnostic DEX.
    overlay_clean+=(":$module:clean")
fi
if [[ "$prefetch_trial" == true ]]; then overlay_clean+=(":$module:clean"); fi
lint_task=":$module:lint"
if [[ "$mode" == --i2p-owned-tls ]]; then lint_task=":$module:lintDebug"; fi
if [[ "$http_bounds" == true ]]; then
    # A source-set/dependency transition requires clean. An unchanged admitted
    # diagnostic artifact already has this exact profile and needs no transition.
    # Gradle still performs all normal input checks; post-build admission repeats.
    if ! python3 scripts/probes/p053-http-android-verify.py artifacts "$run_dir/http-bounds-existing" > "$run_dir/http-bounds-existing.log" 2>&1; then
        overlay_clean+=(":$module:clean")
    fi
    lint_task=":$module:lintDebug"
fi
if [[ "$owned_debugger" == true ]]; then
    if ! python3 scripts/probes/p053-owned-debugger-verify.py artifacts "$run_dir/owned-debugger-existing" > "$run_dir/owned-debugger-existing.log" 2>&1; then
        overlay_clean+=(":$module:clean")
    fi
    lint_task=":$module:lintDebug"
fi
if [[ -n "$queue_sdk" ]]; then
    timeout --kill-after=15s 10m "${gradle[@]}" "-Dorg.gradle.jvmargs=$build_jvmargs" \
        :app:assembleDebug :app:assembleDebugAndroidTest > "$run_dir/build.log" 2>&1
    sha256sum app/build/outputs/apk/{debug/app-debug,androidTest/debug/app-debug-androidTest}.apk > "$run_dir/queue-apks.sha256"
elif [[ -n "$p065_suffix" ]]; then
    p065_property=purlScreenCapture
    [[ "$mode" != --sharing-servers ]] || p065_property=purlSharingServers
    p065_gradle=("${gradle[@]}" --offline "-Dorg.gradle.jvmargs=$build_jvmargs")
    timeout --kill-after=15s 12m "${p065_gradle[@]}" --init-script "scripts/test-${mode#--}.init.gradle" "-P$p065_property=true" \
        :app:assembleDebug :app:assembleDebugAndroidTest > "$run_dir/build.log" 2>&1
    cp app/build/outputs/apk/debug/app-debug.apk "$run_dir/app.apk"
    cp app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk "$run_dir/test.apk"
    timeout --kill-after=15s 12m "${p065_gradle[@]}" :app:clean :app:assembleDebug > "$run_dir/ordinary-build.log" 2>&1
    aapt=$(find "$sdk_dir/build-tools" -mindepth 2 -maxdepth 2 -name aapt -type f | sort -V | tail -1)
    [[ -x "$aapt" ]] || fail 'P-065 Android build-tools aapt unavailable.'
    python3 scripts/p065-device.py artifacts "$aapt" "$run_dir" "$p065_suffix" app/build/outputs/apk/debug/app-debug.apk
else
    timeout --kill-after=15s 10m "${gradle[@]}" "-Dorg.gradle.jvmargs=$build_jvmargs" "${overlay_clean[@]}" ":$module:assemble$variant" ":$module:assemble${variant}AndroidTest" "${extra_build[@]}" \
        ":$module:test${variant}UnitTest" "${unit_test_args[@]}" "$lint_task" > "$run_dir/build.log" 2>&1
fi
if [[ "$http_bounds" == true ]]; then
    python3 scripts/probes/p053-http-android-verify.py artifacts "$run_dir/http-bounds" > "$run_dir/http-bounds-artifacts.log" 2>&1
fi
if [[ "$owned_debugger" == true ]]; then
    python3 scripts/probes/p053-owned-debugger-verify.py artifacts "$run_dir/owned-debugger" > "$run_dir/owned-debugger-artifacts.log" 2>&1
fi
if [[ "$prefetch_trial" == true ]]; then python3 scripts/dns-prefetch-results.py artifacts "$run_dir"; fi
if [[ "$mode" == --live-delivery ]]; then
    [[ -n ${ORG_GRADLE_PROJECT_purlGoPath:-} ]] || fail 'Select the existing Go SDK with ORG_GRADLE_PROJECT_purlGoPath.'
    (cd liveDeliveryNative/src/main/go && GOTOOLCHAIN=local GOMAXPROCS=2 GOPROXY=off GOSUMDB=off GOENV=off GOOS=linux GOARCH=amd64 CGO_ENABLED=0 \
        "${ORG_GRADLE_PROJECT_purlGoPath}/bin/go" build -mod=vendor -p=1 -o "$run_dir/live-peer" "$repo_dir/app/src/androidTest/peer/main.go") > "$run_dir/live-peer-build.log" 2>&1
fi
check_memory
check_devices
# Refuse occupied ports before starting a process owned by this run.
python3 - <<'PY'
import socket
sockets = []
for port in (5556, 5557):
    sock = socket.socket()
    # Closed emulator connections may remain in TIME_WAIT; only a live binding
    # should prevent the next run from using these ports.
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(('127.0.0.1', port))
    sockets.append(sock)
PY

echo "Phase 2: start the emulator and wait for boot."
# Emulator 37.2+ supports automatic renderer selection with -no-window.
disposable_args=()
[[ "${PURL_TEST_READ_ONLY:-}" != 1 ]] || disposable_args+=(-read-only)
[[ -z "$p065_suffix" ]] || disposable_args+=(-read-only)
if [[ "$mode" == --i2p-archive || "$mode" == --i2p-adverse || "$mode" == --i2p-owned-tls || "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed || "$mode" == --archive-capture || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then
    disposable_args+=(-read-only -tcpdump "$run_dir/i2p-ethernet.pcap")
fi
printf 'requested_cores=%s\nrequested_memory_mib=%s\n' "$guest_cores" "$guest_memory_mib" > "$run_dir/guest-request.txt"
printf 'explicit_read_only=%s\n' "${PURL_TEST_READ_ONLY:-0}" >> "$run_dir/guest-request.txt"
emulator_command=("$emulator" "${disposable_args[@]}" -avd "$avd" -port 5556 -cores "$guest_cores" -memory "$guest_memory_mib"
    -gpu "$gpu" -no-window -no-audio -no-snapshot -camera-back none -camera-front none)
if [[ "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$seed_observation" == true || "$prefetch_trial" == true ]]; then
    mkdir -m 700 "$run_dir/android-tmp"
    mkfifo -m 600 "$run_dir/dns-send.pipe"
    dns_identity_args=()
    if [[ "$mode" == --dns-vpn || "$seed_observation" == true || "$prefetch_trial" == true ]]; then
        dns_identity_args+=("$run_dir/dns-send-identities.jsonl")
    fi
    [[ "$seed_observation" != true ]] || dns_identity_args+=(--pinned-i2p-seed)
    python3 scripts/i2p-dns-send-observer.py "$run_dir/dns-sends.jsonl" "${dns_identity_args[@]}" \
        < "$run_dir/dns-send.pipe" > "$run_dir/dns-observer.log" 2>&1 &
    dns_observer_pid=$!
    dns_syscalls=sendto
    [[ "$seed_observation" != true ]] || dns_syscalls=sendto,sendmsg
    ANDROID_TMP="$run_dir/android-tmp" strace --seccomp-bpf -f -I 1 --kill-on-exit -ttt -s 192 -xx \
        -e "trace=$dns_syscalls" -o "$run_dir/dns-send.pipe" \
        "${emulator_command[@]}" > "$run_dir/emulator.log" 2>&1 &
    dns_tracer_pid=$!
    # Keep existing resource accounting and cleanup tied to the real emulator,
    # rather than mistaking its tracing parent for the emulator process.
    for ((i=0; i<30; i++)); do
        children=$(cat "/proc/$dns_tracer_pid/task/$dns_tracer_pid/children" 2>/dev/null || true)
        if [[ "$children" =~ ^([0-9]+)[[:space:]]*$ ]]; then
            emulator_pid=${BASH_REMATCH[1]}
            break
        fi
        kill -0 "$dns_tracer_pid" 2>/dev/null || fail "DNS tracer exited before emulator ownership."
        sleep 0.1
    done
    [[ -n "$emulator_pid" ]] || fail "Cannot establish traced emulator ownership."
else
    "${emulator_command[@]}" > "$run_dir/emulator.log" 2>&1 &
    emulator_pid=$!
fi
echo "$emulator_pid" > "$run_dir/emulator.pid"
booted=false
for ((i=0; i<120; i++)); do
    kill -0 "$emulator_pid" 2>/dev/null || fail "Emulator exited; inspect emulator.log."
    if [[ $(timeout 3 "$adb" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; then
        booted=true
        break
    fi
    sleep 1
done
[[ "$booted" == true ]] || fail "Emulator boot timed out."
[[ $("$adb" devices | awk 'NR>1 && NF {print $1}') == "$serial" ]] || fail "Unexpected additional ADB device; refusing to run tests on it."
"$adb" -s "$serial" shell wm size > "$run_dir/device.txt"
"$adb" -s "$serial" shell wm density >> "$run_dir/device.txt"
# These owned API30/36 images expose modern responsive-window evidence without
# injecting input. A MENU probe before a focused window exists can itself cause
# an input-dispatch ANR. Preserve the original post-probe and later event gates.
if [[ -n "$queue_sdk" || -n "$p065_suffix" || ( "$mode" == --live-delivery && ( "$avd" == Purl_P053_API30_ReadOnly || "$avd" == Purl_P053_API36_ReadOnly ) ) ]]; then
    mkdir "$run_dir/pre-input-health"
    echo "Waiting for the original responsive window before the first input."
    pre_input_options=()
    [[ -z "$p065_suffix" && -z "$queue_sdk" ]] || pre_input_options+=(--require-home)
    python3 scripts/emulator-health.py "$adb" "$serial" "$run_dir/pre-input-health" "${pre_input_options[@]}" \
        || fail "Emulator window is unhealthy before input; device tests were not started."
fi
if [[ -n "$queue_sdk" ]]; then
    [[ $(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r') == "$queue_sdk" ]] ||
        fail 'Queue guest SDK mismatch.'
fi
# sys.boot_completed can precede launcher/input Java readiness on a fresh image.
# One bounded command only; the independent responsive-window/ANR gate still follows.
timeout 45 "$adb" -s "$serial" shell input keyevent 82
echo "Checking current-boot ANR and foreground input health (up to 45 seconds)."
python3 scripts/emulator-health.py "$adb" "$serial" "$run_dir" || fail "Emulator UI is unhealthy; inspect health and final diagnostics. Device tests were not started."
if [[ -n "$p065_suffix" ]]; then
    python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" initial --expected 4096 > "$run_dir/p065-page-size.txt"
    timeout 5 "$adb" -s "$serial" shell cmd connectivity airplane-mode enable
    timeout 5 "$adb" -s "$serial" shell svc wifi disable
    [[ $(timeout 5 "$adb" -s "$serial" shell settings get global airplane_mode_on | tr -d '\r') == 1 ]] || fail 'P-065 guest must be offline.'
    echo "Phase 3: exact P-065 API $p065_sdk $p065_case instrumentation."
    timeout --kill-after=15s 15m python3 scripts/p065-device.py run "${mode#--}" "$p065_case" "$p065_sdk" \
        "$adb" "$serial" "$run_dir" 2>&1 | tee "$run_dir/device-tests.log"
    exit 0
fi
if [[ "$http_i2p" == true || "$owned_debugger" == true ]]; then
    coordination_profile=${PURL_HTTP_I2P_PROFILE:-}
    [[ "$owned_debugger" != true ]] || coordination_profile=$PURL_I2P_DEBUGGER_PROFILE
    http_boot_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    http_boot_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    http_boot_expected=30; [[ "$avd" != Purl_P053_API36_ReadOnly ]] || http_boot_expected=36
    [[ "$http_boot_sdk" == "$http_boot_expected" && "$http_boot_abi" == x86_64 ]] || fail "I2P TLS guest cell differs."
    python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" initial --expected 4096 > "$run_dir/http-i2p-page-size.txt"
    timeout 5 "$adb" -s "$serial" shell getprop ro.build.fingerprint > "$run_dir/http-i2p-fingerprint.txt"
    timeout 5 "$adb" -s "$serial" shell dumpsys webviewupdate > "$run_dir/http-i2p-webview.txt"
    python3 - "$coordination_profile" "$run_dir" "$http_boot_sdk" <<'PYHTTPBOOT'
from pathlib import Path
import json,sys
p=Path(sys.argv[1]);nonce=json.loads((p/'manifest.json').read_text())['nonce']
target=p/'runner-boot-ready.json';assert not target.exists()
staging=p/'runner-boot-ready-staging.json';assert not staging.exists()
staging.write_text(json.dumps(dict(nonce=nonce,sdk=int(sys.argv[3]),run=sys.argv[2])))
staging.rename(target)
PYHTTPBOOT
    echo "Healthy guest boot recorded; waiting for the original owned I2P TLS endpoint."
    http_ready_file="$coordination_profile/../host/ready"
    http_wait_deadline=$((SECONDS + 240))
    while [[ ! -f "$http_ready_file" ]]; do
        [[ "$SECONDS" -lt "$http_wait_deadline" ]] || fail "Owned I2P TLS endpoint readiness deadline."
        sleep 1
    done
    python3 - "$http_ready_file" "$owned_debugger" <<'PYHTTPREADY'
from pathlib import Path
import sys
p=Path(sys.argv[1]);assert not p.is_symlink() and p.stat().st_size<128
assert p.read_bytes()==(b'owned_debugger_i2p_session\n' if sys.argv[2]=='true' else b'three_owned_i2p_sessions\n')
PYHTTPREADY
fi

if [[ "$compatibility" == true ]]; then
    compatibility_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    compatibility_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    compatibility_page_size=$(python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" initial --expected "$expected_page_size")
    compatibility_fingerprint=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.fingerprint | tr -d '\r')
    [[ "$compatibility_sdk" == "$expected_sdk" ]] || fail "Guest SDK differs from required compatibility cell."
    [[ "$compatibility_abi" == "$expected_abi" ]] || fail "Guest ABI differs from required compatibility cell."
    [[ "$compatibility_page_size" == "$expected_page_size" ]] || fail "Guest page-size interface differs from required compatibility cell."
    [[ -n "$compatibility_fingerprint" ]] || fail "Guest fingerprint unavailable."
    timeout 5 "$adb" -s "$serial" shell dumpsys webviewupdate > "$run_dir/compatibility-webview.txt"
    timeout 5 "$adb" -s "$serial" shell getprop bionic.linker.16kb.app_compat.enabled > "$run_dir/compatibility-linker-property.txt"
    timeout 5 "$adb" -s "$serial" shell getprop pm.16kb.app_compat.disabled > "$run_dir/compatibility-package-property.txt"
    # AGP owns installation; preinstalling here collides with its non-replacement install.
    compatibility_apk="$repo_dir/app/build/outputs/apk/debug/app-debug.apk"
    compatibility_test_apk="$repo_dir/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    [[ -f "$compatibility_apk" && -f "$compatibility_test_apk" ]] || fail "Built compatibility APKs unavailable."
    compatibility_apk_sha=$(sha256sum "$compatibility_apk" | awk '{print $1}')
    # This raw pre-AGP dump may name an absent package or prior state; it establishes no install/policy fact.
    timeout 5 "$adb" -s "$serial" shell dumpsys package crypto.crab.app.purl > "$run_dir/compatibility-package-before-agp.txt" 2>&1 || true
    printf 'installation_owner=AGP\npretest_package_state=unknown_or_not_installed\nassistance=unknown\n' \
        > "$run_dir/compatibility-package-status.txt"
    printf 'sdk=%s\nabi=%s\npage_size=%s\nfingerprint=%s\napk_sha256=%s\nstrict_requested=%s\n' \
        "$compatibility_sdk" "$compatibility_abi" "$compatibility_page_size" "$compatibility_fingerprint" \
        "$compatibility_apk_sha" "$compatibility_strict" > "$run_dir/compatibility-cell.txt"
fi
if [[ "$compatibility" == true ]]; then
    # Stop prior app processes before AGP-owned installation/instrumentation; never restart native code in-test.
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl.test
fi
if [[ "$mode" == --i2p-archive ]]; then
    archive_guest_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    archive_guest_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    [[ "$archive_guest_sdk" == "$PURL_I2P_ARCHIVE_EXPECTED_SDK" ]] || fail "Guest SDK differs from required I2P archive cell."
    [[ "$archive_guest_abi" == x86_64 ]] || fail "I2P archive runner requires its owned x86_64 cell."
    archive_guest_pages=$(python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" pretest --expected 4096)
    timeout 5 "$adb" -s "$serial" shell dumpsys webviewupdate > "$run_dir/i2p-archive-webview.txt"
    timeout 5 "$adb" -s "$serial" shell getprop ro.build.fingerprint > "$run_dir/i2p-archive-fingerprint.txt"
    printf 'sdk=%s\nabi=%s\npage_size=%s\n' "$archive_guest_sdk" "$archive_guest_abi" "$archive_guest_pages" > "$run_dir/i2p-archive-cell.txt"
fi
if [[ "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed ]]; then
    bootstrap_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    bootstrap_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    [[ "$bootstrap_sdk" == "$PURL_DNS_VPN_EXPECTED_SDK" ]] || fail "Guest SDK differs from required DNS/I2P bootstrap cell."
    [[ "$bootstrap_abi" == x86_64 ]] || fail "DNS/I2P bootstrap requires actual x86_64."
    bootstrap_pages=$(python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" pretest --expected 4096)
    timeout 5 "$adb" -s "$serial" shell getprop ro.build.fingerprint > "$run_dir/dns-i2p-bootstrap-fingerprint.txt"
    timeout 5 "$adb" -s "$serial" shell dumpsys webviewupdate > "$run_dir/dns-i2p-bootstrap-webview.txt"
    printf 'sdk=%s\nabi=%s\npage_size=%s\n' "$bootstrap_sdk" "$bootstrap_abi" "$bootstrap_pages" > "$run_dir/dns-i2p-bootstrap-cell.txt"
fi
if [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
    i2p_guest_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    i2p_guest_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    [[ "$i2p_guest_sdk" == "$i2p_expected_sdk" ]] || fail "Guest SDK differs from required I2P cell."
    [[ "$i2p_guest_abi" == x86_64 ]] || fail "I2P diagnostic emulator cell requires actual x86_64."
    python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" initial --expected 4096 > "$run_dir/i2p-page-size.txt"
    printf 'sdk=%s\nabi=%s\n' "$i2p_guest_sdk" "$i2p_guest_abi" > "$run_dir/i2p-cell.txt"
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl.i2pfeasibility
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl.i2pfeasibility.test
fi

if [[ "$mode" == --onion-classifier ]]; then
    onion_guest_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    onion_guest_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    [[ "$onion_guest_sdk" == "$onion_expected_sdk" ]] || fail "Guest SDK differs from required onion classifier cell."
    [[ "$onion_guest_abi" == x86_64 ]] || fail "Onion classifier emulator cell requires actual x86_64."
    printf 'sdk=%s\nabi=%s\n' "$onion_guest_sdk" "$onion_guest_abi" > "$run_dir/onion-classifier-cell.txt"
fi

if [[ "$mode" == --scanner-isolation ]]; then
    scanner_guest_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
    scanner_guest_abi=$(timeout 5 "$adb" -s "$serial" shell getprop ro.product.cpu.abi | tr -d '\r')
    [[ "$scanner_guest_sdk" == "$scanner_expected_sdk" ]] || fail "Guest SDK differs from required scanner isolation cell."
    [[ "$scanner_guest_abi" == x86_64 ]] || fail "Scanner isolation emulator cell requires actual x86_64."
    python3 scripts/compatibility-page-size.py "$adb" "$serial" "$run_dir" initial --expected 4096 > "$run_dir/scanner-isolation-page-size.txt"
    printf 'sdk=%s\nabi=%s\n' "$scanner_guest_sdk" "$scanner_guest_abi" > "$run_dir/scanner-isolation-cell.txt"
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl.scannerisolation
    timeout 5 "$adb" -s "$serial" shell am force-stop crypto.crab.app.purl.scannerisolation.test
fi

if [[ "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$seed_observation" == true || "$prefetch_trial" == true ]]; then
    timeout 5 "$adb" -s "$serial" shell dumpsys connectivity > "$run_dir/i2p-dns-network-before.txt"
fi
if [[ "$mode" == --dns-vpn ]]; then
    dns_peer_nonce=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
    python3 scripts/dns-vpn-peer.py "$run_dir/dns-peer.json" "$dns_peer_nonce" > "$run_dir/dns-peer.log" 2>&1 &
    dns_peer_pid=$!
    for ((i=0; i<50; i++)); do
        [[ ! -f "$run_dir/dns-peer.json" ]] || break
        kill -0 "$dns_peer_pid" 2>/dev/null || fail "Owned TCP control exited before readiness."
        sleep 0.1
    done
    [[ -f "$run_dir/dns-peer.json" ]] || fail "Owned TCP control readiness absent."
    dns_peer_port=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["port"])' "$run_dir/dns-peer.json")
fi
echo "Phase 3: connected tests ($mode); emulator stops on completion or failure."
if [[ "$mode" == --i2p-archive || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed || "$mode" == --archive-capture || "${PURL_TEST_GUEST_PROFILE:-}" == 3072x4 || "${PURL_TEST_READ_ONLY:-}" == 1 ]]; then
    # This Play image can emit am_anr while dumpsys lastanr still says none.
    timeout 5 "$adb" -s "$serial" logcat -d -b events -v brief -s am_anr:I > "$run_dir/pretest-am-anr.txt"
    python3 - "$run_dir/pretest-am-anr.txt" <<'PY'
from pathlib import Path
import runpy
import sys
classify = runpy.run_path('scripts/emulator-health.py')['classify_anr_events']
state, reason = classify(Path(sys.argv[1]).read_text())
if state != 'ready':
    raise SystemExit('ERROR: Focused emulator trial refused: ' + reason)
PY
fi
if [[ "$network_layout_check" == true ]]; then
    original_font_scale=$(timeout 5 "$adb" -s "$serial" shell settings get system font_scale | tr -d '\r') || fail "Cannot capture original owned-emulator font setting."
    printf '%s\n' "$original_font_scale" > "$run_dir/font-before.txt"
    [[ "$original_font_scale" == null || "$original_font_scale" =~ ^[0-9]+([.][0-9]+)?$ ]] || fail "Invalid original owned-emulator font setting; no mutation."
    # Claim restoration before the first write, including a command with uncertain failure.
    font_scale_owned=true
    timeout 5 "$adb" -s "$serial" shell settings put system font_scale 1.6 || fail "Cannot select owned-emulator font scale."
    selected_font_scale=$(timeout 5 "$adb" -s "$serial" shell settings get system font_scale | tr -d '\r') || fail "Cannot verify owned-emulator font setting."
    printf '%s\n' "$selected_font_scale" > "$run_dir/font-selected.txt"
    [[ "$selected_font_scale" == 1.6 ]] || fail "Owned-emulator font setting did not become1.6."
fi
if [[ "$mode" == --i2p-parent-loss ]]; then
    timeout --kill-after=5s 20m python3 scripts/i2p-parent-loss.py --adb "$adb" --serial "$serial" \
        --output "$run_dir/parent-loss" > "$run_dir/device-tests.log" 2>&1
    echo "Parent crash, original retirement and separate cold admission passed."
    exit 0
fi
if [[ "$mode" == --i2p-write-fault ]]; then
    python3 scripts/i2p-write-fault.py --adb "$adb" --serial "$serial" --java "$JAVA_HOME/bin/java" \
        --nonce "$fault_nonce" --output "$run_dir/write-fault-observer" > "$run_dir/write-fault-observer.log" 2>&1 &
    fault_observer_pid=$!
fi
if [[ "$mode" == --i2p-byte-fence ]]; then
    python3 scripts/i2p-byte-fence.py --adb "$adb" --serial "$serial" --java "$JAVA_HOME/bin/java" \
        --nonce "$fault_nonce" --output "$run_dir/byte-fence-observer" > "$run_dir/byte-fence-observer.log" 2>&1 &
    fault_observer_pid=$!
fi
if [[ "$memory_receipt" == true ]]; then
    python3 scripts/library-memory-receipt.py --adb "$adb" --serial "$serial" --java "$JAVA_HOME/bin/java" \
        --nonce "$fault_nonce" --output "$run_dir/memory-receipt-observer" > "$run_dir/memory-receipt-observer.log" 2>&1 &
    fault_observer_pid=$!
fi
if [[ "$mode" == --live-delivery ]]; then
    live_nonce=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
    peer_extra=(--session-seconds "$live_run_seconds")
    [[ -z "${PURL_LIVE_PYTHON_CLIENT:-}" ]] || peer_extra+=(--python-wormhole "$PURL_LIVE_PYTHON_CLIENT")
    python3 scripts/live-transfer-peer.py "${peer_extra[@]}" --nonce "$live_nonce" --adb "$adb" --serial "$serial" --peer "$run_dir/live-peer" --output "$run_dir/live-peer-results" > "$run_dir/live-peer.log" 2>&1 &
    live_peer_pid=$!
fi
test_args=()
if [[ "$prefetch_trial" == true ]]; then
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlDnsPrefetch=true"
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsPrefetchNonce=$prefetch_nonce"
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsPrefetchExpectedSdk=$prefetch_sdk")
fi
if [[ "$http_bounds" == true ]]; then
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlHttpBoundsTrial=true")
    if [[ "$http_i2p" == true ]]; then
        http_sdk=30; [[ "$avd" != Purl_P053_API36_ReadOnly ]] || http_sdk=36
        http_nonce=$(python3 -c 'import json,os;print(json.load(open(os.path.join(os.environ["PURL_HTTP_I2P_PROFILE"],"manifest.json")))["nonce"])')
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlHttpI2pTrial=true"
                    "-Pandroid.testInstrumentationRunnerArguments.purlHttpI2pExpectedSdk=$http_sdk"
                    "-Pandroid.testInstrumentationRunnerArguments.purlHttpI2pNonce=$http_nonce")
    fi
fi
if [[ "$memory_receipt" == true ]]; then
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlLibraryMemoryReceipt=true" "-Pandroid.testInstrumentationRunnerArguments.purlLibraryMemoryNonce=$fault_nonce")
fi
if [[ -n "$focused_class" ]]; then
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$focused_class")
    if [[ "$i2p_names" == true ]]; then
        i2p_names_actual_sdk=$(timeout 5 "$adb" -s "$serial" shell getprop ro.build.version.sdk | tr -d '\r')
        [[ "$i2p_names_actual_sdk" == "$i2p_names_sdk" ]] || fail "I2P address test emulator SDK mismatch."
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlNamingSdk=$i2p_names_sdk"
                    '-Pandroid.testInstrumentationRunnerArguments.purlNamingProfile=baseline'
                    '-Pandroid.testInstrumentationRunnerArguments.purlPresentationProbe=true'
                    "-Pandroid.testInstrumentationRunnerArguments.purlExpectedSdk=$i2p_names_sdk")
    fi
    if [[ "$provider_admission" == true ]]; then
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlExpectedSdk=$provider_sdk")
    fi
    if [[ "$privacy_notice_check" == true ]]; then
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlExpectedSdk=$privacy_notice_sdk")
    fi
    if [[ "$network_layout_check" == true ]]; then
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlExpectedSdk=$network_layout_sdk"
                    '-Pandroid.testInstrumentationRunnerArguments.purlNetworkLayoutProbe=true')
    fi
    echo "Instrumentation selection: $focused_class"
fi
if [[ "$compatibility" == true ]]; then
    compatibility_class=$(python3 scripts/compatibility-results.py "$compatibility_profile" --instrumentation-class)
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$compatibility_class" "${compatibility_args[@]}")
    if [[ "$mode" == --tor-compatibility ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlTorCompatibility=true')
    fi
elif [[ "$mode" == --viewer-lab ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.purl.lab.ViewerLabSuite'
                "-Pandroid.testInstrumentationRunnerArguments.purlLabOutput=$lab_output")
elif [[ "$mode" == --i2p-browsing ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pIntegrationSuite'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pBrowsing=true')
elif [[ "$mode" == --i2p-archive ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pArchiveDeviceTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pArchive=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlI2pArchiveExpectedSdk=$PURL_I2P_ARCHIVE_EXPECTED_SDK")
elif [[ "$mode" == --i2p-owned-tls ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pOwnedTlsDeviceTest#validAndRejectedTlsUseActualI2pAdapterAndNativeEngine'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pOwnedTls=true')
elif [[ "$mode" == --i2p-byte-fence ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pByteFenceDeviceTest#actualAggregateBytesRetireOriginalWorkerAndPreparation'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pByteFence=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlI2pByteFenceNonce=$fault_nonce")
elif [[ "$mode" == --i2p-write-fault ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pWriteInterruptionDeviceTest#interruptedOriginalNetDbWritePreservesAuthorityAndRefusesUnsafeReuse'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pWriteFault=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlI2pWriteFaultNonce=$fault_nonce")
elif [[ "$mode" == --i2p-first-use ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pFirstUseDeviceTest#uncheckedFirstUseRefusesWithoutOwnershipAndAllowsExplicitRecovery'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pFirstUse=true')
elif [[ "$mode" == --i2p-shared-owners ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pSharedOwnersDeviceTest#realVisibleOwnersShareRejoinAndStopWithoutReplay'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pSharedOwners=true')
elif [[ "$mode" == --archive-capture ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.ArchiveNativeCaptureTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlArchiveCapture=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlArchiveCaptureExpectedSdk=$PURL_CAPTURE_EXPECTED_SDK")
elif [[ "$mode" == --dns-vpn-i2p-seed ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.DnsVpnI2pSeedTest#originalFreshBootstrapUsesBoundSeedWhilePageSeedHintIsRefused'
                '-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnI2pSeed=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnExpectedSdk=$PURL_DNS_VPN_EXPECTED_SDK")
elif [[ "$mode" == --dns-vpn-i2p-bootstrap ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.DnsVpnI2pBootstrapTest#originalFreshBootstrapReachesRefusingGuardAndRetiresWithoutReset'
                '-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnI2pBootstrap=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnExpectedSdk=$PURL_DNS_VPN_EXPECTED_SDK")
elif [[ "$mode" == --dns-vpn-i2p-admission ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.DnsVpnI2pAdmissionTest#originalStartAdmissionHasBeforeGuardedAndAfterControls'
                '-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnI2pAdmission=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnExpectedSdk=$PURL_DNS_VPN_EXPECTED_SDK")
elif [[ "$mode" == --dns-vpn ]]; then
    dns_test=crypto.crab.app.purl.dnsvpn.DnsVpnDeviceTest#resolverAndDirectHintsHaveTunAndOutsideControls
    if [[ "$dns_vpn_case" == guard-loss ]]; then
        dns_test=crypto.crab.app.purl.dnsvpn.DnsVpnGuardLossDeviceTest#originalRendererHintsAcrossOriginalTunLossNeedOutsideEvidence
    fi
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$dns_test"
                '-Pandroid.testInstrumentationRunnerArguments.purlDnsVpn=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnCase=$dns_vpn_case"
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnExpectedSdk=$PURL_DNS_VPN_EXPECTED_SDK"
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnNonce=$dns_peer_nonce"
                "-Pandroid.testInstrumentationRunnerArguments.purlDnsVpnPeerPort=$dns_peer_port")
elif [[ "$mode" == --i2p-dns ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pDnsDeviceTest#realI2pHintsHaveDirectEngineAndResolverControls'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pDns=true')
elif [[ "$mode" == --i2p-adverse ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pAdverseDeviceTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pAdverse=true')
elif [[ "$mode" == --i2p-lifetime ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2p.I2pLifetimeDeviceTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pLifetime=true')
elif [[ "$mode" == --smoke ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.WebActivityJavaScriptTest#javascriptOnExecutesScriptsAndPreservesPostBodyInspection')
elif [[ "$mode" == --tor-readiness ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.tor.TorNativeReadinessTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlNativeReadiness=true')
elif [[ "$mode" == --tor-coverage ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.tor.TorCoverageTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlCoverageProbe=true')
elif [[ "$mode" == --hidden-routes ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.hiddenroutes.HiddenRouteWebViewTest#nativeHostnameAdmissionPrecedesLoopbackForwarding'
                '-Pandroid.testInstrumentationRunnerArguments.purlHiddenRouteProbe=true')
elif [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
    i2p_method=pinnedClassesCryptoAndInternalManagerRemainOffline
    if [[ "$mode" == --i2p-local-startup ]]; then
        i2p_method=realRouterLocalDestinationsExchangeWithoutNetwork
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlI2pLocalStartup=true')
    elif [[ "$mode" == --i2p-process-stop ]]; then
        i2p_method=realRouterLocalExchangeThenPrivateProcessStopWithoutNetwork
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlI2pProcessStop=true')
    fi
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest#$i2p_method"
                '-Pandroid.testInstrumentationRunnerArguments.purlI2pFeasibility=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlI2pExpectedSdk=$i2p_expected_sdk")
elif [[ "$mode" == --onion-classifier ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.utils.ViewerDestinationDeviceTest#publishedChecksumVectorsAndRefusalsUseProductionDigestOnDevice')
elif [[ "$mode" == --scanner-isolation ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.scannerisolation.ScannerIsolationTest#descriptorsPathsScratchAndNumericNetworkAreMeasured'
                '-Pandroid.testInstrumentationRunnerArguments.purlScannerIsolation=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlScannerIsolationExpectedSdk=$scanner_expected_sdk")
elif [[ "$mode" == --live-delivery ]]; then
    if [[ -n "$live_s5_case" ]]; then
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.S5LiveTransferDeviceTest#$live_s5_case"
                    '-Pandroid.testInstrumentationRunnerArguments.purlS5Live=true'
                    "-Pandroid.testInstrumentationRunnerArguments.purlLiveNonce=$live_nonce")
        if [[ "$live_tor" == true ]]; then
            test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlNativeTorLiveExpectedSdk=$live_tor_sdk")
        fi
        echo "Live-delivery S5 selection: exact method $live_s5_case."
    else
        live_class=crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest
        [[ "$live_tor_lifecycle" == false ]] || live_class+='#torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision'
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$live_class" "-Pandroid.testInstrumentationRunnerArguments.purlLiveNonce=$live_nonce")
        # File-limit cases run separately. Setup checks are offline only.
        live_excluded=crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest
        test_args+=("-Pandroid.testInstrumentationRunnerArguments.notClass=$live_excluded#externalFileLimitAppliesToNextPreparationAndRejectsAnOpenSendReview,$live_excluded#activeReceiveRetainsLimitAndNextReceiveUsesExternalChange,$live_excluded#receiveCodeRefusalAndReplacementInvalidateReviewBeforeAdmission,$live_excluded#setupBlockersPreserveOriginalPairUntilFreshEntry,$live_excluded#receiveGuideFollowsCodeAndConsentWithoutActingForTheUser,$live_excluded#homeTransferSendStopsAtSourceChoice,$live_excluded#homeTransferReceiveStopsAtEmptySetup,$live_excluded#homeMenuReusesLibraryAfterCleanWithoutStartingTransfer,$live_excluded#overLimitAdviceChangesOnlyAtTheMaximum")
        if [[ "$live_direct" == true ]]; then
            test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.ui.web.NativeTorLiveCase')
            if [[ "${PURL_LIVE_GENERAL_ONLY:-}" == 1 ]]; then
                echo 'Live-delivery selection: exact two general-file Direct methods.'
            else
                echo 'Live-delivery selection: exact seven Direct methods.'
            fi
            if [[ "$live_general" == true ]]; then test_args+=('-Pandroid.testInstrumentationRunnerArguments.annotation=crypto.crab.app.purl.ui.web.GeneralFileLiveCase'); fi
        elif [[ "$live_tor" == true ]]; then
            test_args+=('-Pandroid.testInstrumentationRunnerArguments.annotation=crypto.crab.app.purl.ui.web.NativeTorLiveCase'
                        "-Pandroid.testInstrumentationRunnerArguments.purlNativeTorLiveExpectedSdk=$live_tor_sdk")
            if [[ "$live_tor_lifecycle" == true ]]; then
                echo 'Live-delivery selection: exact one small-fixture native-Tor lifecycle method.'
            else
                test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.ui.web.TorLifecycleLiveCase')
                echo 'Live-delivery selection: exact two native-Tor methods.'
            fi
        else
            test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.ui.web.TorLifecycleLiveCase')
        fi
    fi
elif [[ "$mode" == --owned-storage ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlOwnedStorageDiagnostic=true')
else
    # Isolated probes have separate profiles and must not share a process with the regular suite.
    # Exact admitted singleton checks own fresh runs; ordinary isolated probes stay excluded.
    if [[ "$i2p_debugger" == true ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlI2pDebugger=true'
                    "-Pandroid.testInstrumentationRunnerArguments.purlI2pDebuggerExpectedSdk=$i2p_debugger_sdk")
        if [[ "$owned_debugger" == true ]]; then
            owned_nonce=$(python3 -c 'import json,os;print(json.load(open(os.path.join(os.environ["PURL_I2P_DEBUGGER_PROFILE"],"manifest.json")))["nonce"])')
            test_args+=("-Pandroid.testInstrumentationRunnerArguments.purlI2pOwnedDebuggerNonce=$owned_nonce")
        fi
    fi
    if [[ "$terminal_proxy" == true ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlTerminalProxyTrial=true')
    fi
    if [[ -n "$live_recovery_sdk" ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlLiveRecoveryProbe=true'
                    "-Pandroid.testInstrumentationRunnerArguments.purlLiveRecoveryExpectedSdk=$live_recovery_sdk")
    elif [[ "$focused_class" == crypto.crab.app.purl.ui.addressbook.SavedMeasurementTest ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlSavedMeasurement=true')
    elif [[ "$focused_class" == crypto.crab.app.purl.ui.addressbook.SavedNoteProfileTest ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlSavedNoteProfile=true')
    elif [[ "$i2p_names" != true && "$memory_receipt" != true && "$http_bounds" != true && "$terminal_proxy" != true && "$i2p_debugger" != true && "$prefetch_trial" != true && "$focused_class" != crypto.crab.app.purl.ui.web.ViewerRouteOwnershipDeviceTest#actualOnionOverrideCancelFinishesWithoutFreshTorBootstrapOrDestinationRequest && "$provider_admission" != true && "$privacy_notice_check" != true && "$network_layout_check" != true ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.tor.IsolatedTorProbe')
    fi
fi
if [[ "$mode" == --smoke ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.tor.IsolatedTorProbe')
fi
if [[ -n "$queue_sdk" ]]; then
    # Keep isolated profiles out and never translate arbitrary Gradle arguments into adb flags.
    isolation=crypto.crab.app.purl.tor.IsolatedTorProbe
    [[ ${#test_args[@]} == 2 &&
        "${test_args[0]}" == "-Pandroid.testInstrumentationRunnerArguments.class=$focused_class" &&
        "${test_args[1]}" == "-Pandroid.testInstrumentationRunnerArguments.notAnnotation=$isolation" ]] ||
        fail 'The queue accepts ordinary isolated-probe-excluding methods only.'
    sha256sum --quiet -c "$run_dir/queue-apks.sha256"
    for apk in app/build/outputs/apk/{debug/app-debug,androidTest/debug/app-debug-androidTest}.apk; do
        timeout 120 "$adb" -s "$serial" install -t "$apk" || fail 'Queue APK install failed.'
    done
    mkdir "$run_dir/post-install"
    python3 scripts/emulator-health.py "$adb" "$serial" "$run_dir/post-install" --require-home ||
        fail 'Emulator UI is unhealthy after install.'
    timeout --kill-after=15s 15m "$adb" -s "$serial" shell am instrument -w -r \
        -e class "$focused_class" -e notAnnotation "$isolation" \
        crypto.crab.app.purl.test/androidx.test.runner.AndroidJUnitRunner > "$run_dir/device-tests.log" 2>&1
    python3 scripts/verify_instrumentation.py "$run_dir/device-tests.log" "$focused_class"
    exit 0
fi
export ANDROID_SERIAL="$serial"
device_timeout=10m
# The expanded full suite can exceed ten minutes while making steady progress.
if [[ "$mode" == --full || "$mode" == --i2p-browsing || "$mode" == --i2p-owned-tls ]]; then device_timeout=15m; fi
if [[ "$mode" == --i2p-archive || "$mode" == --i2p-lifetime || "$mode" == --i2p-adverse || "$mode" == --i2p-dns || "$mode" == --dns-vpn || "$mode" == --dns-vpn-i2p-admission || "$mode" == --dns-vpn-i2p-bootstrap || "$mode" == --dns-vpn-i2p-seed || "$mode" == --archive-capture || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then device_timeout=20m; fi
if [[ "$mode" == --live-delivery ]]; then device_timeout="${live_device_seconds}s"; fi
if [[ "$i2p_debugger" == true ]]; then device_timeout=20m; fi
results_started_ns=$(python3 -c 'import time; print(time.time_ns())')
timeout --kill-after=15s "$device_timeout" "${gradle[@]}" "-Dorg.gradle.jvmargs=$device_jvmargs" ":$module:connected${variant}AndroidTest" "${test_args[@]}" \
    > "$run_dir/device-tests.log" 2>&1
if [[ "$compatibility" == true ]]; then
    python3 scripts/compatibility-results.py "$compatibility_profile" \
        --results "$module/build/outputs/androidTest-results/connected/${variant,,}" --started-ns "$results_started_ns"
    echo "Compatibility cell completed; assistance=unknown (strict mode unavailable on this installation engine)."
    exit 0
fi
# A successful Gradle exit can still export assumption failures. Check actual selected outcomes.
python3 - "$module/build/outputs/androidTest-results/connected/${variant,,}" "$mode" "$results_started_ns" "$focused_class" "$dns_vpn_case" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

reports = list(Path(sys.argv[1]).glob('TEST*.xml'))
if not reports:
    raise SystemExit('ERROR: No connected-test XML result was produced.')
tests = failures = errors = skipped = 0
classes = set()
cases = []
for report in reports:
    if (sys.argv[4] or sys.argv[2] in ('--live-delivery', '--i2p-archive', '--i2p-byte-fence', '--i2p-write-fault', '--i2p-first-use', '--i2p-shared-owners', '--i2p-dns', '--dns-vpn', '--dns-vpn-i2p-admission', '--dns-vpn-i2p-bootstrap', '--dns-vpn-i2p-seed', '--archive-capture', '--i2p-adverse', '--i2p-lifetime', '--i2p-owned-tls', '--i2p-browsing', '--hidden-routes', '--i2p-feasibility', '--i2p-local-startup', '--i2p-process-stop', '--onion-classifier', '--scanner-isolation', '--owned-storage')) and report.stat().st_mtime_ns < int(sys.argv[3]):
        raise SystemExit('ERROR: Stale focused device report.')
    root = ET.parse(report).getroot()
    classes.update(case.get('classname', '') for case in root.iter('testcase'))
    cases.extend(root.iter('testcase'))
    tests += int(root.get('tests', 0))
    failures += int(root.get('failures', 0))
    errors += int(root.get('errors', 0))
    skipped += int(root.get('skipped', 0))
if sys.argv[4]:
    selected_class, separator, selected_method = sys.argv[4].partition('#')
    if (classes != {selected_class} or not cases or tests != len(cases)
            or len({(case.get('classname'),case.get('name')) for case in cases}) != len(cases)
            or any(case.find(tag) is not None for case in cases for tag in ('failure','error','skipped'))
            or (separator and (len(cases)!=1 or cases[0].get('name')!=selected_method))):
        raise SystemExit('ERROR: Explicit focused instrumentation selection did not execute exactly.')
if sys.argv[2] == '--live-delivery':
    import os
    s5_case = os.environ.get('PURL_LIVE_S5_CASE', '')
    if s5_case:
        expected_class = 'crypto.crab.app.purl.ui.web.S5LiveTransferDeviceTest'
        if (classes != {expected_class} or tests != 1 or len(cases) != 1
                or cases[0].get('name') != s5_case
                or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
            raise SystemExit('ERROR: Exact S5 live-delivery method did not pass.')
    else:
        expected_class = 'crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest'
        expected = {
            'directEmptySmallMaximumOpaqueAndRawStayExactAndFresh',
            'declineCancelExpiryAndMalformedNeverPublish',
            'torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt',
            'opaqueExportRequiresWarningCreatesNewExactCopyAndPreservesCancelledOrFailedDecision',
            'directSelectedPostUsesActualEntryOfferClosedReceiptAndNativePreview',
            'receiverAbsoluteAndNoProgressRetireOriginalOperationWithoutPublishing',
            'generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview',
            'documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview',
            'generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'}
        if os.environ.get('PURL_LIVE_DIRECT_ONLY') == os.environ.get('PURL_LIVE_TOR_ONLY') == '1':
            raise SystemExit('ERROR: Conflicting live-delivery selections.')
        if os.environ.get('PURL_LIVE_DIRECT_ONLY') == '1':
            expected -= {'torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt','generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'}
            if os.environ.get('PURL_LIVE_GENERAL_ONLY') == '1':
                expected = {'generalFileReceiveAndMaximumExportPreserveEveryByteWithoutPreview','documentPickerSendsEmptyAndMaximumFilesWithoutLibraryReview'}
        elif os.environ.get('PURL_LIVE_TOR_ONLY') == '1':
            expected = {'torSelectedPostReceiveSendAndLossBeforeAndAfterLocalReceipt','generalTorMaximumReceiptAndSendRemainBoundToTheOriginalRoute'}
            if os.environ.get('PURL_LIVE_TOR_LIFECYCLE_ONLY') == '1':
                expected = {'torLossBeforeAndAfterReceiptRetiresAndPreservesOriginalDecision'}
        if (classes != {expected_class} or tests != len(expected) or len(cases) != len(expected)
                or {case.get('name') for case in cases} != expected
                or any(case.find(tag) is not None for case in cases for tag in ('failure','error','skipped'))):
            raise SystemExit('ERROR: Exact live-delivery functional matrix did not pass.')
if sys.argv[2] == '--i2p-archive':
    expected = {('crypto.crab.app.purl.i2p.I2pArchiveDeviceTest', name) for name in
                ('actualI2pCaptureSurvivesRetirementAndReopensOffline', 'actualI2pChildRetiresParentAndReturnsToExactOfflineBytes')}
    if (tests != len(expected) or len(cases) != len(expected) or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact actual-I2P archive/child/retirement/offline methods missing.')
if sys.argv[2] == '--i2p-owned-tls':
    expected = {('crypto.crab.app.purl.i2p.I2pOwnedTlsDeviceTest', 'validAndRejectedTlsUseActualI2pAdapterAndNativeEngine')}
    if (tests != len(expected) or len(cases) != len(expected) or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact combined owned TLS/form functional method missing.')
if sys.argv[2] == '--i2p-byte-fence':
    if (classes != {'crypto.crab.app.purl.i2p.I2pByteFenceDeviceTest'} or tests != 1 or len(cases) != 1
            or cases[0].get('name') != 'actualAggregateBytesRetireOriginalWorkerAndPreparation'
            or any(cases[0].find(tag) is not None for tag in ('failure','error','skipped'))):
        raise SystemExit('ERROR: Exact actual aggregate byte-fence check did not pass.')
if sys.argv[2] == '--i2p-write-fault':
    expected = {('crypto.crab.app.purl.i2p.I2pWriteInterruptionDeviceTest', 'interruptedOriginalNetDbWritePreservesAuthorityAndRefusesUnsafeReuse')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact actual-I2P interrupted-write functional method missing.')
if sys.argv[2] == '--i2p-first-use':
    expected = {('crypto.crab.app.purl.i2p.I2pFirstUseDeviceTest', 'uncheckedFirstUseRefusesWithoutOwnershipAndAllowsExplicitRecovery')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact first-use consent/recovery method missing.')
if sys.argv[2] == '--i2p-shared-owners':
    expected = {('crypto.crab.app.purl.i2p.I2pSharedOwnersDeviceTest', 'realVisibleOwnersShareRejoinAndStopWithoutReplay')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact actual-I2P shared-owner functional method missing.')
if sys.argv[2] == '--archive-capture':
    expected = {('crypto.crab.app.purl.ui.web.ArchiveNativeCaptureTest', method) for method in (
        'captureNativeMhtThroughBoundedFifo',
        'refuseLateNativeClaimAfterCancelledCollectorRetirement',
        'refuseNativeFifoOverflowWithoutStoringExcess',
        'retireNativeFifoWriterAfterExplicitCancellation')}
    if (tests != len(expected) or len(cases) != len(expected) or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact original native-capture functional cases missing.')
if sys.argv[2] == '--dns-vpn-i2p-seed':
    expected = {('crypto.crab.app.purl.i2p.DnsVpnI2pSeedTest', 'originalFreshBootstrapUsesBoundSeedWhilePageSeedHintIsRefused')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact original I2P/DNS guard bound-seed discriminator missing.')
if sys.argv[2] == '--dns-vpn-i2p-bootstrap':
    expected = {('crypto.crab.app.purl.i2p.DnsVpnI2pBootstrapTest', 'originalFreshBootstrapReachesRefusingGuardAndRetiresWithoutReset')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact original I2P/DNS guard bootstrap discriminator missing.')
if sys.argv[2] == '--dns-vpn-i2p-admission':
    expected = {('crypto.crab.app.purl.i2p.DnsVpnI2pAdmissionTest', 'originalStartAdmissionHasBeforeGuardedAndAfterControls')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact unchanged I2P/VPN admission method missing.')
if sys.argv[2] == '--dns-vpn':
    if sys.argv[5] == 'guard-loss':
        expected = {('crypto.crab.app.purl.dnsvpn.DnsVpnGuardLossDeviceTest', 'originalRendererHintsAcrossOriginalTunLossNeedOutsideEvidence')}
    elif sys.argv[5] == 'component':
        expected = {('crypto.crab.app.purl.dnsvpn.DnsVpnDeviceTest', 'resolverAndDirectHintsHaveTunAndOutsideControls')}
    else:
        raise SystemExit('ERROR: Unknown disposable DNS-VPN case.')
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact disposable DNS-VPN component method missing.')
if sys.argv[2] == '--i2p-dns':
    expected = {('crypto.crab.app.purl.i2p.I2pDnsDeviceTest', 'realI2pHintsHaveDirectEngineAndResolverControls')}
    if (tests != 1 or len(cases) != 1 or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact actual-I2P DNS functional method missing.')
if sys.argv[2] == '--i2p-adverse':
    expected = {('crypto.crab.app.purl.i2p.I2pAdverseDeviceTest', method) for method in (
        'screenOffRetiresOriginalGenerationWithoutReturnReplay',
        'networkLossAndReplacementRetireOriginalGenerationWithoutReplay')}
    if (tests != len(expected) or len(cases) != len(expected) or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact disposable I2P adverse methods missing.')
if sys.argv[2] == '--i2p-lifetime':
    expected = {('crypto.crab.app.purl.i2p.I2pLifetimeDeviceTest', method) for method in (
        'unclaimedWorkerDeadlineRetiresOriginalBinderAndKernelWithoutRouterWork',
        'realBackgroundRetiresOriginalRouteAndReturnRequiresFreshStartAndLoad')}
    if (tests != len(expected) or len(cases) != len(expected) or {(case.get('classname'), case.get('name')) for case in cases} != expected
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Exact I2P lifetime methods missing.')
if sys.argv[2] == '--i2p-browsing':
    import re
    selected = {
        'crypto.crab.app.purl.i2p.I2pVisitActivityTest',
        'crypto.crab.app.purl.model.I2pBookmarkVisitDeviceTest',
        'crypto.crab.app.purl.ui.web.NetworkLoggingTest',
        'crypto.crab.app.purl.tor.TorTransportTest',
        'crypto.crab.app.purl.utils.NativeFormForwardingTest',
        'crypto.crab.app.purl.i2p.I2pBrowsingDeviceTest',
    }
    expected = set()
    for name in selected:
        source = Path('app/src/androidTest/java') / (name.replace('.', '/') + '.java')
        methods = re.findall(r'@Test(?:\s*\([^)]*\))?\s+public\s+void\s+(\w+)\s*\(', source.read_text())
        if not methods: raise SystemExit('ERROR: Selected I2P integration class has no test methods.')
        expected.update((name, method) for method in methods)
    actual = {(case.get('classname'), case.get('name')) for case in cases}
    if (actual != expected or tests != len(expected) or len(cases) != len(expected)
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: Ordinary I2P integration/preservation suite has missing or unsuccessful methods.')
if sys.argv[2] == '--viewer-lab':
    required = {'crypto.crab.purl.lab.ViewerLabTest', 'crypto.crab.purl.lab.CdpFeasibilityTest',
                'crypto.crab.purl.lab.GeckoFeasibilityTest', 'crypto.crab.purl.lab.PurlFitTest'}
    if not required.issubset(classes):
        raise SystemExit('ERROR: A required viewer lab investigation class was not executed.')
if sys.argv[2] == '--hidden-routes':
    if (classes != {'crypto.crab.app.purl.hiddenroutes.HiddenRouteWebViewTest'} or tests != 1
            or len(cases) != 1
            or cases[0].get('name') != 'nativeHostnameAdmissionPrecedesLoopbackForwarding'
            or any(cases[0].find(tag) is not None for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact hidden-route device discriminator was not executed.')
if sys.argv[2] in ('--i2p-feasibility', '--i2p-local-startup', '--i2p-process-stop'):
    method = {'--i2p-feasibility': 'pinnedClassesCryptoAndInternalManagerRemainOffline',
              '--i2p-local-startup': 'realRouterLocalDestinationsExchangeWithoutNetwork',
              '--i2p-process-stop': 'realRouterLocalExchangeThenPrivateProcessStopWithoutNetwork'}[sys.argv[2]]
    if (classes != {'crypto.crab.app.purl.i2pfeasibility.I2pOfflineCompatibilityTest'} or tests != 1
            or len(cases) != 1
            or cases[0].get('name') != method
            or any(cases[0].find(tag) is not None for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact selected I2P discriminator was not executed.')
if sys.argv[2] == '--onion-classifier':
    if (classes != {'crypto.crab.app.purl.utils.ViewerDestinationDeviceTest'} or tests != 1
            or len(cases) != 1
            or cases[0].get('name') != 'publishedChecksumVectorsAndRefusalsUseProductionDigestOnDevice'
            or any(cases[0].find(tag) is not None for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact onion classifier device check was not executed.')
if sys.argv[2] == '--scanner-isolation':
    if (classes != {'crypto.crab.app.purl.scannerisolation.ScannerIsolationTest'} or tests != 1
            or len(cases) != 1
            or cases[0].get('name') != 'descriptorsPathsScratchAndNumericNetworkAreMeasured'
            or any(cases[0].find(tag) is not None for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact scanner isolation discriminator was not executed.')
if sys.argv[2] == '--owned-storage':
    required = {'nativeIdentityAndCooperativeFileRetirement', 'pinnedRollbackSettingsAndBoundedChurn'}
    if (classes != {'crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest'} or tests != 2
            or len(cases) != 2 or {case.get('name') for case in cases} != required
            or any(case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact two owned storage prerequisites did not both execute and pass.')
print(f'Device results: {tests} tests, {failures} failures, {errors} errors, {skipped} skipped.')
if tests == 0 or failures or errors or skipped:
    raise SystemExit('ERROR: Selected device checks did not all pass; inspect individual XML outcomes.')
PY
if [[ "$http_bounds" == true ]]; then
    python3 scripts/probes/p053-http-android-verify.py results "$run_dir/http-bounds" > "$run_dir/http-bounds-results.log" 2>&1
fi
if [[ "$mode" == --i2p-local-startup ]]; then
    # XML/RESULT can race an uncaught router-thread crash during shutdown. The
    # test has observed worker retirement; admit the whole captured generation.
    timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
        -s PurlI2pProbe:I AndroidRuntime:E > "$run_dir/i2p-startup-admission-logcat.txt" 2>&1 \
        || fail "I2P whole-generation log capture unavailable."
    python3 scripts/i2p-startup-results.py --expected-sdk "$i2p_expected_sdk" \
        --log "$run_dir/i2p-startup-admission-logcat.txt" > "$run_dir/i2p-startup-admission.json" \
        || fail "I2P generation log refused; inspect i2p-startup-admission.json and preserved Logcat."
fi

if [[ "$mode" == --i2p-process-stop ]]; then
    # Distinct explicit Stop protocol: never reuse the old graceful-shutdown classifier.
    timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
        -s PurlI2pProbe:I AndroidRuntime:E > "$run_dir/i2p-process-stop-admission-logcat.txt" 2>&1 \
        || fail "I2P process-Stop whole-generation log capture unavailable."
    python3 scripts/i2p-process-stop-results.py --expected-sdk "$i2p_expected_sdk" \
        --log "$run_dir/i2p-process-stop-admission-logcat.txt" > "$run_dir/i2p-process-stop-admission.json" \
        || fail "I2P process-Stop generation log refused; inspect admission receipt and preserved Logcat."
fi

if [[ "$memory_receipt" == true ]]; then
    wait "$fault_observer_pid" || fail "Original memory receipt observer failed."
    fault_observer_pid=
    python3 - "$run_dir/memory-receipt-observer/observer-result.json" "$fault_nonce" <<'PYMEMORY'
import json,sys
r=json.load(open(sys.argv[1]))
assert r['nonce']==sys.argv[2] and all(r.get(k) is True for k in ['actual_memory_observation','worker_resumed','jdwp_disposed','forward_removed'])
PYMEMORY
fi
if [[ "$mode" == --i2p-write-fault ]]; then
    wait "$fault_observer_pid" || fail "Actual upstream writer observer failed."
    fault_observer_pid=
    python3 - "$run_dir/write-fault-observer/observer-result.json" "$fault_nonce" <<'PYFAULT'
import json,sys
from pathlib import Path
p=Path(sys.argv[1]); assert p.is_file() and p.stat().st_size<=4096
r=json.loads(p.read_text()); assert r['nonce']==sys.argv[2] and r['actual_write_proof'] is True and r['worker_jdwp_disconnected'] is True
PYFAULT
fi

if [[ "$mode" == --i2p-byte-fence ]]; then
    wait "$fault_observer_pid" || fail "Actual socket byte-fence observer failed."
    fault_observer_pid=
    python3 - "$run_dir/byte-fence-observer/observer-result.json" "$fault_nonce" <<'PYBYTE'
import json,sys
from pathlib import Path
p=Path(sys.argv[1]); assert p.is_file() and p.stat().st_size<=4096
r=json.loads(p.read_text()); assert r['nonce']==sys.argv[2] and r['actual_socket_fence'] is True and 0<=r['overshoot_bytes']<=8192
PYBYTE
fi
