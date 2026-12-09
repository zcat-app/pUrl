#!/usr/bin/env python3
"""Offline pURL APK checks; never builds, signs, installs, or publishes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile

PACKAGE = "crypto.crab.app.purl"
ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64"}
LIBRARIES = {
    "libgojni.so", "libpurl_i2p_fd_guard.so", "libpurl_owned_fd_guard.so",
    "libpurl_owned_raster.so", "libpurl_owned_transfer.so", "libpurl_owned_ui.so",
    "librealm-jni.so", "libtor.so",
}
NYM_NATIVE_LIBRARY = "libpurl_nym_native.so"
NYM_NATIVES = {f"lib/{abi}/{NYM_NATIVE_LIBRARY}" for abi in ABIS}
MAX_APK_BYTES = 256 * 1024 * 1024


class Refusal(Exception):
    pass


def require(condition, reason):
    if not condition:
        raise Refusal(reason)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def fingerprint(value):
    value = value.replace(":", "").lower()
    require(re.fullmatch(r"[0-9a-f]{64}", value), "Expected a SHA-256 digest (64 hex digits).")
    return value


def run(tool, *arguments):
    try:
        result = subprocess.run([str(tool), *map(str, arguments)], capture_output=True,
                                text=True, timeout=60, env={**os.environ, "LC_ALL": "C"})
    except (OSError, subprocess.TimeoutExpired) as error:
        raise Refusal(f"{tool.name} could not finish.") from error
    require(result.returncode == 0, f"{tool.name} check failed; inspect the APK with the SDK tool locally.")
    require(len(result.stdout) < 2 * 1024 * 1024, f"{tool.name} output exceeds the verifier bound.")
    return result.stdout


def badging(text):
    package = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", text, re.M)
    minimum = re.search(r"^minSdkVersion:'([0-9]+)'$", text, re.M)
    target = re.search(r"^targetSdkVersion:'([0-9]+)'$", text, re.M)
    require(package and minimum and target, "SDK package/version/API facts are missing or unsupported.")
    return {"package": package[1], "version_code": int(package[2]), "version_name": package[3],
            "min_sdk": int(minimum[1]), "target_sdk": int(target[1])}


def manifest(text):
    require(not re.search(r"^\s*E: instrumentation\b", text, re.M), "An instrumentation APK cannot be distributed.")
    lines = text.splitlines()
    applications = [i for i, line in enumerate(lines) if re.match(r"\s*E: application\b", line)]
    require(len(applications) == 1, "Expected exactly one application manifest element.")
    start = applications[0]
    element_indent = len(lines[start]) - len(lines[start].lstrip())
    attributes = {}
    for line in lines[start + 1:]:
        stripped = line.lstrip()
        indent = len(line) - len(stripped)
        if stripped.startswith("E:"):
            break
        if indent <= element_indent:
            break
        match = re.search(r"android:(debuggable|testOnly|extractNativeLibs)\([^)]*\)=(\S+)", line)
        if match:
            require(match[1] not in attributes, "Duplicate release manifest flag.")
            attributes[match[1]] = match[2]
    for name in ("debuggable", "testOnly"):
        require(attributes.get(name, "false") in ("false", "0x00000000", "0"),
                f"Release manifest {name} must be false.")
    require(attributes.get("extractNativeLibs") in ("false", "0x00000000", "0"),
            "Expected the current uncompressed native-library packaging policy.")


def signer(text, expected):
    count = re.search(r"^Number of signers: ([0-9]+)$", text, re.M)
    certs = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F]+)$", text, re.M)
    subjects = re.findall(r"^Signer #[0-9]+ certificate DN: (.*)$", text, re.M)
    require(count and count[1] == "1" and len(certs) == 1 and len(subjects) == 1,
            "Expected one APK signer; rotation/multiple signers need a separate reviewed flow.")
    require(not re.search(r"\bAndroid Debug\b", subjects[0], re.I), "Android Debug signing is forbidden for distribution.")
    actual = fingerprint(certs[0])
    require(actual == expected, "APK signer does not match the independently trusted certificate SHA-256.")
    require(re.search(r"^Verified using v[23] scheme .*: true$", text, re.M),
            "APK signature scheme v2 or v3 is required by the current release policy.")
    return actual


def api30_warnings(text):
    warnings = [line.strip() for line in text.splitlines() if line.strip().startswith("WARNING:")]
    require(not warnings, "API 30 signature verification has unsupported warnings.")
    return warnings


def elf_alignment(blob):
    require(blob[:6] == b"\x7fELF\x02\x01", "64-bit native library is not the expected little-endian ELF64.")
    require(len(blob) >= 64, "Truncated ELF header.")
    offset = struct.unpack_from("<Q", blob, 32)[0]
    entry_size, count = struct.unpack_from("<HH", blob, 54)
    require(entry_size >= 56 and count > 0 and offset + entry_size * count <= len(blob), "Invalid ELF program table.")
    loads = []
    for index in range(count):
        entry = offset + index * entry_size
        if struct.unpack_from("<I", blob, entry)[0] == 1:
            file_offset, address = struct.unpack_from("<QQ", blob, entry + 8)
            alignment = struct.unpack_from("<Q", blob, entry + 48)[0]
            require(alignment >= 16384 and alignment & (alignment - 1) == 0
                    and file_offset % alignment == address % alignment,
                    "64-bit native LOAD alignment is below or incompatible with 16 KiB.")
            loads.append(alignment)
    require(loads, "Native ELF has no LOAD segments.")
    return min(loads)


def native_libraries(apk, *, with_nym_native=False):
    with zipfile.ZipFile(apk) as archive:
        entries = archive.infolist()
        require(len({entry.filename for entry in entries}) == len(entries), "APK contains duplicate ZIP names.")
        native = [entry for entry in entries if entry.filename.startswith("lib/") and entry.filename.endswith(".so")]
        expected = {f"lib/{abi}/{library}" for abi in ABIS for library in LIBRARIES}
        if with_nym_native:
            expected.update(NYM_NATIVES)
        require({entry.filename for entry in native} == expected, "APK native libraries differ from the selected universal ABI/library set.")
        result = {}
        for entry in native:
            require(entry.compress_type == zipfile.ZIP_STORED, "A native library is compressed despite extractNativeLibs=false.")
            require(entry.file_size <= MAX_APK_BYTES, "Native library exceeds the verifier bound.")
            blob = archive.read(entry)
            abi = entry.filename.split("/")[1]
            expected_class, expected_machine = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40),
                                                "x86_64": (2, 62)}[abi]
            require(len(blob) >= 20 and blob[:6] == b"\x7fELF" + bytes((expected_class, 1))
                    and struct.unpack_from("<H", blob, 18)[0] == expected_machine,
                    "Native ELF class/machine does not match its declared ABI.")
            result[entry.filename] = {"sha256": hashlib.sha256(blob).hexdigest(),
                                      "elf_load_alignment": elf_alignment(blob) if abi in {"arm64-v8a", "x86_64"} else "32-bit; 16 KiB runtime not claimed"}
        return result


def verify(args):
    apk = args.apk.resolve(strict=True)
    require(apk.is_file() and 0 < apk.stat().st_size <= MAX_APK_BYTES, "APK is missing, empty or exceeds 256 MiB.")
    require(re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", args.version_name), "Use the selected stable three-component version name.")
    require(apk.name == f"purl-{args.version_name}.apk", "Final asset must be named purl-<version>.apk.")
    require(args.version_code > 0, "Version code must be positive.")
    expected_cert, expected_apk = fingerprint(args.cert_sha256), fingerprint(args.apk_sha256)
    require(re.fullmatch(r"(?:[0-9a-f]{40}|[0-9a-f]{64})", args.source_commit), "Supply the full frozen source commit ID.")
    tools = {name: args.build_tools.resolve(strict=True) / name for name in ("aapt2", "apksigner", "zipalign")}
    require(all(tool.is_file() and os.access(tool, os.X_OK) for tool in tools.values()), "SDK Build Tools executables are missing.")
    require(digest(apk) == expected_apk, "APK bytes do not match the frozen expected SHA-256.")
    if args.out_dir:
        require(not args.out_dir.exists(), "Receipt output directory already exists; never overwrite release evidence.")
    with tempfile.TemporaryDirectory(prefix="purl-release-verify-") as temporary:
        snapshot = Path(temporary) / apk.name
        shutil.copyfile(apk, snapshot)
        require(digest(snapshot) == expected_apk, "APK changed while taking the verification snapshot.")
        facts = badging(run(tools["aapt2"], "dump", "badging", snapshot))
        require(facts == {"package": PACKAGE, "version_code": args.version_code,
                          "version_name": args.version_name, "min_sdk": 30, "target_sdk": 36},
                "APK package/version/API contract does not match the selected release.")
        manifest(run(tools["aapt2"], "dump", "xmltree", snapshot, "--file", "AndroidManifest.xml"))
        full_signature = run(tools["apksigner"], "verify", "--verbose", "--print-certs", "-Werr", snapshot)
        actual_cert = signer(full_signature, expected_cert)
        # Full-range verification authenticates valid lineages too. Its printed
        # certificate can be the latest v3 key while the minimum supported API uses another key.
        # Authenticate API 30 independently; this flow permits only one identity.
        api30_signature = run(tools["apksigner"], "verify", "--verbose", "--print-certs",
                              "--min-sdk-version", "30", "--max-sdk-version", "30", "-Werr", snapshot)
        projection_warnings = api30_warnings(api30_signature)
        api30_cert = signer(api30_signature, expected_cert)
        require(api30_cert == actual_cert, "API 30 and current APK signer identities differ; rotated signing needs a separate reviewed flow.")
        run(tools["zipalign"], "-c", "-P", "16", "4", snapshot)
        libraries = native_libraries(snapshot, with_nym_native=args.with_nym_native)
        require(digest(snapshot) == expected_apk and digest(apk) == expected_apk, "APK bytes changed during verification.")
    receipt = {"format": 1, "artifact_checks": "passed", "publication_authorized": False,
               "source_commit": args.source_commit, "source_to_binary_reproducibility": "not established",
               "apk": apk.name, "apk_sha256": expected_apk, "bytes": apk.stat().st_size,
               **facts, "certificate_sha256": actual_cert, "api30_certificate_sha256": api30_cert,
               "signature_verification": "complete manifest API range and authenticated API 30, both with -Werr",
               "api30_projection_warnings": projection_warnings,
               "zip_alignment": "zipalign -c -P 16 4", "native_libraries": libraries,
               "tools_sha256": {name: digest(tool) for name, tool in tools.items()},
               "runtime_and_old_to_new_update": "separate evidence required"}
    if args.out_dir:
        args.out_dir.mkdir(mode=0o700)
        try:
            (args.out_dir / "verification.json").write_text(json.dumps(receipt, indent=2) + "\n")
            (args.out_dir / "SHA256SUMS").write_text(f"{expected_apk}  {apk.name}\n")
        except Exception:
            shutil.rmtree(args.out_dir)
            raise
    return receipt


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--cert-sha256", required=True, help="Independently trusted signer, never inferred from this APK")
    parser.add_argument("--apk-sha256", required=True, help="Frozen final APK bytes")
    parser.add_argument("--source-commit", required=True, help="Recorded build source, not a reproducibility claim")
    parser.add_argument("--with-nym-native", action="store_true", help="Require the optional Nym libraries (arm64-v8a, armeabi-v7a, x86_64) in the release inventory")
    parser.add_argument("--out-dir", type=Path, help="New explicit public receipt/checksum directory; optional")
    args = parser.parse_args()
    try:
        print(json.dumps(verify(args), indent=2))
    except (Refusal, OSError, ValueError, zipfile.BadZipFile, struct.error) as error:
        print(f"REFUSED: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
