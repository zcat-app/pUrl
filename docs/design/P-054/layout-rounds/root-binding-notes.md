# Root binding follow-up ledger (not a design verdict)

During Sonnet's layout-owned work, root is deliberately not editing the same
presentation files. Before app assembly, reconcile these concrete binding points
with the final Sonnet files; delete entries only after actual correction/checks.

- `PurlActivity` still references `R.id.alert_params`, which is not declared by
  current production resources. The old attention field is unused after the live
  count binding; remove the stale read/field rather than adding an inert fake view.
- The old dynamic row code changes `parameter_name_add` to a generated id. E's new
  ConstraintLayout Flow still references the XML id. Preserve row-local control
  identity or update the Flow with the actual id; no lost/mispositioned action.
- E stamp background/icon/text role must follow actual Kept/Dropped state, not just
  change the word on a permanently kept/check stamp. B live pill tint/icon must
  follow state too. E Keep action must not reuse a state checkmark.
- Refresh counts after per-occurrence Keep/Drop, not only full renderState.
- E `edit_result` must be bound to the actual result edit/focus control.
- Home typed entry must preserve internal/manual provenance, rather than treating
  the URL extra as an external share and finishing the editor after Share.
- New Copy/Save must refuse empty output with the existing visible empty-output
  feedback; copying/exporting must use exact underlying text, never display breaks.
- Restore/reset display labels should use the designed concise label, retaining
  the full existing accessibility action name.
- Continue using original current feature owners/actions, including Detail and
  all consent/route/capture/reader/worker states. Update old UI tests for legitimate
  new view semantics; do not weaken assertions to mask missing capabilities.
