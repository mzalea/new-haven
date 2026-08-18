#!/usr/bin/env bash
# Generate the packwiz CLIENT modpack (client/modpack/) from the server's mod set.
#
# Why a generator: the client must run the SAME mod versions as the server or it
# can't join. server/compose.yml (MODRINTH_PROJECTS) is the source of truth for the
# both-sided set; we mirror its exact slug:VERSION_ID pins. Client-only render/UI
# mods (Sodium, Iris, JEI, minimap, atmosphere) are NOT on the server, so latest is
# fine for those. Vendored (CurseForge) + active custom jars are hosted as raw files.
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

# --- server-only infra in MODRINTH_PROJECTS that clients must NOT get ---
EXCLUDE_SERVER_ONLY="bluemap chunky servercore spark"

# --- custom jars that are ACTIVE both-sided on the server (host as raw files) ---
#     Parked mods (gooddog, hearthfolk) and removed mods (sleepatdusk) stay OUT
#     for client/server parity. Un-park by adding the jar path here once the
#     server enables them in compose.yml.
CUSTOM_JARS=(
  "$REPO/mods/tempo/build/libs/tempo-0.1.0.jar"
  "$REPO/mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar"
  "$REPO/mods/newhaven-trees/build/libs/newhaven-trees-1.0.0.jar"
)

# --- vendored CurseForge jars that are both-sided (host as raw files) ---
#     enhancedmobcap is server-side spawn-caps only -> excluded from the client.
VENDORED_JARS=(
  "$REPO/mods-vendored/framework-neoforge-1.21.1-0.13.11.jar"
  "$REPO/mods-vendored/backpacked-neoforge-1.21.1-3.0.5.jar"
)

# --- client-only mods (not on the server; latest compatible build is fine) ---
#     Slugs per client/mods-client.md + client/settings.md §2.
#     Use "slug=VERSION_ID" to PIN — needed when latest overshoots the locked
#     NeoForge 21.1.235 (e.g. JEI 19.42+ requires 21.1.238; 19.39.0.372 is the
#     newest JEI that runs on 235).
CLIENT_ONLY=(
  # Vinery is delisted from the server's MODRINTH_PROJECTS (the server runs a vendored, patched
  # jar — see mods-vendored/PATCHES.md), so the client must pull STOCK Vinery here to keep parity.
  # The removed mixin is ServerLevel-gated, so stock client-side is a no-op. Pinned to the server's
  # version (ZywXpLC6). The misleading "Bone Meal won't get consumed" tooltip is blanked by the
  # nh-overrides resource pack below.
  lets-do-vinery=ZywXpLC6
  sodium iris immediatelyfast entityculling jei=zHNxmOqp appleskin jade
  xaeros-minimap xaeros-world-map
  ambientsounds sound-physics-remastered cool-rain-reforged
  not-enough-animations 3dskinlayers subtle-effects travelers-titles particle-rain
  # client settings/keybind profile (Default Options) + its config-screen lib; pinned to
  # the 21.1.235-compatible versions already shipped in the packs (latter overshoots 235).
  default-options=1zt17WsC yacl=7TVdVtxF
)

# --- shaderpack: bundled, but ships OFF (config/iris.properties). GTX 1080 floor. ---
SHADERPACKS=( sildurs-enhanced-default-shaders )

echo "== clean previous mod set =="
rm -f mods/*.pw.toml mods/*.jar shaderpacks/*.pw.toml
$PACKWIZ refresh >/dev/null

echo "== both-sided set from $COMPOSE (exact version pins) =="
# Pull the MODRINTH_PROJECTS block (8-space block-scalar lines), split slug:token.
awk '/MODRINTH_PROJECTS: \|/{f=1; next} f{ if($0 ~ /^        / || $0 ~ /^[[:space:]]*$/) print; else f=0 }' "$COMPOSE" \
  | sed 's/#.*//' | grep -E '^        [a-z0-9]' \
  | while read -r line; do
      slug="${line%%:*}"; slug="$(echo "$slug" | tr -d '[:space:]')"
      token="${line#*:}";  token="$(echo "$token" | tr -d '[:space:]')"
      case " $EXCLUDE_SERVER_ONLY " in *" $slug "*) echo "  skip (server-only): $slug"; continue;; esac
      if [[ "$token" =~ ^[A-Za-z0-9]{8}$ ]]; then
        $PACKWIZ modrinth add --project-id "$slug" --version-id "$token" -y >/dev/null \
          && echo "  pin  $slug @ $token" || echo "  FAIL $slug @ $token"
      else
        # token is a version NUMBER, not an ID -> resolve it to the exact version ID
        # and pin (NOT latest — latest drifts the client off the server and breaks
        # netcode-channel version handshakes, e.g. critters-and-companions).
        vid=$(curl -s "https://api.modrinth.com/v2/project/$slug/version" \
          | python3 -c "import json,sys; d=json.load(sys.stdin); print(next((v['id'] for v in d if v['version_number']=='$token'),''))")
        if [[ -n "$vid" ]]; then
          $PACKWIZ modrinth add --project-id "$slug" --version-id "$vid" -y >/dev/null \
            && echo "  pin  $slug @ $vid (from version '$token')" || echo "  FAIL $slug @ $vid"
        else
          echo "  FAIL $slug — version '$token' not found on Modrinth"
        fi
      fi
    done

echo "== client-only render/UI/atmosphere mods (latest, or pinned via slug=ID) =="
for entry in "${CLIENT_ONLY[@]}"; do
  if [[ "$entry" == *=* ]]; then
    slug="${entry%%=*}"; vid="${entry#*=}"
    $PACKWIZ modrinth add --project-id "$slug" --version-id "$vid" -y >/dev/null \
      && echo "  pin  $slug @ $vid" || echo "  FAIL $slug @ $vid"
  else
    $PACKWIZ modrinth add "$entry" -y >/dev/null && echo "  add  $entry" || echo "  FAIL $entry"
  fi
done

echo "== shaderpack (bundled, ships off) =="
for slug in "${SHADERPACKS[@]}"; do
  $PACKWIZ modrinth add "$slug" -y >/dev/null && echo "  add  $slug" || echo "  FAIL $slug"
done

echo "== raw-hosted jars (custom + vendored) =="
for jar in "${CUSTOM_JARS[@]}" "${VENDORED_JARS[@]}"; do
  if [[ -f "$jar" ]]; then cp "$jar" mods/ && echo "  copy $(basename "$jar")"
  else
    # FAIL CLOSED: these are both-sided server mods. Silently skipping one ships a
    # client pack missing a mod the server requires (this dropped newhaven-trees once,
    # because it has no gradle build so it was absent on the runner). Never publish
    # a pack short a both-sided mod — a no-gradle jar must be committed/tracked.
    echo "ERROR: required both-sided jar missing: $jar" >&2
    echo "  If it has no gradle build (e.g. newhaven-trees), it must be committed to the repo." >&2
    exit 1
  fi
done

echo "== bundle nh-overrides resource pack (blanks tooltips for server-removed buffs) =="
RP_SRC="$REPO/client/resourcepacks-src/nh-overrides"
if [[ -d "$RP_SRC" ]]; then
  mkdir -p resourcepacks
  rm -f resourcepacks/nh-overrides.zip
  ( cd "$RP_SRC" && zip -qr "$PACK/resourcepacks/nh-overrides.zip" . -x '.*' )
  echo "  add  nh-overrides.zip (enabled via options.txt resourcePacks)"
else
  echo "  skip: $RP_SRC missing"
fi

echo "== refresh index =="
$PACKWIZ refresh
echo "== done: $($PACKWIZ list | wc -l) metafile mods + $(ls mods/*.jar 2>/dev/null | wc -l) raw jars =="
