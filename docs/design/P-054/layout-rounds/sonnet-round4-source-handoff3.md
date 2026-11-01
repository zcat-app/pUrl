# P-054 layout round 4 (Sonnet 5.5, medium) - Claude-owned intermediate handoff 3 (source-only)

Not a score, not acceptance, not a new round. Bash was unavailable; every edit below is uncompiled and unrun. Earlier handoffs and
failures are preserved unchanged. Host execution is the dependency before any further meaningful design work; I am waiting for it.

## My assessment of root's observations (independent, against pixels and source)

- **"tor_blocked draws only a thin dock strip"**: the file now on disk, `app/build/actual-viewer-scene-renders/clear-light-en-phone-tor_blocked.png`,
  draws all four dock controls (Reload, Save, Inspect 37, Details) and the stage allocation looks right (header, pills, DNS warning, recovery card with
  Retry, Close). Either root viewed an earlier/other render or it was regenerated; I cannot reproduce it from that image, so I did not change the dock
  for it. Because local-size checks cannot prove drawn pixels either way, I added a pixel-level assertion (below) so the question is settled by evidence.
- **Zorro Inspect badge covering the icon at large text**: agreed as a real defect (the 11sp badge scales with font and sits on the disc glyph).
- **Mid-word/hyphen labels**: root's replacement label assertions (complete text, max lines, vertical glyph bounds, no ellipsis, horizontal bounds) are
  sound; raw-source hyphen inspection was invalid. Natural-language hyphen quality remains a visual-review item, not a waived one.
- **Root's whitespace cleanup / doc edits**: reviewed by diff-scope only (no semantic edits claimed); I take responsibility for them as part of this handoff.

## Edits this stretch

- `ViewerPresentation.showStatus` (Clear): a route pill that carries a reason on further lines now uses the existing 12dp rounded-rect
  `b_bg_round12` instead of the full-round pill (the blocked pill rendered as a stretched oval). Text, live region and device-test-visible
  summary content are unchanged (reason still part of `viewer_route_summary`).
- `ViewerPresentation.arrangeTaskBar` (Zorro, fontScale >= 1.3): the Inspect count badge moves off the icon disc (negative top/end margin, clipChildren off).
- `ActualViewerSceneHostTest`: new `assertDrawn` after each full-scene draw: every visible dock command's global rectangle must lie inside the
  viewport and contain >= 40 pixels unlike the dock background. This is the pixel evidence root asked for; it is strict and may expose real defects.

## Required host work (root restores the slot; then I continue)

1. Compile + focused app host (`-PpurlAppearanceHost=true`, `*Appearance* *ArchiveChildRoute* *ExplicitVisitIntentHost* *Actual*HostTest*`), then
   `:appearanceHost:testDebugUnitTest -PpurlAppearanceHost=true`; distinct `round4-*` logs, keep failures.
2. I then read the new renders (scene, saved-populated, consent, library chooser/limits, About, names replace) at 320x480@200%, 411x891, 900x600 in
   en/cs/es/ru, both skins/modes, compare against the original B/E final references, fix at the cause, and re-run.
3. Ordinary JVM, assemblies, lint, AndroidTest packaging; then write the final `sonnet-round4.md` (template mapping, evidence) for fresh Opus4.

## Still open (not claimed fixed)

E dock/Inspect composition at compact 200% (visual check of the badge fix), compact label quality in ru/cs, E masthead/status band alignment, whether
the 78%-style budget question is fully replaced by stage allocation in every scene (geometry asserts exist but have never run on the final source),
About fixture, populated Saved, consent and chooser renders. No spec or original-owner incompatibility has been found.
