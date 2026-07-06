#!/usr/bin/env python3
"""Print how many UN-reviewed tiles sit in the live gallery.

The scanner's backpressure gates on this: rated tiles (keep/maybe/pass) stay
visible but no longer occupy a review slot, so rating frees the queue even though
nothing is deleted. Usage: queue-depth.py [live_dir]
"""
import glob
import json
import os
import re
import sys

live = sys.argv[1] if len(sys.argv) > 1 else "preview-shots/worldgen-phase-1/live"
fb_path = os.path.join(live, "seed-feedback.json")
fb = {}
if os.path.exists(fb_path):
    try:
        fb = json.load(open(fb_path))
    except (ValueError, OSError):
        fb = {}
rated = {s for s, e in fb.items() if isinstance(e, dict) and e.get("verdict")}

unrated = 0
for p in glob.glob(os.path.join(live, "*.png")):
    m = re.match(r"(?:s\d+_)?(?:v\d+_)?(-?\d+)\.png$", os.path.basename(p))
    if m and m.group(1) not in rated:
        unrated += 1
print(unrated)
