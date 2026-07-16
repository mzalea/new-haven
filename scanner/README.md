# Seed Scanner

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-10: Clarified that the seed scanner now evaluates the Still Life + Lithosphere launch stack only; old Tectonic/Terralith scans are no longer active guidance.
> 2026-07-11: Marked broad Phase 1 scanning archived; current seed work is Phase 2 BlueMap/feel review from `seed-test/bluemap-queue.txt`.
> 2026-07-05: Updated long-form plan reference after moving side-track notes under `notes/`.
> 2026-07-06: Simplified Phase 1 workflow around ranked scanner results and lightweight geo maps.

Archived Phase 1 seed screening for the active New Haven worldgen stack: Still Life + Lithosphere plus `server/datapacks/zz_new_haven_still_life_tuning`.

Current seed selection has moved to Phase 2 BlueMap/feel review. Use this README
only if the finalist slate fails and broad scanning must resume.

The scanner starts a headless server, samples biome noise directly, writes one JSON result per seed, and shuts down. It does not generate chunks, BlueMap tiles, structures, or block renders.

Archived Phase 1 output is a ranked candidate list plus low-detail geography PNGs in `preview-shots/worldgen-phase-1/`. BlueMap is only for final confirmation.

## Goal

- Big connected oceans.
- Real continents.
- Sparse islands.
- Useful coastlines for a hand-placed home port.

## Layout

```text
scanner/                               NeoForge mod that samples biome noise
scripts/warmup-still-life.sh            one online cache build for Still Life
scripts/seed-cycler-still-life.sh       offline multi-seed scanner
scripts/filter-seeds.py                 rank/filter JSON results
scripts/render-seed-map.py              render one scanner JSON to PNG
scripts/render-seed-maps.sh             batch wide scans + PNGs from a seed list
seed-test/still-life-scan-results/      5k ranking JSONs
seed-test/still-life-scan-results-wide/ 20k preview JSONs
preview-shots/worldgen-phase-1/         Phase 1 review images
```

## Archived Workflow

Build the scanner:

```bash
cd scanner
./gradlew jar
cd ..
```

Warm the Still Life cache once with network access:

```bash
bash scripts/warmup-still-life.sh
```

Run offline scans:

```bash
SLOTS=2 RESULTS=seed-test/still-life-scan-results bash scripts/seed-cycler-still-life.sh scripts/seeds.txt
```

Rank results:

```bash
RESULTS_DIR=seed-test/still-life-scan-results python3 scripts/filter-seeds.py
```

`filter-seeds.py` auto-renders every hard-filter passer to a wide geo PNG in
`preview-shots/worldgen-phase-1/10k-radius/<seed>.png` — no manual step, and no
re-scan (it renders the scan JSON straight through the lightweight renderer). Set
`RENDER=0` to skip, or `RENDER_DIR=...` to redirect. `render-seed-maps.sh` remains
for ad-hoc wide maps of an arbitrary seed list.

Use BlueMap only after the low-detail maps have narrowed the list:

```bash
bash server/view-still-life-seed.sh <finalist-seed>
```

## Scan Modes

Ranking scans now default to a 20k x 20k square (10k radius). The vision's
qualities — big continents, one connected sea, sparse islands at sailing distance
— only become legible at this scale, so ranking and preview use the same scan:

```bash
SCAN_RADIUS=10000 SCAN_SHAPE=square   # default
```

Optional wide review of a finalist (slower, ~3-4 min/seed, shows far continents):

```bash
SCAN_RADIUS=20000 SCAN_SHAPE=square   # 40k x 40k
```

Renderer guide frames mark CARDINAL distance from spawn to the box edge (N/S/E/W),
one box every 5k: grey = 5k, yellow = 10k, orange = 15k, red = 20k. Boxes beyond
the scan radius simply clip off-canvas.

## Archived Hard-filter Gates

Archived Phase 1 thresholds live at the top of `scripts/filter-seeds.py`:

| Gate | Value | Why |
|------|-------|-----|
| Ocean coverage | `45 <= ocean% <= 62` | roughly even, slight sea lean |
| Region continent | biggest blob `>= 25,000,000 block²` | real continent, not a 1km speck |
| Connected sea | biggest single ocean body `>= 20%` of region | one navigable sea, not scattered bays |
| Islands | `island_count >= 2` | sparse islands present |

Soft score is connectivity-led: largest connected sea (dominant), edge-to-edge
span bonus, deep ocean near spawn, island count by PRESENCE (not proximity —
sparse-at-distance is on-vision), and a de-emphasized coastline term.

## Output

Each result file contains geography metrics, land blobs, top biomes, and compact grid rows:

```json
{
  "seed": 1234567890,
  "scan_radius": 5000,
  "scan_shape": "circle",
  "resolution": 64,
  "ocean_percent": 51.4,
  "spawn_is_continent": true,
  "island_count": 5,
  "coastline_score": 0.07,
  "deep_ocean_near_spawn": true,
  "grid": {"side": 157, "rows": ["  OOD...", "  OOL..."]}
}
```

## Constraints

- The scan world must match the worldgen stack being evaluated.
- Still Life scans must include `server/datapacks/zz_new_haven_still_life_tuning`.
- Do not compare archived results against the retired Tectonic/Terralith/Terratonic stack when tuning the final seed.
- `SEED` is the correct itzg variable; `LEVEL_SEED` is ignored.
- `sudo` strips environment variables, so scripts pass compose variables through `sudo env`.

## Notes

- `../notes/seed-scanner-plan.md` is archived rationale; `../workstreams.md` is the current lane state.
- Archived filter thresholds live at the top of `scripts/filter-seeds.py`.
