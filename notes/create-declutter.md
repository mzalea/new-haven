# Create declutter — Lane 04

Trim junk and out-of-theme items from the Create stack. Guiding line: Create is
cozy settlement infrastructure, not tech-grind. Two removal mechanisms, and which
one applies decides whether an item truly disappears from JEI:

- **Whole-mod drop** — remove the jar; everything it registers is gone from JEI and
  creative automatically. No datapack.
- **In-Create item** — the item ships inside a kept mod (e.g. chocolate is in Create
  itself). A datapack can make it *uncraftable*, but hiding the JEI icon is a
  **client-side JEI blacklist** shipped in the client pack (Lane 10). JEI is a
  client mod — it is not in `server/data/mods`, so the icon-hide cannot be authored
  server-side here.

## Decided

Principle (captain, 2026-07-14): **Create stays settlement infrastructure — it is
not the food engine.** Create must not let one player automate away hunger, and the
pack must not carry duplicate items across mods.

| Group | Call | Mechanism | Status |
|-------|------|-----------|--------|
| Slice & Dice (`sliceanddice` — Slicer + Sprinkler/Fertilizer) | **Cut** | Whole-mod drop | The main food automator (Create↔Farmer's Delight). Its growth mechanic also duplicates Universal Bone Meal + Serene Seasons. |
| Central Kitchen (`create-central-kitchen`) | **Cut** | Whole-mod drop | Second food-automation bridge (routes FD / Extra Delight recipes into Create machines). Requires DragonsPlus. |
| `CreateDragonsPlus` (~109 entries, mostly duplicate dyes) | **Cut** | Whole-mod drop | Only present as Central Kitchen's dep. Biggest single JEI declutter. Check `DragonLib` for orphaning after this. |
| Schematicannon auto-build (`empty_schematic`, `schematic_and_quill`, `schematic_table`, `schematicannon`) | Cut | Datapack recipe removal | **Done** — `datapacks/newhaven-declutter-v1` (landed). |
| Candy / tech-food (`chocolate`, `chocolate_bucket`, `bar_of_chocolate`, `chocolate_glazed_berries`, `sweet_roll`, `honeyed_apple`, `builders_tea`) | Hide from JEI | Client JEI blacklist (Lane 10) | Listed below, pending client pack. |
| Base Create farm tools (Mechanical Harvester / Plough / Deployer) | **Keep** | — | Verified compatible with Right Click Harvest, Universal Bone Meal, Serene Seasons — overlapping options, no conflict. They auto-harvest only *raw* crops; meals still need hand-cooking. |
| Combat / gadgets (`potato_cannon` + ammo, `extendo_grip`, cardboard sword + armor set) | **Keep** | — | — |
| Package logistics / Frogport (`packager`, `repackager`, `package_frogport`, postboxes) | **Keep** | — | — |
| Copycats (`copycats` — 48 blocks) | Keep | — | Entangled with `create_connected`; whole-drop unsafe. Hide via JEI list only if desired. |
| `create_power_loader` (chunk loaders) | **Keep, admin-gated** | — | Load-bearing: config.md §Engineering makes it the owner of chunk-loading (`maxPlayerClaimForceloads = 0`). Do not cut. |

Kept-and-must-not-cut Create items that read like junk: `wheat_flour`, `dough` (no
other mod adds flour/dough — not duplicated); `honey` / `honey_bucket` (real recipe
ingredients); `cinder_flour` / `blaze_cake` (Blaze Burner super-heat fuel).

### Applying the three mod cuts

`create/modset.txt` is the catalog allowlist — the three lines are commented out
there. The actual pack removal is an operational step: drop
`sliceanddice-*.jar`, `create-central-kitchen-*.jar`, and `CreateDragonsPlus-*.jar`
from `server/data/mods/` (and exclude them from the Lane 10 packaging manifest),
then re-run a boot smoke to confirm nothing dangles. Check whether `DragonLib` is
now orphaned and cut it too if nothing else depends on it.

## What the datapack does

`newhaven-declutter-v1` overrides the four Create schematic-toolchain crafting
recipes with a `neoforge:false` condition, so they never load. The Schematicannon
and its schematic tools become uncraftable in survival; the feature is gone without
touching the Create jar. Reversible — delete the datapack to restore. `crafting_blueprint`
is deliberately left alone (a QoL crafting helper, not auto-build).

## JEI hide-list for Lane 10 (client pack)

Add these ids to the client `config/jei/` blacklist so their icons stop appearing.
Confirm the exact JEI blacklist file/format against the JEI jar in the client pack
before writing it — JEI is not present in `server/data/`.

```
create:chocolate
create:chocolate_bucket
create:bar_of_chocolate
create:chocolate_glazed_berries
create:sweet_roll
create:honeyed_apple
create:builders_tea
```

The four auto-build items may also be added to the JEI list to hide their icons
(the datapack already makes them uncraftable): `create:empty_schematic`,
`create:schematic`, `create:schematic_and_quill`, `create:schematic_table`,
`create:schematicannon`.

## Follow-ups

- **`createrailwaysnavigator`** (10 entries) — already deferred from the boot trim;
  confirm it is out of the shipping modset / `server/data/mods`.
- **Orphan `crushed_raw_<metal>`** — Create registers crushed raw ores for many
  metals for cross-mod compat. The pack has no home mod for aluminum, osmium,
  nickel, platinum, silver, uranium, or quicksilver, so those `create:crushed_raw_*`
  items are orphan JEI clutter (not duplicates). Add them to the Lane 10 JEI
  hide-list. Keep the ones with a real home (iron, gold, copper, zinc, lead, tin).
- **Pack-wide duplicate-item audit** — the "no duplicate items across mods" goal is
  bigger than Create: overlapping foods/ingredients across Farmer's Delight, Ocean's
  Delight, Let's Do: Vinery, and Aquaculture Delight, plus overlapping growth/harvest
  mechanics. This is the planned duplicate-food / JEI pass (workstreams §Interface) and
  wants its own lane — a cross-pack pass, not a Create-only one.
