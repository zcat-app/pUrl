---
id: P-040
title: Explain cleaning choices and restore bounded editor states
status: done
kind: feature
blocked_by: []
spec_refs: ["../../SPEC.md#c-2-selection-policy", "../../SPEC.md#c-4-cleaning-explanations-and-undo"]
---

# P-040: Explain cleaning choices and restore bounded editor states

## Problem and evidence

Topic 12 was explicitly approved on 2026-10-08; revised proposal SHA-256
`ed8cc1b9b56e7389de813393baf05e2b404ca69fb8b488d14f0214eff8005c63`.
For a YouTube URL with two raw `v` occurrences, only the first is automatically
kept. Explanations must identify that actual rule and later explicit choices,
rather than label dropped items tracking. Accidental edits need local Undo.

## Approach and boundaries

The Activity reparses changed source, mutates ordered selection flags, rebuilds
output and restores source/output/selections from a Bundle. It has no explanation
provenance or predecessor owner. Equality of duplicate parameters cannot identify
ordered occurrences. The shared parser selects the first matching bundled-rule
occurrence. All editing and history ownership remain on the UI thread.

Use an Android-free session holding exact immutable states: source/output, raw
base/fragment, ordered raw occurrences, selections, actual rule/manual provenance,
direct-output warning and field selection endpoints. Determine default reasons
from actual parsed flags and FastCleanEnum, leaving parser/rebuilder unchanged.
Retain a non-View session with AppCompat custom nonconfiguration state. Only the
current draft and provenance enter saved state; a fresh owner restored from a
Bundle has empty history. Never serialize predecessors or retain Views/Activities.

Activity-only stacks complicate lifecycle/watcher testing; persistent stacks
violate session-only history; snapshot reparsing without occurrence/provenance
records loses manual choices and identity. The pure owner centralizes these rules.

Deterministic payload: strings cost four bytes for length plus two per UTF-16 code
unit (null costs four), booleans one, ints four. Count source/output/base/fragment,
direct-output flag, four selection endpoints, occurrence count, and every raw
key/value/location/selection/provenance/rule name. This is a payload bound, not a
heap-overhead claim. At most 20 predecessors and 262144 accounted bytes include the
active field predecessor. Evict whole oldest steps. An oversized predecessor clears
older history with visible feedback; current input is never truncated. Actual field
changes form one step until focus/control/recreation boundary; net no-ops make none.
Undo during an active group restores its starting state. No timers, Redo or reversal
of external actions.

Risks: nested programmatic watchers, manual provenance lost when returning to default,
accidental history serialization, focus/cursor callbacks causing edits, and P-038
scroll/target regression. Suppress render watchers, keep explicit provenance even
when matching default, and leave Tor/outgoing actions outside state restoration.
Preserve both current modes, raw syntax/duplicates/location and P-038 layout.

## Implementation and test plan

1. Apply exactly approved C-4/C-2 text; preserve D-2/D-3.
2. Implement immutable pure states and bounded/grouped history transitions.
3. Wire watchers, focus/control boundaries, accessible explicit Undo, direct-output
   warning and localized per-row reasons in all four locales.
4. Retain owner across recreation and save current draft/provenance only.
5. JVM cases: raw identity and first-rule reason, manual return to default, complete
   Undo, active grouping/no-ops, count/byte edges, oversized interruption, fresh owner.
6. Focused device cases: actual control in both modes, recreation boundary, draft-only
   restoration, all locale reasons and accessible target. Root serializes guarded
   JVM/build/lint/device checks and existing cleaner/accessibility regressions.
7. Brief correction check, freeze source, fresh Astra/high implementation review and
   root local integration. No heavy checks without root slot, commits or push here.

## Acceptance

- [x] Actual per-occurrence rule/manual explanations, location and direct-output warning.
- [x] Exact full-state explicit Undo with approved grouping and bounds.
- [x] Retained recreation history; draft-only restoration has no predecessors.
- [x] Visible oversized interruption without truncating input.
- [x] Four locales and preserved P-038 accessibility/mode behavior.
- [x] Meaningful validation, independent review and local integration recorded.

## Verification

Root's first guarded build compiled debug and normal device tests. JVM: 239 methods,
238 passed and one fixture arithmetic assertion failed. The final oversized-source
subcase originally used 50000 characters: after its output shortened, only source
and raw base remained large (about 200 KiB), correctly below the 256 KiB payload cap.
Corrected that subcase to 70000 characters and explicitly asserted payload above
MAX_PAYLOAD before its unchanged no-Undo assertion. The initial 50000-character
source/base/output test remains valid and unchanged. Production bounds did not change.
Lint was not reached; device checks, corrected JVM rerun and review are pending.
Brief correction also separated background draft saving from actual configuration
recreation: onSaveInstanceState only captures the current draft, while the retained
nonconfiguration callback closes the active field step. The existing focused
recreation test now saves a draft and continues editing before recreation, asserting
one grouped predecessor before the actual recreation boundary and two afterward.
The correction check also found that refreshing Detail on a non-HTTP direct output
could leave its non-HTTP notice after Keep/Drop rebuilt valid HTTP output. That
single tagged notice now refreshes independently, retaining occurrence control
identity/focus; the existing exact-warning Undo device test checks removal and
restoration alongside the direct-output explanation. No parser or routing changed.
Root owns heavy validation. Installed TalkBack speech, real OS process kill and
all-device coverage are not claimed.

## Review and completion

Completed locally at `40c737c`; final evidence and actual independent approval
are recorded below. Earlier pending entries retain the validation history.

### First focused device run and discriminating correction

Root `.scratch/P-040-focused-portrait-1`: exact 18 methods, 16 passed and 2 failed;
239 JVM passed, debug/test assembly passed, lint 0 errors/263 warnings. Fresh XML
2026-10-08T11:36:07; source `c9e5878c740705ade0cdd893da4dd06e35b334cd5fd8887f732c3a25a0f88fa3`.
The oversized test batched several changes to a 50000-character unbroken word,
rendered as both source and output, into one bounded UI action. It exceeded the
unchanged 5-second dispatch limit (~5.1 seconds/305 skipped frames); this is not a
successful responsiveness measurement. Its pure state regressions passed. Text
shaping/layout is a plausible cause, but no main-thread stack proves that diagnosis.
The original giant-word 5-second responsiveness remains unverified/failed.

Use a valid one-occurrence URL with a 72000-character slash-separated raw query
value, asserting exact source/value and payload above 256 KiB. Default output is
short. Separate each real UI action under the same 5-second bound and record stage
timings; retain all interruption, nontruncation and later Undo assertions. This
measures the required visible history interruption without claiming generic huge
unbroken-input performance. No production code or limit changes for these failures.

IME failure occurred only on the final Russian incoming-link profile; seven earlier
locale/mode IME profiles and intervening cleaner tests passed after the giant-input
failure. Logs show initial window Hide at 13:34:55.911, explicit Show at .963, Hide
at .975 and WM_ABORT_SHOW_IME_POST_LAYOUT at 13:34:56.208. The existing readiness
helper observes first measured layout, not completion of the initial window/served
editor sequence. Hypothesis: show raced initial hide. Wait existing bounded quiet
geometry, focus the field, await InputMethodManager.isActive(field), then request
one Show. Keep the 5-second real IME-visible and genuine scroll/target assertions;
log focus/served/window/layout/accepted-show facts. No retry, sleep increase or
production workaround. Root first reruns exactly these two leaf methods to
discriminate, then full 18 and landscape profiles if they settle. An IME failure
on a served, settled editor would disprove this hypothesis and require reassessment.

### Bounded discriminator result

Root `.scratch/P-040-discriminator-1` passed exactly the two previously failed leaf
methods at the unchanged source `3d85587b1bc743d7d5cd0721f241fbbd5911f6741d21f5782c901702357a4016`
and reviewed Tor catalog `8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.
Fresh XML 2026-10-08T11:44:55 follows run start 11:42:16 UTC. Build/test compilation,
239 JVM methods and lint (0 errors/263 warnings) passed. Cleanup completed; recorded
MemoryHigh/Max/OOM events were zero, peak scope memory 4897775616 bytes, minimum
host availability 6475 MiB. Host Intel rendering and the existing admission/caps
were retained.

The actual valid-URL oversized predecessor payload was 288207 bytes. Raw stage
logs measured source setText 1384 ms, Detail 77 ms and replacement 9 ms; exact
source/value, one dropped occurrence, short output, visible interruption and later
Undo assertions passed under the same 5-second individual action deadlines.
This establishes this structured URL case; the earlier unbroken-word batch failure
remains a recorded limitation and no universal large-input performance is claimed.

The actual profile was 411x914 dp, fontScale 2, portrait. All four locales in both
existing modes passed real IME visibility, genuine target drags and existing full
target checks. Each single Show logged accepted=true, served=true, focused=true,
windowFocus=true and layoutRequested=false. In particular Russian incoming-link
Show at 13:44:46.234 succeeded after settled/served focus preparation. This supports
the initial-window Show/Hide race diagnosis without proving a generic IME guarantee.
No retry, larger timeout, assertion relaxation or production workaround was added.

Full 18-method portrait rerun and focused landscape validation remain pending;
independent Astra/high implementation review and local integration remain pending.

### Current verification and brief implementer correction

Root `.scratch/P-040-focused-portrait-2`: all 18 distinct focused methods passed
(6 Undo, 9 existing cleaner, 3 existing accessibility), with fresh XML
2026-10-08T11:49:15 after start 11:45:24 UTC. Executable source remains `3d85587b1bc743d7d5cd0721f241fbbd5911f6741d21f5782c901702357a4016`;
catalog remains the reviewed `8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.
Debug/test build, 239 JVM methods and lint (0 errors/263 warnings) passed.
Actual profile: 720x1600 pixels, 411x914 dp, fontScale 2, portrait. Resource peak
5374263296 bytes, MemoryHigh 99 events, Max/OOM 0, minimum host availability
5800 MiB; Intel rendering, cleanup and settings restoration recorded. This is
passing scoped emulator evidence, with observed memory pressure honestly retained.
Raw oversized stage timings were 2531/13/8 ms, payload still 288207 bytes.

Brief correction checked the full diff against approved C-4/C-2: parser/rebuilder,
D-2/D-3, modes and routing unchanged; ordered raw/null/empty/location identities,
actual first-rule and manual provenance preserved; immutable predecessors include
active grouping within both caps; no-op filtering, whole eviction and interruption
match the plan. Undo rendering suppresses watchers and outgoing/Tor handlers;
background draft saving leaves grouping intact, actual retained recreation closes
it, Bundle restores only current draft/provenance, and normal close clears history.
P-038 stable parameter controls remain intact; only the tagged non-HTTP notice
refreshes independently. No new contradiction or obvious omission was identified.
`git diff --check` passed. This is the implementer's brief correction, not another
independent review.

Landscape validation is currently running: no result or actual profile is claimed
yet. Fresh Astra/high independent implementation review and local integration are
pending. Real OS process kill, installed TalkBack speech, all-device/older-API/night
coverage and universal huge unbroken-input responsiveness remain unclaimed.


### Final validation, independent approval and local completion — 2026-10-08

The final landscape batch `.scratch/P-040-focused-landscape-1` passed exactly all
18 methods (6 Undo, 9 existing cleaner, 3 accessibility). Fresh XML timestamp
2026-10-08T11:57:30 follows supervisor start 11:49:39 UTC. Actual API 36 profile:
1600x720 pixels, 914x411 dp, font scale 2, landscape. Source and catalog were unchanged
before/after and match the portrait batch and frozen review. Build/test compilation,
239 JVM methods and lint (0 errors/263 warnings) passed. Peak scope memory
5034758144 bytes, High/Max/OOM 0, minimum host availability 5619 MiB; owned emulator
stopped, settings restored, Intel rendering and final power auto recorded.

Fresh independent reviewer `/root/cleaning_undo_implementation_review`, explicitly
`gpt-6-astra`/high/fresh context, returned **APPROVE** with no blocking findings or
missing required checks. Actual report: `.scratch/P-040-review-1/actual-verdict.md`.
Base `d532a45`, snapshot `/tmp/purl-astra-ug5t3t2f`, full-patch SHA256
`83b75969e1b35dbc65321e5b69352c0c216f8bb800a48d302a4ddc656a3ee59a`.
Reviewer independently verified 386 snapshot hashes, approved amendment equivalence,
raw exact 18 + 18 device identities/freshness, 239 JVM/lint, actual configurations,
resource/cleanup records and relevant state/lifecycle/counterexample behavior.

Root integrated the reviewed implementation locally at `40c737c`, preserving the
entire tested/reviewed combined app/src tree exactly:
`3d85587b1bc743d7d5cd0721f241fbbd5911f6741d21f5782c901702357a4016`.
SPEC preserves exactly approved D-2/D-3/C-4, SHA256
`1cc4b41c0812e1a23d299ad1fe6a883e7d649da86a46dfc6d9d661173db05735`;
catalog SHA256 `8493ef8d3e7c362135e8431ae5f12738caf96880fa03c0af4daf668085ddf466`.

Final original-checkout assembly `.scratch/P-040-integration-assembly-1` passed
`:app:assembleDebug :app:assembleDebugAndroidTest` at unchanged source/catalog.
Receipt start 12:00:55 / finish 12:01:32 UTC, UID 1000, no emulator or distribution signing.
Peak 1534849024 bytes, High/Max/OOM 0; same 6144 MiB admission and 5/6 GiB caps.
The ordinary test APK's actual class definitions across every DEX contain none of
the optional compatibility/P040 discriminator/cleanup suites. This job verifies
integration assembly only; JVM/device/lint evidence comes from the identical frozen
source above, rather than stale root reports. Final debug APK SHA256
`14d7b73e1decfb684b09b93d4666e928aab4f0aa6facfde5e2fb4b4ede3b0bb8`.

Acceptance and required validation/review/integration are complete. Earlier pending
statements are superseded by this completion. Earlier failures and scoped limits
remain as recorded: no universal huge-word responsiveness, real process-kill,
installed TalkBack, all-device or new privacy claim. No push, release or distribution.
