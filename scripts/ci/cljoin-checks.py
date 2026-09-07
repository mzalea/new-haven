#!/usr/bin/env python3
"""Runtime assertions for the client-join smoke test, split out so they are unit-
testable instead of buried in shell string-mangling.

Two checks, both load-bearing for a trustworthy gate:

  * player-online — parse a server `list` reply and confirm a player is present by
    EXACT name. A substring match (grep "SmokeBot") would also pass on "SmokeBottington"
    or a partial-name griefer, so the join could be mis-attributed.

  * pack-applied — confirm the launched Prism instance actually applied the EXACT
    promoted pack, not a mod-compatible cache it already held. packwiz-installer
    records the sha256 of the pack.toml it applied in packwiz.json (packFileHash);
    we compare it to the sha the deploy workflow already verified on the beta host.

Usage:
  cljoin-checks.py player-online NAME
  cljoin-checks.py reset-pack-hash PACKWIZ_JSON
  cljoin-checks.py pack-applied PACKWIZ_JSON [EXPECTED_SHA256]
"""
from __future__ import annotations

import json
import os
import re
import sys
import tempfile

COLOR_CODE = re.compile("§.")
HEX = set("0123456789abcdef")
LIST_MARKER = "players online:"


def online_players(list_output: str) -> list[str]:
    """Return the exact player names from a vanilla/NeoForge `list` reply.

    The reply is 'There are N of a max of M players online: a, b, c'. Minecraft
    names are [A-Za-z0-9_], so a comma split after the marker is unambiguous.
    """
    text = COLOR_CODE.sub("", list_output)
    index = text.find(LIST_MARKER)
    if index == -1:
        return []
    tail = text[index + len(LIST_MARKER):].split("\n", 1)[0]
    return [name.strip() for name in tail.split(",") if name.strip()]


def is_online(list_output: str, player: str) -> bool:
    return player in online_players(list_output)


def applied_pack_sha256(packwiz: object) -> str:
    """Return the sha256 of the pack.toml packwiz-installer last applied, or raise
    ValueError if packwiz.json is missing the hash or it is not a sha256 digest."""
    if not isinstance(packwiz, dict):
        raise ValueError("packwiz.json is not a JSON object")
    pack_hash = packwiz.get("packFileHash")
    if not isinstance(pack_hash, dict):
        raise ValueError("packwiz.json has no packFileHash object")
    if pack_hash.get("type") != "sha256":
        raise ValueError(f"packFileHash type is {pack_hash.get('type')!r}, expected 'sha256'")
    value = pack_hash.get("value")
    if not isinstance(value, str) or len(value) != 64 or any(c not in HEX for c in value):
        raise ValueError("packFileHash value is not a lowercase sha256 digest")
    return value


def pack_applied_matches(packwiz: object, expected_sha: str) -> bool:
    return applied_pack_sha256(packwiz) == expected_sha


def reset_pack_hash(path: str) -> None:
    """Clear only the cached pack hash so packwiz-installer must check this launch.

    Keep cachedFiles intact: deleting packwiz.json would lose the inventory packwiz
    needs to remove files that disappeared from the pack.
    """
    try:
        with open(path, encoding="utf-8") as fh:
            packwiz = json.load(fh)
    except FileNotFoundError:
        return
    except (OSError, ValueError) as exc:
        raise ValueError(f"cannot read packwiz.json: {exc}") from exc
    if not isinstance(packwiz, dict):
        raise ValueError("packwiz.json is not a JSON object")
    packwiz["packFileHash"] = None

    directory = os.path.dirname(os.path.abspath(path))
    temp_path = None
    try:
        with tempfile.NamedTemporaryFile(
            "w", encoding="utf-8", dir=directory, prefix=".packwiz.json.", delete=False
        ) as fh:
            temp_path = fh.name
            json.dump(packwiz, fh)
            fh.write("\n")
        os.replace(temp_path, path)
    finally:
        if temp_path and os.path.exists(temp_path):
            os.unlink(temp_path)


def _cmd_player_online(argv: list[str]) -> int:
    if len(argv) != 1:
        sys.exit("usage: cljoin-checks.py player-online NAME")
    return 0 if is_online(sys.stdin.read(), argv[0]) else 1


def _cmd_reset_pack_hash(argv: list[str]) -> int:
    if len(argv) != 1:
        sys.exit("usage: cljoin-checks.py reset-pack-hash PACKWIZ_JSON")
    try:
        reset_pack_hash(argv[0])
    except (OSError, ValueError) as exc:
        print(f"cljoin-checks: {exc}", file=sys.stderr)
        return 1
    return 0


def _cmd_pack_applied(argv: list[str]) -> int:
    if len(argv) not in (1, 2):
        sys.exit("usage: cljoin-checks.py pack-applied PACKWIZ_JSON [EXPECTED_SHA256]")
    try:
        with open(argv[0], encoding="utf-8") as fh:
            packwiz = json.load(fh)
    except (OSError, ValueError) as exc:
        print(f"cljoin-checks: cannot read packwiz.json: {exc}", file=sys.stderr)
        return 1
    try:
        applied = applied_pack_sha256(packwiz)
    except ValueError as exc:
        print(f"cljoin-checks: {exc}", file=sys.stderr)
        return 1
    expected = argv[1] if len(argv) == 2 else ""
    if not expected:
        print(f"cljoin-checks: instance has an applied pack ({applied}); no expected sha to compare")
        return 0
    if applied != expected:
        print(f"cljoin-checks: applied pack sha256 {applied} != expected {expected}", file=sys.stderr)
        return 1
    print(f"cljoin-checks: instance applied the expected pack ({applied})")
    return 0


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        sys.exit(
            "usage: cljoin-checks.py {player-online NAME | reset-pack-hash PACKWIZ_JSON | "
            "pack-applied PACKWIZ_JSON [EXPECTED_SHA256]}"
        )
    command, rest = argv[1], argv[2:]
    if command == "player-online":
        return _cmd_player_online(rest)
    if command == "reset-pack-hash":
        return _cmd_reset_pack_hash(rest)
    if command == "pack-applied":
        return _cmd_pack_applied(rest)
    sys.exit(f"cljoin-checks: unknown command {command!r}")


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
