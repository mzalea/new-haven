#!/usr/bin/env bash
# client-join-smoke.sh — end-to-end client<->server join verification.
#
# Proves the published client modpack can actually load and JOIN a server running
# the current mod set — i.e. catches the client/server mod-mismatch class (the
# "couldn't join" bug) that no build/gametest/datapack check covers.
#
# HOW: spin an OFFLINE ephemeral server from the beta mod set (server/beta/compose.yml),
# then drive a headless Prism launch (offline account, Xvfb) that auto-joins it, and
# assert the player stays connected through a dwell window. The server is torn down
# after; its /data (mods + flat world) is cached between runs so re-runs don't
# re-download the ~100-mod set.
#
# Why beta and not prod: beta is the CI-enforced mirror of the prod mod set
# (scripts/ci/check-compose-mirror.py), it carries no discord-bot service to boot by
# accident, and the New-Haven-Beta Prism instance already points at that pack. When
# this runs to gate a prod promotion, beta has already deployed the same commit, so
# the client/server pair under test IS the mod set being promoted.
#
# Offline-mode note: beta/prod are online-mode and reject offline clients, so we join
# an ephemeral MIRROR of the mod set (ONLINE_MODE=false) rather than the live endpoint.
# This verifies the FML mod-list handshake / registry sync, not Microsoft auth.
#
# Prereqs (present on the nh-beta runner / Arcturus): docker, prismlauncher, the
# New-Haven-Beta Prism instance, xvfb-run, a GL stack, python3, and a filesystem
# that supports copy-on-write reflinks. Custom jars must be built (mods/*/build/libs)
# before this runs — the deploy workflow builds them.
#
# Usage: scripts/ci/client-join-smoke.sh
# Env overrides: PRISM_INSTANCE (default New-Haven-Beta), PRISM_BIN, PRISM_ROOT,
#   GAME_PORT, RCON_PORT, DWELL_SECONDS, BOOT_TIMEOUT, JOIN_TIMEOUT, CLJOIN_CACHE,
#   CLJOIN_FRESH (set to wipe the cached server /data),
#   NH_EXPECTED_PACK_SHA256 (sha256 of the promoted beta pack.toml — when set, the
#   clone must have applied THAT exact pack, not a merely-compatible cache; the deploy
#   workflow sets it from the pack it verified on the beta host).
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
PRISM_BIN="${PRISM_BIN:-$HOME/.local/bin/prismlauncher}"
PRISM_ROOT="${PRISM_ROOT:-$HOME/.local/share/PrismLauncher}"
PRISM_INSTANCE_DIR="$PRISM_ROOT/instances/$PRISM_INSTANCE"

log() { printf '\n[cljoin] %s\n' "$*"; }
fail() { printf '\n[cljoin] FAIL: %s\n' "$*" >&2; exit 1; }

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

DC=(docker compose -p "$PROJECT"
    -f "$WORK/compose.yml" -f "$WORK/override.yml"
    --project-directory "$REPO_ROOT/server/beta")

CLIENT_PGID=""
PRISM_APPDIR=""
PRISM_CLONE_PARENT=""
cleanup() {
  local code=$?
  local cleanup_failed=0
  log "tearing down"
  # Kill the entire client process group (timeout -> xvfb-run -> Xvfb -> Prism -> MC JVM).
  if [[ -n "$CLIENT_PGID" ]]; then
    kill -TERM -"$CLIENT_PGID" 2>/dev/null || true
    sleep 2
    kill -KILL -"$CLIENT_PGID" 2>/dev/null || true
  fi
  # Prism can detach the JVM from its original process group. Match argv entries as
  # fixed strings: PRISM_ROOT is configurable and may contain regex metacharacters.
  if [[ -n "$PRISM_APPDIR" ]]; then
    for cmdline in /proc/[0-9]*/cmdline; do
      [[ -r "$cmdline" ]] || continue
      while IFS= read -r -d '' arg; do
        if [[ "$arg" == *"$PRISM_APPDIR"* ]]; then
          pid="${cmdline#/proc/}"
          pid="${pid%/cmdline}"
          kill -KILL "$pid" 2>/dev/null || true
          break
        fi
      done < "$cmdline" 2>/dev/null || true
    done
  fi
  if ! "${DC[@]}" down -v --remove-orphans >/dev/null; then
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

command -v docker   >/dev/null || fail "docker not found"
command -v xvfb-run >/dev/null || fail "xvfb-run not found"
command -v pgrep    >/dev/null || fail "pgrep not found"
[[ -x "$PRISM_BIN" ]]        || fail "prismlauncher not found at $PRISM_BIN"
[[ -f "$BETA_COMPOSE" ]]     || fail "beta compose not found at $BETA_COMPOSE"
[[ -d "$PRISM_INSTANCE_DIR" ]] || fail "Prism instance '$PRISM_INSTANCE' not found at $PRISM_INSTANCE_DIR (is this the nh-beta runner?)"
if [[ -n "${NH_EXPECTED_PACK_SHA256:-}" && ! "$NH_EXPECTED_PACK_SHA256" =~ ^[0-9a-f]{64}$ ]]; then
  fail "NH_EXPECTED_PACK_SHA256 is not a lowercase sha256 digest"
fi

# This runner shares the desktop. Do not compete with an interactive Minecraft client;
# the workflow can be rerun after the user exits. The smoke client's cloned path does
# not exist yet, so this only matches a pre-existing interactive Prism launch.
if pgrep -u "$(id -u)" -f '/PrismLauncher/instances/[^/]+/natives' >/dev/null; then
  fail "an interactive Minecraft client is running; refusing to disturb the desktop"
fi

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
"${DC[@]}" up -d minecraft

rcon() { docker exec "$CONTAINER" rcon-cli "$@" 2>/dev/null; }

deadline=$(( SECONDS + BOOT_TIMEOUT ))
until rcon list >/dev/null 2>&1; do
  (( SECONDS >= deadline )) && { "${DC[@]}" logs --tail 60 minecraft || true; fail "server did not become RCON-ready in ${BOOT_TIMEOUT}s"; }
  sleep 3
done
log "server is up: $(rcon list)"

# ---------------------------------------------------------------------------
# 3. Launch the headless client (offline account, auto-join) under Xvfb.
#    Prism's PreLaunchCommand runs packwiz-installer, so this exercises the real
#    "fresh launch updates the client" path before connecting.
# ---------------------------------------------------------------------------
# Build a separate real app dir for -d. This is load-bearing: Prism canonicalizes the
# path for its single-instance socket, so an alias can hand the launch to the user's
# visible Prism process. Every copied file is a copy-on-write reflink: the clone
# starts warm without duplicating gigabytes, while logs, pack updates, and game state
# cannot modify the user's real Prism root. Only the selected instance is cloned.
#
# Reflinks are intra-filesystem. Creating the clone under PRISM_ROOT guarantees the
# same filesystem even when PRISM_ROOT itself is a mount point; the copy loop excludes it.
PRISM_CLONE_PARENT="$(mktemp -d "$PRISM_ROOT/.nh-cljoin-prism.XXXXXX")"
PRISM_APPDIR="$PRISM_CLONE_PARENT/prism"
mkdir -p "$PRISM_APPDIR/instances" "$PRISM_APPDIR/logs"
shopt -s dotglob nullglob
for entry in "$PRISM_ROOT"/*; do
  name="$(basename "$entry")"
  case "$name" in
    accounts.json|instances|logs|.nh-cljoin-prism.*|*.lock|*.socket) : ;;
    *) cp -a --reflink=always "$entry" "$PRISM_APPDIR/$name" \
         || fail "could not reflink Prism state '$name' into the isolated root" ;;
  esac
done
shopt -u dotglob nullglob
cp -a --reflink=always "$PRISM_INSTANCE_DIR" "$PRISM_APPDIR/instances/" \
  || fail "could not reflink Prism instance '$PRISM_INSTANCE' into the isolated root"
CLIENT_INSTANCE_DIR="$PRISM_APPDIR/instances/$PRISM_INSTANCE"
CLIENT_LOG="$CLIENT_INSTANCE_DIR/.minecraft/logs/latest.log"
PACKWIZ_JSON="$CLIENT_INSTANCE_DIR/.minecraft/packwiz.json"
mkdir -p "$(dirname "$CLIENT_LOG")"
: > "$CLIENT_LOG"
# Preserve packwiz's file inventory but clear its pack hash. An already-current clone
# would otherwise pass the final identity check even if PreLaunchCommand never ran.
python3 "$CHECKS" reset-pack-hash "$PACKWIZ_JSON" \
  || fail "could not prepare the cloned pack state for an update check"

log "launching headless Prism client -> 127.0.0.1:$GAME_PORT (offline: $PLAYER)"
# Keep rendering offscreen on Wayland + NVIDIA: xvfb-run gives a virtual X display; drop
# WAYLAND_DISPLAY + pin Qt to xcb so nothing attaches to the real Wayland session; and
# we FORCE Mesa/llvmpipe software GL. NVIDIA's GLX (even on Xvfb) surfaces the window on
# the real screen — software GL renders into Xvfb's in-RAM framebuffer instead, so no
# window ever appears. Slower, but a short join check needs no frames. niced to spare a
# live game the CPU.
# setsid -> own process group, so cleanup can kill the WHOLE tree (timeout, xvfb-run,
# Xvfb, Prism, and the detached MC JVM). The JVM gets its launch args from Prism over
# stdin, not argv, so it can't be matched by a --server/quickPlay pattern — a group
# kill is the only reliable way to reap it.
setsid bash -c '
  exec timeout "$1" \
    nice -n 19 \
    env -u WAYLAND_DISPLAY -u DISPLAY \
        QT_QPA_PLATFORM=xcb \
        __GLX_VENDOR_LIBRARY_NAME=mesa LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe \
    xvfb-run -a -s "-screen 0 1280x720x24" \
    "$2" -d "$3" --launch "$4" --offline "$5" --server "127.0.0.1:$6" --alive
' _ "$((JOIN_TIMEOUT + DWELL_SECONDS + 30))" "$PRISM_BIN" "$PRISM_APPDIR" \
    "$PRISM_INSTANCE" "$PLAYER" "$GAME_PORT" &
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
    grep -iE "Incompatible|Connection Closed|Disconnected|missing|failed to connect" "$CLIENT_LOG" 2>/dev/null | tail -20 || true
    fail "client exited before joining (see client log above)"
  fi
  (( SECONDS >= deadline )) && { grep -iE "Connecting to|Incompatible|Disconnected|error" "$CLIENT_LOG" 2>/dev/null | tail -20 || true; fail "client did not join within ${JOIN_TIMEOUT}s"; }
  sleep 3
done
log "client joined: $(rcon list)"

# ---------------------------------------------------------------------------
# 5. Identity: packwiz-installer records the sha256 of the pack.toml it applied in
#    packwiz.json. The deploy workflow supplies the verified beta hash, making this an
#    exact comparison; manual runs without it still prove that packwiz completed.
# ---------------------------------------------------------------------------
[[ -f "$PACKWIZ_JSON" ]] || fail "clone has no packwiz.json — packwiz-installer never ran on this instance"
python3 "$CHECKS" pack-applied "$PACKWIZ_JSON" "${NH_EXPECTED_PACK_SHA256:-}" \
  || fail "cloned instance did not apply the required client pack"

log "holding for ${DWELL_SECONDS}s to confirm a stable session"
sleep "$DWELL_SECONDS"

player_present || { rcon list || true; fail "player dropped before ${DWELL_SECONDS}s dwell elapsed"; }

log "PASS — $PLAYER joined and stayed ${DWELL_SECONDS}s on the ${PRISM_INSTANCE} pack"
exit 0
