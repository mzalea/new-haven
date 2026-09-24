#!/usr/bin/env python3
"""Classify a pushed change by what it can actually affect on a running server.

    printf '%s\n' "$changed" | classify-change.py

Reads changed paths on stdin, one per line, and prints exactly one mode:

  full      rebuild and restart (the fail-safe default)
  datapack  non-worldgen datapacks only; can be applied with /reload, no restart
  noop      nothing that reaches the running server

Extracted from deploy-beta.yml so beta and prod classify identically. An
indeterminate or empty diff is `full` on purpose: guessing wrong toward "skip"
silently ships nothing, while guessing wrong toward "full" only costs a restart.
"""
from __future__ import annotations

import re
import sys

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
NONSHIPPING = re.compile(
    r"^(docs/|apps/pipeline-dashboard/|scripts/deploy/|scripts/tests/"
    r"|\.github/|README|LICENSE|\.gitignore)")

DATAPACK = re.compile(r"^pack/datapacks/")


def classify(paths: list[str]) -> str:
    files = [p.strip() for p in paths if p.strip()]
    if not files:
        return "full"
    if all(NONSHIPPING.search(f) for f in files):
        return "noop"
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
