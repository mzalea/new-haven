#!/usr/bin/env python3
"""Prove the live servers run what git says they should.

    verify-delivery.py drift {beta|prod} [--json] [--repo PATH] [--allowlist PATH]
    verify-delivery.py contract --candidate SHA [--json] [--repo PATH]

`contract` is THE machine-checkable promotion policy (investigation item 2):
every checklist entry must pass before release/prod may advance to the
candidate. Consumers (`/api/promote`, `promote-when-empty.sh`) refuse on any
failure; the existing typed-confirm / empty-player / fast-forward gates stay
layered on top.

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
import time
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


# --- the promotion contract -------------------------------------------------

GH_REPO = os.environ.get("GH_REPO", "mzalea/new-haven")
RESTORE_PROOF = Path(os.environ.get(
    "NH_RESTORE_PROOF", str(Path.home() / ".local/state/new-haven/restore-proof.json")))
RESTORE_PROOF_MAX_DAYS = 30

_BETA_SPEC = importlib.util.spec_from_file_location(
    "verify_beta_candidate", HERE / "ci" / "verify-beta-candidate.py")
assert _BETA_SPEC and _BETA_SPEC.loader
_beta_mod = importlib.util.module_from_spec(_BETA_SPEC)
_BETA_SPEC.loader.exec_module(_beta_mod)


def gh_json(endpoint: str) -> Any:
    result = subprocess.run(["gh", "api", endpoint], capture_output=True,
                            text=True, timeout=30)
    if result.returncode != 0:
        raise Unverifiable(f"gh api {endpoint} failed: {result.stderr.strip()[:200]}")
    return json.loads(result.stdout)


def gh_variable(name: str) -> str:
    result = subprocess.run(["gh", "variable", "get", name, "--repo", GH_REPO],
                            capture_output=True, text=True, timeout=30)
    if result.returncode != 0:
        raise Unverifiable(f"gh variable get {name} failed: {result.stderr.strip()[:200]}")
    return result.stdout.strip()


def contract_checks(candidate: str, repo: Path) -> list[dict[str, Any]]:
    checks: list[dict[str, Any]] = []

    def add(name: str, passed: bool, evidence: str, advisory: bool = False) -> None:
        # An advisory check reports and never gates: it always passes, and callers
        # can style it differently. Used for backup age, which should keep the
        # operator honest without refusing a promotion.
        entry = {"check": name, "pass": passed, "evidence": evidence}
        if advisory:
            entry["advisory"] = True
        checks.append(entry)

    def guard(name: str, fn) -> Any:
        """Run one check; any failure records a failing entry, never a crash."""
        try:
            return fn()
        except Unverifiable as err:
            add(name, False, f"unverifiable: {err}")
        except Exception as err:  # a broken check must fail the contract loudly
            add(name, False, f"check crashed: {err}")
        return None

    # 1+2. Beta rehearsal + identical tree: only a candidate whose complete
    # git tree equals the healthy, non-quarantined deployed beta qualifies.
    def beta_proof() -> str | None:
        beta_root = Path(CHANNELS["beta"]["root"])
        marker = _beta_mod.healthy_beta_marker(beta_root)
        beta_sha = _beta_mod.matching_beta_sha(repo, candidate, marker)
        add("beta_ran_it", True,
            f"healthy beta {beta_sha[:12]} has the candidate's exact source tree")
        return beta_sha

    beta_sha = guard("beta_ran_it", beta_proof)

    # 3. That beta revision passed main CI (push run, completed, success).
    if beta_sha:
        def ci_green() -> None:
            runs = gh_json(
                f"repos/{GH_REPO}/actions/workflows/ci.yml/runs"
                f"?branch=main&head_sha={beta_sha}&per_page=5")
            for run in runs.get("workflow_runs", []):
                if (run.get("event") == "push" and run.get("status") == "completed"
                        and run.get("conclusion") == "success"):
                    add("candidate_tree_green", True,
                        f"main CI run {run['id']} succeeded for beta {beta_sha[:12]}")
                    return
            add("candidate_tree_green", False,
                f"no successful completed main push CI run for {beta_sha[:12]}")
        guard("candidate_tree_green", ci_green)
    else:
        add("candidate_tree_green", False, "skipped: no proven beta revision")

    # 4. Beta itself shows no unexplained drift from its deployed revision.
    def beta_drift() -> None:
        report = collect_drift("beta", repo, HERE / "drift-allowlist.toml")
        if report["drift"]:
            first = report["drift"][0]
            add("beta_drift_clean", False,
                f"{len(report['drift'])} unexplained finding(s); first: "
                f"{first['kind']} {first['path']}")
        else:
            add("beta_drift_clean", True,
                f"clean ({len(report['expected'])} allowlisted)")
    guard("beta_drift_clean", beta_drift)

    # 5. No operator stop on the prod deploy control.
    def block_check() -> None:
        result = subprocess.run(
            [sys.executable, str(HERE / "check-pipeline-block.py"), "deploy-prod"],
            capture_output=True, text=True, timeout=15)
        add("no_pipeline_block", result.returncode == 0,
            "deploy-prod is not blocked" if result.returncode == 0
            else result.stdout.strip()[:200] or "deploy-prod is blocked")
    guard("no_pipeline_block", block_check)

    # 6. Backup age: ADVISORY ONLY, never blocks. Promotions no longer take a
    # stopped-world archive (#275), so this reports how old the newest one is and
    # leaves the judgement to the operator. The deploy still runs the read-only
    # recovery coverage plan, which fail-closes on malformed recovery inputs.
    def backup_age() -> None:
        prod = CHANNELS["prod"]
        newest = ssh_run(
            prod["ssh"],
            f"ls -t {prod['root']}/backups/new-haven-prod-*.tar 2>/dev/null | head -1",
        ).strip()
        if not newest:
            add("backup_age", True, "ADVISORY: no recovery archive on the VPS", advisory=True)
            return
        epoch = ssh_run(prod["ssh"], f"stat -c %Y '{newest}'").strip()
        days = (time.time() - int(epoch)) / 86400
        add("backup_age", True,
            f"ADVISORY: newest archive is {days:.1f} days old ({Path(newest).name})",
            advisory=True)
    guard("backup_age", backup_age)

    # 7. Restore proof: a dated isolated-restore drill within policy age.
    # Bootstrap grace: until the first stopped-world archive exists there is
    # nothing new-format to drill against — pass with an explicit note.
    def restore_proof() -> None:
        prod = CHANNELS["prod"]
        latest = ssh_run(prod["ssh"],
                         f"cat '{prod['root']}/backups/latest' 2>/dev/null || true").strip()
        if not latest:
            add("restore_proof_fresh", True,
                "bootstrap: no stopped-world archive exists yet; first "
                "promotion creates one, then a drill is required")
            return
        exists = ssh_run(
            prod["ssh"],
            f"test -f '{latest}' && echo yes || echo no").strip()
        if exists != "yes":
            add("restore_proof_fresh", True,
                f"bootstrap: backups/latest points at {latest}, which no "
                "longer exists (dangling pointer); the next promotion "
                "writes a fresh archive, then a drill is required")
            return
        # Only a #248-format archive (carries recovery-manifest.json) can be
        # drilled; a pre-#248 tar grants the same bootstrap grace.
        has_manifest = ssh_run(
            prod["ssh"],
            f"tar --occurrence=1 -tf '{latest}' recovery-manifest.json >/dev/null 2>&1 "
            f"&& echo yes || echo no").strip()
        if has_manifest != "yes":
            add("restore_proof_fresh", True,
                f"bootstrap: latest archive {latest} is pre-#248 format "
                "(no recovery manifest); the next promotion writes a "
                "drillable one, then a drill is required")
            return
        if not RESTORE_PROOF.exists():
            add("restore_proof_fresh", False,
                f"archive {latest} exists but no restore drill is recorded "
                f"({RESTORE_PROOF})")
            return
        proof = json.loads(RESTORE_PROOF.read_text(encoding="utf-8"))
        from datetime import datetime, timezone
        drilled = datetime.fromisoformat(proof["completed_at"].replace("Z", "+00:00"))
        age = (datetime.now(timezone.utc) - drilled).days
        if proof.get("result") != "pass":
            add("restore_proof_fresh", False, f"last drill result: {proof.get('result')}")
        elif age > RESTORE_PROOF_MAX_DAYS:
            add("restore_proof_fresh", False,
                f"last passing drill is {age} days old (max {RESTORE_PROOF_MAX_DAYS})")
        else:
            add("restore_proof_fresh", True,
                f"passing drill {age} days old against {proof.get('archive', '?')}")
    guard("restore_proof_fresh", restore_proof)

    # 8. The client-join smoke gate is armed (the smoke itself runs inside the
    # deploy workflow this promotion will fire).
    def join_gate() -> None:
        value = gh_variable("NH_CLIENT_JOIN_SMOKE")
        add("join_gate_armed", value == "on",
            f"NH_CLIENT_JOIN_SMOKE is {value!r}")
    guard("join_gate_armed", join_gate)

    return checks


def run_contract(candidate: str, repo: Path) -> dict[str, Any]:
    try:
        sha = run_git(repo, "rev-parse", "--verify", candidate + "^{commit}").strip()
    except subprocess.CalledProcessError as err:
        raise Unverifiable(f"candidate does not resolve: {err.stderr.strip()[:100]}") from err
    checks = contract_checks(sha, repo)
    return {"candidate": sha, "pass": all(c["pass"] for c in checks), "checks": checks}


def print_contract(report: dict[str, Any]) -> None:
    print(f"candidate: {report['candidate'][:12]}")
    for check in report["checks"]:
        mark = "PASS" if check["pass"] else "FAIL"
        print(f"  {mark}  {check['check']:<22} {check['evidence']}")
    print(f"result:    {'PASS — promotion permitted' if report['pass'] else 'FAIL — do not promote'}")


# --- the restore drill --------------------------------------------------------

DRILL_COMPOSE_OVERRIDE = """\
# Generated by verify-delivery.py restore-proof — throwaway drill instance.
services:
  minecraft:
    container_name: {container}
    ports: !override
      - "127.0.0.1:{port}:25565"
      - "127.0.0.1:{rcon_port}:25575"
    environment:
      # MODRINTH_PROJECTS is deliberately NOT overridden: blanking it makes
      # itzg REMOVE its previously-managed mods from the restored /data/mods
      # (learned in drill attempt 2 — dependency check then fails). The
      # restored data dir already holds every managed jar, so a normal boot
      # diff-syncs to zero downloads.
      MOTD: "NEW HAVEN RESTORE DRILL — not the real server"
"""

DRILL_ENV = """\
# Dummy private configuration for the isolated restore drill only.
RCON_PASSWORD=drill-{nonce}
"""


def run_restore_proof(repo: Path, workdir: Path | None, keep: bool) -> dict[str, Any]:
    import shutil
    import time
    import uuid
    from datetime import datetime, timezone

    prod = CHANNELS["prod"]
    started = time.monotonic()
    checks: list[dict[str, Any]] = []

    def step(name: str, passed: bool, evidence: str) -> None:
        checks.append({"check": name, "pass": passed, "evidence": evidence})
        print(f"  {'PASS' if passed else 'FAIL'}  {name:<22} {evidence}")

    latest = ssh_run(prod["ssh"], f"cat '{prod['root']}/backups/latest' 2>/dev/null || true").strip()
    if not latest:
        raise Unverifiable("no archive recorded at backups/latest on the VPS")
    has_manifest = ssh_run(prod["ssh"], f"tar --occurrence=1 -tf '{latest}' recovery-manifest.json >/dev/null 2>&1 && echo yes || echo no").strip()
    if has_manifest != "yes":
        raise Unverifiable(f"latest archive {latest} is pre-#248 format; nothing drillable yet")
    size = int(ssh_run(prod["ssh"], f"stat -c %s '{latest}'").strip())

    base = workdir or Path(os.environ.get("NH_DRILL_DIR", str(Path.home() / ".cache/new-haven-restore-drill")))
    base.mkdir(parents=True, exist_ok=True)
    free = shutil.disk_usage(base).free
    # tar + extracted copy, with slack
    if free < size * 2.3:
        raise Unverifiable(f"insufficient disk for drill: need ~{size * 2.3 / 1e9:.0f}GB, have {free / 1e9:.0f}GB at {base}")
    step("archive_located", True, f"{latest} ({size / 1e9:.1f}GB), drill dir {base}")

    tar_local = base / Path(latest).name
    target = base / "restored"
    nonce = uuid.uuid4().hex[:8]
    container = f"nh-restore-drill-{nonce}"
    result = "fail"
    try:
        if not tar_local.exists() or tar_local.stat().st_size != size:
            # Chunked dd-over-ssh, resumable: single 60GB+ ssh streams have hit
            # "message authentication code incorrect" on this path before; a
            # failed chunk retries without restarting the transfer.
            chunk_mb = 512
            print(f"  ...   fetching {size / 1e9:.1f}GB archive (chunked ssh, {chunk_mb}MB chunks)")
            offset = tar_local.stat().st_size if tar_local.exists() else 0
            offset -= offset % (chunk_mb * 1024 * 1024)  # drop any torn tail chunk
            with tar_local.open("r+b" if tar_local.exists() else "wb") as out:
                out.truncate(offset)
                out.seek(offset)
                while offset < size:
                    skip = offset // (1024 * 1024)
                    for attempt in range(5):
                        got = subprocess.run(
                            ["ssh", prod["ssh"],
                             f"dd if='{latest}' bs=1M skip={skip} count={chunk_mb} status=none"],
                            capture_output=True)
                        if got.returncode == 0 and got.stdout:
                            break
                        print(f"  ...   chunk @{skip}MiB failed (attempt {attempt + 1}); retrying")
                    else:
                        raise Unverifiable(f"chunk @{skip}MiB failed 5 times")
                    out.write(got.stdout)
                    offset += len(got.stdout)
                    if len(got.stdout) < chunk_mb * 1024 * 1024 and offset < size:
                        raise Unverifiable(f"short chunk @{skip}MiB before EOF ({offset}/{size})")
            if tar_local.stat().st_size != size:
                raise Unverifiable(f"fetched {tar_local.stat().st_size} bytes, expected {size}")
        remote_sum = ssh_run(prod["ssh"], f"sha256sum '{latest}'").split()[0]
        local_sum = _marker_mod.sha256_file(tar_local)
        if local_sum != remote_sum:
            raise Unverifiable("fetched archive hash differs from the VPS copy")
        step("archive_fetched", True, f"{tar_local} (sha256 verified vs VPS)")

        if target.exists():
            shutil.rmtree(target)
        # backup-prod.py restore = extraction + manifest digest verification +
        # SQLite integrity, refusing paths inside production.
        env = {**os.environ, "NH_RESTORE_TARGET": str(target), "NH_PROD_ROOT": prod["root"]}
        restore = subprocess.run(
            [sys.executable, str(HERE / "deploy" / "backup-prod.py"), "restore", str(tar_local)],
            capture_output=True, text=True, env=env)
        if restore.returncode != 0:
            step("restore_verified", False, restore.stderr.strip()[-300:])
            raise Unverifiable("restore verification failed")
        step("restore_verified", True, "extraction, manifest digests, and SQLite integrity verified")

        server_dir = target / "server"
        (server_dir / "compose.drill.yml").write_text(DRILL_COMPOSE_OVERRIDE.format(
            container=container, port=25599, rcon_port=25598), encoding="utf-8")
        (server_dir / ".env").write_text(DRILL_ENV.format(nonce=nonce), encoding="utf-8")
        compose = ["docker", "compose", "-p", container,
                   "-f", str(server_dir / "compose.yml"), "-f", str(server_dir / "compose.drill.yml")]
        subprocess.run([*compose, "up", "-d", "--no-deps", "minecraft"], check=True, timeout=300)
        # First boot of a restored full-size world walks every spawn chunk;
        # give it 30 minutes before calling it dead.
        deadline = time.monotonic() + 1800
        health = "starting"
        while time.monotonic() < deadline:
            health = subprocess.run(
                ["docker", "inspect", "-f", "{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}", container],
                capture_output=True, text=True).stdout.strip()
            if health in ("healthy", "exited", "dead"):
                break
            time.sleep(10)
        step("world_boots_healthy", health == "healthy", f"container health: {health}")
        if health == "healthy":
            listing = subprocess.run(["docker", "exec", container, "rcon-cli", "list"],
                                     capture_output=True, text=True, timeout=30)
            step("console_answers", listing.returncode == 0, listing.stdout.strip()[:120] or listing.stderr.strip()[:120])
            result = "pass" if listing.returncode == 0 else "fail"
        if result != "pass":
            # Preserve the evidence a failed boot leaves behind.
            logs = subprocess.run(["docker", "logs", "--tail", "150", container],
                                  capture_output=True, text=True)
            print("---- drill container log tail ----")
            print(logs.stdout[-6000:] or logs.stderr[-6000:])
            print("---- end log tail ----")
    finally:
        subprocess.run(["docker", "rm", "-f", container], capture_output=True)
        if not keep:
            shutil.rmtree(target, ignore_errors=True)
            # The tar is the expensive artifact (chunked 60GB+ fetch): only
            # discard it after a PASSING drill; a failed drill retries free.
            if result == "pass":
                tar_local.unlink(missing_ok=True)

    proof = {
        "completed_at": datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z"),
        "archive": latest,
        "archive_bytes": size,
        "duration_seconds": round(time.monotonic() - started),
        "result": result,
        "checks": checks,
    }
    RESTORE_PROOF.parent.mkdir(parents=True, exist_ok=True)
    RESTORE_PROOF.write_text(json.dumps(proof, indent=2) + "\n", encoding="utf-8")
    print(f"proof:    {RESTORE_PROOF} ({result})")
    return proof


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
    contract = sub.add_parser("contract", help="evaluate the promotion contract")
    contract.add_argument("--candidate", required=True)
    contract.add_argument("--repo", type=Path, default=REPO_DEFAULT)
    contract.add_argument("--json", action="store_true")
    proof = sub.add_parser("restore-proof",
                           help="isolated restore drill against the latest archive")
    proof.add_argument("--workdir", type=Path, help="drill scratch dir (default ~/.cache/new-haven-restore-drill)")
    proof.add_argument("--keep", action="store_true", help="keep the fetched tar and restored tree")
    proof.add_argument("--repo", type=Path, default=REPO_DEFAULT)
    args = parser.parse_args()

    try:
        if args.command == "drift":
            report = collect_drift(args.channel, args.repo, args.allowlist)
        elif args.command == "restore-proof":
            proof_report = run_restore_proof(args.repo, args.workdir, args.keep)
            return 0 if proof_report["result"] == "pass" else 1
        else:
            report = run_contract(args.candidate, args.repo)
    except Unverifiable as err:
        payload = {"command": args.command, "unverifiable": str(err)}
        as_json = getattr(args, "json", False)
        print(json.dumps(payload) if as_json else f"UNVERIFIABLE: {err}", file=sys.stderr)
        return 2
    if args.command == "contract":
        print(json.dumps(report, indent=2)) if args.json else print_contract(report)
        return 0 if report["pass"] else 1
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        print_report(report)
    return 1 if report["drift"] else 0


if __name__ == "__main__":
    raise SystemExit(main())
