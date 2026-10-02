# Independent reviewer

## Required runtime

Use a separate agent with model `gpt-6-astra` (Astra), reasoning effort `high`,
and fresh context. With the collaboration API, set `fork_turns: "none"`,
`model: "gpt-6-astra"`, and `reasoning_effort: "high"` on `spawn_agent`.
Other runtimes must provide equivalent explicit settings. This document is a
repository procedure, not an automatically discovered model configuration.

The reviewer reads files independently. It must not implement, stage, commit, or
merge changes. Do not reuse the implementation conversation or the reviewer from
another ticket. Do not substitute a self-review if the required agent is unavailable.

## Input packet

Supply only these concrete inputs, with paths or commit references:

- Repository/worktree path and ticket path (or a bounded review brief for baseline setup).
- Base commit and reviewed diff/snapshot; include new files explicitly.
- Relevant product-spec sections and shared engineering instructions.
- Validation commands, results, and sanitized evidence paths; distinguish missing checks.
- For rework, the previous review findings and the diff since that review.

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
> Every blocking finding must cite reachable file:line evidence, explain the wrong
> behavior and expected behavior, and name a repeatable check. Test your own finding
> against plausible guards or counterexamples before reporting it. Passing a build
> is not evidence for untested Android or network behavior. Do not invent results
> for unavailable checks. An unresolved required validation check prevents approval.
>
> Read-only inspection and checks are permitted; do not modify project files or Git
> state. Return one verdict: APPROVE, REWORK, or BLOCKED. Lead with a plain-English
> summary. For each finding, report severity, file:line, concrete behavior, the
> evidence/counterexample checked, and verification of the proposed correction.
> List required checks still missing and separate optional follow-ups. APPROVE only
> when acceptance, required validation, and scope are supported by evidence.

## Recording the result

Record the agent run ID, model, effort, reviewed commit/diff identity, verdict,
findings and their disposition in the ticket. Keep machine paths and raw sensitive
traffic in ignored local evidence; committed records use synthetic fixtures and
portable commands. Re-review executable changes after corrections. Integrate only
the reviewed result with required checks passed; unrelated newly observed defects
become separately selected work.
