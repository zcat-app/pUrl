# P-054 final UI follow-ups — 2026-11-01

Scope: the user-reported Zorro Why glyph, obsolete Guide and long About licence
scroll. C01 remains deferred. No network testing or product SPEC changes.
Evidence below is rooted at `.scratch/p054-final-polish-20261101/` in the canonical
pURL directory; application changes are in the P-054 topic worktree.

## Implemented behavior

- Zorro's Why artwork now occupies the same24dp drawing viewport as Clear;
  its48dp touch target and existing explanation action remain.
- Both About Notices dialogs keep Close outside the scrolling licence text.
  Complete offline notices and per-licence expand/collapse remain available.
- The Guide explains current cleaning, Direct/Tor/I2P, trusted names,
  scripts/forms, request inspection/debugging, archives, Library, bookmark
  transfer and existing live-delivery limits in all four languages. The three
  obsolete app-image groups are replaced by inert themed localized examples.
  Android-owned context/share illustrations remain explicitly identified.
  Existing Clear3/Zorro4 pages and prior useful topics remain.
- Zorro-authored introductions use speech panels with a tail-free compact
  variant. A review-discovered stale resolved start margin was reproduced and
  corrected; the layout now re-resolves margins when changing orientation.
  Typography and available controls were not reduced.

## Evidence and qualifications

`source-hashes.json`, `changed-file-hashes.json`, `scope.json` and `change.patch`
identify the current979-file production tree and37-file bounded patch.
`*.reviewed` preserves the source identity of the initial independent review.
`review-correction-delta.json` records the later single production-helper change.

- `host-final-results`: six Guide checks pass, including280 responsive page
  states, pager behavior, copy/localization, retained headings, recreation and
  speech-panel asset/padding restoration. `host-final.log` records lint success.
- `host-final-coherent-results`: three About checks and one Why check pass.
- `host-accuracy-results`:24 RequestDebugger model tests pass on unchanged
  model source. This is no claim of real-network debugging verification.
- `device-final-normal` / `device-final-font200`: each isolated no-INTERNET
  Nokia API34 run passed16 locale/skin/mode cases. The Guide traversed all
  pages; About Close stayed fixed at start/middle/end; Why remained24dp/48dp.
  These are callback/geometry observations, not manual-touch claims. They
  precede the final margin correction and retain their original source identity.
- `manual/test.log`: both real About checks passed. The user confirmed Clear's
  Close stayed available and returned to About, and reported the same for
  Zorro. Original device settings were restored and only test-owned APKs removed.
- `host-bubble-before-results`: strengthened test deliberately reproduces the
  review finding: child right572px exceeds parent560px with stale24px start
  margin. It remains a failed observation, not a passing run.
- `host-bubble-fixed-results`: both the full page matrix and transition case
  pass with parent-bound checks; `host-bubble-fixed.log` records lint success.
  Fixed native-host renders are retained in `guide-renders-bubble-fixed`.
  Earlier failed/draft results are preserved and not combined into an all-pass run.

## Independent review and disposition

The final bounded independent verdicts are **APPROVE** for About,
Why and Guide. Each reviewer is a fresh-context Astra (`gpt-6-astra`) at high
reasoning effort: `/root/polish_about_review`, `/root/polish_why_review` and
`/root/polish_guide_review`. Their actual reports retain the earlier BLOCKED and
Guide REWORK history. The current37-file bounded patch SHA-256 is
`393798cc8d201ac61de264bd79e9a854140bc4b5b03b52b541575c1076c85166`.

Current-source actual API30 observation passed one testcase, with all16
locale/design/mode receipts and56 Guide page visits at200% text, including
illustration-parent bounds and complete pager reachability through the short-window
scrolling layout. About's fixed Close and Why's24dp/48dp geometry passed too.
See `api30-disposition.md` and `api30-runner/polish-api30-attempt3-results`.

The runner exit remains1: image retrieval ran after Gradle had uninstalled both
isolated packages, and exact raw font-setting restoration saw1.0 after deleting
an originally absent setting. The passing app XML/receipts are distinguished
from those runner failures; no API30 image gallery or clean aggregate run is
claimed. The read-only disposable guest stopped. Attempt1's launch-permission
failure and attempt2's incorrect fixed-pager test assumption remain recorded.
No production change was made to satisfy that incorrect assumption.

Post-diagnostic ordinary debug/unsigned-release assembly and lint passed.
`ordinary-results` records zero matches against438 diagnostic descriptors and
manifest markers in both actual APKs; all979 production hashes remained unchanged.
The independent reviewers checked those artifacts and accepted the bounded gates.
The current source manifest is retained in
[P-054 final production identity](P-054/final-production-source-hashes.json).

These close the three reported UI follow-ups within the user-authorized offline
scope. C01 remains deferred; online route/live-transfer/network claims remain
outside this verification. No universal AAA/all-device or full TalkBack coverage
claim follows. The reviewed result is integrated by the commit containing the
[local integration record](P-054-local-integration.md); unfinished P-056 work is
retained unchanged in its dedicated branch/worktree.
