# Web DNS qualification · 2026-12-13

The owner verified 14 disposable release checks from
`b86ba06a8707590685c397def91a89206edfaf56` using the
[isolated profiles](test-nym-dns.md) on Android API 30 and 36, x86_64, 4 KiB.
Each dispatch targeted one page, `https://example.org/`. The exact hostname
exception exists solely in the test build. Normal page resources and route
infrastructure can generate other traffic. These observations establish
neither general availability nor DNS isolation.

* Direct ran `DirectDnsQualificationTest#singleProviderHttps` with each
  independent preset. Each returned HTTP 200 and retired its broker.
* Nym ran `NymBrowsingDeviceTest#candidateDnsRequiresExactPairAndExplicitStartLoadStop`.
  Each reached Ready without Load, loaded explicitly and retired the same worker.
  Production evidence IDs use `dns07-` followed by the provider and city slug.
  Exact requester SHA-256 fingerprints were
  `870ECA666A2FF1A7A72144B1D00BDEE308C48936AD843AFC22F899EF4F292EAD` (Sofia)
  and `0C6D1BA24F8397E009CA198B9F6F3D7FE3BB637104B31786BCAC54D8CCC8BEEF` (Lille).
  Existing Quad9/Sofia evidence and the Quad9/Lille refusal remain unchanged.

## Receipts

Run IDs concatenate the case, `-api30-` or `-api36-`, and the listed suffix.
Both devices used the same target and instrumentation APK bytes per case.

| Case | API 30 | API 36 | Target SHA-256 | Test APK SHA-256 |
|---|---|---|---|---|
| direct-cloudflare | `5he02ar6` | `ongisa1l` | `0da9dc85927f1ff8ea17d5aa5bc1fed807ea85fa116f3dcce85fb8d2be5803cf` | `798a7f4b64d2b8b7c877e0dc87b5b6806b325a2c2f26eb9d5bd3dfaff7bba7b7` |
| direct-google | `ypnoc5uc` | `3_kseure` | `265da1517ddca1aafe272727331738d6fe64b396e3da79e02fad6b482e6fb2b8` | `798a7f4b64d2b8b7c877e0dc87b5b6806b325a2c2f26eb9d5bd3dfaff7bba7b7` |
| direct-quad9 | `kwihzo3y` | `my2qa21q` | `c592d0bd6de6655ed22ffe4bac86660afdc338d0b4fe95c29ebebe1b46ba7ef5` | `798a7f4b64d2b8b7c877e0dc87b5b6806b325a2c2f26eb9d5bd3dfaff7bba7b7` |
| nym-cloudflare-lille | `zg81m51b` | `tj6i6u62` | `4ea18a16b9b2d0c66d5b34438717744f38efa4574a022151134b2b62f7655d46` | `1d9606c9053d3cc423873f92f28a023655d084fc558d4d18a2dcbff81cf99897` |
| nym-cloudflare-sofia | `hr2v006u` | `8rik7l34` | `f3aae39bec057c9d205eb70cc70cb46fcf007e047766daf857ed719f94a5358c` | `674d6d3bcfab897f3449bab9b7100a14210b67dd8e3a6ee22e0394fd66b9e0a2` |
| nym-google-lille | `aau5lxxz` | `h5z_4m85` | `b09a4105c8adccf79b672a61e4b6fda1896408c635cff81c81f5ff14cc137087` | `674d6d3bcfab897f3449bab9b7100a14210b67dd8e3a6ee22e0394fd66b9e0a2` |
| nym-google-sofia | `552t3x6g` | `ed54matx` | `fd6ec5d51037aa153f8d3715c3ad509d3d1f1ad9319d845b5e38a137fdf8be15` | `674d6d3bcfab897f3449bab9b7100a14210b67dd8e3a6ee22e0394fd66b9e0a2` |

## Diagnostic inputs

With owner approval the Nym diagnostics used the original v2.0.0 native
inputs under an isolated task override. A fresh native build differed and
was excluded. The Nym SDK and client remained 3.0.1. The source tree
`8a86ff4c19dc841f23a200aab9b8ed193168fee8` and JNI declarations matched
`purl-v2.0.0` at `ea719db356e7408feebdb9c99e9980339e0f1b8b`.
The original libraries after NDK stripping matched the released APK exactly.
The verifier matched the pinned AAR classes. SHA-256 values follow.

* Released APK `3e367c64301439514245d47d837d268b4cbcefd4f74d020ac0567754876c0216`
* Verifier `9e0d1b8f7bedb96eaa77ddbcca910a72deb81933ee1f3bdb515343729744c9c6`
* arm64-v8a `c25d3eabdbf318d096d28e551f15daba22c58dc3eb7bc96db61569cd290f6c4e`
* armeabi-v7a `55e4b4b8189aa249de87145af6cabdc86fe400545eee1d34f2bf50c5ed57e080`
* x86_64 `e3bce446730b29e6cb2ad3eb3aefa716b39c01b936a39161b6d2fcc9598f8baa`

## Excluded attempts

Six API 36 guests failed before instrumentation. The original process exited
and ports were released in every case. Package removal remained unproved.

* Direct Cloudflare `io1djask` failed installed-byte verification.
* Nym Cloudflare/Lille `058d_tu2` failed installation. Host readback was
  truncated at 104855040 bytes on `nezd0dmc`, 36480 bytes on `2qvggirg`
  and zero bytes on `sij1fcif`.
* Nym Google/Lille `8kwnhrxe` failed test APK readback.
