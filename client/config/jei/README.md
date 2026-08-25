# Pack-owned JEI ingredient blacklist

`blacklist.json` is New Haven's client-shipped JEI hide list. It is copied verbatim
into the generated client packs (`client/modpack/config/jei/` and
`client/modpack-beta/config/jei/`) by `scripts/gen-client-pack.sh`, so every player
gets it with no per-player hide-list maintenance. JEI reads it on launch.

JEI (`19.39.0.372`, NeoForge 1.21.1) stores this file as a JSON array. Entry format
is fixed by JEI's own codec (`mezz.jei.library.config.EditModeConfig$FileSerializer`):

- The **first array element is the schema header** `{"version":2}` — required.
- Each later element is one hidden ingredient:
  `{"hide_mode":"<SINGLE|WILDCARD>","ingredient":{"type":"item_stack","id":"<namespace:item>"}}`
  - `type` is the JEI ingredient-type uid; for items it is `item_stack`
    (`mezz.jei.api.constants.VanillaTypes.ITEM_STACK`).
  - The inner ingredient is encoded with vanilla `ItemStack.STRICT_SINGLE_ITEM_CODEC`,
    so a plain item is just `{"id":"namespace:item"}` (no `count`).
  - `WILDCARD` hides every NBT/subtype variant of the item; `SINGLE` hides one exact
    stack. Use `WILDCARD` for whole-item removal.
- **The codec is strict** — do not add comment keys or extra fields to entries or to
  the header; an unknown field makes JEI drop that entry silently. Keep all commentary
  in this README, never inside `blacklist.json`.

There is no mod-namespace wildcard in this format: JEI blacklists are per-item. Keep
the list small and evidence-backed rather than enumerating whole mods.

## What is hidden and why

Only items with hard, in-repo ground truth that they are unobtainable on New Haven:

| Item | Why hidden |
|------|-----------|
| `create:schematicannon` | Recipe disabled in `pack/datapacks/newhaven-declutter-v1` (`neoforge:false` condition). Schematic toolchain intentionally removed. |
| `create:schematic_table` | Recipe disabled in `newhaven-declutter-v1`. |
| `create:schematic_and_quill` | Recipe disabled in `newhaven-declutter-v1`. |
| `create:empty_schematic` | Recipe disabled in `newhaven-declutter-v1`. |
| `create:schematic` | Written-schematic byproduct of the disabled toolchain; no survival acquisition path. |

The items stay registered client-side (Create ships their models), so JEI shows them
with no recipe — exactly the misleading clutter issue #108 targets.

## Deliberately NOT hidden

Content whose server-side disable does not clearly de-clutter JEI, or which is
legitimate-but-hard-to-find, is left visible pending in-client confirmation of its
client registration state. See the issue #108 PR for the full classification and the
follow-up candidates (supplementaries disabled features, aquaculture neptunium,
naturalist safari mobs), which need a live client to confirm each item is actually
registered before hiding.

## Regenerating / editing

Edit `blacklist.json` here, then re-run `scripts/gen-client-pack.sh` (both channels)
to propagate it into the packs. `scripts/ci/validate-client-jei.py` format-checks this
file and asserts the generated packs include it.
