# Create trim boot smoke — 2026-07-12

Lane 04 Create Infrastructure. Clears the workstreams §04 "Dedicated-server
addon compatibility pass" gate: does the recommended Keep-tier Create trim
co-load cleanly on a real dedicated server?

**Result: PASS.** Reached `Done (17.366s)!` with all 8 Keep-tier Create addons
loaded, none of the 4 deferred addons present, and **zero ModLoadingException**.

## What booted

- Compose: `server/compose.create-smoke.yml` (throwaway; own gitignored
  `create-smoke/data` + `create-smoke/mods`, ports 26220 game / 26230 RCON,
  RCON password `newhaven`).
- Toolchain: itzg/minecraft-server, NEOFORGE, MC 1.21.1 / NeoForge 21.1.235, 8G.
- Mod set: the confirmed-core **105-jar** trim = the 109-jar worldgen/core set
  (hardlinked from `server/data/mods/`) **minus** the four deferred Create
  addons. 104 discovered as mod files; `kotlinforforge-5.12.0-all.jar` loads as
  a language provider (accounts for the 105th mounted jar).

### Keep-tier Create trim — all present (`Found mod file`)

| Jar | Loaded |
|-----|--------|
| `create-1.21.1-6.0.10.jar` (+ bundled ponder, flywheel) | ✅ |
| `sliceanddice-neoforge-4.3.2.jar` (+ bundled atmosphere) | ✅ |
| `railways-0.2.1+neoforge-mc1.21.1.jar` (Steam 'n' Rails, the boot gate) | ✅ |
| `copycats-3.0.4+mc.1.21.1-neoforge.jar` | ✅ |
| `createdeco-2.1.3.jar` | ✅ |
| `interiors-1.21.1-neoforge-0.6.1.jar` | ✅ |
| `create_connected-1.3.2-mc1.21.1.jar` | ✅ |
| `create_power_loader-2.0.5-mc1.21.1.jar` | ✅ |

### Deferred — confirmed ABSENT from the loaded set

`createrailwaysnavigator-…-beta-0.9.1-C6`, `create-central-kitchen-2.5.0`,
`CreateDragonsPlus-1.11.2b`, `dragonlib-…-beta-3.0.28`. Grep of the full log for
each returned nothing loaded.

## Evidence

- Server reached `Done (17.366s)!`
- RCON `list` → `There are 0 of a max of 20 players online`
- RCON `datapack list` → 10 enabled built-ins, including
  `create:dynamic_data` and `railways:phantom_track_override` — Create and
  Steam 'n' Rails both registered their runtime data packs.
- `ModLoadingException`: **0**.
- Steam 'n' Rails (the §04 launch-core boot gate) co-loaded and reached Done
  with the rest of the trim. Boot-only: **train route creation / schedule /
  restart / reconnect is still untested** and remains the §04 train gate.

## ERROR characterization — 301 lines, all benign (none fatal, none trim-caused)

| Bucket | Count | Verdict |
|--------|-------|---------|
| `LootDataType` "Unknown registry key" — `railways:track_*` for other-mod woods (twilightforest etc.) | 276 | Benign. Cross-mod compat loot tables Steam 'n' Rails ships for wood mods **not in this pack**; vanilla skips the unparseable table. The referenced blocks don't exist here anyway. |
| `LootDataType` — `create_connected:*_fan_dyeing_catalyst` (dye_depot) | 16 | Benign. Same shape — compat loot for dye/fan items from mods not installed. |
| `RuntimeDistCleaner` "load class net/minecraft/client/Minecraft for invalid dist DEDICATED_SERVER" | 4 | Benign by design — mods safely aborting a client-only class load on a dedicated server. |
| `RecipeManager` `createdeco:placard` — malformed either-codec ingredient | 1 | Benign to boot; the placard recipe silently drops. **createdeco is Keep-tier — see captain decision #1.** Not new/trim-caused; inherent to createdeco 2.1.3. |
| `RecipeManager` `fairylights:color_changing_light` "width must be greater than zero" | 1 | Benign; non-Create mod. One fairylights recipe drops. |
| `TagLoader` `neoforge:ingots/iron`, `neoforge:nuggets/gold` from `mod/fairylights` | 2 | Benign; non-Create fairylights tag files. |
| `DataMapLoader` `modid:example` dimension entry | 1 | Benign placeholder/example datamap shipped by a mod. |

WARN lines (342) are all standard mixin refmap-not-found (dev-env) notices,
copycats `@Unique` method discards, and one optional create_connected
`ThrottleLeverBlockMixin` whose target mod ("simulated") isn't present — all
expected in production and none Create-fatal.

## Captain decisions needed

1. **createdeco:placard recipe drop** — createdeco 2.1.3 ships a malformed
   placard recipe (`{"id":"minecraft:white_dye"}` where the either-codec wants a
   tag/item form), so the placard is uncraftable. It's a Keep-tier mod. Options:
   accept (placards aren't launch-core), datapack-override the recipe, or watch
   for a createdeco bump. Not a boot blocker.
2. **Steam 'n' Rails train gate still open** — this smoke proves boot co-load
   only. The §04 "does the unofficial 1.21.1 port survive route creation,
   schedule, movement, restart, reconnect" gate needs a live in-world train
   pass before trains become a launch quest feature.
3. **Power Loader policy** unchanged — still needs the admin-gate /
   recipe-disable decision plus live TPS/chunk-cap testing (§04 Decisions).
4. **Generated Create config dump** — this boot wrote Create's default configs
   into the gitignored `create-smoke/data`; a follow-up can harvest them for the
   stress/generator-nudge values (kills the §04 "Java-values" gap) before the
   throwaway world is discarded next run.

## Cross-lane reminder

Small Ships cannons must ship defanged: `shipGeneralCannonDestruction = 0`
(workstreams §02 Small Ships decision) — cannons are optional fun, never
progression or ordinary-sea harassment. Out of Create scope but flagged here so
the Create/rail infra pass doesn't leave it unwatched.

## Reproduce / teardown

```
docker compose -f server/compose.create-smoke.yml up -d
docker logs -f new-haven-create-smoke 2>&1 | grep -m1 "Done"
docker exec new-haven-create-smoke rcon-cli list
docker compose -f server/compose.create-smoke.yml down -v
```

Mods dir is assembled by hardlinking `server/data/mods/*.jar` (minus the four
deferred addons) into `server/create-smoke/mods/`; both dirs are gitignored.
