# Independent P-049 foundation implementation review

**APPROVE — bounded, unexposed routing foundations only.** I found no blocking defect in the frozen 15-file change against the acceptance in `brief.md`. The supplied validation supports this helper-level gate. This does not approve P-049 completion, production exposure, all-viewer route ownership, archive suspension, or end-to-end onion visits.

## Review identity and method

- Reviewer run/task: `/root/onion_foundation_implementation_review`; fresh-context Astra (`gpt-6-astra`), high reasoning effort, as dispatched for this independent gate.
- Base: `8c02905a0ce053c261733b4ff4fc783162c2a270`.
- Reviewed diff SHA-256: `255018b2627aba991978ec89bd50a278a93ae02efac56753726f089edfb48e8e`.
- Read the complete selected diff including new files, shared guide, reviewer procedure, workflow, P-049 ticket, approved amendment/receipt, relevant SPEC requirements, architecture and surrounding production callers. Checked the diff hash and all 15 current file hashes against `manifest.json` both before and after inspection; they match.
- Inspection was read-only except for this requested report. No build, emulator, download, source/Git/SPEC mutation or additional agent was run. Validation below is verified recorded evidence, not a claim of independently rerunning the tests.

## Findings and counterexamples checked

**Blocking findings: none.** No gate-required evidence remains missing for the bounded scope defined in the packet.

1. **Local classification and minimum API digest:** `ViewerDestination` parses actual raw authority, refuses multiple-userinfo/percent/backslash and special-label IDNA ambiguity, bounds DNS labels, validates strict numeric literals and v3 version/checksum, and retains the exact input separately from connection-host normalization. Considered special text in userinfo/path/query, root dots, subdomains, malformed numeric forms, IPv6 and published-vector mutations. The tests exercise these distinctions, and the device method uses the production BC lightweight digest on both recorded APIs. There is no resolver or router-startup call in this helper.

2. **Native broker/connector ownership:** reviewed admission before connector invocation, before-I/O socket registration, late-return refusal, bounded no-queue worker pools, retained occupied slots, watchdog closure and both half-close directions. The connector independently reclassifies destination/port, creates `Socket(Proxy.NO_PROXY)`, resolves ordinary Direct names only, uses the resolved loopback endpoint for Tor and transmits canonical destination names in SOCKS framing. Authentication/framing/deadline failures close the registered socket. The broker's absolute lifetime also applies during active traffic. A blocked resolver/connector retains its worker and session; `awaitStopped(false)` must remain a refusal to replace that owner. The code and tests support these stated limits, rather than promising arbitrary resolver interruption.

3. **Additive coordinator behavior:** identity equality includes policy, generation, upstream and legacy cohort, and the coordinator also compares the actual broker endpoint. Reused ports, incompatible policy/cohorts and changed endpoints cannot join a lease. Existing deferred callbacks, destruction-before-release contract, draining and failed-clear quarantine remain in place. I checked old overload delegation and existing production callers; no current viewer adopts the explicit identity overload.

4. **Explicit redirect traversal:** admission and guard run before each explicit hop, with a further network guard before transmission. The selected transport/TLS resources remain shared. Prior bodies close before further exchanges; returned final bytes remain caller-owned, and history retains metadata rather than readable streams. Checked POST-to-GET versus 307/308 exact body preservation, PROPFIND/QUERY/HEAD distinctions, cross-origin Authorization and cookie removal, accepted initial-origin cookie authority, monotonic referrer restriction, one-shot bodies, cancellation, redirect bounds and TLS negatives. Raw-Location validation runs before the canonical next request can acquire destination authority. An unresolvable port-TAB Location is terminal 302 with zero next-hop activity; a canonicalizable path-TAB is refused. The new network interceptor refuses 421 and numeric-zero/overflow 503 Retry-After responses before the internal follow-up seam. The legacy redirect overloads remain unchanged and are still the only production viewer call path.

## Recorded validation verified

- `.scratch/P-049-root-validation-3/build.sh` invokes the checked-in wrapper with JDK25 and bounded single-worker settings for `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lint`. `build-foundation.log` ends `BUILD SUCCESSFUL`; the listed test, assembly and lint tasks are present. Scope memory events record no OOM/OOM-kill.
- Independently parsed the saved `passing-results/TEST-*.xml`: **294 tests, zero failures/errors/skips**, including classifier 9, broker 17, connector 7, coordinator 17 and redirect-wire 19. The summary also records ordinary APK sizes/hashes; it is not runtime network evidence.
- The redirect XML contains the Android-log-not-mocked platform-detection diagnostic while all wire assertions pass. These are local JVM wire tests, not Android transport/device tests.
- Read both actual API26/API36 `ViewerDestinationDeviceTest` XML files: one named production-digest method each, zero failures/errors/skips. The respective guest-cell files say SDK26/36 and x86_64; device logs show successful runs, summaries show exit zero, and resource receipts show no OOM. This is confined to the unchanged classifier/digest.
- Inspected the retained previous redirect failure XML. Its single failed expected-protocol assertion corresponds to the unresolvable Location case now checked as terminal 302, retaining zero next DNS/admission/connection/wire checks and adding the canonicalizable path-TAB negative. The current expectation does not authorize another exchange.

## Integration boundaries and optional hardening

The explicit coordinator overload currently relies on its documented precondition that `endpoint` is an admitted broker. It shares the legacy implementation where a null endpoint clears the proxy. At integration, ensure explicit-policy callers cannot supply null/unresolved/nonlocal endpoints; an explicit overload validation or a broker-owned route value would reduce misuse risk. This is not a demonstrated production regression in this frozen unexposed gate: current callers use the legacy overload, and the explicit tests pass valid broker endpoints. Likewise, broker construction must bind its policy, generation supplier and connector consistently; the injectable helper does not establish controller composition by itself.

Before production exposure/full P-049 approval, the still-open ticket acceptance requires fixed entry/viewer composition, raw input admission before normalization, every relevant native lease and generation transition, localized refusal/consent, scoped cleartext and real onion TLS checks, independent immutable archive ownership/suspension/recreation and one-use child authority, Android runtime and real embedded-Tor positives/negatives, calibrated special-suffix DNS observations, and a fresh review of the complete integration. Existing P-041 DNS/Safe Browsing limitations remain. Separate I2P/scanner work was not reviewed or approved here.

Disposition: this bounded gate passes; keep P-049 in progress and unexposed pending the full implementation and required integration evidence.
