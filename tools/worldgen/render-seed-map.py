#!/usr/bin/env python3
"""Render a lightweight Phase 1 seed geography PNG from scanner JSON.

This intentionally uses only the scanner's sampled grid: no generated chunks,
BlueMap tiles, structures, lighting, trees, or block data.
"""

import argparse
import json
import struct
import zlib
from pathlib import Path


COLORS = {
    " ": (0, 0, 0),        # outside scan circle
    "D": (20, 62, 94),     # deep ocean
    "O": (55, 132, 139),   # ocean / shallow ocean
    "C": (221, 199, 139),  # coast
    "L": (108, 139, 83),   # land
}
ORIGIN = (235, 80, 64)
RING = (245, 245, 245)

# Concentric guide rings, keyed by CARDINAL distance from spawn (N/S/E/W) to the
# box edge — not box width, and not the diagonal corner distance. Hotter = farther.
GUIDE_RINGS = {
    5000:  (200, 200, 200),   # light grey
    10000: (250, 214, 72),    # yellow
    15000: (245, 150, 40),    # orange
    20000: (235, 60, 50),     # red
}


def png_chunk(kind, data):
    body = kind + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def write_png(path, width, height, pixels):
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        start = y * width * 3
        raw.extend(pixels[start:start + width * 3])

    data = bytearray(b"\x89PNG\r\n\x1a\n")
    data.extend(png_chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)))
    data.extend(png_chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
    data.extend(png_chunk(b"IEND", b""))
    path.write_bytes(data)


def set_px(pixels, width, height, x, y, color):
    if 0 <= x < width and 0 <= y < height:
        idx = (y * width + x) * 3
        pixels[idx:idx + 3] = bytes(color)


def draw_origin(pixels, width, height, scale):
    cx = width // 2
    cy = height // 2
    radius = max(4, scale)
    for d in range(-radius, radius + 1):
        set_px(pixels, width, height, cx + d, cy, ORIGIN)
        set_px(pixels, width, height, cx, cy + d, ORIGIN)


def draw_scan_ring(pixels, width, height):
    cx = width // 2
    cy = height // 2
    r = min(width, height) // 2 - 2
    r2 = r * r
    for y in range(height):
        dy = y - cy
        for x in range(width):
            dx = x - cx
            if abs(dx * dx + dy * dy - r2) <= r:
                set_px(pixels, width, height, x, y, RING)


def draw_frame(pixels, width, height, scan_radius, edge_blocks, color, thickness):
    """Square whose edges sit edge_blocks from spawn (center) in each cardinal
    direction. Rings beyond the scan radius simply clip off-canvas."""
    scale = width / (scan_radius * 2)
    left = round((scan_radius - edge_blocks) * scale)
    right = round((scan_radius + edge_blocks) * scale) - 1
    top = left
    bottom = right
    for t in range(thickness):
        for x in range(left, right + 1):
            set_px(pixels, width, height, x, top + t, color)
            set_px(pixels, width, height, x, bottom - t, color)
        for y in range(top, bottom + 1):
            set_px(pixels, width, height, left + t, y, color)
            set_px(pixels, width, height, right - t, y, color)


def render(scan_path, out_path, scale, guide_frames):
    data = json.loads(scan_path.read_text())
    grid = data.get("grid")
    if not grid or "rows" not in grid:
        raise SystemExit(f"{scan_path} has no grid rows; rerun the scanner after the grid-output change")

    rows = grid["rows"]
    side = grid["side"]
    width = side * scale
    height = len(rows) * scale
    pixels = bytearray(width * height * 3)

    for gy, row in enumerate(rows):
        for gx, cell in enumerate(row):
            color = COLORS.get(cell, (255, 0, 255))
            for sy in range(scale):
                y = gy * scale + sy
                start = (y * width + gx * scale) * 3
                pixels[start:start + scale * 3] = bytes(color) * scale

    if data.get("scan_shape") == "circle":
        draw_scan_ring(pixels, width, height)
    for size, color in guide_frames:
        draw_frame(pixels, width, height, data["scan_radius"], size, color, max(2, scale // 2))
    draw_origin(pixels, width, height, scale)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    write_png(out_path, width, height, pixels)
    print(out_path)
    print(f"seed={data['seed']} ocean={data['ocean_percent']}% islands={data['island_count']} resolution={data['resolution']} blocks/cell")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("scan_json", type=Path)
    parser.add_argument("output_png", type=Path)
    parser.add_argument("--scale", type=int, default=8)
    parser.add_argument("--guides", action="store_true",
                        help="draw concentric boxes every 5k blocks cardinal from spawn (5/10/15/20k)")
    args = parser.parse_args()
    guides = sorted(GUIDE_RINGS.items()) if args.guides else []
    render(args.scan_json, args.output_png, args.scale, guides)


if __name__ == "__main__":
    main()
