# Focused verification

Use the [verification register](../../AGENTS.md#verification-register) to decide
what to run. These tools assist that decision. Keep results under an ignored
local directory and use a new output directory for each attempt.

## Select affected checks

From the repository root, run one or both commands.

```sh
python3 scripts/verification_plan.py --base main
python3 scripts/verification_plan.py --behavior archive
```

The first compares a Git tree with tracked and nonignored untracked work.
Choose the actual base commit if already on main. The second explicitly selects
an area. Combine them when the change involves an indirect caller. Supported
areas are settings, archive, transfer and guide. An archive activation includes
Settings landing and navigation, storage recovery, Library, deadlines and both
transfer actions. Inspect the suggested fixtures, including older-writer policy
selection, before accepting results.

The plan reports Java references and named checks, including isolated source
sets. A reference can be incidental. Review the reasons and select the affected
cases. No command runs those tests automatically or enables isolated profiles.
Unmapped paths and missing expected tests yield exit 1. Treat both as manual
coverage gaps. Reflection, resources and transitive dependencies need human
review even when the command succeeds.

Run `python3 scripts/check_transfer_guide.py` for the English Library and
Wormhole instructions. It checks local Markdown links and anchors, selected
resource labels, ordered actions and known obsolete references. Inspect actual
screenshots, translated controls and behavior separately when affected.

## Check UI callers

During implementation, list former and current control IDs, resource names
and labels affected by the change. Search before submission, even when the
test files are outside the diff. For example, run

```sh
python3 scripts/verification_plan.py --control action_reload --control action_reload_command
```

The report lists exact tokens with file and line in non-main Java, Kotlin and
XML sources under `app/src`, including host and isolated fixtures. A missing
token exits 1 for manual inspection. Check generated names, assembled strings,
shared helpers, scripts and removed references in the base separately. A match
does not establish test coverage.

Trace each affected caller through setup, visibility, enabled state, scrolling,
focus, click helpers and final assertions. Record the test and expected outcome
or the reason it is unaffected. Exercise the changed state and a neighboring
control case. For example, a hidden offline action needs an absence check and
a separate check of the underlying refusal if still callable. Retain the online
reachability assertion. A test that stops in setup cannot prove either outcome.

## Queue ordinary focused device checks

Use the [local runner prerequisites](local-testing.md), including exclusive
access to disposable AVDs, and run `scripts/test-local.sh --check` with the
chosen AVD before queuing. Save a JSON array like this in `.scratch/checks.json`.

```json
[
  {"id":"snapshot30","sdk":30,"test":"crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest#rejectedFormatAndAcceptedUnavailableOrUnresolvedIndexesDiffer","requires":[]},
  {"id":"snapshot36","sdk":36,"test":"crypto.crab.app.purl.ui.web.ArchiveSnapshotDeviceTest#rejectedFormatAndAcceptedUnavailableOrUnresolvedIndexesDiffer","requires":[]}
]
```

```sh
python3 scripts/verification_queue.py .scratch/checks.json .scratch/checks-run
```

Each entry selects one ordinary debug method on Purl_P053_API30_ReadOnly or
Purl_P053_API36_ReadOnly. The queue sets PURL_QUEUE_SDK internally. It uses
offline Gradle assembly, explicit ADB installation on the owned guest and
exact single-method instrumentation checks. Record
JVM and lint evidence separately. The normal runner defaults stay unchanged.
Use dedicated profiles for diagnostic, release and live checks.

List earlier IDs in `requires` for true prerequisites. For example, an opt-in
stage must depend on every mandatory default-capacity stage. Order alone does
not express that dependency. Each method gets a new guest and must establish
its own state. The queue cannot pass kept data between guests.

The queue gives child processes an empty stdin. In any approved shell batch,
keep the method list on a separate descriptor, for example
`while IFS= read -r method <&3; do run_method "$method" </dev/null; done 3< "$plan"`.
This isolates the list from ADB and health checks. Compare planned IDs with
actual class and method results, including the final entry. Treat a missing,
duplicate or wrong result as incomplete even if the wrapper exits zero.
After confirmed cleanup, rerun only gaps and invalidated cases. Keep earlier
failures and the evidence for reused passes.

Inspect `results.jsonl`, each ID's log and the linked runner output including
`queue-apks.sha256`. Guest health, dialog focus, assertion and build labels
describe symptoms. Inspect logs to determine cause. A failed prerequisite blocks
its dependents. Independent work continues only after confirmed shutdown and
empty ADB inventory. Interrupted runs, preflight failures and missing cleanup
proof stop dispatch. Any failure or skipped work makes the batch fail.

## Retry the 128 MiB Direct lifecycle

Use [the S5 runner](../../scripts/s5-live-transfer.py) on an authorized, owned,
fresh disposable guest with current ordinary debug and test APKs. Rebuild the
synthetic peer from the current source with the configured local Go SDK.

```sh
root=$PWD
mkdir -p .scratch
(cd liveDeliveryNative/src/main/go &&
 GOTOOLCHAIN=local GOPROXY=off GOSUMDB=off GOENV=off CGO_ENABLED=0 \
 "$ORG_GRADLE_PROJECT_purlGoPath/bin/go" build -mod=vendor -p=1 \
 -o "$root/.scratch/live-peer" "$root/app/src/androidTest/peer/main.go")
```

Use the normal explicit ADB, serial, APK, peer and output arguments listed in
`python3 scripts/s5-live-transfer.py --help`. All S5 profiles check the peer
windows offline and require healthy launcher focus before and after each install
stage. The new `--profile direct-128-retry` uses real public synthetic traffic.
It starts at the 64 MiB default, selects 128 through Settings, receives and keeps
a 128 MiB archive, force-stops, reopens and resends it with digest checks.

Only use that retry when prior boundary, File only and lower sender-limit results
still apply. Link those results and the justification. Otherwise run the full
cases with the correct starting policy. The retry does not qualify 64 MiB,
lowering intake, Tor or any omitted boundary case.
