#!/usr/bin/env python3
"""Gate generated Xaero/OPAC pins and their actual NeoForge jar dependencies."""
import argparse
import hashlib
import io
from pathlib import Path
import re
import tomllib
import urllib.request
import zipfile


MAPS = ("open-parties-and-claims", "xaeros-minimap", "xaeros-world-map")


def version_key(value):
    # These jars use numeric versions and NeoForge's early '-beta' releases.
    match = re.fullmatch(r"(\d+(?:\.\d+)*)(-beta)?", value.strip())
    if not match:
        raise ValueError(f"unsupported version: {value}")
    parts = tuple(map(int, match[1].split(".")))
    return parts + (0,) * (4 - len(parts)) + (0 if match[2] else 1,)


def accepts(version, spec):
    value = version_key(version)
    spec = spec.strip()
    if not spec.startswith(("[", "(")):
        return value == version_key(spec)
    if "," not in spec:
        return value == version_key(spec[1:-1])
    lower, upper = spec[1:-1].split(",")
    return (not lower.strip() or value > version_key(lower)
            or (spec[0] == "[" and value == version_key(lower))) and (
        not upper.strip() or value < version_key(upper)
        or (spec[-1] == "]" and value == version_key(upper)))


def verify_dependencies(metadata, versions):
    for data in metadata:
        for mod in data["mods"]:
            for dep in data.get("dependencies", {}).get(mod["modId"], []):
                target = dep["modId"]
                if target in versions and not accepts(versions[target], dep["versionRange"]):
                    raise ValueError(f'{mod["modId"]} requires {target} '
                                     f'{dep["versionRange"]}; got {versions[target]}')


def verify(compose, pack):
    text = compose.read_text()
    versions = {}
    for key, mod_id in (("VERSION", "minecraft"), ("NEOFORGE_VERSION", "neoforge")):
        match = re.search(rf'^\s+{key}:\s*["\']?([\d.]+)', text, re.M)
        if not match:
            raise ValueError(f"missing {key} in {compose}")
        versions[mod_id] = match[1]
    metadata = []
    for slug in MAPS:
        with (pack / "mods" / f"{slug}.pw.toml").open("rb") as stream:
            manifest = tomllib.load(stream)
        pin = re.search(rf"^        {re.escape(slug)}:([A-Za-z0-9]{{8}})\s*$", text, re.M)
        if slug != "xaeros-world-map" and not pin:
            raise ValueError(f"missing exact compose pin: {slug}")
        if pin and manifest["update"]["modrinth"]["version"] != pin[1]:
            raise ValueError(f"generated {slug} differs from compose pin {pin[1]}")
        download = manifest["download"]
        with urllib.request.urlopen(download["url"], timeout=60) as response:
            jar = response.read()
        if hashlib.new(download["hash-format"], jar).hexdigest() != download["hash"]:
            raise ValueError(f"jar hash mismatch: {slug}")
        with zipfile.ZipFile(io.BytesIO(jar)) as archive:
            data = tomllib.loads(archive.read("META-INF/neoforge.mods.toml").decode())
        metadata.append(data)
        for mod in data["mods"]:
            versions[mod["modId"]] = mod["version"]
    verify_dependencies(metadata, versions)
    print("Map compatibility verified:", versions)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--compose", type=Path, required=True)
    parser.add_argument("--pack", type=Path, required=True)
    args = parser.parse_args()
    verify(args.compose, args.pack)
