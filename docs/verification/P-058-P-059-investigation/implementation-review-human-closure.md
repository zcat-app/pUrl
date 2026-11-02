# Human-evidence closure and final Details delta

**Verdict: BLOCKED.** Names' selected-phone installed-TalkBack gate is now satisfied. No concrete code-rework finding was established in the new Details captions/accessibility metadata. The remaining V1 gate is the final I2P installed-TalkBack observation in both designs, including the changed Details/Hide toggle. This report does not infer that pending human result from UI dumps.

## Identity and scope

Reviewer `/root/p058_p059_fix_review`, continuing the independent Astra/high review. Base `9e708f1e149b233f07c72d10abd1e300376e96c0`; `review-human-closure/review.diff` SHA-256 verified as `5d6e77cf9e085c6619a4976cf6de7cebe8103e41d3854f8e800d019db514680b`. Explicit new-file hashes remain `7343793aae44643ef9640e79adee92984a796ddc6a8d27847b79a3eea5c63c9f` for ViewerStateBar and `4fe16d918d1ceb6fd12e38cd56fee5fea6ed2dbbfcf0a0d33a977bc9cbd428e9` for the native test; live files match.

This was a focused executable/resource delta and evidence reconciliation. No build, device/ADB operation, project edit or Git mutation was performed. Only this report was written. Previous actual review verdicts and failed attempts remain preserved.

## Names human disposition

`phone/final-talkback-clear.json` and `phone/final-talkback-zorro.json` record Nokia/API34, font2, artifact `34025714f0b6acdcffea489642d8bf2b77ca96db710ac25f2e3f6f5811d68dee`. In both designs the user reports the replacement-review heading visible and announced, then clear traversal and successful Cancel back to editing. Both record unchanged accepted-store hash. These observations resolve the previous lost-in-editor human failure for the selected profile, alongside the already passing native reading/reset/recreation/IME/no-write checks. They are qualified selected-device observations, not all-device or universal accessibility evidence.

The subsequent code delta affects WebActivity's Details metadata and four viewer string resources; no Names implementation, layout, mapping data or owner changed. Names evidence therefore remains applicable. `final-hide-artifact-comparison.json` is an earlier resource-only comparison: its claim of identical DEX must not be applied to the latest Java metadata change. The newer `manual-final-details/zip-size-delta.json` explicitly records classes4.dex growing by76 bytes. These facts are compatible only when their artifact stages remain distinct.

## Details code and counterchecks

The four `viewer_network_details_hide` resources become Hide/Skrýt/Ocultar/Скрыть. They retain a concise hide action and the separate complete details title/content. Their use by `ViewerPresentation.detailsAction` also shortens the existing accessibility click-action caption; it does not replace the notice text or add an action.

`WebActivity.java:575–590` derives the toggle's content description from the same current details visibility used for selected state. Expanded uses the hide resource; collapsed uses the existing full Network details name. The equality guard avoids repeatedly setting unchanged metadata. The click listener at434–441 still toggles the original details view and visible label, then synchronizes; the sheet-close path at600–603 forwards through that listener. Network display refresh and Inspect changes also call synchronization. This counterchecks stale-name concerns for both direct toggle and close-button paths. No consent, route acquisition, loading, warning or storage authority is introduced.

The final Clear expanded/collapsed node records confirm the actual result: expanded has visible Hide, accessible Hide and selected=true; collapsed has visible Details, accessible Network details and selected=false. These are node/state observations, not proof of spoken traversal. No concrete defect requiring another implementation change was established.

`manual-final-details` records successful offline isolated assembly and lint for APK SHA-256 `389140de65d1c94bd4a163086fb65e043afc097e5d7c1aaa9e7e0f5c619261cc`. It is not a native rerun. The prior API30/API36 native results retain their earlier exact source scope; the latest narrow caption/name delta is covered by source inspection, current build/lint, actual node checks and the pending targeted human toggle check. No broad native rerun or Cartesian TalkBack matrix is required for this delta.

## Remaining validation

Obtain and independently check final source/artifact-matched Nokia/API34 installed-TalkBack observations for the affected I2P notice/control flow in Clear and Zorro at the recorded200% profile: the specific explanation and complete guidance remain reachable, controls understandable, and Details opens and Hide closes with an accurate spoken action. Retain offline/no-router scope. Record what the user actually traversed and any limitation or failure. C01 remains deferred.

That remaining evidence may be appended for final disposition without another audit if executable source stays unchanged. Until it arrives, overall approval/completion remains blocked.

## Clear I2P observation received

`phone/final-talkback-i2p-clear.json` records the final APK `389140de…`, Nokia/API34/font2. The first response found the notice/control traversal otherwise acceptable but reported returning to the editor on an unidentified closing action. That response remains preserved as unresolved in the partial record; it does not establish which control was activated or a production collapse defect. The explicit retry named the announced **Hide** control, and the user replied, “i needed double tap but yes, stays.” This closes the Clear I2P observation with that qualification retained. `clear-close-control-check.json` additionally records both Hide and Close details retaining the same I2P Activity and restoring the collapsed Network details name; these direct controls support the source assessment without substituting for the user's named retry.

The remaining human gate is now **Zorro I2P** on the final artifact at the selected profile. Overall verdict remains **BLOCKED** pending that record.

## Final overall disposition

**Final verdict: APPROVE.** This supersedes the pending disposition above while preserving its chronology. There are no outstanding concrete code-rework findings or required validation checks for the bounded P-058/P-059 implementation reviewed here. V1 is closed; review03's V2 test-masking defect remains corrected and runtime-verified. Prior BLOCKED/REWORK reports and the original failed attempts remain historical evidence, not current unresolved gates.

Inspected `phone/final-talkback-i2p-zorro.json`: Nokia/API34/font2, final APK `389140de65d1c94bd4a163086fb65e043afc097e5d7c1aaa9e7e0f5c619261cc`. The user answered “yes” to the specific unsupported-URL notice, unavailable Start/Load, Details opening, explicitly announced Hide, clarity/reachability and retaining the I2P screen. The final Zorro expanded/collapsed node records independently match Hide/selected=true and Network details/selected=false. Together with the qualified Clear named-action retry and both Names human records, this completes the agreed selected-phone scope; no every-version TalkBack matrix is needed.

Reverified that the current tracked app diff exactly matches the reviewed human-closure snapshot and both explicit new files retain the hashes above. The stored final APK's computed SHA-256 matches the record. No executable/resource delta occurred after the narrow Details review. The final receipt records personal APK and synthetic accepted-store hashes unchanged, original font1.15 and TalkBack-off restored, other services/volume preserved, and only the verification app stopped. These are supplied restoration observations, not a new reviewer device run.

The acceptance basis is the previously reviewed discriminating host regressions, passing source-matched API30/API36 native methods, final narrow caption/metadata source review plus assembly/lint and actual nodes, and now completed installed-TalkBack observations. The native passes precede the caption/metadata-only Viewer delta; no claim is made that those older native runs executed the final APK. Names evidence remains valid across that isolated Viewer change. This evidence is sufficient for the agreed bounded scope without a further runtime campaign.

The implementation record now states the completed results and correctly distinguishes the two human artifact stages. When recording this final verdict, update its remaining present-tense “being prepared”/“last manual gate”/“independent disposition pending” sentences to historical wording or the final status; this is closeout bookkeeping, not an unresolved behavioral gate. Preserve the explicit failure and artifact qualifications.

C01 remains deferred. This approval grants no network/privacy-containment, universal accessibility/all-device, renewed app-wide-audit, release or integration claim. No network tests, build, ADB/device operation, project edit or Git mutation were performed by this reviewer. Integration remains a separate authorized step outside this review.
