# Needs captain — lane-03-crop-death-datapack

## §6.2 crop-death tag datapack (datapacks/newhaven-crops-v1/)

### Certain (verified from jars, no live check needed)
- **FD crops**: FarmersDelight-1.21.1-1.3.2.jar ships its own SS integration but adds
  **only `farmersdelight:onions`** to `unbreakable_infertile_crops`. Rice, tomatoes,
  and cabbages are in FD's SS *seasonal* tags (summer/autumn/winter) but NOT protected —
  so they currently **die** out of season. Our datapack adds them (block IDs verified
  from FD `data/minecraft/tags/block/crops.json` + blockstate names):
  `rice`, `rice_panicles`, `onions` (redundant, harmless), `tomatoes`,
  `budding_tomatoes`, `tomatoes_on_rope`, `cabbages`.
- **Vanilla crops**: SS base `unbreakable_infertile_crops` (read from the SS jar) does
  NOT contain `wheat`, `potatoes`, `carrots`, `beetroots` — they are in SS seasonal
  tags and die out of season. Added all four.

### Uncertain — needs live-server confirmation
- **Vinery grapes** (`vinery:*_grape_bush*`, 8 biome-varietal bush blocks): Vinery
  1.5.3 ships **no** SS integration (no `data/sereneseasons/` tags in the jar) and the
  grape bushes are in no SS seasonal tag. SS's crop-death mechanic only fires on blocks
  it treats as seasonal crops, so grapes likely grow **year-round** under SS today and
  adding them to `unbreakable_infertile_crops` is a **harmless protective no-op** until
  the §6.5 season-mapping lane puts them in a seasonal tag. Included as a belt-and-braces
  measure. **Confirm**: whether SS actually kills grape bushes out of season (it may not).
- **Vinery cherry**: cherry is a **tree** crop (`vinery:dark_cherry_sapling` →
  `vinery:dark_cherry_leaves`), not a farmland crop. SS's crop-death targets farmland
  crops, and `minecraft:cherry_sapling` is already in the SS base tag. **Not added** —
  a leaves block is not the kind of crop SS breaks. Confirm this is acceptable.
- **Meadow forage**: letsdo-meadow 1.4.8 has **no crop block** — its "forage" is vanilla
  `sweet_berry_bush`/`honey` + Meadow dairy (RECIPE_BOOK §Farming Gates row). Meadow's
  own plant blocks are decorative flowers (alpine_poppy, delphinium, etc.), which
  RECIPE_BOOK warns against misclassifying as food. **Nothing added** for Meadow.

### Path note
- SS jar uses the 1.21 singular directory `data/sereneseasons/tags/block/` (not the
  `.../blocks/` the brief wrote). Datapack matches the jar (singular). Confirmed against
  the existing `datapacks/newhaven-fishing-v1` which also uses singular (`loot_table/`).
