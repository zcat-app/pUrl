# P-047 bounded Android scanner source closure

Observed 2026-10-08. This is source inspection and patch-data application only. No
NDK, dependency, Rust target or definitions installed; no native compile, scanner
execution, emulator, release, signing, production/SPEC edit, staging or commit.
The initial Git state contained only untracked `scripts/__pycache__/`, preserved.
Network source reads required an accepted narrowly scoped sandbox escalation;
normal sandbox HTTP failed DNS resolution. No downloaded scripts were executed.

## Exact source and recipe receipts

- ClamAV 1.5.4 tag commit is **fa59fca15872bb8a914ba4c68188bcc8a502cbdf**
  (40 characters, not the extra-character summary variant).
- Official source tar: https://www.clamav.net/downloads/production/clamav-1.5.4.tar.gz
  downloaded with a 128 MiB/120-second cap. Actual bytes **63,702,396**; locally
  calculated SHA256 **1af1117a228f1b5bc7fa91a0dabc37848a99e7d25188e9be8043332ce721dfd3**,
  matching the recipe. GET succeeded; a separate HEAD returned 403. The hash is
  integrity/reproducibility metadata, not independent source signature verification.
- Frozen Termux recipe/package tree commit
  **12b5f6165976ce4e626aa4485820bb6787079654**, committed
  **2026-08-08T02:21:18Z**, message `bump(main/clamav): 1.5.4`.
  [Immutable recipe](https://raw.githubusercontent.com/termux/termux-packages/12b5f6165976ce4e626aa4485820bb6787079654/packages/clamav/build.sh).
  GitHub package-path commit API JSON and directory inventory are retained. Every
  package file is saved, including config templates, all nine patches and syncfs.c.
- `manifest.json` records each exact URL, path, byte length and SHA256. Selective
  extraction copied 1,892 regular source/manifest/license files (15,215,141 bytes),
  without invoking archive paths as code. Original tar retained; extraction is not
  a prepared build tree because most vendored Rust code is intentionally omitted.

## Patch application receipt

The immutable
[patch helper](https://raw.githubusercontent.com/termux/termux-packages/12b5f6165976ce4e626aa4485820bb6787079654/scripts/build/termux_step_patch_package.sh)
sorts package `*.patch` files before application, substitutes Termux path tokens,
and feeds patch with `-p1`. No bitness/debug/on-device patch variants exist in the
frozen ClamAV directory. All nine bodies were applied sequentially, in that sorted
order, to a fresh owned source copy. All exited 0; log `patch-sequential.txt`.
This applies literal patch data; it does not adopt a Termux prefix for pURL or execute
the package helper. Offset/fuzz acceptance is visible evidence, not a build proof.

| Exact package patch path | Effect and sequential application evidence |
| --- | --- |
| packages/clamav/CMakeLists.txt.patch | Recognize Android as C_LINUX; offset -3 |
| packages/clamav/cmake-FindRust.cmake.patch | Add selected Rust target to native-static-lib detection; offset +16 |
| packages/clamav/docs-CMakeLists.txt.patch | Disable exported HTML manual install; exact application |
| packages/clamav/fix-hardcoded-paths.patch | Shell/temp/config defaults use Termux tokens; offsets +15/+92/+20/+22/+39, one fuzz2 hunk |
| packages/clamav/libfreshclam-CMakeLists.txt.patch | Disable UNIX resolver linkage block; offset +91, fuzz2 |
| packages/clamav/no-c89.patch | Require C99 rather than C90; offset -3, fuzz2 |
| packages/clamav/no-inline-cli_dbgmsg.patch | Keep debugger symbol definition for linker script; offset +3 in definition |
| packages/clamav/no-link-resolv.patch | Exclude Android resolver library linkage; exact application |
| packages/clamav/no-lutimes.patch | Disable USE_LUTIMES for Android RAR code; offset +12 |

The separate syncfs.c is a syscall shim only when `__ANDROID_API__ < 28`. The
recipe compiles and links it. API26 therefore requires evaluating that shim rather
than assuming the API28 symbol exists. ClamAV's library-only code does not directly
reference syncfs in the inspected sources; Rust standard-library linkage can still
create the requirement, so actual ELF symbols must decide. No symbols were measured.

## Dependency, Rust, build-option and license closure

Exact release CMake source requires OpenSSL, zlib, bzip2, libxml2, PCRE2, Iconv and
JSON-C even for `ENABLE_LIBCLAMAV_ONLY=ON`. Lib-only excludes libfreshclam/apps and
their curl/curses dependencies. Bundled libclammspack is default; UnRAR defaults ON.
Interpreter retains bytecode without LLVM/JIT. CMake minimum is **3.17** in this
exact source. Target dependencies must be compiled using the same API/ABI toolchain;
pointing discovery at host libraries does not close the port.

Immutable Termux dependency recipes were saved, but their sources were not fetched,
patched or built: JSON-C0.19, bzip2 1.0.8, libiconv1.18, libxml2 2.15.3, OpenSSL3.6.3,
PCRE2 10.47, zlib1.3.2, libc++ from NDKr29. Full-package curl8.21.0, ncurses and
libandroid-support recipes are also retained as context. Their expected tar hashes
are in the raw recipes, not locally verified dependency artifacts. The Termux
libxml2 recipe enables ICU/HTTP/python/history and adds libandroid-glob; libicu and
libandroid-glob recipes were pinned too. Copying these full recipes would enlarge
the closure. A standalone build must explicitly choose libxml2 feature options and
then inventory its actual dependencies. Required versions and recipe hashes are
pinned; Android binary/transitive dependency closure remains **unestablished**.

The release root `Cargo.lock` pins **291 packages**, with **290 vendored package
manifests**. `.cargo/config.toml` replaces crates.io and both Git dependencies with
vendored sources. FindRust adds `--offline` when the vendor directory exists;
`--locked` is not added automatically, so the discriminator must require it.
`rust-license-manifest.json` includes every locked source/checksum and vendored
license/MSRV declaration. Git dependencies are clam-sigutil1.2.4 at
`7cfeb7f630ce472239f5b0a794b62df7f592acc7` and onenote_parser0.3.1 at
`29c08532252b917543ff268284f926f30876bb79`. Highest declared vendored MSRV is
**1.87.0** (zune-jpeg0.5.8); image0.25.9 declares1.85.0. Host Rust1.88 clears that
metadata floor but does not prove Android build compatibility. The Termux setup
selects its rust recipe version **1.97.1** and adds the Android target. Maintainer
mode is OFF: shipped Rust bindings are used, cbindgen generates C headers, runtime
libclang/bindgen regeneration is avoided. Host cbindgen compilation remains work.

The frozen Termux build context defaults to **NDKr29**, **API24**, **CMake4.4.2**;
pURL's proposed discriminator must explicitly target **API26**. These are recipe
identities, not installed or validated tools. Existing host CMake4.4.4 was verified
by the parent outside sandbox; local Rust/GCC are host-only and NDK remains absent.

License data is preserved, not cleared for distribution: ClamAV GPLv2 with stated
OpenSSL linking exception; bundled libclammspack LGPL2.1; UnRAR has a separate
restriction against reproducing the RAR compression algorithm; onenote_parser MPL2.0;
Rust dependencies include MIT/Apache2.0, BSD, Unicode3.0 and other declarations.
clam-sigutil has COPYING rather than a manifest license declaration. Libiconv's
recipe lists LGPL2.1/GPL3.0 because library/tools differ. Selecting the pURL license,
linked combination obligations, notices/source offer and the exact built component
license set remains an owner/distribution gate. Disabling UnRAR would change coverage
and is not selected by this source closure.

## Trust-store and external-signature corrections

Release `certs/clamav.crt` is a public certificate. PEM file SHA256:
**60200e4b4b1b1b7257bb4550487aeb142034341f3300a8526e77a3134a940e9d**.
DER certificate SHA256 fingerprint:
**6B3D4E1B5E26318C0BB6A22FB1206D287FA3FB0C5FE34EEBBF8613954F8A64A7**.
Subject and issuer both `OU=Arbor,O=Cisco,CN=Cisco Software Identity Root CA RSA 4096
SHA512 2099`; validity2024-01-24T18:45:25Z through2099-01-24T18:45:25Z. The local
OpenSSL command parsed this public certificate; it did not authenticate a database
or establish independent provenance of the source archive.

1. The root certificate install is inside `!ENABLE_LIBCLAMAV_ONLY && ENABLE_APP`.
   Library-only integration **does not install it automatically**. Provision an
   exact app-owned trust directory and pass it explicitly to `cl_cvdverify_ex` and
   the engine's `CL_ENGINE_CVDCERTSDIR`, with a reviewed rotation mechanism. Rust
   Verifier reads .pem/.crt from that directory into a new OpenSSL X509 store; it
   does not add default OS trust paths. Unrelated certificates must not enter it.
2. For CVD, source derives the companion filename from database name and parsed CVD
   version: **`<name>-<version>.cvd.sign` in the same directory**. For main.cvd at
   version N it seeks main-N.cvd.sign, not merely main.cvd.sign. Pin the exact
   downloaded companion/version and reject mismatches before admission.
3. `cl_cvdverify_ex(file,ownedCertDir,CL_DB_FIPS_LIMITS)` requests external-only
   verification: missing/unusable external signature cannot fall through to legacy
   attached verification. Without that flag, external non-invalid-signature errors
   may fall back; an invalid signature fails. `CL_DB_UNSIGNED` must not be supplied.
4. `CL_DB_FIPS_LIMITS` also disables MD5/SHA1 trust methods and `.fp` false-positive
   signatures. Applying it to a later engine load changes scan policy. A **verify-only
   call** can require external authenticity without selecting the same flags for
   `cl_load`; the frozen read-only generation, later load flags and no-fallback
   authenticity invariant require their own explicit design/test. This stage selects
   neither a weakened external-signature policy nor a FIPS scan policy.
5. Signature verification reads signed file bytes into Rust memory and uses detached
   PKCS7 verification with NOCRL. Source root presence does not prove feed freshness,
   revocation/rotation policy, exact generation authenticity or acceptable memory.
   No main/daily/bytecode container or companion was downloaded or verified.

New scanner callback CL_BREAK aborts; legacy pre-scan CL_BREAK skips/marks clean.
Load/compile progress callback return values remain ignored. These distinctions are
unchanged; a process watchdog is still needed for definitive cancellation.

## First missing seam and smallest next discriminator

**Stop here:** no Android NDK/sysroot/Clang, Android Rust standard-library targets or
compiled target engine dependencies are installed. Source and patch receipts resolve
the previous rolling-recipe gap but cannot become a JNI/scan acceptance checkmark.

The next resource slot should first pin a complete NDKr29 source.properties/archive
hash receipt (or a documented alternative), chosen Rust target toolchain, dependency
feature/license manifests and a bounded dependency build root. Then use one standalone
lib-only harness with API26 x86_64 first, plus an independent arm64-v8a cross-link;
Rust triples are x86_64-linux-android/aarch64-linux-android and NDK compiler wrappers
x86_64-linux-android26-clang/aarch64-linux-android26-clang. Do not use host GCC libraries.

Use `ENABLE_LIBCLAMAV_ONLY=ON`, `BYTECODE_RUNTIME=interpreter`, `ENABLE_APP=OFF`,
`ENABLE_EXAMPLES=OFF`, `ENABLE_TESTS=OFF`, `ENABLE_CLAMONACC=OFF`, `ENABLE_MILTER=OFF`,
`ENABLE_MAN_PAGES=OFF`, `ENABLE_DOXYGEN=OFF`, `ENABLE_SYSTEMD=OFF`,
`MAINTAINER_MODE=OFF`, `ENABLE_EXTERNAL_MSPACK=OFF`, preserve `ENABLE_UNRAR=ON`,
and explicit static/shared/PIC/JSON-C settings for the chosen JNI link. Force Cargo
locked/offline and explicit target linker/CC/AR/OpenSSL include/lib paths. Do not copy
`test_run_result=0` as runtime evidence: upstream reuses that cache variable for FD
passing, struct packing, signed right shift, uname and mallinfo TRY_RUN checks.
Each cross-run assumption must be documented and checked in the later API26 process.

The smallest informative native gate is **configure plus one libclamav/JNI link with
all required engine dependencies**, followed by static target ELF/DT_NEEDED/API-symbol
and LOAD/RELRO checks. Stop at the first actual missing symbol/library/patch; do not
start broad port repair. A C compiler hello-world is only a toolchain smoke check.
Only after cross-link closure is there a meaningful APK load/tiny-rule harmless scan
on actual API26 x86_64 with exact ABI/page facts. A successful tiny scan still does not
prove full-definition RAM, coverage, authenticity, isolation or cancellation.

Concrete choices if that seam fails: pin/provision the missing supported cross-build
prerequisite in a separately bounded gate; compare a pinned YARA/curated-rule harness
with an explicitly accepted targeted scope; or retain the full-definition requirement
and choose supported resource/device requirements. No subset, larger caps, Termux
sidecar or external service is silently selected here.
