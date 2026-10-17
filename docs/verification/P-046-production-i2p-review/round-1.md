# Production I2P review — round 1

- Reviewer run: `/root/i2p_independent_review`
- Model: `gpt-6-astra`; effort: `high`; fresh context (`fork_turns: none`).
- Reviewed implementation patch SHA-256: `61d6f6bc2bfd713cd38230de2089534e6c4e39dde0ddebeaeb55b4880e327318`.
- All 97 executable/resource file hashes matched the supplied snapshot.
- Verdict: **REWORK**. Review was read-only; no new device checks were run by the reviewer.

The review confirms real ordinary-package I2P HTTP browsing and Stop/restart on
the recorded API34/arm64/4KiB phone and API36/x86_64/4KiB emulator. Clean builds,
lint, 1,038 JVM methods, and final phone browsing/privacy/unavailable-Tor checks
passed within their recorded scopes. These do not satisfy all enablement gates.

## Blocking implementation findings

1. **P1:** `I2pVisitDestination:28`, `I2pController:214,274` admit HTTPS/443 although
   the evidence establishes only HTTPS/WSS refusal. B-3 requires positive
   end-to-end HTTPS with normal trust/hostname validation before exposure, or
   visible unavailability at entry and subsequent adapter/native admission.
   Current generation, lease, naming, ordinary-DNS refusal and normal TLS guards
   are present; this finding does not allege a TLS trust bypass. Verify positive
   paths plus rejection controls, or zero acquisition for gated b32/readable HTTPS.
2. **P2:** `I2pVisitActivity:194,289`, `I2pVisitDisplay:14` collect actual bootstrap,
   client and tunnel stages but display generic Connecting and omit the stage in
   Details. Map admitted identifiers to localized descriptions, without granting
   readiness. Verify unknown/stale handling, all locales, accessible announcements
   and reachable Cancel; elapsed counters must not be live announcements.

## Required acceptance evidence still missing

- Actual composed I2P positive-controlled DNS hints, scripts off/on and
  unavailable/retired routes (B-2).
- Actual interrupted upstream writes and production recovery/admission preserving
  authoritative identity/naming; negative fork/exec/clone confinement attempts.
- Independent observation of the aggregate peer/reseed byte fence, bounded
  overshoot/disclosure and actual limit-triggered retirement.
- Real background, lock/network loss/replacement, parent loss and independent
  deadline retirement with original worker/native barriers and no replay.
- Positive HTTPS; I2P body/form consent/redirect preservation and refusals.
- Relevant broader failure attribution/correction and current Direct/Tor/archive
  preservation plus localized consent/control reachability.

The twelve broader NativeFormForwarding failures are not established introduced
bugs: several use obsolete lease/UI expectations or fixtures incompatible with
the provided baseline. Retain the failed 42-method result and distinguish it from
passing scoped checks. Four-ABI packaging is not four-ABI runtime proof. No API26,
32-bit, 16KiB or Play-data migration success is established.

Optional: remove/relocate unused production `I2pConfigSyntax` and the alternate
reseed fetch path so tests clearly target the active implementation.

Disposition at recording: both findings and listed evidence gaps are unresolved.
