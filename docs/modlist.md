# Mod List — New Haven (MC 1.21.1 / NeoForge)

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-09-04: Repatriated from new-haven-archive and re-synced to the live pack: back-ported the hand-edits that had accumulated in client/mods-*.md (Better Days 3.3.6.3, YUNG desert/nether promotions, Repurposed Structures + Spelunkery cut, Revamped Shipwrecks added, GraveStone 1.0.38, note trims), corrected the Custom Mods table (Version column; GoodDog reclassified Both→Server — it registers no client content and is excluded from the client pack; SleepAtDusk and FoodEffects rows dropped, mods removed; New Haven Core/Backpack/Villagers/Inventory rows added), and swapped Sophisticated Backpacks for the vendored Backpacked. Generated views now live at client/mods-*.md + docs/modlists/; CI runs gen-modlists.py --check.
> 2026-07-05: Added edit-log prompt; fishing direction remains pending lane 02 resolution.
> 2026-07-06: Synced lane decisions — Aquaculture locked as base engine, Stardew Fishing cut, lane 02/11 candidate tables added, Scuba Gear + Dark Waters moved to Deferred, Better Days 25/10 day length, Hearthfolk added under Multiplayer.
> 2026-07-07: Synced the Engineering table to the grounded Lane 04 workspace versions and compatibility notes (Create 6.0.10, actual addon versions, Navigator beta + DragonLib note, Bells & Whistles planned add).
> 2026-07-15: Lane 07 decor audit (`lane-07-decor-audit`, --docs-only). Filled version strings for all 21 Atmosphere + Building mods that had `latest`. 3 CUT (Eating Animation Fabric-only, Wearable Lanterns no build, Invisible Item Frames no build). 3 HOLD (Particle Rain beta, Critters and Companions Naturalist-overlap, Trash Cans dep-chain). Side corrected on Invisible Item Frames (Both→Client). New deps flagged: Moonlight Lib (Supplementaries), CreativeCore (AmbientSounds), Puzzles Lib (Diagonal pair), Fzzy Config (Subtle Effects). Slug corrections: cool-rain-reforged, 3dskinlayers, lets-do-hearth-timber, labels. Let's Do API (do-api) archived at 1.20.2 — Hearth & Timber 1.0.x uses Architectury API instead. Cross-lane flag: Let's Do cooking mods (Lane 03) should verify their 1.21.1 builds similarly.
> 2026-07-14: Lane 09 — added Side column to every table. Custom mods section added for gooddog/tempo/sleepatdusk/foodeffects. Side values sourced from mod function (atmosphere/UI = client; server-only events in source = server; gameplay/items/blocks = both). Counts: Both = 67, Client = 16, Server = 7, Client-Optional = 0. Required client mods (must install): Sodium, Iris, ImmediatelyFast, Entity Culling, JEI, AppleSkin, Jade, Xaero's Minimap, Xaero's World Map, ModelFix, all atmosphere mods. Optional client mods: shader pack. Surprise: Hearthfolk, Tempo, SleepAtDusk, and FoodEffects are server-only (no client events in source); GoodDog is both-sided (registers items).
> 2026-07-18: Corrected custom-mod side classifications. The 2026-07-14 "no client events → server-only" heuristic was wrong — install side is forced by *registered content*, not event handlers: any block/item/entity/profession/mob-effect enters a client-synced registry, so a vanilla client without the mod disconnects on join. Reclassified Hearthfolk (items/blocks/professions/entity + client renderer), Tempo (block + entity types), and FoodEffects (items + mob-effect) Server→Both. SleepAtDusk stays Server (registers nothing; behavior-only). This was launch-blocking: those three had to reach the client or players couldn't connect.

Loader locked: **NeoForge 1.21.1** throughout. Confirm exact versions + download URLs before packwiz assembly.

## Shipping

### Fishing
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Aquaculture 2 | 2.7.17 | Both | **Base engine, ultra-customized** (SEA_SPEC §3.5): tackle system + species roster kept; loot-box reveal replaced by our catch matrix (SEA_SPEC §4). **Config/KubeJS:** remove fish fillet step — fish cook directly; tone down Neptunium gear so fishing never mints best-in-slot. |

**Lane 02 candidates** (clutch ring — each does one job Aquaculture can't; SEA_SPEC §3.5):
| Mod | Gate | Side | Notes |
|-----|------|------|-------|
| Fishing Real | feel-test | Both | Living, visible fish in the water; must enrich water, not imply empty lakes are unfishable |
| Fish of Thieves | verify 1.21.1 NeoForge build | Both | Collectible fish variants for the catalog/show-off fantasy |
| Aquaculture Delight | candidate | Both | Bridges Aquaculture fish → Farmer's Delight cooking; may be replaced by tags/KubeJS (RECIPE_BOOK.md) |
| Unusual Fish Mod | feel-test | Both | Biome-appropriate variety and vibe |

**Fishing direction:** vanilla-feeling catch rhythm, biome-believable fish/junk/treasure, useful rare crates, optional visible bite anticipation if feasible, no mandatory catch-failure minigame. Inspired by Aquaculture's rare chest excitement, Pescatore's fish-shadow anticipation, Reel Fishing's biome tables and hook categories, Angling's aquarium/breeding fantasy, Tactical Fishing's bucket-catching idea, Let Fish Love's roe/breeding loop, and LocalizedFishingTables' biome-specific loot. Inspiration is not a launch commitment.

**Launch reward target:** replace overpowered Neptune-style gear with rare rewards that still feel worth chasing: bait/lures, pearls, relic shards, map leads, trade goods, cooking inputs, decor/trophies, and possibly diving-adjacent utility. Rare should mean useful and memorable, not best-in-slot armor.

**Post-launch fishing collection ideas:** bucket catching, living trophy displays, fish breeding, roe, aquariums, fish traders, and deeper regional collections.

### Ocean
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Alex's Caves (Unofficial Port) | 2.0.10 | Both | req. Citadel. **Boot gate CLEARED 2026-07-12** (SEA_SPEC §9); loot/density audited 2026-07-13 (STRUCTURES_SPEC §10.5) — firewall-clean, one DATAPACK-FIXABLE currency-cap override recommended. |
| YUNG's Better Ocean Monuments | 4.1.2 | Both | req. YUNG's API |
| Upgrade Aquatic | 7.0.1 | Both | req. Blueprint |
| Ocean's Delight | 1.0.4 | Both | Farmer's Delight ocean addon |
| Small Ships | 2.0.0-b2.0 | Both | ARR — use OK, no redistribution |

Ocean threats should be opt-in or situational: storms, depth, monuments, caves, and expeditions. Normal dock fishing and early sailing should remain safe enough for social downtime.

### Cooking
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Farmer's Delight | 1.3.2 | Both | Core cooking framework |
| Cooking for Blockheads | latest | Both | Kitchen UI for FD recipes |
| Let's Do: Beach Party | 2.1.4 | Both | Coastal foods and drinks; Modrinth slug `lets-do-beachparty` (GyKzAh3l). req. Architectury API (already in pack) + **Curios API** (new dep — vvuO3ImH, has NeoForge 1.21.1 build 9.5.1+1.21.1) |
| Let's Do: Meadow | 1.4.8 | Both | Seasonal foraging foods; Modrinth slug `lets-do-meadow` (ra7o6Sl7). req. Architectury API (already in pack) |
| Let's Do: Vinery | 1.5.3 | Both | Wine and grape farming; Modrinth slug `lets-do-vinery` (1DWmBJVA). req. Architectury API (already in pack) |

**Dep chain audited 2026-07-15** (`lane-03-lets-do-dep-audit`): all three cooking mods have NeoForge 1.21.1 builds and have **migrated to Architectury API** — none depend on the old **Let's Do API** (do-api, 4XJZeZbM), which is archived at MC 1.20.2 (same finding as Hearth & Timber, Lane 07). Architectury API is already in the pack (Animal Feeding Trough). Only new dep is **Curios API** (vvuO3ImH), required by Beach Party.

### World Generation

Base terrain and biomes. Rugged, realistic, ocean-forward — variety comes from terrain shape and coherent placement, not from stacking biome mods. See [vision.md](specs/vision.md) for intent.

**Shipping core:**
| Mod / Datapack | Version | Side | Notes |
|-----|---------|------|-------|
| Still Life | latest tested | Both | Active launch biome/worldgen path. Requires Lithosphere; do not mix with the retired Terralith biome stack. |
| Lithosphere | latest tested | Both | Active launch terrain path: cinematic continents, deep oceans, mountain ranges, lakes, large climate regions. |
| `zz_new_haven_still_life_tuning` | repo overlay | Server | New Haven's active tuning layer for continent scale, islands, temperature, and vegetation. Freeze this before final world creation. |
| Dynamic Trees | 1.7.2 | Both | Trees grow from saplings, forests spread, whole-tree felling. **Replaces Falling Trees.** Validate against Still Life biomes before locking addons. |
| Dynamic Trees Plus | 1.3.2 | Both | Dynamic cacti + huge mushrooms; req. Dynamic Trees |
| Distant Horizons | 3.1.2-b | Both | LOD render — terrain to the true horizon; high-impact over open ocean. Run server-side too to serve LODs to clients (see Performance baseline). **Beta.** |

**Worldgen tuning** — tune only the active Still Life/Lithosphere overlay in `server/datapacks/zz_new_haven_still_life_tuning/`. Do not return to `tectonic.json`, Terralith biome parameters, or Terratonic for launch seed selection.

**Retired launch path:** Tectonic, Terralith, Terratonic, Climate Rivers, Biolith, Lithostitched, and Terralith-specific Dynamic Trees addons are archived planning context unless the Still Life path hard-fails.

> **Cannot ship — loader-locked out:** Terrain Diffusion (AI-diffusion terrain; Fabric-only, GPU + ~2.5 GB models, server-side infeasible).
> **Experimental:** Downhill Rivers (alpha) — terrain-following river flow; the closest thing to real watersheds, but test in a sandbox before committing.

### World & Time
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Serene Seasons | 10.1.0.3 | Both | Four seasons; farming pauses in winter. Still Life biomes need a season-mapping pass once the final seed/biome set is locked. |
| Realistic Bees | latest | Both | Bees seek flowers, build wild hives, go hostile when attacked |
| Better Days | 3.3.6.3 | Both | Day-length lever: `speedMethod = MINUTES`, 25-min day / 5-min night, both sides (SURVIVAL_SPEC §5.1, config.md). Set `enableSleepFeature = false` (No Night Skip owns sleep). Note: 3.3.6.3 (wendall911 fork) has no `SEASON` speedMethod at all (RATIO/MINUTES/REALTIME only) — the old "never use SEASON" caution is moot on this jar. |
| No Night Skip | latest | Server | Authoritative unskippable-night mod: sleep heals, sets spawn, clears phantoms but does NOT advance time (zero-config). Don't also ship `gamerule playersSleepingPercentage 101`. |

### Structures

Settlement density is tuned down so towns read as landmarks, not clutter — see [config.md](specs/config.md).

**YUNG's Suite** (all require YUNG's API):
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| YUNG's Better Dungeons | latest | Both | |
| YUNG's Better Mineshafts | latest | Both | |
| YUNG's Better Strongholds | latest | Both | |
| YUNG's Better Witch Huts | latest | Both | |
| YUNG's Better Jungle Temples | latest | Both | |
| YUNG's Better Desert Temples | latest | Both | Replaces vanilla desert pyramid |
| YUNG's Better Nether Fortresses | latest | Both | Replaces vanilla nether fortress |

**Ocean & Villages:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Tidal Towns | latest | Both | Ocean villages — maps, farms, houses, blacksmith |
| Towns and Towers | latest | Both | Village and outpost variants across biomes including coastal |
| Villages & Pillages | latest | Both | Additional village and pillager variants |
| Ribbits | latest | Both | Swamp frog-villager settlements; trade, water crops, sit in groups playing music |

**World Content:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Revamped Shipwrecks | 1.1.0 | Both | Datapack (Modrinth `revamped-shipwrecks`/`GEYa9yaw`) — shipwrecks rebuilt as jigsaws with 100s of variations; thinned to ~1/4 density by `zz_newhaven_structures` |
| Let's Do Structures | **1.7.2 (MC 1.20.1 only — no 1.21.1)** | Both | Not shipped: no NeoForge 1.21.1 build. If ported later, it should use landmark-tier spacing because its structure sets are additive. |
| Friends & Foes | latest | Both | Mob vote losers: Copper Golem, Tuff Golem, Glare, Crab, Illusioner |

### Atmosphere

**Sound:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| AmbientSounds | 6.3.8 | Client | Layered ambient audio; req. CreativeCore (OsZiaDHq — has NeoForge 1.21.1 build) |
| Sound Physics Remastered | neoforge-1.21.1-1.5.1 | Client | Reverb and sound occlusion |
| Cool Rain | 1.0.1 | Client | Rain sounds vary by surface — glass, leaves, stone; Modrinth slug `cool-rain-reforged` (IgftU6Mn — not `cool-rain`) |

**Visual & Animation:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Not Enough Animations | 1.12.4 | Client | Extra player animations; Modrinth slug `not-enough-animations` (MPCX6s5C) |
| Eating Animation | **BLOCKED (no 1.21.1 build)** | Client | **Fabric-only; no NeoForge port on Modrinth (rUgZvGzi) — CUT** |
| 3D Skin Layers | 1.11.2 | Client | Skin layer depth; Modrinth slug `3dskinlayers` (zV5r3pPn — hyphenated form 404s) |
| Particle Rain | v4-beta.10+1.21.1-neoforge | Client | Rain and snow particles; beta build retained for client testing |
| Subtle Effects | 1.14.3 | Client | Dust motes, steam, embers; all toggleable; req. Fzzy Config (hYykXjDp) |

**World Feel:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Critters and Companions | 2.6.0 | Both | Ambient critters and tameable pets; req. GeckoLib (8BmcQJ2H) + Architectury API |
| Naturalist | 1.0.2 | Both | 22 wildlife mobs; savanna set disabled via Mob Removal config (hippo/lion/elephant/giraffe/rhino/zebra); ambient forest/coastal subset retained (bear, bird, butterfly, deer, duck, firefly, lizard, snail, tortoise); req. in-game verify before launch |
| Animal Feeding Trough | 1.1.2 | Both | QoL block auto-tempts and breeds animals from a stocked trough; req. Architectury API |
| Traveler's Titles | 1.21.1-NeoForge-5.1.3 | Client | Biome title cards on entry; req. YUNG's API (already in pack — YUNG's suite) |
| Wearable Lanterns | **BLOCKED (no 1.21.1 build)** | Both | **No NeoForge 1.21.1 build on Modrinth (HzK9IrCM) — CUT** |
| Camerapture | 1.10.12+mc1.21.1-neoforge | Both | In-game camera; photos can be hung in frames |

**Decorative:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Supplementaries | 1.21.1-3.8.0 | Both | Ropes, lanterns, shelves, functional decor; req. Moonlight Lib (twkfQtEc, new dep — has 1.21.1 build v1.21.1-3.1.1) |
| Fairy Lights | 8.0.10 | Both | String lights, bunting, garlands; use `fairy-lights-neoforge` on Modrinth (BC84wYkA) |

### Building & Decoration

**Blocks:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Dusty Decorations | 1.13 | Both | Port/market blocks — barrels, buoys, jars, awnings; on-theme for coastal builds (KgFOuaiZ — GeckoLib may be bundled, verify on boot) |
| Sooty Chimneys | 1.3.5 | Both | Chimney blocks that emit smoke; clean with axe |
| Let's Do: Hearth & Timber | 1.0.3 | Both | Fireplaces, timber beams, warm interior decor; Modrinth slug `lets-do-hearth-timber` (paO4gjmE); req. Architectury API (already in pack). Note: old Let's Do API (do-api, 4XJZeZbM) is archived at MC 1.20.2 — the 1.0.x series uses Architectury API instead; no blocking dep issue |

**Walls & Windows:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Diagonal Walls | v21.1.2-1.21.1-NeoForge | Both | Wall blocks at 45°; req. Puzzles Lib (QAGBst4M — confirmed 1.21.1 build v21.1.52) |
| Diagonal Windows | v21.1.1-1.21.1-NeoForge | Both | Panes and iron bars connect diagonally; req. Puzzles Lib (QAGBst4M) |

**Art & Display:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Macaw's Paintings | 1.1.0 | Both | 46 vanilla-style paintings (okE6QVAY) |
| Macaw's Lights & Lamps | 1.1.5 | Both | Street lamps, wall lamps, paper lamps, slab lamps (w4an97C2) |
| Invisible Item Frames | **BLOCKED (no 1.21.1 build)** | Client | **No NeoForge 1.21.1 build (gfr4403r); Side corrected to Client (server_side=unsupported) — CUT** |
| Storage Labels | neoforge_1.21-2.0.3 | Both | Block face shows an item icon; pairs with Storage Drawers; Modrinth slug `labels` (x6r7yhfi — not `storage-labels`) |
| Trash Cans | 1.0.18c-neoforge-mc1.21 | Both | Block for voiding items; req. SuperMartijn642's Config Lib + Core Lib |

### Interface
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Just Enough Items (JEI) | latest | Client | Recipe viewer; essential with FD addon recipes |
| AppleSkin | latest | Client | Food saturation and hunger on HUD |
| Jade | latest | Client | Block and mob info tooltips |
| Xaero's Minimap | 26.4.2 | Both | Minimap with death waypoints; compose pin JXvcT1hp, paired with OPAC 0.29.3 |
| Xaero's World Map | 1.44.2 | Client | Full-screen map; generator pin 55gtOc9Y, pairs with Minimap |

### QoL

**Travel:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Aileron | 1.1.4 | Both | Elytra rebalance. Disable firework boosting and Cloudskipper; retain ordinary and weather-assisted gliding. |

**Farming & Harvesting:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Right Click Harvest | latest | Both | Harvest and replant with right-click |
| Universal Bone Meal | latest | Both | Bone meal works on modded crops |
| Jump Over Fences | latest | Both | Sprint into a fence to vault over it |
| Sawmill | latest | Both | Wood processing block; logs → planks; includes carpenter villager |

**Inventory & Storage:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Backpacked (MrCrayfish) | neoforge-1.21.1-3.0.5 | Both | Single equipped backpack, worn in the Curios back slot via `newhaven-backpack`; req. Framework. Vendored jar (CurseForge-only) — see `mods-vendored/PATCHES.md`. |
| Storage Drawers | latest | Both | Sorted drawer storage for fish and crops |
| Carry On | latest | Both | Pick up tile entities and mobs |

**Combat & Death:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| GraveStone (henkelmax) | neoforge-1.21.1-1.0.38 | Both | Grave at death point; recover by breaking or sneaking on the grave. No obituary, ghost, strict placement, or expiry. Modrinth `gravestone-mod` (RYtXKJPr); All-Rights-Reserved, user download only. |
| Vein Mining | latest | Both | Vein mine enchantment for ores |
| Elytra Slot | latest | Both | Elytra slot separate from chest armor; retained because Aileron limits propulsion instead of availability |

**Comfort & Utility:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Sit | latest | Both | Right-click slabs or stairs to sit |
| Comforts | latest | Both | Sleeping bags and hammocks |
| Easy Magic | latest | Both | Items persist in enchanting table; easy re-rolls |
| Lootr | latest | Both | Per-player loot in shared chests |
| ModelFix | latest | Client | Fixes entity model rendering artifacts |
| Plasmo Voice | latest | Both | Proximity voice chat (multiplayer only) |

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

Target floor **GTX 1070 · Skylake quad-core · 16 GB RAM** — CPU-bound, so the server does the heavy lifting (Chunky pre-gen + Distant Horizons server-side LODs; clients just render). Full client + server directives in [config.md](specs/config.md).

### Engineering

Create as **cozy settlement infrastructure** — mills, kitchens, trains, harbor cranes, decor — not an energy grid or tech grind. See [vision.md](specs/vision.md). All addons must target **Create 6.x** (the 5→6 update broke the addon API), not just 1.21.1 — confirm per addon at assembly.

**Core:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Create | 6.0.10 | Both | Automation and engineering; NeoForge 1.21.1 confirmed |
| Create: Slice & Dice | 4.3.2 | Both | Mechanical Farmer's Delight processing |
| Create: Steam 'n' Rails | 0.2.1 | Both | Trains; unofficial 1.21.1 port — verify dedicated-server stability before committing quest content to it |

**Cozy additions:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Create: Copycats+ | 3.0.4 | Both | Disguise machinery in any block texture — blends contraptions into builds. Biggest vibe win. |
| Create Deco | 2.1.3 | Both | Industrial decoration palettes for dockside/harbor builds |
| Create: Bells & Whistles | 0.4.7 planned add | Both | Station signs, posts, lamps, bells — train stations, harbors, squares |
| Create: Interiors | 0.6.1 | Both | Furniture matching Create's aesthetic |
| Create: Central Kitchen | 2.5.0 | Both | Automates cooking-pot / Farmer's Delight recipes — Create serving the cooking pillar. Complements Slice & Dice, but is a reasonable defer if launch trim wins. Requires Create: Dragons Plus. |
| Create Railways Navigator | beta-0.9.1-C6 | Both | Optional train timetables/navigation. Beta jar; upstream docs say `0.9+` also needs DragonLib, so treat as a live-smoke gate, not a launch assumption. |
| Create: Connected | 1.3.2 | Both | QoL blocks for building contraptions |
| Create: Power Loader | 2.0.5 | Both | Chunk loaders to keep routes and mills running when players scatter; prefer admin gating or recipe disable until live cap testing. |

Optional decor (overlaps Create Deco): Create Encased, Create: Framed, Create: Design n' Decor.

> **Do not add — off-vibe + heaviest sim cost:** Crafts & Additions, New Age, Diesel Generators, The Factory Must Grow (energy/oil/tech grind); Big Cannons (combat); Aeronautics, Jetpack (off-traversal, heavy); Enchantment Industry (XP grind — Easy Magic covers re-rolls).

**Config:** generator-output nudge so small mills suffice — see [config.md](specs/config.md).

### Multiplayer
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| FTB Teams | 2101.1.10 | Both | Team formation and shared quest progress. Pinned by CDN file id in `server/compose.yml` (`MODS`). |
| Open Parties and Claims | 0.29.3 | Both | Land claiming; compose pin h4aUy171, paired with Xaero's Minimap 26.4.2 |
| Hearthfolk | custom — in development | Both | Server-driven villager economy and player-run shop stands. Registers synced content and ships a client villager renderer, so it must install on both sides. Code in `mods/hearthfolk/`. |

### Quests
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| FTB Library | 2101.1.32 | Both | Shared library for FTB Quests + FTB Teams. Required dependency; pinned by CDN file id in `server/compose.yml` (`MODS`). |
| FTB Quests | 2101.1.27 | Both | Quest framework. Pinned by CDN file id in `server/compose.yml` (`MODS`); quest chapters tracked under `pack/config/ftbquests/`. |
| ExtraQuests | latest | Both | Extra task & reward types for FTB Quests |

### Custom Mods

In-house mods living in this repo. Side determined by **what each mod registers**, not by client event subscriptions: any block/item/entity/profession/mob-effect goes into a client-synced registry, so a vanilla client that lacks the mod fails registry sync on join. A mod is Server-only only if it registers nothing and acts purely through server-side behavior.

| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| GoodDog | 0.1.0 | Server | Server-only never-die dog rules: capped pack, runaway handling, and homecoming. Registers no client content. Code in `mods/gooddog/`. |
| Tempo |  | Both | Registers 1 block + 3 entity types (plus an attachment) — synced registries the client must have or it disconnects on join. Behavior (crop/animal/breed timer scaling via game-bus handlers) is server-side, but the registry entries force client install. Code in `mods/tempo/`. |
| NewHaven Trees |  | Both | Resource-only Dynamic Trees treepack: Still Life species with real Dynamic Trees growth, species data, JoCodes, families, and biome mapping. Code in `mods/newhaven-trees/`. |
| New Haven Villagers | 0.1.0 | Both | Ambient villager replacement: articulated arms on the client and no vanilla trading on the server. Code in `mods/newhaven-villagers/`. |
| New Haven Inventory | 0.1.0 | Both | Both-sided storage controls; the client adds five actions and the server validates container moves. Code in `mods/newhaven-inventory/`. |
| New Haven Core | 0.1.0 | Both | Server-side world rules (crops, wildlife, seasons and day-length bridge, rest, claims) with client-synced registrations (diet marker effects), so it installs on both sides. Code in `mods/newhaven-core/`. |
| New Haven Backpack | 0.1.0 | Both | Moves Backpacked's backpack into the Curios back slot; renders the back slot and inventory button on the client. Code in `mods/newhaven-backpack/`. |

## Deferred (post-launch)

| Mod | Side | Notes |
|-----|------|-------|
| Scuba Gear | Both | Deferred — not launch-blocking; conduit/vanilla breathing bridges at launch (SEA_SPEC §6). When the 1.21.1 NeoForge port lands, it slots into the Neptune loot-swap datapack as the deep-dive reward. See ports.md. |
| Dark Waters | Both | Deferred storm-threat idea; revisit only once proven not to make the sea hostile (SEA_SPEC §2). |

## Candidates (Lane 11 Survival Pressure)

Keep-testing set from SURVIVAL_SPEC §3/§5; nothing ships until it passes the container's cozy/loop/server gates.

| Mod | State | Side | Notes |
|-----|-------|------|-------|
| Natural Charcoal | candidate | Both | Wildfire-to-charcoal loop; only with safe fire settings + Dynamic Trees checks |
| Gliders / Hang Glider / Paragliders | candidate | Both* | Blocks on Lane 04 travel hierarchy; Paragliders' bundled stamina wheel would undo the no-stamina decision (SURVIVAL_SPEC §5.3) |
| Sweety's Archaeology | keep — datapack-gated | Both | Audited 2026-07-13 (Lane 05, `notes/lane-05-sweety-archaeology-audit.md`): dig tables drop emeralds/diamond/ores/ingots/tools/armor/food → firewall trip, but all in the mod's own tables → verdict DATAPACK-FIXABLE (same-path override). Keep-with-datapack recommended, CUT is the fallback; captain call (§9.3). Overrides = follow-on lane |
| Epic Fight | curated experiment | Both | Opt-in fight mode for nights/caves/structures only; both-sided heavy overhaul — cut if it changes everyday cozy play (SURVIVAL_SPEC §5.5) |

\* Side marked `Both*` — Paragliders bundles a stamina wheel that conflicts with the no-stamina decision; if that component can be disabled or the mod swapped for a stamina-free glider, side stays Both.

## Optional

| Mod | Side | Why |
|-----|------|-----|
| YUNG's Better End Island | Both | Off-theme; include for full YUNG's coverage |
| Better Fishtanks | Both | Display modded fish — completes catch → breed → showcase loop |
| Parrot's / Random Fishing Crates | Both | Terraria-style fish-up crates |
| Fisherman's Haven | Both | Fish-trap with bait filters |
| Waystones | Both | Add only if playtesting shows genuine travel fatigue; restrict to curated civic locations or single-use emergency returns |

---

> **Cut — design:** Stardew Fishing (mandatory catch-failure minigame contradicts the vanilla-rhythm pillar; SEA_SPEC §9). Stamina mods (no-stamina decision, SURVIVAL_SPEC §5.3).
> **Do not add — transport overlap:** Via Romana. Its instant road travel duplicates rail's infrastructure role.
> **Fabric-only — cannot ship:** Continuity, Presence Footsteps, Effective, Visuality, Beautify: Refabricated.
> **Outdated/archived — cannot ship:** Let's Do: Brewery (archived at 1.20.1), Construction Wand (Forge-only, tops at 1.20.2), Hearth & Home (stuck at 1.20.1 — use Let's Do: Hearth & Timber instead).
