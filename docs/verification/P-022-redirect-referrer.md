# P-022: Redirect referrer enforcement

Runtime validation and fresh-context Astra/high independent review passed on
2026-10-03 (APPROVE, no blockers or missing required checks). See [ticket](../plan/tickets/P-022-redirect-referrer.md).

## Behavior and compatibility boundary

The production adapter applies an explicit redirect response Referrer-Policy before
sending its next request. Initial headers stay unchanged. Until a recognized policy
appears, forwarding remains exactly as before; the adapter does not guess the source
page policy or impose a new default. This preserves the user's authentication
compatibility constraint. Destination URLs/tokens, cookies, methods, bodies, routing
selection and request ownership are not changed by this helper.

Once known, policy persists across absent/invalid response headers. Removed referrers
and reduced origins cannot be expanded by later permissive policies or stale inherited
headers. The helper handles all eight policy values and last-valid header-list
selection, using the referrer source origin rather than the initial request origin.
It recognizes only resolved redirect targets; fragment differences cannot evade
matching. Nonredirect retries do not activate redirect policy.

Explicit-policy filtering removes userinfo/fragments, reduces overlong URLs to the
origin, and omits malformed/multiple referrers. Literal comma/backslash forms are
conservatively rejected at this boundary, even if a comma is a legitimate URL character.
Strict policies treat HTTPS-to-HTTP as downgrade, including local addresses.
These limits and the missing source policy prevent claiming full browser fidelity.
The actual source policy can remain unknown throughout a chain; no-policy forwarding
still has the pre-existing disclosure characteristics.

## Checks

- JVM policy matrix: all eight policies, source-origin/host/port/scheme comparisons,
  downgrade, absent/invalid/repeated policy values, sticky reductions, absent or
  ambiguous referrers, serialization, retries, redirect codes and fragment targets.
  The exact-header pass-through test covers unusual no-policy values followed by
  an explicit no-referrer instruction.
- Six device methods reuse the synthetic TLS fixture. The unwrapped client is a
  positive disclosure control; corrected top-level/resource calls run on direct and
  synthetic SOCKS paths. Assertions check initial/followed headers, exact hop count,
  POST method and UTF-8 body, final 200/content, and transport receipts.
- The actual WebActivity inspector performs a page-owned XHR with source unsafe-url
  and a redirect no-referrer instruction. Initial full header and final absence are
  asserted on both injected transports. Preferences/client are restored afterward.
- Full ordinary device regressions cover existing cookie policy/feedback, viewer
  settings, lifecycle/ownership, address-book and cleaning behavior. This is not a
  live-account authentication test, native Tor readiness test or all-traffic audit.

The synthetic SOCKS fixture is selected through the existing client path. No real
account, external playground, TLS policy relaxation, new UI or engine change is
needed for this fix. HTTP downgrade is covered by JVM transformation tests; the
wire fixture remains TLS-only under the production cleartext restriction.

## Remaining work

This closes the measured explicit redirect-policy disclosure only. Renderer URL/
origin/DOM referrer, broader body fidelity, debugger coordination, native traffic
bypasses and archive safety remain separate work. P-017's old prototype is historical
evidence; it is not rerun as a passing origin-handoff implementation here.


## Recorded results (2026-10-03)

The final guarded `scripts/test-local.sh --full` run passed debug/test assembly,
**100 JVM tests** (17 new policy methods), lint (**0 errors, 265 existing warnings**),
and **77 debug device methods** (71 prior plus six new), with zero failures/errors/
skips. API 36 Android 16 emulator, JDK 25, Gradle 9.8.0, AGP 9.4.1; documented host
GPU environment with Vulkan disabled. No release instrumentation was selected for
this pure helper/integration change; no release-only code path was introduced.

The first run passed 99 JVM/77 device tests. Source inspection then tightened the
no-policy path to preserve exact unusual headers, with an additional JVM regression.
The final full run validates that correction; first-run snapshots/results were
retained separately. No failing test was removed or assertion weakened.

Final launch availability was 9,110 MiB, scope peak 4,939,722,752 bytes; high/max/OOM
events were all zero. Host minimum availability was 5,420 MiB during execution.
The unchanged 8 GiB launch floor does not reserve host RAM; the 6 GiB scope cap,
512 MiB swap cap and 300% CPU cap remained in place. The owned emulator stopped
before review. Raw local evidence is in `.scratch/P-022-review/`.

Changed-document links and whitespace checks passed. The independent reviewer
verified source/patch identity, pinned dependency behavior and actual test evidence.
Only completion/review documentation changed afterward. Integrated locally; no push
or release is part of this ticket.
