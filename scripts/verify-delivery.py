#!/usr/bin/env python3
"""Prove the live servers run what git says they should.

    verify-delivery.py drift {beta|prod} [--json] [--repo PATH] [--allowlist PATH]

Read-only. Compares an environment's live managed files against the git
content of the revision its deploy marker records:

  * mounted jars      — live bytes vs the hashes the deploy marker recorded
                        (stale/tampered jar detection); vendored jars are also
                        checked against their git blobs (mods-vendored/ has no
                        rsync step, so git is the only sync authority there)
  * managed trees     — server/config-overrides and pack/datapacks, mirrored
                        with --delete by the deploy: live extras or edits are
                        drift by definition
  * compose file      — the channel's compose vs git at the deployed revision
  * quarantine        — a handoff-failure marker fails the run outright

Findings are classified against scripts/drift-allowlist.toml (intentional,
documented divergence); anything unexplained exits 1. Missing marker or an
unreachable host exits 2 (unverifiable, not clean). Beta's root is the repo
checkout itself (bind mounts read straight from it), so local edits to managed
paths are live drift even before any deploy — that is the point.
"""
from __future__ import annotations

import argparse
import fnmatch
import hashlib
import importlib.util
import json
import os
import subprocess
import sys
import tomllib
from pathlib import Path
from typing import Any

HERE = Path(__file__).resolve().parent
REPO_DEFAULT = HERE.parent

_SPEC = importlib.util.spec_from_file_location(
    "write_status_marker", HERE / "deploy" / "write-status-marker.py")
assert _SPEC and _SPEC.loader
_marker_mod = importlib.util.module_from_spec(_SPEC)
_SPEC.loader.exec_module(_marker_mod)

MANAGED_TREES = ("server/config-overrides", "pack/datapacks")
SSH_TIMEOUT = 30

CHANNELS: dict[str, dict[str, Any]] = {
    "beta": {
        "root": os.environ.get("NH_BETA_ROOT", str(REPO_DEFAULT)),
        "marker": "server/beta/data/.newhaven-deploy.json",
        "failure": "server/beta/data/.newhaven-handoff-failure.json",
        "compose": "server/beta/compose.yml",
        "ssh": None,
    },
    "prod": {
        "root": os.environ.get("NH_PROD_ROOT", "/opt/new-haven"),
        "marker": "server/data/.newhaven-deploy.json",
        "failure": "server/data/.newhaven-handoff-failure.json",
        "compose": "server/compose.yml",
        "ssh": os.environ.get("NH_PROD_SSH_HOST", "mzalea-mc"),
    },
}


class Unverifiable(Exception):
    """The comparison itself could not be made; never report clean."""


def run_git(repo: Path, *args: str) -> str:
    result = subprocess.run(["git", "-C", str(repo), *args],
                            capture_output=True, text=True, check=True)
    return result.stdout


def ssh_run(host: str, script: str, stdin: str = "") -> str:
    try:
        result = subprocess.run(["ssh", host, script], input=stdin,
                                capture_output=True, text=True,
                                timeout=SSH_TIMEOUT * 10)
    except (OSError, subprocess.TimeoutExpired) as err:
        raise Unverifiable(f"ssh {host} failed: {err}") from err
    if result.returncode != 0:
        raise Unverifiable(f"ssh {host} failed: {result.stderr.strip()[:200]}")
    return result.stdout


# --- expected state: git at the deployed revision -------------------------

def git_managed_files(repo: Path, sha: str, prefixes: tuple[str, ...]) -> dict[str, str]:
    """relpath -> sha256 of blob content at the revision, for managed paths."""
    try:
        listing = run_git(repo, "ls-tree", "-r", "-z", sha, "--", *prefixes)
    except subprocess.CalledProcessError as err:
        raise Unverifiable(f"git cannot read {sha}: {err.stderr.strip()[:200]}") from err
    blobs: dict[str, str] = {}
    for entry in listing.split("\0"):
        if not entry:
            continue
        meta, path = entry.split("\t", 1)
        blobs[path] = meta.split()[2]
    if not blobs:
        return {}
    batch = subprocess.run(
        ["git", "-C", str(repo), "cat-file", "--batch"],
        input=("\n".join(blobs.values()) + "\n").encode(),
        capture_output=True, check=True,
    )
    hashes: list[str] = []
    data = batch.stdout
    offset = 0
    for _ in blobs:
        header_end = data.index(b"\n", offset)
        size = int(data[offset:header_end].split()[2])
        body = data[header_end + 1:header_end + 1 + size]
        hashes.append(hashlib.sha256(body).hexdigest())
        offset = header_end + 1 + size + 1  # trailing newline
    return dict(zip(blobs.keys(), hashes))


def git_file_bytes(repo: Path, sha: str, path: str) -> bytes | None:
    try:
        result = subprocess.run(["git", "-C", str(repo), "show", f"{sha}:{path}"],
                                capture_output=True, check=True)
    except subprocess.CalledProcessError:
        return None
    return result.stdout


# --- live state ------------------------------------------------------------

def live_hashes_local(root: Path, paths: list[str]) -> dict[str, str | None]:
    out: dict[str, str | None] = {}
    for rel in paths:
        out[rel] = _marker_mod.sha256_file(root / rel)
    return out


def live_tree_local(root: Path, prefixes: tuple[str, ...]) -> list[str]:
    found: list[str] = []
    for prefix in prefixes:
        base = root / prefix
        if not base.is_dir():
            continue
        for path in base.rglob("*"):
            if path.is_file():
                found.append(str(path.relative_to(root)))
    return found


# The path list arrives on stdin — thousands of datapack files overflow argv.
_REMOTE_SCRIPT = r"""
cd {root} || exit 9
for prefix in {prefixes}; do
  [ -d "$prefix" ] && find "$prefix" -type f
done
echo "__HASHES__"
while IFS= read -r p; do
  if [ -f "$p" ]; then sha256sum -- "$p"; else printf -- '-  MISSING\n'; fi
done
"""


def live_state_remote(host: str, root: str, prefixes: tuple[str, ...],
                      paths: list[str]) -> tuple[list[str], dict[str, str | None]]:
    script = _REMOTE_SCRIPT.format(root=root, prefixes=" ".join(prefixes))
    output = ssh_run(host, script, stdin="\n".join(paths) + "\n")
    tree_part, _, hash_part = output.partition("__HASHES__\n")
    tree = [line for line in tree_part.splitlines() if line]
    hashes: dict[str, str | None] = {}
    lines = [line for line in hash_part.splitlines() if line]
    if len(lines) != len(paths):
        raise Unverifiable(f"remote hash count mismatch ({len(lines)} != {len(paths)})")
    for rel, line in zip(paths, lines):
        digest = line.split()[0]
        hashes[rel] = None if digest == "-" else digest
    return tree, hashes


def read_json(channel: dict[str, Any], rel: str) -> dict[str, Any] | None:
    if channel["ssh"]:
        try:
            raw = ssh_run(channel["ssh"], f"cat {channel['root']}/{rel} 2>/dev/null || true")
        except Unverifiable:
            raise
        return json.loads(raw) if raw.strip() else None
    path = Path(channel["root"]) / rel
    if not path.exists():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


# --- allowlist + findings ---------------------------------------------------

def load_allowlist(path: Path) -> list[dict[str, str]]:
    if not path.exists():
        return []
    data = tomllib.loads(path.read_text(encoding="utf-8"))
    entries = data.get("allow", [])
    for entry in entries:
        for key in ("path", "channels", "reason"):
            if key not in entry:
                raise SystemExit(f"allowlist entry missing {key!r}: {entry}")
    return entries


def allowed(entries: list[dict[str, Any]], channel: str, path: str) -> str | None:
    for entry in entries:
        if channel in entry["channels"] and fnmatch.fnmatch(path, entry["path"]):
            return entry["reason"]
    return None


def finding(kind: str, path: str, detail: str) -> dict[str, str]:
    return {"kind": kind, "path": path, "detail": detail}


# --- the drift check --------------------------------------------------------

def collect_drift(channel_name: str, repo: Path, allowlist_path: Path) -> dict[str, Any]:
    channel = CHANNELS[channel_name]
    entries = load_allowlist(allowlist_path)
    report: dict[str, Any] = {"channel": channel_name, "drift": [], "expected": [], "errors": []}

    failure = read_json(channel, channel["failure"])
    if failure is not None:
        report["drift"].append(finding(
            "quarantine", channel["failure"],
            f"handoff-failure marker present: {failure.get('failure', {}).get('message', 'unknown')}"))
        return report

    marker = read_json(channel, channel["marker"])
    if marker is None:
        raise Unverifiable(f"no deploy marker at {channel['root']}/{channel['marker']}")
    sha = (marker.get("source") or {}).get("sha")
    if not sha:
        raise Unverifiable("deploy marker records no source SHA")
    report["deployed"] = {
        "sha": sha,
        "tree_sha": (marker.get("source") or {}).get("tree_sha"),
        "version": marker.get("version"),
        "completed_at": marker.get("completed_at"),
    }

    # Expected managed files from git at the deployed revision.
    compose_rel = channel["compose"]
    expected = git_managed_files(repo, sha, MANAGED_TREES + (compose_rel,))
    if not expected:
        raise Unverifiable(f"git lists no managed files at {sha}")

    # Jar mounts come from the deployed revision's compose, not the live copy.
    compose_bytes = git_file_bytes(repo, sha, compose_rel)
    if compose_bytes is None:
        raise Unverifiable(f"{compose_rel} missing from git at {sha}")
    jar_mounts: dict[str, str] = {}  # container name -> repo-relative host path
    compose_dir = Path(compose_rel).parent
    for line in compose_bytes.decode("utf-8", "replace").splitlines():
        if line.lstrip().startswith("#"):
            continue
        m = _marker_mod._JAR_MOUNT_RE.match(line)
        if m:
            host = os.path.normpath(str(compose_dir / m.group(1)))
            jar_mounts[m.group(2)] = host

    check_paths = sorted(set(expected) | set(jar_mounts.values()))
    if channel["ssh"]:
        live_tree, live = live_state_remote(channel["ssh"], channel["root"],
                                            MANAGED_TREES, check_paths)
    else:
        root = Path(channel["root"])
        live_tree = live_tree_local(root, MANAGED_TREES)
        live = live_hashes_local(root, check_paths)

    def classify(path: str, detail: str, kind: str) -> None:
        reason = allowed(entries, channel_name, path)
        if reason:
            report["expected"].append(finding(kind, path, f"{detail} — allowed: {reason}"))
        else:
            report["drift"].append(finding(kind, path, detail))

    # Managed files: content drift + deletions.
    for path, want in expected.items():
        have = live.get(path)
        if have is None:
            classify(path, "in git at the deployed revision but missing live", "managed-missing")
        elif have != want:
            classify(path, "live content differs from the deployed revision", "managed-drift")

    # Live extras inside the mirrored trees (stale cruft the --delete should kill).
    for path in live_tree:
        if path not in expected:
            classify(path, "live file not in git at the deployed revision", "managed-extra")

    # Jars: live bytes vs the deploy marker's recorded hashes; vendored jars
    # additionally vs their git blobs (no rsync step covers mods-vendored/).
    recorded = marker.get("jars") or {}
    for name, host in sorted(jar_mounts.items()):
        have = live.get(host)
        if have is None:
            classify(host, f"{name} mount source missing live", "jar-missing")
            continue
        want = recorded.get(name)
        if want and have != want:
            classify(host, f"{name} live bytes differ from the deploy marker", "jar-drift")
        elif not want:
            report["errors"].append(f"{name}: deploy marker predates jar hashing; live={have[:12]}")
        if host.startswith("mods-vendored/"):
            blob = git_file_bytes(repo, sha, host)
            if blob is None:
                classify(host, f"{name} vendored jar absent from git at deployed revision", "vendored-unsourced")
            elif hashlib.sha256(blob).hexdigest() != have:
                classify(host, f"{name} vendored live bytes differ from git", "vendored-drift")

    return report


def print_report(report: dict[str, Any]) -> None:
    deployed = report.get("deployed", {})
    print(f"channel:  {report['channel']}")
    print(f"deployed: {deployed.get('sha', '?')[:12]} (tree {str(deployed.get('tree_sha'))[:12]}) "
          f"version {deployed.get('version')} at {deployed.get('completed_at')}")
    for row in report["expected"]:
        print(f"  allowed  {row['kind']:<18} {row['path']}: {row['detail']}")
    for row in report["errors"]:
        print(f"  note     {row}")
    for row in report["drift"]:
        print(f"  DRIFT    {row['kind']:<18} {row['path']}: {row['detail']}")
    verdict = "DRIFT" if report["drift"] else "clean"
    print(f"result:   {verdict} ({len(report['drift'])} unexplained, "
          f"{len(report['expected'])} allowed)")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="command", required=True)
    drift = sub.add_parser("drift", help="compare a live environment against git")
    drift.add_argument("channel", choices=sorted(CHANNELS))
    drift.add_argument("--repo", type=Path, default=REPO_DEFAULT)
    drift.add_argument("--allowlist", type=Path, default=HERE / "drift-allowlist.toml")
    drift.add_argument("--json", action="store_true")
    args = parser.parse_args()

    try:
        report = collect_drift(args.channel, args.repo, args.allowlist)
    except Unverifiable as err:
        payload = {"channel": args.channel, "unverifiable": str(err)}
        print(json.dumps(payload) if args.json else f"UNVERIFIABLE: {err}", file=sys.stderr)
        return 2
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        print_report(report)
    return 1 if report["drift"] else 0


if __name__ == "__main__":
    raise SystemExit(main())
