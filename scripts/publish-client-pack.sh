#!/usr/bin/env bash
# Publish the generated client packwiz tree to the PUBLIC new-haven-pack repo,
# which GitHub Pages serves at https://pack.mzalea.com/. Players' launchers sync
# against that URL every launch and pull only what changed — so shipping a fix is
# just: bump the server mod set (or a client jar) -> run this -> done.
#
# What it does:
#   1. Regenerates client/modpack/ from server/compose.yml (gen-client-pack.sh).
#   2. rsyncs that tree into a sibling checkout of new-haven-pack, preserving the
#      dest-only files (.git, CNAME, its own .gitignore) and dropping *.mrpack
#      (the mrpack is a one-shot import, not the auto-updating path).
#   3. Commits + pushes. Pages redeploys in ~1 min.
#
# The public repo is expected at ../new-haven-pack; override with PACK_REPO=/path.
# Clone it once:  git clone https://github.com/mzalea/new-haven-pack.git ../new-haven-pack
#
# Usage:  scripts/publish-client-pack.sh            # regenerate, then publish
#         scripts/publish-client-pack.sh --no-gen   # publish current tree as-is
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$REPO/client/modpack"
PACK_REPO="${PACK_REPO:-$REPO/../new-haven-pack}"

if [[ "${1:-}" != "--no-gen" ]]; then
  echo "== regenerate client pack =="
  "$REPO/scripts/gen-client-pack.sh"
fi

if [[ ! -d "$SRC" ]]; then
  echo "ERROR: $SRC missing — run scripts/gen-client-pack.sh first." >&2
  exit 1
fi
if [[ ! -d "$PACK_REPO/.git" ]]; then
  echo "ERROR: $PACK_REPO is not a git checkout of new-haven-pack." >&2
  echo "  git clone https://github.com/mzalea/new-haven-pack.git \"$PACK_REPO\"" >&2
  exit 1
fi

echo "== sync tree -> $PACK_REPO =="
# --delete so removed mods disappear from the pack. Excludes protect dest-only
# files from deletion and keep the source's mods/*.jar-ignoring .gitignore from
# clobbering the pack repo's own (which MUST track the raw jars it serves).
rsync -a --delete \
  --exclude='.git/' \
  --exclude='CNAME' \
  --exclude='.gitignore' \
  --exclude='*.mrpack' \
  --exclude='New-Haven.zip' \
  --exclude='migrate-map.*' \
  "$SRC/" "$PACK_REPO/"

echo "== commit + push =="
git -C "$PACK_REPO" add -A
if git -C "$PACK_REPO" diff --cached --quiet; then
  echo "  no changes to publish — pack already current"
  exit 0
fi
STAMP="$(git -C "$REPO" rev-parse --short HEAD 2>/dev/null || echo local)"
git -C "$PACK_REPO" commit -m "publish: client pack @ new-haven $STAMP"
git -C "$PACK_REPO" push
echo "== done: GitHub Pages redeploys in ~1 min; clients auto-sync next launch =="
