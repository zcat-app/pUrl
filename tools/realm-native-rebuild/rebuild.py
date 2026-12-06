#!/usr/bin/env python3
"""Build Realm JNI from the pinned upstream archives using OpenSSL 3.5.10."""

import argparse
from hashlib import sha256
from pathlib import Path
import os
import subprocess
import tarfile

from assemble import ABIS, UPSTREAM_AAR, assemble

HERE = Path(__file__).resolve().parent
SOURCES = {
    "java": ("realm-java-0ab8d6961afb038d0e0c69478de45dda3958d641",
             "20d333bea3d3d872c90ca11aa0509e571c9dfe76ba54932a7dba4f94dffafb27"),
    "core": ("realm-core-5533505d18fda93a7a971d58a191db5005583c92",
             "1fde58e16c5ab5302870802449202ed759b8a7d1c6891bd71dca575c3f668f2c"),
    "catch": ("Catch2-3f0283de7a9c43200033da996ff9093be3ac84dc", "a751e21174f64d60aba9b5c8a67a16909bde25fee64f44315c26f6bf91350edb"),
    "openssl": ("openssl-938b2b47eb2a7c2d12fd0f23aa14b560249883ca",
                "d02b6e969838d102887af8f3956e2710472dae2a070b4d943f5c76d1885a5672"),
}
OPENSSL_TARGETS = ("android-arm64", "android-arm", "android-x86_64")


def command(args, **kwargs):
    subprocess.run(args, check=True, **kwargs)


def unpack(inputs, work):
    result = {}
    for key, (name, expected) in SOURCES.items():
        archive = inputs / f"{name}.tar.gz"
        with archive.open("rb") as source:
            data = source.read()
        if sha256(data).hexdigest() != expected:
            raise ValueError(f"Realm source input does not match the recorded SHA-256: {archive.name}")
        with tarfile.open(archive, "r:gz") as source:
            source.extractall(work, filter="data")
        result[key] = work / name
    return result


def submodule(path, target):
    if path.exists():
        path.rmdir()
    path.symlink_to(target, target_is_directory=True)


def headers(javac, java, aar, classpath, work):
    from zipfile import ZipFile

    if sha256(aar.read_bytes()).hexdigest() != UPSTREAM_AAR:
        raise ValueError("JNI headers require the original pinned Realm AAR")
    realm = java / "realm/realm-library"
    original_classes = work / "realm-classes.jar"
    with ZipFile(aar) as source:
        original_classes.write_bytes(source.read("classes.jar"))
    sources = sorted((realm / "src/main/java").rglob("*.java"))
    destination = realm / "build/intermediates/javac/baseRelease/jni_include"
    destination.mkdir(parents=True)
    classes = work / "java-classes"
    classes.mkdir()
    command([
        javac, "-proc:none", "-classpath", os.pathsep.join(map(str, [*classpath, original_classes])),
        "-h", destination, "-d", classes, *sources,
    ])
    return realm / "src/main/cpp"


def build(args):
    work = args.work.resolve()
    work.mkdir(parents=True, exist_ok=False)
    ndk = args.ndk.resolve()
    if "Pkg.Revision = 30.0.16248370" not in (ndk / "source.properties").read_text():
        raise ValueError("Realm rebuild requires the pinned Android NDK r30")
    llvm = ndk / "toolchains/llvm/prebuilt/linux-x86_64/bin"
    if not (llvm / "clang").is_file():
        raise ValueError("The Realm rebuild recipe requires the Linux x86-64 Android NDK")
    sources = unpack(args.sources, work)
    submodule(sources["core"] / "external/catch", sources["catch"])
    submodule(sources["java"] / "realm/realm-library/src/main/cpp/realm-core", sources["core"])
    command(["patch", "--batch", "--fuzz=0", "-p1", "-i", HERE / "libcxx-pod-markers.patch"],
            cwd=sources["core"])
    java = args.jdk.resolve() / "bin"
    cpp = headers(java / "javac", sources["java"], args.upstream_aar,
                  [item.resolve() for item in args.classpath], work)
    env = dict(os.environ, JAVA_HOME=str(java.parent), ANDROID_NDK_ROOT=str(ndk))
    env["PATH"] = os.pathsep.join([str(llvm), str(java), env.get("PATH", "")])
    for abi, target in zip(ABIS, OPENSSL_TARGETS):
        openssl = work / f"openssl-{abi}"
        openssl.mkdir()
        install = work / f"install-{abi}"
        command([
            "perl", sources["openssl"] / "Configure", target, "-D__ANDROID_API__=30",
            f"--prefix={install}", "--libdir=lib", "no-shared", "no-tests",
        ], cwd=openssl, env=env)
        for action in ("build_libs", "install_dev"):
            command(["make", "-j2", action], cwd=openssl, env=env)
        jni = work / f"jni-{abi}"
        command([
            args.cmake, "-S", cpp, "-B", jni, "-G", "Unix Makefiles",
            f"-DCMAKE_TOOLCHAIN_FILE={ndk}/build/cmake/android.toolchain.cmake",
            f"-DANDROID_ABI={abi}", "-DANDROID_PLATFORM=android-30", "-DANDROID_STL=c++_static",
            "-DCMAKE_BUILD_TYPE=Release", "-DREALM_FLAVOR=base", "-DREALM_JAVA_BUILD_CORE_FROM_SOURCE=ON",
            "-DREALM_USE_SYSTEM_OPENSSL=ON", "-DOPENSSL_USE_STATIC_LIBS=TRUE",
            f"-DOPENSSL_ROOT_DIR={install}", f"-DOPENSSL_INCLUDE_DIR={install}/include",
            f"-DOPENSSL_CRYPTO_LIBRARY={install}/lib/libcrypto.a",
            f"-DOPENSSL_SSL_LIBRARY={install}/lib/libssl.a",
            "-DCMAKE_POLICY_VERSION_MINIMUM=3.10",
        ], env=env)
        command([args.cmake, "--build", jni, "--target", "realm-jni", "--parallel", "2"], env=env)
    print(assemble(args.upstream_aar, args.upstream_pom, work, ndk, args.repository))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("sources", "work", "ndk", "jdk", "cmake", "upstream-aar", "upstream-pom", "repository"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    parser.add_argument("--classpath", type=Path, nargs="+", required=True)
    build(parser.parse_args())
