#!/usr/bin/env bash
# Publish one client channel and block until the exact pack is publicly readable.
# Deploy workflows call this before warning or kicking any Minecraft players.
set -euo pipefail

REPO="$(cd "$(dirname "$0")/.." && pwd)"
CHANNEL="${1:-}"
PACK_REPO="${PACK_REPO:-}"
LOCK_TIMEOUT="${NH_HANDOFF_LOCK_TIMEOUT:-1800}"

case "$CHANNEL" in
  prod) PACK_URL="https://pack.mzalea.com" ;;
  beta) PACK_URL="https://pack.mzalea.com/beta" ;;
  *) echo "Usage: $0 prod|beta" >&2; exit 1 ;;
esac

if [[ -z "$PACK_REPO" || ! -d "$PACK_REPO/.git" ]]; then
  echo "ERROR: PACK_REPO must name the new-haven-pack checkout" >&2
  exit 1
fi

if [[ "${NH_HANDOFF_LOCK_HELD:-}" != "1" ]]; then
  LOCK_ROOT="${NH_HANDOFF_LOCK_ROOT:-${XDG_RUNTIME_DIR:-/tmp}/new-haven-handoffs}"
  mkdir -p "$LOCK_ROOT"
  exec 9>"$LOCK_ROOT/$CHANNEL.lock"
  if ! flock -w "$LOCK_TIMEOUT" 9; then
    echo "ERROR: timed out waiting for the $CHANNEL client/server handoff lock" >&2
    exit 1
  fi
fi

SOURCE_SHA="${NH_SOURCE_SHA:-$(git -C "$REPO" rev-parse HEAD)}"
if [[ ! "$SOURCE_SHA" =~ ^[0-9a-f]{40}$ ]]; then
  echo "ERROR: source SHA must be an exact 40-character lowercase Git SHA" >&2
  exit 1
fi
PACK_VERSION="$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")"
if [[ -z "$PACK_VERSION" ]]; then
  echo "ERROR: pack/version.toml has no version" >&2
  exit 1
fi

python3 "$REPO/scripts/check-pipeline-block.py" "publish-${CHANNEL}-client"
python3 "$REPO/scripts/check-pipeline-block.py" "deploy-${CHANNEL}"

# All channels share one mutable pack checkout. Hold this lock through pull,
# generation, commit, push, and public verification so another channel cannot
# replace its worktree while this publication is still being proved.
exec 8>"$PACK_REPO/.git/new-haven-publication.lock"
if ! flock -w "$LOCK_TIMEOUT" 8; then
  echo "ERROR: timed out waiting for the shared client-pack checkout lock" >&2
  exit 1
fi
if [[ -n "$(git -C "$PACK_REPO" status --porcelain)" ]]; then
  echo "ERROR: shared client-pack checkout is dirty; inspect and recover it before publishing" >&2
  exit 1
fi

# Supply gh as an ephemeral credential helper to this process and its children.
# No token is written to disk or embedded in a remote URL.
export GIT_CONFIG_COUNT=1
export GIT_CONFIG_KEY_0=credential.helper
export GIT_CONFIG_VALUE_0='!gh auth git-credential'
git -C "$PACK_REPO" remote set-url origin https://github.com/mzalea/new-haven-pack.git
git -C "$PACK_REPO" pull --ff-only

python3 "$REPO/scripts/check-pipeline-block.py" "publish-${CHANNEL}-client"
NH_SOURCE_SHA="$SOURCE_SHA" \
NH_SOURCE_KIND=github \
NH_SOURCE_DIRTY=false \
NH_WORKFLOW_RUN_ID="${GITHUB_RUN_ID:-}" \
NH_WORKFLOW_URL="${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:-mzalea/new-haven}/actions/runs/${GITHUB_RUN_ID:-}" \
PACK_REPO="$PACK_REPO" \
PACKWIZ="${PACKWIZ_BIN:-${PACKWIZ:-$HOME/go/bin/packwiz}}" \
  bash "$REPO/scripts/publish-client-pack.sh" --channel "$CHANNEL"

python3 "$REPO/scripts/verify-client-pack.py" \
  --base-url "$PACK_URL" \
  --channel "$CHANNEL" \
  --source-sha "$SOURCE_SHA" \
  --version "$PACK_VERSION" \
  --timeout "${NH_CLIENT_PUBLISH_TIMEOUT:-300}"
