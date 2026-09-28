#!/usr/bin/env python3
"""Classify a pushed change by what it can actually affect on a running server.

    printf '%s\n' "$changed" | classify-change.py

Reads changed paths on stdin, one per line, and prints exactly one mode:

  full      rebuild and restart (the fail-safe default)
  datapack  non-worldgen datapacks only; can be applied with /reload, no restart
  client    only what players install changed; publish the pack, no restart
  noop      nothing that reaches the running server or the client pack

Extracted from deploy-beta.yml so beta and prod classify identically. An
indeterminate or empty diff is `full` on purpose: guessing wrong toward "skip"
silently ships nothing, while guessing wrong toward "full" only costs a restart.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
COMPOSES = (ROOT / "server" / "compose.yml", ROOT / "server" / "beta" / "compose.yml")

# Worldgen data is baked at chunk generation and silent-reload refuses it, so
# these need the full restart even though they live under pack/datapacks.
WORLDGEN = re.compile(
    r"(worldgen|dimension|dimension_type|/structure(s|_set)?/|biome_modifier|structure_modifier)")

# Paths that cannot change what the running server serves to a player.
#
# Only two scripts/ subtrees qualify, deliberately. scripts/deploy/ changes HOW a
# deploy runs, not what the running server is running, and the VPS copy is rsynced
# at the start of the next deploy anyway. scripts/tests/ never ships.
# Everything else under scripts/ stays shipping: scripts/gen-client-pack.sh and the
# helpers it calls decide what players install (see client_visible() in
# check-pack-version.py), and scripts/ci/mod-manifest.py decides which mods ship.
#
# classify-change.py itself only picks the mode, and the client-join smoke only
# tests a candidate; like scripts/deploy/ they decide how a push is delivered, not
# what either side runs.
NONSHIPPING = re.compile(
    r"^(docs/|apps/pipeline-dashboard/|scripts/deploy/|scripts/tests/"
    r"|scripts/ci/classify-change\.py$|scripts/ci/cljoin-|scripts/ci/client-join-smoke\.sh$"
    r"|mods-vendored/[^/]+\.md$"
    r"|\.github/|README|LICENSE|\.gitignore)")

# Paths that change only what players install. Nothing in either compose reads
# client/ or pack/version.toml, and the pack generator runs on the runner. Custom
# mods under mods/ are all both-sided today, so none of them qualify.
CLIENT_ONLY = re.compile(
    r"^(client/|pack/version\.toml$"
    r"|scripts/(gen-client-pack\.sh|publish-client-pack\.sh|gen-modlists\.py)$)")

VENDORED_JAR = re.compile(r"^mods-vendored/([^/]+\.jar)$")

DATAPACK = re.compile(r"^pack/datapacks/")


def server_vendored_jars(composes=COMPOSES) -> set[str] | None:
    """Vendored jar names either server compose mounts; None if one is unreadable."""
    names: set[str] = set()
    for compose in composes:
        try:
            text = compose.read_text(encoding="utf-8")
        except OSError:
            return None
        names.update(re.findall(r"mods-vendored/([^/:\s\"']+\.jar):", text))
    return names


def client_only(path: str, server_jars: set[str] | None) -> bool:
    if CLIENT_ONLY.search(path):
        return True
    # A vendored jar is client-only when no server mounts it. Unknown mounts
    # (unreadable compose) count as server: an unseen mount must not skip a restart.
    jar = VENDORED_JAR.match(path)
    return bool(jar and server_jars is not None and jar.group(1) not in server_jars)


def classify(paths: list[str], composes=COMPOSES) -> str:
    files = [p.strip() for p in paths if p.strip()]
    if not files:
        return "full"
    if all(NONSHIPPING.search(f) for f in files):
        return "noop"
    server_jars = server_vendored_jars(composes)
    if all(NONSHIPPING.search(f) or client_only(f, server_jars) for f in files):
        return "client"
    datapacks = [f for f in files if DATAPACK.search(f)]
    others = [f for f in files if not DATAPACK.search(f)]
    if datapacks and all(NONSHIPPING.search(f) for f in others):
        if any(WORLDGEN.search(f) for f in datapacks):
            return "full"
        return "datapack"
    return "full"


def main() -> int:
    print(classify(sys.stdin.read().splitlines()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
