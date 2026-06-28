# Mod List — New Haven (MC 1.21.1 / NeoForge)

Loader locked: **NeoForge 1.21.1** throughout. Confirm exact versions + download URLs before packwiz assembly.

## Shipping

### Fishing
| Mod | Version | Notes |
|-----|---------|-------|
| Aquaculture 2 | 2.7.17 | Latest build pinned to 1.21.1. **Config/KubeJS:** remove fish fillet step — fish cook directly. |
| Stardew Fishing | v3.2 | Fishing minigame; works with Aquaculture 2 |

### Ocean
| Mod | Version | Notes |
|-----|---------|-------|
| Alex's Caves (Unofficial Port) | — | req. Citadel |
| YUNG's Better Ocean Monuments | 4.1.2 | req. YUNG's API |
| Upgrade Aquatic | 7.0.1 | req. Blueprint |
| Ocean's Delight | 1.0.4 | Farmer's Delight ocean addon |
| Small Ships | 2.0.0-b2.0 | ARR — use OK, no redistribution |

### Cooking
| Mod | Version | Notes |
|-----|---------|-------|
| Farmer's Delight | 1.3.2 | Core cooking framework |
| Cooking for Blockheads | latest | Kitchen UI for FD recipes |
| Let's Do: Beach Party | latest | Coastal foods and drinks |
| Let's Do: Meadow | latest | Seasonal foraging foods |
| Let's Do: Vinery | latest | Wine and grape farming |

All Let's Do mods require **Let's Do API**.

### World Generation

Base terrain and biomes. Rugged, realistic, ocean-forward — variety comes from terrain shape and coherent placement, not from stacking biome mods. See [vision.md](vision.md) for intent.

**Shipping core:**
| Mod | Version | Notes |
|-----|---------|-------|
| Tectonic | 3.0.22-neoforge-21.1 | Large-scale eroded terrain; deep wide oceans, big continents. Tune `tectonic.json` for island scatter + moderate biome scale. |
| Terralith | 2.6.2 | ~100 realistic / light-fantasy biomes; req. Lithostitched |
| Lithostitched | 1.7.12-neoforge-21.1 | Worldgen library; required by Terralith |
| Terratonic | datapack (1.21.1) | Retunes Terralith biomes onto Tectonic elevations |
| Climate Rivers | v21.1.3 | Climate-matched river biomes (warm/lukewarm/cold); req. Biolith |
| Biolith | 3.0.12 | Biome-placement library; required by Climate Rivers. Compatible with TerraBlender + Lithostitched |
| Dynamic Trees | 1.7.2 | Trees grow from saplings, forests spread, whole-tree felling. **Replaces Falling Trees.** |
| Dynamic Trees Plus | 1.3.2 | Dynamic cacti + huge mushrooms; req. Dynamic Trees |
| Dynamic Trees – Terralith | 1.3.0 | Makes Terralith trees dynamic |
| Distant Horizons | 3.1.2-b | LOD render — terrain to the true horizon; high-impact over open ocean. Run server-side too to serve LODs to clients (see Performance baseline). **Beta.** |

Puzzles Lib (already in pack) is also required by Climate Rivers.

**Worldgen tuning** — terrain/island shaping (`tectonic.json` → `noise_settings` datapack → Lithostitched biome params): see [config.md](config.md).

**Optional add-back tier** — only if hand-tuned Terralith feels sparse. Each adds a biome-injection system on top of Lithostitched + Biolith; expect rare/undersized-biome risk and a larger Serene Seasons mapping pass. Validate distribution in a test world before shipping.
| Mod | Version | DT addon | Notes |
|-----|---------|----------|-------|
| Nature's Spirit | 2.2.5 | Dynamic Trees for Nature's Spirit 1.3 | Lush naturalistic groves; req. TerraBlender |
| Regions Unexplored | 0.6.1 | Dynamic Trees – RU 1.1.1 | Bayous, marshes, redwoods — shoreline foraging feel |
| Geophilic | 3.6 | — (vanilla trees, DT core) | Subtle vanilla-biome retouch; minimal conflict |

> **Cannot ship — loader-locked out:** Terrain Diffusion (AI-diffusion terrain; Fabric-only, GPU + ~2.5 GB models, server-side infeasible).
> **Experimental:** Downhill Rivers (alpha) — terrain-following river flow; the closest thing to real watersheds, but test in a sandbox before committing.

### World & Time
| Mod | Version | Notes |
|-----|---------|-------|
| Serene Seasons | 10.1.0.3 | Four seasons; farming pauses in winter. Terralith biomes need a season-mapping pass. |
| Realistic Bees | latest | Bees seek flowers, build wild hives, go hostile when attacked |
| Better Days | 3.3.5.0 | Longer days; disable day-length override to avoid Serene Seasons conflict |
| No Night Skip | latest | Sleep advances time normally; full HP by dawn |

### Structures

Settlement density is tuned down so towns read as landmarks, not clutter — see [config.md](config.md).

**YUNG's Suite** (all require YUNG's API):
| Mod | Version | Notes |
|-----|---------|-------|
| YUNG's Better Dungeons | latest | |
| YUNG's Better Mineshafts | latest | |
| YUNG's Better Strongholds | latest | |
| YUNG's Better Witch Huts | latest | |
| YUNG's Better Jungle Temples | latest | |

**Ocean & Villages:**
| Mod | Version | Notes |
|-----|---------|-------|
| Tidal Towns | latest | Ocean villages — maps, farms, houses, blacksmith |
| Towns and Towers | latest | Village and outpost variants across biomes including coastal |
| Villages & Pillages | latest | Additional village and pillager variants |
| Ribbits | latest | Swamp frog-villager settlements; trade, water crops, sit in groups playing music |

**World Content:**
| Mod | Version | Notes |
|-----|---------|-------|
| Repurposed Structures | latest | More structure variants per biome; use `repurposed-structures-forge` on Modrinth |
| Let's Do Structures | latest | Structures from the Let's Do team |
| Spelunkery | latest | Cave tools — lanterns, rope, depth mechanics; pairs with Alex's Caves |
| Friends & Foes | latest | Mob vote losers: Copper Golem, Tuff Golem, Glare, Crab, Illusioner |

### Atmosphere

**Sound:**
| Mod | Version | Notes |
|-----|---------|-------|
| AmbientSounds | latest | Layered ambient audio |
| Sound Physics Remastered | latest | Reverb and sound occlusion |
| Cool Rain | latest | Rain sounds vary by surface — glass, leaves, stone |

**Visual & Animation:**
| Mod | Version | Notes |
|-----|---------|-------|
| Not Enough Animations | latest | Extra player animations |
| Eating Animation | latest | Per-food eating animations |
| 3D Skin Layers | latest | Skin layer depth |
| Particle Rain | latest | Rain and snow particles |
| Subtle Effects | latest | Dust motes, steam, embers; all toggleable |

**World Feel:**
| Mod | Version | Notes |
|-----|---------|-------|
| Critters and Companions | latest | Ambient critters and tameable pets |
| Traveler's Titles | latest | Biome title cards on entry |
| Wearable Lanterns | latest | Hold a lit lantern while equipped |
| Camerapture | latest | In-game camera; photos can be hung in frames |

**Decorative:**
| Mod | Version | Notes |
|-----|---------|-------|
| Supplementaries | latest | Ropes, lanterns, shelves, functional decor |
| Fairy Lights | latest | String lights, bunting, garlands; use `fairy-lights-neoforge` on Modrinth |

### Building & Decoration

**Blocks:**
| Mod | Version | Notes |
|-----|---------|-------|
| Dusty Decorations | latest | Port/market blocks — barrels, buoys, jars, awnings; on-theme for coastal builds |
| Sooty Chimneys | latest | Chimney blocks that emit smoke; clean with axe |
| Let's Do: Hearth & Timber | latest | Fireplaces, timber beams, warm interior decor; req. Let's Do API |

**Walls & Windows:**
| Mod | Version | Notes |
|-----|---------|-------|
| Diagonal Walls | latest | Wall blocks at 45°; req. Puzzles Lib |
| Diagonal Windows | latest | Panes and iron bars connect diagonally; req. Puzzles Lib |

**Art & Display:**
| Mod | Version | Notes |
|-----|---------|-------|
| Macaw's Paintings | latest | 46 vanilla-style paintings |
| Macaw's Lights & Lamps | latest | Street lamps, wall lamps, paper lamps, slab lamps |
| Invisible Item Frames | latest | Frames that render invisible, showing only held item |
| Storage Labels | latest | Block face shows an item icon; pairs with Storage Drawers |
| Trash Cans | latest | Block for voiding items |

### Interface
| Mod | Version | Notes |
|-----|---------|-------|
| Just Enough Items (JEI) | latest | Recipe viewer; essential with FD addon recipes |
| AppleSkin | latest | Food saturation and hunger on HUD |
| Jade | latest | Block and mob info tooltips |
| Xaero's Minimap | latest | Minimap with death waypoints |
| Xaero's World Map | latest | Full-screen map; pairs with Minimap |

### QoL

**Travel:**
| Mod | Version | Notes |
|-----|---------|-------|
| Aileron | 1.1.4 | Elytra rebalance. Disable firework boosting and Cloudskipper; retain ordinary and weather-assisted gliding. |

**Farming & Harvesting:**
| Mod | Version | Notes |
|-----|---------|-------|
| Right Click Harvest | latest | Harvest and replant with right-click |
| Universal Bone Meal | latest | Bone meal works on modded crops |
| Jump Over Fences | latest | Sprint into a fence to vault over it |
| Sawmill | latest | Wood processing block; logs → planks; includes carpenter villager |

**Inventory & Storage:**
| Mod | Version | Notes |
|-----|---------|-------|
| Sophisticated Backpacks | latest | Tiered backpacks; req. Sophisticated Core |
| Storage Drawers | latest | Sorted drawer storage for fish and crops |
| Carry On | latest | Pick up tile entities and mobs |

**Combat & Death:**
| Mod | Version | Notes |
|-----|---------|-------|
| Universal Graves | latest | Grave drops on death; critical when drowning at sea |
| Vein Mining | latest | Vein mine enchantment for ores |
| Elytra Slot | latest | Elytra slot separate from chest armor; retained because Aileron limits propulsion instead of availability |

**Comfort & Utility:**
| Mod | Version | Notes |
|-----|---------|-------|
| Sit | latest | Right-click slabs or stairs to sit |
| Comforts | latest | Sleeping bags and hammocks |
| Easy Magic | latest | Items persist in enchanting table; easy re-rolls |
| Lootr | latest | Per-player loot in shared chests |
| ModelFix | latest | Fixes entity model rendering artifacts |
| Plasmo Voice | latest | Proximity voice chat (multiplayer only) |

### Performance
| Mod | Side | Notes |
|-----|------|-------|
| Sodium | Client | Render engine; cuts CPU-side render overhead. Required baseline; replaces Embeddium and enables Iris shaders. |
| Iris | Client | Shader loader; **default off**. Bundles Sildur's Enhanced Default (lowkey, DH-aware). |
| ImmediatelyFast | Client | Immediate-mode rendering speedup |
| Entity Culling | Client | Skip rendering off-screen entities |
| Chunky | Server | Pre-generate the world to the border before launch; moves worldgen CPU cost off clients entirely. |
| ServerCore | Server | Server-side tick and chunk optimizations |
| FerriteCore | Both | Memory usage reduction |
| ModernFix | Both | Load time and memory improvements |
| Noisium | Both | Worldgen threading; reduces frontier chunk gen lag |
| Clumps | Both | Merges XP orbs; reduces entity count near kills |

### Performance baseline

Target floor **GTX 1070 · Skylake quad-core · 16 GB RAM** — CPU-bound, so the server does the heavy lifting (Chunky pre-gen + Distant Horizons server-side LODs; clients just render). Full client + server directives in [config.md](config.md).

### Engineering

Create as **cozy settlement infrastructure** — mills, kitchens, trains, harbor cranes, decor — not an energy grid or tech grind. See [vision.md](vision.md). All addons must target **Create 6.x** (the 5→6 update broke the addon API), not just 1.21.1 — confirm per addon at assembly.

**Core:**
| Mod | Version | Notes |
|-----|---------|-------|
| Create | 6.0.2 | Automation and engineering; NeoForge 1.21.1 confirmed |
| Create: Slice & Dice | latest | Mechanical Farmer's Delight processing |
| Create: Steam 'n' Rails | latest | Trains; unofficial 1.21.1 port — verify stability before committing quest content to it |

**Cozy additions:**
| Mod | Version | Notes |
|-----|---------|-------|
| Create: Copycats+ | latest | Disguise machinery in any block texture — blends contraptions into builds. Biggest vibe win. |
| Create Deco | latest | Industrial decoration palettes for dockside/harbor builds |
| Create: Bells & Whistles | latest | Station signs, posts, lamps, bells — train stations, harbors, squares |
| Create: Interiors | latest | Furniture matching Create's aesthetic |
| Create: Central Kitchen | latest | Automates cooking-pot / Farmer's Delight recipes — Create serving the cooking pillar. Complements Slice & Dice (recipe automation vs mechanical prep). |
| Create Railways Navigator | latest | Train timetables + navigation; pairs with Steam 'n' Rails for the rail questline |
| Create: Connected | latest | QoL blocks for building contraptions |
| Create: Power Loader | latest | Chunk loaders to keep routes/mills running when players scatter. Cost is server-side tick (Orchard), not client FPS — cap loaded chunks modestly. |

Optional decor (overlaps Create Deco): Create Encased, Create: Framed, Create: Design n' Decor.

> **Do not add — off-vibe + heaviest sim cost:** Crafts & Additions, New Age, Diesel Generators, The Factory Must Grow (energy/oil/tech grind); Big Cannons (combat); Aeronautics, Jetpack (off-traversal, heavy); Enchantment Industry (XP grind — Easy Magic covers re-rolls).

**Config:** generator-output nudge so small mills suffice — see [config.md](config.md).

### Multiplayer
| Mod | Version | Notes |
|-----|---------|-------|
| FTB Teams | latest | Team formation and shared quest progress |
| Open Parties and Claims | latest | Land claiming; integrates with Xaero's map |
| Spud's Shops | latest | Player-owned shop blocks; trade layer between roles |

### Quests
| Mod | Version | Notes |
|-----|---------|-------|
| FTB Quests | 2101.1.27 | Quest framework |
| ExtraQuests | latest | Extra task & reward types for FTB Quests |

## Planned

| Mod | Notes |
|-----|-------|
| Scuba Gear | Porting to 1.21.1 NeoForge. Enchanted version replaces Neptune's Armor in Upgrade Aquatic loot via datapack. See ports.md. |

## Optional

| Mod | Why |
|-----|-----|
| YUNG's Better Nether Fortresses | Off-theme; include for full YUNG's coverage |
| YUNG's Better End Island | Off-theme; include for full YUNG's coverage |
| Better Fishtanks | Display modded fish — completes catch → breed → showcase loop |
| Parrot's / Random Fishing Crates | Terraria-style fish-up crates |
| Fisherman's Haven | Fish-trap with bait filters |
| Waystones | Add only if playtesting shows genuine travel fatigue; restrict to curated civic locations or single-use emergency returns |

---

> **Do not add — transport overlap:** Via Romana. Its instant road travel duplicates rail's infrastructure role.
> **Fabric-only — cannot ship:** Continuity, Presence Footsteps, Effective, Visuality, Beautify: Refabricated.
> **Outdated/archived — cannot ship:** Let's Do: Brewery (archived at 1.20.1), Construction Wand (Forge-only, tops at 1.20.2), Hearth & Home (stuck at 1.20.1 — use Let's Do: Hearth & Timber instead).
