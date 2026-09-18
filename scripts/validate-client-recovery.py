#!/usr/bin/env python3

from __future__ import annotations

import argparse
import importlib.util
import json
import re
from pathlib import Path
from typing import Any


def recovery_contract(marker: dict[str, Any], channel: str) -> dict[str, Any]:
    if marker.get("kind") != "component_deployment":
        errors = validate_marker(marker, channel)
        if errors:
            raise ValueError("; ".join(errors))
        return {"source_sha": marker["source"]["sha"], "version": marker["version"], "pack_sha256": ""}
    spec = importlib.util.spec_from_file_location("components", Path(__file__).parent / "deploy/component-plan.py")
    components = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(components)
    components.validate_state(marker, channel)
    if marker.get("uncertain"):
        raise ValueError("component deployment is uncertain")
    evaluated = marker.get("evaluated_source", {})
    if not isinstance(evaluated, dict) or evaluated.get("kind") != "github" or evaluated.get("dirty") is not False or not components.valid_hash(evaluated.get("sha"), components.SHA):
        raise ValueError("component deployment is incomplete")
    required = {"server", "data", "client"} | ({"bot"} if channel == "prod" else set())
    if not required.issubset(marker["components"]):
        raise ValueError("component deployment is incomplete")
    client = marker["components"]["client"]
    if not components.valid_hash(client.get("pack_sha256"), components.HASH) or not isinstance(client.get("version"), str) or not client["version"]:
        raise ValueError("client recovery identity missing")
    return {"source_sha": client["source_sha"], "version": client["version"], "pack_sha256": client["pack_sha256"]}


def validate_marker(marker: dict[str, Any], channel: str) -> list[str]:
    errors: list[str] = []
    source = marker.get("source") if isinstance(marker.get("source"), dict) else {}
    if marker.get("schema_version") != 1:
        errors.append("server marker schema_version is not 1")
    if marker.get("kind") != "server_deploy":
        errors.append("marker kind is not server_deploy")
    if marker.get("channel") != channel:
        errors.append(f"marker channel is not {channel}")
    sha = source.get("sha")
    if not isinstance(sha, str) or not re.fullmatch(r"[0-9a-f]{40}", sha):
        errors.append("server marker source SHA is invalid")
    if source.get("dirty") is not False:
        errors.append("server marker does not describe a clean deployment")
    if source.get("kind") != "github":
        errors.append("server marker is not tied to a GitHub revision")
    if not isinstance(marker.get("version"), str) or not marker["version"]:
        errors.append("server marker version is invalid")
    if not isinstance(marker.get("health_verified_at"), str) or not marker["health_verified_at"]:
        errors.append("server marker has no health verification timestamp")
    return errors


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Validate a manual client recovery against deployed server state")
    parser.add_argument("--channel", choices=["beta", "prod"], required=True)
    parser.add_argument("--marker", type=Path, required=True)
    parser.add_argument("--github-output", type=Path)
    parser.add_argument("--field", choices=("source_sha", "version", "pack_sha256"))
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        marker = json.loads(args.marker.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise SystemExit(f"cannot read server marker: {exc}") from exc
    if not isinstance(marker, dict):
        raise SystemExit("server marker is not a JSON object")
    contract = recovery_contract(marker, args.channel)
    if args.github_output:
        with args.github_output.open("a", encoding="utf-8") as output:
            output.write(f"source_sha={contract['source_sha']}\n")
            output.write(f"version={contract['version']}\n")
    if args.field:
        print(contract[args.field])
    else:
        print(f"recovery contract: {args.channel} {contract['source_sha']} ({contract['version']})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
