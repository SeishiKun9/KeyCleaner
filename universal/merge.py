#!/usr/bin/env python3
"""
Merges all 6 compiled loader/version JARs into a single universal KeyCleaner JAR
that works across Fabric (1.20-1.21), Forge (1.20.1 & 1.21.1), and NeoForge (1.20.4 & 1.21.1).
"""
import argparse
import json
import pathlib
import struct
import sys
import zipfile


def load_props(path: pathlib.Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def expand_template(text: str, props: dict[str, str]) -> bytes:
    for k, v in props.items():
        text = text.replace("${" + k + "}", v)
    return text.encode("utf-8")


def clamp_class_to_java17(data: bytes, entry_name: str) -> bytes:
    """Clamps classfile major version 65 (Java 21) to 61 (Java 17) so Forge 1.20.1 ASM 9.5 can scan the JAR."""
    if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
        return data
    minor, major = struct.unpack(">HH", data[4:8])
    if major > 61:
        # Adapter classes use only Java 17 bytecode instructions; Java 17 and 21 share identical opcodes/CP tags.
        patched = data[:4] + struct.pack(">HH", 0, 61) + data[8:]
        print(f"  clamped {entry_name}: class v{major}.{minor} -> v61.0")
        return patched
    return data


def find_single_jar(jars_dir: pathlib.Path, pattern: str) -> pathlib.Path:
    matches = sorted(jars_dir.glob(pattern))
    if len(matches) != 1:
        raise RuntimeError(f"Expected 1 JAR matching {pattern} in {jars_dir}, found {matches}")
    return matches[0]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--jars-dir", required=True, type=pathlib.Path)
    parser.add_argument("--version", required=True)
    parser.add_argument("--output", required=True, type=pathlib.Path)
    args = parser.parse_args()

    repo_root = pathlib.Path(__file__).resolve().parent.parent
    props = load_props(repo_root / "gradle.properties")
    props["mod_version"] = args.version

    sources = [
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.20.1-fabric-*.jar"),
            (
                "com/keycleaner/core/",
                "com/keycleaner/fabric/",
                "com/keycleaner/fabric120/",
                "assets/keycleaner/",
            ),
            {"keycleaner-120.mixins.json", "keycleaner-120-refmap.json"},
            False,
        ),
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.21.1-fabric-*.jar"),
            ("com/keycleaner/fabric121/",),
            {"keycleaner-121.mixins.json", "keycleaner-121-refmap.json"},
            True,
        ),
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.20.1-forge-*.jar"),
            ("com/keycleaner/forge/", "com/keycleaner/forge120/"),
            set(),
            False,
        ),
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.21.1-forge-*.jar"),
            ("com/keycleaner/forge121/",),
            set(),
            True,
        ),
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.20.4-neoforge-*.jar"),
            ("com/keycleaner/neoforge/", "com/keycleaner/neoforge120/"),
            set(),
            False,
        ),
        (
            find_single_jar(args.jars_dir, "KeyCleaner-mc1.21.1-neoforge-*.jar"),
            ("com/keycleaner/neoforge121/",),
            set(),
            True,
        ),
    ]

    entries: dict[str, bytes] = {}
    for jar_path, prefixes, exact_files, clamp_java17 in sources:
        print(f"Merging {jar_path.name}")
        with zipfile.ZipFile(jar_path, "r") as zf:
            for info in zf.infolist():
                if info.is_dir():
                    continue
                name = info.filename
                if name in exact_files or any(name.startswith(p) for p in prefixes):
                    if name in entries:
                        raise RuntimeError(f"Duplicate entry during universal merge: {name}")
                    raw = zf.read(name)
                    if clamp_java17 and name.endswith(".class"):
                        raw = clamp_class_to_java17(raw, name)
                    entries[name] = raw

    universal_dir = repo_root / "universal"
    entries["fabric.mod.json"] = expand_template(
        (universal_dir / "fabric.mod.json").read_text(encoding="utf-8"), props
    )
    entries["META-INF/mods.toml"] = expand_template(
        (universal_dir / "META-INF" / "mods.toml").read_text(encoding="utf-8"), props
    )
    entries["META-INF/neoforge.mods.toml"] = expand_template(
        (universal_dir / "META-INF" / "neoforge.mods.toml").read_text(encoding="utf-8"), props
    )
    entries["META-INF/MANIFEST.MF"] = (
        f"Manifest-Version: 1.0\r\n"
        f"Specification-Title: {props['mod_name']}\r\n"
        f"Specification-Vendor: {props['mod_author']}\r\n"
        f"Specification-Version: {args.version}\r\n"
        f"Implementation-Title: {props['mod_name']}\r\n"
        f"Implementation-Version: {args.version}\r\n"
        f"Implementation-Vendor: {props['mod_author']}\r\n"
        f"\r\n"
    ).encode("utf-8")

    # Integrity checks before writing final universal JAR.
    required = [
        "fabric.mod.json",
        "META-INF/mods.toml",
        "META-INF/neoforge.mods.toml",
        "keycleaner-120.mixins.json",
        "keycleaner-120-refmap.json",
        "keycleaner-121.mixins.json",
        "keycleaner-121-refmap.json",
        "assets/keycleaner/lang/en_us.json",
        "com/keycleaner/core/ConflictResolver.class",
        "com/keycleaner/fabric/KeyCleanerFabricBootstrap.class",
        "com/keycleaner/fabric/KeyCleanerMixinPlugin.class",
        "com/keycleaner/fabric120/KeyCleanerFabricClient.class",
        "com/keycleaner/fabric121/KeyCleanerFabricClient.class",
        "com/keycleaner/forge/KeyCleanerForgeBootstrap.class",
        "com/keycleaner/forge120/KeyCleanerForgeClient.class",
        "com/keycleaner/forge121/KeyCleanerForgeClient.class",
        "com/keycleaner/neoforge/KeyCleanerNeoForgeBootstrap.class",
        "com/keycleaner/neoforge120/KeyCleanerNeoForgeClient.class",
        "com/keycleaner/neoforge121/KeyCleanerNeoForgeClient.class",
    ]
    missing = [r for r in required if r not in entries]
    if missing:
        raise RuntimeError(f"Universal JAR missing required entries: {missing}")

    for name, raw in entries.items():
        if name.endswith(".class"):
            major = struct.unpack(">H", raw[6:8])[0]
            if major > 61:
                raise RuntimeError(f"Class {name} has major version {major} > 61 (breaks Forge 1.20.1 ASM)")

    for json_name in (
        "fabric.mod.json",
        "keycleaner-120.mixins.json",
        "keycleaner-120-refmap.json",
        "keycleaner-121.mixins.json",
        "keycleaner-121-refmap.json",
        "assets/keycleaner/lang/en_us.json",
    ):
        json.loads(entries[json_name].decode("utf-8"))

    mods_toml = entries["META-INF/mods.toml"].decode("utf-8")
    if "mandatory=" in mods_toml and "type=" in mods_toml:
        raise RuntimeError("META-INF/mods.toml must not mix mandatory= and type= (breaks NeoForge 1.20.4)")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(args.output, "w", compression=zipfile.ZIP_DEFLATED) as out_zf:
        for name in sorted(entries):
            out_zf.writestr(name, entries[name])

    print(f"Created universal JAR: {args.output} ({args.output.stat().st_size:,} bytes, {len(entries)} entries)")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        sys.exit(1)
