#!/usr/bin/env bash
# Generate the packwiz CLIENT modpack (client/modpack/) from the server's mod set.
#
# Why a generator: the client must run the SAME mod versions as the server or it
# can't join. server/compose.yml (MODRINTH_PROJECTS) is the source of truth for the
# both-sided set; we mirror its exact slug:VERSION_ID pins. Client-only render/UI
# mods (Sodium, Iris, JEI, atmosphere) have explicit version pins here too.
# Vendored (CurseForge) + active custom jars are hosted as raw files.
#
# Update flow: change the server mod set -> re-run this -> publish client/modpack/.
#
# Usage:  scripts/gen-client-pack.sh [--channel prod|beta]
#         --channel prod  (default) reads server/compose.yml, writes client/modpack/
#         --channel beta  reads server/beta/compose.yml, writes client/modpack-beta/
#         COMPOSE=/path/to/compose.yml  env override for the compose source
#         PACK=/path/to/output          env override for the output directory
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
PACKWIZ="${PACKWIZ:-$HOME/go/bin/packwiz}"

# --- channel selection ---
CHANNEL="prod"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --channel) CHANNEL="$2"; shift 2 ;;
    *) echo "Usage: $0 [--channel prod|beta]" >&2; exit 1 ;;
  esac
done

case "$CHANNEL" in
  prod)
    PACK="${PACK:-$REPO/client/modpack}"
    COMPOSE="${COMPOSE:-$REPO/server/compose.yml}"
    ;;
  beta)
    PACK="${PACK:-$REPO/client/modpack-beta}"
    COMPOSE="${COMPOSE:-$REPO/server/beta/compose.yml}"
    ;;
  *)
    echo "ERROR: unknown channel '$CHANNEL'. Use prod or beta." >&2; exit 1 ;;
esac

echo "== channel: $CHANNEL | compose: $COMPOSE | output: $PACK =="

if [[ ! -f "$COMPOSE" ]]; then
  echo "ERROR: compose file not found: $COMPOSE" >&2; exit 1
fi
if [[ ! -d "$PACK" ]]; then
  echo "ERROR: pack output directory not found: $PACK" >&2
  echo "  Create it with: mkdir -p '$PACK' && (cd '$PACK' && packwiz init ...)" >&2
  exit 1
fi

cd "$PACK"

packwiz_add() {
  local attempt
  for attempt in 1 2 3 4; do
    if "$PACKWIZ" modrinth add "$@" -y >/dev/null; then
      return 0
    fi
    if [[ "$attempt" -lt 4 ]]; then
      echo "  Modrinth request failed; retrying in $((attempt * 10))s ($attempt/4)" >&2
      sleep $((attempt * 10))
    fi
  done
  return 1
}

# --- server-only infra in MODRINTH_PROJECTS that clients must NOT get ---
EXCLUDE_SERVER_ONLY="bluemap chunky servercore spark cobblegen"

# --- custom jars that are ACTIVE both-sided on the server (host as raw files) ---
#     The set and the jar filenames come from mods/manifest.toml (flag: client) —
#     the single source of truth. Server-only (gooddog) and removed mods carry
#     client=false there. To take a mod both-sided, flip its
#     manifest flag; this script follows.
#     NH_CLIENT_JARS_DIR: the no-restart deploy lanes build no jars. The server is
#     unchanged there, so they point this at the channel's live published mods/ and
#     reuse the exact jars that shipped with it (players download nothing new).
CUSTOM_JARS=()
while IFS= read -r mod; do
  jar="$(python3 "$REPO/scripts/ci/mod-manifest.py" get jar "$mod")"
  if [[ -n "${NH_CLIENT_JARS_DIR:-}" ]]; then
    CUSTOM_JARS+=("$NH_CLIENT_JARS_DIR/$jar")
  else
    CUSTOM_JARS+=("$REPO/mods/$mod/build/libs/$jar")
  fi
done < <(python3 "$REPO/scripts/ci/mod-manifest.py" list client)
[ ${#CUSTOM_JARS[@]} -gt 0 ] || { echo "ERROR: mods/manifest.toml lists no client mods" >&2; exit 1; }

# --- vendored CurseForge jars (host as raw files) ---
#     enhancedmobcap is server-side spawn-caps only -> excluded from the client.
VENDORED_JARS=(
  "$REPO/mods-vendored/framework-neoforge-1.21.1-0.13.11.jar"
  "$REPO/mods-vendored/backpacked-neoforge-1.21.1-3.0.5.jar"
  # Both-sided: the Dynamic Trees fork replaces stock DT on server and client alike.
  "$REPO/mods-vendored/dynamictrees-neoforge-1.21.1-1.7.2-nh3.jar"
  # Client-only: keeps Iris/DH depth attachments valid after window resizing.
  "$REPO/mods-vendored/irisscalefix-1.3.1.jar"
)

# --- client-only mods (not on the server; explicit tested version IDs) ---
#     Slugs per client/mods-client.md + client/settings.md §2.
#     Require "slug=VERSION_ID" — latest can overshoot the locked
#     NeoForge 21.1.235 (e.g. JEI 19.42+ requires 21.1.238; 19.39.0.372 is the
#     newest JEI that runs on 235).
CLIENT_ONLY=(
  # Vinery is delisted from the server's MODRINTH_PROJECTS (the server runs a vendored, patched
  # jar — see mods-vendored/PATCHES.md), so the client must pull STOCK Vinery here to keep parity.
  # The removed mixin is ServerLevel-gated, so stock client-side is a no-op. Pinned to the server's
  # version (ZywXpLC6). The now-false "Bone Meal won't get consumed" tooltip is stripped client-side
  # by newhaven-core's WinemakerTooltipCleanup (a tooltip event), so no resource pack is needed.
  lets-do-vinery=ZywXpLC6
  # Create is delisted from the server list for the same reason (vendored rope-pulley fix, server-side
  # only), so the client pulls STOCK Create at the server's version (UjX6dr61).
  create=UjX6dr61
  sodium=uMOpc5uV iris=KduFYu4t immediatelyfast=OUpXxw4n entityculling=5zRIon6w jei=zHNxmOqp appleskin=uAKA6Laj jade=eYz2YBGT
  # Minimap comes from compose above; adding it here overwrote the exact server
  # pin with latest and shipped 26.5.0 with incompatible OPAC 0.29.3. Keep World
  # Map reproducible too; 1.44.2 accepts the pinned Minimap / OPAC pair.
  xaeros-world-map=55gtOc9Y
  ambientsounds=RZyxhsqY sound-physics-remastered=Dd2tmpsk cool-rain-reforged=SwSSfJQQ
  not-enough-animations=eYNogep3 3dskinlayers=5s6lxsQW subtle-effects=s3Fo4cDk travelers-titles=2y01mBUy particle-rain=k32OBTlL
  # Pin the client-only dependency closure too; packwiz must not select latest.
  cloth-config=izKINKFg creativecore=fdEYikBb fzzy-config=uG7oHgw6
  # client settings/keybind profile (Default Options) + its config-screen lib; pinned to
  # the 21.1.235-compatible versions already shipped in the packs (latter overshoots 235).
  default-options=1zt17WsC yacl=7TVdVtxF
  # Culls hidden leaf faces inside canopies (tree overhaul). Its config ships below.
  moreculling=5M4T2FfG
)

# --- shaderpack: bundled and ON by default (config/iris.properties). GTX 1080 floor. ---
SHADERPACKS=( sildurs-enhanced-default-shaders=va1R00mK )

# --- resource packs from Modrinth; enabled for new profiles by config/defaultoptions-common.toml ---
#     Better Leaves 9.6 (MIT): bushy leaves. Its zip name is the pack id Default Options enables.
RESOURCEPACKS=(
  better-leaves=w4ReEpuG
)

echo "== clean previous mod set =="
rm -f mods/*.pw.toml mods/*.jar shaderpacks/*.pw.toml resourcepacks/*.pw.toml
"$PACKWIZ" refresh >/dev/null

echo "== both-sided set from $COMPOSE (exact version pins) =="
# Pull the MODRINTH_PROJECTS block (8-space block-scalar lines), split slug:token.
if ! server_mod_lines="$(awk '/MODRINTH_PROJECTS: \|/{f=1; next} f{ if($0 ~ /^        / || $0 ~ /^[[:space:]]*$/) print; else f=0 }' "$COMPOSE" \
    | sed 's/#.*//' | grep -E '^        [a-z0-9]')"; then
  echo "ERROR: could not extract MODRINTH_PROJECTS from $COMPOSE" >&2
  exit 1
fi
mapfile -t server_mods <<< "$server_mod_lines"
if [[ ${#server_mods[@]} -lt 50 ]]; then
  echo "ERROR: extracted only ${#server_mods[@]} server mods from $COMPOSE; refusing an incomplete client pack" >&2
  exit 1
fi
for line in "${server_mods[@]}"; do
      slug="${line%%:*}"; slug="$(echo "$slug" | tr -d '[:space:]')"
      token="${line#*:}";  token="$(echo "$token" | tr -d '[:space:]')"
      case " $EXCLUDE_SERVER_ONLY " in *" $slug "*) echo "  skip (server-only): $slug"; continue;; esac
      if [[ "$token" =~ ^[A-Za-z0-9]{8}$ ]]; then
        if ! packwiz_add --project-id "$slug" --version-id "$token"; then
          echo "ERROR: failed to add required server mod $slug @ $token" >&2
          exit 1
        fi
        echo "  pin  $slug @ $token"
      else
        # token is a version NUMBER, not an ID -> resolve it to the exact version ID
        # and pin (NOT latest — latest drifts the client off the server and breaks
        # netcode-channel version handshakes, e.g. critters-and-companions).
        vid=$(curl --fail --silent --show-error --retry 4 --retry-delay 5 --retry-all-errors \
          "https://api.modrinth.com/v2/project/$slug/version" \
          | python3 -c "import json,sys; d=json.load(sys.stdin); print(next((v['id'] for v in d if v['version_number']=='$token'),''))")
        if [[ -n "$vid" ]]; then
          if ! packwiz_add --project-id "$slug" --version-id "$vid"; then
            echo "ERROR: failed to add required server mod $slug @ $vid" >&2
            exit 1
          fi
          echo "  pin  $slug @ $vid (from version '$token')"
        else
          echo "ERROR: $slug version '$token' not found on Modrinth" >&2
          exit 1
        fi
      fi
done

echo "== client-only render/UI/atmosphere mods (exact version pins) =="
for entry in "${CLIENT_ONLY[@]}"; do
  [[ "$entry" =~ ^[a-z0-9-]+=[A-Za-z0-9]{8}$ ]] \
    || { echo "ERROR: client mod needs an exact version ID: $entry" >&2; exit 1; }
  slug="${entry%%=*}"; vid="${entry#*=}"
  if ! packwiz_add --project-id "$slug" --version-id "$vid"; then
    echo "ERROR: failed to add client mod $slug @ $vid" >&2
    exit 1
  fi
  echo "  pin  $slug @ $vid"
done

# Dynamic Trees Plus requires dynamictrees, so packwiz pulls stock DT in as a dependency. The
# vendored fork in VENDORED_JARS replaces it; two jars with one mod id stop the client at load.
rm -f mods/dynamictrees.pw.toml
if grep -l 'mod-id = "vdjF5PL5"' mods/*.pw.toml; then
  echo "ERROR: a stock Dynamic Trees metafile is still in the pack; the vendored fork replaces it" >&2
  exit 1
fi

echo "== shaderpack (bundled, on by default) =="
for entry in "${SHADERPACKS[@]}"; do
  [[ "$entry" =~ ^[a-z0-9-]+=[A-Za-z0-9]{8}$ ]] \
    || { echo "ERROR: shader needs an exact version ID: $entry" >&2; exit 1; }
  slug="${entry%%=*}"; vid="${entry#*=}"
  if ! packwiz_add --project-id "$slug" --version-id "$vid"; then
    echo "ERROR: failed to add shaderpack $slug" >&2
    exit 1
  fi
  echo "  add  $slug"
done

echo "== resource packs (bundled) =="
for entry in "${RESOURCEPACKS[@]}"; do
  [[ "$entry" =~ ^[a-z0-9-]+=[A-Za-z0-9]{8}$ ]] \
    || { echo "ERROR: resource pack needs an exact version ID: $entry" >&2; exit 1; }
  slug="${entry%%=*}"; vid="${entry#*=}"
  if ! packwiz_add --project-id "$slug" --version-id "$vid"; then
    echo "ERROR: failed to add resource pack $slug" >&2
    exit 1
  fi
  echo "  add  $slug"
done

# Iris loads the pack named by shaderPack= in config/iris.properties. That file is
# hand-kept in the pack repo, so a shaderpack version bump that renames the zip
# (v1.19 -> v1.20) silently left every client on vanilla rendering. Seed the name
# from the packwiz metafile so the two can never disagree again.
SHADER_FILENAME="$(python3 -c '
import glob, sys, tomllib
files = glob.glob("shaderpacks/*.pw.toml")
if len(files) != 1:
    sys.exit(f"expected exactly one shaderpack metafile, found {files}")
with open(files[0], "rb") as handle:
    print(tomllib.load(handle)["filename"])
')"
[[ -f config/iris.properties ]] || { echo "ERROR: config/iris.properties missing" >&2; exit 1; }
python3 - "$SHADER_FILENAME" <<'PY'
import sys
from pathlib import Path
name = sys.argv[1]
path = Path("config/iris.properties")
lines = path.read_text(encoding="utf-8").splitlines()
keys = [i for i, line in enumerate(lines) if line.startswith("shaderPack=")]
if len(keys) != 1:
    sys.exit(f"{path}: expected exactly one shaderPack= line, found {len(keys)}")
lines[keys[0]] = f"shaderPack={name}"
path.write_text("\n".join(lines) + "\n", encoding="utf-8")
PY
echo "  seed config/iris.properties shaderPack=$SHADER_FILENAME"

echo "== raw-hosted jars (custom + vendored) =="
for jar in "${CUSTOM_JARS[@]}" "${VENDORED_JARS[@]}"; do
  if [[ -f "$jar" ]]; then cp "$jar" mods/ && echo "  copy $(basename "$jar")"
  else
    # FAIL CLOSED: this set includes required both-sided mods and client fixes.
    # Silently skipping one dropped newhaven-trees once because its data-only jar
    # was absent on the runner. No-gradle jars must be committed/tracked.
    echo "ERROR: required client-pack jar missing: $jar" >&2
    echo "  If it has no gradle build (e.g. newhaven-trees), it must be committed to the repo." >&2
    exit 1
  fi
done

# Pack-owned baseline, not an apply-once Default Options seed. A changed hash
# replaces existing DH configs on update; unchanged releases keep player tweaks.
echo "== Distant Horizons client baseline (resize fix bundled) =="
cp "$REPO/client/config/DistantHorizons.toml" config/DistantHorizons.toml

# Small Ships reads common movement values on both physical sides. Resolve the
# config from this channel's compose mount and manage an exact copy through
# packwiz. Unlike player preferences seeded through Default Options, this
# server-authoritative file must update existing profiles as well as fresh ones.
echo "== Small Ships channel config =="
python3 "$REPO/scripts/sync-smallships-client-config.py" --compose "$COMPOSE" --pack "$PACK"

# --- guard: the client-side update-nag suppression must survive every regen ---
# Some mods print "new version available" to the player (chat/toast/screen) from a
# CLIENT-side check the server can't disable. We silence them per-mod:
#   * apply-once (DefaultOptions extra/, never overwrites a player's config) for
#     Plasmo Voice + both Xaero maps;
#   * the packwiz-managed base file (packwiz wins the sync race) for DH + Iris.
# These live under the pack's config/ (untouched by the mods-only clean above), so a
# stray delete/reset would silently bring the nags back — fail closed if any go missing.
echo "== verify update-nag suppression defaults present =="
NAG_EXTRA=(
  "config/defaultoptions/extra/config/plasmovoice/client/config.toml"
  "config/defaultoptions/extra/config/xaero/minimap/client.cfg"
  "config/defaultoptions/extra/config/xaero/world-map/client.cfg"
)
for f in "${NAG_EXTRA[@]}"; do
  [[ -f "$f" ]] || { echo "ERROR: missing update-nag default: $PACK/$f" >&2; exit 1; }
done
grep -q 'disableUpdateMessage=true' config/iris.properties \
  || { echo "ERROR: config/iris.properties missing disableUpdateMessage=true" >&2; exit 1; }
grep -q 'enableAutoUpdater = false' config/DistantHorizons.toml \
  || { echo "ERROR: config/DistantHorizons.toml missing enableAutoUpdater = false" >&2; exit 1; }

echo "== client config seeds =="
# PlasmoVoice: the client runs its OWN Modrinth update check (su.plo.voice.client.BaseVoiceClient),
# gated solely by this client-side flag (default true) — the server config check_for_updates=false
# does NOT reach it. Seed it false so the version-locked pack stops nagging every player, op or not.
# Only this one key is seeded; PlasmoVoice fills the rest (audio/keybinds) with its defaults.
mkdir -p config/plasmovoice
cat > config/plasmovoice/client.toml <<'TOML'
# Managed by scripts/gen-client-pack.sh — do not hand-edit; regenerate to change.
check_for_updates = false
TOML
echo "  seed config/plasmovoice/client.toml (check_for_updates=false)"

# Traveler's Titles: pack-owned biome-titles-only config (git-tracked seed at
# client/config/). The dimension title ("Overworld" on every join) is off; biome names
# show as you explore, caves included. A pack-managed base file so it re-applies on
# update (packwiz wins the sync race), like DH/Iris. Fail closed if the seed drifts.
TRAVELERS_TITLES_SOURCE="$REPO/client/config/travelerstitles-neoforge-1_21.toml"
grep -q '"Enable Dimension Titles" = false' "$TRAVELERS_TITLES_SOURCE" \
  || { echo "ERROR: $TRAVELERS_TITLES_SOURCE must keep dimension titles OFF" >&2; exit 1; }
cp "$TRAVELERS_TITLES_SOURCE" config/travelerstitles-neoforge-1_21.toml
echo "  install config/travelerstitles-neoforge-1_21.toml (biome-titles-only)"

# More Culling: pack-owned base file, so leaf culling re-applies on update like Traveler's
# Titles. Its default leaves mode does not cull the canopy interior; DEPTH 2 does.
MORECULLING_SOURCE="$REPO/client/config/moreculling.toml"
grep -q '^leavesCullingMode = "DEPTH"$' "$MORECULLING_SOURCE" \
  || { echo "ERROR: $MORECULLING_SOURCE must keep leavesCullingMode = \"DEPTH\"" >&2; exit 1; }
cp "$MORECULLING_SOURCE" config/moreculling.toml
echo "  install config/moreculling.toml (leaves cull at depth 2)"

# --- pack-owned resource overrides ---
# Keep these outside the ignored generated trees, then install and enable them in
# either channel output. Validation runs before and after the copy so generation
# fails closed if a corrected reference drifts or the assembled pack omits it.
echo "== install New Haven client resource fixes =="
RESOURCE_PACK_NAME="newhaven-client-fixes"
RESOURCE_PACK_SOURCE="$REPO/client/resourcepacks/$RESOURCE_PACK_NAME"
DEFAULT_OPTIONS_CONFIG_SOURCE="$REPO/client/config/defaultoptions-common.toml"
python3 "$REPO/scripts/ci/validate-client-resources.py"
rm -rf "resourcepacks/$RESOURCE_PACK_NAME"
mkdir -p resourcepacks
cp -a "$RESOURCE_PACK_SOURCE" "resourcepacks/$RESOURCE_PACK_NAME"
cp "$DEFAULT_OPTIONS_CONFIG_SOURCE" config/defaultoptions-common.toml
python3 "$REPO/scripts/ci/validate-client-resources.py" --pack-dir "$PACK"

# --- pack-owned JEI ingredient blacklist (issue #108 recipe curation) ---
# Ships in config/jei/ so every player gets the same hide list with no per-player
# maintenance. JEI parses it with a strict codec, so validate before and after the
# copy: generation fails closed if the source drifts or the pack omits it.
echo "== install New Haven JEI blacklist =="
JEI_BLACKLIST_SOURCE="$REPO/client/config/jei/blacklist.json"
python3 "$REPO/scripts/ci/validate-client-jei.py"
mkdir -p config/jei
cp "$JEI_BLACKLIST_SOURCE" config/jei/blacklist.json
python3 "$REPO/scripts/ci/validate-client-jei.py" --pack-dir "$PACK"

echo "== refresh index =="
python3 "$REPO/scripts/ci/verify-client-pins.py" --compose "$COMPOSE" --pack "$PACK"
python3 "$REPO/scripts/verify-map-compat.py" --compose "$COMPOSE" --pack "$PACK"
"$PACKWIZ" refresh
shopt -s nullglob
raw_jars=(mods/*.jar)
shopt -u nullglob
echo "== done: $("$PACKWIZ" list | wc -l) metafile mods + ${#raw_jars[@]} raw jars =="
