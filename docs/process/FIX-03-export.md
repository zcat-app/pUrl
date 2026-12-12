# FIX-03 · Saved export

The strict writer aborts on the first oversized URL. Filtering after the picker
could change the reviewed records or open a destination without consent.
Keep strict export available and prepare a private candidate in one Realm read
version. Check all fields, including excluded rows, and retain bounded names and
record fingerprints. Require that exact candidate for consent. Editing abandons
it and checks the current record before loading. Keep the existing provider path.

Order and risks
1. Separate URL length from malformed text and all other hard failures.
2. Stage once and reject stale callbacks or an empty remainder.
3. Render a scrollable decision, destination and final counts across both skins.
4. After visual approval, check UTF-8 boundaries, mixed failures, all excluded,
   rotation, edit after mutation, cancellation, stale consent, exact staged bytes,
   close failures, and next export. Inspect all locales and 200% text.

## D-2 note editing

Validating only at Save lets a huge paste enter Android paragraph layout.
A truncating filter would silently lose pasted text, and returning an empty
replacement would delete a selection. Check the complete replacement before
the buffer, paste or IME moves selection or removes composing spans. Preserve
native wrapping. Load stored and restored notes exactly. Let older long drafts
shrink in steps, and enforce the final changed-value limit at Save and the DAO.
Keep import, export and unchanged-value warnings on the original D-3 limits.

After preview approval, exercise exact/multibyte boundaries, malformed text,
selected paste and composing replacement refusal, legacy shortening, recreation,
unchanged metadata saves and D-3 round trips. Capture both themes at normal
and enlarged scale first.
