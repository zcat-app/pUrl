# P-057: short, clear app copy

The review covers all 1,347 original resource keys across English, Czech, Spanish
and Russian. The source inventory contains 5,301 leaf values, including plural
forms and non-translatable identifiers. Android combines the 34 default-language
resource files; each translated locale has 33 files.

The coverage ledger records every key and its retained or rewritten disposition.
The current pass rewrites 188 keys. Already clear labels, formatting-only resources,
brand names, attribution lists, protocol data and legal licence bodies remain.

## Preserved meaning

- Cleaning still distinguishes default drops, bundled rules, manual choices and
  repeated occurrences. Direct output edits can diverge from parameter choices.
- Route descriptions distinguish the global default from a single visit. Direct,
  Tor, onion and I2P restrictions, readiness and no-fallback rules remain.
- Script and native-form choices retain their scope, consent, inspection limits,
  warnings and no-replay rules. Recommendation text belongs in the explanation.
- Network details retain the standing DNS warnings, unverified VPN/session scope,
  Safe Browsing routing uncertainty and other route limitations.
- Screen protection retains device dependence, website-picker exposure, available
  accessibility text, external-app scope, Copy/Share/Export, support/OCR use and
  camera/compromised-device/earlier-capture limits.
- Local storage messages retain atomicity, uncertain outcomes, authoritative
  refresh, incomplete cleanup, exact bounds and no automatic retry.
- Transfer acknowledgements still prove transport bytes only. A failed send does
  not claim that the recipient received nothing.
- Archive, Raw and selected-post text retain their different content, network,
  script, sensitive-data and unscanned-content warnings.

## Checks and review

Resource integrity passes for all original keys, XML, format inputs, URLs and
plural forms. No SPEC, manifest, legal asset, routing or persistence change is
part of this copy pass. Two hardcoded dialog titles use existing localized
resources; console-row placeholder text is removed in both designs.

Ordinary builds, lint and test-source compilation pass. There are 107 distinct
passing focused host methods. Three independent Astra/high reviews approve their
bounded copy scopes. The [validation record](validation.md) retains the Names
and I2P baseline discrepancies, exact scope and follow-up limits. Neither failing
check is marked passing. The actual final APK contains the revised four-language
copy and excludes the temporary baseline overlay.

C01 remains deferred. No network or device tests were run for P-057. P-057 is [integrated locally](../P-057-local-integration.md). No push or release
was performed. Host evidence does not establish
speech, runtime capture protection or universal accessibility.
