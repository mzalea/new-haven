# Spike: wildlife repopulation on chunk load (beta)

Status: **spike / design** — not implemented. Branch `spike/animal-repopulation`.

## Problem (root cause, evidence-backed)

Players see mod animals (otters, bugs) everywhere but almost no vanilla farm animals
(sheep/cow/pig/horse). Live prod (3 players, `doMobSpawning=true`, creature cap 1.0):
0 sheep/cow/pig/horse in loaded chunks, 1 chicken. Two compounding causes:

1. **Pregen skipped the one-time worldgen animal spawn.** The world was pre-generated with
   Chunky, which does not run the SPAWN-status animal population. Vanilla passive animals come
   almost entirely from that pass; post-gen natural passive spawning is far too slow to backfill.
2. **Biome coverage gap.** Vanilla farm animals live only in ~43 *inland* Still Life biomes'
   `spawners.creature` lists. The `village_*` (14) and `pillager_outpost_*` (11) biomes — plus
   coastal/beach/ocean/river biomes — have **empty** creature spawners. Mod animals appear anyway
   because they're injected by biome *tags*; farm animals aren't. In this coastal, village-centric
   pack players live exactly where farm animals are absent.

Not the cause (ruled out): mob cap (1.0), `doMobSpawning` (true), `disable_mob_generation` (false
everywhere), `animals_spawnable_on` tag (intact), surface block (grass_block present), and no
mod/datapack broadly removes farm animals (only caves+rivers are stripped, intentionally).

## Goal

On a chunk's **first load after a cutoff version**, bring its wildlife up to a good baseline — as
if freshly generated, plus curated additions for the empty-spawner biomes — so simply exploring
repopulates the world. One-time per chunk, spread lazily, persistent so it never repeats.

## Design (reuses the proven CatchupEvents / TreeLogMigration shape)

1. **Trigger** — `ChunkEvent.Load` (server side), work deferred via
   `level.getServer().execute(...)` to the next tick. TreeLogMigration proved block entities are
   empty at load; treat the chunk's entity list with the same caution and read it after the defer.

2. **One-time, versioned gate** — new serialized chunk attachment `CHUNK_REPOP_VERSION`
   (`AttachmentType<Integer>`, default 0), same mechanism as `CHUNK_LAST_DAY`. Run the pass only
   when `stored < CURRENT_REPOP_VERSION` (a config int), then stamp `stored = CURRENT`. Bumping the
   config version re-triggers on every chunk's next load — this IS the "first load after X
   version" the captain asked for. Version-gated (deterministic) rather than date-gated.

3. **Clear (optional, careful) — recommend OFF for v1.** If enabled, enumerate natural passive
   entities in the chunk (CREATURE/AMBIENT/WATER_CREATURE/WATER_AMBIENT) and discard only the
   truly natural ones. MUST skip anything player-touched: `isPersistenceRequired`, `hasCustomName`,
   `TamableAnimal.isTame`, leashed, has passenger/vehicle, recently bred / in love. For a sparse
   pregen world we mostly need to ADD, so v1 should be **ADD-only** behind a default-off
   `clear_first` flag — deletion is a rebalancing tool, not needed to fix emptiness, and it's the
   riskiest part (never nuke a player's herd).

4. **Respawn (core)**
   - Base: `NaturalSpawner.spawnMobsForChunkGeneration(serverLevel, biome, chunkPos, random)` per
     the chunk's biome — replays the exact worldgen spawn the pregen skipped. (ServerLevel is a
     `ServerLevelAccessor` via `WorldGenLevel`; verify signature + that it's safe on a *loaded*
     chunk at impl time.)
   - "A little better": for empty-spawner biomes (village_*, coastal) supplement with a **curated
     farm-animal spawn** (sheep/cow/pig/chicken packs) so villages/coast actually get livestock.
     Data-driven via a tag/table, mirroring how the `newhaven-crops` datapack drives catchup crops.

5. **Density / perf guards** — respect the creature mob-cap (don't overpopulate), cap entities
   added per chunk, spread work (defer; optionally a small per-tick work queue), and skip chunks
   already at/above a target density so re-runs are cheap.

## Open questions for the captain

- **ADD-only vs delete+respawn** for v1? (recommend ADD-only; delete behind a flag later)
- **Which biomes get the curated farm-animal supplement** — just village_*/coastal, or all land?
- Target **density** (how many animals per chunk feels right) and whether to cap by mob-cap only.
- Should hostiles/bugs be touched at all, or strictly the passive/farm gap? (recommend passive-only)

## Feasibility

High. Every building block exists and is already used in newhaven-core: chunk-load hook, deferred
execute, serialized per-chunk attachment marker, section/palette iteration. New work is the entity
enumeration + the (re)spawn call + a curated supplement table. Risk concentrated in: spawn-API
behavior on a live chunk, mob-cap interaction, and (only if we enable it) deletion safety.

## Recommended v1 for beta

ADD-only, version-gated, base = `spawnMobsForChunkGeneration` + curated farm-animal supplement for
empty-spawner biomes, config-gated (`[repopulation] enabled=false` by default), cap-aware, no
deletion. Ship to beta behind the flag, bump the repop version, explore fresh chunks, watch animal
counts, tune density. Only then consider prod + optional deletion.
