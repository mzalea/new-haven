# Session Reset Handoff — 2026-07-11

Purpose: recover cleanly after the model/session limit resets around 04:40.

## Resume Order

1. Hearthfolk / village-mod lanes only, using Claude Fable.
2. `mate` — reconcile after the Hearthfolk lane status is known.
3. Do not resume seed or non-village lanes unless the captain changes priority.

## Village-Mod Lanes To Continue

- `new-haven:feat/hearthfolk-brain-authority` → `~/worktrees/feat/hearthfolk-brain-authority`
- `new-haven:feat/hearthfolk-home-pairing` → `~/worktrees/feat/hearthfolk-home-pairing`
- `new-haven:feat/hearthfolk-residents` → `~/worktrees/feat/hearthfolk-residents`

Resume command from each lane directory if the pane is idle:

```bash
claude --model fable --continue "Read .lane-brief.md and continue from the current files. Use Claude Fable."
```

If `--continue` cannot find a previous session, start fresh in the same directory:

```bash
claude --model fable "Read .lane-brief.md and continue from the current files. Use Claude Fable."
```

Expected lane outcome:
- Continue only village-mod / Hearthfolk work.
- Preserve each lane's existing dirty worktree changes.
- Close out or leave factual blockers in the lane's docs per `.lane-brief.md`.

## Idle Lane Windows Restored

These windows exist so agents can resume in-place after reset; no agents were launched:

- `new-haven:lane-04-create` → `~/worktrees/lane-04-create`
- `new-haven:lane-09-client-profile` → `~/worktrees/lane-09-client-profile`
- `new-haven:lane-02-aquaculture-surface` → `~/worktrees/lane-02-aquaculture-surface`
- `new-haven:lane-07-animals` → `~/worktrees/lane-07-animals`
- `new-haven:feat/hearthfolk-brain-authority` → `~/worktrees/feat/hearthfolk-brain-authority`
- `new-haven:feat/hearthfolk-home-pairing` → `~/worktrees/feat/hearthfolk-home-pairing`
- `new-haven:feat/hearthfolk-residents` → `~/worktrees/feat/hearthfolk-residents`

## Stopped Due To Correction

- `new-haven:feat/seed-review-scale` was interrupted because the captain corrected priority to village-mod lanes only.
- The stale `new-haven:opencode` pane in a deleted `feat/hearthfolk-farmer` path was interrupted for the same reason; do not resume from that deleted path.

## First Check After Reset

Run:

```bash
ship-cockpit status
tmux list-windows -a -F '#{session_name}:#{window_index} #{window_name} #{pane_current_path} #{pane_current_command}'
```

Then resume only the Hearthfolk / village-mod lanes unless the captain changes priority.
