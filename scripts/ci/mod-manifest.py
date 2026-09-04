#!/usr/bin/env python3
"""Query mods/manifest.toml — the single source of truth for the custom mod set.

Usage:
  mod-manifest.py [--manifest PATH] list FLAG [FLAG...]   mod names where every
                                                          FLAG holds; prefix a
                                                          flag with ! to negate
  mod-manifest.py [--manifest PATH] get FIELD MOD         print a field value
                                                          (bools as true/false);
                                                          exit 2 on unknown mod
  mod-manifest.py [--manifest PATH] verify                cross-check the
                                                          manifest against the
                                                          mods/ tree; exit 1 on
                                                          any drift

Stdlib-only (tomllib, Python >= 3.11). `list` preserves manifest order so
consumers build in a stable sequence.
"""

from __future__ import annotations

import argparse
import sys
import tomllib
from pathlib import Path

BOOL_FLAGS = ("ci", "gametest", "deploy_beta", "deploy_prod", "client", "prebuilt")
STR_FIELDS = ("name", "jar", "status")


def load(manifest_path: Path) -> dict[str, dict]:
    with manifest_path.open("rb") as fh:
        data = tomllib.load(fh)
    mods = data.get("mods")
    if not isinstance(mods, dict) or not mods:
        raise SystemExit(f"{manifest_path}: no [mods.*] tables found")
    return mods


def select(mods: dict[str, dict], flags: list[str]) -> list[str]:
    names = []
    for mod, entry in mods.items():
        ok = True
        for flag in flags:
            want = not flag.startswith("!")
            key = flag.lstrip("!")
            if key not in BOOL_FLAGS:
                raise SystemExit(f"unknown flag {key!r} (known: {', '.join(BOOL_FLAGS)})")
            if bool(entry.get(key, False)) is not want:
                ok = False
                break
        if ok:
            names.append(mod)
    return names


def verify(mods: dict[str, dict], repo_root: Path) -> list[str]:
    """Return a list of problems (empty = healthy)."""
    problems: list[str] = []
    mods_dir = repo_root / "mods"

    for mod, entry in mods.items():
        where = f"[mods.{mod}]"
        for field in STR_FIELDS:
            if not isinstance(entry.get(field), str) or not entry.get(field):
                problems.append(f"{where}: {field!r} must be a non-empty string")
        for flag in BOOL_FLAGS:
            if not isinstance(entry.get(flag), bool):
                problems.append(f"{where}: flag {flag!r} must be an explicit true/false")
        extra = set(entry) - set(STR_FIELDS) - set(BOOL_FLAGS)
        if extra:
            problems.append(f"{where}: unknown keys {sorted(extra)}")

        ci = bool(entry.get("ci", False))
        prebuilt = bool(entry.get("prebuilt", False))
        if entry.get("gametest") and not ci:
            problems.append(f"{where}: gametest requires ci")
        for lane in ("deploy_beta", "deploy_prod"):
            if entry.get(lane) and not (ci or prebuilt):
                problems.append(f"{where}: {lane} requires ci or prebuilt")
        if prebuilt and ci:
            problems.append(f"{where}: prebuilt mods are not gradle-built in CI (ci must be false)")

        mod_dir = mods_dir / mod
        if not mod_dir.is_dir():
            problems.append(f"{where}: mods/{mod}/ does not exist")
            continue
        if ci and not (mod_dir / "gradlew").is_file():
            problems.append(f"{where}: ci is set but mods/{mod}/gradlew is missing")
        if prebuilt:
            jar = entry.get("jar")
            if isinstance(jar, str) and jar and not (mod_dir / "build" / "libs" / jar).is_file():
                problems.append(f"{where}: prebuilt jar mods/{mod}/build/libs/{jar} is missing")

    if mods_dir.is_dir():
        for child in sorted(mods_dir.iterdir()):
            if not child.is_dir() or child.name in mods:
                continue
            if (child / "gradlew").is_file() or (child / "src").is_dir():
                problems.append(f"mods/{child.name}/ looks like a mod but is not in the manifest")

    return problems


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    default_manifest = Path(__file__).resolve().parents[2] / "mods" / "manifest.toml"
    parser.add_argument("--manifest", type=Path, default=default_manifest)
    sub = parser.add_subparsers(dest="command", required=True)
    p_list = sub.add_parser("list")
    p_list.add_argument("flags", nargs="+")
    p_get = sub.add_parser("get")
    p_get.add_argument("field")
    p_get.add_argument("mod")
    sub.add_parser("verify")
    args = parser.parse_args(argv)

    mods = load(args.manifest)

    if args.command == "list":
        for name in select(mods, args.flags):
            print(name)
        return 0

    if args.command == "get":
        entry = mods.get(args.mod)
        if entry is None:
            print(f"unknown mod {args.mod!r} — not in {args.manifest}", file=sys.stderr)
            return 2
        value = entry.get(args.field)
        if value is None:
            print(f"[mods.{args.mod}] has no field {args.field!r}", file=sys.stderr)
            return 2
        print("true" if value is True else "false" if value is False else value)
        return 0

    # verify
    problems = verify(mods, args.manifest.resolve().parents[1])
    for problem in problems:
        print(f"manifest: {problem}", file=sys.stderr)
    if problems:
        return 1
    print(f"manifest OK — {len(mods)} mods")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
