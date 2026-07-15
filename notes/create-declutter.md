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

| Group | Call | Mechanism | Status |
|-------|------|-----------|--------|
| Schematicannon auto-build (`empty_schematic`, `schematic_and_quill`, `schematic_table`, `schematicannon`) | Cut | Datapack recipe removal | **Done** — `datapacks/newhaven-declutter-v1` |
| Candy / tech-food (`chocolate`, `chocolate_bucket`, `bar_of_chocolate`, `chocolate_glazed_berries`, `sweet_roll`, `honeyed_apple`, `builders_tea`) | Hide from JEI | Client JEI blacklist (Lane 10) | Listed below, pending client pack |
| Combat / gadgets (`potato_cannon` + ammo, `extendo_grip`, cardboard sword + armor set) | **Keep** | — | — |
| Package logistics / Frogport (`packager`, `repackager`, `package_frogport`, postboxes) | **Keep** | — | — |
| Copycats (`copycats` — 48 blocks) | Keep | — | Entangled with `create_connected`; whole-drop unsafe. Hide via JEI list only if desired. |
| `create_power_loader` (chunk loaders) | **Keep, admin-gated** | — | Load-bearing: config.md §Engineering makes it the owner of chunk-loading (`maxPlayerClaimForceloads = 0`). Do not cut. |

Kept-and-must-not-cut Create items that read like junk: `wheat_flour`, `dough`,
`honey` / `honey_bucket` (real recipe ingredients); `cinder_flour` / `blaze_cake`
(Blaze Burner super-heat fuel).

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

## Open — captain call

- **`CreateDragonsPlus` cut** (~109 entries, mostly duplicate Dye Depot / Dyenamics
  dye colors — the single biggest JEI declutter). It is only in the pack as a
  **Central Kitchen dependency**, and Central Kitchen was deferred at the 2026-07-12
  boot smoke. Cut both together, or keep both. If cut: remove `CreateDragonsPlus`
  and `create-central-kitchen` from `create/modset.txt`, then `create/scripts/sync_mods.sh`.
- **`createrailwaysnavigator`** (10 entries) — already deferred from the boot trim;
  confirm it is out of the shipping modset.
