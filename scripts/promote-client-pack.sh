#!/usr/bin/env bash
# Activate a previously verified immutable client stage on the live channel.
set -euo pipefail

SCRIPT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="${NH_SOURCE_REPO:-$SCRIPT_ROOT}"
CHANNEL="${1:-}"
PACK_REPO="${PACK_REPO:-}"
PACK_REMOTE="${NH_PACK_REMOTE:-https://github.com/mzalea/new-haven-pack.git}"
SOURCE_SHA="${NH_SOURCE_SHA:-$(git -C "$REPO" rev-parse HEAD)}"
PACK_VERSION="$(awk -F'"' '/^[[:space:]]*version[[:space:]]*=/{print $2; exit}' "$REPO/pack/version.toml")"

case "$CHANNEL" in
  prod) DEST="$PACK_REPO"; PACK_URL="https://pack.mzalea.com" ;;
  beta) DEST="$PACK_REPO/beta"; PACK_URL="https://pack.mzalea.com/beta" ;;
  *) echo "Usage: $0 prod|beta" >&2; exit 1 ;;
esac
STAGE="$PACK_REPO/handoff/$CHANNEL/$SOURCE_SHA"
if [[ -z "$PACK_REPO" || ! -d "$PACK_REPO/.git" || ! -f "$STAGE/status.json" || ! -f "$STAGE/pack.toml" ]]; then
  echo "ERROR: verified $CHANNEL stage for $SOURCE_SHA is unavailable" >&2
  exit 1
fi

exec 8>"$PACK_REPO/.git/new-haven-publication.lock"
flock -w "${NH_HANDOFF_LOCK_TIMEOUT:-1800}" 8 \
  || { echo "ERROR: timed out waiting for the shared client-pack checkout lock" >&2; exit 1; }
if [[ -n "$(git -C "$PACK_REPO" status --porcelain)" ]]; then
  echo "ERROR: shared client-pack checkout is dirty; refusing activation" >&2
  exit 1
fi

export GIT_AUTHOR_NAME="$(git config user.name)"
export GIT_AUTHOR_EMAIL="$(git config user.email)"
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
  git -C "$PACK_REPO" remote set-url origin "$PACK_REMOTE" 2>/dev/null || true
}
trap cleanup_credentials EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
git -C "$PACK_REPO" remote set-url origin "$PACK_REMOTE"
git -C "$PACK_REPO" pull --ff-only

python3 "$SCRIPT_ROOT/scripts/verify-client-pack.py" \
  --marker-file "$STAGE/status.json" --pack-file "$STAGE/pack.toml" \
  --channel "$CHANNEL" --source-sha "$SOURCE_SHA" --version "$PACK_VERSION"

if [[ "$CHANNEL" == "prod" && "${NH_REQUIRE_EMPTY:-0}" == "1" ]]; then
  bash "$SCRIPT_ROOT/scripts/release/require-empty.sh"
fi

# Release archives normalize mtimes. Equal size/time cannot prove equal bytes
# (index.toml commonly changes only one fixed-length jar digest).
rsync -ac --delete \
  --exclude='.git/' --exclude='CNAME' --exclude='.gitignore' \
  --exclude='beta/' --exclude='handoff/' --exclude='New-Haven.zip' \
  --exclude='migrate-map.*' --exclude='news/' \
  "$STAGE/" "$DEST/"
rm -rf "$STAGE"
git -C "$PACK_REPO" add -A
if ! git -C "$PACK_REPO" diff --cached --quiet; then
  git -C "$PACK_REPO" commit -m "publish: activate $CHANNEL client pack @ ${SOURCE_SHA:0:8}"
  git -C "$PACK_REPO" push
fi

# Confirm the pack is live at the public URL. On PROD this is a hard gate — players
# must be able to sync before they reconnect. On BETA (canary) we do NOT block the
# deploy on GitHub Pages propagation: that wait was ~30s+ of every deploy, the pack
# is already pushed, and the client syncs once Pages catches up. Best-effort check
# with a short timeout, non-fatal.
if [[ "$CHANNEL" == "prod" ]]; then
  python3 "$SCRIPT_ROOT/scripts/verify-client-pack.py" \
    --base-url "$PACK_URL" --channel "$CHANNEL" \
    --source-sha "$SOURCE_SHA" --version "$PACK_VERSION" \
    --timeout "${NH_CLIENT_PUBLISH_TIMEOUT:-300}"
else
  python3 "$SCRIPT_ROOT/scripts/verify-client-pack.py" \
    --base-url "$PACK_URL" --channel "$CHANNEL" \
    --source-sha "$SOURCE_SHA" --version "$PACK_VERSION" \
    --timeout "${NH_CLIENT_PUBLISH_TIMEOUT_BETA:-15}" \
    || echo "[beta] client pack pushed but not yet live at $PACK_URL (GitHub Pages still propagating) — not blocking the deploy."
fi
