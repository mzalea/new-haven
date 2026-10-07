#!/bin/bash
# Scratch only. Shoot "prod today" frames: snapshot the whole scratch world, put fresh prod copies of the 15
# wild-patch regions in, boot on prod's jars (stock Dynamic Trees, the committed treepack) and shoot the spots
# through shot.py with the same jars, then put the whole snapshot back, check every file's md5 and boot on the fork
# again. Stock jars strip trial-only blocks from every chunk that loads, anywhere in the world; restoring all of it
# (not only the 15 regions) undoes that wherever it happened.
#   prod-today.sh <spots.json> <out dir>
#   PASSES=$'name|shot.py args\nname|args' prod-today.sh ...   several client passes in the one prod-jar window, each
#   into <out dir>/<name> (e.g. frame-rate runs: 'plain|--fps-hold 8' and 'shaders|--fps-hold 8 --shaders PACK')
# Steps and their times go to <out dir>/timeline.jsonl. Never point this at beta or prod.
set -euo pipefail
spots=$1; out=$2
R=$HOME/.cache/nh-tree-shapes/run
D=$R/data
SNAP=$R/world-snapshot-prod-today
B=$HOME/backups/new-haven-prod/full-region-2026-09-29/region
STOCK_DT=$R/dynamictrees-stock.jar
STOCK_TREES=$HOME/projects/new-haven/mods/newhaven-trees/build/libs/newhaven-trees-1.0.0.jar
REGS="r.-19.-3 r.-35.12 r.-37.2 r.-31.-20 r.-32.9 r.-49.-21 r.-27.12 r.-27.9 r.-43.10 r.-48.-3 r.-28.10 r.-30.-18 r.-34.7 r.-28.8 r.-18.-7"
HERE=$(cd "$(dirname "$0")" && pwd)
compose() { docker compose --env-file /dev/null -p nh-dev-trees-b -f "$R/compose.yml" -f "$R/$1" --project-directory "$HOME/projects/new-haven/server/beta" "${@:2}"; }
mkdir -p "$out"
step() {                                               # step <name> <command...>: run it and log its time
  local name=$1; shift; local s; s=$(date +%s.%N)
  "$@"; local e; e=$(date +%s.%N)
  python3 -c 'import json,sys; print(json.dumps(dict(step=sys.argv[1], start=float(sys.argv[2]), end=float(sys.argv[3]), seconds=round(float(sys.argv[3])-float(sys.argv[2]),1))))' "$name" "$s" "$e" >> "$out/timeline.jsonl"
  echo "== $name: $(python3 -c "print(round($e-$s,1))") s"
}
stop_server() {
  python3 "$HERE/shot.py" --stop
  for _ in $(seq 1 60); do pgrep -f 'ingame-shot[.]py' >/dev/null || break; sleep 1; done
  local players; players=$(docker exec nh-dev-trees-b rcon-cli list 2>/dev/null || true)
  [[ "$players" != *"players online:"* || "$players" == *"are 0 of"* ]] || { echo "players online, not stopping: $players"; exit 1; }
  local forced; forced=$(docker exec nh-dev-trees-b rcon-cli forceload query 2>/dev/null || true)
  [[ -z "$forced" || "$forced" == *"No force loaded"* ]] || { echo "chunks are force-loaded, not stopping: $forced"; exit 1; }
  docker exec nh-dev-trees-b rcon-cli save-all flush >/dev/null   # a force-load removed at runtime reaches chunks.dat only on a save
  compose "$1" stop -t 120
  [[ "$(docker inspect -f '{{.State.Running}}' nh-dev-trees-b)" == "false" ]] || { echo "server still running"; exit 1; }
}
start_server() {
  local start; start=$(date +%s)
  compose "$1" up -d
  until docker logs --since "$start" nh-dev-trees-b 2>&1 | grep -qE 'Done \(|Crash report|Failed to start'; do sleep 2; done
  docker logs --since "$start" nh-dev-trees-b 2>&1 | grep -E 'Done \(|Crash report|Failed to start' | tail -1 | grep -q 'Done (' || { echo "server did not start"; exit 1; }
}
manifest() { (cd "$1" && find . -type f -print0 | sort -z | xargs -0 md5sum); }
snapshot() {
  [[ ! -e $SNAP ]] || { echo "$SNAP exists: an earlier run did not finish; restore from it first"; exit 1; }
  cp -a --reflink=always "$D/world" "$SNAP"
  manifest "$SNAP" > "$out/world-md5-before.txt"
}
prod_regions() { for r in $REGS; do cp "$B/$r.mca" "$D/world/region/$r.mca"; done; }
restore() {
  rsync -a --delete "$SNAP/" "$D/world/"
  manifest "$D/world" > "$out/world-md5-after.txt"
  diff -q "$out/world-md5-before.txt" "$out/world-md5-after.txt" >/dev/null || { echo "world differs from the snapshot after restore; snapshot kept at $SNAP"; exit 1; }
  echo "world byte-identical to the snapshot ($(wc -l < "$out/world-md5-after.txt") files)"
}
for f in "$STOCK_DT" "$STOCK_TREES" "$B/r.-19.-3.mca"; do [[ -s $f ]] || { echo "missing $f"; exit 1; }; done
step "stop server (fork)" stop_server override.yml
step "snapshot whole world + md5" snapshot
recover() {                                            # any failure after the snapshot: put the fork world back
  [[ ${finished:-0} == 1 ]] && return
  echo "failed part way; restoring the snapshot and booting on the fork jars"
  python3 "$HERE/shot.py" --stop || true
  compose override-prod.yml stop -t 120 || true
  restore && start_server override.yml && rm -rf "$SNAP"
}
trap recover EXIT
step "prod copies of the 15 regions in" prod_regions
step "boot server on prod jars" start_server override-prod.yml
shoot() {                                             # shoot <dir> [shot.py args...]: one client, then let it go
  local dir=$1; shift
  python3 "$HERE/shot.py" "$dir" --spots "$spots" --trees-jar "$STOCK_TREES" --dt-jar "$STOCK_DT" "$@"
  python3 "$HERE/shot.py" --stop
  for _ in $(seq 1 60); do pgrep -f 'ingame-shot[.]py' >/dev/null || break; sleep 1; done
}
if [[ -z ${PASSES:-} ]]; then
  step "shoot prod (client boot + frames)" shoot "$out"
else
  while IFS='|' read -r name args; do
    [[ -n $name ]] || continue
    eval "set -- $args"                                  # the args are ours (shader pack names carry quotes)
    step "pass $name (client boot + frames)" shoot "$out/$name" "$@"
  done <<< "$PASSES"
fi
step "stop server (prod jars)" stop_server override-prod.yml
step "restore whole world + md5 check" restore
step "boot server on fork jars" start_server override.yml
rm -rf "$SNAP"; finished=1
echo "done: $out"
