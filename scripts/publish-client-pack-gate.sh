#!/usr/bin/env bash
# Publish one client channel and block until the exact pack is publicly readable.
# Deploy workflows call this before warning or kicking any Minecraft players.
set -euo pipefail

SCRIPT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="${NH_SOURCE_REPO:-$SCRIPT_ROOT}"
CHANNEL="${1:-}"
PACK_REPO="${PACK_REPO:-}"
LOCK_TIMEOUT="${NH_HANDOFF_LOCK_TIMEOUT:-1800}"

case "$CHANNEL" in
  prod|beta) ;;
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
PACK_URL="https://pack.mzalea.com/handoff/$CHANNEL/$SOURCE_SHA"
PACK_VERSION="$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")"
if [[ -z "$PACK_VERSION" ]]; then
  echo "ERROR: pack/version.toml has no version" >&2
  exit 1
fi

python3 "$SCRIPT_ROOT/scripts/check-pipeline-block.py" "publish-${CHANNEL}-client"
python3 "$SCRIPT_ROOT/scripts/check-pipeline-block.py" "deploy-${CHANNEL}"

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

# Mask global/system helpers entirely, then reset any repo-local helper before
# the ephemeral gh helper. Preserve only non-secret commit identity in env.
GIT_AUTHOR_NAME="$(git config user.name)"
GIT_AUTHOR_EMAIL="$(git config user.email)"
export GIT_AUTHOR_NAME GIT_AUTHOR_EMAIL
export GIT_COMMITTER_NAME="$GIT_AUTHOR_NAME"
export GIT_COMMITTER_EMAIL="$GIT_AUTHOR_EMAIL"
export GIT_CONFIG_GLOBAL=/dev/null
export GIT_CONFIG_SYSTEM=/dev/null
export GIT_CONFIG_COUNT=2
export GIT_CONFIG_KEY_0=credential.helper
export GIT_CONFIG_VALUE_0=
export GIT_CONFIG_KEY_1=credential.helper
export GIT_CONFIG_VALUE_1='!gh auth git-credential'
export GIT_TERMINAL_PROMPT=0
cleanup_credentials() {
  unset GIT_AUTHOR_NAME GIT_AUTHOR_EMAIL GIT_COMMITTER_NAME GIT_COMMITTER_EMAIL
  unset GIT_CONFIG_GLOBAL GIT_CONFIG_SYSTEM GIT_CONFIG_COUNT GIT_CONFIG_KEY_0 GIT_CONFIG_VALUE_0 GIT_CONFIG_KEY_1 GIT_CONFIG_VALUE_1 GIT_TERMINAL_PROMPT
  git -C "$PACK_REPO" remote set-url origin https://github.com/mzalea/new-haven-pack.git 2>/dev/null || true
}
trap cleanup_credentials EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
git -C "$PACK_REPO" remote set-url origin https://github.com/mzalea/new-haven-pack.git
git -C "$PACK_REPO" pull --ff-only

python3 "$SCRIPT_ROOT/scripts/check-pipeline-block.py" "publish-${CHANNEL}-client"
publish_args=()
if [[ "${NH_CLIENT_RECOVERY:-0}" == 1 ]]; then
  intermediate="$REPO/client/modpack"
  [[ "$CHANNEL" != beta ]] || intermediate="$REPO/client/modpack-beta"
  python3 "$SCRIPT_ROOT/scripts/recover-published-tree.py" --pack-repo "$PACK_REPO" \
    --channel "$CHANNEL" --source-sha "$SOURCE_SHA" --version "$PACK_VERSION" \
    --pack-hash "${NH_RECOVERY_PACK_HASH:-}" --destination "$intermediate"
  publish_args=(--no-gen)
fi
NH_SOURCE_SHA="$SOURCE_SHA" \
NH_SOURCE_KIND=github \
NH_SOURCE_DIRTY=false \
NH_WORKFLOW_RUN_ID="${GITHUB_RUN_ID:-}" \
NH_WORKFLOW_URL="${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:-mzalea/new-haven}/actions/runs/${GITHUB_RUN_ID:-}" \
PACK_REPO="$PACK_REPO" \
PACKWIZ="${PACKWIZ_BIN:-${PACKWIZ:-$HOME/go/bin/packwiz}}" \
NH_PUBLISH_STAGE_SHA="$SOURCE_SHA" \
  bash "$SCRIPT_ROOT/scripts/publish-client-pack.sh" --channel "$CHANNEL" "${publish_args[@]}"

# Verify the exact staged pack before the server is touched.
#   PROD: block until it is publicly readable via GitHub Pages — players must be
#         able to sync before they reconnect (hard gate, unchanged).
#   BETA (canary): verify the staged pack's integrity LOCALLY (same offline check
#         promote-client-pack.sh uses on the stage). The pack is already pushed and
#         goes public asynchronously; this removes the largest wait in the beta
#         deploy (GitHub Pages propagation) without weakening the guarantee that the
#         exact, byte-verified pack is what gets promoted before the restart.
if [[ "$CHANNEL" == "prod" ]]; then
  python3 "$SCRIPT_ROOT/scripts/verify-client-pack.py" \
    --base-url "$PACK_URL" \
    --channel "$CHANNEL" \
    --source-sha "$SOURCE_SHA" \
    --version "$PACK_VERSION" \
    --timeout "${NH_CLIENT_PUBLISH_TIMEOUT:-300}"
else
  STAGE="$PACK_REPO/handoff/$CHANNEL/$SOURCE_SHA"
  python3 "$SCRIPT_ROOT/scripts/verify-client-pack.py" \
    --marker-file "$STAGE/status.json" \
    --pack-file "$STAGE/pack.toml" \
    --channel "$CHANNEL" \
    --source-sha "$SOURCE_SHA" \
    --version "$PACK_VERSION"
fi
