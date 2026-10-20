# P-053 proposal evaluation — 2026-10-18

- User explicitly requested an Astra subagent evaluation of the suggested amendment.
- Agent run: `/root/p053_proposal_evaluation`.
- Actual runtime: `gpt-6-astra`, reasoning effort `high`, `fork_turns: none`.
- Base: `b28a1c33e07b4569752765784c8054c2487751c1`.
- Proposal SHA256: `c7f850583504ae75ab86889c3e40a69bd20cfa01d319678dc316f255208b1c7f`.
- Ticket input SHA256: `00bb4b906c8c3759a036c60a175c519f41e3dfbc7db581421bebfbfd6830b489`.
- Existing-work audit SHA256: `e9f6f95318e423f4c3d69cc846f060262f9789a8099e576c12fd8887b0959af9`.
- Actual verdict: **REVISE — proposal only**.
- Read-only source/document inspection; no runtime checks, implementation, spec
  approval, acceptance review or integration. The reviewer changed no files/Git state.

This user-requested evaluation does not introduce an implementation pre-review
gate. The eventual fresh independent implementation acceptance review remains
required and must not be replaced by this proposal evaluation.

Subsequent user decision: labels only, with confirmation before required Tor/I2P
startup. Historical setup, schema2 and configuration restoration were removed.
The exact originally reviewed proposal is preserved in
[the input snapshot](P-053-initial-proposal.md); all proposal line references below
refer to that snapshot. The revised decision and approved limited SPEC amendment
are not covered by this historical verdict. Required actual capture-category
save/reopen checks remain, and Selected-post attribution stays inert under B-10.
The dispositions below describe the state when this verdict was returned.

## Returned assessment and findings

The direction matches the request and preserves the important controls. Two scope
ambiguities should be resolved before this becomes approved contract text.

### P2 — Make evidence recording mandatory and define capture/reopen

Proposal `docs/design/P-053-remembered-opening-setup-proposal.md:38–40` says viewer
saves and app captures “may retain” setup, although the human request requires
recording it when pURL has actual evidence. The concrete persistence plan covers
Realm and Library metadata (`docs/plan/tickets/P-053-i2p-follow-ups.md:179–184`,
`:243–249`), but the current online capture path writes an external/provider
export and sometimes retains a `SavedWebArchives` copy
(`app/src/main/java/crypto/crab/app/purl/ui/web/WebViewExportActivity.java:366–405`).
Library currently enters through Import/Receive, not live capture
(`app/src/main/java/crypto/crab/app/purl/ui/web/PrivateLibraryActivity.java:257–259`).

Counterexample checked: save a Web page viewed through Tor using the existing MHT
action, close the viewer, then reopen that locally retained capture. Implementing
only Library metadata—or treating every later import as unknown—can lose actual
capture evidence while satisfying the proposal's permissive wording.

Suggested correction: require admitted viewer saves/captures to record observed
setup. State which saved-page paths retain local evidence, how reopening associates
it with exact immutable bytes, and what exported/re-imported copies show when no
trustworthy local association exists. Preserve external bytes and transfer formats;
do not silently Keep or migrate exports into Library. Add the exact save/close/
reopen workflow to acceptance. Distinguish forbidden automatic backfilling from
an explicit later save/update using newly observed viewer evidence.

Disposition: open; proposal has not been amended after evaluation.

### P2 — Resolve Selected-post source-action coverage

The proposal applies to “saved pages” and supported imported/received attribution
without defining whether Selected posts are included (proposal lines31–32,
62–67,117–118). Its amendment list omits B-10 (line18). SPEC B-10 explicitly makes
Selected-post source metadata inert plain text and requires native preview without
linkification, external intents or network clients (`docs/SPEC.md:524–539`,
`:571–581`). Current Selected-post review displays metadata without a source action
(`PrivateLibraryActivity.java:266–271`); Raw pages have a separate renderer/child
flow (`:385–438`).

Counterexample checked: Receive and Keep a valid Selected-post package with a
source URL. A generic saved-pages-with-source implementation could add online
source opening without amending B-10; silently excluding it leaves coverage unclear.

Suggested correction: define content classes explicitly. The narrow preservation
option applies source visits to ordinary archive snapshots and Raw saved pages,
keeping Selected-post attribution inert under B-10. If Selected-post visits are
intended, present a specific B-10 amendment for the separate native action,
confirmation and ownership, preserving metadata bounds and wire format. Badges
alone need not turn metadata into an active reference.

Disposition: open product-scope clarification; proposal has not been amended after
evaluation. Recommended preservation option is not recorded as user approval.

## Parts the reviewer found sound

- Actual-host badges stay separate from selected route, provenance, naming trust
  and readiness.
- Unknown/manual/declared/observed states are distinct; transfers do not silently
  acquire new fields.
- Fresh capability/naming/readiness and applicable consent remain required. No
  persisted leases, global preference mutation, fallback, replay or network merely
  from listing is authorized.
- The explicit source action's override of B-4's frozen child preference is
  identified for approval; ordinary Links retain their existing rule.
- Independent debugger resource/acknowledgement, positive-controlled DNS and
  actual compatibility gates remain intact. P-046 is not claimed to prove them.

Necessary approval concerns the revised product contract: local metadata/schema
changes, source-action route selection and clarified saved-content coverage.
Already-authorized debugger/archive/DNS/compatibility investigation and routine
implementation choices need no additional permission gate. All implementation,
functional verification, independent acceptance review and integration remain open.
