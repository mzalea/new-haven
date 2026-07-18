#!/usr/bin/env python3
"""Safely enqueue hand-designed probes into opt-probes.json for the optimizer.

The running optimizer consumes opt-probes.json from the front each generation
and deletes it when empty, so the curator must never blind-overwrite it. This
helper does a read-modify-write: loads the current queue, validates + clamps
each new probe to the optimizer's BOUNDS, drops knobs it doesn't know, dedups
against what's already queued, caps the queue at MAX_QUEUE (keeping the newest),
and writes back atomically.

Usage:
  curator-probe.py '<json-array-of-param-dicts>'      # arg
  echo '<json-array>' | curator-probe.py              # stdin
Only these knobs are honored; anything else in a probe dict is ignored.
Prints the resulting queue length.
"""
import json
import os
import sys
import tempfile

OUT = os.path.expanduser(
    "~/worktrees/feat/climate-tuner/archive/preview-shots/worldgen-phase-1/finalists/climate-424")
PROBES = os.path.join(OUT, "opt-probes.json")
MAX_QUEUE = 12

# name -> (lo, hi); mirrors BOUNDS in climate-optimize.py. Keep in sync.
BOUNDS = {
    "offset": (-0.45, 0.25), "mult": (1.00, 2.60), "temp_xz": (0.12, 0.55),
    "veg_offset": (-0.30, 0.30), "veg_mult": (1.00, 2.60), "veg_xz": (0.04, 0.20),
    "uplift_offset": (-0.10, 0.35), "uplift_mult": (0.90, 2.00),
    "temp_shape": (-0.60, 0.60),
}


def clean(probe):
    out = {}
    for name, (lo, hi) in BOUNDS.items():
        if name in probe:
            try:
                out[name] = round(max(lo, min(hi, float(probe[name]))), 4)
            except (TypeError, ValueError):
                pass
    return out


def key(probe):
    return tuple(sorted(probe.items()))


def main():
    raw = sys.argv[1] if len(sys.argv) > 1 else sys.stdin.read()
    incoming = json.loads(raw)
    if isinstance(incoming, dict):
        incoming = [incoming]

    queue = []
    if os.path.exists(PROBES):
        try:
            queue = json.loads(open(PROBES).read())
        except (json.JSONDecodeError, OSError):
            queue = []

    seen = {key(clean(p)) for p in queue}
    added = 0
    for p in incoming:
        c = clean(p)
        if not c or key(c) in seen:
            continue
        queue.append(c)
        seen.add(key(c))
        added += 1

    queue = queue[-MAX_QUEUE:]
    fd, tmp = tempfile.mkstemp(dir=OUT, suffix=".tmp")
    with os.fdopen(fd, "w") as f:
        json.dump(queue, f, indent=2)
    os.replace(tmp, PROBES)
    print(f"queued {added} new probe(s); queue now {len(queue)}")


if __name__ == "__main__":
    main()
