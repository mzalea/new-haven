#!/usr/bin/env python3
"""Back up actual bind sources, server data and an online SQLite snapshot.

Full backups require Minecraft already stopped. .env files are deliberately
excluded: the owner restores private configuration through its existing channel.
Archives still contain private runtime configuration and player/bot state.
Restore extracts into a new, isolated directory and never launches a service.
"""
import argparse
from contextlib import closing, contextmanager
from datetime import datetime, timezone
import fcntl
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import sqlite3
import stat
import subprocess
import tarfile
import tempfile
import time
import uuid


def docker(container, expression):
    return subprocess.check_output(["docker", "inspect", "--format", expression, container], text=True, timeout=30).strip()


def stopped(container):
    if docker(container, "{{.State.Running}}") != "false":
        raise ValueError("HOLD: full recovery backup requires an already stopped Minecraft server; no services were stopped")


def sources(root, mounts):
    """Use Docker's actual bind sources; host /data/mods can contain empty stubs."""
    paths = {root / "server/data", root / "server/compose.yml", root / "server/discord-bot"}
    jars = set()
    if not isinstance(mounts, list) or not mounts:
        raise ValueError("container mount inventory missing")
    if sum(mount.get("Type") == "bind" and mount.get("Destination") == "/data"
           and Path(mount["Source"]).resolve() == root / "server/data" for mount in mounts) != 1:
        raise ValueError("container data mount does not match this production recovery root")
    for mount in mounts:
        if mount.get("Type") != "bind":
            raise ValueError("non-bind runtime mount needs an explicit recovery rule")
        source = Path(mount["Source"])
        if not source.is_absolute() or source.is_symlink() or not source.resolve().is_relative_to(root):
            raise ValueError("runtime mount outside the recovery root or symlinked")
        if not source.exists():
            raise ValueError(f"runtime mount missing: {source.relative_to(root)}")
        paths.add(source)
        if source.suffix == ".jar":
            if not source.is_file() or source.stat().st_size == 0:
                raise ValueError(f"runtime jar source is empty/missing: {source.relative_to(root)}")
            jars.add(source)
    for path in paths:
        if not path.exists():
            raise ValueError(f"recovery input missing: {path.relative_to(root)}")
    # Avoid duplicate entries where a directory mount contains another input.
    return sorted(path for path in paths if not any(parent != path and parent in path.parents for parent in paths)), sorted(jars)


def sqlite_snapshot(source, destination):
    if not source.is_file() or source.is_symlink():
        raise ValueError("bot SQLite state missing/unsafe")
    deadline = time.monotonic() + 60
    def progress(status, remaining, total):
        if time.monotonic() > deadline:
            raise TimeoutError("SQLite backup exceeded 60 seconds")
    connection = sqlite3.connect(source.resolve().as_uri() + "?mode=ro", uri=True)
    try:
        with closing(sqlite3.connect(destination)) as target:
            connection.backup(target, pages=256, progress=progress)
            target.execute("PRAGMA journal_mode=DELETE")
            if target.execute("PRAGMA integrity_check").fetchone() != ("ok",):
                raise ValueError("SQLite backup integrity check failed")
    finally:
        connection.close()


# BlueMap's rendered web tiles are derived output — BlueMap rebuilds them from the
# restored world. They outweigh the world itself (36G vs 35G), so archiving them
# doubled every recovery tar for no recovery value. Its small state files stay.
REGENERATED = (("server", "data", "bluemap", "web"),)


def excluded(relative):
    return any(part.startswith(".env") or part in ("node_modules", ".git", ".newhaven-rollback")
               for part in relative.parts) or relative.name.startswith(("DistantHorizons.sqlite", ".newhaven-runtime.lock")) \
        or relative.parts[:3] == ("server", "data", "backups") \
        or any(relative.parts[:len(prefix)] == prefix for prefix in REGENERATED)


def estimate_bytes(root, paths):
    """Sum the bytes tar will actually write, skipping excluded inputs."""
    total = 0
    def walk(path):
        nonlocal total
        relative = path.relative_to(root)
        if excluded(relative):
            return
        mode = path.lstat().st_mode
        if stat.S_ISDIR(mode):
            for child in path.iterdir():
                walk(child)
        elif stat.S_ISREG(mode):
            total += path.stat().st_size
    for path in paths:
        walk(path)
    return total


def archive_inputs(archive, root, paths):
    def add(path):
        relative = path.relative_to(root)
        if excluded(relative) or str(relative).startswith("server/discord-bot/state/bot.sqlite"):
            return
        mode = path.lstat().st_mode
        if stat.S_ISLNK(mode):
            raise ValueError(f"symlink needs an explicit recovery rule: {relative}")
        if stat.S_ISDIR(mode):
            archive.add(path, arcname=str(relative), recursive=False)
            for child in sorted(path.iterdir()):
                add(child)
        elif stat.S_ISREG(mode):
            before = path.stat()
            archive.add(path, arcname=str(relative), recursive=False)
            after = path.stat()
            if (before.st_size, before.st_mtime_ns, before.st_ino) != (after.st_size, after.st_mtime_ns, after.st_ino):
                raise ValueError(f"recovery input changed during backup: {relative}")
        elif not stat.S_ISFIFO(mode) and not stat.S_ISSOCK(mode):
            raise ValueError(f"unsupported recovery file type: {relative}")
    for path in paths:
        add(path)


def create_archive(root, output, mounts):
    paths, jars = sources(root, mounts)
    with tempfile.TemporaryDirectory(prefix="nh-sqlite-") as directory:
        database = Path(directory) / "bot.sqlite"
        sqlite_snapshot(root / "server/discord-bot/state/bot.sqlite", database)
        manifest = {"schema_version": 2, "kind": "new_haven_recovery", "world_consistency": "stopped",
                    "created_at": datetime.now(timezone.utc).isoformat(),
                    "roots": [str(path.relative_to(root)) for path in paths],
                    "bind_mounts": [{"source": str(Path(mount["Source"]).relative_to(root)), "destination": mount["Destination"]} for mount in mounts],
                    "artifacts": {str(path.relative_to(root)): hashlib.sha256(path.read_bytes()).hexdigest() for path in jars},
                    "sqlite_sha256": hashlib.sha256(database.read_bytes()).hexdigest(),
                    "private_configuration_required": ["server/.env", "server/discord-bot/.env"],
                    "regenerated_not_archived": ["/".join(prefix) for prefix in REGENERATED]}
        # Serialize regular hard-linked files as bytes. Symlinks are rejected by
        # archive_inputs, and the restore format deliberately accepts no links.
        with output.open("xb") as stream, tarfile.open(fileobj=stream, mode="w", dereference=True) as archive:
            # Manifest FIRST. `tar -tf ARCHIVE recovery-manifest.json` is how the
            # delivery contract identifies a drillable archive, and tar reads
            # sequentially — with the manifest last that probe scanned the entire
            # archive (44s on a 60G tar, the whole cost of evaluating a promotion).
            body = json.dumps(manifest, indent=2, sort_keys=True).encode()
            info = tarfile.TarInfo("recovery-manifest.json")
            info.size, info.mode = len(body), 0o600
            archive.addfile(info, io.BytesIO(body))
            archive_inputs(archive, root, paths)
            archive.add(database, arcname="server/discord-bot/state/bot.sqlite")
        os.chmod(output, 0o600)
    validate_archive(output)


def validate_archive(path):
    with tarfile.open(path) as archive:
        seen = set()
        for member in archive:
            name = PurePosixPath(member.name)
            if name.is_absolute() or ".." in name.parts or member.name.rstrip("/") != str(name) or str(name) in seen or not (member.isfile() or member.isdir()) or excluded(name):
                raise ValueError(f"unsafe/duplicate recovery entry: {member.name}")
            seen.add(str(name))
        manifest = json.load(archive.extractfile("recovery-manifest.json"))
        if manifest.get("schema_version") != 2 or manifest.get("kind") != "new_haven_recovery" or manifest.get("world_consistency") != "stopped":
            raise ValueError("archive lacks a stopped-world recovery manifest")
        for name in ("server/data/world", "server/compose.yml", "server/discord-bot/state/bot.sqlite"):
            if name not in seen:
                raise ValueError(f"archive is missing required recovery input: {name}")
        hashes = {**manifest["artifacts"], "server/discord-bot/state/bot.sqlite": manifest["sqlite_sha256"]}
        for name, expected in hashes.items():
            stream = archive.extractfile(name)
            if stream is None or hashlib.file_digest(stream, "sha256").hexdigest() != expected:
                raise ValueError(f"recovery artifact checksum mismatch: {name}")
        return manifest


def restore(path, target, root):
    if target.exists() or target.is_symlink() or target.resolve().is_relative_to(root):
        raise ValueError("restore target must be a new directory outside the live runtime root")
    manifest = validate_archive(path)
    target.mkdir(parents=True, mode=0o700)
    with tarfile.open(path) as archive:
        archive.extractall(target, filter="data")
    with closing(sqlite3.connect((target / "server/discord-bot/state/bot.sqlite").as_uri() + "?mode=ro", uri=True)) as database:
        if database.execute("PRAGMA integrity_check").fetchone() != ("ok",):
            raise ValueError("restored SQLite database failed integrity check")
    return manifest


@contextmanager
def runtime_lock(root):
    path = root / "server/data/.newhaven-runtime.lock"
    inherited = os.environ.get("NH_RUNTIME_LOCK_FD")
    fd = os.dup(int(inherited)) if inherited else os.open(path, os.O_WRONLY | os.O_CREAT | os.O_NOFOLLOW, 0o600)
    try:
        if os.fstat(fd).st_ino != path.stat().st_ino or os.fstat(fd).st_dev != path.stat().st_dev:
            raise ValueError("inherited lock is not this runtime's lock")
        fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield
    finally:
        os.close(fd)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("plan", "backup", "restore"), nargs="?", default="backup")
    parser.add_argument("snapshot", nargs="?")
    args = parser.parse_args()
    os.umask(0o077)
    root = Path(os.environ.get("NH_PROD_ROOT", "/opt/new-haven")).resolve()
    container = os.environ.get("NH_CONTAINER", "new-haven")
    mode = os.environ.get("NH_BACKUP_MODE", "local")
    if mode not in ("local", "restic"):
        raise ValueError("NH_BACKUP_MODE must be local or restic")
    backup_dir = Path(os.environ.get("NH_BACKUP_LOCAL_DIR", str(root / "backups")))
    if args.action == "restore":
        if not args.snapshot or not os.environ.get("NH_RESTORE_TARGET"):
            raise ValueError("restore requires an explicit snapshot and NH_RESTORE_TARGET outside production")
        target = Path(os.environ["NH_RESTORE_TARGET"]).resolve()
        if mode == "local":
            restore(Path(args.snapshot), target, root)
        else:
            with tempfile.TemporaryDirectory(prefix="nh-restic-restore-") as directory:
                path = Path(directory) / "recovery.tar"
                with path.open("xb") as output:
                    subprocess.run(["restic", "dump", args.snapshot, "/new-haven-recovery.tar"], stdout=output, check=True)
                restore(path, target, root)
        print(f"Recovery set extracted and verified at {target}; no services launched; private configuration remains owner-supplied")
        return
    mounts = json.loads(docker(container, "{{json .Mounts}}"))
    paths, jars = sources(root, mounts)
    if args.action == "plan":
        estimate = estimate_bytes(root, paths)
        statvfs = os.statvfs(backup_dir if backup_dir.exists() else backup_dir.parent)
        free = statvfs.f_bavail * statvfs.f_frsize
        print(json.dumps({"roots": [str(path.relative_to(root)) for path in paths],
                          "bind_jar_count": len(jars), "world_snapshot_requires_stopped_server": True,
                          "private_configuration_required": ["server/.env", "server/discord-bot/.env"],
                          "regenerated_not_archived": ["/".join(prefix) for prefix in REGENERATED],
                          "estimated_archive_bytes": estimate, "free_bytes": free,
                          "fits": free >= int(estimate * 1.05) + (1 << 30)}, indent=2))
        return
    with runtime_lock(root):
        stopped(container)
        if any(backup_dir.resolve().is_relative_to(path.resolve()) for path in paths):
            raise ValueError("backup destination is inside an archived runtime input")
        backup_class = os.environ.get("NH_BACKUP_CLASS", "deploy")
        if not re.fullmatch(r"[a-z0-9-]+", backup_class):
            raise ValueError("invalid backup class")
        keep = int(os.environ.get("NH_BACKUP_KEEP", "2"))
        backup_dir.mkdir(parents=True, exist_ok=True)
        existing = sorted(backup_dir.glob(f"new-haven-prod-{backup_class}-*.tar"), reverse=True)
        # Prune BEFORE writing, not after: retaining `keep` archives while a new one
        # is still being written needs keep+1 archives' worth of disk, which is how
        # the promotion of 0eecd393 filled the VPS (#275). Never drop below one
        # surviving archive, so a failed write still leaves something restorable.
        if keep > 0:
            for old in existing[max(keep - 1, 1):]:
                old.unlink()
        label = f"new-haven-prod-{backup_class}-{datetime.now(timezone.utc):%Y%m%d-%H%M%S}-{uuid.uuid4().hex[:8]}.tar"
        final = backup_dir / label
        partial = backup_dir / (label + ".partial")
        # Fail closed on space BEFORE writing a byte. A mid-tar ENOSPC leaves a
        # partial archive and, on the deploy path, a stopped server.
        estimate = estimate_bytes(root, paths)
        statvfs = os.statvfs(backup_dir)
        free = statvfs.f_bavail * statvfs.f_frsize
        required = int(estimate * 1.05) + (1 << 30)
        if free < required:
            raise ValueError(
                f"insufficient space for the recovery archive: need ~{required // (1 << 30)}G "
                f"(estimate {estimate // (1 << 30)}G + margin), {free // (1 << 30)}G free in {backup_dir}")
        create_archive(root, partial, mounts)
        stopped(container)
        if mode == "restic":
            with partial.open("rb") as stream:
                subprocess.run(["restic", "backup", "--stdin", "--stdin-filename", "new-haven-recovery.tar",
                                "--tag", "new-haven-prod", "--tag", backup_class], stdin=stream, check=True)
        partial.replace(final)
        latest = backup_dir / ".latest.next"
        latest.write_text(str(final) + "\n")
        latest.replace(backup_dir / "latest")
        print(f"Verified stopped-world recovery backup: {final}")


if __name__ == "__main__":
    main()
