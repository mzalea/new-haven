#!/usr/bin/env python3
"""Validate New Haven's client resource overrides and generated-pack wiring."""

from __future__ import annotations

import argparse
import hashlib
import json
import tomllib
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_NAME = "newhaven-client-fixes"
SOURCE = REPO_ROOT / "client" / "resourcepacks" / PACK_NAME
CONFIG_SOURCE = REPO_ROOT / "client" / "config" / "defaultoptions-common.toml"
ENABLED_ID = f"file/{PACK_NAME}"
JOURNAL_HANDLER_ID = "resource-packs"

EXPECTED_FILES = {
    "pack.mcmeta",
    "assets/dustydecorations/models/item/copper_lion_door_knocker.json",
    "assets/farmersdelight/textures/block/tray_pie_leftover.png",
    "assets/spudaciousshops/models/block/cushion_light_grey.json",
    "assets/spudaciousshops/models/block/shop_window.json",
    # New Haven UI font: Open Sans (Apache-2.0) layered over vanilla via a default-font override.
    "OpenSans-LICENSE.txt",
    "assets/minecraft/font/default.json",
    "assets/minecraft/font/opensans/OpenSans-Regular.ttf",
}


def load_json(root: Path, relative: str) -> dict:
    path = root / relative
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"{path}: invalid or missing JSON: {exc}") from exc


def load_default_resource_packs(path: Path) -> list[str]:
    try:
        config = tomllib.loads(path.read_text(encoding="utf-8"))
    except (OSError, tomllib.TOMLDecodeError) as exc:
        raise ValueError(f"{path}: invalid or missing TOML: {exc}") from exc
    configured = config.get("defaultResourcePacks")
    if not isinstance(configured, list) or not all(
        isinstance(value, str) for value in configured
    ):
        raise ValueError(f"{path}: defaultResourcePacks must be a string list")
    return configured


def resource_pack_defaults_pending(profile_dir: Path) -> bool:
    # Mirrors the pinned Default Options 21.1.8 resource-packs journal gate.
    validate_resource_pack(profile_dir / "resourcepacks" / PACK_NAME)
    configured = load_default_resource_packs(
        profile_dir / "config" / "defaultoptions-common.toml"
    )
    if ENABLED_ID not in configured:
        raise ValueError(f"profile does not configure {ENABLED_ID}")

    journal_path = profile_dir / "defaultoptions.journal.json"
    if not journal_path.exists():
        return True
    try:
        journal = json.loads(journal_path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"{journal_path}: invalid journal JSON: {exc}") from exc
    entries = journal.get("journal", []) if isinstance(journal, dict) else []
    return not any(
        isinstance(entry, dict) and entry.get("id") == JOURNAL_HANDLER_ID
        for entry in entries
    )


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

    # UI font override: Open Sans must be the LAST provider (Minecraft reverses the list and takes
    # the first hit, so last == highest priority) and the vanilla stack must remain referenced so
    # glyphs Open Sans lacks (│ ✦ →) still fall back to Unifont instead of rendering as tofu.
    font = load_json(root, "assets/minecraft/font/default.json")
    providers = font.get("providers", [])
    if not providers or providers[-1].get("type") != "ttf":
        raise ValueError("default font: Open Sans ttf provider must be listed last")
    if providers[-1].get("file") != "minecraft:opensans/OpenSans-Regular.ttf":
        raise ValueError("default font: ttf provider file reference regressed")
    referenced = {p.get("id") for p in providers if p.get("type") == "reference"}
    if "minecraft:include/default" not in referenced:
        raise ValueError("default font: vanilla fallback (include/default) must stay referenced")
    ttf_path = root / "assets/minecraft/font/opensans/OpenSans-Regular.ttf"
    if not ttf_path.is_file() or ttf_path.stat().st_size == 0:
        raise ValueError("default font: bundled Open Sans ttf is missing or empty")


def validate_activation_config(path: Path) -> list[str]:
    # newhaven-client-fixes first; any further entries are bundled Modrinth packs.
    configured = load_default_resource_packs(path)
    if not configured or configured[0] != ENABLED_ID:
        raise ValueError(f"{path}: defaultResourcePacks must start with {ENABLED_ID}")
    if len(set(configured)) != len(configured):
        raise ValueError(f"{path}: defaultResourcePacks lists a pack twice")
    for pack_id in configured:
        if not pack_id.startswith("file/"):
            raise ValueError(f"{path}: {pack_id!r} is not a file/ resource pack id")
    return configured


def validate_bundled_resource_packs(pack_dir: Path, configured: list[str]) -> None:
    # Default Options enables packs by zip name; a version bump that renames the
    # zip would silently leave every new profile without it. Bundled packs and
    # enabled defaults must name the same files.
    bundled: set[str] = set()
    for metafile in sorted((pack_dir / "resourcepacks").glob("*.pw.toml")):
        try:
            filename = tomllib.loads(metafile.read_text(encoding="utf-8")).get("filename")
        except (OSError, tomllib.TOMLDecodeError) as exc:
            raise ValueError(f"{metafile}: invalid or missing TOML: {exc}") from exc
        if not isinstance(filename, str) or not filename:
            raise ValueError(f"{metafile}: missing filename")
        bundled.add(f"file/{filename}")
    enabled = set(configured) - {ENABLED_ID}
    if bundled != enabled:
        raise ValueError(
            "bundled resource packs and defaultResourcePacks differ: "
            f"bundled-not-enabled={sorted(bundled - enabled)}, "
            f"enabled-not-bundled={sorted(enabled - bundled)}"
        )


def validate_shaderpack_selection(pack_dir: Path) -> None:
    # Iris loads whatever shaderPack= names; a name that matches no bundled zip
    # silently drops every player to vanilla rendering.
    metafiles = sorted((pack_dir / "shaderpacks").glob("*.pw.toml"))
    bundled: set[str] = set()
    for metafile in metafiles:
        try:
            filename = tomllib.loads(metafile.read_text(encoding="utf-8")).get("filename")
        except (OSError, tomllib.TOMLDecodeError) as exc:
            raise ValueError(f"{metafile}: invalid or missing TOML: {exc}") from exc
        if isinstance(filename, str):
            bundled.add(filename)
    iris = pack_dir / "config" / "iris.properties"
    try:
        lines = iris.read_text(encoding="utf-8").splitlines()
    except OSError as exc:
        raise ValueError(f"{iris}: missing: {exc}") from exc
    selected = [line[len("shaderPack="):] for line in lines if line.startswith("shaderPack=")]
    if len(selected) != 1:
        raise ValueError(f"{iris}: expected exactly one shaderPack= line, found {len(selected)}")
    if selected[0] not in bundled:
        raise ValueError(
            f"{iris}: shaderPack={selected[0]!r} is not a bundled shaderpack {sorted(bundled)}"
        )


def validate_generated_pack(pack_dir: Path) -> None:
    installed = pack_dir / "resourcepacks" / PACK_NAME
    validate_resource_pack(installed)
    configured = validate_activation_config(
        pack_dir / "config" / "defaultoptions-common.toml"
    )
    validate_bundled_resource_packs(pack_dir, configured)
    validate_shaderpack_selection(pack_dir)

    for options in (
        pack_dir / "options.txt",
        pack_dir / "config" / "defaultoptions" / "options.txt",
    ):
        if options.exists() and any(
            pack_id in options.read_text(encoding="utf-8") for pack_id in configured
        ):
            raise ValueError(f"{options}: resource pack must use journal migration")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--pack-dir",
        type=Path,
        help="also validate an assembled packwiz client directory",
    )
    args = parser.parse_args()

    validate_resource_pack(SOURCE)
    validate_activation_config(CONFIG_SOURCE)
    if args.pack_dir:
        validate_generated_pack(args.pack_dir)
    print("client resource overrides validated")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
