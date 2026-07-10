#!/usr/bin/env bash
# lane-stage.sh — queue lane units for the watchdog to chain when lanes go quiet.
#
# The First Mate stages "tonight's slate" at dispatch time: worktree + brief +
# unit per lane as usual, start the first lane directly, stage the rest here.
# The watchdog (10-min timer) starts the next staged unit whenever no lane is
# running and none are failed. Stage only units that pass the first-mate
# launch-autonomy gate (dedicated worktree, workhorse model, stop contract,
# RuntimeMaxSec, no path to main, no secrets in the brief).
#
# Usage: lane-stage.sh <unit-file>...          stage in the given order
#        lane-stage.sh --list                  show the slate
#        lane-stage.sh --clear                 empty the slate
set -euo pipefail

SLATE_DIR="${XDG_STATE_HOME:-$HOME/.local/state}/new-haven"
SLATE="$SLATE_DIR/lane-slate"
mkdir -p "$SLATE_DIR"

case "${1:?usage: lane-stage.sh <unit-file>... | --list | --clear}" in
  --list)  [[ -s "$SLATE" ]] && cat "$SLATE" || echo "(slate empty)"; exit 0 ;;
  --clear) : > "$SLATE"; echo "slate cleared"; exit 0 ;;
esac

for f in "$@"; do
  [[ -f "$f" ]] || { echo "lane-stage: no such unit file: $f" >&2; exit 1; }
  unit=$(basename "$f")
  [[ "$unit" == lane-*.service ]] || { echo "lane-stage: $unit is not a lane-*.service unit" >&2; exit 1; }
  # Link into systemd if not already known (idempotent).
  systemctl --user cat "$unit" >/dev/null 2>&1 || systemctl --user link "$(realpath "$f")" >/dev/null
  if grep -qxF "$unit" "$SLATE" 2>/dev/null; then
    echo "lane-stage: $unit already staged"
  else
    echo "$unit" >> "$SLATE"
    echo "lane-stage: staged $unit"
  fi
done
systemctl --user daemon-reload
echo "slate order:"; cat "$SLATE"
