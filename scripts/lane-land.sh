#!/usr/bin/env bash
# lane-land.sh — verify a finished lane branch and auto-merge it to main.
#
# The local delivery path (no hosted forge yet): a lane branch lands only
# through this script. It re-runs the branch's declared test command in a
# fresh throwaway worktree — so "green" is never self-reported by the lane
# that wrote the code — then merges --no-ff into main and pushes origin.
# Every landing is one merge commit; undo is `git revert -m 1 <merge>`.
#
# Usage: lane-land.sh <branch> <verify-command...>
#        lane-land.sh --docs-only <branch>
#   lane-land.sh feat/hearthfolk-farmer "cd mods/hearthfolk && ./gradlew test"
#
# Verify floor: a no-op verify (true/:/echo) is refused — that's not a gate.
# --docs-only skips the test gate but only lands a branch whose entire diff
# vs main is *.md files; anything else must bring a real verify command.
set -euo pipefail

REPO="${LANE_REPO:-$HOME/projects/new-haven}"

DOCS_ONLY=0
if [[ "${1:-}" == "--docs-only" ]]; then DOCS_ONLY=1; shift; fi
BRANCH="${1:?usage: lane-land.sh [--docs-only] <branch> [verify-command...]}"
shift
VERIFY="${*:-}"

say() { echo "lane-land: $*"; }
die() { echo "lane-land: FAIL — $*" >&2; exit 1; }

git -C "$REPO" rev-parse --verify -q "$BRANCH" >/dev/null || die "branch $BRANCH not found"

if (( DOCS_ONLY )); then
  nondoc=$(git -C "$REPO" diff --name-only "main...$BRANCH" | grep -v '\.md$' || true)
  [[ -z "$nondoc" ]] || die "--docs-only but diff touches non-.md files:"$'\n'"$nondoc"
  [[ -z "$VERIFY" ]] || die "--docs-only takes no verify command"
  VERIFY="true"
else
  [[ -n "$VERIFY" ]] || die "verify command required (or --docs-only for .md-only branches)"
  case "$VERIFY" in
    true|:|exit\ 0|echo*|"echo") die "no-op verify '$VERIFY' refused — bring a real gate or use --docs-only" ;;
  esac
fi

# 1. Fresh verification worktree — never trust the lane's own working tree.
TMP=$(mktemp -d "${XDG_RUNTIME_DIR:-/tmp}/lane-land.XXXXXX")
cleanup() { git -C "$REPO" worktree remove --force "$TMP/wt" 2>/dev/null || true; rm -rf "$TMP"; }
trap cleanup EXIT
git -C "$REPO" worktree add --detach "$TMP/wt" "$BRANCH" >/dev/null
say "verifying $BRANCH in fresh worktree: $VERIFY"
( cd "$TMP/wt" && bash -c "$VERIFY" ) > "$TMP/verify.log" 2>&1 \
  || { tail -30 "$TMP/verify.log" >&2; die "verify command failed (full log: $TMP/verify.log)"; }
say "verify green"

# 2. Merge --no-ff into main. Main tree must not have staged/modified files
#    (untracked files are fine).
if ! git -C "$REPO" diff --quiet || ! git -C "$REPO" diff --cached --quiet; then
  die "main working tree has uncommitted changes — commit or stash first"
fi
git -C "$REPO" checkout -q main
git -C "$REPO" merge --no-ff --no-edit "$BRANCH" \
  || { git -C "$REPO" merge --abort; die "merge conflict — resolve manually, then rerun"; }

# 3. Re-run the same verify on merged main (catches bad cross-branch merges).
git -C "$REPO" worktree remove --force "$TMP/wt"
git -C "$REPO" worktree add --detach "$TMP/wt" main >/dev/null
say "re-verifying merged main"
( cd "$TMP/wt" && bash -c "$VERIFY" ) > "$TMP/verify-main.log" 2>&1 \
  || { git -C "$REPO" reset --hard 'HEAD^' >/dev/null
       tail -30 "$TMP/verify-main.log" >&2
       die "merged main failed verify — merge rolled back (log: $TMP/verify-main.log)"; }

git -C "$REPO" push -q origin main "$BRANCH"
say "LANDED $BRANCH -> main ($(git -C "$REPO" rev-parse --short main)); pushed origin"
say "record it in docs/MERGE-QUEUE.md (mark the entry landed)"
