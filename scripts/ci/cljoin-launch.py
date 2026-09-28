#!/usr/bin/env python3
"""Launch the installed pack offline using a disposable copy of Prism's cache.

Prism's GUI requires an authenticated account even for --offline. This adapter
uses its public component metadata and ForgeWrapper instead; it never loads an
account file or launcher settings. It tests packwiz + Minecraft, not login/UI.
Linux x86_64 and the pack's Minecraft/NeoForge/LWJGL3 component set only.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import platform
from pathlib import Path
import re
import shlex
import subprocess
import sys
import tomllib
import urllib.request
import uuid


def maven_path(name: str) -> Path:
    parts = name.split(":")
    if len(parts) not in (3, 4) or any(not re.fullmatch(r"[A-Za-z0-9_.+\-]+", p) for p in parts):
        raise ValueError(f"unsupported Maven coordinate: {name}")
    group, artifact, version, *classifier = parts
    if any(part in (".", "..") for part in parts):
        raise ValueError("unsafe Maven coordinate")
    suffix = "-" + classifier[0] if classifier else ""
    return Path(*group.split("."), artifact, version, f"{artifact}-{version}{suffix}.jar")


def allowed(library: dict) -> bool:
    rules = library.get("rules", [])
    result = not rules
    for rule in rules:
        if set(rule) - {"action", "os"}:
            raise ValueError("unsupported library rule; update the smoke adapter")
        os_rule = rule.get("os", {})
        if set(os_rule) - {"name", "arch"}:
            raise ValueError("unsupported OS rule")
        if os_rule.get("name", "linux") != "linux":
            continue
        if os_rule.get("arch", "x86_64") not in ("x86_64", "amd64"):
            continue
        if rule["action"] not in ("allow", "disallow"):
            raise ValueError("unknown library rule action")
        result = rule["action"] == "allow"
    return result


def local_file(root: Path, relative: Path) -> Path:
    path = root / relative
    if not path.resolve().is_relative_to(root.resolve()) or not path.is_file():
        raise ValueError(f"missing/unsafe cached file: {relative}")
    return path


def library_file(root: Path, library: dict) -> Path:
    # Prism stores by its Maven name, including synthetic LWJGL native names;
    # downloads.artifact.path/URL can name a different location.
    path = local_file(root, Path("libraries") / maven_path(library["name"]))
    sha1 = library.get("downloads", {}).get("artifact", {}).get("sha1")
    if sha1 and hashlib.sha1(path.read_bytes()).hexdigest() != sha1:
        raise ValueError(f"cached library hash mismatch: {library['name']}")
    return path


def substitute(value: str, tokens: dict[str, str]) -> str:
    def replace(match):
        name = match[1]
        if name not in tokens:
            raise ValueError(f"unknown launch token: {name}")
        return tokens[name]
    return re.sub(r"\$\{([^}]+)\}", replace, value)


def verify_installed_mods(game: Path, state: dict) -> None:
    """Do not let unmanaged/stale desktop mods turn into misleading join proof."""
    expected = {}
    for entry in state.get("cachedFiles", {}).values():
        name = entry.get("cachedLocation", "")
        if entry.get("optionValue") is False or not name.startswith("mods/") or not name.endswith(".jar"):
            continue
        file_hash = entry.get("linkedFileHash") or entry.get("hash")
        if not file_hash or file_hash.get("type") not in ("sha1", "sha256", "sha512"):
            raise ValueError(f"missing installed mod hash: {name}")
        path = local_file(game, Path(name))
        if hashlib.new(file_hash["type"], path.read_bytes()).hexdigest() != file_hash["value"]:
            raise ValueError(f"installed mod hash mismatch: {name}")
        expected[name] = path
    actual = {str(path.relative_to(game)) for path in (game / "mods").glob("*.jar")}
    if not expected or actual != set(expected):
        raise ValueError("installed mod set differs from packwiz inventory (unmanaged or missing jars)")


def disable_dh_rendering(game: Path) -> None:
    """Turn Distant Horizons rendering off in the disposable clone only.

    The smoke proves the client can join; LODs are not something software GL
    can judge. With DH rendering on, Mesa llvmpipe segfaults in texture upload
    often enough to fail the gate before or during the join (#330).
    """
    config = game / "config" / "DistantHorizons.toml"
    text = config.read_text(encoding="utf-8")
    text, count = re.subn(r'(?m)^(\s*)rendererMode\s*=\s*"[A-Z_]+"',
                          r'\1rendererMode = "DISABLED"', text)
    if count == 0:
        if "[client.advanced.debugging]" not in text:
            raise ValueError("DistantHorizons.toml has no [client.advanced.debugging] table")
        text = text.replace("[client.advanced.debugging]",
                            '[client.advanced.debugging]\nrendererMode = "DISABLED"', 1)
    elif count > 1:
        raise ValueError("DistantHorizons.toml sets rendererMode more than once")
    config.write_text(text, encoding="utf-8")


def launch_command(root: Path, instance: str, port: int, versions: dict) -> list[str]:
    if not re.fullmatch(r"[A-Za-z0-9_-]+", instance) or not 1024 <= port <= 65535:
        raise ValueError("invalid smoke instance or port")
    instance_dir = root / "instances" / instance
    manifest = json.loads(local_file(root, instance_dir.relative_to(root) / "mmc-pack.json").read_text())
    components = manifest["components"]
    selected = {c["uid"]: c["version"] for c in components}
    if len(selected) != len(components) or set(selected) != {"net.minecraft", "net.neoforged", "org.lwjgl3"}:
        raise ValueError("smoke requires exactly Minecraft, NeoForge and LWJGL3 components")
    if selected["net.minecraft"] != versions["minecraft"] or selected["net.neoforged"] != versions["neoforge"]:
        raise ValueError("Prism component versions do not match the verified published pack")
    metadata = []
    for uid, version in selected.items():
        if not re.fullmatch(r"[A-Za-z0-9_.+\-]+", version) or version in (".", ".."):
            raise ValueError("unsafe component version")
        component = json.loads(local_file(root, Path("meta") / uid / (version + ".json")).read_text())
        if component.get("uid") != uid or component.get("version") != version:
            raise ValueError("cached metadata identity mismatch")
        metadata.append(component)
    metadata.sort(key=lambda item: item["order"])
    libraries = {}
    main_class = game_args = minecraft_jar = asset_index = None
    jvm_args = []
    for component in metadata:
        for lib in component.get("libraries", []):
            if allowed(lib):
                parts = lib["name"].split(":")
                # Later components replace a version of the same group/artifact/classifier.
                libraries[(parts[0], parts[1], tuple(parts[3:]))] = lib
        main_class = component.get("mainClass", main_class)
        game_args = component.get("minecraftArguments", game_args)
        jvm_args.extend(component.get("+jvmArgs", []))
        if "mainJar" in component:
            minecraft_jar = library_file(root, component["mainJar"])
        if "assetIndex" in component:
            asset_index = component["assetIndex"]["id"]
    if main_class != "io.github.zekerzhayard.forgewrapper.installer.Main" or not game_args or not minecraft_jar or not asset_index:
        raise ValueError("unsupported launch entry point; expected Prism ForgeWrapper")
    classpath = [str(library_file(root, lib)) for lib in libraries.values()]
    classpath.append(str(minecraft_jar))
    installer = local_file(root, Path("libraries") / maven_path(
        f"net.neoforged:neoforge:{selected['net.neoforged']}:installer"))
    local_file(root, Path("assets/indexes") / (asset_index + ".json"))
    java = local_file(root, Path("java/java-runtime-delta/bin/java"))
    game = instance_dir / ".minecraft"
    tokens = {
        "auth_player_name": "SmokeBot", "auth_access_token": "0",
        "auth_uuid": uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:SmokeBot").digest(), version=3).hex,
        "user_type": "legacy", "version_type": "release",
        "version_name": selected["net.minecraft"], "game_directory": str(game),
        "assets_root": str(root / "assets"), "assets_index_name": asset_index,
        "library_directory": str(root / "libraries"),
    }
    return [str(java), "-Xms512m", "-Xmx4g", "-Duser.language=en",
            f"-Dforgewrapper.librariesDir={root / 'libraries'}",
            *[substitute(arg, tokens) for arg in jvm_args],
            f"-Dforgewrapper.installer={installer}", f"-Dforgewrapper.minecraft={minecraft_jar}",
            "-cp", os.pathsep.join(classpath), main_class,
            *[substitute(arg, tokens) for arg in shlex.split(game_args)],
            "--quickPlayMultiplayer", f"127.0.0.1:{port}", "--width", "640", "--height", "480"]


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path)
    parser.add_argument("instance")
    parser.add_argument("port", type=int)
    parser.add_argument("expected_sha256")
    args = parser.parse_args()
    if sys.platform != "linux" or platform.machine() not in ("x86_64", "amd64"):
        raise ValueError("smoke adapter supports Linux x86_64 only")
    root = args.root.resolve()
    if root.name != "prism" or not root.parent.name.startswith(".nh-cljoin-prism."):
        raise ValueError("refusing to operate outside a disposable smoke clone")
    if not (root / ".newhaven-smoke-clone").is_file():
        raise ValueError("smoke clone marker missing")
    for path in root.rglob("*"):
        if path.is_symlink() and not path.resolve().is_relative_to(root):
            raise ValueError("clone contains a symlink outside its disposable root")
    if not re.fullmatch(r"[0-9a-f]{64}", args.expected_sha256):
        raise ValueError("an exact expected pack SHA-256 is required")
    url = "https://pack.mzalea.com/beta/pack.toml"
    with urllib.request.urlopen(url, timeout=30) as response:
        pack = response.read()
    if hashlib.sha256(pack).hexdigest() != args.expected_sha256:
        raise ValueError("beta pack changed before launch; re-verify the candidate")
    command = launch_command(root, args.instance, args.port, tomllib.loads(pack.decode())["versions"])
    version = subprocess.run([command[0], "-version"], capture_output=True, text=True, check=True)
    if not re.search(r'version "21[.\"]', version.stderr):
        raise ValueError("cached Prism Java must be version 21")
    game = root / "instances" / args.instance / ".minecraft"
    bootstrap = local_file(root, game.relative_to(root) / "packwiz-installer-bootstrap.jar")
    subprocess.run([sys.executable, str(Path(__file__).with_name("cljoin-checks.py")),
                    "reset-pack-hash", str(game / "packwiz.json")], check=True)
    print("[cljoin-client] applying the exact beta pack with packwiz", flush=True)
    subprocess.run([command[0], "-jar", str(bootstrap), "-g", "-s", "client", url],
                   cwd=game, check=True, timeout=240)
    state = json.loads((game / "packwiz.json").read_text())
    if state.get("packFileHash") != {"type": "sha256", "value": args.expected_sha256}:
        raise ValueError("packwiz did not apply the expected pack; refusing launch")
    verify_installed_mods(game, state)
    disable_dh_rendering(game)
    print("[cljoin-client] launching offline Minecraft from isolated Prism runtime", flush=True)
    os.chdir(game)
    os.execv(command[0], command)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as exc:
        print(f"[cljoin-client] FAIL: {exc}", file=sys.stderr)
        sys.exit(1)
