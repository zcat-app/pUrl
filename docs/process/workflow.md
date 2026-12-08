# Development workflow

Use this lightweight loop for selected improvements:

`proposal → triage → reproduce/investigate → acceptance + implementation analysis/plan → implement → verify → independent review → merge → done`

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
2. Define observable acceptance, out-of-scope behavior and dependencies. Before coding,
   write the implementation analysis and plan below in the ticket and summarize it to
   the user. Keep ordinary analysis in the ticket; link shared design notes for larger
   changes. Expected files are planning information, not a numeric budget gate.
3. Resolve product choices that affect the contract before implementing them.
   Once work is authorized, routine implementation and verification proceed without
   per-step confirmation. Drafting a proposal alone does not select it for execution.

## Implementation analysis and plan

For substantive work, establish the following before implementation. Scale the detail
to the change; a list of files to edit or commands to run is not sufficient analysis.

- **Domain and current behavior:** trace the relevant user action through the owning
  components. Identify affected states/transitions, data and resource ownership,
  lifecycle, thread/lock boundaries, and external dependencies where applicable.
- **Diagnosis and uncertainty:** separate observed facts from hypotheses. Explain the
  causal chain, including whether the symptom originates in a caller, ownership or
  synchronization decision rather than the lower-level component showing the failure.
  Name the evidence that would disprove the diagnosis. Investigate material unknowns
  before building a fix around them.
- **Options and choice:** compare plausible approaches, including correcting the
  original control flow or ownership instead of adding compensating behavior below it.
  State why the chosen approach addresses the cause and what tradeoffs it introduces.
- **What can break:** identify preserved contracts, adjacent behaviors, failure paths,
  user-visible claims and applicable privacy/data controls. Make assumptions explicit.
- **Coverage before coding:** for each changed behavior and each existing contract
  at risk, identify the real entry point, its owner, the expected result and the
  check that will observe it. For stateful changes, cover the relevant orderings
  around asynchronous updates, repeated recreation, cancellation or user actions
  that supersede pending work, and failure recovery. Include adjacent callers that
  share the changed owner. Choose the cases that distinguish outcomes and leave
  cases with the same behavior grouped.
- **Implementation and tests:** give ordered steps, identify the existing checks
  affected by the change, and name the required host and runtime runs. Choose a
  focused check that distinguishes the proposed cause from competing causes. Use
  real user entry points where behavior depends on touch, keyboard or accessibility.

Share the diagnosis, chosen approach, main risks and validation sequence before coding
so the user can see and steer the plan. This is not an additional approval gate for
already authorized work. Update the plan when evidence changes the diagnosis; do not
retrofit it merely to justify an implementation already chosen. Before submission,
make a brief correction check; do not add a separate pre-review agent.

## Implementation and review

Prefer one focused ticket branch and one squashed commit on the integration branch.
Local checkpoint commits are fine. Preserve unrelated edits and staging; use an
isolated worktree when useful. Establish a reviewed initial commit before applying
a branch-based workflow to a repository with no history. Do not automatically commit
the existing staged tree as part of process setup.

Keep changes traceable to acceptance, preserve controls on replaced paths, and add
meaningful regression coverage. Fixing an implementation must not weaken a test to
hide a failure; legitimate changed expectations follow the agreed behavior.

### Collect verification before submission

Run the planned checks on one candidate and collect all independent results
before starting a correction batch. Use failure-collecting runner options where
available. If a runner stops on the first failure, run the remaining independent
checks separately. Preserve device serialization and resource, health and cleanup
guards. For example, stop a cell when the guest loses input ownership, record
which checks are blocked, and continue independent cells on healthy guests.

Group reproducible failures by cause and distinguish product defects, test defects
and environment failures. Fix the verified in-scope issues together. Re-run the
affected checks and finish any missing required checks. Reuse passing results when
the tested artifact and environment match, or explain from the relevant inputs and
dependencies why the correction leaves those results applicable. Repeat a larger
suite when a shared change invalidates its evidence or acceptance requires it.

Before independent review, the implementer briefly reconciles the actual candidate
diff with the plan and the results with the coverage recorded before coding. Check
for missed paths, callers, transitions and failure cases. Update the plan and close
new gaps before submitting. Every required check must have passing evidence for
the candidate. Report a missing gate when the evidence is unavailable. Do not start
a separate pre-review agent. Obtain the required UI preview approval before review.
An explicitly authorized diagnostic review may investigate a known blocker. Record
its limited scope and keep the approval gate pending.

### Complete the independent review

Review the full diff against acceptance, cited spec, test adequacy, and privacy
boundaries. Substantive changes should receive an independent human or fresh-context
review; record its actual result. The agent reviewer uses **Astra 6.2 (`gpt-6.2-astra`),
high reasoning effort, and fresh context**. Follow the
[reviewer procedure and prompt](reviewer-prompt.md); pass the model and effort
explicitly when spawning it, without inherited conversation history. If that model
is unavailable, report the missing gate rather than silently substituting another
model. A self-review is not independent review. Use an
adversarial lens on Tor, networking, imported content, logging, and saved-data changes;
an additional broad privacy review is useful before release. Findings need concrete
reachable evidence and a check of plausible counterexamples. Reviewers independently
check both the complete candidate diff and the behavior coverage. Review each changed
path and trace the affected behavior through its callers, owners and tests. Continue
both checks after finding a blocker and report the actionable findings together.
The same scope applies on re-review. Use prior hashes and evidence to carry forward
verified unchanged work, and check how it interacts with the correction.

If evidence disproves the premise, a privacy/data control would be removed, or the
required behavior changes, report the finding with a recommended resolution. Refine,
split, investigate, defer, or amend the spec as appropriate. Correct routine in-scope
defects together after receiving the complete review report. A round limit never
substitutes for an approval verdict.

## Review limit and reassessment

The default allowance for a ticket is **one independent review and one independent
re-review**. Re-review follows a consolidated correction and verification pass.
Respect a user-specified review scope or named stopping round. If the last
authorized review leaves work unresolved, report the result and preserve the
candidate. Each further round requires the user's explicit authorization for that
round. A general request to resume or finish the ticket leaves the recorded
allowance in place. Preserve the count across sessions and reviewer changes.

After a second or later substantive REWORK on the same ticket, stop correction work and
reassess before asking to continue. Reassess sooner if a finding contradicts the
diagnosis or repeated failures expose the same misunderstanding. Track a completed
verdict separately from a launch, interruption or infrastructure blocker. Diagnose
an interrupted or blocked attempt before retrying. Honor any user pause.

Write a short reassessment in the ticket and summarize it to the user:

1. Restate the original problem, acceptance, diagnosis and planned approach.
2. Combine evidence from all rounds, including failed hypotheses and recurring classes
   of findings. Identify which initial assumptions no longer hold or remain unproven.
3. Trace the cause again across component boundaries. Consider an earlier ownership,
   lock, lifecycle or control-flow mistake before adding another low-level workaround.
4. Compare retaining, simplifying, replacing or removing the accumulated changes.
   Choose a discriminating investigation/test where the options remain uncertain.
5. Record the recommended direction, supporting evidence, revised implementation/test
   plan, and which existing changes remain justified. Preserve the work for comparison;
   do not discard it automatically or defend it because time has already been spent.

Explain which parts of the original approach the evidence still supports. Present
the revised scope, remaining checks and next review cost to the user. Continue
correction work or launch a further reviewer only within the user's decision.
Record the outcome against the revised plan.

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
