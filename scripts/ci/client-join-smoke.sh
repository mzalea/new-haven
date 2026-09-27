#!/usr/bin/env bash
# client-join-smoke.sh — end-to-end client<->server join verification.
#
# Proves the published client modpack can actually load and JOIN a server running
# the current mod set — i.e. catches the client/server mod-mismatch class (the
# "couldn't join" bug) that no build/gametest/datapack check covers.
#
# HOW: spin an OFFLINE ephemeral server from the beta mod set (server/beta/compose.yml),
# then drive an offline client from an isolated Prism runtime (Xvfb), and
# assert the player stays connected through a dwell window. The server is torn down
# after; its /data (mods + flat world) is cached between runs so re-runs don't
# re-download the ~100-mod set.
#
# Why beta and not prod: beta is the CI-enforced mirror of the prod mod set
# (scripts/ci/check-compose-mirror.py), it carries no discord-bot service to boot by
# accident, and the New-Haven-Beta Prism instance already points at that pack. When
# this runs to gate a prod promotion, beta has already deployed the same source tree, so
# the client/server pair under test IS the mod set being promoted.
#
# Offline-mode note: beta/prod are online-mode and reject offline clients, so we join
# an ephemeral MIRROR of the mod set (ONLINE_MODE=false) rather than the live endpoint.
# This verifies the FML mod-list handshake / registry sync, not Microsoft auth.
#
# Prereqs (present on the nh-beta runner / Arcturus): docker, an installed Prism runtime, the
# New-Haven-Beta Prism instance, xvfb-run, a GL stack, python3, and a filesystem
# that supports copy-on-write reflinks. Custom jars must be built (mods/*/build/libs)
# before this runs — the deploy workflow builds them.
#
# Usage: scripts/ci/client-join-smoke.sh
# Env overrides: PRISM_INSTANCE (default New-Haven-Beta), PRISM_ROOT,
#   GAME_PORT, RCON_PORT, DWELL_SECONDS, BOOT_TIMEOUT, JOIN_TIMEOUT, CLJOIN_CACHE,
#   CLJOIN_FRESH (set to wipe the cached server /data),
#   NH_EXPECTED_PACK_SHA256 (REQUIRED sha256 of verified beta pack.toml).
# No Prism GUI/account files are used: its --offline CLI still needs an account
# dialog. cljoin-launch.py runs packwiz and the cached NeoForge entry point directly.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
CHECKS="$REPO_ROOT/scripts/ci/cljoin-checks.py"
BETA_COMPOSE="$REPO_ROOT/server/beta/compose.yml"
PROJECT="nh-cljoin-smoke"
CONTAINER="nh-cljoin-smoke"

GAME_PORT="${GAME_PORT:-25599}"
RCON_PORT="${RCON_PORT:-25699}"
RCON_PW="smoketest"
PLAYER="SmokeBot"
DWELL_SECONDS="${DWELL_SECONDS:-10}"
BOOT_TIMEOUT="${BOOT_TIMEOUT:-360}"   # first run: Modrinth pull (~100 mods) + mod load; cached after
JOIN_TIMEOUT="${JOIN_TIMEOUT:-420}"   # packwiz update + client mod load + SOFTWARE-GL render + connect

PRISM_INSTANCE="${PRISM_INSTANCE:-New-Haven-Beta}"
PRISM_ROOT="${PRISM_ROOT:-$HOME/.local/share/PrismLauncher}"
PRISM_INSTANCE_DIR="$PRISM_ROOT/instances/$PRISM_INSTANCE"

log() { printf '\n[cljoin] %s\n' "$*"; }
fail() { printf '\n[cljoin] FAIL: %s\n' "$*" >&2; exit 1; }

[[ "$PRISM_INSTANCE" =~ ^[A-Za-z0-9_-]+$ ]] || fail "invalid Prism instance ID"

# The project, container, and ports are intentionally stable, so serialize manual
# runs as well as workflow runs. flock releases the lock even after an abrupt exit.
command -v flock >/dev/null || fail "flock not found"
LOCK_ROOT="${XDG_RUNTIME_DIR:-$HOME/.cache}"
mkdir -p "$LOCK_ROOT"
exec 9>>"$LOCK_ROOT/nh-cljoin-smoke.lock"
flock -n 9 || fail "another client-join smoke is already running"

# Persistent server /data (mods + flat world) so re-runs skip the ~100-mod download;
# itzg diff-syncs it to the current mod set on each boot. Set CLJOIN_FRESH=1 to wipe.
CACHE_DIR="${CLJOIN_CACHE:-$HOME/.cache/nh-cljoin}"
DATA_DIR="$CACHE_DIR/server-data"
[[ -n "${CLJOIN_FRESH:-}" ]] && rm -rf "$DATA_DIR"
mkdir -p "$DATA_DIR"

WORK="$(mktemp -d "${TMPDIR:-/tmp}/nh-cljoin.XXXXXX")"

DC=(env RCON_PASSWORD="$RCON_PW" docker compose --env-file /dev/null -p "$PROJECT"
    -f "$WORK/compose.yml" -f "$WORK/override.yml"
    --project-directory "$REPO_ROOT/server/beta")

CLIENT_PGID=""
PRISM_APPDIR=""
PRISM_CLONE_PARENT=""
SERVER_CREATED=0
cleanup() {
  local code=$?
  local cleanup_failed=0
  log "tearing down"
  # Kill the entire client process group (timeout -> Xvfb -> Python -> MC JVM).
  if [[ -n "$CLIENT_PGID" ]]; then
    kill -TERM -"$CLIENT_PGID" 2>/dev/null || true
    sleep 2
    kill -KILL -"$CLIENT_PGID" 2>/dev/null || true
  fi
  if [[ "$SERVER_CREATED" == 1 ]] && ! "${DC[@]}" down -v --remove-orphans >/dev/null; then
    printf '[cljoin] cleanup failed: could not tear down the smoke compose project\n' >&2
    cleanup_failed=1
  fi
  if ! rm -rf "$WORK"; then
    printf '[cljoin] cleanup failed: could not remove %s\n' "$WORK" >&2
    cleanup_failed=1
  fi
  if [[ -n "$PRISM_CLONE_PARENT" ]] && ! rm -rf "$PRISM_CLONE_PARENT"; then
    printf '[cljoin] cleanup failed: could not remove %s\n' "$PRISM_CLONE_PARENT" >&2
    cleanup_failed=1
  fi
  if (( code == 0 && cleanup_failed )); then
    code=1
  fi
  exit "$code"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

command -v docker   >/dev/null || fail "docker not found"
command -v xvfb-run >/dev/null || fail "xvfb-run not found"
command -v glxinfo  >/dev/null || fail "glxinfo not found (mesa-utils)"
[[ -f "$BETA_COMPOSE" ]]     || fail "beta compose not found at $BETA_COMPOSE"
[[ -d "$PRISM_INSTANCE_DIR" ]] || fail "Prism instance '$PRISM_INSTANCE' not found at $PRISM_INSTANCE_DIR (is this the nh-beta runner?)"
[[ ! -d "$PRISM_INSTANCE_DIR/patches" ]] || fail "custom Prism component patches are not supported by this smoke adapter"
if [[ ! "${NH_EXPECTED_PACK_SHA256:-}" =~ ^[0-9a-f]{64}$ ]]; then
  fail "NH_EXPECTED_PACK_SHA256 must be the verified beta pack SHA-256"
fi

# The client must never render onto the real desktop (see the software-GL note
# below cljoin-launch invocation): its own private Xvfb display plus forced
# software GL is what actually isolates it from a live interactive session, not
# whether a client happens to be running. Prove that surface works *before*
# booting anything, using the exact env the real client launch uses, so a host
# where Xvfb or Mesa's llvmpipe renderer is missing/broken fails closed instead
# of silently surfacing a window (or nothing) on the real screen.
log "verifying the isolated software-GL surface"
GLINFO="$(env -u WAYLAND_DISPLAY -u DISPLAY \
  xvfb-run -a -s "-screen 0 64x64x24" \
  env __GLX_VENDOR_LIBRARY_NAME=mesa LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe \
  glxinfo -B 2>/dev/null)" || fail "isolated software-GL surface unavailable (glxinfo failed under Xvfb)"
grep -qi "llvmpipe" <<<"$GLINFO" \
  || fail "isolated display did not render with software GL; refusing (a real GPU/display could be exposed to the client)"

# ---------------------------------------------------------------------------
# 1. Generate the ephemeral compose: reuse the beta mod set verbatim, but rewrite
#    the container name, ports (throwaway loopback) and world-data mount (throwaway
#    dir) so it can never collide with or corrupt the running beta server.
# ---------------------------------------------------------------------------
log "generating ephemeral compose from beta mod set"
python3 "$REPO_ROOT/scripts/ci/cljoin-compose.py" \
  "$BETA_COMPOSE" "$DATA_DIR" "$GAME_PORT" "$RCON_PORT" \
  "$REPO_ROOT/server/beta" "$WORK/compose.yml"

# Env overrides merge by key (override wins) — safe for the environment map. Also cap
# memory + CPU so the ephemeral server stays light enough to run alongside a live game.
cat > "$WORK/override.yml" <<YAML
services:
  minecraft:
    # Never auto-restart: the beta compose sets restart: unless-stopped, which on a
    # crash or a runner reboot would resurrect this throwaway server behind cleanup.
    restart: "no"
    mem_limit: 5g
    cpus: 4.0
    environment:
      ONLINE_MODE: "false"
      ENABLE_WHITELIST: "false"
      ENFORCE_WHITELIST: "false"
      OVERRIDE_SERVER_PROPERTIES: "true"
      LEVEL_TYPE: "minecraft:flat"
      GENERATE_STRUCTURES: "false"
      DATAPACKS: ""
      SPAWN_PROTECTION: "0"
      DIFFICULTY: "peaceful"
      MAX_TICK_TIME: "-1"
      MEMORY: "4G"
      MOTD: "NH client-join smoke"
      ENABLE_RCON: "true"
      RCON_PASSWORD: "$RCON_PW"
YAML

"${DC[@]}" config >/dev/null || fail "generated compose is invalid"

# ---------------------------------------------------------------------------
# 2. Boot the ephemeral server; wait until RCON answers (server is join-ready).
#    Only the minecraft service — never any sidecar the compose might define.
# ---------------------------------------------------------------------------
log "booting ephemeral offline server (mods loading, up to ${BOOT_TIMEOUT}s)"
SERVER_CREATED=1
"${DC[@]}" up -d minecraft

rcon() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null; }

deadline=$(( SECONDS + BOOT_TIMEOUT ))
until rcon list >/dev/null 2>&1; do
  (( SECONDS >= deadline )) && { "${DC[@]}" logs --tail 60 minecraft || true; fail "server did not become RCON-ready in ${BOOT_TIMEOUT}s"; }
  sleep 3
done
log "server is up: $(rcon list)"

# ---------------------------------------------------------------------------
# 3. Launch the headless client (offline identity, auto-join) under Xvfb.
#    The adapter runs packwiz explicitly. This exercises pack updating and the
#    actual modded game, without the GUI's account dialog or account credentials.
# ---------------------------------------------------------------------------
# Every copied file is a copy-on-write reflink: the clone starts warm without
# duplicating gigabytes. Pack updates and ForgeWrapper installation use only the
# clone; cljoin-launch.py rejects symlinks escaping it before any client writes.
#
# Reflinks are intra-filesystem. Creating the clone under PRISM_ROOT guarantees the
# same filesystem even when PRISM_ROOT itself is a mount point.
PRISM_CLONE_PARENT="$(mktemp -d "$PRISM_ROOT/.nh-cljoin-prism.XXXXXX")"
PRISM_APPDIR="$PRISM_CLONE_PARENT/prism"
mkdir -p "$PRISM_APPDIR/instances/$PRISM_INSTANCE/.minecraft"
# Allowlist runtime inputs: never copy account files, launcher settings, logs,
# screenshots, saves, or arbitrary files from the desktop profile.
for name in libraries assets meta java; do
  cp -a --reflink=always "$PRISM_ROOT/$name" "$PRISM_APPDIR/$name" \
    || fail "could not reflink Prism runtime '$name' into the isolated root"
done
CLIENT_INSTANCE_DIR="$PRISM_APPDIR/instances/$PRISM_INSTANCE"
cp -a --reflink=always "$PRISM_INSTANCE_DIR/mmc-pack.json" "$CLIENT_INSTANCE_DIR/"
for name in mods config defaultconfigs resourcepacks shaderpacks packwiz.json packwiz-installer-bootstrap.jar packwiz-installer.jar; do
  if [[ -e "$PRISM_INSTANCE_DIR/.minecraft/$name" ]]; then
    cp -a --reflink=always "$PRISM_INSTANCE_DIR/.minecraft/$name" "$CLIENT_INSTANCE_DIR/.minecraft/" \
      || fail "could not clone client input '$name'"
  fi
done
touch "$PRISM_APPDIR/.newhaven-smoke-clone"
CLIENT_LOG="$CLIENT_INSTANCE_DIR/.minecraft/logs/latest.log"
LAUNCH_LOG="$WORK/client-launch.log"
PACKWIZ_JSON="$CLIENT_INSTANCE_DIR/.minecraft/packwiz.json"

log "launching headless client from Prism runtime -> 127.0.0.1:$GAME_PORT (offline: $PLAYER)"
# Keep rendering offscreen on Wayland + NVIDIA: xvfb-run gives a virtual X display; drop
# WAYLAND_DISPLAY so nothing attaches to the real Wayland session; and
# we FORCE Mesa/llvmpipe software GL. NVIDIA's GLX (even on Xvfb) surfaces the window on
# the real screen — software GL renders into Xvfb's in-RAM framebuffer instead, so no
# window ever appears. Slower, but a short join check needs no frames.
# setsid -> own process group, so cleanup can kill the WHOLE tree (timeout, xvfb-run,
# Xvfb, Python and the JVM that replaces it). No GUI launcher detaches the JVM.
setsid bash -c '
  exec timeout "$1" \
    nice -n 19 \
    env -u WAYLAND_DISPLAY -u DISPLAY \
        __GLX_VENDOR_LIBRARY_NAME=mesa LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe \
    xvfb-run -a -s "-screen 0 1280x720x24" \
    python3 "$2" "$3" "$4" "$5" "$6"
' _ "$((JOIN_TIMEOUT + DWELL_SECONDS + 30))" "$REPO_ROOT/scripts/ci/cljoin-launch.py" \
    "$PRISM_APPDIR" "$PRISM_INSTANCE" "$GAME_PORT" "$NH_EXPECTED_PACK_SHA256" \
    >"$LAUNCH_LOG" 2>&1 &
CLIENT_PGID=$!

# ---------------------------------------------------------------------------
# 4. Success = the server sees PLAYER join, and PLAYER is still online after the
#    dwell window. The server list is authoritative; the client log is diagnostics.
# ---------------------------------------------------------------------------
# Exact-name match: the server `list` reply is parsed and PLAYER must appear as a
# whole name, so a partial-name client can't be mistaken for our join.
player_present() { rcon list 2>/dev/null | python3 "$CHECKS" player-online "$PLAYER"; }

joined=0
deadline=$(( SECONDS + JOIN_TIMEOUT ))
until (( joined )); do
  if player_present; then joined=1; break; fi
  if ! kill -0 "$CLIENT_PGID" 2>/dev/null; then
    tail -60 "$LAUNCH_LOG" >&2
    grep -iE "Incompatible|Connection Closed|Disconnected|missing|failed to connect" "$CLIENT_LOG" 2>/dev/null | tail -20 || true
    fail "client exited before joining (see client log above)"
  fi
  (( SECONDS >= deadline )) && { tail -60 "$LAUNCH_LOG" >&2; grep -iE "Connecting to|Incompatible|Disconnected|error" "$CLIENT_LOG" 2>/dev/null | tail -20 || true; fail "client did not join within ${JOIN_TIMEOUT}s"; }
  sleep 3
done
log "client joined: $(rcon list)"

# ---------------------------------------------------------------------------
# 5. Identity: packwiz-installer records the sha256 of the pack.toml it applied in
#    packwiz.json. The deploy workflow supplies the verified beta hash, making this an
#    exact comparison; manual runs must supply the expected hash too.
# ---------------------------------------------------------------------------
[[ -f "$PACKWIZ_JSON" ]] || fail "clone has no packwiz.json — packwiz-installer never ran on this instance"
python3 "$CHECKS" pack-applied "$PACKWIZ_JSON" "${NH_EXPECTED_PACK_SHA256:-}" \
  || fail "cloned instance did not apply the required client pack"

log "holding for ${DWELL_SECONDS}s to confirm a stable session"
sleep "$DWELL_SECONDS"

player_present || { rcon list || true; fail "player dropped before ${DWELL_SECONDS}s dwell elapsed"; }

log "PASS — $PLAYER joined and stayed ${DWELL_SECONDS}s on the ${PRISM_INSTANCE} pack"
exit 0
