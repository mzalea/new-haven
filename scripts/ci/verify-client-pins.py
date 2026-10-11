#!/usr/bin/env python3
"""Reject implicit/floating Modrinth dependencies in a generated client pack."""
import argparse
from pathlib import Path
import re
import shlex
import tomllib


def expected_pins(generator, compose):
    pins = {}
    for array in ("CLIENT_ONLY", "SHADERPACKS", "RESOURCEPACKS"):
        match = (re.search(rf"(?ms)^{array}=\(\n(.*?)^\)", generator)
                 or re.search(rf"(?m)^{array}=\(([^\n]*)\)\s*$", generator))
        if not match:
            raise ValueError(f"missing {array}")
        for entry in shlex.split(match[1], comments=True):
            slug, separator, version = entry.partition("=")
            if not separator or not re.fullmatch(r"[A-Za-z0-9]{8}", version):
                raise ValueError(f"unpinned client input: {entry}")
            pins[slug] = version
    server_only = re.search(r'(?m)^EXCLUDE_SERVER_ONLY="([^"]*)"', generator)
    if not server_only:
        raise ValueError("missing EXCLUDE_SERVER_ONLY")
    server_only = set(server_only[1].split())
    match = re.search(r"(?m)^      MODRINTH_PROJECTS: \|\n((?:        [^\n]*\n|\n)+)", compose)
    if not match:
        raise ValueError("explicit MODRINTH_PROJECTS block missing")
    for line in match[1].splitlines():
        entry = line.split("#", 1)[0].strip()
        if not entry:
            continue
        slug, version = entry.split(":", 1)
        if slug in server_only:
            continue
        if not re.fullmatch(r"[A-Za-z0-9]{8}", version):
            raise ValueError(f"server client input needs an exact version ID: {entry}")
        if slug in pins and pins[slug] != version:
            raise ValueError(f"conflicting server/client pins: {slug}")
        pins[slug] = version
    return pins


def verify(pack, expected):
    actual = {}
    metafiles = [path for folder in ("mods", "shaderpacks", "resourcepacks") for path in (pack / folder).glob("*.pw.toml")]
    for path in sorted(metafiles):
        name = path.name.removesuffix(".pw.toml")
        data = tomllib.loads(path.read_text())
        actual[name] = data["update"]["modrinth"]["version"]
        if name in expected and actual[name] != expected[name]:
            raise ValueError(f"resolved pin differs: {name}: {actual[name]} != {expected[name]}")
    extra, missing = actual.keys() - expected.keys(), expected.keys() - actual.keys()
    if extra or missing:
        raise ValueError(f"client dependency closure differs; explicitly pin additions before publishing: extra={sorted(extra)}, missing={sorted(missing)}")
    return len(actual)


def verify_game_versions(pack, compose):
    versions = tomllib.loads((pack / "pack.toml").read_text())["versions"]
    for key, name in (("VERSION", "minecraft"), ("NEOFORGE_VERSION", "neoforge")):
        match = re.search(rf'^      {key}:\s*["\']?([0-9.]+)', compose, re.M)
        if not match or versions.get(name) != match[1]:
            raise ValueError(f"pinned pack seed {name} differs from Compose; update the seed before publishing")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pack", type=Path, required=True)
    parser.add_argument("--compose", type=Path, required=True)
    args = parser.parse_args()
    generator = Path(__file__).resolve().parents[1] / "gen-client-pack.sh"
    compose = args.compose.read_text()
    verify_game_versions(args.pack, compose)
    count = verify(args.pack, expected_pins(generator.read_text(), compose))
    print(f"Client dependency closure verified: {count} exact Modrinth version IDs")


if __name__ == "__main__":
    main()
