#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
    printf 'Usage: %s REGISTRY_ARCHIVES ANDROID_NDK VERIFIER_AAR NEW_OUTPUT_DIRECTORY\n' "$0" >&2
    exit 2
fi
source_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
registry="$(realpath -- "$1")"
ndk="$(realpath -- "$2")"
verifier="$(realpath -- "$3")"
output="$(realpath -m -- "$4")"
[[ "$(rustc --version)" == "rustc 1.100.0 "* && "$(cargo --version)" == "cargo 1.100.0 "* ]]
rg -qx 'Pkg.Revision = 29.0.14206865' "$ndk/source.properties"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$toolchain/aarch64-linux-android30-clang"
export CC_aarch64_linux_android="$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"
export CXX_aarch64_linux_android="$toolchain/aarch64-linux-android30-clang++"
export AR_aarch64_linux_android="$toolchain/llvm-ar"
printf '%s  %s\n' aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b "$verifier" | sha256sum -c -
python3 "$source_dir/prepare.py" "$registry" "$output"
target_dir="${CARGO_TARGET_DIR:-$output/target}"
cargo build --manifest-path "$output/Cargo.toml" --target-dir "$target_dir" \
    --locked --offline --jobs 2 --release --target aarch64-linux-android
library="$target_dir/aarch64-linux-android/release/libpurl_nym_native.so"
"$toolchain/llvm-readelf" -h -l -W "$library"
"$toolchain/llvm-nm" --dynamic --defined-only "$library" | rg 'Java_crypto_crab_app_purl_nym_NymNative_'
sha256sum "$library"
mkdir -p "$output/jni/arm64-v8a"
cp "$library" "$output/jni/arm64-v8a/"
# Import the verified classes only. Keep pURL's existing application network policy.
unzip -p "$verifier" classes.jar > "$output/verifier.jar"
