# Independent re-review: P-058 / P-059 focus and bounded draft fields

**Verdict: REWORK.** The reviewed native test closes the keyboard before the transition it now claims to verify, so it cannot establish app-driven IME dismissal. Correct that test precondition and supply the pending runtime evidence. I found no additional concrete production-code defect in the new input-focus, accessibility-focus or bounded-field implementation. V1 remains open; the failed installed-TalkBack observation and failed focus-only retry must not be treated as fixed from host tests or preparatory keyboard closure.

## Identity and actions

- Reviewer: `/root/p058_p059_fix_review`, continuing the same independent `gpt-6-astra` / high review.
- Base: `9e708f1e149b233f07c72d10abd1e300376e96c0`.
- Reviewed diff: `76ddbee06df88b3d088bea39ee3c3c8d128d37281d8c8d87ba1a121c1a4d5a98`.
- Explicit new `ViewerStateBar.java`: `7343793aae44643ef9640e79adee92984a796ddc6a8d27847b79a3eea5c63c9f` (unchanged from review02).
- Explicit new native test: `ba02f138312329c00ea2430b8f54781be98a557921fc24611da4af631e45bff7`.
- Verified the saved diff and new-file hashes. The tracked worktree diff matches this snapshot. During review the implementer began correcting the untracked native test; this report refers to the immutable `review-03/I2pPresentationDeviceTest.java` supplied above, not an implicit approval of later edits.
- Read the relevant delta, surrounding Names owners/layout logic, all four qualified Names layouts, new host/native assertions, negative controls, build/host records and phone observations. No build, ADB/device operation, source edit or Git mutation was performed by the reviewer. Only this report was written.

## V2 — P2: Preserve the open-IME precondition when testing app dismissal

**File/line:** `app/src/androidTest/java/crypto/crab/app/purl/i2p/I2pPresentationDeviceTest.java:92` in the review03 snapshot (same line in the supplied snapshot copy).

The method positively shows the real IME, but then performs `closeSoftKeyboard(), scrollTo(), click()` on Replace. Its new assertion at line94 checks the review heading and that IME visibility is false. The harness has already supplied that last outcome before production review entry. Thus a successful run can report the desired postcondition without exercising the newly added application dismissal at `I2pNamesActivity.java:491`. This is consequential here: the preceding phone failures involved remaining in the editing viewport with the IME still present.

**Expected:** activate the actual Replace action with the IME positively observed open immediately beforehand; then observe the new heading/input focus, its visible position and IME closure without any intervening test-issued Back or keyboard-dismiss action. Retain the original gate, cancellation and identity assertions.

**Counterexamples checked:** the earlier “Real IME shown” assertion does not rescue the test because explicit closure occurs afterward. The API34 ordinary-touch walk's heading and no-write evidence is useful, but the implementer confirmed that its helper also issued Back before Replace; it therefore is not independent dismissal proof. The host focus test does not model an actual IME and correctly makes no such claim. No current production failure is inferred solely from this gap.

**Repeatable verification:** remove the preparatory dismissal from the native method (or add a separate open-IME case), reach the real Replace control while preserving the keyboard, assert positive open IME immediately before activation, then require the existing post-review heading/focus/closed-IME conditions on the selected API30/API36 cells. Apply the same precondition to the selected-phone control. Record the exact source/artifact and keep any earlier keyboard-preclosed passes qualified.

**Disposition:** accepted by the implementer during review; correction is underway. It is not marked resolved in this snapshot. Review the corrected test/source and actual outcomes before closing it.

## Production delta assessment

- `I2pNamesActivity.bindReview` now assigns input focus to the new review heading and requests IME hiding before the epoch-scoped layout/positioning sequence. The settled pre-draw also transfers accessibility focus when touch exploration is active. This occurs for an explicit new candidate rather than repeatedly on ordinary renders. The candidate, draft-version, acceptance and storage-owner guards remain unchanged.
- All four phone/wide Clear/Zorro layouts cap only the editable views: name at three lines, Destination/provenance at five, with vertical scrollbars. The layout listener lowers those visible caps according to viewport height, bounded below at two lines. It changes no input value, max-length admission, accepted mapping, provenance or full review identity. Setters are conditional, and the viewport-driven line count is stable for a fixed viewport/paint.
- The full review remains uncapped. The new host test retains exact long values and exercises caret access to their end. This is useful retained-value evidence, not a substitute for actual editing/navigation or installed-TalkBack observation.
- Checked the host assertion correction against local SDK36 `TextView.getDesiredHeight`: capped DynamicLayout height uses `getLineTop(maximum)` plus compound padding. Using that boundary avoids rejecting font padding while retaining a real five-line bound. Checking the heading's actual `isFocused()` flag is appropriate for the manually measured host; final device visibility/focus remains independently required.
- `bounded-review-final-host` reports all five selected methods passing, including the original race, new focus and bounded-value cases, intermediate/short windows and reversible wide-column behavior. The original two failing controls remain preserved. `manual-bounded-review` records successful debug assembly, native-test compilation and lint for its isolated package; this is not runtime verification.

## Retained V1 evidence gate

The user's installed-TalkBack Clear/font2 observation is a failed usability check: review entry appeared to remain on editing content and the user scrolled because they were lost. The focus-only phone retry also failed. The ordinary-touch control independently established an incorrect initial review viewport. Preserve all three records and their source qualifications.

The later `walk-clear-2.0` observation establishes a visible, input-focused review heading and Cancel/no-write behavior under its actual preparatory sequence. It does **not** establish app-driven IME dismissal or installed-TalkBack success. Complete the corrected open-IME native/phone checks, the remaining bounded ordinary-touch flows, and the pending installed-TalkBack retry before approval. Final API30/36 results must cover the final source; the I2P paragraph/Down and shared presentation gates from review02 remain as previously scoped.

No new broad campaign or every-version TalkBack matrix is requested. The review02 scope clarification remains valid: native API30/36 input/frame evidence plus selected Nokia API34 installed-TalkBack evidence in both skins can close V1, with actual profiles and limitations recorded. Keep the tickets in review and do not claim implementation acceptance or integration from this report.

## V2 correction verification (original REWORK preserved)

The targeted source correction is verified. `review-03-correction/I2pPresentationDeviceTest.java` has SHA-256 `cd304b68d4f6f061c9ec395f713a73556c92e450afb2df42831e78dc988250ad`, matching its recorded identity and the live source when checked. The only delta from the reviewed native-test snapshot removes the preparatory `closeSoftKeyboard()`, scrolls to the real Replace control, positively asserts current WindowInsets IME visibility, then clicks. The existing post-action wait still requires the complete visible, input-focused review heading and IME hidden. No test-issued keyboard dismissal occurs between those positive and negative observations. **V2's source-level masking defect is resolved.**

`corrected-ime-test-compilation` records successful offline Android-test Java compilation (exit 0); it explicitly records no test execution or device actions. This supports compilation only. Actual final API30/API36 execution remains pending and still prevents implementation approval under V1.

The read-only phone-helper inspection confirms a positive `mInputShown=true` check immediately before the Replace tap and `mInputShown=false` afterward, alongside heading/focus and unchanged accepted-byte checks. The current `phone/walk-zorro-1.0/result.json` records a completed ordinary-touch pass for the verified Zorro design at normal text, including the corrected IME sequence and Replace/Add/Delete cancellation. This is selected-phone ordinary-touch evidence, not installed-TalkBack evidence or an API30/API36 substitute. The setup now checks saved appearance and actual design-specific hierarchy after ending only the isolated test session. `phone/walk-zorro-1.0/invalid-setup` remains excluded because that earlier attempt was actually pinned Clear. Earlier helper-preclosed Clear runs remain excluded from app-dismissal proof.

Disposition: no further source correction is requested for V2. Preserve this report's original REWORK verdict/history; overall approval remains blocked pending the final native checks and installed-TalkBack retry. This targeted correction verification is not a new broad review or implementation APPROVE. No build, ADB/device action or project/Git mutation was performed by the reviewer.
