#!/usr/bin/env python3
"""Print how many UN-reviewed tiles sit in the live gallery.

The scanner's backpressure gates on this. A tile counts as reviewed once the
phase-2 filter has gated it (an entry in seed-reviews.json) or a human verdict
exists in seed-feedback.json (legacy). Running archive/scripts/phase2-filter.py after a
scan burst is what drains the queue now. Usage: queue-depth.py [live_dir]
"""
import glob
import json
import os
import re
import sys

live = sys.argv[1] if len(sys.argv) > 1 else "archive/preview-shots/worldgen-phase-1/live"


def load(path):
    if os.path.exists(path):
        try:
            return json.load(open(path))
        except (ValueError, OSError):
            pass
    return {}


fb = load(os.path.join(live, "seed-feedback.json"))
reviews = load(os.path.join(live, "seed-reviews.json"))
rated = {s for s, e in fb.items() if isinstance(e, dict) and e.get("verdict")}
rated |= {s for s, e in reviews.items() if isinstance(e, dict) and e.get("phase2")}

unrated = 0
for p in glob.glob(os.path.join(live, "*.png")):
    m = re.match(r"(?:s\d+_)?(?:v\d+_)?(-?\d+)\.png$", os.path.basename(p))
    if m and m.group(1) not in rated:
        unrated += 1
print(unrated)
