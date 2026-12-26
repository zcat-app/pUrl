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
    "nym-api-requests-4.0.0": "c002fec3cb99102881e113ae3ac7cf67d2bc448f076e74ff52dd9e3d12233ad0",
    "nym-sqlcipher-4.0.0": "cde71736fa8edc77360237d7d806156b421805aedc33be7332b411538a4d14db",
    "nym-validator-client-4.0.0": "b21d141492ffa45ca9e1e4aa89a500481e968f7aa7feddd7561e5c42aadd2be4",
    "nym-sdk-4.0.0": "7f350cfa6c80d6cbd152b5100b04c3d409868669089ef18521c2c66738b01726",
    "nym-socks5-client-core-4.0.0": "4de27b2dc838ea2adfb419b051fec22beaa8d1071d9f3977f64c78305cc3809a",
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
