#!/bin/bash
# Scratch only. Put fresh prod copies of the 15 wild-patch regions into the scratch world, keeping whatever stood
# there under a name, then restart on the fork jars.
#   fresh-wild.sh <keep-name>      e.g. fresh-wild.sh regen   -> regions saved in run/wild-regions-regen/
#   fresh-wild.sh restore <name>   put a kept set back and verify md5
#   REGS="r.-20.10 r.-20.11" fresh-wild.sh <keep-name>   the same for any list of regions
# Never point this at beta or prod.
set -euo pipefail
R=$HOME/.cache/nh-tree-shapes/run
W=$R/data/world/region
B=$HOME/backups/new-haven-prod/full-region-2026-09-29/region
REGS=${REGS:-"r.-19.-3 r.-35.12 r.-37.2 r.-31.-20 r.-32.9 r.-49.-21 r.-27.12 r.-27.9 r.-43.10 r.-48.-3 r.-28.10 r.-30.-18 r.-34.7 r.-28.8 r.-18.-7"}   # REGS="r.x.z ..." swaps other regions
base=(docker compose --env-file /dev/null -p nh-dev-trees-b -f "$R/compose.yml" -f "$R/override.yml" --project-directory "$HOME/projects/new-haven/server/beta")
mode=${1:-}; name=${2:-}
[[ $mode == restore && -n $name ]] || [[ $mode != restore && -n $mode ]] || { echo "usage: fresh-wild.sh <keep-name> | restore <name>"; exit 2; }
players=$(docker exec nh-dev-trees-b rcon-cli list 2>/dev/null || true)
[[ "$players" != *"players online:"* || "$players" == *"are 0 of"* ]] || { echo "players online, not stopping: $players"; exit 1; }
"${base[@]}" stop -t 120 || true
[[ "$(docker inspect -f '{{.State.Running}}' nh-dev-trees-b)" == "false" ]] || { echo "server still running"; exit 1; }
if [[ $mode == restore ]]; then
  KEEP=$R/wild-regions-$name
  for r in $REGS; do [[ -s "$KEEP/$r.mca" ]] || { echo "missing $KEEP/$r.mca"; exit 1; }; done
  for r in $REGS; do cp "$KEEP/$r.mca" "$W/$r.mca"; done
  (cd "$W" && md5sum $(for r in $REGS; do echo $r.mca; done) | sort) > "$KEEP/md5-restored.txt"
  diff <(sort "$KEEP/md5.txt") "$KEEP/md5-restored.txt" && echo "restored byte-identical from $KEEP" || { echo "MISMATCH after restore"; exit 1; }
else
  KEEP=$R/wild-regions-$mode; mkdir -p "$KEEP"
  for r in $REGS; do cp "$W/$r.mca" "$KEEP/$r.mca"; done
  (cd "$KEEP" && md5sum *.mca | sort > md5.txt); echo "kept the 15 regions in $KEEP"
  for r in $REGS; do cp "$B/$r.mca" "$W/$r.mca"; done
  echo "fresh prod copies of the 15 regions in place"
fi
"${base[@]}" up -d
start=$(date +%s)
until docker logs --since "$start" nh-dev-trees-b 2>&1 | grep -qE 'Done \(|Crash report|Failed to start'; do sleep 5; done
docker logs --since "$start" nh-dev-trees-b 2>&1 | grep -E 'Done \(|Crash report|Failed to start' | tail -1
docker exec nh-dev-trees-b rcon-cli forceload query | head -c 300; echo
