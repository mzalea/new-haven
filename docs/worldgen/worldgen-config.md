# World Gen Configuration Reference

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-05: Moved from root into `notes/` as detailed reference material.

Everything needed to decide exactly how the world should be shaped. Covers every meaningful
knob in the current mod stack, what each one actually does (from the source), the current
value, the realistic range, and what different goals want from it.

---

## How the stack works

```
Tectonic          — continent/ocean shape, elevation, cave carving
    ↓ terrain shape feeds into
Terratonic        — datapack retunes WHICH Terralith biomes appear at which elevations
    ↓ biome assignment feeds into
Terralith         — ~115 biomes with custom structures, caves, skylands
    ↓ biome context feeds into
Climate Rivers    — replaces river biomes with climate-matched variants
    ↓ biome context feeds into
Biolith           — biome placement library (used by Climate Rivers)
    ↓
Lithostitched     — worldgen modifier host (used by Tectonic + Terralith)
    ↓
Dynamic Trees     — replaces trees in all biomes with growing/falling variants
    ↓
Serene Seasons    — applies seasonal color/weather on top of biome temperatures
```

**Critical constraint**: Terratonic's `overlay.datapack` mirrors the same constant values as
`tectonic.json` defaults (ocean_offset=-0.8, vertical_scale=1.125, continents_scale=0.13,
etc.). This means **the two are already in sync** — changing `tectonic.json` propagates
correctly, and Terratonic will remain compatible as long as its datapack defaults are
preserved (they are — Terratonic reads from Tectonic's `__constants/` layer).

**Do not edit Terratonic's zip** — all tuning goes in `tectonic.json`.

---

## Tectonic — Every Setting

### `continents` — The big knobs

#### `ocean_offset` · current: `-0.8` · range: `-1.0` → `-0.2`
The single most impactful setting. Shifts the entire continentalness distribution toward
ocean or land.

| Value | Effect |
|-------|--------|
| `-0.2` | Almost no ocean — vast continent world |
| `-0.45` | Threshold: below this, deep oceans spawn |
| `-0.6` | Roughly balanced land/ocean |
| `-0.8` | **Current** — ocean-heavy, scattered land masses |
| `-1.0` | Near-total ocean; land is rare and small |

**Warning from source**: above -0.45, deep oceans vanish. Above -0.2, all oceans vanish.

Goal space:
- Island-dotted open ocean: `-0.75` to `-0.85`
- More equal land/sea (continental coasts): `-0.55` to `-0.65`
- Archipelago (mostly ocean, bigger islands): `-0.85` to `-0.95`

**Current value is appropriate for ocean-forward play.** A slight move toward `-0.7` gives
more landmass for settlement building while keeping wide open ocean.

---

#### `continents_scale` · current: `0.13` · range: ~`0.05` → `0.50`
Horizontally scales the continent noise. Lower = physically larger continents and wider
ocean crossings.

| Value | Effect |
|-------|--------|
| `0.05` | Continent-scale — weeks of sailing between landmasses |
| `0.13` | **Current** — large but crossable continents |
| `0.25` | Vanilla-ish scale — islands and continents every few thousand blocks |
| `0.50` | Small, fragmented terrain patches |

With `ocean_offset=-0.8`, lower continents_scale doesn't mean more ocean crossings — it
means the existing ocean stretches are wider and the islands/continents that do exist are
physically larger. The pack's target is *navigable* ocean, not an impassable void.

- Voyaging feel (long open-water crossings): `0.08`–`0.13` — keep current or go slightly lower
- Tighter world (more frequent coast/landfall): `0.18`–`0.30`

---

#### `erosion_scale` · current: `0.25` · range: ~`0.10` → `0.60`
Scales the erosion noise that carves mountains into ranges vs. isolated peaks. Lower =
wider, more dramatic mountain ranges with broader flat terrain between them.

| Value | Effect |
|-------|--------|
| `0.10` | Massive continent-spanning mountain ranges |
| `0.25` | **Current** — broad ranges, still crossable |
| `0.50` | Smaller, more isolated mountain clusters |

For coastal play this matters less. Current is fine — the ranges frame coastlines and give
harbors their cliffs without being impassable.

---

#### `ridge_scale` · current: `0.25` · range: ~`0.10` → `0.50`
Scales the ridge noise that primarily drives river paths and the plateaus/valleys around
them. Lower = wider rivers and broader plateau terrain.

Current is fine for navigable rivers. Lowering toward `0.15` gives more dramatic river
valleys and wider fjord-like inlets.

---

#### `flat_terrain_skew` · current: `0.1` · range: `-1.0` → `1.0`
Positive = more flat terrain where erosion would make plateau. Negative = more plateau.
Current `0.1` is nearly neutral, slightly preferring flat terrain.

For coastal play: keep at `0.0`–`0.1`. Plateau terrain on coastlines creates dramatic
cliffs, but too much makes the world feel like a tabletop map.

---

### `islands` — Island generation

#### `enabled` · current: `true`
When true, islands generate in deep ocean zones (where continentalness < -0.5). With
Terralith installed, these islands spawn **volcanic terrain** — the Terralith Terratonic
overlay specifically retunes island splines to produce Terralith's volcanic biomes.

Disabling kills all ocean islands. Keep `true`.

---

#### `noise_scale` · current: `0.11` · range: ~`0.05` → `0.30`
Horizontally scales island noise. Lower = **larger** individual islands and more ocean
between them.

| Value | Effect |
|-------|--------|
| `0.05` | Very large islands — almost mini-continents |
| `0.11` | **Current** — medium islands, decent count |
| `0.20` | Small, numerous islands |
| `0.30` | Tiny scattered specks |

This is the primary "island size" lever. For a coastal survival feel with explorable
islands: `0.08`–`0.12`. For an archipelago of small outposts: `0.15`–`0.20`.

---

#### `noise_multiplier` · current: `1.0` · range: ~`0.5` → `3.0`
Multiplies the island noise amplitude — makes normal and mushroom islands more common.
Higher = more islands per area.

| Value | Effect |
|-------|--------|
| `0.5` | Islands are rare finds |
| `1.0` | **Current** — moderate density |
| `2.0` | Islands everywhere in ocean zones |
| `3.0` | Dense island clusters |

---

#### `noise_offset` · current: `0.0` · range: ~`-0.5` → `0.5`
Offsets the island noise. Higher values bias toward normal (Terralith volcanic) islands,
lower values bias toward mushroom islands.

Current `0.0` is neutral. Most players should leave this. Increase slightly (e.g. `0.1`)
if mushroom islands appear too often and break the vibe.

---

### `oceans` — Ocean depth

#### `ocean_depth` · current: `-0.22` · range: `-0.5` → `0.0`
How deep regular (non-deep) oceans floor sits. `0` = sea level, `-0.5` = 64 blocks below.
Current `-0.22` ≈ 28 blocks below sea level — shallow-ish oceans are navigable but not
dramatic.

For a **deep navigable ocean** feel: `-0.28` to `-0.35` (35–44 blocks deep).

---

#### `deep_ocean_depth` · current: `-0.45` · range: `-0.7` → `-0.3`
How deep the ocean floor goes in deep ocean zones. Current `-0.45` ≈ 58 blocks below sea
level. Reasonable. Going to `-0.55` to `-0.60` makes ocean monuments genuinely underwater
and deep sea exploration feel like a cave dive.

---

#### `monument_offset` · current: `-30`
Shifts vanilla ocean monument spawn height to match deeper oceans. Already compensating.
If you deepen oceans, consider lowering this further (e.g. `-40`).

---

#### `remove_frozen_ocean_ice` · current: `false`
`false` = frozen oceans have surface ice. Ships can't navigate them.
`true` = all oceans are navigable, including frozen ones.

For Small Ships ocean exploration: consider `true` so players aren't blocked by ice.

---

### `global_terrain` — Terrain height and shape

#### `vertical_scale` · current: `1.125` · range: `0.5` → `2.0`
Stretches terrain vertically above sea level. `1.0` = vanilla height, `2.0` = mountains
double the normal height.

Current `1.125` matches Terratonic's recommended value — do not change without also
retuning Terratonic's splines, as it will break biome–elevation mapping.

---

#### `elevation_boost` · current: `0.0`
Extra vertical multiplier that applies only to mountainous terrain. `0.0` = disabled.
Raising to `0.3`–`0.5` makes peaks taller while lowlands stay flat. Useful if Distant
Horizons LODs look too flat from sea level. Changing this is safe without Terratonic
interference.

---

#### `ultrasmooth` · current: `false`
Removes staircase artifacts at the cost of broken generation in deep oceans and windswept
biomes. Leave `false` — we have deep oceans.

---

#### `min_y` / `max_y` · current: `-64` / `320`
Standard 1.21.1 range. No reason to change.

---

### `biomes` — Climate noise

These control the underlying noise that Tectonic uses to determine *temperature* and
*vegetation* before biome selection. Terralith's biomes are then mapped onto that space by
Terratonic.

#### `temperature_scale` · current: `0.25`
Higher = biomes of different temperatures appear closer together (more rapid climate
changes). Lower = wide coherent climate bands (deserts on one side of a continent, tundra
on the other). Current `0.25` is moderate. For a more coherent "Scandinavia on one coast,
tropics on the other" feel: `0.15`.

#### `temperature_multiplier` · current: `1.0`
Higher = more extreme temperatures (more deserts and tundra, less temperate plains).
Lower = most of the world is temperate. Current is balanced. For more variety: `1.2`–`1.5`.

#### `temperature_offset` · current: `0.0`
Positive = warmer world overall (more deserts). Negative = colder world (more tundra).
`0.0` is neutral. For a coastal pack that leans warm/tropical: `0.1`–`0.2`.

#### `vegetation_scale` · current: `0.25` (same note as temperature_scale)
#### `vegetation_multiplier` · current: `1.0`
#### `vegetation_offset` · current: `0.0`
Positive = wetter/more vegetated world. Negative = more arid. Keep `0.0` or raise to
`0.1` for lusher terrain.

---

### `continents` — Miscellaneous toggles

| Setting | Current | Effect |
|---------|---------|--------|
| `jungle_pillars` | `true` | Giant jungle pillars — dramatic but rare |
| `rolling_hills` | `true` | Plains get smooth rolling terrain — keep |
| `underground_rivers` | `true` | Rivers go underground through mountains — keep |
| `river_lanterns` | `true` | Underground rivers occasionally lit — keep |
| `river_ice` | `false` | Underground rivers under snow biomes get ice |

---

### `caves` — Cave carving

All cave types enabled. Default values are reasonable. Only reason to touch:

- `cheese_additive: 0.27` — lower value = bigger cheese caves (go to `0.20` for massive caverns)
- `noodle_additive: -0.075` — lower = bigger noodle caves
- `ore_fix: false` — only enable if min_y is changed

---

## Terralith — Module Toggles

From `terralith.json`:

| Setting | Current | Effect |
|---------|---------|--------|
| `custom_structures` | `true` | Mage Tower, buried ruins, Terralith-specific structures |
| `skylands` | `false` | Floating skylands biomes — cut for a grounded flavor |
| `terrain_slabs` | `true` | Unique surface slab transitions between biomes |
| `vanilla_stone_gen` | `false` | `false` = Terralith stone variety (andesite, granite, diorite zones) |
| `recipe_changes` | `false` | Keep off — we don't want recipe overrides |
| `intro_message` | `true` | Can disable — cosmetic |

**Skylands note**: `skylands` is now `false`. The floating skylands biomes
(skylands_spring, skylands_summer, skylands_autumn, skylands_winter) were the least-grounded
biomes in the set (literal islands in the sky) and are cut to serve the grounded-but-heightened
flavor. `skylands` is the only clean per-biome-group toggle Terralith exposes; finer pruning
requires a datapack rewriting the noise-parameter map.

---

## Terralith — Full Biome List

115 biomes total. Organized by category.

### Ocean / Coastal
| Biome | Notes |
|-------|-------|
| `mirage_isles` | Warm tropical island; most likely spawn for island seeds |
| `alpha_islands` | Terralith's floating island biome (non-cold) |
| `alpha_islands_winter` | Cold floating island variant |
| `deep_warm_ocean` | Warm deep ocean; coral reefs |
| `gravel_beach` | Cold coastline beach |
| (+ vanilla ocean variants) | frozen_ocean, deep_frozen_ocean, warm_ocean, etc. |

### Volcanic / Mountain Islands (from Terratonic)
With Terratonic active, ocean islands spawn Terralith's volcanic terrain biomes:
- `volcanic_peaks`, `volcanic_crater`, `scarlet_mountains`, `caldera`

### Tropical / Hot
| Biome | Climate |
|-------|---------|
| `tropical_jungle` | Wet, hot |
| `lush_desert` | Hot with oases |
| `desert_oasis` | Desert with water |
| `red_oasis` | Arid oasis variant |
| `hot_shrubland` | Dry scrub |
| `ashen_savanna` | Volcanic savanna |
| `fractured_savanna` | Eroded savanna |
| `savanna_slopes` | Savanna on hills |
| `savanna_badlands` | Savanna meets mesa |
| `ancient_sands` | Ancient hot desert |

### Temperate Forests / Valleys
`cloud_forest`, `lavender_forest`, `lavender_valley`, `sakura_grove`, `sakura_valley`,
`moonlight_grove`, `moonlight_valley`, `blooming_valley`, `blooming_plateau`,
`valley_clearing`, `lush_valley`, `highlands`, `forested_highlands`, `temperate_highlands`,
`shield`, `shield_clearing`, `birch_taiga`, `orchid_swamp`

### Cold / Arctic
`siberian_taiga`, `siberian_grove`, `alpine_highlands`, `alpine_grove`, `snowy_shield`,
`wintry_forest`, `wintry_lowlands`, `frozen_cliffs`, `snowy_badlands`, `ice_marsh`,
`snowy_maple_forest`, `snowy_cherry_grove`, `glacial_chasm`

### Badlands / Desert
`bryce_canyon`, `warped_mesa`, `white_mesa`, `sandstone_valley`, `desert_canyon`,
`desert_spires`, `gravel_desert`, `stony_spires`, `white_cliffs`

### Mountains
`rocky_mountains`, `emerald_peaks`, `painted_mountains`, `haze_mountain`,
`windswept_spires`, `yosemite_cliffs`, `yosemite_lowlands`, `basalt_cliffs`,
`granite_cliffs`, `stony_spires`

### Shrubland / Transitional
`brushland`, `shrubland`, `cold_shrubland`, `rocky_shrubland`, `steppe`, `arid_highlands`,
`blooming_plateau`, `highland`

### Skylands (floating, above ocean islands) — DISABLED (`skylands: false`)
`skylands_spring`, `skylands_summer`, `skylands_autumn`, `skylands_winter`

### Caves (underground)
`frostfire_caves`, `infested_caves`, `deep_caves`, `andesite_caves`, `diorite_caves`,
`granite_caves`, `tuff_caves`, `fungal_caves`, `mantle_caves`, `thermal_caves`,
`underground_jungle`

### Special
`amethyst_canyon`, `amethyst_rainforest`

---

## Structure Density — Current State vs. Target

### What exists and current spacing (spacing/separation in chunks):

| Source | Structure | spacing | separation | Notes |
|--------|-----------|---------|------------|-------|
| Vanilla | villages | 34 / 8 | — | ~544 max, 128 min blocks |
| Vanilla | ocean_monuments | 32 / 5 | — | |
| Vanilla | pillager_outposts | 32 / 8, freq 0.2 | — | |
| Vanilla | shipwrecks | 24 / 4 | — | |
| Tidal Towns | village_ocean | 34 / 8 | — | Same density as land villages — too high |
| Ribbits | ribbit_village | 25 / 8 | — | **Denser than vanilla** — too high |
| T&T | towns | 51 / 12 | — | Already bumped; reasonable |
| T&T | towers | 48 / 12, freq 0.2 | — | Fine |
| Repurposed Structures | villages_overworld | 50 / 25 | — | Fine |
| Terralith | regular | 27 / 15 | — | Fine |
| Terralith | rare_village | 46 / 18 | — | Fine |

### Problem areas:
1. **Tidal Towns** at 34/8 = ocean village every ~544 blocks max. That's a harbor every 5 minutes of sailing — should be a rare landmark.
2. **Ribbits** at 25/8 = even denser than vanilla villages. Swamp frog settlements should be rare discoveries.

### Targets (edit in `config/cristellib/` placement configs):

| Structure | Current | Target | File |
|-----------|---------|--------|------|
| `village_ocean` (Tidal Towns) | 34/8 | **60/20** | `cristellib/mr_tidal_towns/structure_placement_config.json5` |
| `ribbit_village` | 25/8 | **52/20** | `cristellib/ribbits/structure_placement_config.json5` |
| vanilla `villages` | 34/8 | **48/12** | `vanilla_structures/placement_structure_config.json5` |

T&T towns (51/12) are already at target range — leave them.

---

## Serene Seasons — Biome Mapping Required

Serene Seasons ships with vanilla tropical biome tags only. All Terralith biomes need
explicit mapping or they get default (temperate) behavior, which means:
- Tropical Terralith biomes will grow crops in winter (wrong)
- Cold Terralith biomes won't generate snow/ice in winter (wrong)

### Biomes to add to `#sereneseasons:tropical_biomes` (dry season applies):
```
terralith:tropical_jungle
terralith:lush_desert
terralith:desert_oasis
terralith:red_oasis
terralith:hot_shrubland
terralith:ashen_savanna
terralith:fractured_savanna
terralith:savanna_slopes
terralith:savanna_badlands
terralith:desert_canyon
terralith:desert_spires
terralith:warped_mesa
terralith:ancient_sands
terralith:gravel_desert
```

### Biomes to add to `#sereneseasons:blacklisted_biomes` (no seasons — always winter):
```
terralith:alpha_islands_winter
terralith:skylands_winter
terralith:frozen_cliffs
terralith:glacial_chasm
terralith:ice_marsh
terralith:snowy_badlands
```

Delivery method: a small datapack in `server/data/world/datapacks/` with two biome tag
JSON files overriding the Serene Seasons tags. No mod editing required.

### `sereneseasons/seasons.toml` key settings:
- `starting_sub_season = 1` = Early Spring start. Fine.
- `sub_season_duration = 8` = 8 Minecraft days per sub-season, 24 per full season, 96
  days per year. At `day_duration = 24000` this is ~26 real-time hours per year at vanilla
  day length. With Better Days' longer days, actual feel will vary.
- `progress_season_while_offline = true` — seasons advance even with no players. Good for
  persistent server time.

---

## Dynamic Trees — Relevant Settings

From `dynamictrees-common.toml`:

| Setting | Current | Notes |
|---------|---------|-------|
| `replaceVanillaSaplings` | `false` | Vanilla saplings stay vanilla — players can still plant non-dynamic trees. Change to `true` for full Dynamic Trees experience. |
| `cancelVanillaVillageTrees` | `true` | Good — villages don't have ugly vanilla stumps |
| `enableSeasonalGrowthFactor` | `true` | Trees grow slower in winter, faster in summer — works with Serene Seasons |
| `enableSeasonalSeedDropFactor` | `true` | Seed drops also seasonal |
| `enableSeasonalFruitProductionFactor` | `true` | Fruit seasonal |

`replaceVanillaSaplings = false` means players who place vanilla oak/birch/etc saplings
get a static vanilla tree. Setting it `true` makes ALL saplings dynamic. Recommended
`true` for pack consistency — players should always see living, growing trees.

---

## TerraBlender — Current Settings

`overworld_region_size = 3` and `vanilla_overworld_region_weight = 10` control how
TerraBlender blends Climate Rivers into the biome system. These are fine defaults for the
Climate Rivers use case. Only touch if Climate Rivers biomes feel over- or under-represented
in rivers.

---

## Summary: What Actually Needs to Change

Ordered by impact:

### High impact — world shape (needs to be set before any seed scanning)
1. **`tectonic.json` `ocean_offset`** — current `-0.8` is already good; nudge to `-0.75`
   if playtesting shows too little land for settlement building.
2. **`tectonic.json` `islands.noise_multiplier`** — raise to `1.3`–`1.5` for more ocean
   islands per area, if seeds are consistently island-sparse.
3. **`tectonic.json` `islands.noise_scale`** — current `0.11` is good. Lower to `0.09` for
   slightly larger islands if they feel too small to settle.
4. **`tectonic.json` `remove_frozen_ocean_ice`** — set `true` if ships need to sail
   frozen ocean zones.

### Medium impact — biome distribution
5. **`tectonic.json` `temperature_offset`** — nudge to `0.1` for a slightly warmer world
   (more tropical coastlines, fewer arctic zones).
6. **`tectonic.json` `temperature_scale`** — lower to `0.18` for wider coherent climate
   bands (true geographic feel instead of biome patchwork).

### Settlement density — edit config files
7. **Tidal Towns spacing**: 34/8 → **60/20**
8. **Ribbits spacing**: 25/8 → **52/20**
9. **Vanilla villages spacing**: 34/8 → **48/12**

### Datapack — Serene Seasons mapping
10. Create `server/data/world/datapacks/new-haven-seasons/` with tropical + blacklist tags
    covering the Terralith biomes listed above.

### Mod settings
11. **`terralith.json`** — `skylands: false` (grounded flavor). Other modules unchanged.
12. **`dynamictrees-common.toml`** `replaceVanillaSaplings` → `true`

### Does NOT need changing before seed scanning:
- Cave settings (irrelevant to surface biome scan)
- Erosion/ridge scale (global shape, doesn't affect island vs. ocean ratio)
- TerraBlender (rivers don't affect seed scoring)
- Structure density (doesn't affect biome placement)
- Serene Seasons (post-seed, post-world-creation)
