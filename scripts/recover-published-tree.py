#!/usr/bin/env python3
"""Recover retained publication bytes; never resolve floating legacy dependencies."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
import tomllib


def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args], timeout=60)


def retained_revision(repo, channel, sha, version, expected_hash=""):
    prefix = "beta/" if channel == "beta" else ""
    path = prefix + "status.json"
    for revision in git(repo, "log", "--format=%H", "--", path).decode().splitlines():
        if not git(repo, "ls-tree", revision, "--", path):
            continue  # This commit removed the marker rather than publishing it.
        marker = json.loads(git(repo, "show", revision + ":" + path))
        if (marker.get("source", {}).get("sha") == sha and marker.get("version") == version
                and marker.get("channel") == channel and marker.get("kind") == "client_publish"
                and marker["source"].get("kind") == "github" and marker["source"].get("dirty") is False
                and (not expected_hash or marker.get("pack_toml_sha256") == expected_hash)):
            actual = hashlib.sha256(git(repo, "show", revision + ":" + prefix + "pack.toml")).hexdigest()
            if marker.get("pack_toml_sha256") != actual:
                raise ValueError("retained publication hash is invalid")
            return revision
    raise ValueError("no matching retained publication; refusing to regenerate unknown client bytes")


def verify_tree(root):
    def check(name, algorithm, expected):
        path = root / name
        if not path.resolve().is_relative_to(root.resolve()) or path.is_symlink():
            raise ValueError("unsafe retained pack path")
        if hashlib.new(algorithm, path.read_bytes()).hexdigest() != expected:
            raise ValueError(f"retained publication file hash mismatch: {name}")
        return path
    pack = tomllib.loads((root / "pack.toml").read_text())
    descriptor = pack["index"]
    index = tomllib.loads(check(descriptor["file"], descriptor["hash-format"], descriptor["hash"]).read_text())
    for entry in index["files"]:
        check(entry["file"], entry.get("hash-format", index["hash-format"]), entry["hash"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pack-repo", type=Path, required=True)
    parser.add_argument("--channel", choices=("beta", "prod"), required=True)
    parser.add_argument("--source-sha", required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--pack-hash", default="")
    parser.add_argument("--destination", type=Path, required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[0-9a-f]{40}", args.source_sha):
        raise ValueError("exact recovery source SHA required")
    dest = args.destination
    if dest.name not in ("modpack", "modpack-beta") or dest.parent.name != "client" or dest.is_symlink():
        raise ValueError("destination must be a generated client intermediate")
    revision = retained_revision(args.pack_repo, args.channel, args.source_sha, args.version, args.pack_hash)
    tree = revision + (":beta" if args.channel == "beta" else "")
    payload = git(args.pack_repo, "archive", tree)
    if dest.exists():
        shutil.rmtree(dest)
    dest.mkdir(parents=True)
    with tarfile.open(fileobj=io.BytesIO(payload)) as archive:
        for member in archive:
            top = member.name.split("/")[0]
            if top in (".git", "beta", "handoff", "status.json", "CNAME", "New-Haven.zip") or top.startswith("migrate-map."):
                continue
            if not (member.isfile() or member.isdir()):
                raise ValueError("retained publication contains a link or special file")
            archive.extract(member, dest, filter="data")
    verify_tree(dest)
    print(f"Recovered exact {args.channel} publication from public pack commit {revision}")


if __name__ == "__main__":
    main()
