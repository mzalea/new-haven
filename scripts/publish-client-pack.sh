#!/usr/bin/env bash
# Publish the generated client packwiz tree to the public new-haven-pack repo,
# served at https://pack.mzalea.com/. Players' launchers sync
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
#   2. applies pack/version.toml to pack.toml so the published client advertises
#      the repo-tracked pack version.
#   3. rsyncs that tree into the new-haven-pack repo (root for prod, beta/ for beta),
#      preserving dest-only files (.git, CNAME, its own .gitignore, New-Haven.zip)
#      and dropping *.mrpack (one-shot import, not the auto-updating path).
#   4. refreshes the prod New-Haven.zip import shell in-place with a Mac-safe
#      quoted packwiz pre-launch command, only replacing it if the bytes changed.
#   5. Commits + pushes only if the pack repo has a diff. Pages redeploys in ~1 min.
#
# PACK_REPO (new-haven-pack) is the AUTHORITATIVE pack source; client/modpack* are
# pure intermediates seeded from it and gitignored in this repo.
#
# Channel routing:
#   prod  reads server/compose.yml       -> seeds from PACK_REPO root,  syncs to PACK_REPO root (pack.mzalea.com)
#   beta  reads server/beta/compose.yml  -> seeds from PACK_REPO/beta/, syncs to PACK_REPO/beta/ (pack.mzalea.com/beta)
#
# The public repo is expected at ../new-haven-pack; override with PACK_REPO=/path.
# Clone the pack repository once beside this checkout, or set PACK_REPO.
#
# Usage:  scripts/publish-client-pack.sh [--channel prod|beta] [--no-gen] [--dry-run]
#         --channel prod|beta  which server compose + which pack subdirectory (default: prod)
#         --no-gen             skip re-generation; publish the current modpack tree as-is
#         --dry-run            rsync + git diff but do NOT commit or push
#         NH_PUBLISH_STAGE_SHA write an immutable staged tree instead of the live channel
set -euo pipefail

SCRIPT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="${NH_SOURCE_REPO:-$SCRIPT_ROOT}"
PACK_REPO="${PACK_REPO:-$REPO/../new-haven-pack}"
PACK_VERSION_FILE="$REPO/pack/version.toml"

write_publish_marker() {
  local marker_path="$DEST/status.json"
  local workflow_url=""
  local cmd=(
    python3 "$SCRIPT_ROOT/scripts/deploy/write-status-marker.py"
    --kind client_publish
    --channel "$CHANNEL"
    --output "$marker_path"
    --repo "$REPO"
    --version "$PACK_VERSION"
    --source-sha "${NH_SOURCE_SHA:-}"
    --source-kind "${NH_SOURCE_KIND:-local}"
    --pack-toml "$DEST/pack.toml"
  )
  if [[ -n "${NH_WORKFLOW_RUN_ID:-}" && -n "${GITHUB_SERVER_URL:-}" && -n "${GITHUB_REPOSITORY:-}" ]]; then
    workflow_url="${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${NH_WORKFLOW_RUN_ID}"
  elif [[ -n "${NH_WORKFLOW_URL:-}" ]]; then
    workflow_url="$NH_WORKFLOW_URL"
  fi

  if [[ -n "${NH_SOURCE_DIRTY:-}" ]]; then
    cmd+=(--source-dirty "$NH_SOURCE_DIRTY")
  fi
  if [[ -n "${NH_WORKFLOW_RUN_ID:-}" ]]; then
    cmd+=(--workflow-run-id "$NH_WORKFLOW_RUN_ID")
  fi
  if [[ -n "$workflow_url" ]]; then
    cmd+=(--workflow-url "$workflow_url")
  fi

  "${cmd[@]}"
}

read_pack_version() {
  if [[ ! -f "$PACK_VERSION_FILE" ]]; then
    echo "ERROR: pack version tracker missing: $PACK_VERSION_FILE" >&2
    exit 1
  fi

  local version
  version=$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$PACK_VERSION_FILE")
  if [[ -z "$version" ]]; then
    echo "ERROR: no version = \"...\" entry in $PACK_VERSION_FILE" >&2
    exit 1
  fi
  printf '%s\n' "$version"
}

apply_pack_version() {
  local pack_dir="$1" version="$2" pack_toml tmp
  pack_toml="$pack_dir/pack.toml"
  tmp="$pack_toml.tmp"

  if [[ ! -f "$pack_toml" ]]; then
    echo "ERROR: pack.toml missing from generated pack: $pack_toml" >&2
    exit 1
  fi

  awk -v version="$version" '
    /^[[:space:]]*version[[:space:]]*=/ && !done {
      print "version = \"" version "\""
      done = 1
      next
    }
    { print }
    END { if (!done) exit 42 }
  ' "$pack_toml" > "$tmp" || {
    rm -f "$tmp"
    echo "ERROR: could not update version in $pack_toml" >&2
    exit 1
  }
  mv "$tmp" "$pack_toml"
}

refresh_prod_import_zip() {
  local dest="$1" zip_path tmp root next
  zip_path="$dest/New-Haven.zip"

  if [[ ! -f "$zip_path" ]]; then
    echo "ERROR: prod import zip missing: $zip_path" >&2
    echo "  New-Haven.zip is destination-only, but prod publishing expects it to exist so the Mac-safe pre-launch command can be enforced." >&2
    exit 1
  fi

  tmp=$(mktemp -d)
  root="$tmp/New-Haven"
  next="$tmp/New-Haven.zip"
  unzip -q "$zip_path" -d "$tmp"

  if [[ ! -f "$root/.minecraft/packwiz-installer-bootstrap.jar" ]]; then
    echo "ERROR: $zip_path is missing New-Haven/.minecraft/packwiz-installer-bootstrap.jar" >&2
    rm -rf "$tmp"
    exit 1
  fi
  if [[ ! -f "$root/mmc-pack.json" ]]; then
    echo "ERROR: $zip_path is missing New-Haven/mmc-pack.json" >&2
    rm -rf "$tmp"
    exit 1
  fi
  if [[ ! -f "$root/newhaven.png" ]]; then
    echo "ERROR: $zip_path is missing New-Haven/newhaven.png" >&2
    rm -rf "$tmp"
    exit 1
  fi

  # instance.cfg is a QSettings INI (PrismLauncher/PrismLauncher#1134). A value with
  # spaces AND quotes must be wrapped in OUTER quotes with the inner quotes backslash-
  # escaped (\"), or QSettings strips the quotes and COLLAPSES the adjacent spaces —
  # yielding `.../java-jar` / `bootstrap.jarhttps://...` and an execve failure on macOS
  # (where $INST_JAVA / $INST_MC_DIR contain "Library/Application Support/"). The
  # PreLaunchCommand below is written in that canonical form; QSettings parses it back to
  #   "$INST_JAVA" -jar "$INST_MC_DIR/packwiz-installer-bootstrap.jar" -g -s client https://pack.mzalea.com/pack.toml
  # (verified against Qt 6.11.1 QSettings). Do NOT drop the outer quotes or the backslashes.
  # -g (--no-gui): a pre-launch sync must never open an AWT window — without it
  # packwiz-installer-bootstrap dies with "Can't connect to X11 window server"
  # on any headless/Wayland/no-DISPLAY launch. -s client applies the client side
  # only. This matches the invocation the client-join smoke verifies headless
  # (scripts/ci/cljoin-launch.py).
  cat > "$root/instance.cfg" <<'CFG'
[General]
ConfigVersion=1.2
InstanceType=OneSix
name=New Haven
iconKey=newhaven
OverrideCommands=true
PreLaunchCommand="\"$INST_JAVA\" -jar \"$INST_MC_DIR/packwiz-installer-bootstrap.jar\" -g -s client https://pack.mzalea.com/pack.toml"
OverrideMemory=true
MinMemAlloc=2048
MaxMemAlloc=8192
CFG

  chmod -R u+rwX,go+rX "$root"
  find "$root" -exec touch -h -t 202001010000 {} +
  (
    cd "$tmp"
    zip -X -q "$next" \
      New-Haven/ \
      New-Haven/instance.cfg \
      New-Haven/newhaven.png \
      New-Haven/mmc-pack.json \
      New-Haven/.minecraft/ \
      New-Haven/.minecraft/packwiz-installer-bootstrap.jar
  )

  if cmp -s "$next" "$zip_path"; then
    echo "  New-Haven.zip already Mac-safe"
  else
    cp "$next" "$zip_path"
    echo "  refreshed New-Haven.zip with quoted Mac-safe pre-launch command"
  fi
  rm -rf "$tmp"
}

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
    LIVE_DEST="$PACK_REPO"
    ;;
  beta)
    SRC="$REPO/client/modpack-beta"
    LIVE_DEST="$PACK_REPO/beta"
    ;;
  *)
    echo "ERROR: unknown channel '$CHANNEL'. Use prod or beta." >&2; exit 1 ;;
esac

DEST="$LIVE_DEST"
if [[ -n "${NH_PUBLISH_STAGE_SHA:-}" ]]; then
  if [[ ! "$NH_PUBLISH_STAGE_SHA" =~ ^[0-9a-f]{40}$ ]]; then
    echo "ERROR: NH_PUBLISH_STAGE_SHA must be a full lowercase Git SHA" >&2
    exit 1
  fi
  DEST="$PACK_REPO/handoff/$CHANNEL/$NH_PUBLISH_STAGE_SHA"
  mkdir -p "$DEST"
fi

echo "== channel: $CHANNEL | src: $SRC | dest: $DEST =="
PACK_VERSION="$(read_pack_version)"
echo "== pack version: $PACK_VERSION =="

if [[ ! -d "$PACK_REPO/.git" ]]; then
  echo "ERROR: $PACK_REPO is not a git checkout of new-haven-pack." >&2
  echo "  Clone new-haven-pack there first, or set PACK_REPO to its checkout." >&2
  exit 1
fi

if [[ -n "${NH_PREPARED_CLIENT:-}" ]]; then
  [[ -f "$NH_PREPARED_CLIENT/pack.toml" && -f "$NH_PREPARED_CLIENT/index.toml" ]] \
    || { echo "ERROR: verified prepared client missing" >&2; exit 1; }
  mkdir -p "$SRC"
  rsync -ac --delete "$NH_PREPARED_CLIENT/" "$SRC/"
  NO_GEN=1
fi

# SEED the local intermediate from PACK_REPO (the authoritative pack) unless we're
# publishing an already-built tree (--no-gen). gen-client-pack.sh requires the
# output dir to pre-exist and updates the pack in place; on a fresh CI checkout the
# gitignored client/modpack* dir is absent, so we recreate it from PACK_REPO here.
# Mirror the rsync-back excludes so destination-only files never enter packwiz's index.
if [[ -z "$NO_GEN" ]]; then
  if [[ -d "$LIVE_DEST" ]]; then
    echo "== seed $SRC from $LIVE_DEST (active channel pack) =="
    mkdir -p "$SRC"
    rsync -a --delete \
      --exclude='.git/' \
      --exclude='CNAME' \
      --exclude='beta/' \
      --exclude='handoff/' \
      --exclude='New-Haven.zip' \
      --exclude='migrate-map.*' \
      --exclude='status.json' \
      "$LIVE_DEST/" "$SRC/"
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

echo "== apply tracked pack version =="
apply_pack_version "$SRC" "$PACK_VERSION"

echo "== sync tree -> $DEST =="
# --delete so removed mods disappear from the pack. Excludes protect dest-only
# files from deletion and keep the source's mods/*.jar-ignoring .gitignore from
# clobbering the pack repo's own (which MUST track the raw jars it serves).
# For beta (DEST=.../beta/), the root-level excludes only matter for prod; they're
# harmless for beta since beta/ doesn't have CNAME/New-Haven.zip/migrate-map.*.
# Prepared archives normalize mtimes, so compare content at every publication hop.
RSYNC_ARGS=(-ac --delete)
if [[ -n "$DRY_RUN" ]]; then
  RSYNC_ARGS+=(-n --itemize-changes)
fi
rsync "${RSYNC_ARGS[@]}" \
  --exclude='.git/' \
  --exclude='CNAME' \
  --exclude='.gitignore' \
  --exclude='beta/' \
  --exclude='*.mrpack' \
  --exclude='New-Haven.zip' \
  --exclude='migrate-map.*' \
  --exclude='status.json' \
  --exclude='handoff/' \
  "$SRC/" "$DEST/"

if [[ -n "$DRY_RUN" ]]; then
  echo "  DRY-RUN: destination, marker, import zip, and git state left untouched"
  exit 0
fi

if [[ "$CHANNEL" == "prod" && -z "${NH_PUBLISH_STAGE_SHA:-}" ]]; then
  echo "== refresh prod import zip =="
  refresh_prod_import_zip "$DEST"
fi

echo "== write publication marker =="
write_publish_marker

echo "== commit + push =="
git -C "$PACK_REPO" add -A
if git -C "$PACK_REPO" diff --cached --quiet; then
  echo "  no changes to publish — $CHANNEL pack already current"
  exit 0
fi
STAMP="$(git -C "$REPO" rev-parse --short HEAD 2>/dev/null || echo local)"
COMMIT_MSG="publish: $CHANNEL client pack @ new-haven $STAMP"
git -C "$PACK_REPO" commit -m "$COMMIT_MSG"
git -C "$PACK_REPO" push
echo "== done: the pack host redeploys; clients auto-sync next launch =="
