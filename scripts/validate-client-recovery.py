#!/usr/bin/env python3

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from typing import Any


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
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    try:
        marker = json.loads(args.marker.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise SystemExit(f"cannot read server marker: {exc}") from exc
    if not isinstance(marker, dict):
        raise SystemExit("server marker is not a JSON object")
    errors = validate_marker(marker, args.channel)
    if errors:
        raise SystemExit("; ".join(errors))
    if args.github_output:
        with args.github_output.open("a", encoding="utf-8") as output:
            output.write(f"source_sha={marker['source']['sha']}\n")
            output.write(f"version={marker['version']}\n")
    print(f"recovery contract: {args.channel} {marker['source']['sha']} ({marker['version']})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
