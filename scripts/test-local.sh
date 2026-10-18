#!/usr/bin/env bash
# Linux/systemd runner for a resource-limited local Android test session.
set -euo pipefail

repo_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
cd "$repo_dir"
mode=${1:---full}
case "$mode" in
    --check|--live-delivery|--smoke|--i2p-browsing|--i2p-owned-tls|--i2p-lifetime|--i2p-adverse|--i2p-dns|--i2p-first-use|--i2p-shared-owners|--i2p-write-fault|--i2p-parent-loss|--i2p-byte-fence|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--i2p-feasibility|--i2p-local-startup|--i2p-process-stop|--onion-classifier|--scanner-isolation|--owned-storage) ;;
    *) echo "Usage: $0 [--check|--live-delivery|--smoke|--i2p-browsing|--i2p-owned-tls|--i2p-lifetime|--i2p-adverse|--i2p-dns|--i2p-first-use|--i2p-shared-owners|--i2p-write-fault|--i2p-parent-loss|--i2p-byte-fence|--full|--release|--tor-readiness|--tor-coverage|--viewer-lab|--compatibility|--tor-compatibility|--hidden-routes|--i2p-feasibility|--i2p-local-startup|--i2p-process-stop|--onion-classifier|--scanner-isolation|--owned-storage]" >&2; exit 2 ;;
esac
[[ $# -le 1 ]] || { echo "Only one mode is supported." >&2; exit 2; }
focused_class=${PURL_TEST_CLASS:-}
if [[ -n "$focused_class" ]]; then
    [[ "$mode" == --full || "$mode" == --release ]] || { echo 'PURL_TEST_CLASS requires --full or --release.' >&2; exit 2; }
    [[ "$focused_class" =~ ^[a-zA-Z_][a-zA-Z0-9_]*(\.[a-zA-Z_][a-zA-Z0-9_]*)+(#[a-zA-Z_][a-zA-Z0-9_]*)?$ ]] || { echo 'Invalid PURL_TEST_CLASS.' >&2; exit 2; }
fi


fail() { echo "ERROR: $*" >&2; exit 1; }
if [[ "$mode" == --i2p-feasibility || "$mode" == --i2p-local-startup || "$mode" == --i2p-process-stop ]]; then
    i2p_expected_sdk=${PURL_I2P_EXPECTED_SDK:-}
    [[ "$i2p_expected_sdk" =~ ^[1-9][0-9]*$ && "$i2p_expected_sdk" -ge 26 ]] || fail "PURL_I2P_EXPECTED_SDK must identify the I2P cell SDK >=26."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "I2P selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --onion-classifier ]]; then
    onion_expected_sdk=${PURL_ONION_EXPECTED_SDK:-}
    [[ "$onion_expected_sdk" == 26 || "$onion_expected_sdk" == 36 ]] || fail "PURL_ONION_EXPECTED_SDK must identify the onion classifier cell (26 or 36)."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Onion classifier selection owns $key; remove conflicting instrumentation filter."
    done
fi
if [[ "$mode" == --scanner-isolation ]]; then
    scanner_expected_sdk=${PURL_SCANNER_EXPECTED_SDK:-}
    [[ "$scanner_expected_sdk" == 26 || "$scanner_expected_sdk" == 36 ]] || fail "PURL_SCANNER_EXPECTED_SDK must identify the scanner isolation cell (26 or 36)."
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
if [[ "$mode" == --i2p-dns ]]; then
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
    echo "Run limits: 5 GiB RAM high watermark / 6 GiB RAM hard limit / 512 MiB swap / 300% CPU; Gradle 1 worker, build heap 1536 MiB / device heap 512 MiB; emulator 2 cores / requested 2048 MiB / GPU $gpu (guest may enforce a higher floor)."
    exit 0
fi

# Scope descendants include the single-use Gradle daemon, test JVMs, and emulator.
# No reuse of an unbounded Gradle daemon from an earlier session.
run_limit=25min
[[ "$mode" != --live-delivery ]] || run_limit=35min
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
for setting in memory.high memory.max memory.swap.max memory.oom.group cpu.max; do
    echo "$setting=$(cat "$cgroup_dir/$setting")"
done > "$run_dir/limits.txt"
lab_output="/data/local/tmp/purl-viewer-lab-${run_dir##*/}"
emulator_pid=
monitor_pid=
dns_tracer_pid=
dns_observer_pid=
fault_observer_pid=
live_peer_pid=
live_nonce=
fault_nonce=
if [[ "$mode" == --i2p-write-fault || "$mode" == --i2p-byte-fence ]]; then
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
cleanup() {
    local result=$?
    trap - EXIT INT TERM
    if [[ -n "$live_peer_pid" ]]; then
        kill -TERM "$live_peer_pid" 2>/dev/null || true
        wait "$live_peer_pid" 2>/dev/null || true
    fi
    if [[ -n "$fault_observer_pid" ]]; then
        kill -TERM "$fault_observer_pid" 2>/dev/null || true
        wait "$fault_observer_pid" 2>/dev/null || true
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
if [[ "$mode" == --i2p-owned-tls ]]; then
    [[ -n ${PURL_I2P_TLS_PROFILE:-} && -f "$PURL_I2P_TLS_PROFILE" ]] || fail "Explicit generated owned TLS profile required."
    for key in class annotation notAnnotation; do
        [[ -z $(printenv "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.$key" || true) ]] || fail "Owned TLS selection owns $key."
    done
    gradle+=(--init-script "$PURL_I2P_TLS_PROFILE")
    unit_test_args+=(--tests crypto.crab.app.purl.i2p.I2pReseedBootstrapTest)
fi
if [[ "$mode" == --live-delivery || "$mode" == --i2p-lifetime || "$mode" == --i2p-adverse || "$mode" == --i2p-dns || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then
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
echo "Phase 1: build ($variant), JVM tests, and lint; emulator is off."
lint_task=":$module:lint"
if [[ "$mode" == --i2p-owned-tls ]]; then lint_task=":$module:lintDebug"; fi
timeout --kill-after=15s 10m "${gradle[@]}" "-Dorg.gradle.jvmargs=$build_jvmargs" ":$module:assemble$variant" ":$module:assemble${variant}AndroidTest" "${extra_build[@]}" \
    ":$module:test${variant}UnitTest" "${unit_test_args[@]}" "$lint_task" > "$run_dir/build.log" 2>&1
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
if [[ "$mode" == --i2p-adverse || "$mode" == --i2p-owned-tls || "$mode" == --i2p-dns || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then
    disposable_args+=(-read-only -tcpdump "$run_dir/i2p-ethernet.pcap")
fi
emulator_command=("$emulator" "${disposable_args[@]}" -avd "$avd" -port 5556 -cores 2 -memory 2048
    -gpu "$gpu" -no-window -no-audio -no-snapshot -camera-back none -camera-front none)
if [[ "$mode" == --i2p-dns ]]; then
    mkdir -m 700 "$run_dir/android-tmp"
    mkfifo -m 600 "$run_dir/dns-send.pipe"
    python3 scripts/i2p-dns-send-observer.py "$run_dir/dns-sends.jsonl" \
        < "$run_dir/dns-send.pipe" > "$run_dir/dns-observer.log" 2>&1 &
    dns_observer_pid=$!
    ANDROID_TMP="$run_dir/android-tmp" strace --seccomp-bpf -f -I 1 --kill-on-exit -ttt -s 192 -xx \
        -e trace=sendto -o "$run_dir/dns-send.pipe" \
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

if [[ "$mode" == --i2p-dns ]]; then
    timeout 5 "$adb" -s "$serial" shell dumpsys connectivity > "$run_dir/i2p-dns-network-before.txt"
fi
echo "Phase 3: connected tests ($mode); emulator stops on completion or failure."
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
if [[ "$mode" == --live-delivery ]]; then
    live_nonce=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
    python3 scripts/live-transfer-peer.py --nonce "$live_nonce" --adb "$adb" --serial "$serial" --peer "$run_dir/live-peer" --output "$run_dir/live-peer-results" > "$run_dir/live-peer.log" 2>&1 &
    live_peer_pid=$!
fi
test_args=()
if [[ -n "$focused_class" ]]; then
    test_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$focused_class")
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
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest' "-Pandroid.testInstrumentationRunnerArguments.purlLiveNonce=$live_nonce")
elif [[ "$mode" == --owned-storage ]]; then
    test_args+=('-Pandroid.testInstrumentationRunnerArguments.class=crypto.crab.app.purl.model.OwnedStoragePrerequisiteTest'
                '-Pandroid.testInstrumentationRunnerArguments.purlOwnedStorageDiagnostic=true')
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
if [[ "$mode" == --full || "$mode" == --i2p-browsing || "$mode" == --i2p-owned-tls ]]; then device_timeout=15m; fi
if [[ "$mode" == --i2p-lifetime || "$mode" == --i2p-adverse || "$mode" == --i2p-dns || "$mode" == --i2p-first-use || "$mode" == --i2p-shared-owners || "$mode" == --i2p-write-fault || "$mode" == --i2p-parent-loss || "$mode" == --i2p-byte-fence ]]; then device_timeout=20m; fi
if [[ "$mode" == --live-delivery ]]; then device_timeout=25m; fi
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
python3 - "$module/build/outputs/androidTest-results/connected/${variant,,}" "$mode" "$results_started_ns" "$focused_class" <<'PY'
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
    if (sys.argv[4] or sys.argv[2] in ('--live-delivery', '--i2p-byte-fence', '--i2p-write-fault', '--i2p-first-use', '--i2p-shared-owners', '--i2p-dns', '--i2p-adverse', '--i2p-lifetime', '--i2p-owned-tls', '--i2p-browsing', '--hidden-routes', '--i2p-feasibility', '--i2p-local-startup', '--i2p-process-stop', '--onion-classifier', '--scanner-isolation', '--owned-storage')) and report.stat().st_mtime_ns < int(sys.argv[3]):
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
    expected_class = 'crypto.crab.app.purl.ui.web.LiveDeliveryDeviceTest'
    if classes != {expected_class} or tests != 6 or len(cases) != 6 or any(case.find(tag) is not None for case in cases for tag in ('failure','error','skipped')):
        raise SystemExit('ERROR: Exact live-delivery functional matrix did not pass.')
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
