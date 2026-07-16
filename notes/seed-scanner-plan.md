# Seed Scanner Notes

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-05: Moved from root into `notes/` as side-track implementation reference.
> 2026-07-06: Compressed from implementation handoff into current workflow notes.
> 2026-07-06: Logged current BlueMap seed handoff and hunch-seed candidate.
> 2026-07-11: Archived the broad Phase 1 hunt; active work is now Phase 2 BlueMap/feel review of the chosen finalist slate.

This is background rationale and archive material. The current seed-lane state
lives in `workstreams.md`; the operational runbook lives in
`scripts/REVIEW-PIPELINE.md`.

Long conversation/history reference: `2026-07-05-seed-cycler-conversation-long-prompt.txt`.

## Development Log

2026-07-06:

- Prior Still Life BlueMap preview at `localhost:8101` was seed `889055962461284`.
- New hunch seed for deeper staged BlueMap review: `-2136452624894823129`.
- Low-detail wide map for the hunch seed exists at `preview-shots/worldgen-phase-1/-2136452624894823129.png`.
- Intent: use the lightweight map workflow for broad cuts, then stage BlueMap/Chunky renders only for seeds that look promising by geography.

## Current Phase 2 Slate

Phase 1 is complete enough for launch selection. The broad hunt stopped at
1806/3000 scanned seeds, with 437 rendered keepers, 95 phase-2 passers, and 30
AI-reviewed candidates. Do not resume the broad hunt unless the finalists fail
in BlueMap.

| Seed | Role | Why It Advanced |
|------|------|-----------------|
| `36355286185` | Top contender | Fjordlands: best human/AI alignment, bays/inlets/lake detail, climate star |
| `89` | Top contender | Scattered Crown: many islands, strong seafaring/exploration longevity, climate star |
| `1856` | Top contender | Skerry Chain: water-living/sheltered-strait candidate with strong southern ocean |
| `424015194276` | Bonus | Crossroads Isle: dark-horse human favorite with strong channel geometry |

Archived backups: `-334218630934036477` and `618816946189`, especially if the
world-border target grows beyond the 15k ring.

## Phase 1 Audit Trail

| Step | Result |
|------|--------|
| Stack narrowed | Still Life + Lithosphere became the launch path; Tectonic/Terralith/Terratonic retired |
| Overlay fixed for screening | `server/datapacks/zz_new_haven_still_life_tuning` was the only active tuning layer |
| Scoring rebuilt | Border-scale v2: 15k playable ring, 2k-10k voyage islands, natural border, deep band, continental coasts |
| Hunt stopped | 1806/3000 seeds scanned; scanner/watcher/gallery stopped |
| Evidence set | 437 rendered keepers in `preview-shots/worldgen-phase-1/live/` |
| Phase 2 gate | 95 seeds passed p2v1 vision gates |
| AI review | 30 passers reviewed; enough to pick a finalist slate |
| Final handoff | `seed-test/bluemap-queue.txt` contains `36355286185`, `89`, `1856`, `424015194276` |

Phase 1 answered the geography question. Phase 2 answers the lived-world question:
terrain feel, climate transitions, home-port spawn, and whether the long-voyage
fantasy holds up in BlueMap.

## Archived Phase 1 Flow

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

Archived hard-filter thresholds live in `scripts/filter-seeds.py`:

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
- Do not reorganize `seed-test/`, `scanner/`, compose, or preview paths; they are archived evidence and may be reused if finalists fail.
- Keep BlueMap for final confirmation; it is too slow for broad Phase 1 screening.
- Current BlueMap handoff list is `seed-test/bluemap-queue.txt`.
