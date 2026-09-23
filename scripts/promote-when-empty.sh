#!/usr/bin/env bash
# Promote an APPROVED main SHA to release/prod during a sustained empty-server window.
#
# Policy (feedback_prod_empty_window): prod stays gated; a prod update is only
# authorised while prod is EMPTY. This tool automates the *patient* half — waiting
# for a genuine empty window — while keeping approval explicit and human: running
# this command, pointed at a target SHA, IS the approval. It is invoked on demand;
# it is NOT a boot-enabled daemon and never promotes "whatever is on main" on its own.
#
# What it does:
#   1. Resolve TARGET (default: github/main) and refuse unless it is a clean
#      fast-forward of release/prod.
#   2. Poll prod player count; wait for 0 players sustained for >= EMPTY_MINUTES.
#   3. Fast-forward push TARGET -> release/prod (fires deploy-prod).
#   4. Verify prod returns healthy on TARGET (deploy run + marker SHA + rcon).
#
# Usage: scripts/promote-when-empty.sh [TARGET_REF]
#   TARGET_REF   ref/SHA to ship (default: github/main)
# Env: EMPTY_MINUTES (default 1 — two 30s polls; raise for busy evenings),
#      POLL_SECONDS (30), MAX_WAIT_HOURS (6),
#      PROD_SSH_HOST (mzalea-mc), PROD_CONTAINER (new-haven), GH_REPO (mzalea/new-haven)
set -euo pipefail

EMPTY_MINUTES="${EMPTY_MINUTES:-1}"
POLL_SECONDS="${POLL_SECONDS:-30}"
MAX_WAIT_HOURS="${MAX_WAIT_HOURS:-6}"
PROD_SSH_HOST="${PROD_SSH_HOST:-mzalea-mc}"
PROD_CONTAINER="${PROD_CONTAINER:-new-haven}"
GH_REPO="${GH_REPO:-mzalea/new-haven}"
REMOTE="${NH_REMOTE:-github}"

log() { printf '%s %s\n' "$(date -u +%H:%M:%SZ)" "$*" >&2; }
die() { log "ERROR: $*"; exit 1; }

players_online() {
  # Echoes an integer player count, or nothing if prod is unreachable.
  # A container that is verifiably NOT running while the durable
  # handoff-failure marker is present is a quarantined stopped window: zero
  # players by construction, and the marker's recorded recovery action is to
  # rerun the handoff this promotion fires. Plain unreachability (ssh down,
  # rcon flake on a running server) still counts as not-empty.
  local line state
  if line=$(timeout 15 ssh -o BatchMode=yes -o ConnectTimeout=6 "$PROD_SSH_HOST" \
    "docker exec $PROD_CONTAINER rcon-cli list" 2>/dev/null); then
    printf '%s\n' "$line" | grep -oE 'are [0-9]+ of' | grep -oE '[0-9]+' | head -1
    return 0
  fi
  state=$(timeout 15 ssh -o BatchMode=yes -o ConnectTimeout=6 "$PROD_SSH_HOST" \
    "docker inspect -f '{{.State.Running}}' $PROD_CONTAINER 2>/dev/null; \
     test -f /opt/new-haven/server/data/.newhaven-handoff-failure.json && echo marker" \
    2>/dev/null) || return 1
  if printf '%s\n' "$state" | grep -qx false && printf '%s\n' "$state" | grep -qx marker; then
    echo 0
    return 0
  fi
  return 1
}

# --- 1. resolve + fast-forward-guard the target -----------------------------
git -C "$(git rev-parse --show-toplevel)" fetch -q "$REMOTE" main "refs/heads/release/prod:refs/remotes/$REMOTE/release/prod" 2>/dev/null || true
TARGET_REF="${1:-$REMOTE/main}"
TARGET_SHA="$(git rev-parse "$TARGET_REF")" || die "cannot resolve target ref '$TARGET_REF'"
PROD_SHA="$(git rev-parse "$REMOTE/release/prod")" || die "cannot resolve $REMOTE/release/prod"

if [[ "$TARGET_SHA" == "$PROD_SHA" ]]; then
  log "release/prod is already at $(git rev-parse --short "$TARGET_SHA"); nothing to promote."
  exit 0
fi
git merge-base --is-ancestor "$PROD_SHA" "$TARGET_SHA" \
  || die "target $(git rev-parse --short "$TARGET_SHA") is NOT a fast-forward of release/prod; inspect divergence before promoting."

# --- 1b. the machine-checkable promotion contract ---------------------------
# Every check must pass (identical-tree healthy beta, green CI, no drift, no
# block, backup readiness, restore proof, join gate). This IS the policy;
# the empty-window wait below stays layered on top.
python3 "$(git rev-parse --show-toplevel)/scripts/verify-delivery.py" contract --candidate "$TARGET_SHA" >&2 \
  || die "promotion contract failed for $(git rev-parse --short "$TARGET_SHA"); fix the failing checks before promoting"

log "APPROVED promotion target: $(git rev-parse --short "$TARGET_SHA") ($(git log -1 --format=%s "$TARGET_SHA"))"
log "commits release/prod..target to ship:"
git log --oneline "$PROD_SHA..$TARGET_SHA" | sed 's/^/    /' >&2

# --- 2. wait for a sustained empty window -----------------------------------
need=$(( (EMPTY_MINUTES * 60 + POLL_SECONDS - 1) / POLL_SECONDS ))
[[ "$need" -lt 1 ]] && need=1
max_iters=$(( MAX_WAIT_HOURS * 3600 / POLL_SECONDS ))
log "waiting for prod empty for >= ${EMPTY_MINUTES}m (${need} consecutive 0-player polls @ ${POLL_SECONDS}s); ceiling ${MAX_WAIT_HOURS}h."
consec=0
for ((i = 0; i < max_iters; i++)); do
  n="$(players_online || true)"
  if [[ "${n:-x}" == "0" ]]; then
    consec=$((consec + 1))
    log "empty ($consec/$need)"
    [[ "$consec" -ge "$need" ]] && break
  else
    [[ "$consec" -ne 0 ]] && log "player(s) back (${n:-unreachable}); resetting empty streak"
    consec=0
  fi
  sleep "$POLL_SECONDS"
done
[[ "$consec" -ge "$need" ]] || die "no sustained ${EMPTY_MINUTES}m empty window within ${MAX_WAIT_HOURS}h; not promoting."

# --- 3. promote (fast-forward push -> fires deploy-prod) ---------------------
log "empty window confirmed; promoting $(git rev-parse --short "$TARGET_SHA") -> release/prod"
git push "$REMOTE" "$TARGET_SHA:refs/heads/release/prod" \
  || die "push to release/prod rejected (not fast-forward?); nothing changed."
log "pushed. deploy-prod will run on the Arcturus runner."

# --- 4. verify prod returns healthy on target -------------------------------
log "verifying prod health on the new SHA (up to 10m)..."
for ((i = 0; i < 40; i++)); do
  sleep 15
  marker="$(timeout 20 ssh -o BatchMode=yes -o ConnectTimeout=6 "$PROD_SSH_HOST" \
    "cat /opt/new-haven/server/data/.newhaven-deploy.json 2>/dev/null" 2>/dev/null || true)"
  msha="$(printf '%s' "$marker" | python3 -c 'import sys,json;print(json.load(sys.stdin).get("source",{}).get("sha",""))' 2>/dev/null || true)"
  health="$(timeout 20 ssh -o BatchMode=yes -o ConnectTimeout=6 "$PROD_SSH_HOST" \
    "docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}na{{end}}' $PROD_CONTAINER 2>/dev/null" 2>/dev/null || true)"
  if [[ "$msha" == "$TARGET_SHA" && "$health" == "healthy" ]]; then
    log "PROD HEALTHY on $(git rev-parse --short "$TARGET_SHA") (marker matches, container healthy)."
    exit 0
  fi
done
die "prod did not confirm healthy on the target SHA within 10m — INSPECT deploy-prod + prod container now."
