#!/usr/bin/env python3
"""Enforce that server/beta/compose.yml mirrors server/compose.yml (prod).

Beta exists to validate prod's runtime definition, but it is a hand-maintained
copy of it. This check turns the beta header's "KEEP IN SYNC" request into a
gate:

1. Strip comments/blanks and apply beta's documented mechanical transforms
   (container name, port offsets, host-path depth) to both files.
2. Neutralize the explicitly ALLOWED environment-local deltas listed below.
3. Any remaining difference fails.

It also cross-checks both composes' custom-jar bind mounts against
mods/manifest.toml: every mod that deploys to an environment (or is prebuilt)
must be mounted under the manifest's jar filename, and no other mods/ jar may
be mounted.

Stdlib-only; run from anywhere: python3 scripts/ci/check-compose-mirror.py
"""

from __future__ import annotations

import difflib
import importlib.util
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROD_COMPOSE = ROOT / "server" / "compose.yml"
BETA_COMPOSE = ROOT / "server" / "beta" / "compose.yml"
MANIFEST = ROOT / "mods" / "manifest.toml"

_SPEC = importlib.util.spec_from_file_location("mod_manifest", Path(__file__).with_name("mod-manifest.py"))
assert _SPEC and _SPEC.loader
mod_manifest = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(mod_manifest)

# --- Allowed environment-local deltas -----------------------------------------
# Value pairs that legitimately differ between beta and prod. Each key line is
# rewritten to a placeholder on BOTH sides so only these exact keys may vary.
ENV_LOCAL_KEYS = ("MEMORY", "SIMULATION_DISTANCE", "VIEW_DISTANCE")

# Lines that exist ONLY in prod, by design.
PROD_ONLY = (
    re.compile(r"^\s*CONSOLE_IN_NAMED_PIPE: "),  # prod console FIFO for the discord bot
)
PROD_ONLY_SERVICES = ("discord-bot",)  # sidecar runs on prod only

# Lines that exist ONLY in beta, by design.
# KNOWN MECHANISM DRIFT: prod loads zz_newhaven_crop_yield from the world's
# datapacks dir (a legacy pre-pipeline drop); beta mounts it from pack/.
# Candidate to unify by adding the mount + DATAPACKS entry to prod compose —
# until then the delta is pinned here so any OTHER datapack divergence fails.
BETA_ONLY = (
    re.compile(r"^\s*/datapacks-src/zz_newhaven_crop_yield$"),
    re.compile(r'^\s*-\s*"\.\./pack/datapacks/zz_newhaven_crop_yield:'),
    # HELD FROM PROD (field-test on beta first): the Field Guide recipe datapack
    # ships to beta only, so the guide is unobtainable on prod. Un-hold = restore
    # the prod compose DATAPACKS entry + mount and drop these two lines.
    re.compile(r"^\s*/datapacks-src/newhaven_field_guide$"),
    re.compile(r'^\s*-\s*"\.\./pack/datapacks/newhaven_field_guide:'),
)


def _canon_beta(line: str) -> str:
    """Apply the mechanical transforms documented in the beta compose header."""
    line = line.replace("new-haven-beta", "new-haven")
    line = line.replace("25566", "25565").replace("25576", "25575").replace("8101", "8100")
    line = line.replace("../../", "../")
    line = line.replace('"../config-overrides/', '"./config-overrides/')
    line = line.replace('"../server-icon.png', '"./server-icon.png')
    return line


def _significant_lines(path: Path) -> list[str]:
    """File lines minus full-line and trailing comments and blanks."""
    lines = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = re.sub(r"\s+#.*$", "", raw.rstrip())
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        lines.append(line)
    return lines


def _drop_services(lines: list[str], names: tuple[str, ...]) -> list[str]:
    out: list[str] = []
    skipping = False
    for line in lines:
        if any(re.match(rf"^  {re.escape(n)}:\s*$", line) for n in names):
            skipping = True
            continue
        if skipping and re.match(r"^ {0,2}\S", line):
            skipping = False
        if not skipping:
            out.append(line)
    return out


def _neutralize_env_local(lines: list[str]) -> list[str]:
    pattern = re.compile(rf"^(\s*(?:{'|'.join(ENV_LOCAL_KEYS)}): ).*$")
    return [pattern.sub(r"\1<env-local>", line) for line in lines]


def mirror_problems(prod_path: Path = PROD_COMPOSE, beta_path: Path = BETA_COMPOSE) -> list[str]:
    prod = _drop_services(_significant_lines(prod_path), PROD_ONLY_SERVICES)
    prod = [l for l in prod if not any(p.match(l) for p in PROD_ONLY)]
    beta = [_canon_beta(l) for l in _significant_lines(beta_path)]
    beta = [l for l in beta if not any(p.match(l) for p in BETA_ONLY)]
    diff = list(
        difflib.unified_diff(
            _neutralize_env_local(beta), _neutralize_env_local(prod),
            fromfile="beta (normalized)", tofile="prod (normalized)", lineterm="", n=1,
        )
    )
    if diff:
        return ["compose mirror drift — beta no longer mirrors prod beyond the documented deltas:", *diff]
    return []


_MOUNT_RE = re.compile(r'^\s*-\s*"?(?:\.\./)+mods/([^/]+)/build/libs/([^:"]+):')


def parse_mod_mounts(path: Path) -> dict[str, str]:
    """Uncommented custom-jar bind mounts: mod name -> jar filename."""
    mounts: dict[str, str] = {}
    for line in _significant_lines(path):
        m = _MOUNT_RE.match(line)
        if m:
            mounts[m.group(1)] = m.group(2)
    return mounts


def mount_problems(
    manifest_path: Path = MANIFEST,
    prod_path: Path = PROD_COMPOSE,
    beta_path: Path = BETA_COMPOSE,
) -> list[str]:
    mods = mod_manifest.load(manifest_path)
    problems: list[str] = []
    for compose, lane in ((prod_path, "deploy_prod"), (beta_path, "deploy_beta")):
        # A mod belongs in the compose when its jar reaches this environment:
        # shipped by the deploy (deploy_*) or tracked prebuilt (newhaven-trees).
        expected = {
            mod: entry["jar"]
            for mod, entry in mods.items()
            if entry.get(lane) or entry.get("prebuilt")
        }
        actual = parse_mod_mounts(compose)
        rel = compose.relative_to(ROOT) if compose.is_relative_to(ROOT) else compose.name
        for mod, jar in sorted(expected.items()):
            if mod not in actual:
                problems.append(f"{rel}: manifest expects a bind mount for {mod} ({lane} or prebuilt) but none is present")
            elif actual[mod] != jar:
                problems.append(f"{rel}: {mod} mounts {actual[mod]!r} but the manifest says {jar!r}")
        for mod in sorted(set(actual) - set(expected)):
            problems.append(f"{rel}: {mod} is bind-mounted but the manifest does not ship it to this environment")
    return problems


def main() -> int:
    problems = mirror_problems() + mount_problems()
    for problem in problems:
        print(problem, file=sys.stderr)
    if problems:
        return 1
    print("compose mirror OK — beta matches prod modulo the documented deltas; mounts match the manifest")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
