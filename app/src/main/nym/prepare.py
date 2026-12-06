#!/usr/bin/env python3
"""Prepare the ordinary Android library from verified Nym crate archives."""

import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tarfile


CRATE_ARCHIVES = {
    "cosmrs-0.22.0": "34e74fa7a22930fe0579bef560f2d64b78415d4c47b9dd976c0635136809471d",
    "cosmos-sdk-proto-0.27.0": "95ac39be7373404accccaede7cc1ec942ccef14f0ca18d209967a756bf1dbb1f",
    "nym-api-requests-3.0.1": "061d4fee16e8e64ea754e617f89dd2012161a764613a48bbe5d23321cf2a5fb6",
    "nym-sqlcipher-3.0.1": "4eed720f77b7696297b770c0a305ee181a3e877a68c452376b725b6b458afedb",
    "nym-validator-client-3.0.1": "7e16fe751dfaad4ba564c8f75a0093b65454221ce26bd0e2bc555326f97d886b",
    "nym-sdk-3.0.1": "d13fd4376589a7e999c0bcf867b7d1170fbae85a051bcbe31d64a21abe89c409",
    "nym-socks5-client-core-3.0.1": "a0018400fdb1c58a18ab3ca8eb8496fa860c396a46cf3b6924f5efb02b237e77",
}
ROOT = Path(__file__).resolve().parent


def prepare(cache, output):
    for crate, checksum in CRATE_ARCHIVES.items():
        archive = cache / f"{crate}.crate"
        if hashlib.sha256(archive.read_bytes()).hexdigest() != checksum:
            raise ValueError(f"Checksum mismatch for {crate}")
        with tarfile.open(archive, "r:gz") as source:
            source.extractall(output, filter="data")

    for patch in ("listener-receipt.patch", "numeric-socks-address.patch",
                  "requester-directory-check.patch", "entry-gateway-catalog.patch",
                  "release-dependency-versions.patch"):
        subprocess.run(["patch", "--batch", "--forward", "--fuzz=0", "-p1", "-i",
                        str(ROOT / "patches" / patch)], cwd=output, check=True)
    for name in ("Cargo.toml", "Cargo.lock"):
        shutil.copyfile(ROOT / name, output / name)
    shutil.copytree(ROOT / "src", output / "src")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cache", type=Path, help="Cargo registry archive directory")
    parser.add_argument("output", type=Path, help="New build directory outside the sources")
    args = parser.parse_args()
    args.output.mkdir(parents=True)
    prepare(args.cache, args.output)
