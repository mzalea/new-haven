# STATUS — climate tuner (branch `feat/climate-tuner`)

Current state of the worldgen climate/biome tuning for the locked launch world.

## Status line
Pure-noise climate optimizer is **running as a systemd `--user` service**,
hill-climbing the temperature/vegetation noise for seed `424015194276` at the
locked spawn `-15811,-2055` (40k border). Geometry is locked; only climate paint
changes. Awaiting: enough candidates to pick a favorite by eye.

## Built + verified
- Scanner emits scan-center offset (`CENTER_X/Z`), a temperature-band climate
  grid, a per-cell biome grid (real still_life biomes + own colors), and the
  world's possible-biome set. `render-seed-map.py --mode climate|biome`.
- `climate-score.py` — objective = pin-match (0.5) + naturalness (0.25) +
  biome coverage (0.25). `climate-optimize.py` — resumable hill-climb; renders +
  keeps every candidate; restores baseline overlay on exit/SIGTERM (verified).
- Pages (served by `new-haven-finalist-server.service` on :8109):
  `phase2.html`, `climate-options.html` (5 fixed variants), `climate-tuner.html`
  (drop pins → `/api/markers`), `climate-optimizer.html` (live ranked gallery).
- Services active + enabled + linger on: `new-haven-climate-optimizer.service`,
  `new-haven-finalist-server.service`.
- Measured (baseline): 109 possible biomes, ~72 in window; ~9–10 distinct biomes
  per 25-min (~8.4k-block) run; ~79% of land in biomes ≥512b wide.

## Next up (resume here)
1. Let the optimizer run; browse http://localhost:8109/finalists/climate-optimizer.html
2. Pick a favorite candidate → read its params from the leaderboard entry.
3. Apply chosen params to the real overlay (`server/datapacks/zz_new_haven_still_life_tuning`)
   permanently, then stop the service.

## Open threads / decisions
- Directional pins are honored only coarsely (global noise, no coordinate input).
  Escalation path if the compromise isn't enough: a small coordinate-reading
  density function (tier 2, ships as a worldgen mod). User chose tier 1 for now.
- Coverage vs. naturalness tension: cranking coverage → confetti. Currently
  weighted 0.25. One-number change if the mix feels off.
- Optional: add a "target biomes-per-25-min-run" term to the objective.
- `index.html`/`center.html` in finalists/ are pre-existing untracked tooling
  (nav links to index.html) — not committed on this branch.

## Resume / control commands
```
systemctl --user status new-haven-climate-optimizer.service
journalctl --user -u new-haven-climate-optimizer.service -f     # per-iter score/coverage/params
systemctl --user stop new-haven-climate-optimizer.service        # stops loop, restores overlay
```
Not yet landed: `feat/climate-tuner` is committed but not merged (lane path per
MERGE-QUEUE.md / lane-land.sh when ready).
