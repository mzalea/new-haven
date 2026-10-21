# Mod List — New Haven (MC 1.21.1 / NeoForge)

Loader locked: **NeoForge 1.21.1** throughout. Confirm exact versions + download URLs before packwiz assembly.

## Shipping

### Fishing
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Aquaculture 2 | 2.7.21 | Both | **Base engine, ultra-customized:** tackle system + species roster kept; loot-box reveal replaced by our catch matrix. **Config/KubeJS:** remove fish fillet step — fish cook directly; tone down Neptunium gear so fishing never mints best-in-slot. |

**Lane 02 candidates** (clutch ring — each does one job Aquaculture can't):
| Mod | Gate | Side | Notes |
|-----|------|------|-------|
| Fishing Real | feel-test | Both | Living, visible fish in the water; must enrich water, not imply empty lakes are unfishable |
| Fish of Thieves | verify 1.21.1 NeoForge build | Both | Collectible fish variants for the catalog/show-off fantasy |
| Aquaculture Delight | candidate | Both | Bridges Aquaculture fish → Farmer's Delight cooking; may be replaced by tags/KubeJS |
| Unusual Fish Mod | feel-test | Both | Biome-appropriate variety and vibe |

**Fishing direction:** vanilla-feeling catch rhythm, biome-believable fish/junk/treasure, useful rare crates, optional visible bite anticipation if feasible, no mandatory catch-failure minigame. Inspired by Aquaculture's rare chest excitement, Pescatore's fish-shadow anticipation, Reel Fishing's biome tables and hook categories, Angling's aquarium/breeding fantasy, Tactical Fishing's bucket-catching idea, Let Fish Love's roe/breeding loop, and LocalizedFishingTables' biome-specific loot. Inspiration is not a launch commitment.

**Launch reward target:** replace overpowered Neptune-style gear with rare rewards that still feel worth chasing: bait/lures, pearls, relic shards, map leads, trade goods, cooking inputs, decor/trophies, and possibly diving-adjacent utility. Rare should mean useful and memorable, not best-in-slot armor.

**Post-launch fishing collection ideas:** bucket catching, living trophy displays, fish breeding, roe, aquariums, fish traders, and deeper regional collections.

### Ocean
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| YUNG's Better Ocean Monuments | 4.1.2 | Both | req. YUNG's API |
| Upgrade Aquatic | 7.0.1 | Both | req. Blueprint |
| Ocean's Delight | 1.0.4 | Both | Farmer's Delight ocean addon |
| Small Ships | 2.0.0 | Both | ARR — use OK, no redistribution |

Ocean threats should be opt-in or situational: storms, depth, monuments, caves, and expeditions. Normal dock fishing and early sailing should remain safe enough for social downtime.

### Riding
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Horse Combat Controls | 1.0.5 | Both | Mount & Blade-style horse steering. Server-enforced combat mode (`lock_combat_mode = true`); vanilla toggle disabled. Modrinth slug `horse-combat-controls`, pin `nRj8AIPK`. |

### Cooking
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Farmer's Delight | 1.3.2 | Both | Core cooking framework |
| Corn Delight | 1.2.10 | Both | Two-block corn and cooking; summer/autumn crop. Seeds/corn in village-house and shipwreck-supply Lootr loot; wild corn and village farms disabled. Modrinth slug `corn-delight` |
| Mysterious Mountain Lib | 1.2.15 | Both | Corn Delight dependency. Modrinth slug `mmlib` |
| Cooking for Blockheads | 21.1.24 | Both | Kitchen UI for FD recipes |
| Let's Do: Beach Party | 2.1.4 | Both | Coastal foods and drinks; Modrinth slug `lets-do-beachparty` (GyKzAh3l). req. Architectury API (already in pack) + **Curios API** (new dep — vvuO3ImH, has NeoForge 1.21.1 build 9.5.1+1.21.1) |
| Let's Do: Meadow | 1.4.8 | Both | Seasonal foraging foods; Modrinth slug `lets-do-meadow` (ra7o6Sl7). req. Architectury API (already in pack) |
| Let's Do: Vinery | 1.5.3 | Both | Wine and grape farming; Modrinth slug `lets-do-vinery` (1DWmBJVA). req. Architectury API (already in pack) |
| Brewin' And Chewin' | 4.5.0 | Both | Farmer's Delight fermentation addon — kegs, drinks, jerky, kimchi, cheese dishes. Its foods carry diet groups in `pack/datapacks/zz_newhaven_diet`. Modrinth slug `brewin-and-chewin` |
| Diet - AppleSeed Edition | 2.2.0 | Both | Food-variety layer: eating across groups grants upside-only bonuses, tuned in `server/config-overrides/appleseed-common.toml` with the 299-food group map in `pack/datapacks/zz_newhaven_diet`. New Haven Core renders the well-fed markers. Modrinth slug `diet-appleseed-edition` |

**Dep chain audited 2026-07-15** (`lane-03-lets-do-dep-audit`): all three cooking mods have NeoForge 1.21.1 builds and have **migrated to Architectury API** — none depend on the old **Let's Do API** (do-api, 4XJZeZbM), which is archived at MC 1.20.2 (same finding as Hearth & Timber, Lane 07). Architectury API is already in the pack (Animal Feeding Trough). Only new dep is **Curios API** (vvuO3ImH), required by Beach Party.

### World Generation

Base terrain and biomes. Rugged, realistic, ocean-forward — variety comes from terrain shape and coherent placement, not from stacking biome mods.

**Shipping core:**
| Mod / Datapack | Version | Side | Notes |
|-----|---------|------|-------|
| Still Life | latest tested | Both | Active launch biome/worldgen path. Requires Lithosphere. |
| Lithosphere | latest tested | Both | Active launch terrain path: cinematic continents, deep oceans, mountain ranges, lakes, large climate regions. |
| `zz_new_haven_still_life_tuning` | repo overlay | Server | New Haven's active tuning layer for continent scale, islands, temperature, and vegetation. Freeze this before final world creation. |
| Dynamic Trees | 1.7.2-nh3 | Both | Trees grow from saplings, forests spread, whole-tree felling. **Replaces Falling Trees.** Validate against Still Life biomes before locking addons. Runs the New Haven fork from `mods-vendored/` on both sides. |
| Dynamic Trees Plus | 1.3.2 | Both | Dynamic cacti + huge mushrooms; req. Dynamic Trees |
| Distant Horizons | 3.2.0 | Both | LOD render — terrain to the true horizon; high-impact over open ocean. Run server-side too to serve LODs to clients (see Performance baseline). **Beta.** |

**Worldgen tuning** — tune only the active Still Life/Lithosphere overlay in `pack/datapacks/zz_new_haven_still_life_tuning/`.

### World & Time
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Serene Seasons | 10.1.0.3 | Both | Four seasons; farming pauses in winter. Still Life biomes need a season-mapping pass once the final seed/biome set is locked. |
| Realistic Bees | 4.2 | Both | Bees seek flowers, build wild hives, go hostile when attacked |
| Better Days | 3.3.6.3 | Both | Day-length lever: `speedMethod = MINUTES`, 25-min day / 5-min night, both sides. Set `enableSleepFeature = false` (No Night Skip owns sleep). Note: 3.3.6.3 (wendall911 fork) has no `SEASON` speedMethod at all (RATIO/MINUTES/REALTIME only) — the old "never use SEASON" caution is moot on this jar. |
| No Night Skip | 1.0.0 | Server | Authoritative unskippable-night mod: sleep heals, sets spawn, clears phantoms but does NOT advance time (zero-config). Don't also ship `gamerule playersSleepingPercentage 101`. |
| CobbleGen | 5.4.11 | Server | Cobblestone generators yield cobbled deepslate instead of cobblestone and stone generators yield deepslate instead of stone, at every height; basalt generators unchanged. Config `config-overrides/cobblegen.json5` holds only those swaps (the mod's default bedrock-ore generators are removed). Modrinth slug `cobblegen`, pin K4IinUMI |

### Structures

Settlement density is tuned down so towns read as landmarks, not clutter.

**YUNG's Suite** (all require YUNG's API):
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| YUNG's Better Dungeons | 5.1.4 | Both |  |
| YUNG's Better Mineshafts | 5.1.1 | Both |  |
| YUNG's Better Strongholds | 5.1.3 | Both |  |
| YUNG's Better Witch Huts | 4.1.1 | Both |  |
| YUNG's Better Jungle Temples | 3.1.2 | Both |  |
| YUNG's Better Desert Temples | 4.1.5 | Both | Replaces vanilla desert pyramid |
| YUNG's Better Nether Fortresses | 3.1.5 | Both | Replaces vanilla nether fortress |

**Ocean & Villages:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Tidal Towns | 1.3.4 | Both | Ocean villages — maps, farms, houses, blacksmith |
| Towns and Towers | 1.13.9 | Both | Village and outpost variants across biomes including coastal |
| Villages & Pillages | 1.0.3 | Both | Additional village and pillager variants |
| Ribbits | 4.1.6 | Both | Swamp frog-villager settlements; trade, water crops, sit in groups playing music |

**World Content:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Revamped Shipwrecks | 1.1.0 | Both | Datapack (Modrinth `revamped-shipwrecks`/`GEYa9yaw`) — shipwrecks rebuilt as jigsaws with 100s of variations; thinned to ~1/4 density by `zz_newhaven_structures` |
| Friends & Foes | 4.0.27 | Both | Mob vote losers: Copper Golem, Tuff Golem, Glare, Crab, Illusioner |

### Atmosphere

**Sound:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| AmbientSounds | 6.3.8 | Client | Layered ambient audio; req. CreativeCore (OsZiaDHq — has NeoForge 1.21.1 build) |
| Sound Physics Remastered | 1.5.1 | Client | Reverb and sound occlusion |
| Cool Rain | 1.0.2 | Client | Rain sounds vary by surface — glass, leaves, stone; Modrinth slug `cool-rain-reforged` (IgftU6Mn — not `cool-rain`) |

**Visual & Animation:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Not Enough Animations | 1.12.4 | Client | Extra player animations; Modrinth slug `not-enough-animations` (MPCX6s5C) |
| 3D Skin Layers | 1.11.3 | Client | Skin layer depth; Modrinth slug `3dskinlayers` (zV5r3pPn — hyphenated form 404s) |
| Particle Rain | 4-beta.11 | Client | Rain and snow particles; beta build retained for client testing |
| Subtle Effects | 1.14.3 | Client | Dust motes, steam, embers; all toggleable; req. Fzzy Config (hYykXjDp) |

**World Feel:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Critters and Companions | 2.4.1 | Both | Ambient critters and tameable pets; req. GeckoLib (8BmcQJ2H) + Architectury API |
| Naturalist | 2.0.2 | Both | 22 wildlife mobs; savanna set disabled via Mob Removal config (hippo/lion/elephant/giraffe/rhino/zebra); ambient forest/coastal subset retained (bear, bird, butterfly, deer, duck, firefly, lizard, snail, tortoise); req. in-game verify before launch |
| Ecologics | 2.3.7 | Both | Biome-fitting animals and plants: penguin, squirrel, and coconut crab spawns are placed by `zz_newhaven_mob_biomes`, which also strips its vanilla-camel add; `newhaven-worldgen-finish` folds in prickly pear, walnut trees, and thin ice. Shares GeckoLib with Naturalist. Modrinth slug `ecologics` |
| Wilder Flowers | 1.1.0 | Both | Wildflower and clover blocks grouped by mood. Its own worldgen is inert under Still Life — `newhaven-worldgen-finish` overrides its biome tags to place the sparse variants per climate and empties the dense/garland ones. Modrinth slug `wilder-flowers` |
| Traveler's Titles | 5.1.3 | Client | Biome title cards on entry; req. YUNG's API (already in pack — YUNG's suite) |
| Camerapture | 1.10.12 | Both | In-game camera; photos can be hung in frames |

**Decorative:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Supplementaries | 3.8.9 | Both | Ropes, lanterns, shelves, functional decor; req. Moonlight Lib (twkfQtEc, new dep — has 1.21.1 build v1.21.1-3.1.1) |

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
| Diagonal Walls | 21.1.2 | Both | Wall blocks at 45°; req. Puzzles Lib (QAGBst4M — confirmed 1.21.1 build v21.1.52) |
| Diagonal Windows | 21.1.1 | Both | Panes and iron bars connect diagonally; req. Puzzles Lib (QAGBst4M) |

**Art & Display:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Macaw's Paintings | 1.1.0 | Both | 46 vanilla-style paintings (okE6QVAY) |
| Macaw's Lights & Lamps | 1.1.5 | Both | Street lamps, wall lamps, paper lamps, slab lamps (w4an97C2) |
| Macaw's Roofs | 2.3.2 | Both | Roof blocks, awnings, and rain gutters. Modrinth slug `macaws-roofs`, pin `jiXRXiSt` (NeoForge 1.21.1). |
| Storage Labels | 2.1.1 | Both | Block face shows an item icon; pairs with Storage Drawers; Modrinth slug `labels` (x6r7yhfi — not `storage-labels`) |
| Spud's Shops | 1.10.3 | Both | Shopfront furniture — shop windows, awnings, cushions, display fittings; dresses market stalls and village shops. Modrinth slug `spuds-shops` (sHFbDnFN). Upstream ships two broken texture paths (light-grey cushion, calcite shop window) — corrected in `client/resourcepacks/newhaven-client-fixes`, spelling guarded by `scripts/ci/validate-client-resources.py` |
| Trash Cans | 1.1.0 | Both | Block for voiding items; req. SuperMartijn642's Config Lib + Core Lib |

### Interface
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Just Enough Items (JEI) | 19.39.0.372 | Both | Recipe viewer and survival recipe autofill from inventory; matching server packet handlers. Modrinth slug `jei` |
| AppleSkin | 3.0.9 | Client | Food saturation and hunger on HUD |
| Jade | 15.10.6 | Client | Block and mob info tooltips |
| Xaero's Minimap | 26.4.2 | Both | Minimap with death waypoints; compose pin JXvcT1hp, paired with OPAC 0.29.3 |
| Xaero's World Map | 1.44.2 | Client | Full-screen map; generator pin 55gtOc9Y, pairs with Minimap |

### QoL

**Travel:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Aileron | 1.1.4 | Both | Elytra rebalance. Disable firework boosting and Cloudskipper; retain ordinary and weather-assisted gliding. |
| Reliable Gliders | 1.4.1 | Both | Craftable glider for short descents. Tuned flat in `server/config-overrides/reliable_gliders.json`: updrafts off (`updraft_strength = 0`), no horizontal speed bonus, and it does not occupy the chestplate slot. Modrinth slug `reliable-gliders` |

**Farming & Harvesting:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Harvest with Ease | 9.4.0 | Server | Right-click a mature crop to harvest and replant it. Tuned in `server/config-overrides/harvest_with_ease-common.toml`: a hoe is required, the hoe takes no damage, no extra exhaustion, +2 xp per crop, drops land on the player, and multi-harvest stays one crop per click. Registers nothing, so it is server-side only. Modrinth slug `harvest-with-ease` |
| Universal Bone Meal | 21.1.0 | Both | Bone meal works on modded crops |
| Jump Over Fences | 1.6.1 | Both | Sprint into a fence to vault over it |
| Sawmill | 1.8.0 | Both | Wood processing block; logs → planks; includes carpenter villager |

**Inventory & Storage:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Backpacked | neoforge-1.21.1-3.0.5 | Both | MrCrayfish's single equipped backpack, worn in the Curios back slot via `newhaven-backpack`; req. Framework. Vendored jar (CurseForge-only) — see `mods-vendored/PATCHES.md`. |
| Storage Drawers | 13.11.4 | Both | Sorted drawer storage for fish and crops |
| Carry On | 2.2.6 | Both | Pick up tile entities and mobs |

**Combat & Death:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| GraveStone (henkelmax) | 1.0.38 | Both | Grave at death point; recover by breaking or sneaking on the grave. No obituary, ghost, strict placement, or expiry. Modrinth `gravestone-mod` (RYtXKJPr); All-Rights-Reserved, user download only. |
| Elytra Slot | 9.0.2 | Both | Elytra slot separate from chest armor; retained because Aileron limits propulsion instead of availability |

**Comfort & Utility:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Comforts | 9.0.5 | Both | Sleeping bags and hammocks |
| Easy Magic | 21.1.4 | Both | Items persist in enchanting table; easy re-rolls |
| Lootr | 1.11.38.123 | Both | Per-player loot in shared chests |
| Cosmetic Armor Reworked (forked) | 0.0.4 | Both | Display-only second armor set — real armor keeps working underneath. Renders through the vanilla armour layer so armour-shaped cosmetics sit correctly. Separate from Curios: this skins the four armor slots, Curios adds accessory slots. Modrinth slug `cosmetic-armor-reworked-forked` |
| ModelFix | 1.10 | Client | Fixes entity model rendering artifacts; Modrinth slug `modelfix` (server also carries the jar from MODRINTH_PROJECTS) |

### Performance
| Mod | Side | Notes |
|-----|------|-------|
| Sodium | Client | Render engine; cuts CPU-side render overhead. Required baseline; replaces Embeddium and enables Iris shaders. |
| Iris | Client | Shader loader; **default off**. Bundles Sildur's Enhanced Default (lowkey, DH-aware). |
| Window Resize Fix (Iris & Distant Horizons) | Client | 1.3.1, stock vendored CurseForge file 8626217 (MIT). Repairs DH/Iris depth attachments after window resizing; shipped with the enabled DH baseline. |
| ImmediatelyFast | Client | Immediate-mode rendering speedup |
| Entity Culling | Client | Skip rendering off-screen entities |
| More Culling | Client | Culls hidden leaf faces inside tree canopies (leaves mode DEPTH 2, set in the pack's `config/moreculling.toml`). Needs Cloth Config. Modrinth slug `moreculling` |
| Better Leaves | Client | Resource pack, not a mod (MIT): bushier leaves. Bundled and enabled for new profiles through Default Options; existing profiles turn it on in Resource Packs. Modrinth slug `better-leaves` |
| Chunky | Server | Pre-generate the world to the border before launch; moves worldgen CPU cost off clients entirely. |
| ServerCore | Server | Server-side tick and chunk optimizations |
| FerriteCore | Both | Memory usage reduction |
| ModernFix | Both | Load time and memory improvements |
| Noisium | Both | Worldgen threading; reduces frontier chunk gen lag |

### Performance baseline

Target floor **GTX 1070 · Skylake quad-core · 16 GB RAM** — CPU-bound, so the server does the heavy lifting (Chunky pre-gen + Distant Horizons server-side LODs; clients just render).

### Operations

Server-side tooling. Not gameplay content, but part of the shipped mod set.

| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| BlueMap | 5.7 | Server | Browser map rendered from the live world; compose publishes port 8100. Modrinth slug `bluemap` |
| spark | 1.10.124 | Server | Profiler for MSPT/TPS/allocation measurement, driven through the console and RCON (`/spark`). No port of its own. Modrinth slug `spark` |

### Engineering

Create as **cozy settlement infrastructure** — mills, kitchens, trains, harbor cranes, decor — not an energy grid or tech grind. All addons must target **Create 6.x** (the 5→6 update broke the addon API), not just 1.21.1 — confirm per addon at assembly.

**Core:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Create | 6.0.10 | Both | Automation and engineering; NeoForge 1.21.1 confirmed |
| Create: Slice & Dice | 4.3.3 | Both | Mechanical Farmer's Delight processing |
| Create: Steam 'n' Rails | 0.3.0-beta.2 | Both | Trains; Modrinth slug `create-steam-n-rails-1.21.1`; unofficial 1.21.1 port — verify dedicated-server stability before committing quest content to it |

**Cozy additions:**
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Create Deco | 2.1.3 | Both | Industrial decoration palettes for dockside/harbor builds |
| Create: Design n' Decor | 2.2b | Both | Workshop and harbor decoration: containers, boilers, lamps, catwalks, and crushing-wheel variants. Modrinth slug `create-design-n-decor`; NeoForge 1.21.1 release requires Create ≥6.0.4 and NeoForge ≥21.1.200. |
| Create: Interiors | 0.6.1 | Both | Furniture matching Create's aesthetic |
| Create: Central Kitchen | 2.6.0 | Both | Automates cooking-pot / Farmer's Delight recipes — Create serving the cooking pillar. Complements Slice & Dice, but is a reasonable defer if launch trim wins. Requires Create: Dragons Plus. |
| Create Railways Navigator | 0.9.1 | Both | Optional train timetables/navigation. Beta jar; upstream docs say `0.9+` also needs DragonLib, so treat as a live-smoke gate, not a launch assumption. |
| Create: Connected | 1.3.2 | Both | QoL blocks for building contraptions |
| Create: Power Loader | 2.0.5 | Both | Chunk loaders to keep routes and mills running when players scatter; prefer admin gating or recipe disable until live cap testing. |
| Create: Copycats+ | 3.0.9 | Both | Shaping copycats (slopes, layers, slices, panes) for locomotive skirts and cabs. Trimmed to 25 of 43 blocks via `config-overrides/copycats-common.toml`; disabled ones are pulled from JEI and the creative tab by the mod's server-synced feature toggles. |
| Create: Blocks & Bogies | 1.0.6 | Both | Bogie blocks/styles for trains. Registers blocks — removal leaves holes in built trains, so treat as a keep-forever once on prod. Needs Create ≥6.0.7 (pinned 6.0.10); old Steam 'n' Rails mixin conflict fixed upstream. |

Optional decor (overlaps Create Deco): Create Encased, Create: Framed.

Extended Bogeys Borked remains a port candidate, not an installed addon: its
[upstream build](https://github.com/WeidosOddities/Extended-Bogeys-Borked/blob/1.20.1/multiloader/dev/gradle.properties)
targets Minecraft 1.20.1, Forge/Fabric, and Create 0.5.1.f. Its jar cannot be
used on this pack's NeoForge 1.21.1 / Create 6 baseline. Blocks & Bogies does
not establish visual parity with every EBB style; missing models still need
an explicit inventory before porting. Track that work separately from this
decoration addition.

**Config:** generator-output nudge so small mills suffice.

### Multiplayer
| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Open Parties and Claims | 0.29.3 | Both | Land claiming; compose pin h4aUy171, paired with Xaero's Minimap 26.4.2 |

Quests and the Field Guide are parked as [separate feature work](parked-reference-features.md).
FTB Quests/Library/Teams and Patchouli are not part of the release mod set.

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

### Libraries & APIs

Dependency jars pinned in `server/compose.yml` so no content mod resolves its own
version. They add no gameplay of their own; each row names what needs it where that
is established. Listing them here is what keeps the generated reconciliation footer
reporting real gaps only.

| Mod | Version | Side | Notes |
|-----|---------|------|-------|
| Architectury API | 13.0.11 | Both | Cross-loader API; required by the Let's Do mods, Critters and Companions, and Animal Feeding Trough. Modrinth slug `architectury-api` |
| Balm | 21.0.65 | Both | Blay's shared library; required by Cooking for Blockheads. Modrinth slug `balm` |
| Moonlight Lib | 3.3.3 | Both | Required by Supplementaries. Modrinth slug `moonlight` |
| GeckoLib | 4.9.2 | Both | Animation library; shared dependency of Critters and Companions, Naturalist, and Ecologics. Modrinth slug `geckolib` |
| Collective | 8.39 | Both | Serilum's shared library; required by Realistic Bees. Modrinth slug `collective` |
| GlitchCore | 2.1.0.2 | Both | Team Abnormals platform library; required by Blueprint. Modrinth slug `glitchcore` |
| Blueprint | 8.1.1 | Both | Team Abnormals content library; required by Upgrade Aquatic. Modrinth slug `blueprint` |
| Cristel Lib | 3.1.7 | Both | Structure config library; carries the structure toggles in `server/config-overrides/cristellib/`. Modrinth slug `cristel-lib` |
| YUNG's API | 5.1.6 | Both | Required by the YUNG's suite and Traveler's Titles. Modrinth slug `yungs-api` |
| Curios API | 9.5.1 | Both | Accessory slots; hard runtime dependency of Let's Do: Beach Party and the slot New Haven Backpack moves the backpack into. Modrinth slug `curios` |
| Caelus API | 7.0.1 | Both | Elytra-flight capability API; required by Elytra Slot. Modrinth slug `caelus` |
| Puzzles Lib | 21.1.52 | Both | Required by Diagonal Walls and Diagonal Windows. Modrinth slug `puzzles-lib` |
| SuperMartijn642's Core Lib | 1.1.24 | Both | Required by Trash Cans. Modrinth slug `supermartijn642s-core-lib` |
| SuperMartijn642's Config Lib | 1.1.8 | Both | Required by Trash Cans. Modrinth slug `supermartijn642s-config-lib` |
| DragonLib | 3.0.28 | Both | Required by Create Railways Navigator 0.9+. Modrinth slug `dragonlib` |
| Create: Dragons Plus | 1.11.7b | Both | Create addon library; required by Create: Central Kitchen. Modrinth slug `create-dragons-plus` |
| Kotlin for Forge | 5.12.0 | Both | Kotlin runtime for the pack's Kotlin-based mods. Modrinth slug `kotlin-for-forge` |
| Cobweb | 1.4.0 | Both | Dependency jar pinned with the worldgen set. Modrinth slug `cobweb` |
| Resourceful Lib | 3.0.12 | Both | Dependency jar pinned with the worldgen set. Modrinth slug `resourceful-lib` |
| ExtraLib | 3.0.12 | Server | Server-side dependency jar pinned with the gameplay set. Modrinth slug `extralib` |

## Deferred (post-launch)

| Mod | Side | Notes |
|-----|------|-------|
| Scuba Gear | Both | Deferred — not launch-blocking; conduit/vanilla breathing bridges at launch. When the 1.21.1 NeoForge port lands, it slots into the Neptune loot-swap datapack as the deep-dive reward. |
| Dark Waters | Both | Deferred storm-threat idea; revisit only once proven not to make the sea hostile. |

## Candidates (Lane 11 Survival Pressure)

Keep-testing set; nothing ships until it passes the container's cozy/loop/server gates.

| Mod | State | Side | Notes |
|-----|-------|------|-------|
| Natural Charcoal | candidate | Both | Wildfire-to-charcoal loop; only with safe fire settings + Dynamic Trees checks |
| Gliders / Hang Glider / Paragliders | candidate | Both* | Blocks on Lane 04 travel hierarchy; Paragliders' bundled stamina wheel would undo the no-stamina decision |
| Sweety's Archaeology | keep — datapack-gated | Both | Audited 2026-07-13 (Lane 05, `notes/lane-05-sweety-archaeology-audit.md`): dig tables drop emeralds/diamond/ores/ingots/tools/armor/food → firewall trip, but all in the mod's own tables → verdict DATAPACK-FIXABLE (same-path override). Keep-with-datapack recommended, CUT is the fallback; captain call (§9.3). Overrides = follow-on lane |
| Epic Fight | curated experiment | Both | Opt-in fight mode for nights/caves/structures only; both-sided heavy overhaul — cut if it changes everyday cozy play |

\* Side marked `Both*` — Paragliders bundles a stamina wheel that conflicts with the no-stamina decision; if that component can be disabled or the mod swapped for a stamina-free glider, side stays Both.

## Optional

| Mod | Side | Why |
|-----|------|-----|
| YUNG's Better End Island | Both | Off-theme; include for full YUNG's coverage |
| Better Fishtanks | Both | Display modded fish — completes catch → breed → showcase loop |
| Parrot's / Random Fishing Crates | Both | Terraria-style fish-up crates |
| Fisherman's Haven | Both | Fish-trap with bait filters |
| Waystones | Both | Add only if playtesting shows genuine travel fatigue; restrict to curated civic locations or single-use emergency returns |
