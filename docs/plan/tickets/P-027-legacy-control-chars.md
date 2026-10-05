---
id: P-027
title: Send ISO-2022-JP form control characters as the browser does
status: done
kind: defect
blocked_by: []
spec_refs: ["../../SPEC.md#b-3-viewer-controls"]
design_refs: ["../../design/browsing.md"]
---

# P-027: Send ISO-2022-JP form control characters as the browser does

## Problem and evidence

Found by P-026's fifth independent review as an optional, pre-existing P3. The baseline
wrapper has the same behavior. Form capture assumes that ASCII stays byte-identical under
a legacy form encoding. That holds for every WHATWG legacy encoder except ISO-2022-JP, which
treats U+000E, U+000F and U+001B as encoding errors. Form submission writes errors as HTML
character references, so the browser sends `&#65533;` for each.

Reproduction (desktop Chromium, `.scratch/P-026-astra-review/charset-repro.py`): a form with
`accept-charset="ISO-2022-JP"` and value ESC + `original` sends
`q=%26%2365533%3Boriginal` natively, while capture produced `q=%1Boriginal` (SO likewise).
Printable ASCII matches. Body inspection then sends bytes that differ from the browser's.

## Approach and boundaries

When the selected form encoding is ISO-2022-JP, replace U+000E, U+000F and U+001B in names
and values with `&#65533;` before serializing, for both URL-encoded and `text/plain` forms.
That is the WHATWG encoder's deterministic output. Non-ASCII legacy values keep failing
visibly, as before. Other encodings are unchanged. This does not add general legacy
(non-ASCII) encoding support.

## Acceptance

- [x] ISO-2022-JP forms containing ESC, SO or SI send the browser's bytes (`&#65533;` per
  character) for URL-encoded and `text/plain` forms, on direct and proxied routes.
- [x] Printable-ASCII ISO-2022-JP forms and other legacy-encoding ASCII forms are unchanged,
  and non-ASCII legacy values still fail visibly.

## Verification

Desktop Chromium comparison of captured and native bytes; an Android wire regression in
`BodyCaptureTest`; the guarded full suite; and a fresh-context Astra/high review.

Results (API 36 guest, resource-guarded runner): the desktop Chromium probe matched native bytes
in all 8 cases. `BodyCaptureTest` passed 20/20, including ISO-2022-JP URL-encoded and
`text/plain` regressions on direct and proxied routes. The full suite passed with 157 JVM tests,
assembly, lint (0 errors, 267 warnings) and 137/137 device methods.

## Review and completion

Independent review: fresh-context `gpt-6-astra`, high effort, via Codex CLI on a snapshot copy
(thread `01a1099f-4bff-73c1-ad80-3e0faf016ee6`), base `baa28c0`, patch `4f3cb423…`, source
`ac748af1…`. Verdict: **APPROVE**, with no blocking findings and no missing required checks. The
reviewer reran the 8-case desktop probe. Optional coverage it suggested (Android cases for
control characters in field names and SI in `text/plain`) shares the reviewed transformation and
is covered on desktop; it was not added after approval.
