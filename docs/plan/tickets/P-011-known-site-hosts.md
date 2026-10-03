---
id: P-011
title: Match known-site cleaning defaults against actual HTTP(S) hosts
status: done
kind: defect
blocked_by: []
spec_refs: [../../SPEC.md#c-1-local-processing, ../../SPEC.md#c-2-selection-policy, ../../SPEC.md#c-3-consistent-output]
design_refs: [../../design/cleaning.md#known-site-query-defaults-p-011]
---

# P-011: Match known-site cleaning defaults against actual HTTP(S) hosts

## Problem and evidence

`ParseURLUtils.enableParametersFromKnownURLs` used `baseUrl.contains(rule.base)`.
At baseline `36ccc21`, cleaning
`https://www.youtube.com.evil.example/p?v=fixture&utm_source=tracker` kept `v`;
`https://www.youtube.com@www.google.com/youtube.com?v=video&q=words` selected
YouTube's `v` instead of Google's `q`. Non-HTTP links and provider names in paths
also enabled rules. Host case and apexes such as `baidu.com` inconsistently failed.

The new `KnownSiteRulesTest` was run with the baseline production helper sources:
8 of its 11 methods failed (24 methods total including existing parser tests).
These are pure-Java reproductions; no destination was contacted by cleaning.

## Approach and boundaries

Parse the actual HTTP(S) authority once per default-selection operation, matching
explicit domains with dot boundaries and case/trailing-DNS-dot normalization.
Replace incomplete provider/country patterns with offline domain entries; provenance,
country alias support, and future extension rules are in the linked design.

Keep all 33 entries' existing essential parameter names, precedence, and first raw
occurrence behavior. Preserve manual controls, ordering/duplicates/raw values,
ordinary fragments and Novinky's distinct fragment rule. No dependency, parameter
policy, network call, UI, entry-point routing, or general URL-validation feature
is added. Unknown domains keep the ordinary dropped defaults, with manual override.

## Acceptance

- [x] Existing provider parameters remain automatically kept on the explicit genuine
  hosts, country variants, case variants, listed apexes, and dot subdomains.
- [x] Misleading prefixes/suffixes, provider names in credentials/path/query/fragment,
  encoded hosts, malformed/partial hosts and non-HTTP schemes do not select that rule.
- [x] Actual host wins when a different provider name appears elsewhere in the URL.
- [x] First exact raw occurrence semantics, raw encoding, duplicate selection,
  valueless/empty values, manual empty selection and repeated rebuilds are preserved.
- [x] Novinky fragment exceptions and unrelated opaque fragments retain their behavior.
- [x] Required Gradle validation and independent fresh-context Astra/high review pass;
  documentation and integration are complete.

## Verification

2026-10-03 source-only preparation in `.scratch/worktrees/p011`, based on `36ccc21`:

- Passed: compile the five pure production helpers plus `ParseURLUtilsTest` and
  `KnownSiteRulesTest` with JDK 25 `javac --release 11`; run JUnit 4.13.2 `JUnitCore`.
  Result: **24 tests passed** (13 existing, 11 new). Baseline replay: **8 failures**.
  Lightweight local logs/harness are under ignored
  `.scratch/journal/04-known-site-rules/` (`baseline-junit.txt`, `updated-junit.txt`,
  `run-pure-jvm.py`). They are local evidence, not required tracked build inputs.
- Passed: source/diff whitespace check; inspect documentation links and paths.
- Root validation passed: `:app:testDebugUnitTest` (32 tests, zero failures/errors/
  skips), `:app:assembleDebug`, Android-test assembly and `:app:lint` (zero errors)
  on JDK25, Gradle9.8/AGP9.4.1. Bounded build-only runner (no emulator) scope
  peak2,109,198,336bytes, high/max/OOM0, minimum host available9,597MiB.
  Evidence `.scratch/p011-build-verified/` and worktree
  `.scratch/local-test-8ZEq7orw/`. Independent review/integration remain pending.
- No device behavior changes are introduced; existing editor/clipboard/router
  controls continue using the same parser/rebuilder. JVM evidence verifies helper
  behavior, not Android UI or intent behavior.

Regression methods cover each provider plus adversarial host constructions, concrete
country hosts, incorrect brand/TLD inference, search-host siblings, query/fragment
lookalikes, credentials, ports, case, trailing dots, percent-encoded and Unicode
lookalikes, manual selection, raw duplicate values, and Novinky path contamination.

## Review and completion

Independent fresh-context `/root/p011_reviewer`, `gpt-6-astra` at high effort,
returned **APPROVE** for the seven-file packet SHA256
`360899b40a6e27f3950ee67a8b4a8ba76f198ea87276671197bc7d2c0191d88f`, base36ccc21
through054684a. No blocking findings or missing required checks. The reviewer
verified32JVM/build/lint evidence, independently replayed24compiled helper tests,
and checked provider-domain provenance. The optional Qwant.net source-link update
now points to the current terms, rechecked by root. Integrated locally after approval; no release or push.

The domain list is explicit, finite and maintained offline. Some legacy-shaped
aliases could not be verified and were not added; the design records examples.
This is not a site-ownership oracle or a claim that each provider's search service
still functions with its historical parameter name. New names/functionality need
separate scope; existing names are intentionally preserved here.
