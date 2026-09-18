#!/usr/bin/env python3
"""Reuse main CI only for a proven, same-tree production promotion.

Unavailable or mismatched evidence requests the full normal suite. Production's
client-join, backup, and handoff gates are independent and are never bypassed.
"""
import argparse
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import time
import tomllib


def load_script(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


HERE = Path(__file__).resolve().parent
beta = load_script("beta_candidate", HERE / "verify-beta-candidate.py")
publication = load_script("client_publication", HERE.parent / "verify-client-pack.py")


def eligible(event_name: str, event: dict, repository: str) -> bool:
    if event_name != "pull_request" or not isinstance(event, dict):
        return False
    pr = event.get("pull_request")
    if not isinstance(pr, dict):
        return False
    base, head = pr.get("base"), pr.get("head")
    if not isinstance(base, dict) or not isinstance(head, dict):
        return False
    return (base.get("ref") == "release/prod"
            and isinstance(base.get("repo"), dict)
            and isinstance(head.get("repo"), dict)
            and base["repo"].get("full_name") == repository
            and head["repo"].get("full_name") == repository)


def github_json(endpoint: str):
    result = subprocess.run(["gh", "api", endpoint], capture_output=True, text=True, timeout=15)
    if result.returncode:
        raise ValueError(f"GitHub evidence unavailable for {endpoint} (exit {result.returncode})")
    return json.loads(result.stdout)


def successful_main_run(run: dict, sha: str, repository: str, current_run_id: int) -> None:
    if not isinstance(run, dict):
        raise ValueError("CI evidence is not a run object")
    expected = {"event": "push", "head_branch": "main", "head_sha": sha,
                "path": ".github/workflows/ci.yml", "status": "completed", "conclusion": "success"}
    if any(run.get(key) != value for key, value in expected.items()):
        raise ValueError("latest main CI for beta is not a completed successful push run")
    if (type(run.get("id")) is not int or run["id"] <= 0 or run["id"] == current_run_id
            or type(run.get("run_attempt")) is not int or run["run_attempt"] < 1
            or not isinstance(run.get("head_repository"), dict)
            or run["head_repository"].get("full_name") != repository):
        raise ValueError("CI run identity is missing or does not belong to this repository")


def successful_jobs(payload: dict) -> None:
    if not isinstance(payload, dict) or not isinstance(payload.get("jobs"), list):
        raise ValueError("CI job evidence is malformed")
    jobs = payload["jobs"]
    if not jobs or payload.get("total_count") != len(jobs):
        raise ValueError("CI job evidence is empty or incomplete")
    if any(not isinstance(job, dict) or job.get("status") != "completed"
           or job.get("conclusion") not in ("success", "skipped") for job in jobs):
        raise ValueError("CI has an unfinished, failed, or cancelled job")
    gate = [job for job in jobs if job.get("name") == "ci complete"]
    if len(gate) != 1 or gate[0]["conclusion"] != "success":
        raise ValueError("successful ci complete gate is missing")


def latest_run(payload: dict) -> dict:
    runs = payload.get("workflow_runs") if isinstance(payload, dict) else None
    if not isinstance(runs, list) or not runs or any(
            not isinstance(run, dict) or type(run.get("id")) is not int for run in runs):
        raise ValueError("no usable main CI run evidence for the deployed beta revision")
    return max(runs, key=lambda item: item["id"])


def reuse_evidence(repo: Path, target_sha: str, event_name: str, event: dict,
                   repository: str, beta_root: str, current_run_id: int) -> dict:
    if not eligible(event_name, event, repository):
        raise ValueError("not a same-repository pull request into release/prod")
    if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repository) or not beta_root:
        raise ValueError("repository or permanent beta home is missing/invalid")

    marker = beta.healthy_beta_marker(Path(beta_root))
    beta_sha = beta.matching_beta_sha(repo, target_sha, marker)
    # Component equivalence is enough for compatibility, not for skipping tests
    # of changed CI/tooling/docs. Reuse still requires the complete tested tree.
    if marker.get("kind") == "component_deployment":
        trees = [subprocess.check_output(["git", "-C", str(repo), "rev-parse", sha + "^{tree}"], text=True).strip()
                 for sha in (target_sha, beta_sha)]
        if trees[0] != trees[1]:
            raise ValueError("CI reuse requires the complete evaluated beta tree")
    # Query only this workflow, this exact SHA, main, and push events. Never reuse
    # a promotion run or walk backwards to cherry-pick a green result after a failure.
    endpoint = f"repos/{repository}/actions/workflows/ci.yml/runs"
    query = f"{endpoint}?branch=main&event=push&head_sha={beta_sha}&per_page=100"
    run = latest_run(github_json(query))
    successful_main_run(run, beta_sha, repository, current_run_id)
    run_url = f"repos/{repository}/actions/runs/{run['id']}"
    successful_jobs(github_json(f"{run_url}/attempts/{run['run_attempt']}/jobs?per_page=100"))

    version_text = subprocess.check_output(
        ["git", "-C", str(repo), "show", f"{target_sha}:pack/version.toml"], text=True, timeout=15)
    version = tomllib.loads(version_text)["version"]
    client_record = marker.get("components", {}).get("client") if marker.get("kind") == "component_deployment" else None
    if (client_record.get("version") if client_record else marker.get("version")) != version:
        raise ValueError("beta server version differs from the candidate")
    nonce = time.time_ns()
    client = json.loads(publication.fetch("https://pack.mzalea.com/beta/status.json", nonce))
    pack = publication.fetch("https://pack.mzalea.com/beta/pack.toml", nonce)
    if not isinstance(client, dict) or not isinstance(client.get("source"), dict):
        raise ValueError("beta publication marker is malformed")
    if client["source"].get("kind") != "github" or client["source"].get("dirty") is not False:
        raise ValueError("beta publication is not a clean GitHub release")
    publication_sha = client_record["source_sha"] if client_record else beta_sha
    errors = publication.validate_publication(client, pack, "beta", publication_sha, version)
    if client_record and client.get("pack_toml_sha256") != client_record.get("pack_sha256"):
        raise ValueError("public pack differs from the applied client receipt")
    if errors:
        raise ValueError("; ".join(errors))

    # A deployment or CI rerun during these reads invalidates this proof.
    if beta.healthy_beta_marker(Path(beta_root)) != marker:
        raise ValueError("beta changed during the evidence check")
    latest = latest_run(github_json(query))
    successful_main_run(latest, beta_sha, repository, current_run_id)
    if latest["id"] != run["id"] or latest["run_attempt"] != run["run_attempt"]:
        raise ValueError("main CI attempt changed during the evidence check")
    return {"target_sha": target_sha, "beta_sha": beta_sha, "ci_run_id": run["id"],
            "ci_run_attempt": run["run_attempt"],
            "ci_url": f"https://github.com/{repository}/actions/runs/{run['id']}",
            "pack_sha256": client["pack_toml_sha256"]}


def decide(*args) -> tuple[dict | None, str]:
    try:
        return reuse_evidence(*args), "verified identical promotion source and green main CI"
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as exc:
        # Fail safe by running tests, not by treating missing evidence as a pass.
        return None, str(exc)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, required=True)
    parser.add_argument("--target-sha", required=True)
    parser.add_argument("--repository", required=True)
    parser.add_argument("--event", type=Path, required=True)
    parser.add_argument("--event-name", default=os.environ.get("GITHUB_EVENT_NAME", ""))
    parser.add_argument("--beta-root", required=True)
    args = parser.parse_args()
    try:
        event = json.loads(args.event.read_text())
    except (OSError, ValueError) as exc:
        evidence, reason = None, f"event evidence unavailable: {exc}"
    else:
        evidence, reason = decide(args.repo, args.target_sha, args.event_name, event,
                                  args.repository, args.beta_root, int(os.environ.get("GITHUB_RUN_ID", "0")))
    print(json.dumps({"reuse_ci": evidence is not None, "reason": reason, "evidence": evidence}, indent=2))
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as stream:
            stream.write(f"reuse_ci={'true' if evidence else 'false'}\n")
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as stream:
            if evidence:
                stream.write(f"### Verified promotion CI reuse\n\n"
                             f"- Candidate: `{evidence['target_sha']}`\n"
                             f"- Healthy beta, identical Git tree: `{evidence['beta_sha']}`\n"
                             f"- Successful main CI: {evidence['ci_url']} (attempt {evidence['ci_run_attempt']})\n"
                             f"- Public beta pack SHA-256: `{evidence['pack_sha256']}`\n\n"
                             "Production join, backup, and handoff gates still run.\n")
            else:
                stream.write(f"### Full CI required\n\n{reason}\n")


if __name__ == "__main__":
    main()
