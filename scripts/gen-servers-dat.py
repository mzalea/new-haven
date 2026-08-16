#!/usr/bin/env python3
"""Write client/modpack/servers.dat pre-populated with the New Haven server.

servers.dat is UNCOMPRESSED NBT (unlike gzipped level.dat). Shipped as a pack
override so the server is in the multiplayer list on first launch.
"""
import struct
from pathlib import Path

def s_str(v: str) -> bytes:
    b = v.encode("utf-8")
    return struct.pack(">H", len(b)) + b

def named(tag_id: int, name: str, payload: bytes) -> bytes:
    return bytes([tag_id]) + s_str(name) + payload

def compound(pairs) -> bytes:
    out = b"".join(named(tid, nm, pl) for tid, nm, pl in pairs)
    return out + b"\x00"  # TAG_End

SERVERS = [
    {"name": "New Haven", "ip": "mc.mzalea.com"},
]

entries = b""
for s in SERVERS:
    entries += compound([
        (8, "ip", s_str(s["ip"])),
        (8, "name", s_str(s["name"])),
    ])

# TAG_List(servers): element-type 10 (compound), count, then the compound payloads
list_payload = bytes([10]) + struct.pack(">i", len(SERVERS)) + entries
root = named(10, "", named(9, "servers", list_payload) + b"\x00")

out = Path(__file__).resolve().parent.parent / "client" / "modpack" / "servers.dat"
out.write_bytes(root)
print(f"wrote {out} ({len(root)} bytes) — {[s['name'] for s in SERVERS]}")
