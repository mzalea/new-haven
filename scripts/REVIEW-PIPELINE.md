# Seed Review Pipeline — runbook

Phase-1 geometry hunt with a live browser review gallery.
Flow: `N warm scan slots → keeper watcher → gallery server (http://localhost:8109)`.

## Scoring (border-scale)

`scripts/filter-seeds.py` gates and scores each scan INSIDE the playable ring
(`BORDER_R`, default 15000) rather than the raw ±20k extent — the criteria encode
the pack docs (SEA_SPEC §11 voyage bands, Lane 02 boat pace, SURVIVAL_SPEC §5.1
day length): biggest connected ring sea, islands in the 2k-10k expedition band
(peaked, sparse-is-good), a natural border (open ocean at the max horizons),
deep water inside 10k, 2-4 continental coasts, and a home-port shoreline.
Pass median is ~83/100; the keeper bar (`KEEPER_MIN`, default 88) renders
standouts only.

`--rerank` re-scores every scan in `RESULTS_DIR` and brings `live/` in line:
tiles are renamed to their new `s###_` prefix (hard-filter fails sink to
`s000_`, nothing is deleted), newly-clearing seeds get rendered, and the
gallery regenerates. Ratings survive — feedback keys off the seed.

## Tile versioning

Tile filenames embed the scorer generation that SELECTED the map —
`s092_v2_<seed>.png` — and the gallery shows it as a chip on each card.
`v1` = region-scale scoring (selected before the border-scale rebuild; scores
were re-tagged by `--rerank` but the tile predates the criteria), `v2` =
border-scale scoring (`SCORER_VERSION` in `scripts/filter-seeds.py`). Bump
`SCORER_VERSION` whenever the criteria change enough that old selections
shouldn't be trusted at face value, then `--rerank` — existing tiles keep
their original version label so you can always tell which generation of the
filter put a map in front of you.

## Start / stop / status

```bash
scripts/hunt-ctl.sh start     # launch scan slots + watcher + gallery server
scripts/hunt-ctl.sh status    # what's running, scanned count, queue depth
scripts/hunt-ctl.sh stop      # kill everything + down the scan containers
scripts/hunt-ctl.sh open      # open the gallery in a browser
```

`status` is read-only and safe to run anytime. `status`/`stop` match on process
names, so they also manage a run started by hand (not just via `start`). `start`
refuses if any piece is already up. Env overrides (below) apply to `start`; `stop`
uses `SLOTS` to know how many slot containers to down.

## Review

Open **http://localhost:8109/** — NOT the `file://` page. (On `file://` feedback saves
only to that browser's local storage and won't persist; the server writes it to disk.)

- **keep / maybe / pass** (or keys `1` / `2` / `3`) — tags the tile; it STAYS visible.
- **notes** textarea, **🔬** queues the seed for BlueMap, click map or `Enter` to zoom.
- `j` / `k` move between cards. New tiles auto-append every 20s.
- Best-first by score. Reload (F5) to re-sort.

Feedback → `preview-shots/worldgen-phase-1/live/seed-feedback.json`
Kept tiles also copied to `preview-shots/worldgen-phase-1/keepers/`
BlueMap marks → `seed-test/bluemap-queue.txt`

## Config (env overrides for hunt-ctl start)

| var | default | meaning |
|-----|---------|---------|
| `SLOTS` | 4 | parallel warm scan servers (~3G RAM each) |
| `SCAN_RADIUS` | 20000 | ±20k maps (40k-wide, 4 guide boxes at 5/10/15/20k). 10000 = ±10k, 4× faster |
| `MAX_QUEUE` | 500 | scanner pauses when this many UN-reviewed tiles wait; rating frees slots |
| `KEEPER_MIN` | 88 | min score to render a tile (border-scale: pass median ~83, 88 = standouts; the 2026-07-06 overnight run uses 85 for a wider ~500-tile harvest) |
| `BORDER_R` | 15000 | playable-ring radius all scoring is computed inside |
| `RESULTS` | seed-test/hunt-2026-07-05-40k | scan JSON output dir |
| `PORT` | 8109 | gallery port |

Warm scan is ~60s/seed at radius 20000 (~22s at 10000). Boot is paid once per slot.

## Notes / gaps

- BlueMap render **worker** not built yet — 🔬 only queues seeds.
- Do NOT `rm` the `live/` folder — it holds tiles + `seed-feedback.json`.
- Long runs should move to `systemd --user` units (see AGENTS.md) rather than nohup.
