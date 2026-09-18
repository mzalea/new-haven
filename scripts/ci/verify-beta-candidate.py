#!/usr/bin/env python3
"""Resolve healthy beta provenance for a production candidate, allowing merge SHAs.

Only identical Git trees qualify. An ancestor relationship or matching version
string is not enough. Publication/hash verification follows using the returned
beta source SHA; the smoke still builds and tests the promotion checkout.
"""
import argparse
import importlib.util
import json
from pathlib import Path
import re
import subprocess

SPEC = importlib.util.spec_from_file_location(
    "client_recovery", Path(__file__).resolve().parents[1] / "validate-client-recovery.py")
recovery = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(recovery)
COMPONENT_SPEC = importlib.util.spec_from_file_location(
    "component_plan", Path(__file__).resolve().parents[1] / "deploy/component-plan.py")
components = importlib.util.module_from_spec(COMPONENT_SPEC)
COMPONENT_SPEC.loader.exec_module(components)


def matching_beta_sha(repo: Path, target_sha: str, marker: dict) -> str:
    if not isinstance(marker, dict):
        raise ValueError("beta marker must be a JSON object")
    if marker.get("kind") == "component_deployment":
        return components.verify_evaluation(repo, target_sha, marker, "beta")
    errors = recovery.validate_marker(marker, "beta")
    if errors:
        raise ValueError("; ".join(errors))
    beta_sha = marker["source"]["sha"]
    if not re.fullmatch(r"[0-9a-f]{40}", target_sha):
        raise ValueError("target SHA must be an exact Git commit")
    trees = [subprocess.check_output(
        ["git", "-C", str(repo), "rev-parse", "--verify", sha + "^{commit}^{tree}"],
        text=True).strip() for sha in (target_sha, beta_sha)]
    if trees[0] != trees[1]:
        raise ValueError("production candidate differs from healthy beta's source tree")
    return beta_sha


def healthy_beta_marker(beta_root: Path) -> dict:
    data = beta_root / "server/beta/data"
    if (data / ".newhaven-handoff-failure.json").exists():
        raise ValueError("beta handoff is quarantined")
    health = subprocess.check_output([
        "docker", "inspect", "--format",
        "{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{end}}", "new-haven-beta"
    ], text=True, timeout=10).strip()
    if health != "true healthy":
        raise ValueError("beta must be running and healthy")
    component_path = data / ".newhaven-components.json"
    if component_path.exists() or component_path.is_symlink():
        return components.read_json(component_path)
    return json.loads((data / ".newhaven-deploy.json").read_text())


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, required=True)
    parser.add_argument("--target-sha", required=True)
    parser.add_argument("--beta-root", type=Path, required=True)
    args = parser.parse_args()
    marker = healthy_beta_marker(args.beta_root)
    print(matching_beta_sha(args.repo, args.target_sha, marker))


if __name__ == "__main__":
    main()
