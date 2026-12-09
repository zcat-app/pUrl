#!/usr/bin/env python3
"""Pure verifier refusal/control tests. Mocks do not prove SDK signature verification."""
import argparse
import importlib.util
import json
from pathlib import Path
import struct
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("release_verify", Path(__file__).with_name("release-verify.py"))
verifier = importlib.util.module_from_spec(spec)
spec.loader.exec_module(verifier)
CERT = "a" * 64
BADGING = "package: name='crypto.crab.app.purl' versionCode='10' versionName='1.2.0'\nminSdkVersion:'30'\ntargetSdkVersion:'36'\n"
MANIFEST = "  E: manifest\n    E: application\n      A: android:extractNativeLibs(0x1)=false\n      E: activity\n"
SIGNER = f"Verified using v2 scheme (APK Signature Scheme v2): true\nNumber of signers: 1\nSigner #1 certificate DN: CN=Synthetic Test\nSigner #1 certificate SHA-256 digest: {CERT}\n"


def elf(abi, alignment=16384):
    category, machine = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86": (1, 3), "x86_64": (2, 62)}[abi]
    blob = bytearray(120)
    blob[:6] = b"\x7fELF" + bytes((category, 1))
    struct.pack_into("<H", blob, 18, machine)
    struct.pack_into("<Q", blob, 32, 64)
    struct.pack_into("<HH", blob, 54, 56, 1)
    struct.pack_into("<I", blob, 64, 1)
    struct.pack_into("<Q", blob, 112, alignment)
    return blob


class PureChecks(unittest.TestCase):
    def test_digest_rejects_malformed(self):
        for value in ("", "a" * 63, "g" * 64):
            with self.subTest(value=value), self.assertRaises(verifier.Refusal):
                verifier.fingerprint(value)

    def test_colon_fingerprint(self):
        self.assertEqual(verifier.fingerprint(":".join(["AA"] * 32)), CERT)

    def test_missing_package_or_sdk_refused(self):
        for text in (BADGING.replace("minSdkVersion", "wrong"), BADGING.replace("package:", "wrong:")):
            with self.subTest(text=text), self.assertRaises(verifier.Refusal):
                verifier.badging(text)

    def test_manifest_negative_flags_and_instrumentation(self):
        for field in ("debuggable", "testOnly"):
            for value in ("true", "0xffffffff", "@0x7f01"):
                with self.subTest(field=field, value=value), self.assertRaises(verifier.Refusal):
                    verifier.manifest(MANIFEST.replace("      E: activity", f"      A: android:{field}(0x2)={value}\n      E: activity"))
        with self.assertRaises(verifier.Refusal):
            verifier.manifest(MANIFEST + "    E: instrumentation\n")

    def test_manifest_missing_application_and_packaging_refused(self):
        for text in ("", MANIFEST.replace("false", "true"), MANIFEST.replace("application", "other")):
            with self.subTest(text=text), self.assertRaises(verifier.Refusal):
                verifier.manifest(text)

    def test_debug_certificate_rejected_even_when_expected(self):
        with self.assertRaisesRegex(verifier.Refusal, "Android Debug"):
            verifier.signer(SIGNER.replace("Synthetic Test", "Android Debug"), CERT)

    def test_wrong_missing_multisigner_or_no_v2_refused(self):
        for text in (SIGNER.replace(CERT, "b" * 64), SIGNER.replace("Number of signers: 1", "Number of signers: 2"),
                     SIGNER.replace("true", "false"), SIGNER.replace("certificate DN:", "subject:")):
            with self.subTest(text=text), self.assertRaises(verifier.Refusal):
                verifier.signer(text, CERT)

    def test_elf_under_alignment_bad_table_or_misalignment_refused(self):
        mutations = [elf("x86_64", 4096), elf("x86_64", 24000), bytearray(b"not ELF")]
        misaligned = elf("x86_64")
        struct.pack_into("<Q", misaligned, 72, 1)
        mutations.append(misaligned)
        table = elf("x86_64")
        struct.pack_into("<Q", table, 32, 1000)
        mutations.append(table)
        for value in mutations:
            with self.subTest(value=value), self.assertRaises(verifier.Refusal):
                verifier.elf_alignment(value)

    def test_native_missing_retired_abi_compressed_or_wrong_machine_refused(self):
        with tempfile.TemporaryDirectory() as directory:
            for mutation in ("missing", "retired_abi", "compressed", "wrong_machine"):
                apk = Path(directory) / (mutation + ".apk")
                with zipfile.ZipFile(apk, "w") as archive:
                    for abi in sorted(verifier.ABIS):
                        for library in sorted(verifier.LIBRARIES):
                            if mutation == "missing" and abi == "armeabi-v7a":
                                continue
                            blob = elf("x86_64" if mutation == "wrong_machine" and abi == "arm64-v8a" else abi)
                            archive.writestr(f"lib/{abi}/{library}", blob,
                                             compress_type=zipfile.ZIP_DEFLATED if mutation == "compressed" else zipfile.ZIP_STORED)
                    if mutation == "retired_abi":
                        archive.writestr("lib/x86/libtor.so", elf("x86"))
                with self.subTest(mutation=mutation), self.assertRaises(verifier.Refusal):
                    verifier.native_libraries(apk)

    def test_nym_inventory_requires_all_supported_abis_in_selected_mode(self):
        with tempfile.TemporaryDirectory() as directory:
            for case, nym_entries in (
                ("none", set()),
                ("all_abis", verifier.NYM_NATIVES),
                ("arm64_only", {"lib/arm64-v8a/libpurl_nym_native.so"}),
                ("x86_64_only", {"lib/x86_64/libpurl_nym_native.so"}),
            ):
                apk = Path(directory) / f"candidate-{case}.apk"
                with zipfile.ZipFile(apk, "w") as archive:
                    for abi in sorted(verifier.ABIS):
                        for library in sorted(verifier.LIBRARIES):
                            archive.writestr(f"lib/{abi}/{library}", elf(abi))
                    for entry in sorted(nym_entries):
                        archive.writestr(entry, elf(entry.split("/")[1]))
                with self.subTest(case=case):
                    if not nym_entries:
                        self.assertEqual(len(verifier.native_libraries(apk)), 24)
                    else:
                        with self.assertRaises(verifier.Refusal):
                            verifier.native_libraries(apk)
                    if nym_entries == verifier.NYM_NATIVES:
                        libraries = verifier.native_libraries(apk, with_nym_native=True)
                        self.assertEqual(len(libraries), 27)
                        self.assertEqual(libraries["lib/arm64-v8a/libpurl_nym_native.so"]["elf_load_alignment"], 16384)
                        self.assertEqual(libraries["lib/x86_64/libpurl_nym_native.so"]["elf_load_alignment"], 16384)
                        self.assertEqual(libraries["lib/armeabi-v7a/libpurl_nym_native.so"]["elf_load_alignment"],
                                         "32-bit; 16 KiB runtime not claimed")
                    else:
                        with self.assertRaises(verifier.Refusal):
                            verifier.native_libraries(apk, with_nym_native=True)


class FlowChecks(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.directory = Path(self.temporary.name)
        apk = self.directory / "purl-1.2.0.apk"
        with zipfile.ZipFile(apk, "w") as archive:
            for abi in sorted(verifier.ABIS):
                for library in sorted(verifier.LIBRARIES):
                    archive.writestr(f"lib/{abi}/{library}", elf(abi))
        tools = self.directory / "tools"
        tools.mkdir()
        for tool in ("aapt2", "apksigner", "zipalign"):
            path = tools / tool
            path.write_text("synthetic mocked tool")
            path.chmod(0o700)
        self.args = argparse.Namespace(apk=apk, build_tools=tools, version_code=10, version_name="1.2.0",
                                       cert_sha256=CERT, apk_sha256=verifier.digest(apk), source_commit="c" * 40,
                                       out_dir=self.directory / "public", with_nym_native=False)

    def tearDown(self):
        self.temporary.cleanup()

    def sdk(self, tool, *arguments):
        if tool.name == "apksigner":
            if "--min-sdk-version" in arguments:
                self.assertEqual(arguments[arguments.index("--min-sdk-version") + 1], "30")
                self.assertEqual(arguments[arguments.index("--max-sdk-version") + 1], "30")
                self.assertIn("-Werr", arguments)
            else:
                self.assertNotIn("--max-sdk-version", arguments)
                self.assertIn("-Werr", arguments)
            return SIGNER
        if tool.name == "aapt2":
            return MANIFEST if "xmltree" in arguments else BADGING
        return ""

    def test_success_receipt_and_checksum_identify_exact_snapshot(self):
        with patch.object(verifier, "run", side_effect=self.sdk):
            receipt = verifier.verify(self.args)
        self.assertEqual(receipt["apk_sha256"], self.args.apk_sha256)
        self.assertFalse(receipt["publication_authorized"])
        self.assertEqual(len(receipt["native_libraries"]), 24)
        self.assertEqual(receipt["api30_certificate_sha256"], CERT)
        self.assertEqual(json.loads((self.args.out_dir / "verification.json").read_text()), receipt)
        self.assertEqual((self.args.out_dir / "SHA256SUMS").read_text(), f"{self.args.apk_sha256}  purl-1.2.0.apk\n")

    def test_v3_scheme_on_api30_is_accepted_and_v1_only_is_refused(self):
        v3_signer = (
            "Verified using v1 scheme (JAR signing): false\n"
            "Verified using v2 scheme (APK Signature Scheme v2): false\n"
            "Verified using v3 scheme (APK Signature Scheme v3): true\n"
            "Number of signers: 1\n"
            "Signer #1 certificate DN: CN=Synthetic Test\n"
            f"Signer #1 certificate SHA-256 digest: {CERT}\n"
        )
        self.assertEqual(verifier.signer(v3_signer, CERT), CERT)
        v1_only = (
            "Verified using v1 scheme (JAR signing): true\n"
            "Verified using v2 scheme (APK Signature Scheme v2): false\n"
            "Verified using v3 scheme (APK Signature Scheme v3): false\n"
            "Number of signers: 1\n"
            "Signer #1 certificate DN: CN=Synthetic Test\n"
            f"Signer #1 certificate SHA-256 digest: {CERT}\n"
        )
        with self.assertRaises(verifier.Refusal):
            verifier.signer(v1_only, CERT)

    def test_identity_and_freeze_failures_create_no_evidence(self):
        for field, value in (("version_code", 9), ("cert_sha256", "b" * 64), ("apk_sha256", "0" * 64),
                             ("source_commit", "main"), ("version_name", "1.2.0-rc1")):
            original = getattr(self.args, field)
            setattr(self.args, field, value)
            try:
                with self.subTest(field=field), patch.object(verifier, "run", side_effect=self.sdk), self.assertRaises(verifier.Refusal):
                    verifier.verify(self.args)
                self.assertFalse(self.args.out_dir.exists())
            finally:
                setattr(self.args, field, original)

    def test_existing_receipt_directory_is_preserved(self):
        self.args.out_dir.mkdir()
        marker = self.args.out_dir / "existing"
        marker.write_text("preserve")
        with self.assertRaises(verifier.Refusal):
            verifier.verify(self.args)
        self.assertEqual(marker.read_text(), "preserve")

    def test_zipalign_failure_leaves_no_success_evidence(self):
        def failing(tool, *arguments):
            if tool.name == "zipalign":
                raise verifier.Refusal("synthetic misalignment")
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=failing), self.assertRaises(verifier.Refusal):
            verifier.verify(self.args)
        self.assertFalse(self.args.out_dir.exists())

    def test_wrong_package_or_sdk_contract_is_refused(self):
        for text in (BADGING.replace(verifier.PACKAGE, "other.package"),
                     BADGING.replace("minSdkVersion:'30'", "minSdkVersion:'26'"),
                     BADGING.replace("minSdkVersion:'30'", "minSdkVersion:'28'"),
                     BADGING.replace("targetSdkVersion:'36'", "targetSdkVersion:'35'")):
            def wrong(tool, *arguments):
                return text if tool.name == "aapt2" and "badging" in arguments else self.sdk(tool, *arguments)
            with self.subTest(text=text), patch.object(verifier, "run", side_effect=wrong), self.assertRaises(verifier.Refusal):
                verifier.verify(self.args)
            self.assertFalse(self.args.out_dir.exists())

    def test_valid_v3_rotation_with_different_api30_signer_is_refused(self):
        def rotated(tool, *arguments):
            if tool.name == "apksigner":
                if "--max-sdk-version" in arguments:
                    return SIGNER.replace(CERT, "b" * 64)
                return SIGNER + "Verified using v3 scheme (APK Signature Scheme v3): true\n"
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=rotated), self.assertRaisesRegex(verifier.Refusal, "trusted certificate"):
            verifier.verify(self.args)
        self.assertFalse(self.args.out_dir.exists())

    def test_rotated_android_debug_api30_root_is_refused(self):
        def rotated(tool, *arguments):
            if tool.name == "apksigner" and "--max-sdk-version" in arguments:
                return SIGNER.replace("Synthetic Test", "Android Debug").replace(CERT, "b" * 64)
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=rotated), self.assertRaisesRegex(verifier.Refusal, "Android Debug"):
            verifier.verify(self.args)
        self.assertFalse(self.args.out_dir.exists())

    def test_api30_check_supplements_complete_manifest_range(self):
        with patch.object(verifier, "run", side_effect=self.sdk) as sdk:
            verifier.verify(self.args)
        calls = [call.args[1:] for call in sdk.call_args_list if call.args[0].name == "apksigner"]
        self.assertEqual(len(calls), 2)
        self.assertNotIn("--min-sdk-version", calls[0])
        self.assertNotIn("--max-sdk-version", calls[0])
        self.assertIn("--min-sdk-version", calls[1])
        self.assertIn("--max-sdk-version", calls[1])

    def test_api30_projection_rejects_every_warning(self):
        warning = "WARNING: APK Signature Scheme v2 signer #1: APK Signature Scheme v2 signer: 0 references unknown APK signature scheme ID: 3"
        self.assertEqual(verifier.api30_warnings(SIGNER), [])
        for text in (SIGNER + warning, SIGNER + "WARNING: unknown signature issue",
                     SIGNER + warning + "\n" + warning):
            with self.subTest(text=text), self.assertRaises(verifier.Refusal):
                verifier.api30_warnings(text)

    def test_api30_sdk_signature_failure_is_never_treated_as_warning(self):
        def failing(tool, *arguments):
            if tool.name == "apksigner" and "--max-sdk-version" in arguments:
                raise verifier.Refusal("SDK cryptographic verification failed")
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=failing), self.assertRaisesRegex(verifier.Refusal, "cryptographic"):
            verifier.verify(self.args)
        self.assertFalse(self.args.out_dir.exists())

    def test_full_range_sdk_failure_cannot_be_replaced_by_api30_success(self):
        signature_calls = []
        def failing(tool, *arguments):
            if tool.name == "apksigner":
                signature_calls.append(arguments)
                raise verifier.Refusal("Complete-range cryptographic verification failed")
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=failing), self.assertRaisesRegex(verifier.Refusal, "Complete-range"):
            verifier.verify(self.args)
        self.assertEqual(len(signature_calls), 1)
        self.assertIn("-Werr", signature_calls[0])
        self.assertNotIn("--max-sdk-version", signature_calls[0])
        self.assertFalse(self.args.out_dir.exists())

    def test_original_mutation_during_sdk_checks_is_detected(self):
        def mutating(tool, *arguments):
            if tool.name == "zipalign":
                with self.args.apk.open("ab") as stream:
                    stream.write(b"changed")
            return self.sdk(tool, *arguments)
        with patch.object(verifier, "run", side_effect=mutating), self.assertRaisesRegex(verifier.Refusal, "changed during"):
            verifier.verify(self.args)
        self.assertFalse(self.args.out_dir.exists())


if __name__ == "__main__":
    unittest.main()
