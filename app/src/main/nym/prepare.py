#!/usr/bin/env python3
"""Prepare the P-063 native sources from P-061's verified registry archives."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tarfile
import tomllib


CRATES = ("nym-sdk-1.21.6", "nym-socks5-client-core-1.21.6")
ROOT = Path(__file__).resolve().parent
P061_LOCK = ROOT.parents[3] / "tools/nym-prototype/native/Cargo.lock"
P061_LOCK_SHA256 = "891ee582b76db3534df651e4b6efc1f647f7517a95d0121235959c804439d5db"


def prepare(cache, output):
    source_lock = P061_LOCK.read_bytes()
    if hashlib.sha256(source_lock).hexdigest() != P061_LOCK_SHA256:
        raise ValueError("P-061 Cargo lock changed")
    lock = tomllib.loads(source_lock.decode("utf-8"))
    for crate in CRATES:
        name, version = crate.rsplit("-", 1)
        packages = [p for p in lock["package"] if p["name"] == name and p["version"] == version]
        if len(packages) != 1:
            raise ValueError(f"Expected one locked package for {crate}")
        archive = cache / f"{crate}.crate"
        if hashlib.sha256(archive.read_bytes()).hexdigest() != packages[0]["checksum"]:
            raise ValueError(f"Checksum mismatch for {crate}")
        with tarfile.open(archive, "r:gz") as source:
            source.extractall(output, filter="data")

    (output / "Cargo.lock").write_bytes(source_lock)
    for patch in ("cargo-lock.patch", "listener-receipt.patch", "numeric-socks-address.patch",
                  "requester-directory-check.patch", "entry-gateway-catalog.patch"):
        subprocess.run(["patch", "--batch", "--forward", "--fuzz=0", "-p1", "-i",
                        str(ROOT / "patches" / patch)], cwd=output, check=True)
    shutil.copyfile(ROOT / "Cargo.toml", output / "Cargo.toml")
    shutil.copytree(ROOT / "src", output / "src")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cache", type=Path, help="Cargo registry archive directory")
    parser.add_argument("output", type=Path, help="New build directory outside the sources")
    args = parser.parse_args()
    args.output.mkdir(parents=True)
    prepare(args.cache, args.output)
