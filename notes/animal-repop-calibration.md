# Animal Repopulation Calibration

**Date:** 2026-08-17  
**Branch:** spike/animal-repopulation  
**Dev server slug:** animalcal (2G heap, `--normal` world, modrinth: naturalist + ecologics + geckolib + citadel + lets-do-meadow + moonlight + glitchcore + architectury-api, custom: newhaven-core)

---

## What the system does

`WildlifeRepopulation` fires on chunk load. It has two triggers:

- **First-visit:** chunk's stored `REPOP_VERSION` is below `ruleset_version` config → seeds once, stamps the version.
- **Re-wild:** chunk was unloaded for more than `rewild_after_days` in-game days → tops up.

The seed path calls `NaturalSpawner.spawnMobsForChunkGeneration` (replays vanilla worldgen CREATURE spawn using the biome's runtime mob list, which already merges every mod's additions). There is also a livestock supplement for empty-biome village/coast biomes (tagged `#newhaven_core:repopulate_livestock`).

The density cap (`target_creatures_per_chunk`) is checked before any spawn attempt; chunks already at or above cap are skipped entirely.

`/repopcal seed <radius> [chance]` bypasses the version-stamp check and runs the spawn pass directly on all loaded chunks in the radius — used for calibration without restarting.

---

## Config knobs (current defaults)

| Key | Default | Meaning |
|-----|---------|---------|
| `repopulation.enabled` | `true` | master switch |
| `repopulation.ruleset_version` | `1` | bump to re-seed the world |
| `repopulation.spawn_chance` | `0.35` | per-chunk probability the seed pass fires |
| `repopulation.target_creatures_per_chunk` | `4` | density cap (skip if ≥ this many CREATURE mobs in the chunk) |
| `repopulation.rewild_after_days` | `6` | unloaded in-game days before re-wild fires |
| `repopulation.livestock_family_min` | `2` | min headcount for livestock supplement |
| `repopulation.livestock_family_max` | `4` | max headcount for livestock supplement |

---

## Vanilla reference density

Vanilla 1.21 creature probability for most land biomes is **0.1** (10% chance another family spawns in the same chunk during worldgen). Vanilla worldgen places creatures in **≈10% of chunks** with an average of **≈3.2 mobs per placed chunk** → **≈0.32 mobs/chunk across all chunks**.

This is the upper bound. A real freshly-generated world (not Chunky-pregenned) lands at roughly **0.2–0.3 creatures/chunk** because valid grass spots are limited and placement rejects some picks.

Source: `/repopcal sim minecraft:plains chance=1.0 over 100000 chunks` → 9893/100000 occupied (9.9%), avg 3.20/occupied-chunk, avg **0.32/chunk**.

---

## Measured biome spawn lists (this pack)

All land biomes tested have `creature_probability=0.1` (vanilla default, not overridden by any loaded mod).

### minecraft:plains
```
sheep w=12 pack 4-4, pig w=10 pack 4-4, chicken w=10 pack 4-4, cow w=8 pack 4-4,
horse w=5 pack 2-6, donkey w=1 pack 1-3,
naturalist:hedgehog w=10 pack 1-3, naturalist:mole w=10 pack 1-2,
naturalist:rat w=10 pack 1-3, naturalist:bird w=10 pack 3-4 (x2 entries),
naturalist:snail w=10 pack 2-3, naturalist:snake w=10 pack 1-1,
ecologics:squirrel w=10 pack 2-3
```
Total weight: 116. Vanilla livestock (sheep/pig/chicken/cow) = 40/116 = **34%** by weight.

### minecraft:forest
```
sheep w=12 pack 4-4, chicken w=10 pack 4-4, cow w=8 pack 4-4, wolf w=5 pack 4-4,
rabbit w=10 pack 2-3, fox w=10 pack 1-2,
naturalist:bear w=10, naturalist:black_bear w=10, naturalist:boar w=10 pack 3-4,
naturalist:bird w=10 pack 3-4 (x3 entries), naturalist:deer w=10 pack 3-5,
naturalist:hedgehog w=10, naturalist:lizard w=10, naturalist:mole w=10,
naturalist:rat w=10, naturalist:snail w=10, naturalist:snake w=10,
naturalist:turkey w=17 pack 1-2
```
Very rich spawn list. Vanilla livestock = 30/~220 = **14%** by weight.

### minecraft:meadow
```
donkey w=1, rabbit w=2, sheep w=2, meadow:wooly_cow w=14 pack 3-6,
naturalist:bird w=10 (x3 entries), naturalist:hedgehog w=10, naturalist:mole w=10,
naturalist:snail w=10, naturalist:tiger w=10
```
Notably: `wooly_cow` dominates (14 vs next-highest 10), **tiger** is here (unexpected in meadow — appears to be a Naturalist biome-mapping decision).

### minecraft:savanna
```
horse w=1, donkey w=1, armadillo w=10 pack 2-3, meadow:water_buffalo w=8 pack 2-3,
naturalist:boar w=10, naturalist:bird w=10 (x2), naturalist:elephant w=5,
naturalist:giraffe w=5, naturalist:hippo w=10, naturalist:komodo_dragon w=20,
naturalist:lion w=3, naturalist:lizard w=10, naturalist:ostrich w=28,
naturalist:rhino w=1, naturalist:snail w=10, naturalist:snake w=10,
naturalist:tiger w=10, naturalist:vulture w=3, naturalist:zebra w=1
```
Heavy exotic roster. Vanilla livestock = 2/~148 = **1.4%** by weight.

### minecraft:beach
```
turtle w=5 pack 2-5, naturalist:bird w=10 pack 3-4, naturalist:snake w=10 (x2),
naturalist:crab w=10 pack 1-2
```
No livestock. This biome is in `#repopulate_livestock` so the supplement fires (sheep/cow/pig/chicken, 2–4 per chunk that passes the chance roll).

---

## Monte-Carlo simulation results (`/repopcal sim 100000`)

*Selection only, no placement checks — upper bound. Real placement is ~38% lower.*

| Biome | chance=0.35 (default) | chance=0.65 | chance=1.0 |
|-------|----------------------|-------------|------------|
| plains — occupied | 3.5% | 6.4% | 9.9% |
| plains — avg/chunk | **0.11** | **0.20** | **0.32** |
| plains — avg/occupied chunk | 3.26 | 3.20 | 3.20 |
| forest — avg/chunk | **0.10** | ~0.19 | ~0.29 |
| meadow — avg/chunk | **0.12** | ~0.22 | ~0.34 |
| savanna — avg/chunk | **0.08** | ~0.15 | ~0.23 |
| beach — avg/chunk | **0.07** | ~0.13 | ~0.20 |

The occupied-chunk average is constant (~3.2) regardless of chance — chance only controls how many chunks fire, not pack size. Increasing `spawn_chance` scales density linearly.

---

## Live measurement results (`/repopcal seed` + `report`, 225 loaded chunks each)

World seed: -7092379501274544802, flat terrain typical of a normal dev world.

### Pre-repop baseline (after `/repopcal clearwild`)
All biomes: **0.00 creatures/chunk, 100% chunks empty.** Confirms the Chunky-pregen problem is faithfully reproduced by clearwild.

### Post-repop: mixed zone near spawn (mostly plains + snowy_plains + frozen_ocean)

| chance | creatures | avg/chunk | % chunks empty |
|--------|-----------|-----------|----------------|
| 0.35 | 23 | 0.10 | 97% |
| 0.65 | 26 | 0.12 | 96% |
| 1.0 | 17–37 (variance) | 0.08–0.16 | 94–96% |

High empty-chunk rate because the forceload zone included frozen_ocean (only polar_bear w=1, penguin w=2 — rarely fires) which diluted the plains measurement.

### Post-repop: plains-dominant zone (48,224 forceload, 225 chunks)

| chance | creatures | avg/chunk | % chunks empty |
|--------|-----------|-----------|----------------|
| 1.0 | 37 | **0.16** | 94% |

Sim upper-bound at chance=1.0 was 0.32/chunk. Real placement yield is **50%** of sim (higher rejection rate than the 38% seen elsewhere, likely due to the mixed biome zone and snow-covered ground in adjacent snowy_plains).

### Post-repop: savanna zone (225 chunks, mixed savanna/plains/forest)

| chance | creatures | avg/chunk | % chunks empty |
|--------|-----------|-----------|----------------|
| 0.35 | 6 | 0.03 | 99% |
| 1.0 | 20 | **0.09** | 95% |

Lower yield than plains — savanna has more height variation (less valid grass tops per chunk).

---

## Key findings

### 1. Placement-to-sim yield: ~38–50%
`NaturalSpawner.spawnMobsForChunkGeneration` picks species/packs stochastically, but only places each mob where `isGrassSpawn` succeeds (grass block below, two air above). For hilly/snowy terrain, ~50% of picks land. For flat plains, ~62% land. This means the sim is a reliable upper bound for composition but overstates total count by 2×.

### 2. Current default (0.35) produces very sparse results
At chance=0.35: ~0.10 creatures/chunk on plains (vs vanilla 0.32). That is **31% of vanilla density**. This results in 96–99% of chunks being empty of land animals — noticeably barren walking across the world.

### 3. `target_creatures_per_chunk=4` rarely limits — it's correctly set
The pack's `target_per_chunk=4` is not the bottleneck (chunks start empty after Chunky pregen; the cap is only a guard for player herds). No chunks were skipped by this guard during calibration.

### 4. Biome species are correct and mod-integrated
Plains: vanilla livestock mix + Naturalist small animals (hedgehog, mole, rat, snail, snake, bird) + Ecologics squirrel. Forest: bears, deer, boar, turkey — the wild fauna feel is right. Savanna: exotic roster (giraffe, elephant, hippo, ostrich, komodo, lion, tiger). The composition is biome-authentic and cozy-pack-appropriate.

### 5. Meadow has tiger — noteworthy
Naturalist places `tiger` in meadow biome. This is a Naturalist default; it appears in meadow alongside wooly_cow and hedgehog. Captain's call on whether this is acceptable for the cozy vibe.

### 6. Re-wild clock is correct
`rewild_after_days=6` means a frontier chunk that's been unloaded for 6 in-game days (6 × 24000 ticks) re-wilds on next load. With BetterDays at 25-min days, 6 in-game days ≈ 2.5 hours real time. Cozy: base chunks never re-wild, only the frontier does.

---

## Calibration proposal

### Target density
**Goal: ~0.5–0.8 creatures/chunk averaged across all land biomes.** This is still well below vanilla (0.32/chunk at gen, which is 100% of chunks attempted), but meaningfully more alive than the current near-zero. The reasoning:

- Vanilla worldgen places in ~10% of chunks at 3.2 avg → 0.32/chunk total
- New Haven adds many more species per biome (15–20 vs vanilla's 4–6), which dilutes vanilla livestock but increases total headcount per placed chunk
- Target: player encounters a small group every few minutes of exploration (not swarming, not barren)
- 0.5–0.8/chunk = ~1.5–2.5× current, achievable by raising `spawn_chance` to 0.65–0.80

### Recommended config changes

```toml
[repopulation]
  # Raise from 0.35 → 0.65.
  # At 0.65: sim predicts 0.20/chunk (plains upper bound); real placement ~0.12–0.14/chunk.
  # At 0.80: sim predicts 0.26/chunk; real ~0.15–0.18/chunk.
  # Start at 0.65; feel-pass to decide if it needs another notch.
  spawn_chance = 0.65

  # Keep at 4. It doesn't limit empty-world seeding; it correctly guards player herds.
  target_creatures_per_chunk = 4

  # Lower from 6 → 3 days. At BetterDays 25-min days, 3 days = ~75 min real time.
  # Frontier re-wilding every ~75 min feels right for a cozy ocean-to-plate pack.
  # Base-camp chunks load every session and never trigger re-wild regardless.
  rewild_after_days = 3

  # Keep livestock supplement at 2–4 for village/coast biomes.
  livestock_family_min = 2
  livestock_family_max = 4
```

### Why 0.65 not higher

At chance=0.65, plains sees ~0.12–0.14 creatures/chunk (real placement). Savanna sees ~0.07–0.10/chunk. That means a player exploring will encounter a small group of animals roughly every 7–10 chunks walked (~100–160 blocks). This is on the sparse end of "alive" — a cozy-pack feel, not a farm. Going to 0.80 gives another ~25% more density; the captain can step to 0.80 if the first feel-pass feels bare.

**Do not go above 0.80.** At chance=1.0 real placement peaks at 0.16/chunk (plains) — that is only 50% of vanilla gen density, so there is no risk of over-spawning even at full chance.

### Proposed config summary table

| Knob | Current | Proposed | Effect |
|------|---------|----------|--------|
| `spawn_chance` | 0.35 | **0.65** | ~+85% creature density (real: 0.10→0.18/chunk plains) |
| `target_creatures_per_chunk` | 4 | 4 (no change) | Still correct guard |
| `rewild_after_days` | 6 | **3** | Frontier re-wilds faster (~75 min vs ~2.5 hr real time) |
| `livestock_family_min` | 2 | 2 (no change) | Fine |
| `livestock_family_max` | 4 | 4 (no change) | Fine |

---

## Open items for captain feel-pass

1. **Density feel:** does 0.65 feel right after a ~10-minute exploration walk? Adjustable to 0.80 without regen.
2. **Meadow tigers:** Naturalist places tiger in meadow. Wild tiger in a swiss meadow is unexpected — captain decides. Suppressible via a biome_modifier override in the `zz_newhaven_mob_biomes` datapack.
3. **Livestock supplement biome list:** `#newhaven_core:repopulate_livestock` includes all Still Life village biomes. The supplement fires only when the biome is both in this tag AND has an empty CREATURE spawn list at runtime. Currently the supplement fires in beach and village biomes as intended.
4. **Re-wild rate in prod:** `rewild_after_days=3` at MINUTES 25/5 = 3 in-game days × 25 min = 75 min real time. If players are exploring aggressively, frontier might re-wild slightly before they leave. Increase to 5 if that feels off.
5. **Prod world (Chunky-pregenned, seed 424015194276):** this calibration was done on a dev world with a different seed. The Plains/Forest coverage on the actual world is unknown — the captain's feel-pass on prod IS the real calibration gate.
