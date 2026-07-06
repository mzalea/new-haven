# Seed Scanner Notes

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-05: Moved from root into `notes/` as side-track implementation reference.
> 2026-07-06: Compressed from implementation handoff into current workflow notes.
> 2026-07-06: Logged current BlueMap seed handoff and hunch-seed candidate.

This is background rationale. The active workflow lives in `scanner/README.md`.

Long conversation/history reference: `2026-07-05-seed-cycler-conversation-long-prompt.txt`.

## Development Log

2026-07-06:

- Prior Still Life BlueMap preview at `localhost:8101` was seed `889055962461284`.
- New hunch seed for deeper staged BlueMap review: `-2136452624894823129`.
- Low-detail wide map for the hunch seed exists at `preview-shots/worldgen-phase-1/-2136452624894823129.png`.
- Intent: use the lightweight map workflow for broad cuts, then stage BlueMap/Chunky renders only for seeds that look promising by geography.

## Current Phase 1 Flow

Phase 1 is geography only: find seeds with the right ocean/continent/island structure before judging detailed terrain feel, structures, loot, or spawn placement.

```text
scripts/seeds.txt
  -> scripts/seed-cycler-still-life.sh   (10k square scan, default)
  -> seed-test/still-life-scan-results/<seed>.json
  -> scripts/filter-seeds.py             (rank + auto-render passers)
  -> preview-shots/worldgen-phase-1/10k-radius/<seed>.png
  -> BlueMap only for finalists
```

## Phase Split

| Phase | Scope | Output |
|-------|-------|--------|
| 1 | Geography: ocean %, continents, islands, coastlines | ranked seeds + low-detail maps |
| 2 | Feel: biome/climate/rivers/terrain tuning on finalists | chosen stack settings |
| 3 | Polish: structures, loot, seasons, spawn, pregen | launch world |

Biome variety, spawn biome, and top biomes are recorded for context but are not Phase 1 score inputs.

## Phase 1 Gates

Current hard-filter thresholds live in `scripts/filter-seeds.py`:

| Gate | Current Value |
|------|---------------|
| Ocean coverage | `45 <= ocean_percent <= 62` |
| Region continent | largest continent blob `>= 25,000,000 block²` |
| Connected sea | largest single ocean body `>= 20%` of region |
| Islands | `island_count >= 2` |

Soft score is connectivity-led (biggest connected sea dominates), then edge-to-edge
span, deep ocean near spawn, and island count by presence (not proximity). Hard-filter
passers auto-render to `preview-shots/worldgen-phase-1/10k-radius/<seed>.png`.

Gold-star origin spawn is tracked separately. It is a bonus, not a gate and not part of the score.

## Scan Modes

Ranking scan (default — same 20k x 20k square used for review):

```bash
SCAN_RADIUS=10000 SCAN_SHAPE=square
```

Optional finalist wide scan (40k x 40k, ~3-4 min/seed, shows far continents):

```bash
SCAN_RADIUS=20000 SCAN_SHAPE=square
```

Guide frames mark cardinal distance from spawn to the box edge, one every 5k:

| Frame | Meaning |
|-------|---------|
| Grey | 5k from spawn (N/S/E/W) |
| Yellow | 10k from spawn |
| Orange | 15k from spawn |
| Red | 20k from spawn |

## Operational Notes

- Scans use `SEED`, not `LEVEL_SEED`.
- Scripts pass variables through `sudo env` because `sudo` strips environment variables.
- Still Life scans restore `server/datapacks/zz_new_haven_still_life_tuning` into each fresh world.
- Do not reorganize active `seed-test/`, `scanner/`, compose, or preview paths while jobs are running.
- Keep BlueMap for final confirmation; it is too slow for broad Phase 1 screening.
