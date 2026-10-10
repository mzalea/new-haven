#!/usr/bin/env bash
# Rebuild a tree book. Only what changed is redone.
#
#   update-tree-book.sh                         the prod world copy with the repo's treepack  -> <world copy>/tree-book/
#   update-tree-book.sh <name> <region dir> [treepack src]                                    -> tree-book-<name>/
#
# <region dir> is any folder of r.*.mca files, for example a fresh-generation test world.
# NH_WORKERS (default 3) caps both the tree extraction and the number of browsers.
# NH_WORLD_COPY, NH_REPO, NH_TREEPACK and NH_MOD_CACHE move the inputs (see paths.py).
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORLD="${NH_WORLD_COPY:-$HOME/backups/new-haven-prod/full-region-2026-09-29}"
NAME="${1:-}"; REGION="${2:-$WORLD/region}"; PACK="${3:-${NH_TREEPACK:-${NH_REPO:-$HOME/projects/new-haven}/mods/newhaven-trees/src}}"
OUT="$WORLD/tree-book${NAME:+-$NAME}"
[[ -d "$REGION" ]] || { echo "no region folder at $REGION" >&2; exit 1; }
[[ -d "$PACK/trees" ]] || { echo "$PACK does not look like a treepack src dir" >&2; exit 1; }
mkdir -p "$OUT"
cd "$HERE"
start=$SECONDS
nice -n 19 python3 treeshapes.py "$OUT/shapes.json" --region "$REGION" --pack "$PACK" | tail -3
nice -n 19 python3 treeviewer.py "$OUT/shapes.json" "$OUT/tree-viewer.html" --title "Tree viewer${NAME:+: $NAME}" | tail -1
nice -n 19 python3 treebook.py "$OUT/shapes.json" "$OUT/tree-viewer.html" "$OUT"
echo "done in $((SECONDS - start))s: $OUT/tree-book.pdf"
