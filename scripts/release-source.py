"""Repack local, pinned dependency sources without unpacking untrusted paths."""
import argparse
import ast
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import tarfile
import tomllib
import zipfile

ROOT = Path(__file__).resolve().parents[1]
INDEX = ROOT / "corresponding-source"


def check(ok, message):
    if not ok:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def read(name):
    return json.loads((INDEX / name).read_bytes())


def pins(obj):
    if isinstance(obj, dict):
        if "archive_path" in obj:
            yield obj["archive_path"], obj["sha256"]
        for value in obj.values():
            yield from pins(value)
    elif isinstance(obj, list):
        for value in obj:
            yield from pins(value)


def check_nym(payload):
    base = ROOT / "app/src/main/nym"
    lock = tomllib.loads((base / "Cargo.lock").read_text())
    assignments = ast.parse((base / "prepare.py").read_text()).body
    patches, = [ast.literal_eval(node.value) for node in assignments
                if isinstance(node, ast.Assign) and isinstance(node.targets[0], ast.Name)
                and node.targets[0].id == "CRATE_ARCHIVES"]
    expected = {}
    for package in lock["package"]:
        if package["name"] == "purl-nym-native":
            continue
        key = package["name"] + "-" + package["version"]
        expected["crates/" + key + ".crate"] = package.get("checksum") or patches[key]
    with zipfile.ZipFile(io.BytesIO(payload)) as z:
        check(len(z.namelist()) == len(expected) + 1 and
              set(z.namelist()) == set(expected) | {"SHA256SUMS"}, "Nym inventory")
        for path, sha in expected.items():
            check(digest(z.read(path)) == sha, path)
        check(sorted(z.read("SHA256SUMS").splitlines()) == sorted(sums(expected).splitlines()), "Nym checksums")


def sums(hashes):
    return "".join(f"{h}  {n}\n" for n, h in sorted(hashes.items())).encode()


def i2p_sources(tarball):
    receipt = json.loads((ROOT / "vendor/i2p/provenance/original-receipts.json").read_bytes())
    original = tarball.read_bytes()
    check(digest(original) == receipt["upstream_source"]["sha256"], "I2P input mismatch")
    folders = ("core/", "router/", "apps/streaming/", "apps/ministreaming/", "licenses/")
    prefixes = set()
    with tarfile.open(fileobj=io.BytesIO(original)) as archive:
        for member in archive:
            if not member.isfile():
                continue
            path = member.name.split("/", 1)[1]
            if path in ("LICENSE.txt", "build.xml", "build.gradle", "build.properties",
                        "settings.gradle", "gradle.properties") or path.startswith(folders):
                prefixes.update(f for f in folders if path.startswith(f))
                yield "i2p/" + path, archive.extractfile(member).read()
    check(prefixes == set(folders), "Missing I2P module or notices")


def build(source, tarball, directory):
    java = read("android-java-sources.json")
    tor = read("tor-sources.json")
    required = {}
    for name, sha in [*pins(java), *pins(read("realm-sources.json")),
                      *(("tor/" + c["file"], c["sha256"]) for c in tor["source_components"]),
                      ("tor/" + tor["source_jar"]["url"].split("/")[-1], tor["source_jar"]["sha256"])]:
        check(required.setdefault(name, sha) == sha, "Conflicting source pins for " + name)
    name = java["corresponding_source_companion"]
    check(Path(name).name == name, "Bad companion name")
    directory.mkdir(exist_ok=True, parents=True)
    target = directory / name
    hashes = {}

    def add(path, data):
        check(path not in hashes and not path.startswith("/") and "\\" not in path
              and ".." not in PurePosixPath(path).parts, path)
        hashes[path] = digest(data)
        entry = zipfile.ZipInfo(path)
        entry.external_attr = 0o100644 << 16
        out.writestr(entry, data)

    with zipfile.ZipFile(source) as old, zipfile.ZipFile(target, "x") as out:
        check(len(set(old.namelist())) == len(old.namelist()), "Duplicate input")
        for path, sha in sorted(required.items()):
            data = old.read(path)
            check(digest(data) == sha, path)
            add(path, data)
        path = "nym/nym-cargo-locked-source.zip"
        data = old.read(path)
        check_nym(data)
        add(path, data)
        for path, data in i2p_sources(tarball):
            add(path, data)
        for index in ("README.md", "android-java-sources.json", "maven-sources.json",
                      "nym-arm64-notice-resolution.json", "nym-notice-bundle.json",
                      "realm-sources.json", "tor-sources.json"):
            add("indexes/" + index, (INDEX / index).read_bytes())
        add("SHA256SUMS", sums(hashes))
    return dict(filename=name, bytes=target.stat().st_size, sha256=digest(target.read_bytes()),
                entries=len(hashes))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ["source", "tarball", "directory"]:
        parser.add_argument(key, type=Path)
    args = parser.parse_args()
    print(json.dumps(build(args.source, args.tarball, args.directory), indent=2))
