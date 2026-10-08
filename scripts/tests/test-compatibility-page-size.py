#!/usr/bin/env python3
"""Strict auxv receipts and bounded observation, using synthetic bytes and command results only."""
import importlib.util
from pathlib import Path
import struct
import subprocess
import unittest

spec = importlib.util.spec_from_file_location("page_size", Path(__file__).parents[1] / "compatibility-page-size.py")
page_size = importlib.util.module_from_spec(spec)
spec.loader.exec_module(page_size)


def auxv(word_bytes, pairs):
    return b"".join(struct.pack("<" + ("II" if word_bytes == 4 else "QQ"), *pair) for pair in pairs)


class PageSizeTest(unittest.TestCase):
    def test_valid_32_and_64_bit_vectors_are_observed_independently(self):
        for width, value in ((4, 4096), (8, 16384)):
            with self.subTest(width=width):
                payload = auxv(width, [(3, 0x1000), (6, value), (11, 2000), (0, 0)])
                self.assertEqual((value, width), page_size.decode_auxv(payload))

    def test_missing_duplicate_and_conflicting_page_entries_refuse(self):
        for pairs in ([(3, 0x1000), (0, 0)], [(6, 4096), (6, 4096), (0, 0)],
                      [(6, 4096), (6, 16384), (0, 0)]):
            with self.subTest(pairs=pairs):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.decode_auxv(auxv(8, pairs))

    def test_corrupt_pair_alignment_and_unknown_text_refuse(self):
        good = auxv(8, [(6, 4096), (0, 0)])
        for payload in (b"", good[:-1], good + b"x", b"/system/bin/sh: unavailable\n",
                        b"x" * (page_size.MAX_AUXV_BYTES + 1)):
            with self.subTest(size=len(payload)):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.decode_auxv(payload)

    def test_missing_nonzero_early_and_trailing_terminators_refuse(self):
        for pairs in ([(6, 4096)], [(6, 4096), (0, 1)],
                      [(0, 0), (6, 4096), (0, 0)], [(6, 4096), (0, 0), (0, 0)],
                      [(6, 4096), (0, 0), (11, 2000)]):
            with self.subTest(pairs=pairs):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.decode_auxv(auxv(8, pairs))

    def test_invalid_page_values_and_wrong_endianness_refuse(self):
        for value in (0, 1000, 8193, 131072):
            with self.subTest(value=value):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.decode_auxv(auxv(8, [(6, value), (0, 0)]))
        with self.assertRaises(page_size.PageSizeUnavailable):
            page_size.decode_auxv(struct.pack(">QQQQ", 6, 4096, 0, 0))

    def test_successful_getconf_uses_actual_value_without_auxv(self):
        calls = []
        def runner(command, **options):
            calls.append((command, options))
            return subprocess.CompletedProcess(command, 0, b"16384\r\n", b"")
        observed, evidence = page_size.observe("adb-fixture", "serial-fixture", runner=runner)
        self.assertEqual(16384, observed)
        self.assertEqual("getconf", evidence["source"])
        self.assertEqual(["adb-fixture", "-s", "serial-fixture", "shell", "getconf", "PAGE_SIZE"], calls[0][0])
        self.assertEqual(1, len(calls))
        self.assertLessEqual(calls[0][1]["timeout"], 5)

    def test_missing_getconf_reads_binary_auxv_with_remaining_budget(self):
        calls = []
        times = iter((0, 0.5, 1.5))
        def runner(command, **options):
            calls.append((command, options))
            return subprocess.CompletedProcess(command, 127, b"", b"getconf: not found") if len(calls) == 1 else (
                    subprocess.CompletedProcess(command, 0, auxv(8, [(6, 4096), (0, 0)]), b""))
        observed, evidence = page_size.observe("adb-fixture", "serial-fixture", runner=runner, clock=lambda: next(times))
        self.assertEqual(4096, observed)
        self.assertEqual(8, evidence["auxvNativeWordBytes"])
        self.assertEqual("auxv", evidence["source"])
        self.assertEqual(["adb-fixture", "-s", "serial-fixture", "exec-out", "cat", "/proc/self/auxv"], calls[1][0])
        self.assertEqual(4.5, calls[0][1]["timeout"])
        self.assertEqual(3.5, calls[1][1]["timeout"])

    def test_successful_malformed_getconf_is_not_hidden_by_fallback(self):
        for output in (b"", b"4096 16384", b"size=4096", b"1000", b"\xff", b"4" * 129):
            calls = []
            def runner(command, **options):
                calls.append(command)
                return subprocess.CompletedProcess(command, 0, output, b"")
            with self.subTest(output=output[:20]):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.observe("adb", "serial", runner=runner)
                self.assertEqual(1, len(calls))

    def test_timeout_does_not_invent_value_or_fallback(self):
        calls = []
        def runner(command, **options):
            calls.append(command)
            raise subprocess.TimeoutExpired(command, options["timeout"])
        with self.assertRaisesRegex(page_size.PageSizeUnavailable, "timed out"):
            page_size.observe("adb", "serial", runner=runner)
        self.assertEqual(1, len(calls))

    def test_fallback_timeout_or_deadline_expiry_refuses(self):
        for deadline_expired in (False, True):
            calls = []
            times = iter((0, 0, 6 if deadline_expired else 1))
            def runner(command, **options):
                calls.append(command)
                if len(calls) == 1: return subprocess.CompletedProcess(command, 127, b"", b"")
                raise subprocess.TimeoutExpired(command, options["timeout"])
            with self.subTest(deadline_expired=deadline_expired):
                with self.assertRaises(page_size.PageSizeUnavailable):
                    page_size.observe("adb", "serial", runner=runner, clock=lambda: next(times))
                self.assertEqual(1 if deadline_expired else 2, len(calls))

    def test_failed_auxv_command_never_accepts_its_apparent_payload(self):
        results = iter((subprocess.CompletedProcess([], 127, b"", b""),
                        subprocess.CompletedProcess([], 1, auxv(8, [(6, 4096), (0, 0)]), b"")))
        with self.assertRaisesRegex(page_size.PageSizeUnavailable, "command failed"):
            page_size.observe("adb", "serial", runner=lambda *args, **kwargs: next(results))

    def test_requested_value_is_only_a_comparison_not_a_decoder_guess(self):
        observed, width = page_size.decode_auxv(auxv(8, [(6, 4096), (0, 0)]))
        self.assertEqual(8, width)
        with self.assertRaisesRegex(page_size.PageSizeUnavailable, "differs"):
            page_size.require_expected(observed, 16384)
        page_size.require_expected(observed, 4096)


if __name__ == "__main__":
    unittest.main()
