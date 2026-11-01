# Editor: approved D-2 amendment handoff (SPEC change only)

Date: 2026-10-24. Implementer: Claude Opus 5.5 (medium). This step changes only the specification. No code, tests or layouts were
edited. No build, test, review, agent, Git, promotion, emulator, phone or ADB command was run.

## 1. Approval and scope

- **Approval:** the user said: "I approve the narrow D-2 amendment to keep B and E's original disabled states. Apply it". Root
  relayed this as explicit SPEC approval for the behaviour scope presented in `editor-opus-falsification-and-fixes.md` §2 F1 / §4
  option 1.
- **Wording:** root supplied the precise consequence sentence. The other sentences are the scope sentences proposed in the
  previous stop.
- **What changed:** only the D-2 sentence "Existing action availability is retained." No other SPEC requirement was edited.
- **Product decision F1:** now resolved. The B and E disabled states are kept as originally designed.
- **Independent verdict:** still **REWORK** (`editor-opus-experiment-review.md`). A fresh Opus 5.5 medium verification of the
  Editor and its dialogs is pending.

## 2. Exact diff

Applied identically to both copies of `docs/SPEC.md`:
- isolated: `.scratch/p054-editor-opus-recovered-20261024/docs/SPEC.md`
- canonical: `.scratch/worktrees/p054-selectable-skins/pUrl/docs/SPEC.md`

```diff
@@ -948,8 +948,19 @@
 URL validation requires an HTTP(S) destination with a host; entered URL identity
 is preserved without automatic cleaning or normalization. Save still requires
-a bookmark name; Copy/Visit validate only the URL. Existing action availability
-is retained. Save updates the existing last-save timestamp only on success.
+a bookmark name; Copy/Visit validate only the URL. Existing mode and storage
+action availability is retained, with one presentation exception: while the URL
+is non-empty and rejected by the existing URL validation, Clear (B) disables
+Save, Visit and Copy, and Zorro (E) disables Save while Visit and Copy remain
+actionable and report the validation refusal. These disabled commands could only
+refuse. Field errors and the reason for a disabled command stay readable and
+accessible; Clear's Add-mode reason names only Save. An empty URL keeps the
+press-time required-field errors, and a missing name alone never disables Copy or
+Visit for a valid URL. While a non-empty invalid URL disables Save, name-required
+feedback from a new Save activation may be deferred until the URL is valid and
+Save is activated. Validation, URL identity, atomic storage, draft retention and
+route ownership are unchanged. Save updates the existing last-save timestamp only
+on success.
```

| | sha256 |
|---|---|
| SPEC before (both copies; equals the baseline manifest) | `1ac4680292af44eb45cdd40e8847ac555524bc805738bfa1b6cbb35f63886094` |
| SPEC after (both copies, byte-identical by `cmp`) | `7ec1abf4ad60297887e4acff966777b939418828002b44f8e6d34875addac964` |

Copies of the before/after files and the diff: `.scratch/P-054-editor-falsification/spec-d2/` (`SPEC.before.md`,
`SPEC.after.md`, `d2-amendment.diff`). The diff contains exactly this one hunk.

## 3. Frozen source

Source evidence in `.scratch/P-054-editor-falsification/` stays current. All hash checks below were re-run after the SPEC edit.

- **Test inputs:** `logs/final-sources.sha256` (17 files) — 0 mismatches.
- **Final correction files:** `final-hashes.sha256` (10 files) — 0 mismatches.
- **Build inputs:** `logs/build-sources.sha256` — 0 mismatches.
- **Recovered checkpoint:** `recovery/sha256-after-original-transcript.txt` (14 files) — 7 mismatch. All 7 are files the
  correction intentionally changed: the Activity, the B layout, the 4 `editor_design_strings.xml` files and
  `ActualEditorHostTest`. Each matches its final hash.
- **Canonical worktree vs the 2141-file baseline manifest:** differs only in `docs/SPEC.md` (this amendment) and the 4 intended
  Saved files (`AddressBookActivity`, `AddressRecycleAdapter`, `TopicFlowLayoutManager`, `ActualSavedPopulatedHostTest`).
  No canonical app/test/layout source was touched.

## 4. Evidence on this same source

These are historical checks. Nothing was re-run in this step.

- **Focused host tests, run `final`:** 15/15 pass.
  - `ActualEditorFalsificationHostTest` 6/6 and `ActualEditorHostTest` 9/9.
  - Results: `logs/final-results/*.xml`, log `logs/final-host-test.log`.
  - Renders: `renders-final/` (546 PNG). Facts: `facts-final/`.
- **`:app:assembleDebug :app:lintDebug`:** BUILD SUCCESSFUL, exit 0.
  - Log: `logs/final-assemble-lint.log`; lint SARIF: `logs/final-lint.sarif`.
  - No lint results at error level. No new rule categories in the editor files.
- **The amended behaviour as implemented:** `facts-final/f1-action-matrix.tsv` and `f2-clear-reason.tsv`.
  - B disables Save, Visit and Copy, and E disables only Save, only when the URL is non-empty and invalid.
  - An empty URL leaves Save enabled, so a press reports the required-field errors.
  - A missing name never disables Copy or Visit.
  - B's Add-mode reason names only Save.
  - Disabled commands only ever refuse.
- **Earlier reports kept as-is:**
  - `editor-opus-experiment-review.md` (REWORK)
  - `editor-opus-experiment-implementation.md` (recovered)
  - `editor-opus-falsification-and-fixes.md`

## 5. Limits

- **Not established on the host:**
  - Real Realm commit, CONFLICT and MISSING results.
  - IME, insets, TalkBack speech, secure window and device fonts.
- **Not run:**
  - The device test `BookmarkEditingActivityTest`.
  - The two relabelled cross-Activity host batches (`ActualSavedEditorTransferNamesHostTest`, `ActualViewerDialogsHostTest`).
    They only compiled.
- **Still open from the previous pass:**
  - On compact 200%, the Russian Open-existing button wraps to 5 lines.
  - Shared rail behaviour: after tapping another destination, its radio stays checked in the screen left behind.
- **Not promoted:** no canonical source changed except `docs/SPEC.md`.
- **Next step:** one fresh, read-only Opus 5.5 medium verification of the Editor Activity and its dialogs. Root dispatches it.
