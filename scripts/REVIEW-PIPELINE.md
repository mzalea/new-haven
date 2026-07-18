# Seed Review Pipeline — runbook

Active state: Phase 1 is archived; Phase 2 is BlueMap/feel review of the staged
finalists in `.run/seed-test/bluemap-queue.txt`.

## Current Handoff

| Seed | Role | Why It Advanced |
|------|------|-----------------|
| `36355286185` | Top contender | Fjordlands: best human/AI alignment, bays/inlets/lake detail, climate star |
| `89` | Top contender | Scattered Crown: strongest island-expedition spread, climate star |
| `1856` | Top contender | Skerry Chain: water-living/sheltered-strait candidate |
| `424015194276` | Bonus | Crossroads Isle: dark-horse favorite with strong channel geometry |

Next checks:
- BlueMap each finalist.
- Compare real terrain feel, climate transitions, island/coast scale, and long-voyage longevity.
- Pick the seed, then choose home-port spawn, world border, and pregen radius.

Do not resume the broad hunt unless all finalists fail in BlueMap.

## Phase 1 Audit Trail

| Item | Record |
|------|--------|
| Stack evaluated | Still Life + Lithosphere + `zz_new_haven_still_life_tuning` |
| Retired path | Tectonic/Terralith/Terratonic and related launch guidance |
| Stop point | Hunt stopped at 1806/3000 seeds scanned |
| Rendered evidence | 437 low-detail keepers in `archive/preview-shots/worldgen-phase-1/live/` |
| Phase 2 filter | `scripts/phase2-filter.py` p2v1: 437 keepers → 95 passers |
| AI review | 30/95 passers reviewed before finalist selection |
| Output | Four-seed BlueMap slate plus two archived backups |

Why this is enough: Phase 1 produced multiple seeds that satisfy the ocean-forward
geometry target and have human/AI agreement. More broad scanning is lower-value
than inspecting real terrain, climate feel, and spawn/home-port options.

Archived backups: `-334218630934036477` and `618816946189`, especially if the
final world-border target expands beyond the 15k ring.

## Archived Scoring (border-scale)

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

## Archived Phase 2 Gate + AI Flow (`scripts/phase2-filter.py`)

Phase 1 scores raw geography; phase 2 makes the VISION's requirements hard
gates over the already-rendered keepers in `live/`, then stores per-seed AI
ratings with pros/cons. Run it on demand (it is not part of the streaming
watcher) and **rerun it after any `--rerank`**.

```bash
python3 scripts/phase2-filter.py                 # gate all live tiles → seed-reviews.json + gallery chips
python3 scripts/phase2-filter.py --ai-manifest   # shortlist (seed, tile, metrics) for the AI batch review
python3 scripts/phase2-filter.py --ai-ingest F   # merge AI rating fragments back in
```

Hard gates (`p2v1`, thresholds tuned on the 437-keeper 2026-07-06 snapshot;
constants at the top of the script): sea reaches the 5k home box · harbor_frac
≥ 0.02 · deep_frac ≥ 0.10 · natural_border ≥ 0.55 · 5–14 voyage islands ·
warm-ocean share > 0 · spawn biome not always-winter/desert · biome variety ≥ 3.

**Cold water is advisory, not a gate**: top-10 `top_biomes` truncation hides
small shares (both early human keeps show 0 cold despite passing everything
else), and it is the check most exposed to a temperature-noise retune. Cold and
arctic shares are recorded per seed; the AI pass ranks cold-capable seeds up.
Climate gates test CAPACITY (shares/spread) for the final biome list — the
still_life:* identities are a scaffold; the seeded climate field is what
persists across a biome-set swap.

Gate results never hide a tile — they drive the filter dropdown (default view
is `phase2 pass`; `phase2 fail` and `show: all` still list everything, and
per-seed gate detail lives in `seed-reviews.json`). Cards lead with the AI
rating + description (notes, pros/cons) and sort AI-best-first; 🌡⭐ = climate
works as-generated, 🔬 = AI recommends BlueMap. Ratings land on the page at
the gallery regen `--ai-ingest` already runs (reload to see them);
`GET /api/reviews` exists for curl/scripting.

Data ownership: `live/seed-reviews.json` is machine-written (gate metrics by
the filter, `ai_*` fields by `--ai-ingest`); human verdicts stay in
`live/seed-feedback.json`. The AI never writes `bluemap-queue.txt` — it sets a
`bluemap` recommendation flag and the human confirms via 🔬.

Before each AI batch: read `archive/notes/seed-taste.md` if it exists (generated by
`tune-taste.py --calibrate` from the user's gallery notes) and apply its rubric
nudges; walk seeds in `taste_score` order when `--fit` has run.

AI review voice (calibrated 2026-07-06): DRAMATIC and player-facing. `ai_notes`
leads the card, so it opens with the world's identity in caps ("THE LONE
HOMELAND — one island nation, infinite horizons") followed by who it's for.
`pros` entries start "LOVE IT — <player type>:" and `cons` start "MAY BOUNCE —
<player type>:" so a skim tells you instantly what kind of world it is and
which players will love or skip it. Speak in the pack's lane fantasies,
never generic map-review terms. Judge each map as: can the sail-out/fish/return
loop fit the 25-min day from the home port · does the expedition slate stay fun
(varied bearings, destinations not specks, no single compass heading) · does
the home box hold a real market-square harbor town (lanes 06-08) · is there
rail country for lane 04 · do monuments/deep catch sit in the day-loop range ·
does the world END in ocean or just get cut. "Shipping lanes" and similar
non-New-Haven framings are off-voice.

Base rating is GEOMETRY ONLY (/100): sea shape & daily loop 35 · expedition
slate 30 · border justification 20 · hazards 15. Anything retunable is
NON-BLOCKING and never in the base score. Climate is the big retunable:
temperature noise (`zz_new_haven_still_life_tuning` overrides
`minecraft:worldgen/noise/temperature.json`) is independent of the lithosphere
terrain noises, so climate bands can be retuned PACK-WIDE without moving any
land — geometry flaws are forever, temp-band flaws are dials. Instead of
scoring it, award the 🌡⭐ climate star (`climate_star` field, mirrors the ⭐
gold-star pattern): as-generated warm share ≥ 10 AND cold share ≥ 5 — the full
fishing ladder incl. ice fishing works with no retune. Arctic presence is
worth a note, not a number.

BlueMap finalist checklist (climate feel is decided HERE, not from flat tiles):
1. each major voyage island has a distinct biome identity but sits in its
   neighbors' climate band (kindred, not random);
2. biome patches near the home region are large enough to build a whole
   settlement inside one biome;
3. any 5k sail crosses gradual temperature transitions, not stripes.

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

Review IS the phase-2 + AI flow now — keep/maybe/pass verdicts are retired
(legacy verdicts in seed-feedback.json still count as reviewed for
backpressure). The human decisions left are notes and the 🔬 BlueMap queue.

**Notes are training data.** Start a note with `+` (love) or `-` (nope); a 🔬
mark counts as a strong `+`. Then `scripts/tune-taste.py` turns them into
signal:

```bash
python3 scripts/tune-taste.py               # label inventory — what's possible yet
python3 scripts/tune-taste.py --calibrate   # ~5+ notes: claude -p infers your taste →
                                            #   archive/notes/seed-taste.md (AI batches read it)
                                            #   + flags ratings that conflict with it
python3 scripts/tune-taste.py --fit         # 15+ signed labels: tiny logistic model over
                                            #   the phase-2 metrics writes taste_score per
                                            #   seed — ranks UNREVIEWED shortlist seeds by
                                            #   predicted taste for the next AI batch
```

Loop: browse → note/mark → `--calibrate` (and `--fit` once labels grow) →
next AI batch reads `archive/notes/seed-taste.md` and walks the shortlist in
taste_score order. Model weights land in `live/taste-model.json` so the fit
is inspectable; more labels = sharper model.

- **🔬** (or key `b`) queues the seed for BlueMap; **notes** textarea per card.
- `j` / `k` move between cards, click map or `Enter` to zoom.
- AI-best-first sort; default filter is the phase-2 shortlist. New tiles
  auto-append every 20s.
- Scanner backpressure drains when `phase2-filter.py` gates new tiles
  (see `queue-depth.py`), not by hand-rating.

Notes → `archive/preview-shots/worldgen-phase-1/live/seed-feedback.json`
BlueMap marks → `.run/seed-test/bluemap-queue.txt`

## Config (env overrides for hunt-ctl start)

| var | default | meaning |
|-----|---------|---------|
| `SLOTS` | 4 | parallel warm scan servers (~3G RAM each) |
| `SCAN_RADIUS` | 20000 | ±20k maps (40k-wide, 4 guide boxes at 5/10/15/20k). 10000 = ±10k, 4× faster |
| `MAX_QUEUE` | 500 | scanner pauses when this many UN-reviewed tiles wait; rating frees slots |
| `KEEPER_MIN` | 88 | min score to render a tile (border-scale: pass median ~83, 88 = standouts; the 2026-07-06 overnight run uses 85 for a wider ~500-tile harvest) |
| `BORDER_R` | 15000 | playable-ring radius all scoring is computed inside |
| `RESULTS` | .run/seed-test/hunt-2026-07-05-40k | scan JSON output dir |
| `PORT` | 8109 | gallery port |

Warm scan is ~60s/seed at radius 20000 (~22s at 10000). Boot is paid once per slot.

## Notes / gaps

- BlueMap render **worker** not built yet — 🔬 only queues seeds.
- Broad Phase 1 scan stopped at 1806/3000 seeds; do not resume by default.
- Do NOT `rm` the `live/` folder — it holds tiles + `seed-feedback.json`.
- Long runs should move to `systemd --user` units (see AGENTS.md) rather than nohup.
