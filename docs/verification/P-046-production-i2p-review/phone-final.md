# Final reviewed ordinary build — phone verification

Date: 2026-10-17, Europe/Prague. Physical Nokia G60, API34/arm64-v8a/64-bit/4096-byte
pages, previously observed WebView154. The independently approved ordinary round5
main/test APKs were installed with `adb install -r`; existing data was preserved.
No clear, uninstall, system Wi-Fi/lock change, diagnostic build or benchmark.

Exact method: `I2pLifetimeDeviceTest#realBackgroundRetiresOriginalRouteAndReturnRequiresFreshStartAndLoad`,
explicit `purlI2pLifetime=true`. Actual result **PASS295.843s**, one test, no failure
or skip. This is the current reviewed code, not an older result relabeled.

- Main SHA256 `60082b5f8fe5bb5d549bfedf22c85f619567afaaab2dbd504741aa708f98af41`.
- Test SHA256 `fd7ef7870b0db4f729435d47c0ec45d12eed5dd5cf58f7cefafc3fc0cfa96347`.
- Raw instrumentation SHA256 `4bc3e647e94f6fc4316ec967b53870c1391a05b3f8b9daa65e21a10ff57116a9`.
- Ignored evidence: `phone/final-round5-reuse-1/` beneath
  `.scratch/i2p-production-integration-2026-10-16/`. Install receipts, actual platform
  facts, full instrumentation output, before/after authority hashes and host result
  are retained. Host wrapper exits0.

Actual saved-identity Start reached full readiness; the ordinary request adapter
loaded a public I2P project page and checked its loaded state/title. Backgrounding
closed the original route and verified original Binder/kernel retirement, released
naming/writer/native ownership and renderer destruction. Returning retained the
specific background reason with no replay. A separate explicit Start reached fresh
readiness with an empty renderer and unchanged request count, then explicit Stop
completed the original retirement barriers. Identity and accepted naming files
match their exact pre-install hashes afterward. The test restores its original
JavaScript preference. No broader all-device/privacy claim follows from this cell.

[Independent round5 approval](round-5.md) remains the governing executable review.
All126 current executable/resource source identities still match that approved
snapshot. SPEC is unchanged. Final updates after approval record documentation
and evidence only. No release signing/publication/commit/push was performed.
