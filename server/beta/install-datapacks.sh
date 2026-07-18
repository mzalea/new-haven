#!/usr/bin/env bash
# install-datapacks.sh — stage the pack's datapacks into the beta world.
#
# Copies (never symlinks — a symlink under data/ dangles inside the container)
# the regenerated zz_ climate overlay + the 7 gameplay datapacks into
# data/world/datapacks/. The two version-locked worldgen zips arrive via
# compose bind-mounts and are NOT copied here.
#
# Run from server/beta/ (bring-up.sh does), before or between boots.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"
repo_root="$(cd ../.. && pwd)"

# 1. The locked climate overlay. apply-final-worldgen.py only REWRITES the
#    climate/island files inside an existing overlay skeleton — pack.mcmeta,
#    continents.json (locked geography) and the lithosphere noise files are a
#    pre-existing base that is gitignored (lives on disk in the working repo,
#    not in git). So: regenerate when the skeleton is present; otherwise copy
#    a canonical overlay from OVERLAY_SRC (e.g. the main checkout).
overlay="$repo_root/server/datapacks/zz_new_haven_still_life_tuning"
# Sentinel = the locked-geography file the script never writes (pack.mcmeta is
# tracked and exists in every checkout, so it proves nothing).
sentinel="data/lithosphere/worldgen/density_function/continents.json"
if [[ -f "$overlay/$sentinel" ]]; then
  python3 "$repo_root/scripts/apply-final-worldgen.py"
elif [[ -n "${OVERLAY_SRC:-}" && -f "$OVERLAY_SRC/$sentinel" ]]; then
  echo "overlay skeleton absent here — copying canonical overlay from $OVERLAY_SRC"
  overlay="$OVERLAY_SRC"
else
  echo "ERROR: no overlay skeleton at $overlay and no OVERLAY_SRC given." >&2
  echo "The zz_ overlay base (pack.mcmeta, continents.json, noise files) is" >&2
  echo "gitignored — point OVERLAY_SRC at a checkout that carries it, e.g." >&2
  echo "  OVERLAY_SRC=~/projects/new-haven/server/datapacks/zz_new_haven_still_life_tuning $0" >&2
  exit 1
fi

dest="data/world/datapacks"
mkdir -p "$dest"

# 2. Climate overlay
rm -rf "$dest/zz_new_haven_still_life_tuning"
cp -a "$overlay" "$dest/zz_new_haven_still_life_tuning"

# 3. The 7 gameplay datapacks
count=0
for p in "$repo_root"/pack/datapacks/newhaven-*-v1; do
  name="$(basename "$p")"
  rm -rf "${dest:?}/$name"
  cp -a "$p" "$dest/"
  count=$((count + 1))
done

echo "installed: zz_new_haven_still_life_tuning + $count gameplay datapacks -> $dest"
