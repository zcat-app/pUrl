#!/usr/bin/env python3
"""Bounded host-only discriminator for the exact pinned Android OkHttp artifact.

No download, Android device, production build overlay or performance measurement.
The peer deliberately sends repeated response HEADERS after the final response.
The Java fixture checks whether these remain queued while the Call is held.
"""

import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
from zipfile import ZipFile


PINS = {
    "okhttp_aar": "6c7fd12f092e64ca2eae0b8a8023900c0d7ffec57888cf8abc8085c6f42e1dcc",
    "okio_jar": "b97b640557a650d15411f2be29aef558c4e422a83653cb18ba494311dbed18be",
    "kotlin_jar": "2226de463d309d4a5500a481320b3dea515a6981dcae1def531fbc158884e25f",
}
CLASSES = "fe81821b0df9ebf0c5bf5235a6b17b8311c5d0189bdb8b82ef7275cb6969364d"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in PINS:
        parser.add_argument("--" + name.replace("_", "-"), required=True, type=Path)
    parser.add_argument("--java-home", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path,
                        help="New ignored evidence directory; must not already exist")
    args = parser.parse_args()
    hashes = {}
    for name, expected in PINS.items():
        actual = hashlib.sha256(getattr(args, name).read_bytes()).hexdigest()
        if actual != expected:
            parser.error(f"Unexpected {name} identity: {actual}")
        hashes[name] = actual
    with ZipFile(args.okhttp_aar) as archive:
        classes = archive.read("classes.jar")
    if hashlib.sha256(classes).hexdigest() != CLASSES:
        parser.error("Unexpected OkHttp classes.jar identity")
    # Refuse reuse: prior failed/inconclusive results must not be overwritten.
    args.output.mkdir(parents=True, exist_ok=False)
    root = args.output.resolve()
    library = root / "classes.jar"
    library.write_bytes(classes)
    source = Path(__file__).with_name("Http2PausedHeadersProbe.java")
    hashes["fixture"] = hashlib.sha256(source.read_bytes()).hexdigest()
    hashes["classes.jar"] = CLASSES
    (root / "inputs.json").write_text(json.dumps(hashes, indent=2) + "\n")
    # The AAR explicitly supports SDK0 -> Jdk9Platform for host tests. Only these
    # two inert Android entry stubs are supplied; HTTP/2 and Call bytes stay exact.
    stubs = {
        "android/util/Log.java": """package android.util;
public final class Log {
 public static boolean isLoggable(String tag,int priority){return false;}
 public static int println(int priority,String tag,String message){return 0;}
 public static String getStackTraceString(Throwable t){return t.toString();}
}
""",
        "android/os/Build.java": """package android.os;
public final class Build {
 public static final class VERSION { public static int SDK_INT=0; }
}
""",
    }
    stub_paths = []
    for relative, contents in stubs.items():
        path = root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(contents)
        stub_paths.append(str(path))
    classpath = os.pathsep.join(str(p.resolve()) for p in
                               (library, args.okio_jar, args.kotlin_jar))
    compile_result = subprocess.run(
        [str(args.java_home / "bin/javac"), "-cp", classpath, "-d", str(root),
         str(source), *stub_paths], capture_output=True, text=True, timeout=30)
    (root / "compile.txt").write_text(compile_result.stdout + compile_result.stderr)
    if compile_result.returncode:
        raise SystemExit(compile_result.returncode)
    command = [str(args.java_home / "bin/java"), "-Xms16m", "-Xmx128m",
               "-XX:MaxMetaspaceSize=96m", "-cp",
               str(root) + os.pathsep + classpath, "Http2PausedHeadersProbe"]
    result = subprocess.run(command, capture_output=True, text=True, timeout=25)
    output = result.stdout + result.stderr
    (root / "result.txt").write_text(output + f"\nexit={result.returncode}\n")
    print(output, end="")
    raise SystemExit(result.returncode)


if __name__ == "__main__":
    main()
