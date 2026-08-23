#!/usr/bin/env python3
"""Validate New Haven's client resource overrides and generated-pack wiring."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_NAME = "newhaven-client-fixes"
SOURCE = REPO_ROOT / "client" / "resourcepacks" / PACK_NAME
ENABLED_ID = f"file/{PACK_NAME}"

EXPECTED_FILES = {
    "pack.mcmeta",
    "assets/dustydecorations/models/item/copper_lion_door_knocker.json",
    "assets/farmersdelight/textures/block/tray_pie_leftover.png",
    "assets/spudaciousshops/models/block/cushion_light_grey.json",
    "assets/spudaciousshops/models/block/shop_window.json",
}


def load_json(root: Path, relative: str) -> dict:
    path = root / relative
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"{path}: invalid or missing JSON: {exc}") from exc


def validate_resource_pack(root: Path) -> None:
    actual_files = {
        str(path.relative_to(root)) for path in root.rglob("*") if path.is_file()
    }
    if actual_files != EXPECTED_FILES:
        missing = sorted(EXPECTED_FILES - actual_files)
        unexpected = sorted(actual_files - EXPECTED_FILES)
        raise ValueError(
            f"{root}: resource override inventory drifted; "
            f"missing={missing}, unexpected={unexpected}"
        )

    metadata = load_json(root, "pack.mcmeta")
    if metadata.get("pack", {}).get("pack_format") != 34:
        raise ValueError(f"{root}/pack.mcmeta: expected pack_format 34")

    dusty = load_json(
        root,
        "assets/dustydecorations/models/item/copper_lion_door_knocker.json",
    )
    if dusty.get("textures", {}).get("particle") != (
        "dustydecorations:block/liondoorknocker"
    ):
        raise ValueError("copper lion door knocker particle reference regressed")

    tray_alias = root / "assets/farmersdelight/textures/block/tray_pie_leftover.png"
    if hashlib.sha256(tray_alias.read_bytes()).hexdigest() != (
        "2c861f4b178d6516d2490f0c6e82a4db95ed6ca087f255445beef159e1be5738"
    ):
        raise ValueError("guardian soup tray compatibility texture drifted")

    cushion = load_json(
        root, "assets/spudaciousshops/models/block/cushion_light_grey.json"
    )
    if cushion.get("textures", {}).get("1") != (
        "spudaciousshops:block/cushion/light_gray"
    ):
        raise ValueError("light-grey cushion texture spelling regressed")

    window = load_json(root, "assets/spudaciousshops/models/block/shop_window.json")
    elements = window.get("elements", [])
    if {element.get("name") for element in elements} != {
        "main",
        "plaque",
        "leg1",
        "leg2",
    }:
        raise ValueError("shop window element inventory drifted")
    for element in elements:
        expected = "#texture" if element.get("name") == "main" else "#plaque"
        faces = element.get("faces", {})
        if set(faces) != {"north", "east", "south", "west", "up", "down"}:
            raise ValueError(f"shop window {element.get('name')} face inventory drifted")
        for face, definition in faces.items():
            if definition.get("texture") != expected:
                raise ValueError(
                    f"shop window {element.get('name')} {face} does not inherit {expected}"
                )


def validate_generated_pack(pack_dir: Path) -> None:
    installed = pack_dir / "resourcepacks" / PACK_NAME
    validate_resource_pack(installed)

    option_seeds = (
        pack_dir / "options.txt",
        pack_dir / "config" / "defaultoptions" / "options.txt",
    )
    for options in option_seeds:
        try:
            resource_line = next(
                line for line in options.read_text(encoding="utf-8").splitlines()
                if line.startswith("resourcePacks:")
            )
            enabled = json.loads(resource_line.removeprefix("resourcePacks:"))
        except (OSError, StopIteration, json.JSONDecodeError) as exc:
            raise ValueError(
                f"{options}: invalid or missing resourcePacks setting"
            ) from exc
        if ENABLED_ID not in enabled:
            raise ValueError(f"{options}: {ENABLED_ID} is not enabled")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--pack-dir",
        type=Path,
        help="also validate an assembled packwiz client directory",
    )
    args = parser.parse_args()

    validate_resource_pack(SOURCE)
    if args.pack_dir:
        validate_generated_pack(args.pack_dir)
    print("client resource overrides validated")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
