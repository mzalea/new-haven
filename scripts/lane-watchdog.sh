#!/usr/bin/env bash
# lane-watchdog.sh — periodic check-in on unattended First Mate lanes.
#
# Not an orchestrator (the ship deliberately has none yet). It only watches:
# it discovers every `lane-*.service` user unit (except itself), reads the
# lane's worktree from the unit's WorkingDirectory, and pings the captain
# when something is actually wrong —
#   * the unit FAILED, or
#   * the unit is still running but its branch has not gained a commit in
#     STALL_SECS (the "stuck / looping / wedged download" signal).
# A clean exit (Restart=no) is silent — a finished lane is not an alarm.
set -u

STALL_SECS=${STALL_SECS:-2700}   # 45 min with no new commit → suspicious

notify() {  # msg [urgency]
  echo "lane-watchdog: $1"
  command -v notify-send >/dev/null 2>&1 && \
    notify-send -u "${2:-normal}" "New Haven lanes" "$1" 2>/dev/null || true
}

# Discover lanes from systemd itself — no hardcoded unit→worktree map to rot.
mapfile -t units < <(systemctl --user list-units 'lane-*.service' --all --plain --no-legend \
                     | awk '{print $1}' | grep -v '^lane-watchdog')

now=$(date +%s)
for unit in "${units[@]}"; do
  wt=$(systemctl --user show "$unit" -p WorkingDirectory --value 2>/dev/null)
  wt=${wt#\!}   # systemd may prefix WorkingDirectory with '!'
  state=$(systemctl --user is-active "$unit" 2>/dev/null || true)
  case "$state" in
    failed)
      notify "$unit FAILED — journalctl --user -u $unit" critical ;;
    active|activating)
      if [[ -z "$wt" || ! -d "$wt" ]]; then
        notify "$unit is running but its WorkingDirectory ($wt) is missing" critical
        continue
      fi
      last=$(git -C "$wt" log -1 --format=%ct 2>/dev/null || echo 0)
      # A lane whose branch tip predates its own launch has not stalled — it
      # just hasn't committed yet. Measure progress since max(last commit, start).
      started=$(date -d "$(systemctl --user show "$unit" -p ActiveEnterTimestamp --value)" +%s 2>/dev/null || echo 0)
      floor=$(( last > started ? last : started ))
      age=$(( now - floor ))
      if (( age > STALL_SECS )); then
        notify "$unit is running but no progress in $((age/60))m — may be stuck" critical
      else
        echo "lane-watchdog: $unit healthy (progress $((age/60))m ago)"
      fi ;;
    *)
      echo "lane-watchdog: $unit state=$state (idle/finished — no alarm)" ;;
  esac
done
