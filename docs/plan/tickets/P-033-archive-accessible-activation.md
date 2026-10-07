---
id: P-033
title: Identify actual accessible activation in archive probes
status: done
kind: investigation
blocked_by: []
spec_refs: [../../SPEC.md#b-4-url-and-archive-entry-modes]
design_refs: [../../design/archive-snapshot-policy.md]
---

# P-033: Identify actual accessible activation in archive probes

## Problem and causal analysis

P-032 is independently approved and integrated at `12fcc39`. Its native touch and
keyboard link controls work, but accessibility ACTION_CLICK can return true with no
navigation callback and metadata resembling a prior anchor. These observations do
not distinguish stale test nodes from a provider limitation. Production policy is
unselected; do not compensate for this uncertainty in application code.

The prior harness repeatedly replaces Activities/WebViews, reuses labels, looks up
the active accessibility tree without validating its document identity, and treats
an accepted action separately from actual navigation (correctly reported inconclusive).
Android accessibility has its own node cache. UiAutomation.clearCache is a public
API from level 34; getRootInActiveWindow returns the active window, not a promise of
current document identity. Chromium forwards ACTION_CLICK into its accessibility
implementation and can return true before a navigation result. None proves stale
nodes caused the measured absence. A unique-document/native-control test can falsify
that hypothesis without touching lower-level WebView behavior.

Sources checked 2026-10-07:
- https://developer.android.com/reference/android/app/UiAutomation#clearCache()
- https://developer.android.com/reference/android/app/UiAutomation#getRootInActiveWindow()
- https://chromium.googlesource.com/chromium/src/+/6f2d0cecdb8b0a9c92414e3a8f30f54b6c3ab71e/content/public/android/java/src/org/chromium/content/browser/accessibility/WebContentsAccessibilityImpl.java
  (upstream example, not a verified mapping to the installed provider build).

## Approach, alternatives and risks

Add a separate test-only probe with unique document/action labels, fresh node lookup
and explicit cache clearing on API34+, native Button click-count positive control,
WebView checkbox-state positive control, and recorded navigation callbacks. Keep
scripts off, block native network and refuse HTTP interception/navigation. Use a
reserved .invalid synthetic origin; no production preference or transport changes.
Compare local HTML and real serialized MHT, retain MIME to inspect form/disabled
attributes. Establish document title and focused app window before action. Capture
node class/label/window/bounds/checked state and callback URL/method/gesture/hit node.
A true ACTION_CLICK without state/callback remains inconclusive, not a success claim.

Alternatives: repeat P032 unchanged (adds little evidence); declare accessibility
unsupported (premature); adopt an app-mediated link list (requires format/extraction
and product analysis). Choose one bounded discriminating probe first. If fresh
identity and working controls still cannot produce link navigation, report the
provider/harness boundary and reassess link UX rather than stacking workaround flags.

Risks: stale cache across loads, lifecycle overlap, checks on the wrong window,
node labels losing semantics after serialization, callback absence confused with
network safety. Own and destroy each WebView; preserve files until it closes; restore
UiAutomation configuration; never enable scripts to make the test pass. Use current
runner health guard and GPU/resource profile. No general TalkBack/provider claim.

## Ordered implementation and validation

1. Add one focused test class. Native Button positive establishes action delivery;
   unique document marker plus checkbox observation checks current WebView identity.
2. Measure anchor and GET form activation separately in HTML and saved MHT, including
   unavailable nodes and actual callback records; preserve serialized bytes.
3. One focused guarded class run (assembly/JVM/lint before emulator), inspect XML
   timestamp/counts and raw records. Correct only demonstrated harness defects;
   stop/reassess repeated absence with working controls. Preserve failed evidence.
4. Record conclusion and proposal implications; brief correction check, then fresh
   Astra/high snapshot gate and integrate only APPROVE. No routine pre-review.

## Acceptance

- [x] Current-document action evidence separates native delivery, checkbox state and
  navigation callbacks; missing/unavailable results reported explicitly.
- [x] HTML/MHT comparison includes serialized form evidence and a concrete next
  recommendation without inferring universal isolation or accessibility support.
- [x] Production/SPEC unchanged; bounded cleanup and focused validation reviewed.

## Verification and review

Measurements complete; independent review APPROVE recorded below. Full product suite is unnecessary for this test-only investigation unless
production scope changes. No SPEC amendment is authorized.

### First run and control-lookup correction

local-test-OQjcqUD2: 2 tests / 2 failures, XML2026-10-07T12:58:36Z,
mtime12:58:38.273641Z. Both failed at finding the native positive-control button,
before WebView actions. Admission/final ANR state clean; build succeeded. This is
not archive capability evidence. Source/XML/logs retained in .scratch/P-033-probe-1.
The control reused its mixed-case raw Button text as lookup identity under a
Material theme. Android exposes transformed text to accessibility; this is a
possible mismatch, not device-proven cause. Add an explicit contentDescription
identity to this test-only button and bounded failure-tree diagnostics. Keep the
required observable click counter and unique document checks. Run the focused class
once with this correction; if the control still fails, use its tree evidence rather
than iterating on WebView behavior. No production or resource changes.

### Measurement conclusion

The corrected control probe passed2/0/0/0, local-test-keXQrZZN, XML13:03:13Z,
mtime13:03:14.535651Z. Native actions changed their counters and unique current
WebView nodes were found after clearing cache. Enabled HTML checkbox/link/form
nodes accepted clicks but produced no checkbox state change or navigation callback.
MHT checkbox/form nodes were exposed disabled and refused clicks; the anchor accepted
without navigation. Saved main HTML retained form/button/checkbox without disabled
attributes and omitted the hidden input. See the
[verification report](../../verification/P-033-archive-accessible-activation.md).

This weakens stale-document identity as the explanation and identifies an unresolved
WebView action-delivery/provider/harness boundary. The WebView checkbox positive did
not succeed; do not infer link/form safety or broad accessibility failure. Stop
flag/workaround iteration. Recommend a separately evaluated native Links list over
callback/node-based authorization, with explicit UI/format/parsing consequences;
read-only snapshots without outbound links are the simpler product alternative.
Neither is implemented or authorized by this investigation. Retain exact SPEC gate.

Brief correction check before independent review: XML totals/mtime and source copies
verified; both native positives present; no WebView action success claimed from a
true return; serialized bytes retained and inspected; resource guards unchanged;
no live Gradle/emulator, no production/SPEC edits. No pre-review agent.


### Independent verdict and completion

Fresh-context installed Codex CLI reviewer `gpt-6-astra`, high effort, thread
`01a11679-5cb7-7b92-9eb5-b648c298a89f`, snapshot `/tmp/p033-astra-_tfcoyq3`.
Base `12fcc399eb2ac07a59b17c77731ce82f7a9a144c`; reviewed patch SHA-256
`6c98f838f88899e51ebe6a3969410c7e15ab3e99d30ef2c8c467b82b7f65abce`.
Actual verdict **APPROVE**, no blocking findings or missing required checks for the
bounded investigation. Reviewer verified six action records, retained MIME/HTML,
passing source identity, complete patch, all326 manifest entries and recorded tests.
It explicitly accepted the inconclusive activation result, not a new product policy.

Optional audit clarification: packet source_sha256 is an aggregate over sorted
app/src relative paths, each UTF-8 path + NUL + raw bytes + NUL, not the probe file's
individual digest. Independently recomputed aggregate
`687a81e89518cdf3ad4b3145f4a4adeb1140b3890f7979bb11e2c9f222de4738`;
probe-file digest `cd8202371ee328bb642a996d882be9644431ece4c39325eddbc29bb4da860cc6`.
Clarification retained with evidence and added to future packet generation.

Original files matched the pre-review manifest after review; no executable changes
followed approval. Only verdict/completion records changed. Local integration is a
branch commit then fast-forward main, no push. Raw prompt/events/verdict/evidence:
`.scratch/P-033-review-1`. Further archive product work awaits the selection between
an app-owned Links list investigation and snapshots without outbound links; exact
SPEC approval remains required before behavior changes.
