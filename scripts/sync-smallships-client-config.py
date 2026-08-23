#!/usr/bin/env python3
"""Seed a client pack with the Small Ships config mounted by its server channel."""

from __future__ import annotations

import argparse
import re
import sys
import tomllib
from pathlib import Path


CONTAINER_PATH = "/config/smallships-common.toml"
DEFAULT_PATH = Path("config/defaultoptions/extra/config/smallships-common.toml")
LOCAL_PATH = Path("config/smallships-common.toml")
HULLS = ("Cog", "Brigg", "Galley", "Drakkar")
ATTRIBUTE_SUFFIXES = (
    "MaxHealth",
    "MaxSpeed",
    "MaxReverseSpeed",
    "MaxRotationSpeed",
    "Acceleration",
    "RotationAcceleration",
)


def resolve_server_config(compose: Path) -> Path:
    if not compose.is_file():
        raise ValueError(f"compose file not found: {compose}")

    mount_pattern = re.compile(
        rf'^\s*-\s*["\']?([^"\']+):{re.escape(CONTAINER_PATH)}:ro["\']?\s*$'
    )
    mounts = [
        match.group(1)
        for line in compose.read_text(encoding="utf-8").splitlines()
        if (match := mount_pattern.match(line))
    ]
    if len(mounts) != 1:
        raise ValueError(
            f"expected exactly one read-only {CONTAINER_PATH} mount in {compose}; found {len(mounts)}"
        )

    source = (compose.parent / mounts[0]).resolve()
    if not source.is_file():
        raise ValueError(f"Small Ships server config not found: {source}")
    return source


def validate_config(raw: bytes, source: Path) -> None:
    try:
        config = tomllib.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, tomllib.TOMLDecodeError) as error:
        raise ValueError(f"invalid Small Ships TOML in {source}: {error}") from error

    required_paths = [
        ("schematicVersion",),
        ("Ship", "General", "Modifier", "shipGeneralContainerModifier"),
        ("Ship", "General", "Modifier", "shipGeneralPaddlingModifier"),
        ("Ship", "General", "Modifier", "shipGeneralBiomeModifier"),
    ]
    for hull in HULLS:
        required_paths.extend(
            ("Ship", hull, "Attributes", f"shipAttribute{hull}{suffix}")
            for suffix in ATTRIBUTE_SUFFIXES
        )
        required_paths.extend(
            (
                ("Ship", hull, "Container", f"shipContainer{hull}ContainerSize"),
                ("Ship", hull, "Modifier", f"shipModifier{hull}Biome"),
            )
        )

    for path in required_paths:
        value: object = config
        for key in path:
            if not isinstance(value, dict) or key not in value:
                raise ValueError(f"Small Ships config missing required key {'.'.join(path)} in {source}")
            value = value[key]
        leaf = path[-1]
        if leaf == "schematicVersion" or leaf.endswith("ContainerSize"):
            valid_type = isinstance(value, int) and not isinstance(value, bool)
        elif leaf.endswith("Biome"):
            valid_type = isinstance(value, str)
        else:
            valid_type = isinstance(value, (int, float)) and not isinstance(value, bool)
        if not valid_type:
            raise ValueError(f"Small Ships config has invalid type for {'.'.join(path)} in {source}")


def sync_config(compose: Path, pack: Path) -> Path:
    source = resolve_server_config(compose)
    raw = source.read_bytes()
    validate_config(raw, source)

    local_path = pack / LOCAL_PATH
    if local_path.exists():
        raise ValueError(
            f"refusing direct managed config at {local_path}; player-local configs must remain untouched"
        )

    destination = pack / DEFAULT_PATH
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(f"{destination.suffix}.tmp")
    temporary.write_bytes(raw)
    temporary.replace(destination)
    if destination.read_bytes() != raw:
        raise ValueError(f"Small Ships client default differs from server source after copy: {destination}")
    return destination


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--compose", required=True, type=Path)
    parser.add_argument("--pack", required=True, type=Path)
    args = parser.parse_args()

    try:
        destination = sync_config(args.compose, args.pack)
    except (OSError, ValueError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1

    print(f"  seed {destination.relative_to(args.pack)} from channel server config")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
