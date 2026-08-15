# newhaven-core — status & deploy

Server-side world behavior for the pack's time/seasons system. 5th custom mod.
Spec: the "Time, Seasons & Growth" build spec (artifact 7ee3c9a9). modId `newhaven_core`, jar `newhaven-core`.

## Features (all config-gated, `config/newhaven_core-common.toml`)
- **Chunk-load catch-up** — crops in a reloaded chunk replay their own `randomTick` for the elapsed
  in-game gap (so Tempo's rate + Serene Seasons' season-pause apply for free); baby animals + breed
  cooldowns age by the gap × the animal multiplier. `[catchup]`.
- **Hibernation** — with 0 players online, a `ServerLevel.tick` mixin skips all world sim; dayTime,
  entities and random ticks freeze together and the box idles. `[hibernation]`.
- **Snow-no-stick** — a `ServerLevel.tickPrecipitation` mixin cancels weather snow/ice accumulation
  outside biomes tagged `#newhaven_core:accumulates_snow`; snow still falls, player-placed snow is
  untouched. `[snow]`.
- **Rest** — beds usable any time of day (time never skips), Well Rested (Regeneration + Saturation)
  once per in-game day. `[rest]`.

First mixin infra in the pack (NeoForge-native: `newhaven_core.mixins.json` + `[[mixins]]`).

## Build & test
- `cd mods/newhaven-core && ./gradlew test` — 6 pure-logic unit tests (Catchup math).
- `./gradlew runGameTestServer` — 3 GameTests (crop randomTick replay, baby catch-up, cooldown drain).
- `./gradlew jar` — `build/libs/newhaven-core-0.1.0.jar`.

## Verified live (beta rig, 2026-08-15, full defer-set)
- Day/night measured **8.0 t/s day / 40.3 t/s night** = 25-min / 5-min (Better Days MINUTES 25/5).
- `playersSleepingPercentage = 101` (No Night Skip) · `doSeasonCycle = true`.
- **Hibernation** freezes dayTime at 0 players (config on/off both confirmed).
- newhaven-crops-v1 + newhaven-seasons-v1 datapacks load with no tag errors.
- Mod loads on the full modset, no crash; both mixins apply.

## Activation (defer-set re-add — this is a gameplay mod, deferred like tempo/hearthfolk)
Add to `server/compose.yml` + `server/beta/compose.yml` (uncomment alongside the other custom mods):
```
- ../mods/newhaven-core/build/libs/newhaven-core-0.1.0.jar:/data/mods/newhaven-core.jar:ro
```
Datapacks (add to the DATAPACKS env + a `../pack/datapacks/<name>:/datapacks-src/<name>:ro` volume):
`newhaven-crops-v1`, `newhaven-seasons-v1`.

## Config values to apply on defer-set re-add (verified on beta)
- `tempo-common.toml`: crops / baby_growth / breed_cooldown `default_multiplier = 0.3` (cozy-slower —
  staples ~5 in-game days, baby→adult ~67 min / ~2.2 days, breed cooldown ~17 min).
- `newhaven_core-common.toml`: `catchup.animal_growth_multiplier = 0.3` (mirrors baby_growth; the mod
  default is already 0.3).
- `dynamictrees-server.toml`: `treeGrowthMultiplier = 0.7` (trees ~5–15 days, the ambient layer).
- `betterdays-common.toml`: `speedMethod = "MINUTES"`, `daySpeedMinutes = 25.0`, `nightSpeedMinutes = 5.0`, `enableSleepFeature = false`.
- `sereneseasons/seasons.toml`: `sub_season_duration = 16`, `progress_season_while_offline = false`, `generate_snow_ice = true`.
- `sereneseasons/fertility.toml`: `out_of_season_crop_behavior = 1`, `underground_fertility_level = -64`, `crop_tooltips = true`.

## Open decision
- **Better Days version pin** — the modlist says `3.3.5.0`; the jar present + tested is `3.3.6.3`
  (no SEASON speedMethod; the "never use SEASON" caution is moot on this jar). Pin `3.3.6.3` and update
  `docs/modlist.md`.
