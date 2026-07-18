# STATUS — New Haven DT species (Still Life trees)

Custom Dynamic Trees treepack giving Still Life's exotic trees real DT growth.
Branch `feat/dt-still-life-species`. Resource-only mod `newhaven-trees` (lowcodefml,
no Java). **All 5 species build, register, and match Still Life on block + shape;
worldgen mapping + feature cancellers wired. Not yet feel-passed in real terrain.**

## Built + verified (test server `new-haven-dt-test`, flat world)
- **5 species** cypress, pine, larch, cedar, olive — all register, JoCode worldgen path live.
- **Blocks match Still Life exactly** (verified in-world by reading grown-tree NBT):
  - cypress/pine → custom family → `stripped_spruce_log` + `spruce_leaves`
  - larch → `dynamictrees:dark_oak` → `dark_oak_log` + `acacia_leaves`
  - cedar → `dynamictrees:oak` → `oak_log` + `birch_leaves`
  - olive → custom family → `acacia_wood` + `birch_leaves`
- **Shapes** (branch-height, decoded from JoCodes, all inside SL trunk-placer range):
  cypress 8–14, pine 18–26, larch 7–12, cedar 9–11, olive 7–9.
- **Worldgen mapping** `trees/newhaven/world_gen/default.json`: is_taiga→pine,
  is_forest→cedar, pine_woods→pine, larch_woodlands→larch, mediterranean_forest→
  cypress/cedar/olive mix, sparse mediterranean/alpine→olive/pine, oceans/rivers→null.
- **Feature cancellers** remove SL static tree features in forest+taiga+named
  mediterranean biomes (tropical/palm biomes excluded — SL palms stay).

## Next up (resume here)
1. **Captain feel-pass in REAL worldgen** — flat test world can't generate SL biomes.
   Deploy the jar into an actual SL world and inspect a forest/taiga/mediterranean chunk.
2. Confirm feature cancellers actually suppress SL trees only where DT places them
   (not double-stacking, not clearing tropical palms).
3. Density tuning per biome after visual inspection.
4. Wire into the main pack mods folder + add a MERGE-QUEUE entry to land.

## Open threads / caveats
- Leaf canopy is DT-procedural — the offline JoCode decoder can render the exact
  branch skeleton but only approximates leaves. Real crown shape needs the in-world pass.
- Palm has no DT equivalent (custom growth logic) — stays a Still Life static tree.
- growpulse hand-growth is stochastic (olive/cypress sometimes starve). Irrelevant to
  worldgen (JoCode path), only affects manual test-growing.

## Resume commands
```
# worktree
cd ~/worktrees/feat-dt-still-life-species/newhaven-trees
# rebuild jar
cd src && jar cf ../build/libs/newhaven-trees-1.0.0.jar . && cd ..
# stage + boot test server
cp build/libs/newhaven-trees-1.0.0.jar ../server/dt-test/dt_test_data/mods/
cd ../server/dt-test && sudo docker compose -f compose.dt-test.yml restart dt-test
# offline JoCode decoder / accuracy gallery
#   scratchpad: dtvis/decode.py, gallery.py, build_html.py
```
