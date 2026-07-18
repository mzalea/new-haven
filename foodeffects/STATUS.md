# New Haven Food Effects — STATUS

A fourth New Haven custom mod (`com.newhaven.foodeffects`, mod id `foodeffects`),
MC 1.21.1 / NeoForge 21.1.235, mirroring the `tempo/` harness. It attaches
`minecraft:food` properties from a JSON config and applies season-gated potion
effects when a configured food is eaten — the `minecraft:food` component surface
TABLE_SPEC §4 / §5.1 / §7 were blocked on.

Ports: game **26020**, RCON **26030** (`archive/compose.foodeffects-test.yml`).
Inner loop: `cd foodeffects && ./dev.sh test && ./dev.sh gametest`.

`data/foodeffects/food_effects.json` carries the TABLE_SPEC §4.2/§4.3 launch
effect map — 11 entries (ten signature dishes + the Feast Spread), mapped to
existing FD/OD/Meadow/Vinery/BeachParty items (see §4.2 Effect Map below).

## What ships (all deliverables done)

1. **JSON config surface** — `data/foodeffects/food_effects.json`, a list of
   entries each with `item` (resource location), optional `nutrition`,
   optional `saturation`, and an `effects` array. Each effect: `effect` (potion
   RL), `duration_ticks`, `amplifier`, optional `season_only`, optional
   `season_exclude`. Parsed by the pure `FoodEffectsData` (GSON) — tolerant, one
   bad entry never fails the file (missing/invalid `item`, bad effect RL,
   unknown season, non-array top level are all dropped, mirroring tempo's "a
   typo never bricks world load").
2. **Startup food attach** — `FoodEffectsComponents` on NeoForge's
   `ModifyDefaultComponentsEvent` (the mod-bus surface for patching an item's
   default components *after* registration; the brief's `Item.Properties#food`
   is build-time only and cannot mutate post-hoc — this is the correct 1.21.1
   API). Writes nutrition/saturation into `minecraft:food`, preserving the
   item's existing eat time / effects / convert-to. One INFO line per item;
   unknown item id is warned and skipped.
3. **Eat effects** — `FoodEffectsEvents` on `LivingEntityUseItemEvent.Finish`,
   server-side. Looks the finished item up in the runtime map, resolves each
   effect's `MobEffect` from the registry, and applies it if `SeasonFilter`
   passes. Effects are applied *only* here (not baked into the food component),
   so seasonal gating stays dynamic and the two paths never double-apply.
4. **Season gate** — pure `SeasonFilter` + `Season` enum (unit-tested). The
   current season is read by `SeasonBridge`; `seasonal_effects_enabled`
   (`foodeffects-common.toml`, default true) is the kill switch — off ⇒ season
   read is skipped, `season_only` effects are dropped, ungated effects still fire.

No mixins. Entirely server-side.

## Serene Seasons: reflection, not `compileOnly` (decision)

The brief asked for SS `10.1.0.3` as a `compileOnly` dependency. Changed to the
**reflective soft-dep** pattern that `hearthfolk/role/farmer/SeasonBridge` already
proves in this repo, because:

- No SS maven coordinate is configured in any `build.gradle` here, and no SS jar
  is vendored in the repo — a `compileOnly` line would not resolve without first
  adding an external maven (Cursemaven/BlameJared), i.e. the speculative move.
- Reflection satisfies deliverable 4 exactly ("loads cleanly when SS is absent",
  guarded by `try/catch` + a config flag) with zero build-graph risk.

`SeasonBridge.current(level)` checks `ModList.isLoaded("sereneseasons")`, then
reflects `sereneseasons.api.season.SeasonHelper#getSeasonState(LevelReader)` →
`ISeason.getSeason().toString()` → `Season.fromSereneKey`. Any failure logs once
and falls back to spring. The mods.toml declares `sereneseasons` as an
**optional** dependency ordered `AFTER`. (Note: the real SS package is
`sereneseasons.api...`, not the brief's `net.sereneseasons...`.)

## Tests

- `./dev.sh test` — **27 JUnit**, green. Pure config parse/RL-validation
  (`FoodEffectsDataTest`), seasonal-gate rule (`SeasonFilterTest`), season name
  parsing both directions (`SeasonTest`).
- `./dev.sh gametest` — **2 headless GameTests**, green (`All 2 required tests
  passed`). A configured food applies its ungated effect on eat; a seasonal
  effect fires/skips correctly against the live (SS-absent → spring) season path.
  Both install their runtime config and assert synchronously, so the
  process-global runtime is never observed mid-swap by a sibling test.

## §4.2 Effect Map

The launch map (TABLE_SPEC §4.2/§4.3) filled by the `lane-03-food-effects-datapack`
lane. Dish concept → real item, one line of rationale each:

| Dish | Item | Rationale |
|------|------|-----------|
| Deep Seafood Platter | `oceansdelight:kelp_encrusted_cod` | recipe is cod slice + egg + kelp — the §4.2 gate (deep fish + egg + kelp) minus rice; closest real deep-fish platter |
| Sailor's Mess | `oceansdelight:cooked_stuffed_cod` | hearty whole-fish crew meal (cod stuffed with kelp/onion/tomato/mushroom); no FD/OD dish uses the coconut cocktail, so the cocktail stays an ingredient-flavor note |
| Miner's Fry-Up | `farmersdelight:mushroom_rice` | mushroom-forward pan dish matching the shrooma (mushroom cave-fish) + mushroom gate |
| Wetland Pepperpot | `farmersdelight:fish_stew` | recipe is raw fish + `tomato_sauce` + onion — exact tomato-sauce fish pot of the §4.2 gate |
| Reef Platter | `oceansdelight:fugu_roll` | fugu slice + `cooked_rice` — tropical reef fish + rice, the closest reef platter |
| Hearthfire Stew | `farmersdelight:baked_cod_stew` | fish + potato (stored root) hot stew; winter-gated so its identity is seasonal, not the item |
| Forager's Board | `farmersdelight:sweet_berry_cheesecake_slice` | sweet berries + dairy — the cheese-plus-forage combination in one real item (Meadow tarts have no berry/honey input) |
| Vintner's Reserve | `vinery:red_wine` | the aged wine is the prestige vehicle itself; cheese/bread stay recipe-side |
| Work Brew | `beachparty:cocoa_cocktail` | fixed by TABLE_SPEC (no coffee/tea in the set) |
| Trophy Dish | `oceansdelight:cabbage_wrapped_elder_guardian` | the pack's literal one-of showpiece catch dish; Aquaculture trophy fish cook to generic fillets, no dish item |
| Feast Spread | `farmersdelight:stuffed_pumpkin` | serving item of the Stuffed Pumpkin feast block — the harvest-bundle centerpiece backing the Harvest Feast quest |

Authoring decisions (rationale lives here, escalations in `NEEDS-CAPTAIN.md`):

- **Saturation-lock ⇒ `saturation` component override, not the effect.**
  `minecraft:saturation` restores 1 hunger + 2 saturation *per tick* — any
  multi-second duration is an infinite-food faucet, breaking §4.1. Per the lane
  brief's fallback, "Saturation-lock" rows instead write a high `saturation`
  component value: medium lock = `10.0`, long lock = `14.0` (golden-carrot
  tier ≈ 14.4 — never the raw-saturation king vs FD hearty meals). Note the
  value is written straight into `FoodProperties` (absolute saturation), even
  though `FoodEffectsData`'s doc comment says "modifier" — doc nit, not a bug.
- **Component overrides can't be season-gated** (they're attached once at
  startup), so Forager's Board's saturation lock applies year-round; its
  seasonal identity is carried by the summer/autumn-gated Regeneration.
- **Summer→autumn gating** = the Regeneration effect duplicated with
  `season_only: summer` and `season_only: autumn` (each effect takes a single
  season key).
- **Drinks get effects only** — `vinery:red_wine` and `beachparty:cocoa_cocktail`
  are placeable block-items with their own consume handling; writing a food
  component onto them is untested surface, so Vintner's Reserve drops its
  saturation-lock half (escalated).
- Durations per the §4.2 bands: short 2400t, medium 4800t, long 9600t;
  Regeneration "0:15 pulse" = 300t, "long gentle pulse" = 600t. All amplifier 0.
  No entry currently uses a 9600t effect: the two "long" rows are
  saturation-locks (component) and long Regeneration is the 600t pulse.

## Catch Wrapper — SEA_SPEC §11.1 (lane-02-catch-wrapper-v1)

Server-side `ItemFishedEvent` handler that supplements Aquaculture's catch with an
`aquaculture:lockbox` based on the hook's biome cell. Does **not** replace existing drops.

### What ships

1. **`BiomeCell` record** — `(waterClass, climateBand)` + `key()` method for tier lookup.
2. **`CatchWrapperConfig`** — JSON loader + runtime for `biome_cell_map.json` (109-entry
   biome→cell table) and `catch_wrapper_config.json` (7-tier crate weights + 40 cell→tier
   mappings). Package-private `install*` methods for unit-test injection.
3. **`CatchWrapperHandler`** — `@SubscribeEvent ItemFishedEvent` handler. Resolves biome
   from `hook.level().getBiome(hook.blockPosition())`, looks up cell, rolls `ThreadLocalRandom`
   against the tier probability, appends `aquaculture:lockbox` to `event.getDrops()` on hit.
   DEBUG log: biome → cell → roll result.
4. **`data/foodeffects/biome_cell_map.json`** — all 109 seed-scan biomes (seed 424015194276,
   40k), minecraft: first then still_life:*, plus `default_cell: { lake, temperate }`.
5. **`data/foodeffects/catch_wrapper_config.json`** — 7 tiers (very-low 1.5% → highest 25%)
   + 40 `"water_class.climate_band"` → tier entries covering all occurring cells.

### API note: `getHookEntity()` not `getHook()`

NeoForge 21.1.235 `ItemFishedEvent` exposes the hook as `getHookEntity()`. The older
`getHook()` name does not exist. (Confirmed from neoforge-21.1.235-sources.jar.)

### Tests

`CatchWrapperHandlerTest` — 13 JUnit cases: cell lookup for minecraft/still_life/unknown/null
biomes, crate-weight lookup for each representative cell, all 7 tiers present, JSON round-trip
for both shipped files. No GameTests needed for V1 (event path is not unit-testable headless).

### Deferred to V2

- Seasonal band shift (§11.1 note 3, needs `SeasonHelper`).
- Per-cell junk item variation (§4.6 V2 authoring pass).
- Tackle modifier (§11.1 note 6 open question).

## Out of scope (this lane)

- **Recipe / stock-table changes.** Separate Lane 03 deliverables.
- **Live-server smoke of the filled map** (drinks' `Finish` event, Vinery/
  BeachParty consume paths) — GameTests cover the mechanism with test items,
  not these specific mod items.
