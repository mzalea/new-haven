# STATUS — worldgen launch world

Worldgen climate/biome tuning for the locked launch world. **Phase 2 FINALIZED
and landed to `main`.** 40k×40k launch-world render baking (see below).

## Locked launch worldgen (applied to the real overlay)
- **Seed** `424015194276`, spawn/center `-15811, -2055`, 40k border. Still Life
  biomes on Lithosphere terrain. Geometry SHAPE locked (`continents.json` untouched).
- **Climate** = optimizer champion **iter-1707** (score 0.986): **109/109 biomes**,
  a cozy mediterranean+temperate spawn heart (low tan), frozen mountains banished
  to a far high range. Params: offset 0.14, mult 2.5, temp_xz 0.55, veg 0.3/2.55/0.11,
  uplift 0.12/1.08, temp_shape 0.53.
- **Islands** = `volcanic_islands` amplitude **2.2×** ("More" on the island scale):
  +5 deep-ocean islands (92→97), all 109 biomes held, every mainland coast + biome
  byte-identical (the `continents<-0.28` gate keeps it ocean-only).
- **Applied + reproducible:** `scripts/apply-final-worldgen.py` regenerates the
  overlay deterministically from the tracked bases (`orogeny-stock.json`,
  `volcanic-islands-base.json`); `--verify` confirms it. The overlay density JSONs
  themselves are gitignored (generated) — this script is the source of truth.

## Services
- Optimizer + curator **stopped and disabled** (tuning complete). Gallery
  `new-haven-finalist-server.service` (:8109) left up for review.
- Re-apply after any overlay drift: `python3 scripts/apply-final-worldgen.py --verify`.

## Tooling (all on this branch)
- `climate-score.py` (v12 objective: coverage + cozy-blend heart + warm near-spawn
  peaks + far-frozen coldfrontier) / `climate-optimize.py` (resumable hill-climb,
  bakes legible atlases per candidate).
- `curator-atlas.py` legible climate-family render; `bake-shortlist.py` top-unique
  picker; `island-experiment.py` + `build-island-scale.py` (the island-amplitude
  scale that chose 2.2×).
- Final world render: `preview-shots/worldgen-phase-1/finalists/FINAL-launch-world.png`;
  island scale: `finalists/island-scale.html`.

## Launch-world render (in progress)
- **Landed:** `feat/climate-tuner` (092a261), overlay applied to the real pack.
  Locked seed filled into INSTALL.md (88d8e75).
- **Baking now:** `server/render-launch-world.sh` — the still-life view server
  (`compose.still-life.yml`, container `new-haven-still-life-view`) generating a
  40k×40k window (radius 20000) centered on spawn `-15811, -2055` with Chunky,
  rendered flat in BlueMap on **:8101**. Runs detached; survives a session close.
- **Auto-resume:** Chunky `continueOnRestart: true` (bac6b1d) — a container/host
  restart resumes the task with no manual poke. Verified live.
- **Progress read:** `sudo docker exec new-haven-still-life-view rcon-cli "chunky progress"`
  (warm RCON first with a few `list` calls — fresh reads race to empty).
  Last seen ~31k chunks / 0.5%, ~15 cps, ETA ~4–5 days.
- **Control:** pause `chunky pause` / resume `chunky continue`; stop all
  `docker compose -f server/compose.still-life.yml down` (resumes on next boot).

## Next
1. Captain feel-pass on the rendered map at :8101 once the spawn region fills in.
2. When the 40k bake completes, decide keep/trim the render window vs the 40k border.
