#!/usr/bin/env python3

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import subprocess
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def parse_utc(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def parse_bool(value: str | None) -> bool | None:
    if value is None:
        return None
    lowered = value.strip().lower()
    if lowered in {"1", "true", "yes", "on"}:
        return True
    if lowered in {"0", "false", "no", "off"}:
        return False
    raise ValueError(f"invalid boolean value: {value!r}")


def run_git(repo: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", "-C", str(repo), *args],
        capture_output=True,
        text=True,
        check=True,
    )
    return result.stdout.strip()


def infer_source(repo: Path | None, explicit_sha: str | None, explicit_dirty: bool | None) -> tuple[str | None, bool | None]:
    sha = explicit_sha or None
    dirty = explicit_dirty
    if repo is None or not repo.exists():
        return sha, dirty
    try:
        if sha is None:
          sha = run_git(repo, "rev-parse", "HEAD")
        if dirty is None:
            dirty = bool(run_git(repo, "status", "--porcelain"))
    except (subprocess.CalledProcessError, FileNotFoundError):
        return sha, dirty
    return sha, dirty


def infer_tree_sha(repo: Path | None, source_sha: str | None, explicit: str | None) -> str | None:
    """Tree identity of the deployed source. Squash promotion rewrites commit
    IDs without changing files, so downstream identity checks compare trees.
    Explicit wins (prod's synced tree has no git objects; the runner computes
    it); otherwise derive from the repo checkout. Never fails the deploy."""
    if explicit:
        candidate = explicit.strip().lower()
        return candidate if re.fullmatch(r"[0-9a-f]{40}", candidate) else None
    if repo is None or not repo.exists() or not source_sha:
        return None
    try:
        candidate = run_git(repo, "rev-parse", f"{source_sha}^{{tree}}")
    except (subprocess.CalledProcessError, FileNotFoundError):
        return None
    return candidate if re.fullmatch(r"[0-9a-f]{40}", candidate) else None


# Every uncommented bind mount that lands a jar in the server's mods dir —
# custom builds and vendored jars alike. Host path resolves against the
# compose file's directory, mirroring docker compose semantics.
_JAR_MOUNT_RE = re.compile(r'^\s*-\s*"?([^:"#]+\.jar):/data/mods/([^:"]+\.jar)')


def mounted_jar_hashes(compose: Path) -> dict[str, str | None]:
    """Container-side jar name -> sha256 of the mounted host file (None when
    the host file is absent: the marker records the gap instead of hiding it)."""
    jars: dict[str, str | None] = {}
    for line in compose.read_text(encoding="utf-8").splitlines():
        if line.lstrip().startswith("#"):
            continue
        m = _JAR_MOUNT_RE.match(line)
        if m:
            host = (compose.parent / m.group(1)).resolve()
            jars[m.group(2)] = sha256_file(host)
    return jars


def parse_pack_version(repo: Path | None, explicit_version: str | None) -> str:
    if explicit_version:
        return explicit_version
    if repo is None:
        raise SystemExit("version not provided and repo unavailable")
    version_file = repo / "pack" / "version.toml"
    if not version_file.exists():
        raise SystemExit(f"version tracker missing: {version_file}")
    for line in version_file.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if stripped.startswith("version") and '"' in stripped:
            return stripped.split('"')[1]
    raise SystemExit(f"no version entry found in {version_file}")


def sha256_file(path: Path | None) -> str | None:
    if path is None or not path.exists():
        return None
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def atomic_write_json(path: Path, payload: dict[str, Any]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=f".{path.name}.", dir=str(path.parent))
    tmp_path = Path(tmp_name)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            json.dump(payload, handle, indent=2, sort_keys=True)
            handle.write("\n")
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(tmp_path, path)
    finally:
        if tmp_path.exists():
            tmp_path.unlink()


# Enough to show the whole handoff (six phases today) with room to spare, bounded so
# a stuck retry loop cannot grow the marker without limit.
PHASE_HISTORY_LIMIT = 12


def read_existing(path: Path) -> dict[str, Any] | None:
    """Previous marker at this path, or None if absent/unreadable.

    Never raises: a corrupt progress marker must not break the deploy that is
    trying to report its own progress.
    """
    try:
        with path.open(encoding="utf-8") as handle:
            existing = json.load(handle)
    except (OSError, ValueError):
        return None
    if not isinstance(existing, dict) or not existing.get("started_at"):
        return None
    return existing


def build_payload(args: argparse.Namespace) -> dict[str, Any]:
    repo = Path(args.repo).resolve() if args.repo else None
    source_dirty = parse_bool(args.source_dirty)
    source_sha, source_dirty = infer_source(repo, args.source_sha, source_dirty)
    version = parse_pack_version(repo, args.version)
    completed_at = utc_now()

    source: dict[str, Any] = {
        "sha": source_sha,
        "kind": args.source_kind,
        "dirty": source_dirty,
        "tree_sha": infer_tree_sha(repo, source_sha, args.tree_sha),
    }
    workflow: dict[str, Any] | None = None
    if args.workflow_run_id or args.workflow_url:
        workflow = {
            "run_id": int(args.workflow_run_id) if args.workflow_run_id else None,
            "url": args.workflow_url,
        }

    payload: dict[str, Any] = {
        "schema_version": 1,
        "kind": args.kind,
        "channel": args.channel,
        "version": version,
        "source": source,
        "completed_at": completed_at,
    }

    if workflow is not None:
        payload["workflow"] = workflow

    if args.kind == "server_deploy":
        payload["health_verified_at"] = completed_at
        # Fold in what the handoff recorded about itself. Best-effort on purpose:
        # a marker write failure keeps the channel quarantined, so a malformed or
        # missing progress file must never cost downtime for a duration readout.
        if args.progress_file:
            try:
                progress = read_existing(Path(args.progress_file))
                if progress:
                    started = progress["started_at"]
                    payload["started_at"] = started
                    payload["phases"] = progress.get("phases", [])
                    payload["duration_seconds"] = max(
                        0, int((parse_utc(completed_at) - parse_utc(started)).total_seconds()))
            except Exception:
                pass
        if args.compose:
            compose = Path(args.compose)
            if compose.exists():
                payload["jars"] = mounted_jar_hashes(compose)
    elif args.kind == "client_publish":
        payload["pack_toml_sha256"] = sha256_file(Path(args.pack_toml) if args.pack_toml else None)
    elif args.kind == "handoff_progress":
        # prepare and activate are separate processes, so carry started_at and the
        # phase trail forward from any marker already on disk for this same source.
        previous = read_existing(Path(args.output))
        carry = previous if previous and previous.get("source", {}).get("sha") == source_sha else None
        payload["started_at"] = carry["started_at"] if carry else completed_at
        payload["phase"] = args.phase
        payload["phase_at"] = completed_at
        phases = list(carry["phases"]) if carry and isinstance(carry.get("phases"), list) else []
        phases.append({"name": args.phase, "at": completed_at})
        payload["phases"] = phases[-PHASE_HISTORY_LIMIT:]
    else:
        payload["failure"] = {
            "stage": args.failure_stage,
            "message": args.failure_message,
            "action": args.failure_action,
        }

    return payload


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Write an atomic New Haven status marker")
    parser.add_argument("--kind", choices=["server_deploy", "client_publish", "handoff_failure",
                                           "handoff_progress"], required=True)
    parser.add_argument("--channel", choices=["beta", "prod"], required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--repo")
    parser.add_argument("--version")
    parser.add_argument("--source-sha")
    parser.add_argument("--source-kind", default="local")
    parser.add_argument("--source-dirty")
    parser.add_argument("--tree-sha", help="explicit source tree SHA (40-hex); inferred from --repo when omitted")
    parser.add_argument("--compose", help="compose file whose /data/mods jar mounts are hashed into the marker")
    parser.add_argument("--workflow-run-id")
    parser.add_argument("--workflow-url")
    parser.add_argument("--pack-toml")
    parser.add_argument("--phase", help="handoff_progress: the phase now entered")
    parser.add_argument("--progress-file",
                        help="server_deploy: fold this handoff_progress marker in as timing")
    parser.add_argument("--failure-stage")
    parser.add_argument("--failure-message")
    parser.add_argument("--failure-action")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    payload = build_payload(args)
    atomic_write_json(Path(args.output), payload)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
