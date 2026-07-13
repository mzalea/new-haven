# Mod List — New Haven (MC 1.21.1 / NeoForge)

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-05: Added edit-log prompt; fishing direction remains pending lane 02 resolution.
> 2026-07-06: Synced lane decisions — Aquaculture locked as base engine, Stardew Fishing cut, lane 02/11 candidate tables added, Scuba Gear + Dark Waters moved to Deferred, Better Days 25/10 day length, Hearthfolk added under Multiplayer.
> 2026-07-07: Synced the Engineering table to the grounded Lane 04 workspace versions and compatibility notes (Create 6.0.10, actual addon versions, Navigator beta + DragonLib note, Bells & Whistles planned add).

Loader locked: **NeoForge 1.21.1** throughout. Confirm exact versions + download URLs before packwiz assembly.

## Shipping

### Fishing
| Mod | Version | Notes |
|-----|---------|-------|
| Aquaculture 2 | 2.7.17 | **Base engine, ultra-customized** (SEA_SPEC §3.5): tackle system + species roster kept; loot-box reveal replaced by our catch matrix (SEA_SPEC §4). **Config/KubeJS:** remove fish fillet step — fish cook directly; tone down Neptunium gear so fishing never mints best-in-slot. |

**Lane 02 candidates** (clutch ring — each does one job Aquaculture can't; SEA_SPEC §3.5):
| Mod | Gate | Notes |
|-----|------|-------|
| Fishing Real | feel-test | Living, visible fish in the water; must enrich water, not imply empty lakes are unfishable |
| Fish of Thieves | verify 1.21.1 NeoForge build | Collectible fish variants for the catalog/show-off fantasy |
| Aquaculture Delight | candidate | Bridges Aquaculture fish → Farmer's Delight cooking; may be replaced by tags/KubeJS (RECIPE_BOOK.md) |
| Unusual Fish Mod | feel-test | Biome-appropriate variety and vibe |

**Fishing direction:** vanilla-feeling catch rhythm, biome-believable fish/junk/treasure, useful rare crates, optional visible bite anticipation if feasible, no mandatory catch-failure minigame. Inspired by Aquaculture's rare chest excitement, Pescatore's fish-shadow anticipation, Reel Fishing's biome tables and hook categories, Angling's aquarium/breeding fantasy, Tactical Fishing's bucket-catching idea, Let Fish Love's roe/breeding loop, and LocalizedFishingTables' biome-specific loot. Inspiration is not a launch commitment.

**Launch reward target:** replace overpowered Neptune-style gear with rare rewards that still feel worth chasing: bait/lures, pearls, relic shards, map leads, trade goods, cooking inputs, decor/trophies, and possibly diving-adjacent utility. Rare should mean useful and memorable, not best-in-slot armor.

**Post-launch fishing collection ideas:** bucket catching, living trophy displays, fish breeding, roe, aquariums, fish traders, and deeper regional collections.

### Ocean
| Mod | Version | Notes |
|-----|---------|-------|
| Alex's Caves (Unofficial Port) | 2.0.10 | req. Citadel. **Boot gate CLEARED 2026-07-12** (SEA_SPEC §9); loot/density audited 2026-07-13 (STRUCTURES_SPEC §10.5) — firewall-clean, one DATAPACK-FIXABLE currency-cap override recommended. |
| YUNG's Better Ocean Monuments | 4.1.2 | req. YUNG's API |
| Upgrade Aquatic | 7.0.1 | req. Blueprint |
| Ocean's Delight | 1.0.4 | Farmer's Delight ocean addon |
| Small Ships | 2.0.0-b2.0 | ARR — use OK, no redistribution |

Ocean threats should be opt-in or situational: storms, depth, monuments, caves, and expeditions. Normal dock fishing and early sailing should remain safe enough for social downtime.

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
| Mod / Datapack | Version | Notes |
|-----|---------|-------|
| Still Life | latest tested | Active launch biome/worldgen path. Requires Lithosphere; do not mix with the retired Terralith biome stack. |
| Lithosphere | latest tested | Active launch terrain path: cinematic continents, deep oceans, mountain ranges, lakes, large climate regions. |
| `zz_new_haven_still_life_tuning` | repo overlay | New Haven's active tuning layer for continent scale, islands, temperature, and vegetation. Freeze this before final world creation. |
| Dynamic Trees | 1.7.2 | Trees grow from saplings, forests spread, whole-tree felling. **Replaces Falling Trees.** Validate against Still Life biomes before locking addons. |
| Dynamic Trees Plus | 1.3.2 | Dynamic cacti + huge mushrooms; req. Dynamic Trees |
| Distant Horizons | 3.1.2-b | LOD render — terrain to the true horizon; high-impact over open ocean. Run server-side too to serve LODs to clients (see Performance baseline). **Beta.** |

**Worldgen tuning** — tune only the active Still Life/Lithosphere overlay in `server/datapacks/zz_new_haven_still_life_tuning/`. Do not return to `tectonic.json`, Terralith biome parameters, or Terratonic for launch seed selection.

**Retired launch path:** Tectonic, Terralith, Terratonic, Climate Rivers, Biolith, Lithostitched, and Terralith-specific Dynamic Trees addons are archived planning context unless the Still Life path hard-fails.

> **Cannot ship — loader-locked out:** Terrain Diffusion (AI-diffusion terrain; Fabric-only, GPU + ~2.5 GB models, server-side infeasible).
> **Experimental:** Downhill Rivers (alpha) — terrain-following river flow; the closest thing to real watersheds, but test in a sandbox before committing.

### World & Time
| Mod | Version | Notes |
|-----|---------|-------|
| Serene Seasons | 10.1.0.3 | Four seasons; farming pauses in winter. Still Life biomes need a season-mapping pass once the final seed/biome set is locked. |
| Realistic Bees | latest | Bees seek flowers, build wild hives, go hostile when attacked |
| Better Days | 3.3.5.0 | Day-length lever: `speedMethod = MINUTES`, 25-min day / 5-min night, both sides (SURVIVAL_SPEC §5.1, config.md). Never use its `SEASON` speed mode — that's the override that conflicts with Serene Seasons. Set `enableSleepFeature = false` (No Night Skip owns sleep). |
| No Night Skip | latest | Authoritative unskippable-night mod: sleep heals, sets spawn, clears phantoms but does NOT advance time (zero-config). Don't also ship `gamerule playersSleepingPercentage 101`. |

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
| Let's Do Structures | latest | Structures from the Let's Do team — kept for aesthetic fit with the pack's Let's Do set. If its structure sets spawn additively (not as variants into existing pools), they get landmark-tier spacing in the density pass (config.md). |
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
| GraveStone (henkelmax) or Corail Tombstone | latest | Grave drops on death; critical when drowning at sea. Replaces Universal Graves, which is Fabric-only with no NeoForge 1.21.1 build (SURVIVAL_SPEC §5.4) |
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
| Create | 6.0.10 | Automation and engineering; NeoForge 1.21.1 confirmed |
| Create: Slice & Dice | 4.3.2 | Mechanical Farmer's Delight processing |
| Create: Steam 'n' Rails | 0.2.1 | Trains; unofficial 1.21.1 port — verify dedicated-server stability before committing quest content to it |

**Cozy additions:**
| Mod | Version | Notes |
|-----|---------|-------|
| Create: Copycats+ | 3.0.4 | Disguise machinery in any block texture — blends contraptions into builds. Biggest vibe win. |
| Create Deco | 2.1.3 | Industrial decoration palettes for dockside/harbor builds |
| Create: Bells & Whistles | 0.4.7 planned add | Station signs, posts, lamps, bells — train stations, harbors, squares |
| Create: Interiors | 0.6.1 | Furniture matching Create's aesthetic |
| Create: Central Kitchen | 2.5.0 | Automates cooking-pot / Farmer's Delight recipes — Create serving the cooking pillar. Complements Slice & Dice, but is a reasonable defer if launch trim wins. Requires Create: Dragons Plus. |
| Create Railways Navigator | beta-0.9.1-C6 | Optional train timetables/navigation. Beta jar; upstream docs say `0.9+` also needs DragonLib, so treat as a live-smoke gate, not a launch assumption. |
| Create: Connected | 1.3.2 | QoL blocks for building contraptions |
| Create: Power Loader | 2.0.5 | Chunk loaders to keep routes/mills running when players scatter. Cost is server-side tick (Orchard), not client FPS — prefer admin gating or recipe disable until live cap testing. |

Optional decor (overlaps Create Deco): Create Encased, Create: Framed, Create: Design n' Decor.

> **Do not add — off-vibe + heaviest sim cost:** Crafts & Additions, New Age, Diesel Generators, The Factory Must Grow (energy/oil/tech grind); Big Cannons (combat); Aeronautics, Jetpack (off-traversal, heavy); Enchantment Industry (XP grind — Easy Magic covers re-rolls).

**Config:** generator-output nudge so small mills suffice — see [config.md](config.md).

### Multiplayer
| Mod | Version | Notes |
|-----|---------|-------|
| FTB Teams | latest | Team formation and shared quest progress |
| Open Parties and Claims | latest | Land claiming; integrates with Xaero's map |
| Hearthfolk | custom — in development | Server-driven villager economy + player-run shop stands; the pack's player-to-player trade layer (no third-party shop mod). Spec: [VILLAGE_MOD_IDEA.md](VILLAGE_MOD_IDEA.md); code in `hearthfolk/`. |

### Quests
| Mod | Version | Notes |
|-----|---------|-------|
| FTB Quests | 2101.1.27 | Quest framework |
| ExtraQuests | latest | Extra task & reward types for FTB Quests |

## Deferred (post-launch)

| Mod | Notes |
|-----|-------|
| Scuba Gear | Deferred — not launch-blocking; conduit/vanilla breathing bridges at launch (SEA_SPEC §6). When the 1.21.1 NeoForge port lands, it slots into the Neptune loot-swap datapack as the deep-dive reward. See ports.md. |
| Dark Waters | Deferred storm-threat idea; revisit only once proven not to make the sea hostile (SEA_SPEC §2). |

## Candidates (Lane 11 Survival Pressure)

Keep-testing set from SURVIVAL_SPEC §3/§5; nothing ships until it passes the container's cozy/loop/server gates.

| Mod | State | Notes |
|-----|-------|-------|
| Natural Charcoal | candidate | Wildfire-to-charcoal loop; only with safe fire settings + Dynamic Trees checks |
| Gliders / Hang Glider / Paragliders | candidate | Blocks on Lane 04 travel hierarchy; Paragliders' bundled stamina wheel would undo the no-stamina decision (SURVIVAL_SPEC §5.3) |
| Sweety's Archaeology | keep — datapack-gated | Audited 2026-07-13 (Lane 05, `notes/lane-05-sweety-archaeology-audit.md`): dig tables drop emeralds/diamond/ores/ingots/tools/armor/food → firewall trip, but all in the mod's own tables → verdict DATAPACK-FIXABLE (same-path override). Keep-with-datapack recommended, CUT is the fallback; captain call (§9.3). Overrides = follow-on lane |
| Epic Fight | curated experiment | Opt-in fight mode for nights/caves/structures only; both-sided heavy overhaul — cut if it changes everyday cozy play (SURVIVAL_SPEC §5.5) |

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

> **Cut — design:** Stardew Fishing (mandatory catch-failure minigame contradicts the vanilla-rhythm pillar; SEA_SPEC §9). Stamina mods (no-stamina decision, SURVIVAL_SPEC §5.3).
> **Do not add — transport overlap:** Via Romana. Its instant road travel duplicates rail's infrastructure role.
> **Fabric-only — cannot ship:** Continuity, Presence Footsteps, Effective, Visuality, Beautify: Refabricated.
> **Outdated/archived — cannot ship:** Let's Do: Brewery (archived at 1.20.1), Construction Wand (Forge-only, tops at 1.20.2), Hearth & Home (stuck at 1.20.1 — use Let's Do: Hearth & Timber instead).
