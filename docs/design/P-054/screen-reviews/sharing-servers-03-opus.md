## 1. Verdict: **REWORK**

This covers SharingServersActivity and its connected UI only, in both skins (B Clear and E Zorro). This is cycle 3 of 3, so the root should stop here and report to the user; no fourth cycle is authorised.

On the images I inspected, cycle 3 closes the cycle-2 typography gap (B1) and the Clear radio placement (N7). The N9 fix is also correct. Two blocking defects remain:

- **R1 (new in this cycle):** a valid long custom address, such as an onion host, cannot wrap and gets clipped. I found this in the source; no current frame shows it.
- **R2 (carried over unnoticed):** the input-length bounds and the related field settings were lost when the layouts were reskinned. An existing device test contradicts the current layouts.

**TARGET NOT MET.**

## 2. What I inspected and the host limits

**Source I read in full:**
- `SharingServersActivity.java` (443 lines) and the new `utils/AddressWrap.java`.
- Both layouts: `sharing_servers_activity.xml` and `e_sharing_servers_activity.xml`.
- The `sharing_*` strings in en, cs, es and ru.
- The `SharingServerConfig` limits and onion admission.
- SPEC §Sharing servers (lines 710–757).
- The original design break rule, `option-e-zorro/tools/ui.py:84-116`.
- The pre-reskin app layout in the main checkout, `app/src/main/res/layout/sharing_servers_activity.xml`, as the app baseline.

**Tests I read:**
- `ActualSharingServersHostTest.java:700-1022`: the N9 test, the read-failure recreation test, the break sweep, the external-bytes and hit-test checks, commands and lifecycle.
- `SharingServersDeviceTest.java:550-620`: the oversize paste test and the port paste test.

**Logs I read myself:**
- `cycle3/logs/final-host-result.xml`: 23 tests, 0 failures, errors or skips. All test names listed.
- `cycle3/renders/metrics.txt`: the break sweep summary (18,225 frames) and the hit-test lines (92/139, 79/127 and so on).

**Root-checked, not re-checked by me:** the 13 source hashes, and the assembly, lint and Android-test compile logs. Nothing was run on a device; the device tests were only compiled.

**Images I opened:**

| Profile / state | Original | Current (`cycle3/renders/actual-sharing-renders/`) |
|---|---|---|
| B phone, custom with error | `b/round-6/sharing_servers__phone-light` | `errors/clear-light-en-phone` |
| B font200 | `b/…__phone-font200-light` | `errors/clear-light-en-font200` |
| B wide | `b/…__tablet-light` | `errors/clear-light-en-wide` |
| E saved, font200 | `e/round-6-light/sharing_servers_saved__phone-font200-light` | `saved/zorro-light-en-font200` |
| E form, font200 | `e/round-6-light/sharing_servers__phone-font200-light` | `official/zorro-light-en-font200` (official mode, so the address block is app content) |
| E saved, wide | `e/round-6-light/sharing_servers_saved__tablet-light` | `saved/zorro-light-en-wide` |
| ru, compact 320 at 200% | no original | `saved/zorro-light-ru-compact320x480-font200-full`, `official/clear-light-ru-compact320x480-font200-full` (downscaled; only overall reachability and order can be judged) |

**Gaps:**
- I did not open any dark frames, es frames, or the pending, load_failed or save_failed images this cycle. For those I rely on the source and the test assertions.
- There are no dialogs, menus or toasts in this Activity or in the originals.
- Nothing host-side can show API 30 text layout, selection-handle precision on a device, TalkBack speech, IME behaviour or the extract editor, real fonts, or insets.

## 3. Feature preservation and earlier findings

**What is preserved:**
- The official/custom radios and their mutual exclusion (`modeChecked`).
- The three explicit fields with per-field localized errors.
- The effective addresses before Save, and the official pair, which stays visible and selectable in every mode.
- Save, with a stated reason whenever it is disabled.
- Restore, behind the same gate, and the pending state when another instance holds the gate.
- Read-failure and save-failure states, which keep the previous atomic record.
- The local notice, shown once.
- The TLS, onion, I2P and no-fallback statements and the operator-visibility Limit.
- Zorro's saved composition with Edit and Restore.
- Insets, locale and `ScreenCapturePolicy`.
- Opening, editing, Save and Restore make no network operation.

**Earlier findings:**
- **B1 (break typography): fixed on the inspected frames.** E saved font200 now breaks as `wss://wormhole.` / `example.org:443/v1` and `transit.example.` / `org:4002`, matching the original. B font200 breaks as `wss://relay.` / `magic-wormhole.io:443/` / `v1`, also matching. The sweep's control run shows that its checker catches the old breaks.
- **Exact bytes: confirmed in the source.** `AddressWrap` only adds spans and never edits `mText`. The external-bytes test (`:944-980`) checks `getText`, copy, share, `getSelectedText` and the accessibility text and selection, over six kinds of range per address view.
- **N7: fixed.** The radio is now centred on the card's block in phone, font200 and wide. Its name comes from its content description; the addresses stay a separate selectable view.
- **N9: fixed, and I checked it myself.** At `:154`, a restored saved composition stays only when `samePair(result, candidate)` holds. The test at `:717-739` has another writer store port 4003; after recreation the form and the kept draft (port 4002) are shown, and nothing is written. Implementer-reported: the same test failed before the fix (`n9-before-fix-result.xml`); I did not open that log.
- **F1:** remains withdrawn; `save()` recomputes the candidate at `:414`. F2, F3, N1, N3 and N4 still hold in the current source.

**Hit-test granularity (nonblocking, a tradeoff for the human to accept):**
- A touch inside a piece snaps to that piece's edge. `metrics.txt` records 92 of 139 characters affected in the official text, and every character of the three Zorro saved values.
- In practice you cannot drag-select a host without its port (`io:443` is one piece), or the host without the `wss://` scheme.
- Copied text is still byte-exact.
- Selectable addresses are not a feature of the baseline app: its layout has no `textIsSelectable`. They are a P-054 addition, so this is not a lost app feature.
- API 30 behaviour is unverified.

**New regressions:** R1 and R2 in §5.

## 4. Original vs current scores (1–5)

The original columns are kept from cycle 1.

| Dimension | B orig | B cur | E form orig | E form cur | E saved orig | E saved cur |
|---|---|---|---|---|---|---|
| Structure / hierarchy | 5 | 5 | 5 | 5 | 5 | 5 |
| Components | 5 | 5 | 5 | 5 | 5 | 5 |
| Spacing | 5 | 5 | 5 | 5 | 5 | 5 |
| Typography | 5 | 5 | 5 | 5 | 5 | 5 |
| Colours | 5 | 5 | 5 | 5 | 5 | 5 |
| Icons | 5 | 5 | 5 | 5 | 5 | 5 |
| State presentation | 5 | 5 | 5 | 5 | 5 | 5 |
| Complete visible / reachable content | 4 | 5 / **≤3‡** | 4 | 5 / **≤3‡** | 4 | 5 / **≤3‡** |
| 48dp targets | 5 | 5* | 5 | 5* | 5 | 5* |

\* Taken from the test's ≥48dp assertions; I did not measure these myself.

‡ The current content score is 5 for the inspected states, which use short official and example hosts. It is at most 3 for a valid long custom address (onion or a long DNS label), which would be clipped (R1). That score is derived from the source; no frame shows it.

**TARGET NOT MET.** There is a blocking content-loss defect (R1) and a lost app feature (R2). Both block PASS regardless of the visual scores.

## 5. Findings

### Blocking

**R1 (new in cycle 3): valid long addresses become unbreakable pieces that overflow and are clipped.**

- **Where:**
  - `AddressWrap.java:37-43,82-89`: each piece is a single `ReplacementSpan` that cannot break.
  - `AddressWrap.java:53`: only non-ASCII tokens skip the pieces.
- **Counterexample:** a custom mailbox `wss://<56-char v3 onion label>.onion/v1`. SPEC lines 743-746 admit onion hosts, and `SharingServerConfig:56-57` accepts them when Tor is on.
  - Its first piece is `wss://<56 chars>.`, 63 monospace characters.
  - At 14sp that is roughly 530dp wide, against roughly 340dp of available width on a 411dp phone, even at 100% text.
  - The line breaker cannot split a replacement span. The piece runs past the line, and `TextView.onDraw` clips at the padding edge.
- **Consequence:** in Clear and Zorro `sharing_effective`, and in Zorro `sharing_saved_mailbox/_host/_relay`, part of the host is invisible. SPEC lines 721-722 and 747-748 require showing every effective address and the actual parsed host. Before cycle 3, the platform broke inside the label and showed every character.
- **Why the original design does not do this:** `ui.py:84-97` inserts zero-width spaces, which add break opportunities without removing the renderer's last-resort break. So the original rule never clips.
- **Why the tests miss it:** the sweep generates no width below the widest piece (`HostTest:922`), and no scene uses a long label. No current image shows this case.
- **Suggestion for Sonnet:**
  - Make pieces depend on the available width: no span, or a per-character fallback, for any piece wider than the line.
  - Re-apply the pieces on size change.
  - Add a test with an onion and a 63-character label at phone and 320@200%, asserting that `getLineWidth` ≤ the available width and that every character is drawn.

**R2: input bounds and related field attributes lost when the layouts were reskinned.**

- **The baseline app:** `pUrl/app/src/main/res/layout/sharing_servers_activity.xml:26-38` sets:
  - `maxLength` 2050 on the mailbox, 257 on the host and 2050 on the port;
  - `imeOptions="flagNoExtractUi"`;
  - `saveEnabled="false"`;
  - `minLines` 2 and `maxLines` 4.
- **The current layouts:** B xml `:28-30` and E xml `:33/41/49` have none of these. No style or code restores them; I searched.
- **What contradicts it:** `SharingServersDeviceTest:557-560,566-569` pastes the maximum plus 10,000 characters and asserts the length is ≤ LIMIT+2 (and ≤ 257 for the host). Against the current layouts this assertion would fail. It was only compiled, never run.
- **Observable consequences:**
  - Pastes of any size now go into the field.
  - Those strings are put into the Activity's saved state at `:171-172`, and also into the EditText's own saved state, because `saveEnabled` is back on. A very large paste risks `TransactionTooLargeException` when the screen stops.
  - In landscape, the IME's fullscreen extract editor can cover the form.
- This predates cycles 1–3; the cycle-1 `before/` layouts already lack it. It is still a silent loss of an app feature.
- **Suggestion for Sonnet:** restore these four attributes in both skins and keep the device test unchanged.

### Nonblocking

- **N10, hit-test granularity:** see §3. Applying pieces only where they are needed (the R1 fix) would also restore precise selection whenever an address fits on its line.
- **N11, ru compact 320@200% prose (no original exists for this profile):** long Russian words break without a hyphen, for example `аутент`/`ифицированные` in the roles help and `Ре`/`дактирование` in Clear's notice. These look forced by the width, but they can be misread. Consider `hyphenationFrequency="normal"` on prose TextViews.
- **N12, unverified risk:** minikin on API 30 may treat replacement-run boundaries differently from SDK 36, so both the break placement and the hit-testing need a device check.
- **N5, N6:** still unverified (focus after Edit, multiline Enter and IME).
- **N8:** the wrap of the "Mailbox host and port" label on phone is acceptable app content.

No dialogs or menus exist in the source or the originals.