#!/usr/bin/env python3
"""Rewrite the beta server compose into an ephemeral, isolated smoke-test compose.

The client-join smoke test reuses the beta mod set VERBATIM (its MODRINTH_PROJECTS
plus every custom/vendored jar mount) so the smoke server's mods match beta — and
therefore the beta client pack — exactly. This module rewrites only the parts that
would collide with a real server:

  * container_name -> a throwaway smoke name
  * the whole `ports:` block -> two loopback throwaway ports (game + rcon only)
  * the `./data:/data` world mount -> a throwaway host dir

Everything else is inherited unchanged.

It also pre-creates every /data/* bind-mount target on the host as the invoking uid.
Otherwise Docker creates a missing mount parent (e.g. /data/mods) as root on a fresh
world, and that root-owned dir blocks itzg (uid 1000) from writing its downloads.

Usage: cljoin-compose.py SRC_COMPOSE DATA_DIR GAME_PORT RCON_PORT PROJECT_DIR OUT
"""
import json
import os
import re
import sys
import tempfile
from pathlib import Path

SRC_CONTAINER = "new-haven-beta"
SMOKE_CONTAINER = "nh-cljoin-smoke"
DATA_MOUNT = "      - ./data:/data\n"
# Records the file-mount placeholders this tool created in the cached /data, so a
# later run whose compose no longer mounts one can delete the empty stub it left.
PLACEHOLDER_MANIFEST = ".cljoin-placeholders.json"


def _safe_data_path(data_root, relative_path, description):
    candidate = os.path.abspath(os.path.join(data_root, relative_path))
    if os.path.commonpath((data_root, candidate)) != data_root or candidate == data_root:
        raise ValueError(f"{description} escapes smoke data root")
    if os.path.realpath(candidate) != candidate:
        raise ValueError(f"{description} resolves through a symlink")
    return candidate


def rewrite(text, data_dir, game_port, rcon_port):
    """Return the smoke-test compose text. Raises ValueError on any expected
    anchor the beta compose no longer provides — fail loud, never ship a compose
    that silently still points at a real container/port/world."""
    container_anchor = f"container_name: {SRC_CONTAINER}"
    text, n = re.subn(
        rf"(?m)^    {re.escape(container_anchor)}$",
        f"    container_name: {SMOKE_CONTAINER}",
        text,
    )
    if n != 1:
        raise ValueError(f"expected exactly one '{container_anchor}'")

    for name, port in (("game", game_port), ("RCON", rcon_port)):
        if not port.isdecimal() or not 1 <= int(port) <= 65535:
            raise ValueError(f"invalid {name} port: {port}")

    ports = (
        "    ports:\n"
        f'      - "127.0.0.1:{game_port}:25565"\n'
        f'      - "127.0.0.1:{rcon_port}:25575"\n'
    )
    text, n = re.subn(
        r"(?m)^    ports:\n(?:[ \t].*\n|[ \t]*\n)*?(?=    environment:)",
        ports,
        text,
        count=1,
    )
    if n != 1:
        raise ValueError("could not rewrite the ports block")

    if text.count(DATA_MOUNT) != 1:
        raise ValueError("expected exactly one world-data mount '- ./data:/data'")
    data_root = os.path.realpath(data_dir)
    if "$" in data_root:
        raise ValueError("smoke data path cannot contain '$' because Compose interpolates it")
    # Long syntax avoids treating colons in the host path as volume separators.
    compose_data_root = json.dumps(data_root)
    data_mount = (
        "      - type: bind\n"
        f"        source: {compose_data_root}\n"
        "        target: /data\n"
    )
    text = text.replace(DATA_MOUNT, data_mount)

    return text


def _data_mount_targets(text, data_root, projdir):
    """Resolve every /data/* bind mount to (host_path, source_is_dir). Raises
    ValueError on an escaping target or a missing bind source (fail loud)."""
    targets = []
    for line in text.splitlines():
        m = re.match(r'\s*-\s*"?([^":]+):(/data/[^":]+)', line)
        if not m:
            continue
        source, target = m.group(1), m.group(2)
        host = _safe_data_path(
            data_root, os.path.relpath(target, "/data"), f"mount target {target!r}"
        )
        src_abs = (
            source
            if os.path.isabs(source)
            else os.path.normpath(os.path.join(projdir, source))
        )
        if not os.path.exists(src_abs):
            raise ValueError(f"bind source not found: {source}")
        targets.append((host, os.path.isdir(src_abs)))
    return targets


def _read_placeholder_manifest(manifest_path, data_root):
    try:
        with open(manifest_path, encoding="utf-8") as fh:
            entries = json.load(fh)
    except FileNotFoundError:
        return []
    except (OSError, ValueError) as exc:
        raise ValueError(f"cannot read placeholder manifest: {exc}") from exc
    if not isinstance(entries, list) or not all(isinstance(entry, str) for entry in entries):
        raise ValueError("placeholder manifest must be a list of paths")

    hosts = []
    for entry in entries:
        if os.path.isabs(entry):
            raise ValueError("placeholder manifest paths must be relative")
        host = _safe_data_path(data_root, entry, f"placeholder manifest path {entry!r}")
        hosts.append(host)
    return hosts


def _write_placeholder_manifest(manifest_path, data_root, hosts):
    entries = sorted(os.path.relpath(host, data_root) for host in hosts)
    temp_path = None
    try:
        with tempfile.NamedTemporaryFile(
            "w", encoding="utf-8", dir=data_root, prefix=f".{PLACEHOLDER_MANIFEST}.", delete=False
        ) as fh:
            temp_path = fh.name
            json.dump(entries, fh)
            fh.write("\n")
        os.replace(temp_path, manifest_path)
    finally:
        if temp_path and os.path.exists(temp_path):
            os.unlink(temp_path)


def _prune_stale_placeholders(manifest_path, data_root, current):
    """Delete file-mount placeholders a prior run created that this run no longer
    mounts. Only ever removes an EMPTY regular file we recorded ourselves — Docker
    never writes through a bind mount to the host stub, so a real, still-mounted jar
    stays 0 bytes here too, which is why we key on our own manifest, not size alone."""
    current_set = set(current)
    for host in _read_placeholder_manifest(manifest_path, data_root):
        if host in current_set:
            continue
        if os.path.isfile(host) and not os.path.islink(host) and os.path.getsize(host) == 0:
            os.remove(host)


def precreate_mounts(text, data_dir, projdir):
    """Pre-create host targets for every /data/* bind mount as the current uid, and
    remove empty file placeholders left by mounts that a prior run had but this one
    doesn't — otherwise a delisted jar lingers as a 0-byte stub in the cached /data
    and the next boot tries to load a corrupt mod."""
    data_root = os.path.realpath(data_dir)
    os.makedirs(data_root, exist_ok=True)
    targets = _data_mount_targets(text, data_root, projdir)
    file_placeholders = sorted(host for host, is_dir in targets if not is_dir)

    manifest_path = os.path.join(data_root, PLACEHOLDER_MANIFEST)
    _prune_stale_placeholders(manifest_path, data_root, file_placeholders)

    for host, is_dir in targets:
        if is_dir:
            os.makedirs(host, exist_ok=True)
        else:  # file mount: make the parent + a placeholder so the point is uid-owned
            os.makedirs(os.path.dirname(host), exist_ok=True)
            if not os.path.exists(host):
                open(host, "x").close()
            elif not os.path.isfile(host):
                raise ValueError(f"file mount target is not a regular file: {host}")

    _write_placeholder_manifest(manifest_path, data_root, file_placeholders)


def main(argv):
    if len(argv) == 5 and argv[1] == "--prepare-data":
        try:
            precreate_mounts(Path(argv[2]).read_text(encoding="utf-8"), argv[3], argv[4])
        except (OSError, ValueError) as error:
            sys.exit(f"prepare-data-mounts: {error}")
        return
    if len(argv) != 7:
        sys.exit(
            "usage: cljoin-compose.py SRC_COMPOSE DATA_DIR GAME_PORT RCON_PORT "
            "PROJECT_DIR OUT"
        )
    src, data_dir, game_port, rcon_port, projdir, out = argv[1:7]
    try:
        text = rewrite(Path(src).read_text(encoding="utf-8"), data_dir, game_port, rcon_port)
        precreate_mounts(text, data_dir, projdir)
        Path(out).write_text(text, encoding="utf-8")
    except (OSError, ValueError) as e:
        sys.exit(f"cljoin-compose: {e}")


if __name__ == "__main__":
    main(sys.argv)
