# Independent reviewer

## Required runtime

Use a separate agent with model `gpt-6.2-astra` (Astra 6.2), reasoning effort `high`,
and fresh context. With the collaboration API, set `fork_turns: "none"`,
`model: "gpt-6.2-astra"`, and `reasoning_effort: "high"` on `spawn_agent`.
Other runtimes must provide equivalent explicit settings. This document is a
repository procedure, not an automatically discovered model configuration.

The reviewer reads files independently. It must not implement, stage, commit, or
merge changes. Do not reuse the implementation conversation or the reviewer from
another ticket. Do not substitute a self-review if the required agent is unavailable.

## Input packet

For an approval review, submit after the
[verification checks](workflow.md#collect-verification-before-submission) pass.
Confirm the [review allowance](workflow.md#review-limit-and-reassessment) before
dispatching. For a separately authorized diagnostic review, state the blocked
check and the limited question.

Supply only these concrete inputs, with paths or commit references:

- Repository/worktree path and ticket path (or a bounded review brief for baseline setup).
- Base commit and complete candidate diff or snapshot. List each full
  repository-relative path, its change type and available base and candidate
  hashes. Include new and deleted files and both sides of moves. Verify that the
  packet reconstructs the candidate from the base.
- Relevant product-spec sections and shared engineering instructions.
- The ticket's coverage plan linking changed and at-risk behavior to real entry
  points, expected outcomes and checks.
- Validation commands, consolidated results and sanitized evidence paths. Identify
  the candidate and any passing evidence reused from an earlier artifact.
- For rework, the previous review findings, their dispositions, the diff since
  that review and the prior reviewed hashes.

Do not supply the implementation conversation, scratch analysis, or a narrative
arguing for the chosen fix. The reviewer may inspect surrounding source and exact
dependency artifacts to establish reachability and behavior. Provide evidence of
what ran without suggesting the verdict.

## Prompt

> You are the independent reviewer for the bounded change identified in the input
> packet. Read the shared engineering guide, ticket acceptance, relevant spec, full
> diff (including new files), and surrounding source needed to check behavior.
> Review correctness, preservation of privacy/data controls, test adequacy, scope,
> and maintainability. Distinguish changed defects from pre-existing unrelated issues.
>
> Compare the claimed scope with the actual diff from the base to the frozen
> candidate. Check every changed path, including tests, build wiring, new and
> deleted files, and both sides of moves. Independently trace the changed behavior
> through relevant callers, owners and tests. Challenge the ticket's coverage plan
> for plausible missing states, failure paths and regressions in behavior that must
> be preserved. On re-review, check the complete inventory and interactions with
> the correction. Reuse prior review evidence for paths with matching hashes when
> the correction leaves that evidence applicable.
>
> When a UI control moves, changes identity, or becomes hidden, inventory
> every test caller of the former and replacement controls, including tests
> outside the diff and isolated suites. If setup fails before a changed
> control is reached, trace the downstream assertions and name the focused
> check still needed to verify them.
>
> When an assertion is replaced, identify the behavior it used to verify
> and the current assertion or run that preserves that coverage. Check an
> edge case where a narrower assertion could pass while the original
> behavior fails.
>
> Every blocking finding must cite reachable file:line evidence, explain the wrong
> behavior and expected behavior, and name a repeatable check. Test your own finding
> against plausible guards or counterexamples before reporting it. Passing a build
> is not evidence for untested Android or network behavior. Do not invent results
> for unavailable checks. An unresolved required validation check prevents approval.
>
> Read-only inspection and checks are permitted; do not modify project files or Git
> state. Continue the scope pass after a finding and return all actionable findings
> together. Group shared causes and list optional cleanup separately. If you cannot
> complete coverage, report BLOCKED, what you inspected and the remaining scope.
> In the report, account for each changed path as reviewed, supported by applicable
> prior evidence, or blocked. Name the consequential behavior cases you checked
> and any coverage gaps. A file inventory alone does not show review coverage.
> Return one verdict: APPROVE, REWORK, or BLOCKED. Lead with a plain-English
> summary. For each finding, report severity, file:line, concrete behavior, the
> evidence/counterexample checked, and verification of the proposed correction.
> List required checks still missing and separate optional follow-ups. APPROVE only
> when acceptance, required validation, and scope are supported by evidence.

## Recording the result

Record the agent run ID, model, effort, reviewed commit/diff identity, file coverage,
verdict, findings and their disposition in the ticket. Record a launch or interruption
as such until an actual verdict arrives. Keep machine paths and raw sensitive
traffic in ignored local evidence; committed records use synthetic fixtures and
portable commands. Re-review executable changes after consolidated corrections
within the authorized review allowance. Integrate the approved result after the
required checks pass. Track newly observed unrelated defects as separate work.
