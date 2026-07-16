#!/usr/bin/env python3
"""Render a LEGIBLE atlas of a candidate world: each cell colored by climate
FAMILY (high-contrast, intuitive) instead of the biome's subtle grass tint,
with hillshade relief from the height grid so mountains read as mountains.
Bakes in a spawn marker, N arrow, scale bar, and a compact legend so the image
is self-explanatory on its own.

The real-biome-grass render (render-seed-map.py --mode biome) is accurate but
muddy — greens and tans blur together. This trades exact biome color for
readability: "where is jungle / winter / desert / the mountains" at a glance.

Usage: curator-atlas.py <scan.json[.gz]> <out.png> [--scale 2]
"""
import argparse
import gzip
import json
import math
import sys

from PIL import Image, ImageDraw, ImageFont

# family key -> (label, RGB). Distinct, map-intuitive; ocean cool, land warm.
CLASSES = {
    "ocean_deep":    ("deep ocean",       (22, 50, 79)),
    "ocean":         ("ocean",            (54, 111, 166)),
    "cold_sea":      ("cold sea",         (109, 158, 194)),
    "warm_sea":      ("warm shallow sea", (51, 176, 194)),
    "river":         ("river",            (74, 134, 192)),
    "beach":         ("beach / coast",    (231, 214, 150)),
    "wetland":       ("wetland / swamp",  (86, 107, 63)),
    "snow":          ("snow / ice",       (238, 242, 245)),
    "tundra":        ("tundra / arctic",  (198, 210, 216)),
    "boreal":        ("boreal / taiga",   (47, 111, 79)),
    "desert":        ("desert / arid",    (227, 192, 96)),
    "dry":           ("dry grassland",    (207, 194, 102)),
    "medit":         ("mediterranean",    (169, 178, 90)),
    "jungle":        ("jungle / tropical",(28, 122, 51)),
    "temperate":     ("temperate forest", (79, 159, 74)),
    "mountain":      ("mountain / peaks", (138, 125, 107)),
}
LEGEND_ORDER = ["jungle", "temperate", "medit", "dry", "desert", "boreal",
                "tundra", "snow", "mountain", "wetland", "beach",
                "warm_sea", "ocean", "ocean_deep"]


def classify(name):
    n = name.split(":")[-1]
    if "deep_ocean" in n:
        return "ocean_deep"
    if "ocean" in n:
        if any(w in n for w in ("tropical", "subtropical", "warm", "hot")):
            return "warm_sea"
        if any(w in n for w in ("frozen", "arctic", "cold", "ice")):
            return "cold_sea"
        return "ocean"
    if "river" in n:
        return "river"
    if "beach" in n:
        return "beach"
    if any(w in n for w in ("swamp", "wetland", "flooded", "marsh", "bog", "fen", "mire", "mangrove")):
        return "wetland"
    if any(w in n for w in ("snowy", "frozen", "glacier", "ice_")):
        return "snow"
    if any(w in n for w in ("arctic", "tundra")):
        return "tundra"
    if any(w in n for w in ("taiga", "boreal", "evergreen", "larch")):
        return "boreal"
    if any(w in n for w in ("desert", "arid", "xeric", "dune", "badlands")):
        return "desert"
    if "mediterranean" in n:
        return "medit"
    if any(w in n for w in ("savanna", "semiarid", "steppe", "shrubland")):
        return "dry"
    if any(w in n for w in ("rainforest", "jungle", "tropical", "monsoon", "humid")):
        return "jungle"
    if any(w in n for w in ("highland", "alpine", "peak", "barren_mountain")):
        return "mountain"
    if any(w in n for w in ("temperate", "forest", "woodland", "grassland", "meadow", "plains", "clearing")):
        return "temperate"
    return "temperate"


def height_of(ch):
    return None if ch == " " else 64 + 8 * int(ch, 36)


def load(path):
    raw = gzip.open(path, "rt") if path.endswith(".gz") else open(path)
    return json.load(raw)


def hillshade(hg, side):
    """NW-lit relief multiplier per cell, ~0.55..1.30; 1.0 where flat/ocean."""
    rows = hg["rows"]
    H = [[height_of(rows[j][i]) for i in range(side)] for j in range(side)]
    shade = [[1.0] * side for _ in range(side)]
    for j in range(side):
        for i in range(side):
            if H[j][i] is None:
                continue
            # gradient from neighbours (fall back to self at edges)
            hl = H[j][i - 1] if i > 0 and H[j][i - 1] is not None else H[j][i]
            hr = H[j][i + 1] if i < side - 1 and H[j][i + 1] is not None else H[j][i]
            hu = H[j - 1][i] if j > 0 and H[j - 1][i] is not None else H[j][i]
            hd = H[j + 1][i] if j < side - 1 and H[j + 1][i] is not None else H[j][i]
            dzdx = (hr - hl) / 2.0
            dzdy = (hd - hu) / 2.0
            # light from NW (-1,-1); dot with surface normal
            slope = math.atan(math.hypot(dzdx, dzdy) / 8.0)
            aspect = math.atan2(dzdy, dzdx)
            lit = (math.cos(slope) * 0.6
                   + math.sin(slope) * math.cos(aspect - math.radians(135)) * 1.0)
            shade[j][i] = max(0.55, min(1.30, 0.75 + lit * 0.55))
    return shade


SEA = ("ocean_deep", "ocean", "cold_sea", "warm_sea", "river")


def render(scan, out, scale=2, legend=True):
    d = load(scan)
    bg = d["biome_grid"]
    side, leg, rows = bg["side"], bg["legend"], bg["rows"]
    ch_class = {c: classify(name) for c, name in leg.items()}
    shade = hillshade(d["height_grid"], side) if d.get("height_grid") else None

    W = H = side * scale
    img = Image.new("RGB", (W, H))
    px = img.load()
    for j in range(side):
        for i in range(side):
            cls = ch_class.get(rows[j][i], "temperate")
            r, g, b = CLASSES[cls][1]
            if shade and cls not in SEA:
                m = shade[j][i]
                r, g, b = (min(255, int(r * m)), min(255, int(g * m)), min(255, int(b * m)))
            for dy in range(scale):
                for dx in range(scale):
                    px[i * scale + dx, j * scale + dy] = (r, g, b)

    draw = ImageDraw.Draw(img)
    _overlays(draw, W, H, d, scale)
    final = _legend(img, draw) if legend else img
    final.save(out)
    return final


def _font(size):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/dejavu-sans-fonts/DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except OSError:
            continue
    return ImageFont.load_default()


def _overlays(draw, W, H, d, scale):
    cx, cy = W // 2, H // 2
    # spawn crosshair
    for r0, col in ((9, (0, 0, 0)), (7, (255, 255, 255))):
        draw.ellipse([cx - r0, cy - r0, cx + r0, cy + r0], outline=col, width=2)
    draw.line([cx - 13, cy, cx + 13, cy], fill=(255, 255, 255), width=1)
    draw.line([cx, cy - 13, cx, cy + 13], fill=(255, 255, 255), width=1)
    f = _font(15)
    draw.text((cx + 12, cy + 8), "SPAWN", fill=(255, 255, 255),
              stroke_width=2, stroke_fill=(0, 0, 0), font=f)
    # N arrow (top-right)
    nx, ny = W - 34, 30
    draw.line([nx, ny + 16, nx, ny - 12], fill=(255, 255, 255), width=3)
    draw.polygon([(nx - 6, ny - 6), (nx + 6, ny - 6), (nx, ny - 16)], fill=(255, 255, 255))
    draw.text((nx - 6, ny + 18), "N", fill=(255, 255, 255),
              stroke_width=2, stroke_fill=(0, 0, 0), font=f)
    # scale bar: 10k blocks
    res = d["resolution"]
    bar_px = int(10000 / res) * scale
    bx, by = 24, H - 30
    draw.rectangle([bx, by, bx + bar_px, by + 6], fill=(255, 255, 255),
                   outline=(0, 0, 0))
    draw.text((bx, by - 20), "10,000 blocks", fill=(255, 255, 255),
              stroke_width=2, stroke_fill=(0, 0, 0), font=_font(13))


def _legend(img, draw):
    # compact swatch legend along the bottom, on a dark strip
    f = _font(13)
    pad, sw, gap = 10, 15, 8
    items = [(CLASSES[k][0], CLASSES[k][1]) for k in LEGEND_ORDER]
    # measure
    widths = [sw + 5 + draw.textlength(lab, font=f) + gap for lab, _ in items]
    rowh = 22
    per_row = max(1, int((img.width - 2 * pad) // (sum(widths) / len(widths))))
    rows = math.ceil(len(items) / per_row)
    strip = rows * rowh + pad
    # extend canvas
    new = Image.new("RGB", (img.width, img.height + strip), (16, 23, 32))
    new.paste(img, (0, 0))
    d2 = ImageDraw.Draw(new)
    x, y = pad, img.height + pad // 2
    col = 0
    for (lab, rgb), w in zip(items, widths):
        if col >= per_row:
            col = 0; x = pad; y += rowh
        d2.rectangle([x, y + 1, x + sw, y + sw + 1], fill=rgb, outline=(60, 70, 80))
        d2.text((x + sw + 5, y), lab, fill=(200, 210, 220), font=f)
        x += w; col += 1
    return new


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("scan")
    ap.add_argument("out")
    ap.add_argument("--scale", type=int, default=2)
    ap.add_argument("--no-legend", action="store_true",
                    help="skip the baked-in legend strip (use a shared page legend instead)")
    args = ap.parse_args()
    final = render(args.scan, args.out, args.scale, legend=not args.no_legend)
    print(f"wrote {args.out}  ({final.width}x{final.height})")


if __name__ == "__main__":
    main()
