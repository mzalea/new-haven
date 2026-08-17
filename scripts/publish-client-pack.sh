#!/usr/bin/env bash
# Publish the generated client packwiz tree to the PUBLIC new-haven-pack repo,
# which GitHub Pages serves at https://pack.mzalea.com/. Players' launchers sync
# against that URL every launch and pull only what changed — so shipping a fix is
# just: bump the server mod set (or a client jar) -> run this -> done.
#
# What it does:
#   0. SEEDS the local intermediate (client/modpack[-beta]/) from PACK_REPO — the
#      authoritative pack source. gen-client-pack.sh updates an EXISTING pack
#      (preserving pack.toml metadata, bumping mod versions), so the local dir
#      must exist and hold the current pack.  It is gitignored, so on a fresh CI
#      checkout it is ABSENT — this seed step is what makes CI work from clean.
#   1. Regenerates the channel's modpack tree from the matching server compose.yml.
#   2. rsyncs that tree into the new-haven-pack repo (root for prod, beta/ for beta),
#      preserving dest-only files (.git, CNAME, its own .gitignore) and dropping
#      *.mrpack (one-shot import, not the auto-updating path).
#   3. Commits + pushes. Pages redeploys in ~1 min.
#
# PACK_REPO (new-haven-pack) is the AUTHORITATIVE pack source; client/modpack* are
# pure intermediates seeded from it and gitignored in this repo.
#
# Channel routing:
#   prod  reads server/compose.yml       -> seeds from PACK_REPO root,  syncs to PACK_REPO root (pack.mzalea.com)
#   beta  reads server/beta/compose.yml  -> seeds from PACK_REPO/beta/, syncs to PACK_REPO/beta/ (pack.mzalea.com/beta)
#
# The public repo is expected at ../new-haven-pack; override with PACK_REPO=/path.
# Clone it once:  git clone https://github.com/mzalea/new-haven-pack.git ../new-haven-pack
#
# Usage:  scripts/publish-client-pack.sh [--channel prod|beta] [--no-gen] [--dry-run]
#         --channel prod|beta  which server compose + which pack subdirectory (default: prod)
#         --no-gen             skip re-generation; publish the current modpack tree as-is
#         --dry-run            rsync + git diff but do NOT commit or push
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
PACK_REPO="${PACK_REPO:-$REPO/../new-haven-pack}"

CHANNEL="prod"
NO_GEN=""
DRY_RUN=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --channel) CHANNEL="$2"; shift 2 ;;
    --no-gen)  NO_GEN=1; shift ;;
    --dry-run) DRY_RUN=1; shift ;;
    *) echo "Usage: $0 [--channel prod|beta] [--no-gen] [--dry-run]" >&2; exit 1 ;;
  esac
done

case "$CHANNEL" in
  prod)
    SRC="$REPO/client/modpack"
    DEST="$PACK_REPO"
    ;;
  beta)
    SRC="$REPO/client/modpack-beta"
    DEST="$PACK_REPO/beta"
    ;;
  *)
    echo "ERROR: unknown channel '$CHANNEL'. Use prod or beta." >&2; exit 1 ;;
esac

echo "== channel: $CHANNEL | src: $SRC | dest: $DEST =="

if [[ ! -d "$PACK_REPO/.git" ]]; then
  echo "ERROR: $PACK_REPO is not a git checkout of new-haven-pack." >&2
  echo "  git clone https://github.com/mzalea/new-haven-pack.git \"$PACK_REPO\"" >&2
  exit 1
fi

# SEED the local intermediate from PACK_REPO (the authoritative pack) unless we're
# publishing an already-built tree (--no-gen). gen-client-pack.sh requires the
# output dir to pre-exist and updates the pack in place; on a fresh CI checkout the
# gitignored client/modpack* dir is absent, so we recreate it from PACK_REPO here.
# Mirror the rsync-back excludes so the prod seed never drags in beta/, .git/, CNAME.
if [[ -z "$NO_GEN" ]]; then
  if [[ -d "$DEST" ]]; then
    echo "== seed $SRC from $DEST (authoritative pack) =="
    mkdir -p "$SRC"
    rsync -a --delete \
      --exclude='.git/' \
      --exclude='CNAME' \
      --exclude='beta/' \
      --exclude='New-Haven.zip' \
      --exclude='migrate-map.*' \
      "$DEST/" "$SRC/"
  else
    echo "== no existing pack at $DEST — first-ever $CHANNEL channel; starting empty =="
    mkdir -p "$SRC"
  fi

  echo "== regenerate client pack ($CHANNEL) =="
  "$REPO/scripts/gen-client-pack.sh" --channel "$CHANNEL"
fi

if [[ ! -d "$SRC" ]]; then
  echo "ERROR: $SRC missing — run scripts/gen-client-pack.sh --channel $CHANNEL first." >&2
  exit 1
fi
if [[ ! -d "$DEST" ]]; then
  echo "ERROR: destination directory $DEST does not exist in new-haven-pack." >&2
  exit 1
fi

echo "== sync tree -> $DEST =="
# --delete so removed mods disappear from the pack. Excludes protect dest-only
# files from deletion and keep the source's mods/*.jar-ignoring .gitignore from
# clobbering the pack repo's own (which MUST track the raw jars it serves).
# For beta (DEST=.../beta/), the root-level excludes only matter for prod; they're
# harmless for beta since beta/ doesn't have CNAME/New-Haven.zip/migrate-map.*.
rsync -a --delete \
  --exclude='.git/' \
  --exclude='CNAME' \
  --exclude='.gitignore' \
  --exclude='beta/' \
  --exclude='*.mrpack' \
  --exclude='New-Haven.zip' \
  --exclude='migrate-map.*' \
  "$SRC/" "$DEST/"

echo "== commit + push =="
git -C "$PACK_REPO" add -A
if git -C "$PACK_REPO" diff --cached --quiet; then
  echo "  no changes to publish — $CHANNEL pack already current"
  exit 0
fi
STAMP="$(git -C "$REPO" rev-parse --short HEAD 2>/dev/null || echo local)"
COMMIT_MSG="publish: $CHANNEL client pack @ new-haven $STAMP"
if [[ -n "$DRY_RUN" ]]; then
  echo "  DRY-RUN: would commit '$COMMIT_MSG'"
  git -C "$PACK_REPO" diff --cached --stat
  git -C "$PACK_REPO" restore --staged .
  echo "  DRY-RUN: staged changes unstaged — no commit, no push"
  exit 0
fi
git -C "$PACK_REPO" commit -m "$COMMIT_MSG"
git -C "$PACK_REPO" push
echo "== done: GitHub Pages redeploys in ~1 min; clients auto-sync next launch =="
