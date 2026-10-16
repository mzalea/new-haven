#!/usr/bin/env bash
# Capture only repository-managed runtime inputs for the skeleton's stopped-window
# swap. Extend the proven snapshot/restore implementation with explicit worldgen,
# icon, deploy-script and bot-source paths; never capture world or bot state.
# Writers must replace files (rsync without --inplace) to preserve hardlink copies.
set -euo pipefail

NH_PROD_ROOT="${NH_PROD_ROOT:-/opt/new-haven}"
MODE="${1:-snapshot}"

log() { printf '[%s] %s\n' "$(date +%H:%M:%S)" "$*"; }
die() { printf '[%s] FATAL: %s\n' "$(date +%H:%M:%S)" "$*" >&2; exit 1; }

[ -n "$NH_PROD_ROOT" ] || die "NH_PROD_ROOT is empty"
[ -d "$NH_PROD_ROOT" ] || die "NH_PROD_ROOT is not a directory: $NH_PROD_ROOT"
case "$NH_PROD_ROOT" in
  /|/root|/home|/usr|/etc|/var) die "refusing to operate on $NH_PROD_ROOT" ;;
esac
ROOT="$(cd "$NH_PROD_ROOT" && pwd)"

# Fixed literal basename. Never built from a variable, so the rm below cannot
# widen into the root itself. backup-prod.py already excludes this name from
# recovery archives, so a snapshot never doubles an archive.
SNAPSHOT_DIR="$ROOT/.newhaven-rollback"
MANIFEST="$SNAPSHOT_DIR/manifest.json"

# The allowlist. Relative to ROOT, explicit, no globs except the per-mod jar dirs
# which are enumerated below from what is actually present.
INPUTS=(
  "mods-vendored"
  "server/config-overrides"
  "pack/datapacks"
  "pack/worldgen"
  "server/server-icon.png"
  "scripts/deploy"
  "server/discord-bot/src"
  "server/discord-bot/Dockerfile"
  "server/discord-bot/package.json"
  "server/discord-bot/package-lock.json"
  "server/discord-bot/tsconfig.json"
  "server/discord-bot/tsconfig.build.json"
  "server/compose.yml"
)

# Any path under here is the world and must never appear in a snapshot.
WORLD_PREFIX="server/data"

collect_inputs() {
  local found=() path mod
  for path in "${INPUTS[@]}"; do
    [ -e "$ROOT/$path" ] && found+=("$path")
  done
  # mods/<mod>/build/libs for whatever the deploy has actually placed. Reading the
  # filesystem rather than mods/manifest.toml keeps this working with no python and
  # no repo checkout on the VPS, and captures a mod that was dropped from the
  # manifest but whose jar is still mounted.
  for mod in "$ROOT"/mods/*/build/libs; do
    [ -d "$mod" ] || continue
    found+=("${mod#"$ROOT"/}")
  done
  [ ${#found[@]} -gt 0 ] || die "no runtime inputs found under $ROOT; refusing to write an empty snapshot"
  printf '%s\n' "${found[@]}"
}

assert_no_world() {
  local path="$1"
  case "$path/" in
    "$WORLD_PREFIX"/*) die "refusing to touch the world tree: $path" ;;
  esac
  case "$path" in
    /*|*..*) die "refusing a non-relative or traversing input path: $path" ;;
  esac
}

do_snapshot() {
  local paths dest parent captured=0
  mapfile -t paths < <(collect_inputs)
  # collect_inputs' die runs in a subshell, so an empty result reaches us as an
  # empty array rather than an exit. Re-assert here.
  [ ${#paths[@]} -gt 0 ] || die "no runtime inputs found under $ROOT; refusing to write an empty snapshot"

  # Replace wholesale. A snapshot that mixes two deploys is worse than none, and a
  # half-written one must never look complete -- build beside, then swap.
  local staging="$SNAPSHOT_DIR.staging"
  rm -rf -- "$staging"
  mkdir -p "$staging"

  for path in "${paths[@]}"; do
    assert_no_world "$path"
    dest="$staging/$path"
    parent="$(dirname "$dest")"
    mkdir -p "$parent"
    if [ -d "$ROOT/$path" ]; then
      cp -al "$ROOT/$path" "$dest" || die "could not hardlink $path into the snapshot"
    else
      cp -l "$ROOT/$path" "$dest" || die "could not hardlink $path into the snapshot"
    fi
    captured=$((captured + 1))
  done

  printf '{\n  "captured_at": "%s",\n  "root": "%s",\n  "inputs": [\n' \
    "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$ROOT" > "$staging/manifest.json.tmp"
  local first=1
  for path in "${paths[@]}"; do
    [ "$first" = 1 ] || printf ',\n' >> "$staging/manifest.json.tmp"
    printf '    "%s"' "$path" >> "$staging/manifest.json.tmp"
    first=0
  done
  printf '\n  ]\n}\n' >> "$staging/manifest.json.tmp"
  mv "$staging/manifest.json.tmp" "$staging/manifest.json"

  rm -rf -- "$SNAPSHOT_DIR"
  mv "$staging" "$SNAPSHOT_DIR"
  log "snapshot captured $captured input(s) into $SNAPSHOT_DIR"
}

do_restore() {
  [ -f "$MANIFEST" ] || die "no snapshot manifest at $MANIFEST; nothing to restore"
  local paths path
  mapfile -t paths < <(sed -n 's/^    "\(.*\)".*/\1/p' "$MANIFEST")
  [ ${#paths[@]} -gt 0 ] || die "snapshot manifest lists no inputs; refusing a no-op restore"

  # Validate the whole set before writing any of it.
  for path in "${paths[@]}"; do
    assert_no_world "$path"
    [ -e "$SNAPSHOT_DIR/$path" ] || die "snapshot is incomplete: $path is missing"
  done

  for path in "${paths[@]}"; do
    if [ -d "$SNAPSHOT_DIR/$path" ]; then
      mkdir -p "$ROOT/$path"
      # -c, not the size+mtime quick check: hardlinked snapshot entries carry the
      # ORIGINAL mtimes, so a same-size revert could be skipped as "unchanged".
      rsync -rlc --delete "$SNAPSHOT_DIR/$path/" "$ROOT/$path/" \
        || die "could not restore $path"
    else
      # A file the deploy never replaced still shares the snapshot's inode, and
      # `cp` refuses to copy a file onto itself. That is the common case, not an
      # error -- the bytes are already the ones we want.
      local kept_ino live_ino
      kept_ino="$(stat -c %i "$SNAPSHOT_DIR/$path")"
      live_ino="$(stat -c %i "$ROOT/$path" 2>/dev/null || echo none)"
      if [ "$kept_ino" = "$live_ino" ]; then
        log "unchanged $path (still the captured inode)"
        continue
      fi
      # Copy beside and rename, so the live path gets a NEW inode. Writing in place
      # would write through an inode the snapshot may still share.
      cp -f "$SNAPSHOT_DIR/$path" "$ROOT/$path.nh-restore.tmp" \
        && mv -f "$ROOT/$path.nh-restore.tmp" "$ROOT/$path" \
        || die "could not restore $path"
    fi
    log "restored $path"
  done
  log "restore complete; $ROOT now holds the captured inputs"
}

do_verify() {
  [ -f "$MANIFEST" ] || die "no snapshot manifest at $MANIFEST"
  local paths path
  mapfile -t paths < <(sed -n 's/^    "\(.*\)".*/\1/p' "$MANIFEST")
  [ ${#paths[@]} -gt 0 ] || die "snapshot manifest lists no inputs"
  for path in "${paths[@]}"; do
    assert_no_world "$path"
    [ -e "$SNAPSHOT_DIR/$path" ] || die "snapshot is incomplete: $path is missing"
  done
  # Independent of the manifest: nothing anywhere under the snapshot may be the world.
  if [ -e "$SNAPSHOT_DIR/$WORLD_PREFIX" ]; then
    die "snapshot contains the world tree at $WORLD_PREFIX; refusing to call it valid"
  fi
  sed -n 's/^  "captured_at": "\(.*\)".*/captured_at: \1/p' "$MANIFEST"
  printf 'inputs:      %s\n' "${#paths[@]}"
  # du counts a shared inode once, so this is what the snapshot would cost if the
  # live tree vanished -- not what it adds today, which is close to nothing.
  printf 'content:     %s (hardlinked; shares blocks with the live tree)\n' \
    "$(du -sh "$SNAPSHOT_DIR" 2>/dev/null | cut -f1)"
  printf '%s\n' "${paths[@]}" | sed 's/^/  - /'
}

case "$MODE" in
  snapshot) do_snapshot ;;
  restore)  do_restore ;;
  verify)   do_verify ;;
  *) die "usage: $0 snapshot|restore|verify" ;;
esac
