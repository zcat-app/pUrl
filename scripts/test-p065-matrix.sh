#!/usr/bin/env bash
# Run one stage of the approved P-065 matrix under the ordinary local runner.
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

case "${1:-}" in
    A|B) stage=$1 ;;
    *) echo "Usage: $0 A|B [--list]" >&2; exit 2 ;;
esac
[[ $# -eq 1 || ($# -eq 2 && "$2" == --list) ]] || exit 2
resume_at=${PURL_P065_RESUME_AT:-}
[[ -z "$resume_at" || "$stage" == B ]] || { echo 'PURL_P065_RESUME_AT requires stage B.' >&2; exit 2; }

run() {
    local sdk=$1 mode=$2 profile=$3 avd_home avd
    if [[ -n "$resume_at" ]]; then
        [[ "$resume_at" == "$sdk/$mode/$profile" ]] || return 0
        resume_at=
    fi
    if [[ "$list_only" == true ]]; then
        printf '%s %s %s\n' "$sdk" "$mode" "$profile"
        return
    fi
    avd_home=${PURL_P065_TOR_AVD_HOME:-/tmp/purl-dependency-upgrade.Rd6Dkj/tor-avd}
    avd="Purl_P064_Tor_API$sdk"
    if [[ ! -f "$avd_home/$avd.ini" ]]; then
        avd_home="$PWD/.scratch/ux-batch-runtime/avds"
        case "$sdk" in
            30) avd=Purl_Ux_API30 ;;
            36) avd=Purl_P066_Offline_API36 ;;
        esac
    fi
    printf '\nP-065 API %s %s %s (%s)\n' "$sdk" "$mode" "$profile" "$avd"
    ANDROID_AVD_HOME="$avd_home" PURL_TEST_AVD="$avd" PURL_P065_SDK="$sdk" PURL_P065_CASE="$profile" \
        scripts/test-local.sh "--$mode"
}

list_only=false
[[ ${2:-} != --list ]] || list_only=true
if [[ "$stage" == A ]]; then
    result=0
    run 36 sharing-servers baseline || result=$?
    run 36 screen-capture narrow1 || result=$?
    exit "$result"
else
    for sdk in 30 36; do
        if [[ "$sdk" == 30 ]]; then
            run "$sdk" sharing-servers baseline
            run "$sdk" screen-capture narrow1
        fi
        for profile in large-portrait large-landscape; do
            run "$sdk" sharing-servers "$profile"
        done
        for profile in narrow2 landscape2 wide2 supplemental policy restart-true restart-false; do
            run "$sdk" screen-capture "$profile"
        done
    done
    [[ -z "$resume_at" ]] || { echo "Unknown stage B cell: $resume_at" >&2; exit 2; }
fi
