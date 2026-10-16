#!/usr/bin/env python3
"""Require a pack/version.toml bump when client-visible inputs change.

    printf '%s\n' "$changed" | check-pack-version.py [--base REF]

Reads the changed-path list on stdin (one per line — the same list ci.yml's
change detection computes). Client-visible paths are the inputs that alter
what players' launchers install:

  * client/**                     — pack sources, settings, resources
  * server/compose.yml            — the MODRINTH_PROJECTS pin set (prod client)
  * server/beta/compose.yml       — the beta client's pin set
  * scripts/gen-client-pack.sh    — client-only mod + shaderpack pins
  * mods/<mod>/** for every manifest mod with client = true

If any of those changed, pack/version.toml must be in the same change set —
and, when --base is given, its version string must actually differ from the
base revision's (touching the file without bumping does not count).

Deliberately NOT covered: pack/datapacks/** (server-side; deployed bytes are
proven by verify-delivery.py drift), docs, workflows, dashboard.

Exit 0 = no bump needed or bump present; 1 = bump missing; 2 = misuse.
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
VERSION_FILE = "pack/version.toml"


def manifest_client_mods() -> list[str]:
    result = subprocess.run(
        [sys.executable, str(REPO_ROOT / "scripts/ci/mod-manifest.py"), "list", "client"],
        capture_output=True, text=True, check=True)
    return [line.strip() for line in result.stdout.splitlines() if line.strip()]


def version_of(content: str) -> str | None:
    for line in content.splitlines():
        stripped = line.strip()
        if stripped.startswith("version") and '"' in stripped:
            return stripped.split('"')[1]
    return None


def compose_client_spec(text: str) -> tuple:
    pins = re.search(r"(?ms)^\s+MODRINTH_PROJECTS:\s*\|\n(.*?)(?=^\s{0,6}\S|\Z)", text)
    loader = tuple(re.findall(r"(?m)^\s+(?:VERSION|NEOFORGE_VERSION):\s*(.+)$", text))
    return (pins[1] if pins else None, loader)


def client_visible(changed: list[str], client_mods: list[str], base: str | None = None) -> list[str]:
    patterns = [
        r"^client/",
        r"^server/(beta/)?compose\.yml$",
        r"^scripts/gen-client-pack\.sh$",
        *(rf"^mods/{re.escape(mod)}/" for mod in client_mods),
    ]
    joined = re.compile("|".join(patterns))
    result = [path for path in changed if joined.match(path)]
    if base:
        for path in list(result):
            if re.fullmatch(r"server/(beta/)?compose\.yml", path):
                previous = subprocess.run(["git", "show", f"{base}:{path}"], cwd=REPO_ROOT, text=True, capture_output=True)
                if previous.returncode == 0 and compose_client_spec(previous.stdout) == compose_client_spec((REPO_ROOT/path).read_text()):
                    result.remove(path)
    if "server/config-overrides/smallships-common.toml" in changed:
        result.append("server/config-overrides/smallships-common.toml")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", help="base ref: also verify the version string actually differs")
    args = parser.parse_args()

    changed = [line.strip() for line in sys.stdin if line.strip()]
    if not changed:
        print("check-pack-version: empty change list; nothing to enforce")
        return 0

    visible = client_visible(changed, manifest_client_mods(), args.base)
    if not visible:
        print("check-pack-version: no client-visible changes")
        return 0

    shown = ", ".join(visible[:5]) + (" …" if len(visible) > 5 else "")
    if VERSION_FILE not in changed:
        print(f"::error::client-visible change without a pack version bump.\n"
              f"Changed: {shown}\n"
              f"Fix: bump the version in {VERSION_FILE} in this same change "
              f"so players' launchers see an update.")
        return 1

    if args.base:
        head = version_of((REPO_ROOT / VERSION_FILE).read_text(encoding="utf-8"))
        base_blob = subprocess.run(
            ["git", "-C", str(REPO_ROOT), "show", f"{args.base}:{VERSION_FILE}"],
            capture_output=True, text=True)
        base = version_of(base_blob.stdout) if base_blob.returncode == 0 else None
        if base is not None and head == base:
            print(f"::error::{VERSION_FILE} was touched but the version string "
                  f"is still {head!r} (same as {args.base}). Bump it.")
            return 1

    print(f"check-pack-version: client-visible changes ({shown}) carry a version bump")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
