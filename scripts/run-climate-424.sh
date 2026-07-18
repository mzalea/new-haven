#!/usr/bin/env bash
# Climate-option sweep for the locked seed 424015194276 at its chosen center.
# For each variant it rewrites ONLY the temperature controls in the tuning
# overlay (minecraft temperature noise + still_life temperature spline), runs a
# single centered scan, and renders a climate-band PNG. Vegetation/continents
# are left untouched. Baseline overlay files are restored on exit.
set -euo pipefail
cd "$(dirname "$0")/.."

SEED=424015194276
CX=-15811
CZ=-2055
OVERLAY=server/datapacks/zz_new_haven_still_life_tuning
TNOISE="$OVERLAY/data/minecraft/worldgen/noise/temperature.json"
TSPLINE="$OVERLAY/data/still_life/worldgen/density_function/temperature.json"
RESULTS=.run/seed-test/climate-424
OUT=archive/preview-shots/worldgen-phase-1/finalists/climate-424
mkdir -p "$RESULTS" "$OUT"

BK=$(mktemp -d)
cp "$TNOISE" "$BK/tnoise.json"
cp "$TSPLINE" "$BK/tspline.json"
restore() { cp "$BK/tnoise.json" "$TNOISE"; cp "$BK/tspline.json" "$TSPLINE"; rm -rf "$BK"; echo "[restore] baseline overlay temperature files restored"; }
trap restore EXIT

# name|firstOctave|amplitudes(csv)|offset|mult|xz_scale
VARIANTS=(
  "A-cozy-heart|-13|1.25,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5|0.12|1.35|0.22"
  "B-varied-quilt|-13|1.25,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5|0.03|1.30|0.34"
  "C-four-quarters|-13|1.25,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5,0.5|0.00|1.55|0.26"
  "D-current-clean|-13|1.0,0.7,0.35,0.15|0.05|1.20|0.16"
)

write_overlay() {
  python3 - "$TNOISE" "$TSPLINE" "$2" "$3" "$4" "$5" "$6" <<'PY'
import json, sys
tnoise, tspline, fo, amps, offset, mult, xz = sys.argv[1:8]
amps = [float(a) for a in amps.split(',')]
json.dump({"amplitudes": amps, "firstOctave": int(fo)}, open(tnoise, 'w'), indent=2)
spline = {
  "type": "cache_2d",
  "argument": {
    "type": "minecraft:spline",
    "spline": {
      "coordinate": {
        "type": "add", "argument1": float(offset),
        "argument2": {
          "type": "mul", "argument1": float(mult),
          "argument2": {
            "type": "shifted_noise", "noise": "minecraft:temperature",
            "xz_scale": float(xz), "y_scale": 0,
            "shift_x": "minecraft:shift_x", "shift_y": 0, "shift_z": "minecraft:shift_z"
          }
        }
      },
      "points": [
        {"location": -1, "value": -1, "derivative": 0},
        {"location": -1, "value": -1, "derivative": 1},
        {"location": 1, "value": 1, "derivative": 1},
        {"location": 1, "value": 1, "derivative": 0}
      ]
    }
  }
}
json.dump(spline, open(tspline, 'w'), indent=2)
PY
}

for v in "${VARIANTS[@]}"; do
  IFS='|' read -r name fo amps offset mult xz <<<"$v"
  echo "==== variant $name (offset=$offset mult=$mult xz=$xz) ===="
  write_overlay "" "$fo" "$amps" "$offset" "$mult" "$xz"
  SLOTS=1 SCAN_RADIUS=20000 SCAN_SHAPE=square CENTER_X=$CX CENTER_Z=$CZ SCAN_TIMEOUT=360 \
    RESULTS="$RESULTS" bash scripts/seed-cycler-still-life.sh scripts/seeds-climate-424.txt 2>&1 | tail -3
  # cycler copies on clean success; fall back to the slot dir if it timed out late
  SLOT_OUT=.run/seed-test/still-life-slot0/scan-results/$SEED.json
  [ -f "$RESULTS/$SEED.json" ] || cp "$SLOT_OUT" "$RESULTS/$SEED.json" 2>/dev/null || true
  if [ -f "$RESULTS/$SEED.json" ]; then
    mv "$RESULTS/$SEED.json" "$RESULTS/$name.json"
    python3 scripts/render-seed-map.py "$RESULTS/$name.json" "$OUT/$name.png" --mode climate --scale 2
    echo "[ok] $name rendered"
  else
    echo "[FAIL] $name produced no scan" >&2
  fi
done
echo "DONE climate sweep -> $OUT"
