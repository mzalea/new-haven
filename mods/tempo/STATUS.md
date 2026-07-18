# New Haven Tempo — STATUS

A third New Haven custom mod (`com.newhaven.tempo`, mod id `tempo`), MC 1.21.1 /
NeoForge 21.1.235, mirroring the `hearthfolk/` and `gooddog/` harnesses. It
scales vanilla husbandry/growth timers underneath everything else in the pack so
launch pacing has a real lever instead of the global `randomTickSpeed` trap.

Ports: game **26000**, RCON **26010** (`archive/compose.tempo-test.yml`).
Inner loop: `cd tempo && ./dev.sh test && ./dev.sh gametest`.

## What ships (all five deliverables done)

Every knob is a **rate multiplier** — `1.0` = exactly vanilla, `<1` slows the
timer's progress, `>1` speeds it — with a **per-category default plus an override
list**. Override entries are `"key=value"` strings; a `#`-prefixed key is a tag,
otherwise a concrete registry id. A concrete-id override wins over a tag
override, which wins over the category default.

1. **Config** — `tempo-common.toml` via NeoForge `ModConfigSpec` (`TempoConfig`).
   Categories: `crops`, `animals.baby_growth`, `animals.breed_cooldown`,
   `animals.gestation`.
2. **Crop growth** — `CropGrowEvent.Pre` (`TempoEvents.onCropGrow`). The event
   fires server-only on every random-tick growth attempt but hides vanilla's own
   roll, so the multiplier maps to FORCE / DEFAULT / SUPPRESS. Slow-down is exact
   (rate scales to `M` × vanilla); speed-up is monotonic and approximate (we
   cannot read vanilla's per-tick chance to make it exact) — documented in
   `TempoRates.decideCrop`.
3. **Baby → adult** — scales the `AgeableMob` age step via `EntityTickEvent.Post`
   (`TempoEvents.scaleAging`, `age < 0`).
4. **Breed cooldown** — same handler for the post-breed cooldown counting down
   (`age > 0`); a larger multiplier drains the cooldown faster.
5. **Gestation (stretch, done)** — a per-mother serialized `AttachmentType`
   (`Expecting`). On a successful breed with gestation configured, the vanilla
   instant baby is cancelled (which makes vanilla start both parents' cooldown
   and reset love once), the mother is marked expecting until `now + ticks`, and
   `deliverIfDue` spawns the baby then. Default `0` ticks = vanilla instant.

Written against events, no mixins. The mod is entirely server-side.

## Why `ModConfigSpec`, not a datapack

A pack's pacing is set once at build time; reload-without-restart buys nothing
here. `ModConfigSpec` is the vanilla-simple way to ship one tunable file with no
datapack registry or reload plumbing, and its string-list overrides carry the
tag/id map cleanly (`TempoOverrides` parses them, malformed entries dropped so a
typo never bricks world load). The tag surface is already open for opting modded
animals in later, per the launch-scope boundary (vanilla animals only for now).

## Cross-system contracts (verified)

- **Serene Seasons.** The crop handler only ever sets FORCE / DEFAULT / SUPPRESS
  and leaves DEFAULT untouched, so a season-paused crop stays paused: at
  multiplier `1.0` a pre-set `DO_NOT_GROW` is preserved (GameTest
  `vanillaMultiplierPreservesASeasonPause`). Tempo never force-grows a
  season-paused crop unless the pack explicitly configures a `>1` multiplier for
  it. SS itself is not in the tempo-test env, so composition is proven at the
  event-contract level, not against a live SS install — flagged in NEEDS-CAPTAIN.
- **Hearthfolk Shepherd / Good Dog.** Tempo scales vanilla timers *underneath*
  those systems and does not double-count: a Shepherd- or player-triggered
  vanilla breed fires one `BabyEntitySpawnEvent`, so gestation/cooldown apply
  once (GameTest asserts the mother's cooldown is set exactly once). Wolf-pup /
  Good Dog interaction and Shepherd tuning defaults are captain calls — see
  `tempo/NEEDS-CAPTAIN.md`.

## Out of scope (pointers, not work)

- **Dynamic Trees growth** — DT 1.7.2 owns tree growth via its per-species
  `growthRate`; hooking DT's tick model would fight it. Tune trees in DT's own
  config, not here.
- **Day/night length + unskippable night** — Better Days (night `10→5`) + No
  Night Skip, handled in the pack-boot config pass, not this mod.

## Tests

- `./dev.sh test` — 24 JUnit (pure math + config parse/resolve), green.
- `./dev.sh gametest` — 6 headless GameTests over the live config path, green
  (`All 6 required tests passed`). Each test touches only its own disjoint config
  knob so the parallel batch never clobbers a sibling mid-flight.
