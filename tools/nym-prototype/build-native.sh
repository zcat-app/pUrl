#!/usr/bin/env bash
set -euo pipefail
prototype_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
: "${PURL_NYM_NDK:?Set PURL_NYM_NDK to Android NDK 29.0.14206865}"
: "${RUSTUP_HOME:?Set RUSTUP_HOME to the isolated prototype toolchain}"
: "${CARGO_HOME:?Set CARGO_HOME to the isolated prototype cache}"
grep -q 'Pkg.Revision = 29.0.14206865' "$PURL_NYM_NDK/source.properties"
compiler_dir="$PURL_NYM_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$compiler_dir/aarch64-linux-android30-clang"
export CC_aarch64_linux_android="$compiler_dir/aarch64-linux-android30-clang"
export CXX_aarch64_linux_android="$compiler_dir/aarch64-linux-android30-clang++"
export AR_aarch64_linux_android="$compiler_dir/llvm-ar"
export CARGO_BUILD_JOBS=2
cd "$prototype_dir/native"
cargo +1.100.0 build --release --locked --offline --target aarch64-linux-android
cargo +1.100.0 metadata --locked --offline --format-version 1 --filter-platform aarch64-linux-android > target/p061-metadata.json
python3 - <<'PY'
import hashlib
import json
from pathlib import Path

metadata = json.loads(Path("target/p061-metadata.json").read_text())
package, = [p for p in metadata["packages"] if p["name"] == "rustls-platform-verifier-android"]
assert package["version"] == "0.2.0"
artifact = Path("../android/libs/rustls-platform-verifier-0.2.0.aar")
digest = hashlib.sha256(artifact.read_bytes()).hexdigest()
assert digest == "aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b"
print(digest, artifact.name)
PY
destination="$prototype_dir/android/src/main/jniLibs/arm64-v8a"
mkdir -p "$destination"
cp target/aarch64-linux-android/release/libpurl_nym_probe.so "$destination/"
sha256sum Cargo.toml Cargo.lock rust-toolchain.toml "$destination/libpurl_nym_probe.so"
