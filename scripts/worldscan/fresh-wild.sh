#!/bin/bash
# Scratch only. Put fresh prod copies of the 15 wild-patch regions into the scratch world, keeping whatever stood
# there under a name, then restart on the fork jars.
#   fresh-wild.sh <keep-name>      e.g. fresh-wild.sh regen   -> regions saved in run/wild-regions-regen/
#   fresh-wild.sh restore <name>   put a kept set back and verify md5
#   REGS="r.-20.10 r.-20.11" fresh-wild.sh <keep-name>   the same for any list of regions
# A region the scratch world does not have yet is kept as absent and removed again on restore. Its entities and poi
# files are kept and moved aside too (the prod copy has region files only), so a fresh region starts with none.
# Never point this at beta or prod.
set -euo pipefail
R=${NH_RUN:-$HOME/.cache/nh-tree-shapes/run}               # NH_RUN / NH_CONTAINER pick another scratch server
CT=${NH_CONTAINER:-nh-dev-trees-b}
W=$R/data/world/region
B=$HOME/backups/new-haven-prod/full-region-2026-09-29/region
REGS=${REGS:-"r.-19.-3 r.-35.12 r.-37.2 r.-31.-20 r.-32.9 r.-49.-21 r.-27.12 r.-27.9 r.-43.10 r.-48.-3 r.-28.10 r.-30.-18 r.-34.7 r.-28.8 r.-18.-7"}   # REGS="r.x.z ..." swaps other regions
base=(docker compose --env-file /dev/null -p "$CT" -f "$R/compose.yml" -f "$R/override.yml" --project-directory "$HOME/projects/new-haven/server/beta")
mode=${1:-}; name=${2:-}
[[ $mode == restore && -n $name ]] || [[ $mode != restore && -n $mode ]] || { echo "usage: fresh-wild.sh <keep-name> | restore <name>"; exit 2; }
players=$(docker exec "$CT" rcon-cli list 2>/dev/null || true)
[[ "$players" != *"players online:"* || "$players" == *"are 0 of"* ]] || { echo "players online, not stopping: $players"; exit 1; }
"${base[@]}" stop -t 120 || true
[[ "$(docker inspect -f '{{.State.Running}}' "$CT")" == "false" ]] || { echo "server still running"; exit 1; }
if [[ $mode == restore ]]; then
  KEEP=$R/wild-regions-$name
  for r in $REGS; do [[ -s "$KEEP/$r.mca" || -e "$KEEP/$r.absent" ]] || { echo "missing $KEEP/$r.mca"; exit 1; }; done
  for r in $REGS; do
    if [[ -e "$KEEP/$r.absent" ]]; then rm -f "$W/$r.mca"; else cp "$KEEP/$r.mca" "$W/$r.mca"; fi
    for d in entities poi; do
      rm -f "$R/data/world/$d/$r.mca"
      [[ -s "$KEEP/$d/$r.mca" ]] && cp "$KEEP/$d/$r.mca" "$R/data/world/$d/$r.mca"
    done
  done
  (cd "$W" && md5sum $(for r in $REGS; do [[ -e "$KEEP/$r.absent" ]] || echo $r.mca; done) | sort) > "$KEEP/md5-restored.txt"
  diff <(sort "$KEEP/md5.txt") "$KEEP/md5-restored.txt" && echo "restored byte-identical from $KEEP" || { echo "MISMATCH after restore"; exit 1; }
else
  KEEP=$R/wild-regions-$mode; mkdir -p "$KEEP"
  for r in $REGS; do
    if [[ -e "$W/$r.mca" ]]; then cp "$W/$r.mca" "$KEEP/$r.mca"; else touch "$KEEP/$r.absent"; fi
    for d in entities poi; do
      [[ -e "$R/data/world/$d/$r.mca" ]] || continue
      mkdir -p "$KEEP/$d"; mv "$R/data/world/$d/$r.mca" "$KEEP/$d/$r.mca"
    done
  done
  (cd "$KEEP" && { ls *.mca >/dev/null 2>&1 && md5sum *.mca | sort || true; } > md5.txt); echo "kept the regions in $KEEP"
  for r in $REGS; do cp "$B/$r.mca" "$W/$r.mca"; done
  echo "fresh prod copies of the regions in place"
fi
"${base[@]}" up -d
start=$(date +%s)
until docker logs --since "$start" "$CT" 2>&1 | grep -qE 'Done \(|Crash report|Failed to start'; do sleep 5; done
docker logs --since "$start" "$CT" 2>&1 | grep -E 'Done \(|Crash report|Failed to start' | tail -1
docker exec "$CT" rcon-cli forceload query | head -c 300; echo
