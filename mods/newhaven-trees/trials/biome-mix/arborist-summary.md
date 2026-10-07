# Arborist proposal: who stands together

`proposal-arborist.json`: 59 rows (all 43 mandatory tree biomes, plus 6 river banks and 10 small or off-census biomes that already have rows today, so none of them lose a row), 15 treeless. Signature is always weight 6. Density and chance stay as they are today, except for the 13 new rows (beaches, lush_tundra, tropical_highlands, 5 rivers).

## Communities by belt
- **Tropical wet.** old_growth_tropical_rainforest: kapok standing over a jungle canopy, with azalea and palm underneath. It is the only biome where kapok is common. tropical_rainforest: jungle and palm, with kapok at weight 1. Rainforest river banks: palm and jungle.
- **Tropical seasonal.** monsoon_forest: jungle (in place of teak and sal), marula and catechu acacia, with palmyra palm. tropical_dry_forest: marula and acacia with baobab (Miombo/Madagascar). Jungle is gone from the dry forests.
- **Savanna.** humid: acacia, marula, baobab and borassus palm. wooded: acacia and marula, with baobab. grassland: lone acacias and baobab. flooded: palm islands with marula and acacia (Okavango/Llanos).
- **Coast, tropical.** mangrove_marsh: red mangrove in front, white mangrove behind. tropical and savanna beaches: coconut and palm, with buttonwood or a baobab.
- **Warm temperate.** woodlands: oak-hickory-linden, i.e. oak_forest, linden_forest and walnut (in place of hickory), with black cherry. Clearings use the open-ground field forms of the same trees. wooded_highlands: fir-spruce with beech below.
- **Temperate broadleaf.** temperate_forest: beech-oak with wild cherry. old_growth: giant oaks (dark_oak_forest), linden and beech, with pale oak at 1 in 15.
- **Hemiboreal and boreal.** temperate_mixed: Scots pine, spruce and oak. birch_forest: tall birch, with pine and young spruce. evergreen_taiga: wet coastal forest of giant spruce, spruce and fir. cold_taiga: spruce-larch-birch. clearings: birch, then larch, then spruce, the way a burn regrows. wooded_tundra and lush_tundra: open larch, with lush_tundra very sparse.
- **Wetlands.** bog: tamarack (larch) and black spruce muskeg. fen: birch with alder carr. mire: pine mire. temperate_swamp: willow with wet-ground oak. Pale oak is rare (1 in 14) in all four. desert_wetlands: an oasis of date palm and acacia.
- **Mediterranean.** forest: holm oak (oak_forest), black pine and cypress, with olive. shrubland: olive maquis. wooded steppe: dehesa of field oak and olive, with an umbrella pine. steppe: juniper (cypress). shrub_steppe: olive and juniper. Highlands: cedar, black pine and fir.
- **Dry.** xeric, semiarid and wooded_semiarid: acacia with African or Saharan wild olive. arid_highlands: relict cypress or juniper with olive. mixed_forest_steppe: field oak and birch groves, linden and wild apple (East European forest-steppe).
- **Other beaches.** mediterranean: palm, with stone pine on the dunes and olive just behind. arid: palm and acacia. temperate: pine dunes. taiga: very sparse pine and birch.

## Exclusions applied
- Spruce comes out of every warm-temperate, Mediterranean and temperate-broadleaf row. It now grows only in boreal, montane and wet-cold rows (9 live biomes, down from 25).
- Birch comes out of temperate_forest, old_growth, temperate_marsh, pine_woods and the warm belt. It stays in boreal, wetland and forest-steppe rows (11 live biomes, down from 17).
- Apple, dark cherry and walnut are no longer a filler trio in every temperate row. Each now appears only where it is part of the real community.
- Beech appears in no row named arid, desert, xeric or steppe, including mixed_forest_steppe. Marula appears in no rainforest. Azalea appears on no beach and only in rainforest or montane cloud-forest rows. Kapok grows only in the two rainforests.
- Mega spruce now grows only in evergreen_taiga, the wettest boreal biome. Pine is out of evergreen_taiga, because it is a dry-ground tree. Oak_forest is out of the rainforests and the field oak is out of wooded_semiarid_desert, because both are temperate trees. Cedar is out of the lowland Mediterranean rows except one edge tree in shrub_steppe.
- Pale oak grows in exactly 5 rows (bog, fen, mire, temperate_swamp, old_growth_temperate), at 1 in 14 or 15.
- Treeless (15): arctic and polar deserts, barren and snowy tundra, arctic_wetlands, the alpine snow tundra, tundra_beach, arid_desert interior, both marshes, flooded_grasslands, and the three dry cold steppes.
- Unused key: dark_oak (field form). Pale oak already covers the dark-oak shape on open wet ground.

## Wishlist (5)
| new species | why | stand-in |
|---|---|---|
| holm_oak | The evergreen oak of Mediterranean forest, maquis and dehesa. Holm oak is what makes that belt read right. | oak_forest / oak |
| stone_pine | The umbrella pine of Mediterranean dunes and dehesa, which together are about 7% of the land. | black_pine |
| alder | Alder carr is the tree of fen, mire and swamp. Crack willow is too low and too open to stand in for it. | river |
| aspen | The other half of every birch grove, burn and forest-steppe island. | birch |
| hazel | The missing shrub layer under temperate oak and beech. Azalea is the wrong biome. | apple |

Deferred: ash (linden covers the moist broadleaf role) and teak (jungle covers monsoon_forest).

## Census surprises
- **Bare trees outnumber living ones in the conifer and rainforest belts.**
  - evergreen_taiga has 0.01 trees and 2.73 bare per wild chunk.
  - cold_taiga has 0.26 and 2.86.
  - temperate_mixed_forest has 0.75 and 2.51.
  - tropical_rainforest has 0.95 and 2.88.
  - The leaf-type rot (#336) is still eating these belts. A new palette will not show there until that is fixed.
- **Beaches are 26% of the land and grow almost no trees.** The beach rows are new, with low density. tropical_beach alone is 7.7% of the land.
- **fen's climate is a desert value.** The census gives it T2.0 and rain 0, but it borders taiga_beach, evergreen_taiga and bog. I built it from its neighbours.
- **desert_wetlands has an empty species list today but shows 1.39 trees per chunk.** Those trees come from somewhere other than this table.
- **lush_tundra is 1.5% of the land with no row and rain 0.** I made it a very sparse larch fringe off the forest-tundra.
- **tropical_highlands sits at a median y216**, far above everything else, so it got montane pine-oak.
