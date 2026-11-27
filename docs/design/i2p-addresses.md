# I2P Addresses redesign

## Approved design

On 2026-11-27 the owner accepted the consolidated Clear and Zorro flow apart from the Refresh menu alignment, then confirmed the corrected enabled and disabled menu previews with “ok, approved”. This completes design approval for the address list, Add/Edit, and confirmation and results. All three slices belong on `codex/purl-i2p-addresses` for one integration. The branch starts from the Android monorepo's committed `main` at `d38bcb9`.

The [approved gallery](../../.scratch/i2p-addresses-design/addresses-approval.html) includes 35 states and 700 frames with synthetic addresses. It covers both skins in light and dark, Czech and English, and 100% and 200% text. The [preview manifest](../../.scratch/i2p-addresses-design/addresses-approval/preview-hashes.json) records each frame. The corrected [100% menu](../../.scratch/i2p-addresses-design/addresses-approval-menu-100.png), [200% menu](../../.scratch/i2p-addresses-design/addresses-approval-menu-200.png), and [disabled menu](../../.scratch/i2p-addresses-design/addresses-approval.html#locked-menu) are part of the same approved revision. Only the 32 menu frames changed after the consolidated review. The other 668 match the [earlier manifest](../../.scratch/i2p-addresses-design/addresses-approval/before-menu-centering/preview-hashes.json) byte for byte.

| Approved artifact | SHA-256 |
| --- | --- |
| `addresses-approval.html` | `a9d6406310440ac4b093496acf59036b88bf949568df7c742a0bcef9038c7f72` |
| `addresses-approval/preview-hashes.json` | `3c18800a4019f4a104e2f0077c435f1ca232af2204902c8a61157bfe72c4f7f1` |
| `addresses-approval-menu-100.png` | `d5b96df798bbdbd6f386c6bbd8f068f6d0a90efe68cd9f9a56b4f9e8b217e715` |
| `addresses-approval-menu-200.png` | `14443a9c8c2b86ae827c7547d8c142c1362f6b95b8ab506f630c0c20013c2003` |

## List and selected address

- Use **I2P adresy** for the Czech screen title and **Seznam adres** for the list heading. Put a local search by name or standard b32 above one scrolling address list. Distinguish no search matches, an empty list, first use, and unavailable storage. Keep the trust explanation behind the agreed expandable lead, with Zorro's portrait and speech treatment. While searching, show results above the trust explanation.
- On phones, rows open read-only details. Their chevrons indicate navigation. Back restores the query, list position, and focus to the same row. On wide windows, selecting a row updates the adjacent details pane. Clear keeps its navigation rail and Zorro keeps its masthead and comic styling. When a filter hides the selected record, its details and actions leave the visible pane until another result is selected.
- Details show the exact name, full address, b32, and unverified source note with selectable values. Use **Celá adresa** in Czech, with the character count on details. The standalone screen shows up to nine full-address lines at 100% and seven at 200%. Longer values scroll within the field. **Edit** opens a separate editor. **Delete** opens confirmation for the selected stored address. Clear uses equally weighted outlined commands. In the standalone details, both themes provide the same explanation of the full address, b32, and source note. The owner approved reusing the exact Clear Settings question-mark control and the revised compact Zorro question mark with space above the address. Both have a 48 dp touch target.
- Pull-to-refresh and **Obnovit** in the three-dot menu perform the same manual reread. The menu content stays left-aligned. Its Refresh row and **Zavřít** share both edges. Show an unavailable Refresh row when the existing writer guard blocks it.

## Add and edit

- Give Add/Edit a dedicated screen in both skins. Keep the exact name, full address, and source note, with the existing count and derived b32. Use **Celá adresa** in Czech. The field shows up to nine lines at 100% and seven at 200%, with internal scrolling for longer values and adaptation to available space when the keyboard is open.
- Start the normal editor with the fields. Place **Změny se uloží až po potvrzení.** directly above **Přidat** and **Nahradit** in both skins. Keep **Zrušit** as a centered outlined pill in Clear and a full-width outlined rectangle in Zorro. Use Zorro's contextual error bubble when a change is refused. Preserve the existing invalid and unchanged-draft handling.
- Back or Cancel from the editor keeps the draft. Offer **Continue draft** on the overview when a draft is held. Resuming restores its fields and original target. Starting an action that would replace that draft requires an explicit choice to resume, discard and continue, or cancel.

## Confirmation and results

- **Add** and **Replace** open review of the exact candidate. Replace shows both the old and new identities with all values available. Zorro retains its reading gate and places the hint beside **Přijmout**. Preserve Clear's text-style Cancel in its confirmation and Zorro's outlined confirmation Cancel. A cancellation returns to the screen that opened review. Add and Replace preserve the draft, Delete returns to the selected-address details, and Setup returns to first use.
- **Delete** applies to the exact stored record. First-use **Setup** explicitly confirms creating an empty local list. It is available only for naming storage that is positively uninitialized. Each write requires explicit acceptance through the current naming session.
- While a write is in progress, show **Saving** and retain the original ownership. After a successful save, show **Uloženo.** on the updated overview and automatically reopen the naming session so the next edit is available. Keep the existing distinctions between a stale decision, uncertain outcome, blocked route, unavailable storage, and unconfirmed writer closure. Refresh is a manual reread and never repeats a decision.

[SPEC B-12](../SPEC.md#b-12-embedded-i2p-lifetime-resource-and-naming) and the [P-058/P-059 integration record](../verification/P-058-P-059-local-integration.md) anchor the confirmation, storage, and routing behavior. The existing session owns the exact candidate and the accepted write. Opening these screens leaves router and Visit consent with their existing owners.

## Native implementation handoff

The approved assets are design mockups. Native verification covers both skins and all four shipped locales, normal and 200% text, real keyboard and TalkBack, the first and last entries at the 1,024-entry limit, and the connected confirmation, lifecycle, and recovery paths. Show the resulting native previews for approval before independent review. Verify the full flow together before integration.

Earlier [revision 4](../../.scratch/i2p-addresses-design/index.html), [long-list alternatives](../../.scratch/i2p-addresses-design/long-list-compare.html), and the [November 24 inventory](../../.scratch/i2p-addresses-design/INVENTORY.md#10-owner-decisions-recorded-on-2026-11-24) retain the prior explorations and individual decisions.
