# Mob And Entity Index

> Source: current `demo/data/mods` jar set plus vanilla Minecraft 1.21.1, checked 2026-07-16. This is a player-facing launch-planning index, not an exhaustive internal `EntityType` registry dump. It lists living mobs and notable gameplay entities; it does not list every projectile, particle, temporary marker, falling block, item entity, XP orb, or internal renderer helper.

## Reading This List

| Term | Meaning |
|------|---------|
| Exact tag | Spawn biome/block data was visible in jar datapack JSON. |
| Vanilla/default | Vanilla Minecraft rules or vanilla structure placement. |
| Code/config-driven | The mod exposes the entity, but the full spawn rule is registered in code/config rather than obvious datapack JSON. Verify in a live world before tuning. |
| Not natural | Spawn egg, command, crafting, structure, conversion, or player action rather than ordinary wild spawning. |

## Vanilla Mobs

### Passive, Utility, And Village Mobs

| Entity | Where It Spawns / Appears | Purpose In New Haven |
|--------|----------------------------|----------------------|
| Allay | Pillager outposts, woodland mansions | Rescue/follower utility; light exploration reward. |
| Armadillo | Savanna/badlands style warm dry biomes | Ambient wildlife; source of scutes for wolf armor. |
| Axolotl | Lush caves, underwater clay | Lush cave ambience; aquatic companion and predator. |
| Bat | Underground dark spaces | Cave ambience. |
| Camel | Desert villages | Settlement/travel flavor. |
| Cat | Villages, swamp huts | Village life, creeper deterrence, pets. |
| Chicken | Grassy overworld animal spawns, villages | Livestock, eggs, food, feathers. |
| Cod | Oceans, cold/normal waters | Common fish and food baseline. |
| Cow | Grassy overworld animal spawns, villages | Livestock, milk, beef, leather. |
| Donkey | Plains/savanna style biomes | Early pack animal and overland transport. |
| Frog | Swamps, mangrove swamps; tadpoles grow by temperature | Wetland ambience, froglights through magma cube interaction. |
| Glow Squid | Underground water | Cave water ambience and glowing ink. |
| Horse | Plains/savanna style biomes | Overland travel. |
| Mooshroom | Mushroom fields | Rare biome livestock and mushroom food loop. |
| Mule | Horse/donkey breeding | Player-created pack animal. |
| Ocelot | Jungles | Wild cat ambience. |
| Parrot | Jungles | Pet and jungle ambience. |
| Pig | Grassy overworld animal spawns, villages | Livestock and food. |
| Pufferfish | Warm/lukewarm ocean | Hazard fish, brewing ingredient, fish variety. |
| Rabbit | Deserts, snowy biomes, some forests | Small wildlife and food. |
| Salmon | Rivers and cold/frozen ocean waters | Common fish and food baseline. |
| Sheep | Grassy overworld animal spawns, villages | Wool, mutton, settlement economy. |
| Skeleton Horse | Lightning trap event | Rare mount encounter. |
| Sniffer | Hatched from suspicious sand eggs | Ancient plant discovery loop. |
| Snow Golem | Player-built | Utility/novelty defender, snow source. |
| Squid | Rivers and oceans | Ink source and water ambience. |
| Strider | Nether lava seas | Nether lava traversal. |
| Tadpole | Frog breeding | Frog lifecycle. |
| Tropical Fish | Warm/lukewarm oceans, lush cave water | Aquarium/ambient fish and bucket collection. |
| Turtle | Beaches | Coastal ambience, scutes, eggs. |
| Villager | Villages, igloo curing, breeding | Settlement life; Hearthfolk upgrades these without adding a new entity type. |
| Wandering Trader | Periodic player-adjacent spawn | Occasional trade flavor. |

### Neutral Mobs

| Entity | Where It Spawns / Appears | Purpose In New Haven |
|--------|----------------------------|----------------------|
| Bee | Flower forests, meadows, plains with nests; hives from trees | Farming ecology, honey, light wilderness consequence. |
| Cave Spider | Mineshaft spawners | Cave hazard. |
| Dolphin | Oceans except cold/frozen variants | Ocean ambience and swimmer assistance. |
| Enderman | Overworld at night, Nether warped forests, End | Teleporting threat and End progression item source. |
| Fox | Taiga and snowy taiga style biomes | Forest ambience. |
| Goat | Mountain biomes | Mountain wildlife, horns. |
| Iron Golem | Villages, player-built | Village defense and civic texture. |
| Llama | Windswept hills/savanna style biomes; trader llamas with traders | Pack animal and trader flavor. |
| Panda | Bamboo jungle | Rare jungle wildlife. |
| Piglin | Nether wastes/crimson forest/bastions | Nether barter and threat. |
| Polar Bear | Snowy/frozen biomes | Cold-region wildlife hazard. |
| Spider | Overworld darkness, spawners | Night/cave pressure. |
| Trader Llama | Wandering trader companion | Trader flavor and pack animal. |
| Wolf | Forest/taiga/grove style biomes | Pet; GoodDog upgrades vanilla wolves rather than adding a new dog entity. |
| Zombified Piglin | Nether, portals | Nether neutral swarm threat. |

### Hostile And Boss Mobs

| Entity | Where It Spawns / Appears | Purpose In New Haven |
|--------|----------------------------|----------------------|
| Blaze | Nether fortress spawners | Brewing progression and Nether combat. |
| Bogged | Swamps, trial chambers | Poison-arrow skeleton variant and wetland/trial pressure. |
| Breeze | Trial chambers | Trial chamber combat mechanic. |
| Creeper | Overworld darkness | Night/cave pressure; griefing should stay controlled by server rules. |
| Drowned | Oceans/rivers, zombie drowning conversion, ocean ruins | Water hazard and trident/copper drops. |
| Elder Guardian | Ocean monuments | Chosen ocean expedition boss. |
| Ender Dragon | The End | Main vanilla boss. |
| Endermite | Ender pearl chance | Minor End-related hazard. |
| Evoker | Woodland mansions, raids | High-tier illager threat and totem source. |
| Ghast | Nether open spaces | Nether travel pressure. |
| Giant | Commands only | Unused/debug entity; not a launch gameplay mob. |
| Guardian | Ocean monuments | Chosen underwater structure pressure. |
| Hoglin | Crimson forests, bastions | Nether food/threat loop. |
| Husk | Deserts | Desert zombie variant. |
| Magma Cube | Nether, basalt deltas, bastions | Nether hazard and froglight source. |
| Phantom | Insomnia, unless disabled by server rules | Night annoyance; New Haven disables insomnia in demo contexts. |
| Piglin Brute | Bastions | Bastion guard. |
| Pillager | Patrols, outposts, raids | Illager threat and raid trigger. |
| Ravager | Raids | Raid heavy threat. |
| Shulker | End cities | End city combat and shulker shells. |
| Silverfish | Strongholds, infested blocks, mountains | Hidden-block/cave hazard. |
| Skeleton | Overworld darkness, Nether fortresses/valleys | Baseline ranged night/cave pressure. |
| Slime | Swamps and slime chunks | Slime resource and swamp/cave hazard. |
| Stray | Snowy biomes | Cold-region skeleton variant. |
| Vex | Evoker summon | Raid/mansion pressure. |
| Vindicator | Mansions, raids | Illager melee threat. |
| Warden | Ancient cities/deep dark | Avoidance horror; chosen deep-cave danger. |
| Witch | Swamp huts, raids, darkness | Potion/status hazard. |
| Wither | Player-summoned | Optional boss and beacon progression. |
| Wither Skeleton | Nether fortresses | Wither progression. |
| Zoglin | Hoglin conversion in overworld/end | Nether mob conversion hazard. |
| Zombie | Overworld darkness | Baseline night/cave pressure. |
| Zombie Villager | Overworld darkness and villager conversion | Cure loop and village recovery. |

## Mod-Added Living Mobs In Current Demo Jars

### Friends & Foes

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Glare | Lush caves; spawnable on moss, moss carpet, azalea, flowering azalea, grass, dripleaf, clay | Exact tags: `has_glare`, `glares_spawnable_on` | Cozy cave helper; reacts to dark areas. Keep. |
| Crab | Beach and mangrove swamp; spawnable on mud, mangrove roots, muddy roots, sand | Exact tags: `has_crab`, `crabs_spawnable_on` | Coastal wildlife. Keep. |
| Moobloom | Flower forest, cherry grove, meadow, sunflower plains | Exact tag: `has_moobloom/buttercup` | Cozy flower cow and bee/flower ambience. Keep. |
| Mauler | Badlands, desert, savanna; spawnable on animal ground, sand, red sand, coarse dirt, dirt, grass | Exact tags: `has_badlands_mauler`, `has_desert_mauler`, `has_savanna_mauler`, `maulers_spawnable_on` | Regional predator/combat texture. Keep, but watch tone. |
| Iceologer | Snowy biome collection and Iceologer Cabin | Exact tags: `has_iceologer`, `has_structure/iceologer_cabin` | Cold-region hostile encounter. Keep. |
| Illusioner | Taiga biome collection and Illusioner Shack/Training Grounds | Exact tags: `has_illusioner`, `has_structure/illusioner_shack`, `has_structure/illusioner_training_grounds` | Magic illager encounter. Keep. |
| Rascal | Biomes with vanilla mineshafts and mesa mineshafts | Exact tag: `has_rascal` | Cave hide-and-seek/discovery encounter. Keep. |
| Wildfire | Nether Citadel structure | Exact tag: `has_structure/citadel`; structure entity NBT includes wildfire | Optional Nether miniboss. Keep. |
| Copper Golem | Spawn egg / summon / mod mechanics; no wild biome tag found | Not natural / code-driven | Quirky settlement utility/ambient golem. Keep. |
| Tuff Golem | Spawn egg / summon / mod mechanics; no wild biome tag found | Not natural / code-driven | Decorative item-display golem. Keep. |

### Upgrade Aquatic

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Jellyfish | Warm ocean, lukewarm ocean, deep lukewarm ocean | Exact tags: `has_spawn/jellyfish`, `has_spawn/cassiopea_jellyfish` | Ocean ambience and mild hazard texture. |
| Lionfish | Warm ocean | Exact tag: `has_spawn/lionfish` | Warm-water fish identity; possible rare-catch/cooking flavor by item path. |
| Nautilus | Ocean, deep ocean, warm ocean, lukewarm ocean, deep lukewarm ocean | Exact tag: `has_spawn/nautilus` | Ocean ambience and shell fantasy. |
| Perch | Swamp-tagged biomes | Exact tag: `has_spawn/perch` | Wetland fish identity. |
| Pike | Rivers and swamp-tagged biomes; spawnable in pickerelweed blocks | Exact tags: `has_spawn/pike`, `pike_spawnable_in` | River/wetland fish identity. |
| Thrasher | Cold ocean, deep cold ocean, frozen ocean, deep frozen ocean through great thrasher tag | Exact tags: `has_spawn/thrasher`, `has_spawn/great_thrasher` | Cold-ocean predator pressure. Watch ordinary sailing comfort. |
| Great Thrasher | Deep frozen ocean | Exact tag: `has_spawn/great_thrasher` | Rare cold-ocean larger predator. Watch ordinary sailing comfort. |
| Goose | Spawn egg present; full biome tag not obvious in jar scan | Code/config-driven | Wetland/coastal bird ambience. |
| Flare | Spawn egg present; full biome tag not obvious in jar scan | Code/config-driven | Small aquatic/ambient mod creature; verify in live world. |
| Drowned Villager | Spawn egg present; likely drowned/villager variant or conversion path | Code/config-driven | Ruined-village/ocean-undead flavor. |

### Critters And Companions

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Dragonfly | Code/config-driven; likely wetland/near-water ambience | Spawn egg; no obvious biome tag | Ambient insect. |
| Dumbo Octopus | Code/config-driven; likely ocean/deep water | Spawn egg; no obvious biome tag | Cute ocean ambience. |
| Ferret | Code/config-driven | Spawn egg; no obvious biome tag | Small tameable/ambient animal. |
| Jumping Spider | Code/config-driven | Spawn egg; no obvious biome tag | Tiny critter texture; should not become pressure. |
| Koi Fish | Code/config-driven; likely freshwater/pond water | Spawn egg; no obvious biome tag | Decorative fish and pond ambience. |
| Ladybug | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Garden/forest insect ambience. |
| Leaf Insect | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Forest insect ambience. |
| Otter | Code/config-driven; likely rivers/wetlands | Spawn egg; no obvious biome tag | River/coastal wildlife. |
| Red Panda | Code/config-driven; likely bamboo/jungle/forest | Spawn egg; no obvious biome tag | Cute rare wildlife. |
| Roly Poly | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Ground critter ambience. |
| Sea Bunny | Code/config-driven; likely ocean | Spawn egg; no obvious biome tag | Cute ocean ambience. |
| Shima Enaga | Code/config-driven; likely snowy/forest bird | Spawn egg; no obvious biome tag | Small bird ambience. |
| Snail | Code/config-driven; likely wet/forest ground | Spawn egg; no obvious biome tag | Cozy slow critter. |
| Stag Beetle | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Forest insect ambience. |
| Stick Bug | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Forest insect ambience. |
| Weevil | Code/config-driven; bug ground tag includes moss and grass | Spawn egg plus `bug_spawn_ground` | Garden/forest insect ambience. |
| Silk Cocoon | Forest/jungle and lush caves | Exact tags: `silk_cocoon_spawns`, `silk_cocoon_lush_spawns` | World detail/resource node associated with critters, not a mob. |

### Meadow

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Water Buffalo | Savanna-tagged biomes, river-tagged biomes, swamp | Exact tag: `spawns_buffalo` | Dairy/livestock variety; wetland pasture flavor. |
| Highland Wooly Cow | Hill and mountain tagged biomes | Exact tag: `spawns_highland_cow` | Mountain livestock and dairy chain. |
| Wooly Cow | Meadow and dark forest | Exact tag: `spawns_meadow_wooly_cows` | Cozy meadow livestock. |
| Umbra Wooly Cow | Woodland mansion biomes | Exact tag: `spawns_umbra_cow` | Rare dark-forest/woodland variant. |
| Warped Wooly Cow | Warped forest | Exact tag: `spawns_warped_cow` | Nether livestock novelty. |

### Aquaculture 2

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Arrau Turtle | Code/config-driven; spawn egg present | Spawn egg; no obvious biome tag | Turtle variant and aquatic collection flavor. |
| Box Turtle | Code/config-driven; spawn egg present | Spawn egg; no obvious biome tag | Turtle variant and wildlife ambience. |
| Starshell Turtle | Code/config-driven; spawn egg present | Spawn egg; no obvious biome tag | Rare turtle variant and fishing/aquatic flavor. |

### Ribbits

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Ribbit Fisherman | Ribbit villages | Exact structure tag: `has_structure/ribbit_village`; spawn egg present | Frog-villager settlement role. |
| Ribbit Gardener | Ribbit villages | Exact structure tag: `has_structure/ribbit_village`; spawn egg present | Frog-villager farming/water-crop role. |
| Ribbit Merchant | Ribbit villages | Exact structure tag: `has_structure/ribbit_village`; spawn egg present | Frog-villager trading role. |
| Ribbit Nitwit | Ribbit villages | Exact structure tag: `has_structure/ribbit_village`; spawn egg present | Ambient frog-villager. |
| Ribbit Sorcerer | Ribbit villages | Exact structure tag: `has_structure/ribbit_village`; spawn egg present | Magical frog-villager flavor. |

### Supplementaries

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Red Merchant | Code/config-driven / mod encounter | Spawn egg; no obvious biome tag | Rare merchant/trader flavor. |
| Plunderer | Code/config-driven / mod encounter | Spawn egg; no obvious biome tag | Supplementaries hostile/encounter flavor; monitor tone. |

### Spelunkery

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Dust Bunny | Code/config-driven; cave/depth mod context | Spawn egg; no obvious biome tag | Cave ambience/novelty. |

### Dusty Decorations

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Nautilus Golem | Spawn egg / mod mechanics; no wild biome tag found | Not natural / code-driven | Decorative coastal golem flavor. |

### Vinery

| Entity | Where It Spawns / Appears | Spawn Evidence | Purpose In New Haven |
|--------|----------------------------|----------------|----------------------|
| Wandering Winemaker | Code/config-driven / trader encounter | Spawn egg; no obvious biome tag | Vineyard/tavern trade flavor. |
| Vinery Mule | Spawn egg present; likely pack animal variant | Spawn egg; no obvious biome tag | Vineyard/trade animal flavor. |

## Notable Non-Mob Gameplay Entities

| Entity / System | Source | Where It Appears | Purpose In New Haven |
|-----------------|--------|------------------|----------------------|
| Small Ships vessels: Cog, Galley, Brigg, Drakkar | Small Ships | Player-crafted/summoned vehicle entities | Core ocean travel and social sailing. |
| Vanilla boats and chest boats | Vanilla | Crafted by players; villages/structures may contain boats as blocks/items | Early water travel and utility cargo. |
| Vanilla minecarts and chest/hopper/TNT/furnace/command-block minecarts | Vanilla | Crafted, rails, structures | Rail/cargo utility; Create stack builds on this fantasy. |
| Create contraptions and trains | Create | Player-built kinetic contraptions and rail networks | Cozy settlement infrastructure: mills, kitchens, cranes, trains. |
| Steam 'n' Rails conductor | Create: Steam 'n' Rails | Spawn/placement via addon mechanics | Train network helper/flavor. |
| Lootr chest minecart and Lootr item frame | Lootr | Converts/extends loot containers and item frames | Per-player loot fairness and display support. |
| Fairy Lights fence fastener entity | Fairy Lights | Placed with light strings/garlands | Decorative connection anchor. |
| Carry On carried entity state | Carry On | Player picks up allowed mobs/block entities | Utility for moving animals and blocks; respect blacklists. |
| Clumped XP orb | Clumps | Replaces many XP orbs with merged XP entities | Performance cleanup. |
| GoodDog wolves | GoodDog custom mod | Vanilla wolves only; no new entity type | Upgrades vanilla dogs with care, roles, signals, revival. |
| Hearthfolk villagers | Hearthfolk custom mod | Vanilla villagers only; no new entity type | Upgrades villages with roster, roles, economy, theater, renderer arms. |
| Tempo animal timers | Tempo custom mod | Existing animals only; no new entity type | Server-side lifecycle pacing. |
| SleepAtDusk settled mobs | SleepAtDusk custom mod | Existing passive mobs only; no new entity type | Dusk settling behavior for configured animals. |
| FoodEffects loot/food hooks | FoodEffects custom mod | Existing items/entities only; no new entity type | Food effects and loot firewall support. |

## Planned Or Candidate Entity Mods Not In Current Demo Jar Set

These are present in planning docs but not in the current `demo/data/mods` jar set scanned for this note. Re-run this index after they are staged.

| Mod | Planned Entity Surface | Current Read |
|-----|------------------------|--------------|
| Naturalist | Bear, bird, butterfly, catfish, deer, dragonfly, duck, firefly, lizard, snail, snake, tortoise, vulture retained; hippo/lion/elephant/giraffe/rhino/zebra planned disabled | Candidate/accepted pending live verify. Not currently in demo jars. |
| Alex's Caves | Large cave biome creature roster and cave structures | Planned/boot-audited in lane notes, but not in current demo jars. Add a separate Alex's Caves mob pass when jar is staged. |
| Fishing Real | Visible fish entities | Lane 02 feel-test candidate, not in current demo jars. |
| Fish of Thieves | Collectible fish variants | Lane 02 candidate, not in current demo jars. |
| Unusual Fish | Biome fish variety | Lane 02 feel-test candidate, not in current demo jars. |
| Epic Fight | Does not primarily add mobs; changes combat behavior/animations | Curated experiment, not a mob-spawn source. |

## Tuning Notes

| Area | Recommendation |
|------|----------------|
| Ocean safety | Keep ordinary dock fishing and early sailing low-pressure. Watch Upgrade Aquatic thrashers and any future Alex's Caves ocean-adjacent mobs. |
| Cozy ambience | Crabs, mooblooms, glares, critters, Meadow cattle, Ribbits, and passive aquatic mobs are aligned with New Haven. |
| Combat pressure | Iceologers, Illusioners, Maulers, Wildfires, Plunderers, vanilla raids, monuments, and deep caves are destination or regional pressure, not everyday life. |
| Spawn verification | For code/config-driven rows, verify with a live spawn sweep or mod config read before making balance calls. |
| Future automation | A later script can dump live `BuiltInRegistries.ENTITY_TYPE` from a booted dev server for a true exhaustive registry, then this note can stay the human-readable version. |
