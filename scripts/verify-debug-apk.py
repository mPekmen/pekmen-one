"""Check that D8 packaged each first-party runtime JAR class into the debug APK."""

import argparse
import re
import struct
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parent.parent


def dex_classes(dex):
    if not dex.startswith(b"dex\n") or len(dex) < 112:
        raise ValueError("Invalid DEX header")

    strings_offset = struct.unpack_from("<I", dex, 60)[0]
    types_offset = struct.unpack_from("<I", dex, 68)[0]
    class_count, classes_offset = struct.unpack_from("<II", dex, 96)
    result = set()
    for index in range(class_count):
        class_index = struct.unpack_from("<I", dex, classes_offset + index * 32)[0]
        string_index = struct.unpack_from("<I", dex, types_offset + class_index * 4)[0]
        offset = struct.unpack_from("<I", dex, strings_offset + string_index * 4)[0]
        while dex[offset] & 0x80:
            offset += 1
        offset += 1
        result.add(dex[offset:dex.index(0, offset)])
    return result


def runtime_jars(root):
    settings = (root / "settings.gradle.kts").read_text(encoding="utf-8")
    modules = sorted(set(re.findall(r'"(:(?:core|feature):[^"]+)"', settings)))
    if not modules:
        raise ValueError("No first-party library modules in settings.gradle.kts")
    for module in modules:
        build = root.joinpath(*module.strip(":").split(":")) / "build"
        if module == ":core:model":
            jar = build / "libs/model.jar"
        else:
            jar = build / "intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"
        yield module, jar


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="?", default=ROOT / "app/build/outputs/apk/debug/app-debug.apk")
    parser.add_argument("--root", type=Path, default=ROOT, help="Workspace containing the matching runtime JARs")
    args = parser.parse_args()

    defined = set()
    with ZipFile(args.apk) as apk:
        dex_entries = [name for name in apk.namelist() if re.fullmatch(r"classes(?:\d+)?\.dex", name)]
        if not dex_entries:
            raise SystemExit("APK does not contain DEX files")
        for name in dex_entries:
            defined.update(dex_classes(apk.read(name)))

    critical = {
        b"Lnet/pekmen/one/PekmenApplication;",
        b"Lnet/pekmen/one/MainActivity;",
        b"Lnet/pekmen/one/core/portability/BackupPortabilityServiceImpl;",
        b"Lnet/pekmen/one/core/database/PekmenDatabase_Impl;",
    }
    names = critical - defined
    checked = 0
    for module, path in runtime_jars(args.root):
        with ZipFile(path) as jar:
            expected = {
                f"L{name[:-6]};".encode("utf-8")
                for name in jar.namelist()
                if name.startswith("net/pekmen/one/") and name.endswith(".class")
            }
        if not expected:
            raise SystemExit(f"No first-party runtime classes found in {module}")
        absent = expected - defined
        print(f"{module}: {len(expected) - len(absent)}/{len(expected)} defined in APK")
        checked += len(expected)
        names.update(absent)
    if names:
        for name in sorted(names):
            print(f"Missing: {name.decode('utf-8', errors='replace')}")
        raise SystemExit(f"{len(names)} runtime class definitions missing from {args.apk.name}")
    print(f"Verified {checked} first-party runtime classes in {len(dex_entries)} DEX files")


if __name__ == "__main__":
    main()
