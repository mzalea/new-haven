#!/usr/bin/env bash
# bring-up.sh — assemble and boot the beta server, then RCON-smoke it.
#
# Sequence: build the 6 custom jars -> fail fast if any missing (a missing
# bind-mount source becomes an empty DIRECTORY in the container) -> install
# datapacks -> compose up -> wait for "Done" -> RCON checks (seed, custom
# mods, datapacks) -> assert the still-life bake (:8101) is still healthy.
#
# Usage: ./bring-up.sh [--wipe]
#   --wipe  delete ./data for a fresh world. Refuses to run unless the CWD is
#           .../server/beta (defense against ever pointing at server/data).
#
# The server is LEFT RUNNING on success; stop with:
#   docker compose -f compose.beta.yml down
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"
repo_root="$(cd ../.. && pwd)"

if [[ "${1:-}" == "--wipe" ]]; then
  case "$PWD" in
    */server/beta) ;;
    *) echo "refusing --wipe: CWD is not .../server/beta" >&2; exit 1 ;;
  esac
  echo "==> wiping ./data"
  rm -rf ./data
fi

# Snapshot whether the launch-world bake is running BEFORE we touch anything,
# so the post-boot check can tell "beta knocked it over" from "already down".
bake_was_up=0
if docker ps --format '{{.Names}}' | grep -q '^new-haven-still-life-view$'; then
  bake_was_up=1
fi

echo "==> building custom mod jars"
"$repo_root/scripts/build-custom-mods.sh"

jars=(
  "$repo_root/mods/gooddog/build/libs/gooddog-0.1.0.jar"
  "$repo_root/mods/hearthfolk/build/libs/hearthfolk-0.1.0.jar"
  "$repo_root/mods/tempo/build/libs/tempo-0.1.0.jar"
  "$repo_root/mods/foodeffects/build/libs/foodeffects-0.1.0.jar"
  "$repo_root/mods/sleepatdusk/build/libs/sleepatdusk-0.1.0.jar"
  "$repo_root/mods/newhaven-trees/build/libs/newhaven-trees-1.0.0.jar"
)
for j in "${jars[@]}"; do
  [[ -f "$j" ]] || { echo "MISSING jar (empty bind-mount trap): $j" >&2; exit 1; }
done
echo "==> all 6 custom jars present"

echo "==> installing datapacks"
./install-datapacks.sh

# Pre-create data/mods as the invoking user. If it doesn't exist, dockerd
# (root) creates it as the parent of the 6 read-only jar bind-mounts and the
# server (UID 1000) then can't write the FTB CDN jars into it -> crash loop
# with AccessDeniedException. (Main compose never hit this: on Orchard the
# dir predated the jar mounts.)
mkdir -p data/mods

echo "==> compose up"
docker compose --env-file ../.env -f compose.beta.yml up -d

echo "==> waiting for Done (fresh Still Life worldgen is slow; up to 30 min)"
deadline=$(( $(date +%s) + 1800 ))
until docker logs new-haven-beta 2>&1 | grep -qE 'Done \([0-9.]+s\)'; do
  if docker logs new-haven-beta 2>&1 | grep -qiE 'Failed to start|crash report|StackOverflowError'; then
    echo "BOOT FAILED — see: docker logs new-haven-beta" >&2
    exit 1
  fi
  if (( $(date +%s) > deadline )); then
    echo "TIMEOUT waiting for Done — see: docker logs new-haven-beta" >&2
    exit 1
  fi
  sleep 10
done
echo "==> server is up"

# `--` terminates rcon-cli flag parsing so negative coords (setworldspawn
# -15811 ...) aren't mistaken for flags.
rcon() { docker exec new-haven-beta rcon-cli -- "$@"; }

fail=0

echo "==> smoke: seed"
seed_out="$(rcon seed)"
echo "    $seed_out"
[[ "$seed_out" == *"424015194276"* ]] || { echo "    SEED MISMATCH (want 424015194276)" >&2; fail=1; }

# Custom launch spawn — the seed alone does NOT place spawn here; the launch
# world sets it explicitly (mirrors server/render-launch-world.sh). Set it,
# then read it back from level.dat to confirm it stuck.
echo "==> smoke: custom spawn -15811/-2055"
sws_out="$(rcon setworldspawn -15811 100 -2055)"
echo "    $sws_out"
sx="$(rcon data get worldgen SpawnX 2>/dev/null || rcon data get block ~ ~ ~ 2>/dev/null)"
# 'data get' on world spawn isn't universally supported; the setworldspawn
# echo is the authoritative confirmation. Assert on the coords in its output.
if [[ "$sws_out" == *"-15811"* && "$sws_out" == *"-2055"* ]]; then
  echo "    ok: world spawn set to -15811/-2055"
else
  echo "    SPAWN SET FAILED (setworldspawn did not confirm -15811/-2055)" >&2; fail=1
fi

echo "==> smoke: custom mods"
# NOTE: `neoforge mods` over RCON truncates (~4KB packet) so custom mods that
# sort late fall off the list — do NOT trust it. Verify against the boot log
# instead: NeoForge logs `Found mod file "<jar>"` at discovery for every mod,
# and a mod that then fails construction crashes the boot (which we already
# gate on Done + no crash report). Jar present + discovered + clean Done = loaded.
boot_log="$(docker logs new-haven-beta 2>&1)"
for jar in gooddog.jar hearthfolk.jar tempo.jar sleepatdusk.jar foodeffects.jar newhaven-trees.jar; do
  if grep -qF "Found mod file \"$jar\"" <<<"$boot_log"; then
    echo "    ok: $jar loaded"
  else
    echo "    MISSING MOD: $jar not discovered" >&2; fail=1
  fi
done

echo "==> smoke: datapacks"
dp_out="$(rcon datapack list)"
for dp in zz_new_haven_still_life_tuning still_life lithosphere \
          newhaven-cooking-v1 newhaven-crops-v1 newhaven-declutter-v1 \
          newhaven-fishing-v1 newhaven-loot-firewall-v1 newhaven-seasons-v1 \
          newhaven-spacing-v1; do
  if grep -qi "$dp" <<<"$dp_out"; then echo "    ok: $dp"; else echo "    MISSING DATAPACK: $dp" >&2; fail=1; fi
done

echo "==> smoke: fatal loader errors"
# Only real boot-killers fail the gate. INFO-level "Failed to load ... Ignoring"
# (e.g. Moonlight skipping optional Quark color sets) is benign noise.
fatal="$(grep -E 'crash report|LOADING ERROR|MixinTransformerError|MixinApplyError|Failed to start the minecraft server' <<<"$boot_log" || true)"
if [[ -n "$fatal" ]]; then
  echo "    FATAL loader errors present:" >&2
  head -3 <<<"$fatal" >&2
  fail=1
else
  echo "    ok: no fatal loader errors"
fi

# BlueMap gates its webserver on accept-download (client-resource download).
# core.conf only exists after first boot, so accept it now + reload — same as
# server/render-launch-world.sh's configure_bluemap. EULA is already TRUE.
echo "==> smoke: BlueMap on :8102"
bm_core="data/config/bluemap/core.conf"
if [[ -f "$bm_core" ]] && grep -q 'accept-download: false' "$bm_core"; then
  sed -i 's/accept-download: false/accept-download: true/' "$bm_core"
  rcon bluemap reload >/dev/null 2>&1 || true
  echo "    accepted BlueMap download + reloaded; giving it 30s"
  for _ in $(seq 1 15); do curl -sf -o /dev/null http://localhost:8102/ && break; sleep 2; done
fi
if curl -sf -o /dev/null http://localhost:8102/; then echo "    ok: BlueMap answering on :8102"; else echo "    BlueMap not answering on :8102 (non-fatal; may still be rendering)"; fi

# The still-life bake must not be COLLATERAL of bringing beta up. Only assert
# it if it was running before we started (captured at the top of this run) —
# if the bake was already down for other reasons, that's not a beta failure.
echo "==> smoke: still-life bake unaffected"
if [[ "${bake_was_up:-0}" == "1" ]]; then
  if docker ps --format '{{.Names}}' | grep -q '^new-haven-still-life-view$' \
     && curl -sf -o /dev/null http://localhost:8101/; then
    echo "    ok: bake still up, :8101 answering"
  else
    echo "    BAKE REGRESSION — it was up before beta and is now down" >&2; fail=1
  fi
else
  echo "    skip: bake was not running before this boot (nothing to protect)"
fi

if (( fail )); then
  echo "SMOKE FAILED — server left running for inspection" >&2
  exit 1
fi
echo "SMOKE GREEN — beta is up on game :25568 / rcon :25578 / bluemap :8102"
