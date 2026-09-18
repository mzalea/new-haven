#!/usr/bin/env python3

from __future__ import annotations

import argparse
import hashlib
import json
import time
import tomllib
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any


def validate_publication(
    marker: dict[str, Any],
    pack_toml: bytes,
    expected_channel: str,
    expected_sha: str,
    expected_version: str,
    require_clean: bool = False,
    expected_pack_sha: str | None = None,
) -> list[str]:
    errors: list[str] = []
    source = marker.get("source") if isinstance(marker.get("source"), dict) else {}
    if marker.get("schema_version") != 1:
        errors.append("marker schema_version is not 1")
    if marker.get("kind") != "client_publish":
        errors.append("marker kind is not client_publish")
    if marker.get("channel") != expected_channel:
        errors.append(f"marker channel is {marker.get('channel')!r}, expected {expected_channel!r}")
    if source.get("sha") != expected_sha:
        errors.append(f"marker SHA is {source.get('sha')!r}, expected {expected_sha!r}")
    if require_clean and (source.get("kind") != "github" or source.get("dirty") is not False):
        errors.append("publication is not a clean GitHub revision")
    if marker.get("version") != expected_version:
        errors.append(f"marker version is {marker.get('version')!r}, expected {expected_version!r}")

    actual_hash = hashlib.sha256(pack_toml).hexdigest()
    if expected_pack_sha is not None and actual_hash != expected_pack_sha:
        errors.append("public pack.toml differs from the expected artifact")
    marker_hash = marker.get("pack_toml_sha256")
    if not isinstance(marker_hash, str) or len(marker_hash) != 64 or any(character not in "0123456789abcdef" for character in marker_hash):
        errors.append("marker pack_toml_sha256 is not a lowercase SHA-256 digest")
    elif marker_hash != actual_hash:
        errors.append("public pack.toml does not match the publication marker")
    try:
        pack_version = tomllib.loads(pack_toml.decode("utf-8")).get("version")
    except (UnicodeDecodeError, tomllib.TOMLDecodeError):
        errors.append("public pack.toml is not valid UTF-8 TOML")
    else:
        if pack_version != expected_version:
            errors.append(f"public pack.toml version is {pack_version!r}, expected {expected_version!r}")
    return errors


def fetch(url: str, nonce: int) -> bytes:
    separator = "&" if urllib.parse.urlsplit(url).query else "?"
    request = urllib.request.Request(
        f"{url}{separator}nh_verify={nonce}",
        headers={"Cache-Control": "no-cache", "User-Agent": "new-haven-deploy-gate"},
    )
    with urllib.request.urlopen(request, timeout=15) as response:
        return response.read()


def wait_for_publication(
    base_url: str,
    expected_channel: str,
    expected_sha: str,
    expected_version: str,
    timeout: int,
    interval: int,
    require_clean: bool = False,
    expected_pack_sha: str | None = None,
) -> dict[str, Any]:
    deadline = time.monotonic() + timeout
    last_error = "publication has not been checked"
    attempt = 0
    while time.monotonic() < deadline:
        attempt += 1
        try:
            marker = json.loads(fetch(f"{base_url}/status.json", attempt))
            pack_toml = fetch(f"{base_url}/pack.toml", attempt)
            if not isinstance(marker, dict):
                raise ValueError("publication marker is not a JSON object")
            errors = validate_publication(marker, pack_toml, expected_channel, expected_sha, expected_version, require_clean, expected_pack_sha)
            if not errors:
                return marker
            last_error = "; ".join(errors)
        except (OSError, urllib.error.URLError, json.JSONDecodeError, ValueError) as exc:
            last_error = str(exc)
        time.sleep(interval)
    raise RuntimeError(f"client pack did not become current within {timeout}s: {last_error}")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Wait for an exact client pack to reach the public host")
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--base-url")
    source.add_argument("--marker-file")
    parser.add_argument("--pack-file")
    parser.add_argument("--channel", choices=["beta", "prod"], required=True)
    parser.add_argument("--source-sha", required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--require-clean", action="store_true")
    parser.add_argument("--expected-pack-sha")
    parser.add_argument("--timeout", type=int, default=300)
    parser.add_argument("--interval", type=int, default=5)
    parser.add_argument(
        "--emit-pack-sha",
        help="on success, write the verified pack.toml sha256 here (for the join gate)",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    if args.marker_file:
        if not args.pack_file:
            raise SystemExit("--pack-file is required with --marker-file")
        marker = json.loads(Path(args.marker_file).read_text(encoding="utf-8"))
        if not isinstance(marker, dict):
            raise SystemExit("publication marker is not a JSON object")
        errors = validate_publication(
            marker,
            Path(args.pack_file).read_bytes(),
            args.channel,
            args.source_sha,
            args.version,
            args.require_clean,
            args.expected_pack_sha,
        )
        if errors:
            raise SystemExit("; ".join(errors))
    else:
        marker = wait_for_publication(
            args.base_url.rstrip("/"),
            args.channel,
            args.source_sha,
            args.version,
            args.timeout,
            args.interval,
            args.require_clean,
            args.expected_pack_sha,
        )
    if args.emit_pack_sha:
        # Validation above guarantees pack_toml_sha256 is a 64-hex digest equal to the
        # sha256 of the public pack.toml — the exact hash packwiz-installer will compute.
        Path(args.emit_pack_sha).write_text(f"{marker['pack_toml_sha256']}\n", encoding="utf-8")
    print(f"client pack verified for {args.source_sha} ({args.version})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
