#!/usr/bin/env bash
# Mirror the lane's mods out of the pack, then regenerate the catalog + ingredient view.
#
# Source of truth is the pack's mod folder (server/data/mods, pipeline-owned — we only
# read/copy from it, never edit). table/modset.txt says which mods belong to this lane
# (matched by name substring, version-agnostic).
#
#   table/scripts/sync_mods.sh           refresh: mirror mods + rebuild the whole catalog
#   table/scripts/sync_mods.sh --check   report only: is the catalog current? (no changes)
#
# Each refresh records a manifest (catalog/.manifest) of exactly which jars it built
# from. --check re-derives what the manifest *should* be and tells you FRESH or STALE,
# so a changing mod set never silently rots the table — you can always glance and know.
#
# server/data/mods is gitignored runtime data, so it only exists in the main working
# tree. When this script runs from a lane worktree, it falls back to the main tree's
# copy (still read-only). Override with NEW_HAVEN_MODS_DIR if the pack lives elsewhere.
set -euo pipefail

REPO="$(cd "$(dirname "$0")/../.." && pwd)"
SRC="${NEW_HAVEN_MODS_DIR:-$REPO/server/data/mods}"
[ -d "$SRC" ] || SRC="$HOME/projects/new-haven/server/data/mods"
DST="$REPO/table/mods"
MODSET="$REPO/table/modset.txt"
MANIFEST="$REPO/table/catalog/.manifest"

CHECK=0
[ "${1:-}" = "--check" ] && CHECK=1

[ -d "$SRC" ] || { echo "source mods dir not found: $SRC" >&2; exit 1; }

# Read allowlist substrings (strip comments/blanks).
mapfile -t PATTERNS < <(sed -e 's/#.*//' -e 's/[[:space:]]*$//' "$MODSET" | grep -v '^[[:space:]]*$')
[ "${#PATTERNS[@]}" -gt 0 ] || { echo "no patterns in $MODSET" >&2; exit 1; }

# Desired set: every SRC jar whose filename contains an allowlist substring.
# Manifest lines are "basename<TAB>size" so a version bump or rebuilt jar shows up.
desired=()
manifest_lines=()
for jar in "$SRC"/*.jar; do
  base="$(basename "$jar")"
  for p in "${PATTERNS[@]}"; do
    if [[ "$base" == *"$p"* ]]; then
      desired+=("$base")
      manifest_lines+=("$base"$'\t'"$(stat -c%s "$jar")")
      break
    fi
  done
done
current_manifest="$(printf '%s\n' "${manifest_lines[@]:-}" | sort)"

# --- check mode: compare, report, exit without changing anything ---
if [ "$CHECK" -eq 1 ]; then
  if [ ! -f "$MANIFEST" ]; then
    echo "STALE: no manifest — catalog has never been built. Run: table/scripts/sync_mods.sh"
    exit 1
  fi
  built_manifest="$(grep -v '^#' "$MANIFEST" | sort)"
  built_when="$(grep -m1 '^# generated:' "$MANIFEST" | sed 's/^# generated: //')"
  if [ "$current_manifest" = "$built_manifest" ]; then
    echo "FRESH: catalog matches the current mod set (built ${built_when:-unknown})."
    exit 0
  fi
  echo "STALE: mod set has changed since the catalog was built (${built_when:-unknown})."
  echo "  gone from catalog:"; comm -23 <(echo "$built_manifest") <(echo "$current_manifest") | sed 's/^/    - /' | sed 's/\t/  /'
  echo "  new / changed:";     comm -13 <(echo "$built_manifest") <(echo "$current_manifest") | sed 's/^/    + /' | sed 's/\t/  /'
  echo "  refresh with: table/scripts/sync_mods.sh"
  exit 1
fi

# --- refresh mode ---
mkdir -p "$DST"

# Remove jars in DST that are no longer desired (mod left the pack / allowlist).
removed=0
for jar in "$DST"/*.jar; do
  [ -e "$jar" ] || continue
  base="$(basename "$jar")"
  keep=0
  for d in "${desired[@]:-}"; do [ "$base" = "$d" ] && keep=1 && break; done
  if [ "$keep" -eq 0 ]; then rm -f "$jar"; echo "  - removed $base"; removed=$((removed+1)); fi
done

# Add desired jars not already present.
added=0
for base in "${desired[@]:-}"; do
  if [ ! -e "$DST/$base" ]; then cp "$SRC/$base" "$DST/$base"; echo "  + added $base"; added=$((added+1)); fi
done

echo "sync: ${#desired[@]} lane mods (+$added / -$removed changed)"
echo "--- scraping items ---"
python3 "$REPO/table/scripts/scrape_items.py"
echo "--- classifying ingredients ---"
python3 "$REPO/table/scripts/classify_ingredients.py"

# Record what we built from, so --check can detect drift later.
{ echo "# generated: $(date '+%Y-%m-%d %H:%M:%S')"; echo "$current_manifest"; } > "$MANIFEST"
echo "manifest written → catalog/.manifest ($(printf '%s\n' "$current_manifest" | grep -c .) jars)"
