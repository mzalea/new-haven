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
import os
import re
import sys
from pathlib import Path

SRC_CONTAINER = "new-haven-beta"
SMOKE_CONTAINER = "nh-cljoin-smoke"
DATA_MOUNT = "      - ./data:/data\n"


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
    text = text.replace(DATA_MOUNT, f"      - {data_dir}:/data\n")

    return text


def precreate_mounts(text, data_dir, projdir):
    """Pre-create host targets for every /data/* bind mount as the current uid."""
    data_root = os.path.abspath(data_dir)
    for line in text.splitlines():
        m = re.match(r'\s*-\s*"?([^":]+):(/data/[^":]+)', line)
        if not m:
            continue
        source, target = m.group(1), m.group(2)
        host = os.path.abspath(os.path.join(data_root, os.path.relpath(target, "/data")))
        if os.path.commonpath((data_root, host)) != data_root:
            raise ValueError(f"mount target escapes smoke data root: {target}")
        src_abs = (
            source
            if os.path.isabs(source)
            else os.path.normpath(os.path.join(projdir, source))
        )
        if not os.path.exists(src_abs):
            raise ValueError(f"bind source not found: {source}")
        if os.path.isdir(src_abs):
            os.makedirs(host, exist_ok=True)
        else:  # file mount: make the parent + a placeholder so the point is uid-owned
            os.makedirs(os.path.dirname(host), exist_ok=True)
            open(host, "a").close()


def main(argv):
    if len(argv) != 7:
        sys.exit(
            "usage: cljoin-compose.py SRC_COMPOSE DATA_DIR GAME_PORT RCON_PORT "
            "PROJECT_DIR OUT"
        )
    src, data_dir, game_port, rcon_port, projdir, out = argv[1:7]
    try:
        text = rewrite(Path(src).read_text(encoding="utf-8"), data_dir, game_port, rcon_port)
    except ValueError as e:
        sys.exit(f"cljoin-compose: {e}")
    try:
        precreate_mounts(text, data_dir, projdir)
    except ValueError as e:
        sys.exit(f"cljoin-compose: {e}")
    Path(out).write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv)
