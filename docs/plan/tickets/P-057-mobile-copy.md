---
id: P-057
title: Make all app text short and clear
status: done
kind: defect
blocked_by: []
spec_refs:
  - ../../SPEC.md#u-1-language-choice
  - ../../SPEC.md#u-2-screen-capture-protection
  - ../../SPEC.md#u-3-skins-and-appearance
design_refs: []
---

# P-057: Make all app text short and clear

## Problem and scope

The user found long paragraphs in the mobile UI. They requested short, clear
sentences throughout the app, following NASA's interface-writing style.
This covers all screens, connected dialogs, menus, errors, help and accessibility
labels in English, Czech, Spanish and Russian, in Clear and Zorro.

The inventory includes every text resource file, not only strings.xml. Initial
counts: 1,355 default-language entries and 5,301 entries across the four locales,
including plural forms/arrays. It also checks authored text in layouts and Java.
Exact counts and references are retained in the audit ledger.

The local branch starts at P-050 checkpoint
`afbb874f742e058b4c4f9a711ffc47bfd407cac3`, on top of main `0e88e55`.
The isolated checkout is reused to avoid another build-output copy. The P-050
branch/checkpoint and unrelated main work remain intact. P-050's native-picker
amendment has bounded Astra/high approval; its full runtime gates remain open.
That approval does not cover this later text rewrite.

## Approach

Work screen by screen, including each screen's dialogs and shared messages.
Record every text key as reviewed, with its disposition. Keep already clear copy.
Shorten verbose copy and remove repeated information. Review the corresponding
translations together; a short English label can still have a verbose translation.

Use familiar words and direct verbs. Prefer short action labels when their context
is clear. Keep each sentence to one idea. Use short paragraphs or existing Details
views where permitted. Do not shrink text, alter layouts or add controls to fit copy.

Preserve app features and required meaning. Check actual owners and SPEC before
changing warnings, consent, route limits or action distinctions. The specification
defines behavior; it does not require repeating every technical detail beside
every control. Report a real contract conflict before deciding it.

Keep parameter values, placeholders, links, counts, code/protocol identifiers and
third-party licences intact. Website content, console data, user entries and legal
licence bodies are not authored app explanations to rewrite. Do not delete
resources merely because a static reference search finds no caller.

## Plan and checks

1. Inventory all text resources and authored layout/Java copy. Map keys to screens
   and dialogs. Track shared keys and technical/verbatim exclusions.
2. Review and edit bounded screen sets in all four languages. Preserve placeholder
   signatures, resource names, plural forms and embedded links/markup.
3. Check the real layouts at normal/200% text in both designs. Use focused existing
   host checks; retain resource/placeholder checks and ordinary debug/test-source
   assembly and lint. New text must remain clear and fully reachable.
4. Use fresh Astra/high reviews with bounded screen/dialog scope. Verify findings
   before fixing them. Record what ran and what remains; do not claim device,
   speech or capture results from host renders.

C01 remains deferred. No network testing, push, release or main integration.

## Acceptance

- [x] Every authored text entry is reviewed or has a specific retained-data/legal
  classification; no screen or connected dialog is silently skipped.
- [x] Verbose copy is shorter and clear in all four languages and both designs.
- [x] Features, required warnings, action meanings and formatting inputs remain.
- [x] Focused checks and independent reviews support the final change.

## Verification and review

The copy pass is complete and integrated into local main. All 1,347 keys were
checked across the four languages; 188 keys were revised. Both designs, features,
required warnings, formatting inputs, URLs and legal text remain.

Ordinary debug/test APK assembly, test-source compilation and lint passed. Lint
retains 1,166 warnings and no errors. Across the selected commands, 107 distinct
focused host methods passed. The complete Names replacement matrix measured
all 64 cells but retains its failed gate assertion. A controlled comparison with
the original strings reproduces the same 16 outcomes exactly. The I2P scene check
also retains 20 source-traced, unchanged first-frame findings. These checks are
not marked passing and their underlying behavior is not approved by this ticket.

Three independent fresh-context Astra/high reviewers approved their bounded copy
scopes. The Home/Cleaning reviewer also reviewed Visit and incoming-link routers.
The reviewed executable/resource/test diff fingerprint is
`8590a55a2c44c5c6b466b666c6f1309a5208e90dcc279d5ca80854de57cb43fb`.
No executable changes followed those reviews. See the
[validation and review record](../../verification/P-057-mobile-copy/validation.md),
[verified findings](../../verification/P-057-mobile-copy/findings.md) and
[coverage ledger](../../verification/P-057-mobile-copy/coverage.json).

The original-resource control is absent from the final ordinary merge inputs.
The actual APK contains the final Names, receipt and reset text in all four
languages. C01 remains deferred. No device or network checks, push or release were performed. This copy approval does not close P-050's separate
runtime capture gates. P-057 is done within its copy scope. The separate investigations are
[P-058: Names](P-058-trusted-names-reading-gate.md) and
[P-059: I2P](P-059-i2p-initial-viewport.md). See the
[local integration record](../../verification/P-057-local-integration.md).
