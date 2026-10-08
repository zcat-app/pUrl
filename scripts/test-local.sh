#!/usr/bin/env bash
# Linux/systemd runner for a resource-limited local Android test session.
set -euo pipefail

repo_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
cd "$repo_dir"
mode=${1:---full}
case "$mode" in
    --check|--smoke|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--scanner-isolation) ;;
    *) echo "Usage: $0 [--check|--smoke|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--scanner-isolation]" >&2; exit 2 ;;
esac
[[ $# -le 1 ]] || { echo "Only one mode is supported." >&2; exit 2; }

fail() { echo "ERROR: $*" >&2; exit 1; }
if [[ "$mode" == --scanner-isolation ]]; then
    scanner_expected_sdk=${PURL_SCANNER_EXPECTED_SDK:-}
    [[ "$scanner_expected_sdk" == 26 || "$scanner_expected_sdk" == 36 ]] || fail "PURL_SCANNER_EXPECTED_SDK must identify the scanner isolation cell (26 or 36)."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Scanner isolation selection owns $key; remove conflicting instrumentation filter."
    done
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
    [[ "$expected_sdk" =~ ^[1-9][0-9]*$ && "$expected_sdk" -ge 26 ]] || fail "Expected compatibility SDK must be >=26."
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
    for key in purlExpectedWebViewPackage purlExpectedWebViewVersion purlExpectedProxyOverride purlExpectedDocumentStartScript purlExpectedSafeBrowsing purlExpectedServiceWorker; do
        if value=$(printenv "$argument_prefix$key"); then
            [[ -n "$value" ]] || fail "Optional compatibility expectation empty: $key"
            [[ "$value" != *,* ]] || fail "Compatibility expectation cannot contain an instrumentation delimiter: $key"
            case "$key" in
                purlExpectedProxyOverride|purlExpectedDocumentStartScript|purlExpectedSafeBrowsing|purlExpectedServiceWorker)
                    [[ "$value" == true || "$value" == false ]] || fail "$key must be true or false." ;;
            esac
            compatibility_args+=("-Pandroid.testInstrumentationRunnerArguments.$key=$value")
        fi
    done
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
    echo "Run limits: 5 GiB RAM high watermark / 6 GiB RAM hard limit / 512 MiB swap / 300% CPU; Gradle 1 worker, build heap 1536 MiB / device heap 512 MiB; emulator 2 cores / requested 2048 MiB / GPU $gpu (guest may enforce a higher floor)."
    exit 0
fi

# Scope descendants include the single-use Gradle daemon, test JVMs, and emulator.
# No reuse of an unbounded Gradle daemon from an earlier session.
if [[ -z ${PURL_TEST_SCOPE:-} ]]; then
    scope="purl-test-$(date +%s)-$$"
    exec systemd-run --user --scope --quiet --unit="$scope" \
        -p MemoryHigh=5G -p MemoryMax=6G -p MemorySwapMax=512M \
        -p OOMPolicy=kill -p RuntimeMaxSec=25min -p CPUQuota=300% -p CPUWeight=50 -p IOWeight=50 \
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
for setting in memory.high memory.max memory.swap.max memory.oom.group cpu.max; do
    echo "$setting=$(cat "$cgroup_dir/$setting")"
done > "$run_dir/limits.txt"
lab_output="/data/local/tmp/purl-viewer-lab-${run_dir##*/}"
emulator_pid=
monitor_pid=
capture_ui_diagnostics() {
    # Preserve failure evidence before the owned guest is stopped. Each call is bounded.
    timeout 3 "$adb" -s "$serial" shell dumpsys activity lastanr > "$run_dir/final-lastanr.txt" 2>&1 || true
    timeout 3 "$adb" -s "$serial" shell dumpsys input > "$run_dir/final-input.txt" 2>&1 || true
    timeout 3 "$adb" -s "$serial" shell dumpsys window windows > "$run_dir/final-windows.txt" 2>&1 || true
    timeout 5 "$adb" -s "$serial" logcat -d -b all -v threadtime \
        -s ActivityManager:I InputDispatcher:I am_anr:I > "$run_dir/final-system-log.txt" 2>&1 || true
    timeout 5 "$adb" -s "$serial" exec-out screencap -p > "$run_dir/final-screen.png" 2> "$run_dir/final-screen-error.txt" || true
}
cleanup() {
    local result=$?
    trap - EXIT INT TERM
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
        if [[ "$mode" == --scanner-isolation ]]; then
            timeout 5 "$adb" -s "$serial" logcat -d -v threadtime \
                -s PurlScannerIsolation:I AndroidRuntime:E > "$run_dir/scanner-isolation-logcat.txt" 2>&1 || true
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
    if [[ -n "$monitor_pid" ]]; then
        kill "$monitor_pid" 2>/dev/null || true
        wait "$monitor_pid" 2>/dev/null || true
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
if [[ "$mode" == --hidden-routes ]]; then
    [[ -f scripts/test-hidden-routes.init.gradle ]] || fail "Hidden-route source-set init script unavailable."
    gradle+=(--init-script scripts/test-hidden-routes.init.gradle)
    unit_test_args+=(--tests crypto.crab.app.purl.hiddenroutes.HiddenRouteBrokerTest)
fi
if [[ "$mode" == --scanner-isolation ]]; then
    [[ -f scripts/test-scanner-isolation.init.gradle ]] || fail "Scanner isolation source-set init script unavailable."
    gradle+=(--init-script scripts/test-scanner-isolation.init.gradle -PpurlScannerIsolation=true)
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
echo "Phase 1: build ($variant), JVM tests, and lint; emulator is off."
timeout --kill-after=15s 10m "${gradle[@]}" "-Dorg.gradle.jvmargs=$build_jvmargs" ":$module:assemble$variant" ":$module:assemble${variant}AndroidTest" "${extra_build[@]}" \
    ":$module:test${variant}UnitTest" "${unit_test_args[@]}" ":$module:lint" > "$run_dir/build.log" 2>&1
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
"$emulator" -avd "$avd" -port 5556 -cores 2 -memory 2048 \
    -gpu "$gpu" -no-window -no-audio -no-snapshot \
    -camera-back none -camera-front none > "$run_dir/emulator.log" 2>&1 &
emulator_pid=$!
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
timeout 5 "$adb" -s "$serial" shell input keyevent 82
echo "Checking current-boot ANR and foreground input health (up to 45 seconds)."
python3 scripts/emulator-health.py "$adb" "$serial" "$run_dir" || fail "Emulator UI is unhealthy; inspect health and final diagnostics. Device tests were not started."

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

echo "Phase 3: connected tests ($mode); emulator stops on completion or failure."
test_args=()
if [[ "$compatibility" == true ]]; then
    compatibility_class=$(python3 scripts/compatibility-results.py "$compatibility_profile" --instrumentation-class)
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$compatibility_class" "${compatibility_args[@]}")
    if [[ "$mode" == --tor-compatibility ]]; then
        test_args+=('-Pandroid.testInstrumentationRunnerArguments.purlTorCompatibility=true')
    fi
elif [[ "$mode" == --viewer-lab ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.purl.lab.ViewerLabSuite'
                "-Pandroid.testInstrumentationRunnerArguments.purlLabOutput=$lab_output")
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
elif [[ "$mode" == --scanner-isolation ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.scannerisolation.ScannerIsolationTest#descriptorsPathsScratchAndNumericNetworkAreMeasured'
                '-Pandroid.testInstrumentationRunnerArguments.purlScannerIsolation=true'
                "-Pandroid.testInstrumentationRunnerArguments.purlScannerIsolationExpectedSdk=$scanner_expected_sdk")
else
    # Isolated probes have separate profiles and must not share a process with the regular suite.
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.tor.IsolatedTorProbe')
fi
if [[ "$mode" == --smoke ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.notAnnotation=crypto.crab.app.purl.tor.IsolatedTorProbe')
fi
export ANDROID_SERIAL="$serial"
device_timeout=10m
# The expanded full suite can exceed ten minutes while making steady progress.
if [[ "$mode" == --full ]]; then device_timeout=15m; fi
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
python3 - "$module/build/outputs/androidTest-results/connected/${variant,,}" "$mode" "$results_started_ns" <<'PY'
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
    if sys.argv[2] in ('--hidden-routes', '--scanner-isolation') and report.stat().st_mtime_ns < int(sys.argv[3]):
        raise SystemExit('ERROR: Stale focused device report.')
    root = ET.parse(report).getroot()
    classes.update(case.get('classname', '') for case in root.iter('testcase'))
    cases.extend(root.iter('testcase'))
    tests += int(root.get('tests', 0))
    failures += int(root.get('failures', 0))
    errors += int(root.get('errors', 0))
    skipped += int(root.get('skipped', 0))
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
if sys.argv[2] == '--scanner-isolation':
    if (classes != {'crypto.crab.app.purl.scannerisolation.ScannerIsolationTest'} or tests != 1
            or len(cases) != 1
            or cases[0].get('name') != 'descriptorsPathsScratchAndNumericNetworkAreMeasured'
            or any(cases[0].find(tag) is not None for tag in ('failure', 'error', 'skipped'))):
        raise SystemExit('ERROR: The exact scanner isolation discriminator was not executed.')
print(f'Device results: {tests} tests, {failures} failures, {errors} errors, {skipped} skipped.')
if tests == 0 or failures or errors or skipped:
    raise SystemExit('ERROR: Selected device checks did not all pass; inspect individual XML outcomes.')
PY
