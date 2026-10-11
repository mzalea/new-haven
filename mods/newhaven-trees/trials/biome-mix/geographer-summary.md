# Geographer proposal: summary

51 rows (all 58 mandatory biomes covered, plus 6 rivers and 3 tiny highlands) and 18 treeless.

## What the map actually is
The map is not laid out by latitude. It has two axes:
- **A cold dome in the south-centre interior.** A glacier (arctic_desert) sits inland at low elevation (y 77-88), with rings around it: tundra, then taiga, then birch, then mixed forest, then oak forest, then the warm heartland. The "cold south" is this dome. The real south coast is warm temperate and Mediterranean.
- **A wet-dry-wet sequence running west to east.** Savanna and mangrove in the west lobe, then the warm temperate heartland (spawn), then a north-south dry corridor (xeric, semi-desert, desert, with a thin savanna fringe), then the rainforest block in the east. The dry corridor works like a rain shadow between the heartland and the rainforest.
- The north lobe and the south-west islands are Mediterranean. Beaches are wide everywhere and make up 26% of the land.

## Belts and their signatures (what a player names from the air)
| Belt | Biomes, then the signature of each |
|---|---|
| Rainforest (east) | old growth: **kapok** (mega_jungle) / rainforest: **jungle** / monsoon: **teak-type domes** (dark_oak_forest) / peaks: **azalea** elfin forest |
| Savanna (west lobe, NW, east fringe) | humid: **marula** / wooded: **acacia** / grassland: **baobab** / dry forest: **teak domes** / flooded: fever-tree **acacia** / **mangrove** |
| Dry corridor | xeric: **acacia** / semi-desert: **wild olive** / wooded semi-desert: **field oak** (encinal) / oasis: **willow + date palm** / arid highlands: **cedar** / desert interior: treeless |
| Mediterranean (N lobe, SW isles) | forest: **cypress** over holm oak / maquis: **olive** / steppe: **cedar** / wooded steppe: **Aleppo-type black pine** / shrub steppe: **juniper-type cypress** |
| Warm heartland (spawn) | woodlands: **linden** (chestnut stand-in) / clearings: **walnut** / highlands: **fir** |
| Temperate | forest: **oak_forest** / old growth: **beech** / forest-steppe: **field oak + birch groves** |
| Boreal ring (outside to inside) | mixed: **spruce** over broadleaf, then birch: **tall_birch**, then evergreen taiga: **fir**, then cold taiga: **spruce**, then clearings: **pine heath**, then wooded tundra: **larch**, then tundra: treeless |
| Cold wetlands (west of the dome) | swamp: **willow** / mire: **bog pine** / fen: **birch** / bog: **tamarack larch** (with rare pale oak in mire and bog only) |
| Coasts | tropical: **coconut** / savanna, arid, Mediterranean: **palm** (olive and umbrella pine on the back dune) / temperate: **maritime black pine** / taiga and tundra beaches: treeless |

## Transitions I designed
Each row's `edge` list carries the neighbour's species, so a border fades instead of cutting.
- **Rainforest to savanna:** jungle, then teak domes (monsoon), then marula (humid), then acacia (wooded). Gallery jungle follows the savanna rivers (water_edge), so the rainforest reaches into the savanna along the water.
- **Heartland to Mediterranean:** linden/oak woodland takes in cypress and umbrella pine toward the coast. The Mediterranean forest takes in linden on its inland side. Walnut parkland grades into juniper shrub steppe.
- **Temperate to boreal:** oak forest, then spruce appears over the broadleaf (mixed), then a white tall-birch band, then flat-topped fir, then pure narrow spruce, then open larch. From the air this reads as a dark target around the white glacier.
- **Dry corridor:** acacia, then olive/juniper, then open sand. Cedar comes in from the Mediterranean steppe, field oak from the wooded savanna side.
- **Rivers:** each river row gets a riverside tree, so the blue network shows as a line of trees. Willow in the temperate south, plane (willow stand-in) in the Mediterranean, palm in the desert and rainforest, gallery jungle in the savanna.

Spruce goes from 25 biomes today to 11 palettes (2 as signature), all in the boreal ring plus a few edges. Birch now has homes in the boreal ring and the forest-steppe only.

## How I set density
Today's density and chance are what produced today's grain (trees plus bare roots per wild chunk). So reproducing the grain means **keeping today's density and chance wherever a biome already had a row** (42 rows). Rivers keep the `is_river` catch-all (`noise()`, chance 1.0) that produced their grain.

I set values myself only where nothing existed:
- **Beaches** (grain about 0.02, because nothing could root in sand): `noise() * 0.1` to `0.2` at chance 0.3 to 0.5. That gives a thin palm line on tropical beaches and almost bare temperate and arid sand. This is a new design call, not a reproduction.
- **tropical_highlands and cold_steppe** (grain about 0.17): `noise() * 0.1`, chance 0.3.

The response to density is not linear. Forests give about 6 trees per unit of density × chance; savannas give 13 to 20; wetlands scale with their land share. A ratio-based remap would have doubled the savannas.

## Wishlist (5)
1. **sweet_chestnut** (stand-in linden_forest): the honest signature for the warm heartland woodland.
2. **holm_oak** (stand-in oak_forest): the evergreen canopy of the Mediterranean forest and maquis.
3. **juniper** (stand-in cypress): dry steppe, semi-desert and dry highlands.
4. **oriental_plane** (stand-in river): Mediterranean and heartland riversides.
5. **teak** (stand-in dark_oak_forest): monsoon and tropical dry forest, which have no species of their own.

## What surprised me in the census
- **evergreen_taiga is 0.01 live trees against 2.73 bare roots per chunk.** The biggest ring on the map is visually dead today. cold_taiga (0.26/2.86), temperate_mixed (0.75/2.51), birch_forest (0.22/1.32) and tropical_rainforest (0.95/2.88) are close behind. The bare-root loss is concentrated in the conifer and birch ring.
- **The live `world_gen/default.json` places `newhaven:beech`** in arid_desert, arid_highlands, semiarid_desert, xeric_shrubland and desert_wetlands (beech only), and in wooded_semiarid_desert. That breaks the owner's beech rule today and differs from table-today.json. The desert grains (arid_highlands 2.86) were produced with a large beech footprint, so swapping in olive, acacia or cedar may change the counts there.
- **fen has desert climate in Still Life** (T 2.0, D 0.0, no rain), yet it sits between evergreen_taiga, taiga_beach and the bogs. I followed geography (boreal birch carr).
- The glacier is a low inland basin, not a mountain. arctic_desert median is y 88, below some forests.
- Beaches outnumber every forest type, and tropical_beach alone (7.7%) is bigger than temperate_forest.
- arid_highlands (123 chunks) is the densest small biome, at 2.86 trees per chunk.
