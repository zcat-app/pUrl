#!/usr/bin/env python3
"""Stage pURL's native-only Realm replacement as a local Maven artifact."""

import argparse
from hashlib import sha256
import json
from pathlib import Path
import platform
import subprocess
from tempfile import TemporaryDirectory
import xml.etree.ElementTree as ET
from zipfile import ZipFile

GROUP = "crypto.crab.app.purl.vendor.realm"
ARTIFACT = "realm-android-library"
VERSION = "10.19.0-purl-openssl3510"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64")
UPSTREAM_AAR = "2a54afec5cdf79240037707accbf1b964ee06290b83fc1ed1748352d3faebc58"
UPSTREAM_POM = "d3edca29a9db069da94021b46ffe33081cfd82acd7b4804acf686b87517b2fc7"


def digest(data):
    return sha256(data).hexdigest()


def inspect(llvm, library):
    symbols = subprocess.check_output(
        [llvm / "llvm-nm", "--dynamic", "--defined-only", library], text=True
    )
    defined = [line.split()[-1] for line in symbols.splitlines() if line.strip()]
    jni = sorted(name for name in defined if name.startswith("Java_") or name == "JNI_OnLoad")
    if not jni:
        raise ValueError(f"No JNI exports in {library}")
    headers = subprocess.check_output([llvm / "llvm-readelf", "-h", "-l", "-W", library], text=True)
    identity = tuple(
        line.split(":", 1)[1].strip()
        for line in headers.splitlines() if line.strip().startswith(("Class:", "Machine:"))
    )
    loads = [int(line.split()[-1], 16) for line in headers.splitlines() if line.lstrip().startswith("LOAD ")]
    dynamic = subprocess.check_output([llvm / "llvm-readelf", "-d", library], text=True)
    linked = sorted(line.split("[", 1)[1].split("]", 1)[0] for line in dynamic.splitlines()
                    if "(NEEDED)" in line)
    return jni, identity, loads, linked


def assemble(source_aar, source_pom, build_root, ndk, repository):
    if digest(source_aar.read_bytes()) != UPSTREAM_AAR or digest(source_pom.read_bytes()) != UPSTREAM_POM:
        raise ValueError("Expected the pinned upstream Realm Java 10.19.0 AAR and POM")
    host = {"Linux": "linux-x86_64", "Darwin": "darwin-x86_64"}[platform.system()]
    llvm = ndk / "toolchains/llvm/prebuilt" / host / "bin"
    folder = repository.joinpath(*GROUP.split("."), ARTIFACT, VERSION)
    folder.mkdir(parents=True, exist_ok=True)
    receipt = {}
    replacement = {}
    with TemporaryDirectory() as temporary, ZipFile(source_aar) as upstream:
        for abi in ABIS:
            member = f"jni/{abi}/librealm-jni.so"
            original = Path(temporary) / f"{abi}.so"
            original.write_bytes(upstream.read(member))
            rebuilt = build_root / f"jni-{abi}/librealm-jni.so"
            binary = rebuilt.read_bytes()
            exports, identity, alignments, linked = inspect(llvm, rebuilt)
            original_exports, original_identity, _, original_linked = inspect(llvm, original)
            if exports != original_exports or identity != original_identity or linked != original_linked:
                raise ValueError(f"Realm JNI interface changed for {abi}")
            if not alignments or min(alignments) < 16384:
                raise ValueError(f"Realm JNI ELF alignment is below 16 KiB for {abi}")
            if b"3.5.10\0" not in binary or b"3.0.8\0" in binary:
                raise ValueError(f"Realm JNI OpenSSL version mismatch for {abi}")
            replacement[member] = binary
            receipt[abi] = {
                "sha256": digest(binary),
                "jni_exports_matched": len(exports),
                "elf_load_alignment": min(alignments),
                "system_libraries": linked,
            }
        artifact = folder / f"{ARTIFACT}-{VERSION}.aar"
        partial = artifact.with_suffix(".aar.part")
        with ZipFile(partial, "w") as candidate:
            for entry in upstream.infolist():
                if entry.filename.startswith("jni/") and entry.filename not in replacement:
                    continue
                content = replacement.get(entry.filename)
                candidate.writestr(entry, upstream.read(entry) if content is None else content)
        partial.replace(artifact)

    namespace = "http://maven.apache.org/POM/4.0.0"
    ET.register_namespace("", namespace)
    pom = ET.parse(source_pom)
    pom.getroot().find(f"{{{namespace}}}groupId").text = GROUP
    pom.getroot().find(f"{{{namespace}}}version").text = VERSION
    pom.write(folder / f"{ARTIFACT}-{VERSION}.pom", encoding="utf-8", xml_declaration=True)
    (folder / "native-verification.json").write_text(json.dumps({
        "coordinate": f"{GROUP}:{ARTIFACT}:{VERSION}",
        "aar_sha256": digest(artifact.read_bytes()),
        "openssl": "3.5.10",
        "upstream_aar_sha256": UPSTREAM_AAR,
        "abis": receipt,
    }, indent=2) + "\n")
    return artifact


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--upstream-aar", type=Path, required=True)
    parser.add_argument("--upstream-pom", type=Path, required=True)
    parser.add_argument("--build-root", type=Path, required=True)
    parser.add_argument("--ndk", type=Path, required=True)
    parser.add_argument("--repository", type=Path, required=True)
    args = parser.parse_args()
    print(assemble(args.upstream_aar, args.upstream_pom, args.build_root, args.ndk, args.repository))
