# Development workflow

Use this lightweight loop for selected improvements:

`proposal → triage → reproduce/investigate → acceptance → implement → verify/review → merge → done`

[AGENTS.md](../../AGENTS.md) owns shared engineering rules;
[SPEC.md](../SPEC.md) owns product commitments. Design notes propose approaches.
Historical handoffs and scratch notes supply leads, not policy or proof.

## Scope and preparation

Use a [ticket](ticket-template.md) for a behavior change, substantive defect repair,
or investigation. Small documentation and mechanical edits can use a focused diff
and appropriate checks without a ticket. Keep process proportional to the work.

1. Read the relevant source and spec. For a defect, reproduce with a failing test,
   runnable probe, or device steps plus observed results. If the cause is uncertain,
   make an investigation ticket with an evidence target. For a feature, define
   examples and acceptance without inventing a defect reproduction.
2. Define observable acceptance, out-of-scope behavior, dependencies, and validation.
   Keep ordinary analysis in the ticket; link shared design notes for larger changes.
   Expected files are planning information, not a numeric budget gate.
3. Resolve product choices that affect the contract before implementing them.
   Once work is authorized, routine implementation and verification proceed without
   per-step confirmation. Drafting a proposal alone does not select it for execution.

## Implementation and review

Prefer one focused ticket branch and one squashed commit on the integration branch.
Local checkpoint commits are fine. Preserve unrelated edits and staging; use an
isolated worktree when useful. Establish a reviewed initial commit before applying
a branch-based workflow to a repository with no history. Do not automatically commit
the existing staged tree as part of process setup.

Keep changes traceable to acceptance, preserve controls on replaced paths, and add
meaningful regression coverage. Fixing an implementation must not weaken a test to
hide a failure; legitimate changed expectations follow the agreed behavior.

Review the full diff against acceptance, cited spec, test adequacy, and privacy
boundaries. Substantive changes should receive an independent human or fresh-context
review; record its actual result. The agent reviewer uses **Astra (`gpt-6-astra`),
high reasoning effort, and fresh context**. Follow the
[reviewer procedure and prompt](reviewer-prompt.md); pass the model and effort
explicitly when spawning it, without inherited conversation history. If that model
is unavailable, report the missing gate rather than silently substituting another
model. A self-review is not independent review. Use an
adversarial lens on Tor, networking, imported content, logging, and saved-data changes;
an additional broad privacy review is useful before release. Findings need concrete
reachable evidence and a check of plausible counterexamples.

If evidence disproves the premise, a privacy/data control would be removed, or the
required behavior changes, report the finding with a recommended resolution. Refine,
split, investigate, defer, or amend the spec as appropriate. Correct routine in-scope
defects directly. Repeated review disagreement needs a clear decision, not an
unbounded loop or automatic acceptance after a fixed number of attempts.

## Verification

| Change | Required evidence |
| --- | --- |
| Documentation only | Read the diff; check links, paths, examples, and consistency |
| Pure parsing/helpers | Meaningful JVM regression cases, including applicable edge/failure cases |
| Java/resources/manifest | Debug assembly and lint for affected Android code |
| Tor/WebView/intent/locale/archive behavior | Relevant device or integration checks in addition to build checks |
| Schema changes | Data-preserving upgrade tests with existing records |
| Privacy routing claims | Controlled traffic observations, including unavailable-Tor/direct-fallback checks |

Use the wrapper commands and JDK guidance in [AGENTS.md](../../AGENTS.md#build-and-validation).
Choose required checks when scoping the ticket. Record environment, commands or
steps, results, and limitations; attach sanitized evidence where useful. A prior
green run applies only to the code and environment it checked. Revalidate affected
behavior after code changes or integration with intervening changes.

If a required device or independent review check is unavailable, leave the ticket
in review with the missing evidence named. Do not mark it done from assembly or the
template tests alone. Publishing, signing, pushing, and releases follow the user's
authorization and are separate from declaring an implementation ready.

## Status and completion

Ticket statuses: `pending`, `in-progress`, `in-review`, `done`, `deferred`, `abandoned`.
Rework returns to `in-progress`. Use `deferred` for work intentionally postponed
with a reason/dependency, and `abandoned` when it is no longer wanted.

`done` means acceptance and required checks passed, review is recorded, documentation
matches the change, and the change is integrated. It does not mean released. A local
finished diff awaiting review or integration remains `in-review`.

Use `P-NNN: <summary>` for ticket commits, `spec:` for pure spec/design changes, and
`process:` for pure workflow/planning changes. Git is the history; do not duplicate
every transition in ticket metadata. Add workflow automation only when repeated
work or a recurring failure justifies it. Default to sequential implementation.
