# New Haven Food Effects — STATUS

A fourth New Haven custom mod (`com.newhaven.foodeffects`, mod id `foodeffects`),
MC 1.21.1 / NeoForge 21.1.235, mirroring the `tempo/` harness. It attaches
`minecraft:food` properties from a JSON config and applies season-gated potion
effects when a configured food is eaten — the `minecraft:food` component surface
TABLE_SPEC §4 / §5.1 / §7 were blocked on.

Ports: game **26020**, RCON **26030** (`compose.foodeffects-test.yml`).
Inner loop: `cd foodeffects && ./dev.sh test && ./dev.sh gametest`.

Ships **vanilla-neutral**: `data/foodeffects/food_effects.json` is an empty
array `[]`. The §4 food-effects datapack pass (separate lane) fills it; nothing
in the pack changes until then.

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

## Out of scope (this lane)

- **Food-effect authoring.** `food_effects.json` ships empty; the §4 effect map
  (ten dishes, seasonal gates, duration tiers) is the next lane.
- **Recipe / stock-table changes.** Separate Lane 03 deliverables.
