# Independent implementation review: P-058 / P-059

**Verdict: BLOCKED.** The inspected implementation addresses the demonstrated host failures without changing trust, storage, route or consent ownership. I found no concrete changed-code defect requiring rework. Approval remains blocked by the explicitly retained Android keyboard/TalkBack and frame/input validation, which the SDK36 host evidence does not close.

## Review identity and scope

- Reviewer run: `/root/p058_p059_fix_review`; fresh-context `gpt-6-astra`, high reasoning effort.
- Base/HEAD: `9e708f1e149b233f07c72d10abd1e300376e96c0`.
- Reviewed uncommitted diff SHA-256: `ece41309e3ea7ebe0f3e6d9f6fce8b641801118d96db4e7c443152d3b74e4bbc`.
- Source-manifest SHA-256: `b9d20f94a28312aceebb1b933d8185995bcc3a92eed5c419dd94d51cb1f4a542`.
- The current diff matches `review.diff` and the recorded identity. All 1,363 source-manifest entries match the worktree. New investigation/implementation documents were read explicitly.
- Read the shared guide, reviewer procedure/workflow, both tickets, relevant architecture and SPEC B-12/B-13/U-3, complete changed production/test/resource/documentation content, surrounding presentation/Activity code and the validation records.
- Review actions were read-only except this requested report. No Gradle rerun, device/network test, project edit, staging or Git mutation was performed.

## Required finding

### V1 — Required runtime validation remains open (validation blocker; no established production defect)

Evidence: `docs/verification/P-058-P-059-investigation/findings.md:110` explicitly retains actual keyboard/TalkBack traversal as implementation validation. `implementation.md:61` records the replacement host actions, and `implementation.md:71` correctly states that they do not establish physical TalkBack or keyboard gestures. `docs/process/workflow.md:142` requires an unavailable required device check to remain open.

The changed Names path is directly reachable after Add/Replace/Delete review creation: `app/src/main/java/crypto/crab/app/purl/ui/I2pNamesActivity.java:346` positions the candidate during a one-shot pre-draw and then arms reading. Its regression helper at `app/src/appearanceHostTest/java/crypto/crab/app/purl/ui/ActualI2pNamesHostTest.java:166` manually measures/layouts and dispatches pre-draw eight times. That is a meaningful causal regression, but does not observe the real ViewRoot/IME/input/accessibility sequence. The I2P scenes similarly inflate production layouts and call presenters under a synthetic host rather than running the actual viewer/controller integration.

The missing outcome is source-matched runtime evidence that the user can read and act through the changed presentation on Android. It would be wrong to mark that acceptance complete from the host results; the current documentation does not make that false claim.

Counterexamples checked: the six host navigation combinations do exercise Android Page Down and accessibility scroll actions, and the broad layout matrices cover both skins, locales and large text. They are stronger than geometry alone, but still do not run an installed accessibility service or genuine Android window/IME traversal. The existing historical UI checks predate this changed sequencing and do not close this fix's gate.

Repeatable closure checks, using the guarded local runner and disposable synthetic local data, without router startup or network traffic:

1. On the supported API30 and current-Android cells, reproduce a Zorro Replace review from a settled scrolled editor with the keyboard involved. Observe the first actual frame: inherited/editor navigation must not enable Accept. Scroll through the mapping using touch, keyboard and installed TalkBack; Accept becomes available, remains available on scroll-back for that candidate, and resets for a different candidate. Cancel stays reachable and writes nothing. Check short/large-text layout and recreation, with Clear's inline review as the adjacent control.
2. Exercise the changed I2P presentation with offline controlled states on Android, both skins and large/compact text: waiting guidance remains fully reachable; an actual specific refusal/terminal cause has its specific lead visible with Details closed; short action words remain whole and actionable; warnings and cancellation remain accessible through keyboard/TalkBack. This requires presentation/input evidence, not a real router, live page or network claim.
3. Record exact source/artifact, runtime/profile, steps and observed outcomes, including limitations. Return the evidence to this review; any executable correction needs re-review. If a cell or input mechanism is unavailable, retain the explicit blocked gate.

## Code and evidence assessment

- Names fences queued navigation by an epoch and exact confirmation object, suppresses read latching during initial placement, waits again after dock-induced layout, and retains the existing exact-candidate acceptance and storage checks. Stale Edit callbacks, scroll-back and new-candidate reset have discriminating regressions. No automatic acceptance or write was introduced.
- The waiting-only I2P assertion correction is bounded. Specific owner explanations are separately tagged and promoted rather than being covered by the generic-guidance exemption. The cause regression checks a complete first sentence in the notices viewport and verifies the rest remains reachable. The unprioritized negative control and reversible/idempotent ordering check are useful falsifiers.
- View reordering retains the original views, text, listeners and controller-derived enabled flags. The dense action sizing uses whole-word measurement and existing font sizing. Start/Stop dialog titles retain context; four-language action resources and connected Load references stay scoped. No SPEC content, router owner, consent, storage, clipboard or networking policy changed.
- Inspected successful JUnit/command records for `reason-both-skins`, `names-core-final`, `state-adjacent-final`, `final-copy-build` and `names-navigation-final`; their reported selected methods pass. Earlier Names/dialog method passes are recorded inside `targeted-corrected`, whose overall run correctly remains failed because its two I2P methods failed. `passing-methods.json` separates those method results.
- The final build/lint/test-source record reports success. The interrupted `final-validation` run is not a completed test result and was not counted as one. Read-only `git diff --check` passed during review.

No separate code-rework finding is established. No new broad routing, native-controller, network, all-device or C01 test campaign is required by this bounded presentation review. C01 remains deferred. Optional further host state-transition/scroll-position coverage may be useful, but it does not replace V1.

Disposition: keep both tickets in review; do not record implementation APPROVE or completion until V1 has been closed and independently checked. This BLOCKED verdict is a missing-validation outcome, not a substantive rejection of the chosen fix.
