#!/usr/bin/env python3
"""Validate New Haven's pack-owned JEI blacklist and its generated-pack wiring.

The blacklist ships as ``client/config/jei/blacklist.json`` and is copied verbatim
into each generated client pack's ``config/jei/`` by ``scripts/gen-client-pack.sh``.
JEI (19.39.0.372, NeoForge 1.21.1) parses it with a strict codec, so a malformed
entry is silently dropped in-game. This script fails closed on any format drift.

Usage:
    validate-client-jei.py                 # check the tracked source only
    validate-client-jei.py --pack-dir DIR  # also assert DIR/config/jei/blacklist.json
                                           # matches the source byte-for-byte
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
SOURCE = REPO_ROOT / "client" / "config" / "jei" / "blacklist.json"

VALID_HIDE_MODES = {"SINGLE", "WILDCARD"}
# JEI ingredient-type uids we ship entries for. Items are "item_stack"
# (mezz.jei.api.constants.VanillaTypes.ITEM_STACK#getUid); fluids are "fluid_stack".
KNOWN_TYPES = {"item_stack", "fluid_stack"}


def load_blacklist(path: Path) -> list:
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"{path}: invalid or missing JSON: {exc}") from exc
    if not isinstance(data, list):
        raise ValueError(f"{path}: top level must be a JSON array")
    return data


def validate_blacklist(path: Path) -> None:
    data = load_blacklist(path)
    if not data:
        raise ValueError(f"{path}: array is empty; first element must be the header")

    header = data[0]
    # JEI writes the schema header as the first array element and reads the rest as
    # ingredient entries. Version 2 is what JEI 19.39.0.372 emits.
    if not isinstance(header, dict) or header != {"version": 2}:
        raise ValueError(f'{path}: first element must be exactly {{"version":2}}')

    seen: set[tuple[str, str, str]] = set()
    for index, entry in enumerate(data[1:], start=1):
        where = f"{path}: entry {index}"
        if not isinstance(entry, dict):
            raise ValueError(f"{where}: must be a JSON object")
        # The codec is strict: exactly hide_mode + ingredient, nothing else.
        if set(entry) != {"hide_mode", "ingredient"}:
            raise ValueError(
                f"{where}: keys must be exactly "
                f"{{hide_mode, ingredient}}, got {sorted(entry)}"
            )
        hide_mode = entry["hide_mode"]
        if hide_mode not in VALID_HIDE_MODES:
            raise ValueError(
                f"{where}: hide_mode {hide_mode!r} not in {sorted(VALID_HIDE_MODES)}"
            )
        ingredient = entry["ingredient"]
        if not isinstance(ingredient, dict):
            raise ValueError(f"{where}: ingredient must be a JSON object")
        itype = ingredient.get("type")
        if itype not in KNOWN_TYPES:
            raise ValueError(
                f"{where}: ingredient.type {itype!r} not in {sorted(KNOWN_TYPES)}"
            )
        ingredient_id = ingredient.get("id")
        if not isinstance(ingredient_id, str) or ":" not in ingredient_id:
            raise ValueError(
                f"{where}: ingredient.id must be a 'namespace:path' string, "
                f"got {ingredient_id!r}"
            )
        # item_stack entries use ItemStack.STRICT_SINGLE_ITEM_CODEC: a plain item is
        # just {type, id} with no count. Reject a stray count to catch codec drift.
        if itype == "item_stack" and set(ingredient) - {"type", "id"}:
            raise ValueError(
                f"{where}: item_stack ingredient must be only "
                f"{{type, id}}, got {sorted(ingredient)}"
            )
        key = (hide_mode, itype, ingredient_id)
        if key in seen:
            raise ValueError(f"{where}: duplicate entry {key}")
        seen.add(key)


def validate_pack_copy(pack_dir: Path) -> None:
    copied = pack_dir / "config" / "jei" / "blacklist.json"
    if not copied.exists():
        raise ValueError(f"generated pack missing JEI blacklist: {copied}")
    validate_blacklist(copied)
    if copied.read_text(encoding="utf-8") != SOURCE.read_text(encoding="utf-8"):
        raise ValueError(
            f"{copied}: does not match source {SOURCE}; regenerate the client pack"
        )


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--pack-dir",
        type=Path,
        help="generated client pack root to check for an installed, matching copy",
    )
    args = parser.parse_args()

    try:
        validate_blacklist(SOURCE)
        if args.pack_dir is not None:
            validate_pack_copy(args.pack_dir)
    except ValueError as exc:
        print(f"ERROR: {exc}")
        return 1

    target = "source + generated pack" if args.pack_dir else "source"
    print(f"OK: JEI blacklist valid ({target})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
