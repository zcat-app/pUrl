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

## First review corrections

Android's spelling popup restores spans and cursor using the requested size even
when Editable refuses a replacement. Preserve native fitting suggestions and
guard the rejected callback, including changes to selection. Disabling spelling
or accepting then reverting would change behavior and risk losing draft text.
Android 36 TextView.setEditableFactory already calls setText(mText). Verify the
initial Add buffer directly before any explicit setText.

Field hierarchy state duplicates unbounded editor values in the Binder parcel.
Remove duplicate state first, preserve ordinary saved state, then keep oversized
drafts and their edit identity with the retained editor. Never trim input, write
unsaved text to disk or treat missing state as a new save. Keep an unresolved
export edit distinct from an unavailable database. Recheck that neither state
can save, delete, visit or open an unrelated record after rotation.

After native approval, exercise the actual popup, large refused and legacy
drafts through stop and recreation with parcel measurements, mixed export
consent and cancellation through the Activity and provider, and stale Edit
after mutation. Update long URL cases to separate editing from Save. Isolate
optional profiling from the ordinary suite and run focused checks on both APIs.

The ordinary runner excludes both synthetic profiling classes. Select an exact
class on a disposable emulator after the local runner preflight. The runner
supplies only its matching opt-in argument. The note profile loads an existing
long draft through the legacy load path. It does not measure a rejected paste.

```bash
PURL_TEST_CLASS=crypto.crab.app.purl.ui.addressbook.SavedMeasurementTest scripts/test-local.sh --release
PURL_TEST_CLASS=crypto.crab.app.purl.ui.addressbook.SavedNoteProfileTest scripts/test-local.sh --release
```
