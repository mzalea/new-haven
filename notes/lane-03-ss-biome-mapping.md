# Lane 03 — §6.5 Still Life SS Biome Mapping

**Branch:** `lane-03-ss-biome-mapping`  
**Datapack:** `datapacks/newhaven-seasons-v1/`  
**Sources:** `seed-test/climate-424/424015194276.json` (109 biomes), `SEA_SPEC.md §11.2`

---

## What SS biome tags exist and what each means

Serene Seasons uses three biome-tag files to categorize biomes for seasonal behavior:

| Tag file | Effect |
|----------|--------|
| `tropical_biomes.json` | Always-summer tropical — crops always fertile, no seasonal chill, no visual season change |
| `blacklisted_biomes.json` | No SS behavior — no seasonal foliage/sky color shift, no crop effect |
| *(default — no tag entry)* | Full SS seasonal cycle: spring/summer/autumn/winter visual + crop behavior |

All three files use `"replace": false` so they **append** to SS's built-in vanilla lists, not replace them. The format matches the crops-v1 datapack pattern (`datapacks/newhaven-crops-v1/data/sereneseasons/tags/block/unbreakable_infertile_crops.json`).

---

## Derivation

**Source:** `SEA_SPEC.md §11.2` biome → WaterClass × ClimateBand mapping table classifies every Still Life biome by `ClimateBand` (tropical / subtropical / temperate / cold / frozen / arctic) and `WaterClass` (open_ocean / shallow_ocean / deep_ocean / reef / river / lake / wetland / cave / land).

Rules applied:

1. **`tropical_biomes.json`** — ClimateBand = `tropical`, WaterClass = land/beach/river/wetland. These biomes are always-summer by definition.

2. **`blacklisted_biomes.json`** — WaterClass = `cave` (no sunlight → no seasonal visual, no farming) **or** WaterClass = `open_ocean` / `deep_ocean` / `shallow_ocean` (underwater → no farming, seasonal color on the ocean floor looks wrong; all oceans are SS-blacklisted in the vanilla default too).

3. **Default (no tag entry)** — All other Still Life biomes: temperate, cold, frozen, and warm land biomes that are not tropical and not cave/ocean. These receive the full SS seasonal cycle — spring foliage, winter snowcover, crop behavior — without any extra configuration.

---

## Tropical entries (12)

Derived from: ClimateBand = tropical, WaterClass ≠ ocean, source: §11.2

| Biome | Notes |
|-------|-------|
| `still_life:dry_tropical_highlands` | |
| `still_life:flooded_grasslands` | tropical wetland |
| `still_life:flooded_savanna` | tropical wetland |
| `still_life:humid_savanna` | |
| `still_life:mangrove_marsh` | tropical wetland |
| `still_life:old_growth_tropical_rainforest` | |
| `still_life:tropical_beach` | beach counts as land-facing surface |
| `still_life:tropical_dry_forest` | |
| `still_life:tropical_highlands` | |
| `still_life:tropical_rainforest_river` | river of a tropical biome |
| `still_life:tropical_rainforest` | |
| `still_life:tropical_wetlands` | |

---

## Blacklisted entries (17)

Derived from: WaterClass = cave or WaterClass = ocean, source: §11.2

**Caves (7)** — no sunlight, no farming, no seasonal visual needed:

| Biome |
|-------|
| `still_life:barren_caves` |
| `still_life:frozen_caves` |
| `still_life:glowing_caves` |
| `still_life:haunted_depths` |
| `still_life:infested_tunnels` |
| `still_life:mushroom_caves` |
| `still_life:scorched_caves` |

**Oceans (10)** — underwater, no farming, seasonal foliage on ocean floor is wrong:

| Biome | Climate |
|-------|---------|
| `still_life:arctic_deep_ocean` | arctic |
| `still_life:arctic_shallow_ocean` | arctic |
| `still_life:cold_deep_ocean` | cold |
| `still_life:cold_shallow_ocean` | cold |
| `still_life:subtropical_deep_ocean` | subtropical |
| `still_life:subtropical_shallow_ocean` | subtropical |
| `still_life:temperate_deep_ocean` | temperate |
| `still_life:temperate_shallow_ocean` | temperate |
| `still_life:tropical_deep_ocean` | tropical |
| `still_life:tropical_shallow_ocean` | tropical (spawn biome for seed 424015194276) |

---

## Default (no tag entry)

All remaining Still Life biomes — temperate, cold, frozen, subtropical, and warm land biomes — receive the default SS seasonal cycle. No explicit tag entries needed.

---

## NEEDS-CAPTAIN escalations

None. Every biome in the locked 109-biome set falls cleanly into one of the three categories via the ClimateBand × WaterClass derivation. No ambiguous cases.
