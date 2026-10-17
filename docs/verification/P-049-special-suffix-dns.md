# Special-suffix DNS hints on WebView 154

Measured 2026-10-09 on the owned Android 16/API 36 x86_64 emulator with
Google Play-installed WebView 154.0.8037.106. The production viewer emitted
ordinary resolver UDP53 questions for synthetic onion and I2P names with Tor
selected. Scripts-off static hints also emitted questions. The fixed SOCKS
route does not contain this mechanism.

The optional method was
`TorPrivacyDnsSafeBrowsingTest#investigateSpecialSuffixDnsHintsWithCalibratedControls`,
enabled through `scripts/test-tor-privacy.init.gradle`. It used a controlled
SOCKS fixture in the Tor-ready controller state, not a native Tor circuit.
Safe Browsing was off. Ordinary names, a synthetic valid v3 onion suffix and
unsupported `.i2p` names were hints only; the fixture refused destination
requests. These were not actual onion or eepsite visits.

| Viewer route | Hint | Scripts | Ordinary suffix | Onion suffix | I2P suffix |
| --- | --- | --- | --- | --- | --- |
| Direct | Static | Off | A + AAAA | A + AAAA | A + AAAA |
| Direct | Dynamic | On | A + AAAA | A + AAAA | A + AAAA |
| Tor ready | Static | Off | A + AAAA | A + AAAA | A + AAAA |
| Tor ready | Dynamic | On | A + AAAA | A + AAAA | A + AAAA |

Each cell had an exact fresh hostname. All 24 cell questions were observed from
the guest to its ordinary emulator DNS resolver. Resolver calibrations before
and after the cells each emitted A and AAAA questions. Direct ordinary static
and dynamic hints supplied two further observer controls. All twelve cells
passed the runtime document/settings/route/fixture checks; the exact one-method
JUnit result had no failures, errors or skips. No negative cell remains to admit.

The first Wi-Fi capture contained only management frames and missed the
calibrations; it was inconclusive. One runtime-only follow-up reused the tested
APKs and captured the emulator's virtual Ethernet LAN. The installed emulator's
`-help-tcpdump` documents that path. The terminal 1,388,336-byte Ethernet PCAP
passed owned-file identity and bounded-input checks after emulator retirement.
Both endpoint calibrations support a common guest-wall minus capture-time offset
of 3,601,654.824–3,601,725.425 ms. All cell questions fit their own recorded
windows even using the wider endpoint envelope. This supports exact-name
positive attribution; it does not establish universal clock stability.

Root runtime 43011 exited zero; its fresh boot passed the 120-second health
gate and owned emulator, Netsim and package cleanup. Build, JVM tests and lint
were reused from the preceding successful unchanged-source optional build;
current and preserved APK hashes were checked before and after the follow-up.
The connected installation/instrumentation phase remained in place.
The follow-up's original XML was not copied before a later build replaced it.
The exact counts and method identity remain in the hash-pinned XML admission
receipt, connected result and completed runtime observations. The original
report cannot now be reopened; this limits retrospective auditability.

Ignored local evidence is in `.scratch/P-049-special-hint-run-3ujjg5s9`:
`hint-receipts.json`, `virtual-lan-identity.json`, `cleanup.json`,
`virtual-lan-analysis/root-positive-findings.json` and
`virtual-lan-analysis/root-clock-window-findings.json`. Capture SHA256:
`7a8f247bc645075482f5e4ae86f72f5b3bddf1559f81defa7e1c640ddcd0ce76`.
The frozen runtime recipe manifest was
`8138a62678c68b5aa6f0905c9faaf9b30f729da4cf6365fd134fb9603e5f8a04`.

This measurement does not attribute packets to an Android UID, verify a live
native Tor circuit, measure TCP/encrypted DNS or Safe Browsing lookup routing,
or establish universal process/network coverage. It implements no DNS fix.
Previously measured limits remain in [P-041](P-041-tor-privacy-measurements.md).

Independent fresh-context Astra (`gpt-6-astra`, high) run
`/root/special_suffix_dns_review` returned **APPROVE** for this optional probe
and its measurement summary, with no blockers or missing required checks.
Reviewed source diff SHA256:
`3d1853a4a386f83187e09db2f2193da3ed99c12ea4dff7deddc68a11985901b5`;
summary snapshot SHA256:
`d02c6484d88fa53876498c05bfc7dbbf1a55eddf817d38f7f0cb996f8f78da48`.
The reviewer independently recomputed the question/window findings and reported
the XML preservation limitation above. Its verdict excludes production onion
acceptance and ordinary artifact restoration. Preserving original admitted XML
is a follow-up for later runs.
