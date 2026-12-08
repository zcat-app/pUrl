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
[[ "$(rustc --version)" == "rustc 1.100.1 "* && "$(cargo --version)" == "cargo 1.100.1 "* ]]
rg -qx 'Pkg.Revision = 30.0.16248370' "$ndk/source.properties"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$toolchain/aarch64-linux-android30-clang"
export CC_aarch64_linux_android="$CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"
export CXX_aarch64_linux_android="$toolchain/aarch64-linux-android30-clang++"
export AR_aarch64_linux_android="$toolchain/llvm-ar"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$toolchain/armv7a-linux-androideabi30-clang"
export CC_armv7_linux_androideabi="$CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER"
export CXX_armv7_linux_androideabi="$toolchain/armv7a-linux-androideabi30-clang++"
export AR_armv7_linux_androideabi="$toolchain/llvm-ar"
export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$toolchain/x86_64-linux-android30-clang"
export CC_x86_64_linux_android="$CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER"
export CXX_x86_64_linux_android="$toolchain/x86_64-linux-android30-clang++"
export AR_x86_64_linux_android="$toolchain/llvm-ar"
printf '%s  %s\n' aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b "$verifier" | sha256sum -c -
python3 "$source_dir/prepare.py" "$registry" "$output"
workspace="$(realpath -- "$source_dir/../../../..")"
cargo_home="$(realpath -m -- "${CARGO_HOME:-$HOME/.cargo}")"
target_dir="$(realpath -m -- "${CARGO_TARGET_DIR:-$output/target}")"
remaps=(
    "--remap-path-prefix=$workspace/=/workspace/"
    "--remap-path-prefix=$cargo_home/=/cargo/"
    "--remap-path-prefix=$registry/=/cargo-archives/"
    "--remap-path-prefix=$output/=/purl-native/"
    "--remap-path-prefix=$target_dir/=/purl-native-target/"
)
if [[ -n "${CARGO_BUILD_BUILD_DIR:-}" ]]; then
    build_dir="$(realpath -m -- "$CARGO_BUILD_BUILD_DIR")"
    remaps+=("--remap-path-prefix=$build_dir/=/purl-native-build/")
fi
# Cargo prefers encoded flags to RUSTFLAGS. Keep caller flags and pass each path as
# one argument, including when a checkout, cache or target directory contains spaces.
cargo_flags="${CARGO_ENCODED_RUSTFLAGS-}"
if [[ ! -v CARGO_ENCODED_RUSTFLAGS && -n "${RUSTFLAGS:-}" ]]; then
    read -r -a caller_flags <<< "${RUSTFLAGS//$'\n'/ }"
    printf -v cargo_flags '%s\x1f' "${caller_flags[@]}"
    cargo_flags="${cargo_flags%$'\x1f'}"
fi
printf -v encoded_remaps '%s\x1f' "${remaps[@]}"
export CARGO_ENCODED_RUSTFLAGS="${cargo_flags:+$cargo_flags$'\x1f'}${encoded_remaps%$'\x1f'}"
for pair in \
    "aarch64-linux-android:arm64-v8a" \
    "armv7-linux-androideabi:armeabi-v7a" \
    "x86_64-linux-android:x86_64"; do
    rust_target="${pair%%:*}"
    android_abi="${pair##*:}"
    cargo build --manifest-path "$output/Cargo.toml" --target-dir "$target_dir" \
        --locked --offline --jobs 2 --release --target "$rust_target"
    library="$target_dir/$rust_target/release/libpurl_nym_native.so"
    for root in "$workspace" "$cargo_home" "$registry" "$output" "$target_dir" "${build_dir:-}"; do
        if [[ -n "$root" ]] && LC_ALL=C rg -aFq -- "$root/" "$library"; then
            printf 'The Nym library (%s) still contains a local build path.\n' "$android_abi" >&2
            exit 1
        fi
    done
    "$toolchain/llvm-readelf" -h -l -W "$library"
    "$toolchain/llvm-nm" --dynamic --defined-only "$library" | rg 'Java_crypto_crab_app_purl_nym_NymNative_'
    sha256sum "$library"
    mkdir -p "$output/jni/$android_abi"
    cp "$library" "$output/jni/$android_abi/"
done
# Import the verified classes only. Keep pURL's existing application network policy.
unzip -p "$verifier" classes.jar > "$output/verifier.jar"
