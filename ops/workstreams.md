# Workstreams

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-16: Lane 05 Structures & Loot — Repurposed Structures netherite/ancient-debris loot overrides **shipped** (`lane-05-rs-loot-override`, data-only). Per STRUCTURES_SPEC §5.2 #2 (currency/prestige cap), stripped `netherite_ingot`, `netherite_scrap`, and `ancient_debris` from the 6 RS Nether-loot tables the 2026-07-16 audit flagged (no rare-fish/prestige leakage found; these were the economy-breaking faucets). Extracted originals from `repurposed_structures-7.5.21+1.21.1-neoforge.jar` and wrote same-path full-replacement overrides under `datapacks/newhaven-loot-firewall-v1/data/repurposed_structures/loot_table/chests/`, each with `"replace": true` per pool, striking only the named items and re-weighting nothing: `cities/nether.json` (−4: scrap×2 + ingot×2; gold/XP/flavor kept), `shipwrecks/crimson/treasure.json` (−4: ingot + scrap + debris×2; iron/gold/XP kept), `shipwrecks/warped/treasure.json` (−4, same), `shipwrecks/nether_bricks/treasure.json` (−3: debris + scrap + ingot), `villages/crimson_weaponsmith.json` (−2: scrap + ingot; diamonds/gold/iron/tools kept), `villages/warped_weaponsmith.json` (−2, same). 19 entries removed total; all 6 outputs JSON-parse-validated; zero residual netherite/ancient_debris across the RS override tree. No Java. STRUCTURES_SPEC §10.6 added + RS §3.1 row updated. Deferred to captain (frequency data): `bastion/underground/treasure.json` diamond gear, `mushroom_house.json` + `ocean_house.json` emeralds — NEEDS-CAPTAIN note added. Queued in MERGE-QUEUE.
> 2026-07-16: Lane 03 Cooking & Seasons — §6.5 Still Life SS biome mapping **authored** (`lane-03-ss-biome-mapping`, datapack-only). Created `datapacks/newhaven-seasons-v1/` (pack_format 48) with 2 biome-tag overrides for Serene Seasons: `tropical_biomes.json` (12 Still Life tropical land/river/wetland/beach biomes → always-summer, no seasonal chill) and `blacklisted_biomes.json` (7 cave biomes + 10 ocean biomes → no SS behavior). Both use `"replace": false` to append to SS's built-in vanilla lists. Derivation: ClimateBand=tropical → tropical_biomes; WaterClass=cave or WaterClass=ocean → blacklisted; all other biomes (temperate/cold/frozen/subtropical land) receive default SS seasonal cycle without an entry. Biome set sourced from `seed-test/climate-424/424015194276.json` (109 biomes, seed 424015194276); mapping authority `SEA_SPEC.md §11.2`. No NEEDS-CAPTAIN escalations — every biome falls cleanly into one category. JSON-parse validated. TABLE_SPEC §11 item 5 updated to Resolved; §03 status board advanced Authored (docs) → Built (data). Decision record in `notes/lane-03-ss-biome-mapping.md`. Queued in MERGE-QUEUE.
> 2026-07-16: Lane 05 Structures & Loot — settlement-tier structure spacing datapack **authored** (`lane-05-structure-spacing`, datapack-only). Created `datapacks/newhaven-spacing-v1/` with 3 structure-set overrides for §4.1 settlement tier. Starting values: **minecraft:villages** 56/14 (widened from vanilla 34/8; midpoint of 48–64 range, ratio preserved), **joshie:village_ocean** (Tidal Towns) 80/20 (landmark tier, up from mod default 34/8), **ribbits:ribbit_village** (Ribbits) 80/20 (landmark tier, up from mod default 25/8; `yungsapi:enhanced_random_spread` + `enhanced_exclusion_zone` preserved). Namespaces and salts verified by jar inspection (`tidal-towns-1.3.4.jar` → `joshie`, salt 10387312; `Ribbits-1.21.1-NeoForge-4.1.6.jar` → `ribbits`, salt 2937541). All JSON parse-validated. **Flyaround-adjust §9.1 pending captain.** Queued in MERGE-QUEUE.
> 2026-07-16: Lane 11 Survival Pressure — grave-mod OR-choice **resolved to GraveStone (henkelmax)** (`lane-11-grave-mod-swap`, --docs-only). Closes the unresolved "GraveStone or Corail Tombstone" in modlist.md and SURVIVAL_SPEC §5.4. Modrinth-verified: GraveStone (`gravestone-mod`/RYtXKJPr) has **11** NeoForge 1.21.1 builds, newest **`neoforge-1.21.1-1.0.37`** (2026-05-08), Both-side, one **optional** dep (Jade), All-Rights-Reserved. **Corail Tombstone rejected** — not on Modrinth for NeoForge 1.21.1: the brief's project ID `JM8Nrmnt` 404s, and the only hit is **Corail Tombstone Redrawn** (`jIcu9tfC`), a client-only (`server: unsupported`) resource-pack repaint (loaders `['minecraft']`), not the grave logic; the functional mod is CurseForge-only and can't run server-side via the Modrinth path. Feature bar met by GraveStone: grave at death point, owner-only (config), no expiry. **Caveat flagged:** no literal float-to-surface — recovery-when-drowning is grave-at-death-point (places underwater) + dive + Xaero waypoint (the "or equivalent" clause); the undersea diveability check is the captain live-verify already in §5.4. modlist row pinned (version + Both + rejection note), §11 Scope + Config Needed rows updated, NEEDS-CAPTAIN note on the float substitution. All-Rights-Reserved → user download, not bundled (INSTALL.md §3). Evidence table in `notes/lane-11-grave-mod-swap.md`. Queued in MERGE-QUEUE.
> 2026-07-16: Lane 03 §11.6 — pack-wide **duplicate-item audit** (`lane-03-duplicate-item-audit`, --docs-only). Scanned all 109 jars' registered items (gated on blockstate/item-model presence, not just lang keys — an unfiltered name scan over-reported 152 because `DustyDecorations` carries dead `dustydecor:`/`crustydustydecor:` lang keys with 0 registered blocks). **70 true cross-namespace name collisions.** Key finding for §11.6: the cooking mods are **additive** — zero duplicated food ingredients (no double salt/flour/rice/tomato), so the "duplicate food" worry is small; the real overlap is **decor/building, copycats, and fish species**. Ranked findings + owning lanes in `notes/lane-03-duplicate-item-audit.md`: (1) copycats registered 3× (create/create_connected/copycats) — Lane 04; (2) 16 cushions dustydecorations vs interiors — Lane 07; (3) hearth_and_timber overlap cluster (windows vs create, thatch vs beachparty, timber frame vs supplementaries, beam vs vinery, railing vs meadow) — Lane 07 keep/cut; (4) fish species aquaculture vs upgrade_aquatic (jellyfish/perch) — Lane 02; (5) create vs createdeco bars/doors; (6) copper nugget + limestone material dups; (7) cutting board FD vs cookingforblockheads. 4 captain calls escalated (Copycats+ cut, cushion owner, hearth_and_timber keep/cut, fish canonicalization). All JEI-hides route to the Lane 10 client-pack blacklist. Scan misses same-item-different-name + functional duplicates (noted as follow-ups). Queued in MERGE-QUEUE.
> 2026-07-15: Lane 03 Cooking & Seasons — Let's Do cooking mods dep chain **verified** (`lane-03-lets-do-dep-audit`, --docs-only). Resolves the cross-lane flag raised by the Lane 07 decor audit (Let's Do API archived at 1.20.2). Modrinth API checked all three: **Let's Do: Beach Party** (`lets-do-beachparty`/GyKzAh3l) → **2.1.4** NeoForge 1.21.1 (2026-02-24); **Let's Do: Meadow** (`lets-do-meadow`/ra7o6Sl7) → **1.4.8** NeoForge 1.21.1 (2026-02-24); **Let's Do: Vinery** (`lets-do-vinery`/1DWmBJVA) → **1.5.3** NeoForge 1.21.1 (2026-01-28). **Verdict: all KEEP, no blocker.** Every one has migrated to **Architectury API** (lhGA9TYQ, already in pack) — none depends on the old **Let's Do API** (do-api, 4XJZeZbM, archived at MC 1.20.2), same as Hearth & Timber. Only new dep surfaced: **Curios API** (vvuO3ImH, has NeoForge 1.21.1 build 9.5.1+1.21.1), required by Beach Party only. modlist.md Cooking table version columns filled + dep notes corrected (the blanket "All Let's Do mods require Let's Do API" line was wrong for 1.21.1 and is replaced with the audited dep chain). Cross-lane flag resolved. Queued in MERGE-QUEUE.
> 2026-07-15: Lane 07 Building Atmosphere — NeoForge 1.21.1 availability pass + keep/hold/cut table complete (`lane-07-decor-audit`, --docs-only). 24 mods audited. **16 KEEP** (versions confirmed). **3 CUT** (BLOCKED — no 1.21.1 build): Eating Animation (Fabric-only), Wearable Lanterns, Invisible Item Frames. **3 HOLD** (captain): Particle Rain (still beta), Critters and Companions (dep chain + Naturalist overlap captain call), Trash Cans (2 new deps for simple utility). New deps flagged and verified: Moonlight Lib (Supplementaries), CreativeCore (AmbientSounds), Puzzles Lib (Diagonal pair), Fzzy Config (Subtle Effects); GeckoLib needed if C&C kept. Slug corrections: `cool-rain-reforged`, `3dskinlayers`, `lets-do-hearth-timber`, `labels`. Key finding: Let's Do API (do-api, 4XJZeZbM) is **archived at MC 1.20.2**; Hearth & Timber 1.0.x uses Architectury API (already in pack) — not blocked. Cross-lane flag for Lane 03: Let's Do cooking mods (Beach Party, Meadow, Vinery) should verify their 1.21.1 dep chain is similarly migrated. modlist.md version columns filled; §07 decisions advanced; full evidence in `notes/lane-07-decor-audit.md`. Status board: Planning → Authored (docs).
> 2026-07-15: Lane 05 Structures & Loot — Let's Do Structures additive-vs-variant audit **resolved** (`lane-05-lds-audit`, --docs-only). Closes STRUCTURES_SPEC §10 open-question #4 (new §10.4). **Verdict: ADDITIVE** — the mod is **[Let's Do Addon] Structures** (Modrinth `lets-do-addon-structures`/`2PaVx3ow`); inspected its 1.20.1 datapack (`letsdo-addon-structures-datapack-1.7.1.zip`, version `1AC2HOBz`, temp-only, not committed): all **12** structure sets under `data/letsdoaddon-structures/worldgen/structure_set/*.json` are standalone `minecraft:random_spread` placements of the mod's **own** `minecraft:jigsaw` structures (own `start_pool`/biome tag/`spawn_overrides`) — **zero** references to vanilla `template_pool`s or vanilla structure sets, so they add on top of vanilla, not as variants into existing pools. Several are denser than vanilla villages (spacing 34/8): `mangrove_pond` 6/4, `mangrove_hut` 12/8, `bear_den_tree` 16/10, up to `barn`/`vinery` 42/16 — so additively it would take landmark-tier spacing in the density pass. **BUT: no NeoForge 1.21.1 build exists** — its release history tops out at **1.7.2 on MC 1.20.1** (forge/fabric/quilt); no NeoForge, no 1.21.1 anywhere. New Haven is locked to NeoForge 1.21.1, so it can't ship as-is → escalated to NEEDS-CAPTAIN as a **CUT-or-defer** captain call. **Meaning for the spacing config pass:** this row is unblocked either way — if CUT, no spacing entry needed; if deferred pending a future port, add landmark-tier `random_spread` overrides for all 12 sets when/if it ports (the values above are the additive baseline to turn down). STRUCTURES_SPEC §3.1 row + §10.4 + §4.1 note, modlist version (`1.7.2` MC 1.20.1, BLOCKED flag), and §05 status-board row updated. No Java, no datapack, no runtime paths. Queued in MERGE-QUEUE.
> 2026-07-15: Lane 08 Quests Onboarding — FTBQuests .snbt chapter files **built** (`lane-08-ftbquests-snbt`, data-only). Created `config/ftbquests/quests/chapters/` with 5 chapter files: `fishing.snbt` (7 quests, 6 MVP), `ocean.snbt` (7 quests, 6 MVP), `cooking_growing.snbt` (7 quests, 3 MVP), `engineering.snbt` (7 quests, 5 MVP), `server_quests.snbt` (5 quests, 2 MVP). 33 total quests (22 MVP + 11 post-launch stubs). ID scheme: chapters 00000001–00000005, quests by chapter decade (fishing 10–16, ocean 20–26, cooking 30–36, engineering 40–46, server 50–54), tasks 00000100+, rewards 00000200+. Cross-chapter AND dependencies wired: Slice & Dice → The Press + The Cooking Pot; Sea to Plate → The Cooking Pot + Reel It In; The Harvest Feast → Sea to Plate + Passive Provider; The Deep Catalog → Monument Diver + Into the Caves. Post-launch stubs use `{type: "checkmark"}` task and `&c` red subtitle. `team_data_only: true` on The Harvest Feast and The Full Catalog. Item IDs needing captain spot-check on first load listed in Config Needed (fish_stew placeholder, spelunkery/dusty/vinery/railways IDs). Status Authored (docs) → Built (data). Queued in MERGE-QUEUE.
> 2026-07-15: Lane 04 Create Infrastructure — schematicannon auto-build toolchain **disabled** (`lane-04-create-declutter`, datapack-only). Created `datapacks/newhaven-declutter-v1/` with 4 recipe overrides (`empty_schematic`, `schematic_and_quill`, `schematic_table`, `schematicannon`) using `neoforge:false` condition — tools are uncraftable in survival, reversible by removing the datapack. `notes/create-declutter.md` records full group decisions: combat/gadgets/package-logistics/Power-Loader items kept; candy+tech-food items queued for JEI hide-list in Lane 10 client pack (ids listed in notes). Two open captain calls non-blocking: `CreateDragonsPlus`+`create-central-kitchen` cut (pending Central Kitchen deferral confirmation) and `createrailwaysnavigator` confirmation out of shipping modset. Landed `423f0ca`.
> 2026-07-14: Lane 10 Server Packaging — reproducible install + launch checklist **authored** (`lane-10-pack-checklist`, --docs-only). `INSTALL.md` written at repo root: (1) Prerequisites — NeoForge 21.1.235, Java 21, 8 GB heap, Cloudflare Tunnel only/zero port forwards; (2) Mod assembly — 111 confirmed-core jars (minus Stardew Fishing CUT, worldgen swap Tectonic→Still Life/Lithosphere per Lane 01), candidate overlay status, version drift from pack-boot-smoke; (3) Custom mods — 5 builds from merged main (gooddog Both, hearthfolk/tempo/sleepatdusk/foodeffects Server), build command + output path per mod; (4) Datapack assembly — 4 gameplay datapacks + `zz_new_haven_still_life_tuning` worldgen overlay, copy-before-first-launch; (5) Server config — Better Days 25/5, OPAC 144 chunks/player + forceloads=0 + partyOwnedClaims=true, FTBQuests auto-open, spawn-protection=0, GraveStone/Aileron/Small Ships/Naturalist Mob Removal settings; (6) World setup sequence — seed generate → Chunky pregen → SS last-day-of-winter → OPAC server claim → spawn area (dock/villager/cooking pot/chest/signs per quests.md walkthrough); (7) Launch checklist — RCON smoke, datapack list, villager trading, quest book auto-open, day/night timing, custom mod rebuild check; (8) Post-launch gates — Plasmo Voice UDP, `[LANE-05-SPACING-NUMBERS]`, client profile, candidate resolutions. Two fill-in-the-blank placeholders: `[LANE-01-FINAL-SEED]` and `[LANE-05-SPACING-NUMBERS]`. §10 status board row updated Planning → Authored (docs). Queued in MERGE-QUEUE.
> 2026-07-14: Lane 08 Quests Onboarding — first-session quest flow **authored** (`lane-08-quest-flow`, --docs-only). `quests.md` upgraded from chapter headings to a complete first-session spec: (1) first-30-minutes walkthrough narrative (spawn → dock → first cast → cook → market loop — design requirements for Lane 10 spawn setup listed explicitly); (2) per-quest specs for all 26 quests across Fishing, Ocean, Cooking & Growing, Engineering, and Server Quests — each with trigger/prerequisite, one-line flavor+directive description, suggested reward, MVP flag, and cross-lane notes; (3) FTBQuests structure notes — chapter file layout (`fishing.snbt`, `ocean.snbt`, `cooking_growing.snbt`, `engineering.snbt`, `server_quests.snbt`), AND vs OR dependency patterns (tag-based task OR via `#newhaven:chef_fish`, AND via dependency list, workaround for quest-dependency OR), team/shared-progress task shape, and seasonal flavor text placement (subtitle + &e description line, no visibility_condition gates); (4) MVP vs post-launch call: **19 MVP quests** ship at launch (all Fishing except Spring Run, all Ocean except The Deep Catalog, Break Ground + The Cooking Pot + Sea to Plate, all Engineering except Full Steam Ahead + The Network, Harvest Feast + Full Catalog) — **7 post-launch quests** deferred (seasonal arc, Steam 'n' Rails route gate, two-settlement requirement, final-seed-dependent exploration). Open decisions answered: smallest useful launch quest book = 19 quests; reward philosophy = helpful without warping (never best-in-slot, always earnable); seasonal automation = flavor text only at launch (no FTBQuests visibility_condition). Cross-lane flags propagated: Sea to Plate (TABLE_SPEC §5 demand engine, Hearthfolk butcher moment), Harvest Feast (TABLE_SPEC §4.3 feast mechanic), The Deep Catalog (Lane 01 + Lane 05 stub until final seed + structure configs lock). Status advances Planning → Authored (docs).
> 2026-07-14: Lane 06 Multiplayer Economy — config-defaults pass **authored** (`lane-06-economy-config`, --docs-only). §06 advanced Planning → Authored (docs). Wrote the mod | setting | recommended value | rationale table into [config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)" — the deliverable the brief named "CONFIG.md", placed in config.md to avoid a case-colliding second config file and keep Lane 10 reading one assembly-directives doc. All four §06 open questions resolved: **claims** — OPAC `maxPlayerClaims` 144 chunks/player (exact →captain), `maxPlayerClaimForceloads` 0 (Create Power Loader owns chunk-loading, config.md §Engineering), `partyOwnedClaims` true (change from upstream false), `claimBonusPerPartyMember` 100; **teams** — FTB Teams formable day-one, shared FTBQuests progression on (default), invite-only parties; **shops** — Hearthfolk villager trade open day-one with no permission node (corrects the brief's premise: v1 has no player-run stand — parked on the Farmer's Market branch, VILLAGE_MOD_IDEA §6 — so no "shop open" node exists; deferred stands gate on OPAC claim + `ShopClaim` owner); **voice** — Plasmo Voice included-not-required, Side = Both (client mod needed to hear/speak, not server-only; modlist already Both, no change); **spawn** — vanilla `spawn-protection = 0` replaced by an OPAC server claim over the market/spawn hub. OPAC defaults read from the mod's `ServerConfig.java`. Three genuinely-captain numbers escalated to NEEDS-CAPTAIN §"Lane 06 Economy Config": exact per-player claim count, spawn/hub server-claim extent (market square unbuilt), and **Plasmo Voice UDP vs the ship's Cloudflare-tunnel-only / zero-port-forward ingress** (voice smoke can't pass until resolved). No Java, no datapack, no runtime paths touched. Queued in MERGE-QUEUE. Next: captain rulings on the three escalations, then Lane 10 packaging.
>
> 2026-07-13: Lane 05 Structures & Loot — Sweety's Archaeology dig-table overrides **shipped** (`lane-05-sweety-override`, data-only). Closes the STRUCTURES_SPEC §9.3 keep-with-datapack call from the 2026-07-13 audit (`notes/lane-05-sweety-archaeology-audit.md`). Extracted the 4 originals from `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` (Modrinth `Lwr07rKF`/`5gCrslwf`) and wrote same-path full-replacement overrides under `datapacks/newhaven-loot-firewall-v1/data/sweety_archaeology/loot_table/archaeology/` (`abandoned_mineshaft`, `desert_post`, `ritual_site`, `spruce_house`; `"type": "minecraft:block"`, `"replace": true` per pool). Stripped every UNSAFE entry from the audit's unsafe-drop summary — 11 from mineshaft (miner_brew, raw_iron/copper/gold, raw_iron/gold_block, iron_ingot, gold_ingot, coal, glow_berries, iron_pickaxe), 9 from desert_post (emerald, diamond, gold_ingot/nugget, golden_chestplate, iron_sword, iron/golden/diamond_horse_armor), 3 from ritual_site (emerald, amethyst_shard, ancient_berries), 5 from spruce_house (raw_gold, raw_gold_block, gold_ingot/nugget, iron_ingot) — while preserving all SAFE entries at original weights (pottery sherds, discs, mod trinkets/tools/idols, decor, low-value filler; borderline `minecart`/`bucket`/`rail`/`potion`/`dune_armor_trim_smithing_template` kept per audit). No re-weighting; thin pools left as-is. `prehistoric_remains.json` already clean → no override. No Java. All JSON parse-validated. Queued in MERGE-QUEUE. Next: captain: ocean-structure spacing §9.2 numbers.
>
> 2026-07-13: Lane 03 Cooking & Seasons — §5.2 recipe-side ingredient gates **authored** (`lane-03-recipe-ingredient-gates`, data-only). Created `datapacks/newhaven-cooking-v1/` (pack_format 48, MC 1.21.1) with 4 item tags (deep_fish, reef_fish, cave_fish, wetland_fish — all items confirmed in `sea/catalog/items.csv`) and 4 recipe overrides adding a required rare-fish ingredient slot to each signature dish: `oceansdelight:kelp_encrusted_cod` (FD cooking, +`#newhaven:deep_fish`), `oceansdelight:fugu_roll` (shapeless crafting, +`#newhaven:reef_fish`), `farmersdelight:mushroom_rice` (FD cooking, +`#newhaven:cave_fish`), `farmersdelight:fish_stew` (FD cooking, +`#newhaven:wetland_fish`). Recipe paths matched against jar-extracted originals (`FarmersDelight-1.21.1-1.3.2.jar`, `oceansdelight-neoforge-1.0.4-1.21.1.jar`). 6 deferred dishes (Hearthfire Stew, Forager's Board, Feast Spread, Vintner's Reserve, Trophy Dish, Sailor's Mess) logged in NEEDS-CAPTAIN.md §5.2. All JSON parse-validated. Queued in MERGE-QUEUE. Next: §6.5 Still Life season-mapping (blocked on Lane 01 final seed).
>
> 2026-07-13: Lane 03 Cooking & Seasons — §5.1 demand-engine stock **wired into the Butcher** (`lane-03-demand-engine-stock`, data-only). `hearthfolk/.../stock_tables/butcher.json` goes from staples-only (6 sells / 12 buys) to the full §5.1 priced demand table (12 sells / 25 buys): 13 rare-ingredient BUY rows at mid-band asks — deep fish (`aquaculture:atlantic_halibut`/`pacific_halibut`/`tuna` @4), reef fish (`aquaculture:red_grouper`, `upgrade_aquatic:lionfish` @4), cave fish (`aquaculture:brown_shrooma` **and** `red_shrooma` @5 — the brief flagged red_shrooma as possibly missing but it IS in `sea/catalog/items.csv`, Aquaculture 2.7.21), wetland fish (`aquaculture:arapaima`/`tambaqui` @4), trophy (`aquaculture:muskellunge` @14), aged wine (`vinery:red_wine`/`cherry_wine`/`apple_wine` @5) — plus 8 signature-dish SELL rows at mid-band prices (Deep Seafood Platter/Reef Platter/Miner's Fry-Up @10, Wetland Pepperpot @8, Hearthfire Stew/Forager's Board @6, Trophy Dish @32, Vintner's Reserve @13). `farmersdelight:fish_stew`/`baked_cod_stew` re-priced from 4e staples to 8e/6e signature rows; grilled_salmon/barbecue_stick/bacon_and_eggs/mutton_wrap stay as the staple floor. `vinery:red_wine` intentionally in both sections (buy raw @5, sell reserve @13). No Java — StockTable/StockCodec untouched; concrete IDs only (no tags). Hearthfire Stew ships year-round (no per-item season filter in StockTable) — winter-only gating escalated to NEEDS-CAPTAIN as a candidate Java lane. JSON-parse validated. Queued in MERGE-QUEUE. Next: recipe-side ingredient gates (the other half of the 2026-07-12 directive).
>
> 2026-07-13: Lane 05 Structures & Loot — Alex's Caves `licowitch_tower_secret` currency-cap override **shipped** (`lane-05-alexcaves-currency-override`, --docs-only). Closes the one DATAPACK-FIXABLE finding from the 2026-07-13 audit (`notes/lane-05-alexscaves-audit.md`). Extracted the original `chests/licowitch_tower_secret.json` from `alexscaves-2.0.10.jar` (Modrinth `kSsLSjEt`/`pC1MYhqR`) and wrote a same-path full-replacement override at `datapacks/newhaven-loot-firewall-v1/data/alexscaves/loot_table/chests/licowitch_tower_secret.json` (`"type": "minecraft:chest"`) that drops only the `minecraft:diamond` (w39) and `minecraft:gold_ingot` (w30) entries, keeping the other 6 entries (cave_tablet, candy_cane, disc_fragment_tasty, radiant_essence, alex_meal, enchanted book) at original weights — the §5.2 #2 currency-cap breach is closed. JSON parse-validated. Minor secondary faucets (`underground_cabin` diamond w2, the two `deep_one_*_barter` diamond/raw_gold entries) left for the captain per audit — one file, one fix. STRUCTURES_SPEC §10.5 + §3.2 row updated to "override shipped 2026-07-13". Queued in MERGE-QUEUE. Next: captain: ocean-structure spacing §9.2 numbers + Sweety override lane.
>
> 2026-07-13: Lane 05 Structures & Loot — Alex's Caves loot & density audit complete (`lane-05-alexscaves-audit`, --docs-only). Boot gate CLEARED 2026-07-12 (122-jar candidate overlay, `Done (39.168s)!`), so per STRUCTURES_SPEC §10 open-question #5 the loot tables and cave-structure density were inspected. Audited `alexscaves-2.0.10.jar` (Modrinth `kSsLSjEt`/`pC1MYhqR`, req. Citadel, boot-tested). **Verdict: firewall-clean, one DATAPACK-FIXABLE currency-cap override recommended, density stays §4.3 mod-default.** Checked all 17 chest + 44 entity + 4 gameplay + ~330 block loot tables against the committed firewall tags (`datapacks/newhaven-loot-firewall-v1/`): **zero `#newhaven:loot_firewall` items → nothing FIREWALL-CAUGHT**, and **zero economy-mod leakage** (no aquaculture/oceansdelight/upgrade_aquatic/vinery/meadow items, no emeralds) — cleaner than Sweety's. The only non-SAFE drop is a vanilla diamond(w39)/gold_ingot(w30) faucet in the mod's own `chests/licowitch_tower_secret.json` (≈3 diamonds + ≈2 gold/chest ×N via Lootr) → **DATAPACK-FIXABLE** via same-path override (§5.2 #2 currency cap); minor secondary faucets in `underground_cabin` + the two `deep_one_*_barter` tables. Food = small-count flavor/novelty, within §5.2 #3. Density: all 14 self-registered structure sets generate at `underground_structures`/`raw_generation` steps in the mod's cave biomes (none `surface_structures`) → §4.3 mod-default, no spacing datapack entry; boot test showed no over-generation. STRUCTURES_SPEC §10 open-question #5 → resolved, new §10.5 added; §3.2 row → "Keep — gated (audited 2026-07-13)"; modlist version 2.0.10. Note: `notes/lane-05-alexscaves-audit.md`. Override JSON = follow-on lane (mirrors Sweety's). Queued in MERGE-QUEUE. Next: captain: ocean-structure spacing §9.2 numbers + Sweety/Alex override lanes.
> 2026-07-13: Lane 05 Structures & Loot — `#newhaven:prestige_ingredient` tag completed (`lane-05-prestige-tag-complete`, --docs-only). Jar-verified from `letsdo-vinery-neoforge-1.5.3.jar` and `letsdo-meadow-neoforge-1.4.8.jar`: 25 items — all 18 Vinery wine bottles (aegis, apple, bolvar, chenet, cherry, chorus, clark, cristel, glowing, jellie, lilitu, magnetic, mellohi, noir, red, solaris, stal, strad) + all 7 Meadow cheese wheels (amethyst, buffalo, plain, goat, grain, sheep, warped). STRUCTURES_SPEC §10.2 updated: `prestige_ingredient` breadth marked complete. Queued in MERGE-QUEUE. Next: captain: Sweety keep/cut call + ocean-structure spacing §9.2 numbers.
> 2026-07-13: Lane 02 Fishing & Oceans — §11.4 crate-item mechanic resolved (`lane-02-crate-mechanic-spike`, --docs-only). Decision: **reuse `aquaculture:lockbox` as the crate vehicle, overriding its loot table via datapack.** Evidence from `javap -c` on `LootBoxItem`: right-click resolves the table via `ServerLevel#getLootData().getLootTable(ResourceKey)` — the standard datapack-merged path — so the `newhaven-fishing-v1` datapack can add `data/aquaculture/loot_table/box/lockbox.json` to replace lockbox contents with curated New Haven tiers (Utility / Treasure / Keepsake per §5.2, biased by cell). `aquaculture:lockbox` currently drops from `aquaculture:gameplay/fishing/junk` at weight 4; the §4.6 catch-matrix datapack will move it into the biome-cell crate pool. `aquaculture:box` (junk-tier stone/gravel/dirt) and `aquaculture:treasure_chest` are not the vehicle. Custom right-click loot-bag item rejected (extra Java dep, no benefit once datapack surface confirmed overridable). SEA_SPEC open-question #4 → resolved, new §11.4 section added. Unblocks the biome-cell loot datapack pass (§4.6 implementation). Queued in MERGE-QUEUE. Next: captain client fishing verification + biome-cell loot datapack pass.
> 2026-07-12: Lane 05 Structures & Loot — §10.3 Lootr×caps resolved (`lane-05-lootr-caps-verify`, --docs-only). Jar inspection of `lootr-neoforge-1.21.1-1.11.37.121.jar` closes the last open question behind the §5 loot-pressure contract: **Lootr copies the *curated*, post-GLM loot, not the mod's raw table.** Evidence from `javap -c` on `DefaultLootFiller.fillInventory`: the table is fetched via `MinecraftServer.reloadableRegistries().getLootTable(ResourceKey)` (the 1.21.1 rename of `getLootData().getLootTable()` — the datapack-merged reloadable registry, not a cached raw table), then rolled through the standard `LootTable.fill(Container, LootParams, long)`. NeoForge patches vanilla `LootTable#getRandomItems(LootContext)` (reached from `fill`) to call `CommonHooks.modifyLoot(ResourceLocation, ObjectArrayList, LootContext)` (confirmed in `neoforge-21.1.235-universal.jar`), which fires every registered GLM — so the §10.2 firewall runs on each per-player copy. Operational conclusion for §5.2 #4: the per-player multiplier applies to *capped* loot (N copies of the post-firewall result, zero rare-fish/prestige leak per copy); the "economy-safe at N copies" sizing governs only the currency/food quantity caps (§5.2 #2–#3), while the rare-ingredient firewall (§5.2 #1) is a hard exclusion holding at any N. Caveat: depends on the §10.2 tag-only GLM (no `loot_table_id` condition) so it matches Lootr's fill like any other table. No Lootr-specific handling needed. STRUCTURES_SPEC §10 open-question #3 → resolved, new §10.3 section added. CONFIRMED. Queued in MERGE-QUEUE. Next: firewall modifier lane (Java, §10.2) + §10.5 Alex's Caves loot audit (after its Lane 02/10 boot gate).
> 2026-07-12: Lane 05 Structures & Loot — loot-modifier mechanism resolved (`lane-05-loot-modifier-spike`, --docs-only + tag JSON). STRUCTURES_SPEC §10.2 open question closed: the rare-ingredient firewall (§5.2 #1) is **one tag-driven global loot modifier** matching the aggregate tag `#newhaven:loot_firewall` with no `loot_table_id` condition (runs against every table — vanilla/structure/archaeology/crate/future mod), not per-table overrides (rejected: O(tables), silently leaks on mod churn). Spike-confirmed the cost: NeoForge 1.21.1 ships only `neoforge:add_table` as a built-in datapack GLM and **no** datapack-only removal — every GLM `type` needs a registered Java codec ([NeoForge GLM docs](https://docs.neoforged.net/docs/1.21.1/resources/server/loottables/glm/)); chose an in-house ~40-line `LootFirewallModifier` in `foodeffects` (no new dep) over the third-party Loot Table Modifier mod. Committed the tag scope now as `datapacks/newhaven-loot-firewall-v1/`: `loot_firewall` nests `rare_fish` (11 named chef/signature fish), `trophy_fish` (muskellunge, arapaima), `prestige_ingredient` (Meadow cheese wheel + Vinery red/apple/cherry wine — registered as blocks but tag cleanly). Fish sets complete (the launch-critical leak vector); prestige-wine breadth (~30 reserve wines) left to the modifier lane. Deferred to that follow-on: the modifier class/codec + `global_loot_modifiers.json` + live strip-smoke. §5.2 #1 and the §7 mechanism table cross-referenced. JSON-parse validated. Queued in MERGE-QUEUE. Next: the firewall modifier lane (Java) + §10.3 Lootr×caps verify + §10.5 Alex's Caves loot audit.
> 2026-07-12: Lane 03 Cooking & Seasons — §4.2/§4.3 effect-map datapack landed (`lane-03-food-effects-datapack`, dfbfe19). `foodeffects/food_effects.json` live with 11 entries; food-effects mod (c6370fa) + datapack (dfbfe19) complete. Next: §6.5 SS biome mapping (blocked on Lane 01 final seed) + §11.4 crate mechanic (captain decision on implementation approach).
> 2026-07-12: Lane 03 Cooking & Seasons — §4 signature-dish effect map filled (`lane-03-food-effects-datapack`, data-only). `foodeffects`' `food_effects.json` goes from `[]` to the 11-entry TABLE_SPEC §4.2/§4.3 launch map, every dish mapped to an existing item (no invented IDs): Deep Seafood Platter→`oceansdelight:kelp_encrusted_cod`, Sailor's Mess→`oceansdelight:cooked_stuffed_cod`, Miner's Fry-Up→`farmersdelight:mushroom_rice`, Wetland Pepperpot→`farmersdelight:fish_stew`, Reef Platter→`oceansdelight:fugu_roll`, Hearthfire Stew→`farmersdelight:baked_cod_stew` (winter-gated), Forager's Board→`farmersdelight:sweet_berry_cheesecake_slice` (summer+autumn via duplicated `season_only` effects), Vintner's Reserve→`vinery:red_wine`, Work Brew→`beachparty:cocoa_cocktail`, Trophy Dish→`oceansdelight:cabbage_wrapped_elder_guardian`, Feast Spread→`farmersdelight:stuffed_pumpkin`. Key decision: "Saturation-lock" rows use a high `saturation` component override (medium 10.0 / long 14.0 absolute — the JSON value writes straight into `FoodProperties`, brief's "modifier" reading is off) instead of the `minecraft:saturation` effect, whose per-tick hunger restore would be an infinite-food faucet at any band duration. Drinks carry effects only (no food component on placeable bottle items) — Vintner's Reserve drops its sat-lock half, escalated. Mapping table in `foodeffects/STATUS.md`; 4 ambiguous mappings + a live drink-consume test card in NEEDS-CAPTAIN.md (none blocking). JSON-parse validated. Queued in MERGE-QUEUE. Next: §5.1 demand-engine stock wiring + recipe-side ingredient gates; captain rule on the Sailor's Mess/Trophy/Feast vehicle picks.
> 2026-07-12: Lane 03 Cooking & Seasons — §6.2 crop-death datapack built + queued (`lane-03-crop-death-datapack`). `datapacks/newhaven-crops-v1/` appends launch-set seasonal crops to `sereneseasons:unbreakable_infertile_crops` (hibernate-not-die) via a `"replace": false` block-tag override. Jar-verified findings: FD 1.3.2 ships its own SS integration but protects **only `farmersdelight:onions`** — rice/tomato/cabbage sit in FD's SS seasonal tags yet die out of season, so the datapack adds `rice`, `rice_panicles`, `onions` (redundant), `tomatoes`, `budding_tomatoes`, `tomatoes_on_rope`, `cabbages`; SS base tag omits vanilla `wheat`/`potatoes`/`carrots`/`beetroots` (also die) so all four are added; Vinery 1.5.3 ships no SS integration so the 8 biome-varietal `vinery:*_grape_bush*` blocks are added as a protective no-op (harmless until §6.5 season-mapping tags them). Cherry (a tree; `minecraft:cherry_sapling` already in SS base) and Meadow (no crop block — its forage is vanilla sweet_berries/honey) intentionally excluded; both flagged in NEEDS-CAPTAIN.md. Path matches the SS jar's 1.21 singular `tags/block/` (brief wrote `blocks/`). JSON-parse validated. Queued in MERGE-QUEUE (tracked JSON diff, not --docs-only). Next: §6.5 Still Life biome→SS season mapping + food-effects mod (both separate lanes); captain live-confirm the Vinery-grape/cherry rulings.
> 2026-07-12: Lane 02 Fishing & Oceans — authored the full catch matrix (`lane-02-catch-matrix`, --docs-only). SEA_SPEC §4.6 fills all 45 `WaterClass × ClimateBand` cells with concrete Food/Junk/Treasure/Crate pools and a `very-low → highest` crate-weight scale (deep+structure_near highest, lake very-low); non-occurring combos (frozen reef, frozen wetland) marked degenerate and folded to the nearest real cell instead of forced. §4.7 is the fish-outlier fix list — saltwater/freshwater never mix, tropical fish `warm`+ only, cold-water fish `cold`/`frozen` only, shroomas mushroom-fields-only, plus the literal no-plains-lake-pufferfish rule — implemented via `aquaculture:biome_tag_check` include/exclude in the §11.1 fish-table override. Species sourced from `sea/catalog` (33 fish); RECIPE_BOOK fish rows untouched (Lane 03 boundary). Status advanced Planning → Authored (docs). Queued in MERGE-QUEUE. Next: §11.1 first-smoke loot-datapack pass + §11.2 biome→cell mapping.
> 2026-07-12: Lane 02 Fishing & Oceans — biome→cell mapping resolved (`lane-02-biome-cell-mapping`, --docs-only). SEA_SPEC §11.2 replaced from open-question stub to a resolved section: decision is an **explicit biome-ID mapping table** (not biome tags), because Still Life's ~106 non-standard biome IDs don't reliably carry vanilla/common climate/ocean tags a tag-only resolver needs. Authored a complete `biome_id | WaterClass | ClimateBand` table for all 109 biomes in the locked seed scan (seed 424015194276, 40k; `seed-test/climate-424/424015194276.json` `possible_biomes`), sorted alphabetically, `minecraft:` first then `still_life:`. WaterClass by dominant water body (deep_ocean→deep, shallow_ocean/beach→coast, river→river, wetlands/marsh/swamp/bog/fen/mire/mangrove/flooded→wetland, caves→cave, all other land→lake); ClimateBand by Still Life climate intent. Notes cover the cave-biome band convention (10 cave biomes, band by cave character so every populated `cave · band` §4.6 cell has a source) and that `reef`/`open_ocean`/`exotic` are reached outside this table (reef via `c:is_warm_ocean` on vanilla oceans per §11.1). §11.3 SS band shift + §11.4 crate mechanic left as stubs (separate spikes). Distribution: 57 lake / 14 coast / 13 wetland / 10 river / 10 cave / 5 deep; 29 warm / 27 temperate / 26 cold / 14 tropical / 13 frozen. Queued in MERGE-QUEUE. Next: **captain** client fishing verification (§11.1) + §11.4 crate-item mechanic.
> 2026-07-12: Lane 02 Fishing & Oceans — v1 loot-datapack smoke authored + boot-verified (`lane-02-loot-datapack-smoke`). `datapacks/newhaven-fishing-v1/` overrides `aquaculture:gameplay/fishing/fish` (red_grouper + jellyfish excluded from `c:is_cold` per §4.7) and empties `neptunium` (§5.1 Neptune swap). Booted Aquaculture-2.7.21-only via `server/compose.aquaculture-smoke.yml` (MC 1.21.1 / NeoForge 21.1.235, ports 26200/26210): reached `Done (2.619s)`, zero ModLoadingException, RCON `datapack list` shows `file/newhaven-fishing-v1` enabled, clean live `reload`. Proves the override surface (SEA_SPEC §11.1 first smoke). Two fixes vs the brief: real table path is `loot_table/` (singular, MC 1.21 rename — plural would silently no-op), and the clownfish/lionfish targets are Upgrade Aquatic (absent from Aquaculture), so restricted the real §4.7 warm-ocean fish instead. Queued in MERGE-QUEUE with a JSON-validation verify (diff isn't .md-only, so `--docs-only` is refused by lane-land's floor). Next: **captain** client fishing verification (test card in `notes/loot-datapack-smoke-2026-07-12.md`) + §11.2 biome→cell mapping.
> 2026-07-12: Lane 03 Cooking & Seasons — food-component spike resolved (`lane-03-food-component-spike`, --docs-only). TABLE_SPEC §11 items 1–3 now resolved: (1) SS 10.1.0.3 crop death is tag-controlled — `sereneseasons:unbreakable_infertile_crops` prevents death (hibernate-not-die); all FD/Let's Do crops should be added here via datapack tag override; no Java needed, unblocks §6.2. (2) MC 1.21.1 has no datapack item-component patches (1.21.4+); food effects need a thin custom mod following the Tempo pattern — attaches/replaces `minecraft:food` at startup from JSON config, season-conditional via `SeasonHelper.getSeasonState(level)` on eat event; this unblocks §4. (3) SS season exposure is Java-only (`SeasonHelper` API); announcement datapack uses `season_sensor` block output; shared with SEA_SPEC §11.3 (both resolved). Next: datapack build for §4 effects (gated on food-effects mod — new Lane 03 deliverable) + §6.2 crop-death tag datapack.
> 2026-07-12: Lane 03 Cooking & Seasons — authored the food economy from spec skeleton to launch-real (`lane-03-cooking`, --docs-only). TABLE_SPEC §4.2 is now the concrete ten-dish launch effect map (dish → effect+duration band @ level I → exact fish-role/item gate → season → buyer), §4.3 Feast Spread concrete, §5.1 the priced demand table Lane 06 consumes as stock, §7 the concrete greenhouse-free winter loop composed with §6. RECIPE_BOOK cooking sections filled: new Farming Gates (launch crop set + Serene Seasons seasonal availability), Vineyard & Drink Inputs (Work Brew = cocoa cocktail, no coffee/tea in the set), and Staple/Non-Fish/Signature matrices reframed as locked launch sets. Effect authority lives in TABLE_SPEC, prices in §5.1, recipe shape in RECIPE_BOOK — no divergent copies. Fish rows untouched (Lane 02). Queued in MERGE-QUEUE. Datapack build is the next step, gated on the §11.2 food-component spike.
> 2026-07-11: Lane 06 / Hearthfolk — final-sweep on `feat/hearthfolk-final-sweep`: cleared the pre-feel-pass leftovers. Butcher MarketWalk retargeted to the real `FISHING_SPOT` (Fisher fallback, NEEDS-CAPTAIN 2026-07-09 item 5 resolved); Herbalist glow-berry gather line (berrying cave vines, `CaveVines.BERRIES` regrowing mirror of the sweet-berry path, sold from `herbalist.json`, cross-arena bleed contained via `clearFloraInLeash`); Lumberjack DT boundary verified headless (mods co-load clean, `oak_sapling`/`_branch`/`oak_seed` ids bind) with the player-gated/visual fell trip escalated to NEEDS-EYES; `.lane-brief.md` gitignored. 106 JUnit + 90 GameTests green; multi-role coexistence smoke (Farmer+Butcher+Fisher, one village) RCON-verified. Queued in MERGE-QUEUE. After this, everything left on Hearthfolk is captain feel passes.
> 2026-07-10: Lane 01 — cut old Tectonic/Terralith/Terratonic launch guidance from active docs; final seed tuning now targets the Still Life + Lithosphere stack and `zz_new_haven_still_life_tuning` overlay only.
> 2026-07-05: Marked Worldgen & Seed as background-running and moved active focus to Fishing & Oceans.
> 2026-07-06: Updated Worldgen & Seed to use lightweight Phase 1 map previews before BlueMap finalists.
> 2026-07-06: Hunt live (4 warm slots + watcher + gallery on :8109); added scripts/hunt-ctl.sh control wrapper. 2 seeds kept so far; review is the bottleneck.
> 2026-07-06: Lane 03 Cooking & Seasons — resolved winter as harsh (frost-kill, no greenhouse), kept Vinery, set default season length, adopted last-day-of-winter launch timing; moved Hearth & Timber to Lane 07.
> 2026-07-06: Lane 02 Fishing & Oceans — captured the sea dynamic in SEA_SPEC.md (five layers + a generative biome-by-biome catch matrix); resolved minigame cut, ships day-one, Neptune swap, Scuba deferred (conduit bridge).
> 2026-07-06: Lane 02 — leaning-locked base engine to ultra-customized Aquaculture + a clutch ring (§3.5); added the rod/tackle-as-expression system (§5.3) and the inventory catch-sink doctrine (§5.4) to SEA_SPEC.
> 2026-07-06: Lane 02 — set up the `sea/` workspace (mirrors `table/`): water-mod jars + a basic item catalog (5 mods, 579 entries) via `sea/scripts/scrape_items.py`. First finding: the best-in-slot "Neptune" set is Aquaculture Neptunium, not an Upgrade Aquatic item — verify before authoring the loot swap.
> 2026-07-06: Lane 03 Cooking & Seasons — captured the food economy in TABLE_SPEC.md (three tiers + a generative signature-dish effect map + demand engine); resolved the cook as an emergent role, signature buff-food as a core pillar, and the harsh-winter/launch-timing/season config. Lane section slimmed to an operating summary pointing at the spec.
> 2026-07-06: Opened Lane 11 Survival Pressure for SURVIVAL_SPEC.md ideas: stamina, respawn, regrowth/charcoal, muskets, gliders, enchanting/archeology, and combat feel.
> 2026-07-06: Added LANES.md lane/container index and moved current focus to Lane 11 Survival Pressure.
> 2026-07-06: Reframed Epic Fight in Lane 11 as a curated opt-in fight-mode experiment with strict cozy guardrails.
> 2026-07-06: Clarified Dynamic Trees as Lane 11's living-world foundation; Natural Regrowth is only a narrow complement if it plays cleanly with the DT stack.
> 2026-07-06: Added day length / Better Days as a Lane 11 survival pacing lever while Lane 03 keeps season-compatibility ownership.
> 2026-07-06: Added RECIPE_BOOK.md as the shared recipe assembly point: fish roles, farming gates, vineyards/drinks, staple meals, chef-special gates, and final recipe-book integrations.
> 2026-07-12: Lane 05 Structures & Loot — authored STRUCTURES_SPEC.md (mirrors SEA_SPEC/TABLE_SPEC): the three-tier spacing model (settlement landmark / ocean voyage / dungeon-default) and the concrete loot-pressure contract Lane 05 owns for 02/03/06/11 — the rare-ingredient firewall (`#newhaven:rare_fish`/chef fish/prestige inputs excluded from all structure/archaeology/crate loot), currency/food caps, and the Lootr per-player-multiplier accounting. Keep/cut/defer resolved with evidence (YUNG suite replaces-vanilla → default spacing; Tidal Towns/Ribbits/additive RS → landmark spacing; Sweety's Archaeology conditional-keep on decor/lore-only loot). Escalated to §9 NEEDS-CAPTAIN: settlement spacing final lock (needs flyaround), ocean-structure numbers (chain to Small Ships travel-feel + Cartographer locate re-measure), Sweety's final keep/cut. Docs-only. Flags the Cartographer locate-cost re-measure (Hearthfolk §5.5 / NEEDS-CAPTAIN #2) once §4.2 numbers land.
> 2026-07-12: Lane 04 Create Infrastructure — dedicated-server addon compatibility pass PASSED. Booted the Keep-tier Create trim (Create 6.0.10 + Slice & Dice + Steam 'n' Rails port + Copycats+ + Create Deco + Interiors + Connected + Power Loader) inside the confirmed-core 105-jar set minus the four deferred addons (Railways Navigator, Central Kitchen, Dragons Plus, DragonLib), via throwaway `server/compose.create-smoke.yml` (ports 26220/26230). Reached `Done (17.366s)!`, RCON responsive, `create:dynamic_data` + `railways:phantom_track_override` data packs registered, zero ModLoadingException, all four deferred confirmed absent. 301 ERROR lines all characterized benign (292 cross-mod compat loot tables for absent mods, 4 client-class dist guards, 1 createdeco:placard + 1 fairylights bad recipe, tag/datamap noise). Note: `notes/create-smoke-2026-07-12.md`. Open: Steam 'n' Rails live train-route gate still untested (boot-only); createdeco:placard recipe drop + Power Loader policy + Create config dump escalated to captain.
> 2026-07-06: Doc-sync pass — Better Days references updated to the decided 25/10 day (SURVIVAL_SPEC §5.1) in Lane 03; Let's Do Structures added to Lane 05 scope; modlist.md synced with lane 02/03/06/11 decisions.
> 2026-07-06: Lane 01 — rebuilt Phase 1 seed scoring to border-scale (playable 15k ring, voyage-band islands, natural border); reranked the live gallery in place and raised the keeper bar to 88.
> 2026-07-07: Lane 06 / Hearthfolk — fired the overnight Farmer brief on `feat/hearthfolk-farmer`: buy-offers (treasury-funded emerald faucet, §3.4/§4.1.1), the WORK deposit beat (FarmPlan-driven, hibernation-gated, §4.1.2), and §4.1 acceptance automation (farmer death, cure round-trip, wake reconcile). Smoke 21/21, 38 JUnit, GameTests compile-clean. Remaining: visual theater (real-client pass) and the live on-wake reconcile trigger, blocked on the unbuilt §3.5 environment survey — the next Farmer subsystem.
> 2026-07-11: Lane 06 / Hearthfolk — Season-override machinery built on `feat/hearthfolk-season-override` (NEEDS-CAPTAIN 2026-07-10 flag, item 1): per-role `data/hearthfolk/season_overrides/<role>.json` (`idle_bands` + `work_mult_percent`), pure codec with log-and-skip validation, datapack-reload lifecycle, `SeasonOverrides` read point. Fisher winter bands, Butcher cook mult, and Herbalist spring brew mult lifted from constants into shipped data at parity (`SeasonOverrideParityTest` sweeps the full matrix against the deleted constants). Lumberjack/Shepherd seasonal logic stays in plan code by design (action ordering / cooldown halving). Full JUnit + 78 GameTests green. Queued in MERGE-QUEUE.
> 2026-07-11: Lane 06 / Hearthfolk — Brain authority built on `feat/hearthfolk-brain-authority` (residents design §Lane C, last of the day-one residents arc): roled villagers run OUR day via the first-class Brain API (no mixin) — a per-role registered `Schedule` + `hearthfolk:day` activity package installed on `villager.getBrain()`, so vanilla WORK/IDLE never activate and their wander/socialize can't preempt a beat; `PanicHomeward` overrides `Activity.PANIC` at priority 0 and owns the walk target, running the resident home along bed→bell→village-center instead of vanilla's sprint into the sea. Applied on install/cure/census-heal/respawn/awake-sweep. 8 new GameTests (`BrainAuthorityGameTests`) + `RoleScheduleTest`; full gate green, ran 6× no flake. Root-caused the panic flakiness to vanilla CORE `ResetProfession` stripping profession+brain when a novice villager lacks a JOB_SITE — production residents always hold a census-claimed job site, so the tests now claim one and refreshBrain after a programmatic profession change (matching the census/heal path); documented the unwatched-job-site-destroyed bound in STATUS. Queued in MERGE-QUEUE.
> 2026-07-11: Lane 06 / Hearthfolk — stock-unify on `feat/hearthfolk-stock-unify`: Butcher (last in-code holdout) cut over to `stock_tables/butcher.json` via `StockTables`; `ButcherStock`/`ButcherBuy` deleted with row-for-row parity pinned by test; stock-table authoring tripwires added (role/filename mismatch, unknown role, duplicate rows). 171 JUnit + 74 GameTests green; :25900 smoke (buy faucet → cook → dish sells, all from data). No-smoker ambient fallback verified un-wireable as specced (JobSiteBeat anchors on the same missing JOB_SITE memory) — NEEDS-CAPTAIN Butcher 4. Queued in MERGE-QUEUE.
> 2026-07-11: Lane 06 / Hearthfolk — Cartographer built on `feat/hearthfolk-cartographer` (§5.5, sea charts): data-driven chart targets (shipwrecks/ocean-ruins/monuments, price + distance tier) resolve through the vanilla exploration-map chain to real decorated maps; per-village cache memoizes the built chart stack and the driver pre-warms one target per sample, so the measured ~1 s cold build (vanilla spacing) never lands on trade-screen open and warm interacts cost ~0; SurveyIdle morning beat + cartography-table ambient row. 179 JUnit + 81 GameTests green; live on :25900 all three charts resolve on a fresh world. Queued in MERGE-QUEUE; chart-price feel pass + Lane 05 spacing re-measure in NEEDS-CAPTAIN.
> 2026-07-11: Lane 06 / Hearthfolk — Home pairing built on `feat/hearthfolk-home-pairing` (residents design §5, Lane B of the day-one residents arc): nightly bed↔job reconciliation — pure `BedPairing` (deterministic, 4-block anti-thrash threshold, sweeps to a fixed point, bell-POI tiebreak) applied census-adjacent via `BedPairingPass` over HAS_SPACE home POIs (ambient claims never evicted; destroyed bed = bedless; roster + brain + POI tickets move together). 11 new JUnit + 5 new GameTests (78 total green); :25900 kill-the-bed smoke green (re-pair out, re-pair back, fixed point, census-stable, respawn at paired bed). Mean bed→job distance logged per village. Queued in MERGE-QUEUE. Next in arc: Lane C brain authority.
> 2026-07-11: Lane 06 / Hearthfolk — Residents built on `feat/hearthfolk-residents` (residents design §1–§4, Lane A of the day-one residents arc): persistent roster in Village SavedData, live death marking, dawn/wake census (heal / respawn-at-bed / wait-on-cure / stolen-villager release / stale-generation strip), appearance carry-over, village-overlap identity safety, FOLLOW_RANGE 96. 167 JUnit + 73 GameTests green; :25900 kill→respawn and release-at-600-blocks smokes green; live smoke caught a refreshBrain profession-flicker bug the single-tick GameTests can't see (fixed). Queued in MERGE-QUEUE. Next in arc: Lane B home pairing, Lane C brain authority.
> 2026-07-10: Lane 06 / Hearthfolk — Butcher built on `feat/hearthfolk-butcher` (§5.1): stores-consuming conversion (`dishYield = min(rawAvailable, cookCap × seasonMult)`, conserving 1:1, both fidelities same closed form), headline raw-meat-and-fish buy faucet via the Farmer's buy machinery, 6 verified mid-tier FD dishes, hearth/market/display beats with environment-contract fallbacks. 75 JUnit + 28 GameTests green; live-verified on :25900 (sell 32 raw over real trades → budget stops at exactly 8 → cook day → dish offers). In-code stock tables port to data files when feat/hearthfolk-stock-data lands.
> 2026-07-07: Lane 07 — deep-dive animal-mob spike: Naturalist (curated keep, savanna set disabled), Animal Feeding Trough (keep), Meadow confirmed as Lane 03. Cut list corrected (Re:Animal and Cattlestrophic both have NeoForge 1.21.1 builds — spike compat claims wrong; design-cut reasons stand). Sleep-at-dusk side-track defined.
> 2026-07-07: Lane 09 client/server split spike — recorded a provisional side matrix, GTX 1070-class baseline, and the live-test gates Lane 10 still needs before packaging is locked.
> 2026-07-07: Lane 09 follow-up — expanded the side matrix into packageable groups with evidence, modest-client risks, and Lane 10 notes.
> 2026-07-07: Lane 04 — established the `create/` catalog workspace (11 in-pack jars, 2517 items + 5286 recipes, sync/--check freshness); grounded the §04 scope table in actual pack versions (Create 6.0.10, Navigator beta, Dragons Plus = Central Kitchen dep); verified Bells & Whistles v0.4.7 is Create-6/NeoForge-1.21.1 ready and recommended adding it. Next: full §04 trim/config evaluation.
> 2026-07-07: Lane 04 compatibility spike — recommended the settlement-safe trim: keep base Create, Slice & Dice, Steam 'n' Rails, Copycats+, Create Deco, Interiors, Connected, and Bells & Whistles; defer Railways Navigator and the Central Kitchen/Dragons Plus chain pending live smoke; keep Power Loader admin-gated or recipe-disabled until tick-budget testing.
> 2026-07-07: Lane 04 evidence pass — added the addon risk matrix and launch smoke escalations; official Steam 'n' Rails still lacks a 1.21.1 line, so the pack's unofficial NeoForge port remains the train-route boot-test gate.

Loose launch lanes. Nothing is locked until its lane says **Locked**. `modlist.md` remains the planning index; this file is the operating board.

Use this to hand work to agents without losing the pack's shape. Read top-down for the whole state, then drill into the active lane.

## Status Board

| Lane | Status | Current Question | Next Output |
|------|--------|------------------|-------------|
| 01 Worldgen & Seed | Phase 2 done | locked: seed 424015194276, iter-1707 climate + 2.2× islands (feat/climate-tuner) | pregen 40k at spawn -15811/-2055 + BlueMap |
| 02 Fishing & Oceans | Built (data) | captain client fishing verification (§11.1 feel pass on live server) | catch wrapper V1 (e6acd76) + fishing-v1-datapack (36c377b) landed 2026-07-13; catch wrapper V2 §11.3 SS band shift landed d04ae45 (2026-07-17, 59/59 JUnit) — next: captain client feel pass, then biome-cell loot datapack (§4.6 full 45-cell implementation) |
| 03 Cooking & Seasons | Built (data) | captain feel pass on seasons in live world | food-effects mod (c6370fa) + §4.2/§4.3 effect-map datapack (dfbfe19) + §5.1 demand stock (d3b05e4) + §5.2 recipe gates (017b65b) + §6.5 season-mapping datapack (newhaven-seasons-v1, 2026-07-16, queued) landed; Let's Do cooking mods dep chain verified 2026-07-15 (all KEEP on Architectury) |
| 04 Create Infrastructure | Testing | boot gate PASSED (trim co-loads, Done 17.4s, no ModLoadingException); open: live train route, createdeco:placard drop, Power Loader policy, config dump | live train-route pass + captain calls on the 4 open items (`notes/create-smoke-2026-07-12.md`) |
| 05 Structures & Loot | Planning | ocean-structure spacing numbers (STRUCTURES_SPEC §9.2) | spacing config pass + firewall modifier lane (§10.2 resolved); §10.3 resolved (Lootr copies curated post-GLM loot); §10.5 resolved 2026-07-13 (Alex's Caves audit — firewall-clean, density §4.3 mod-default; currency-cap override shipped 2026-07-13, `lane-05-alexcaves-currency-override`); §10.6 RS netherite/debris overrides shipped 2026-07-16 (`lane-05-rs-loot-override`; diamond/emerald RS tables deferred → NEEDS-CAPTAIN) |
| 06 Multiplayer Economy | Authored (docs) | 3 captain calls in NEEDS-CAPTAIN (claim count, spawn-hub extent, Plasmo Voice UDP) | config defaults in [config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)" |
| 07 Building Atmosphere | Authored (docs) | captain: 3 HOLD calls (Particle Rain beta, C&C vs Naturalist, Trash Cans dep chain) + 3 CUT confirms (Eating Animation, Wearable Lanterns, Invisible Item Frames) | keep/hold/cut table in `notes/lane-07-decor-audit.md`; modlist.md version columns filled |
| 08 Quests Onboarding | Built (data) | FTBQuests first-load verify (captain) | item ID audit complete 2026-07-15: `create:steel_ingot` → `railways:steel_ingot` (×2 engineering.snbt), `#newhaven:chef_fish` → `#newhaven:rare_fish` (fishing.snbt); remaining IDs namespace-checked — all valid in-pack |
| 09 Client Performance | Authored (docs) | Side column complete in modlist.md; Lane 10 can package | settings profile |
| 10 Server Packaging | Authored (docs) | packwiz build + world creation (Lane 01 seed required) | `INSTALL.md` — reproducible install + launch checklist (lane-10-pack-checklist, 2026-07-14) |
| 11 Survival Pressure | Testing | which candidates survive a cozy-gate feel pass | captain play-pass against SURVIVAL_SPEC §6 test cards |

## Current Focus

Active lane: **11 Survival Pressure**

01 Worldgen & Seed Phase 2 is finalized (seed 424015194276, iter-1707 climate + 2.2× islands, applied via `scripts/apply-final-worldgen.py`); the optimizer is stopped. Next seed work is the 40k pregen + BlueMap at spawn -15811/-2055. Do not move scanner, compose, overlay, cache, or seed-test paths.

Do not switch lanes unless the active lane is blocked, a decision is needed from another lane, or launch order changes.

## Next Three Moves

1. Captain feel-pass on Survival Pressure: run the SURVIVAL_SPEC §6 test cards
   (Natural Charcoal → Sweety's Archaeology → Epic Fight; Gliders blocked on Lane 04)
   and resolve each into keep / cut / defer.
2. Fishing & Oceans §11.1 first-smoke loot-datapack pass is done and boot-verified
   (`datapacks/newhaven-fishing-v1/` overrides fish + neptunium; booted Aquaculture-only,
   reached Done, datapack enabled). Next is the **captain** real-client fishing verification
   (test card in `notes/loot-datapack-smoke-2026-07-12.md` — override wins in warm vs cold
   water, vanilla fishing intact, Neptunium gone), then resolving §11.2 biome→cell mapping
   so the full grid can be applied.
3. Return to Worldgen & Seed for BlueMap approval, spawn choice, and pregen plan when the side process finishes.

## Status Words

Planning: deciding what belongs.

Testing: trying mods/config in-game.

Blocked: needs port, version, crash fix, or decision.

Ready: good enough for launch.

Locked: do not change unless something breaks.

Deferred: post-launch or optional.

Cut: intentionally removed.

## 01 Worldgen & Seed

Status: Testing

Goal: Pick the world the server will actually live in: coherent terrain, big oceans, sparse islands, and a home-port spawn chosen on purpose.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Terrain stack | Testing | **Launch path: Still Life + Lithosphere**. Old Tectonic/Terralith/Terratonic path is retired. |
| Tuning overlay | Testing | `server/datapacks/zz_new_haven_still_life_tuning` is the only active worldgen tuning layer for seed selection |
| Seed hunt | Testing | 4 warm slots live over `seeds-hunt.txt` (3000 seeds); drive with `scripts/hunt-ctl.sh` |
| Phase 1 maps | Testing | live gallery at http://localhost:8109; 40k-wide geo tiles into `preview-shots/worldgen-phase-1/live/` |
| Seed review | Testing | Phase-2 flow replaced hand-rating (keep/maybe/pass retired); legacy keeps (`-334218630934036477`, `618816946189`) both pass the gates |
| Phase 1 scoring | Testing | Border-scale v2 (ring=15k): connected ring sea, 2k-10k voyage-band islands, natural border, deep band, continental coasts (scripts/REVIEW-PIPELINE.md). Queue re-ranked in place; tiles carry v1/v2 scorer labels; overnight run at keeper bar 85 |
| Phase 2 gates + AI review | Testing | `scripts/phase2-filter.py` (p2v1): 8 vision gates over 437 keepers → 95-seed shortlist in `live/seed-reviews.json`; 30/95 AI-reviewed (geometry-only rating + 🌡⭐ climate star + dramatic player-facing text); top: `-5763804564142481` (90), `36355286185` (88), `89` (82); 65 to go |
| Taste tuning | Planned | `scripts/tune-taste.py`: gallery notes (`+`/`-`/🔬) → `--calibrate` (claude -p → archive/notes/seed-taste.md) and `--fit` (taste_score ranking); 0 signed labels so far — needs a browse session |
| BlueMap finalists | Planned | promote keepers with 🔬 (→ `seed-test/bluemap-queue.txt`); queue empty so far |
| Spawn / home port | Planned | chosen after seed, not assumed at origin |
| Pregen plan | Planned | Chunky radius and world border |

### Questions

- Which seed wins by map, not just score?
- Where is the home-port spawn?
- What radius is pregenned before launch?

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Origin is not spawn | Accepted | Spawn is placed post-seed on a good coast |
| Region-quality filter | Accepted | Matches the design better than origin-only filtering |
| Final seed | Open | Waiting for validation and map review |

### Config Needed

- Keep the final Still Life/Lithosphere overlay frozen before creating the real world.
- Record seed, spawn coordinates, world border, and pregen radius.

### Smoke Test

- Review low-detail Phase 1 maps.
- Confirm oceans, continents, and islands by eye before BlueMap.
- Preview finalists in BlueMap.
- Confirm spawn is a good home-port region.
- Confirm pregen completes without worldgen crashes.

### Quest Notes

- Spawn should support first-session fishing, cooking, sailing, and market orientation.

### Notes

- Do not move active scanner, compose, overlay, cache, or `seed-test/` paths while jobs are running.
- Do not spend more launch time on the retired Tectonic/Terralith/Terratonic stack unless the Still Life path hard-fails.
- Treat this lane as background-running until the seed process produces reviewable Phase 1 maps.
- Resume (2026-07-06, phase-2 session): hunt is STOPPED (1806/3000 scanned; resume with `scripts/hunt-ctl.sh start` — backpressure now drains via `phase2-filter.py` runs, since `queue-depth.py` counts phase2-gated tiles as reviewed). Gallery at http://localhost:8109 (start with `python3 scripts/gallery-server.py` if down); default view = 95-seed phase-2 shortlist, AI-best-first, dramatic reviews on 30. Next: (1) human browse + `+`/`-` notes and 🔬 marks, (2) `tune-taste.py --calibrate` once ~5 notes exist, (3) AI-review the remaining 65 (`phase2-filter.py --ai-manifest`; gallery filter "p2 pass, no AI yet"), (4) BlueMap the 🔬 queue — render worker still unbuilt. If phase-1 criteria change: bump `SCORER_VERSION`, `--rerank`, then rerun `phase2-filter.py`. Board leader: `-5763804564142481` (p1 98 / AI 90 / 🌡⭐). Runbook: scripts/REVIEW-PIPELINE.md §Phase 2.

## 02 Fishing & Oceans

Status: Authored (docs)

Goal: The day-one sea loop: fish, sail, dive, return with food and stories.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Aquaculture 2 | Base engine | Ultra-customized: catch matrix (§4), tackle system (§5.3), direct-cook; loot-box reveal replaced |
| Rod/tackle system | Planned | Loadout-as-expression — hook builds map to reward tiers (SEA_SPEC.md §5.3) |
| Fish of Thieves | Candidate | Collectible variants for catalog/show-off — verify 1.21.1 NeoForge build first |
| Aquaculture Delight | Candidate | Clutch: bridges Aquaculture fish → Farmer's Delight cooking |
| Stardew Fishing | Cut | Contradicts the vanilla-rhythm pillar; no mandatory minigame |
| Ocean's Delight | Planned | food bridge |
| Upgrade Aquatic | Planned | ocean content; Neptune's Armor removed from its loot (SEA_SPEC.md §5.1) |
| Unusual Fish Mod | Candidate | Feel-test only; biome-appropriate variety and vibe |
| Fishing Real | Candidate | Feel-test only; entities should enrich water, not imply empty lakes |
| Small Ships | Planned | Day-one sailing — cheap early recipe |
| YUNG's Better Ocean Monuments | Planned | structure pass; coordinate spacing with lane 05 |
| Alex's Caves | Planned | Hard boot gate — unofficial port must generate + boot clean or it's cut |
| Scuba Gear | Deferred | Post-launch upgrade; conduit/vanilla breathing bridges at launch |
| Dark Waters | Deferred | Storm-threat idea; revisit only once proven not to make the sea hostile |

### Questions

- ~~Does Aquaculture expose its catch tables to datapack loot injection?~~ **Resolved** (SEA_SPEC §11.1): `aquaculture:gameplay/fishing/{fish,junk,neptunium}` are datapack-editable and biome-aware via `aquaculture:biome_tag_check`; ship v1 as a datapack override, add a thin catch wrapper only for the full four-table `WaterClass × ClimateBand` roll.
- ~~How does a Still Life biome resolve to a `(WaterClass, ClimateBand)` cell — tags or an explicit map?~~ **Resolved** (SEA_SPEC §11.2): an explicit biome-ID mapping table (Still Life's non-standard IDs don't carry the tags a tag-only resolver needs); all 109 seed-scan biomes resolved to `(WaterClass, ClimateBand)`, with `reef`/`open_ocean`/`exotic` left on the tag/distance/place-rarity paths. Unblocks *applying* the §4.6 grid.
- Does Alex's Caves clear its boot gate on the dedicated server?

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Scuba Gear launch status | Deferred | Not launch-blocking; conduit/vanilla breathing bridges (SEA_SPEC.md §6) |
| Neptune's Armor handling | Swapped out | Loot datapack removes it → curated crates; Neptunium gear toned down (SEA_SPEC.md §5.1) |
| Ship availability | Day one | Cheap early Small Ships recipe |
| Fishing minigame | Cut | Contradicts vanilla-rhythm pillar |
| Rare-reward direction | Tiered, no best-in-slot | Useful + memorable + social crates (SEA_SPEC.md §5) |
| Base engine | Aquaculture, ultra-customized | Only it gives tackle + species roster; loot overridden by our layer (SEA_SPEC.md §3.5) |
| Rod/tackle system | In | Horizontal loadout expression, not a power ladder (SEA_SPEC.md §5.3) |
| Fish-pool gating | Biome/open-water only | Straightforward matrix: no custom real-lake detector unless puddle fishing becomes a real exploit |
| Fish roster curation | Role-based | 33 species stay, but weights/recipes separate staples, regional fish, chef fish, trophy specials, and weird fish |
| Ship role | Livable sea vessel | Boats make ocean distance useful: travel, deck fishing, social trips, modest cargo, exploration, and home-port rhythm; cannons are not launch-core |
| Boat travel pace | Locked | 5k-10k sea trips should feel like adventures people choose over Nether portals for discovery routes; open question — after real server time, ask players whether sea pace feels right (SEA_SPEC.md §11) |
| Ship recipe leads | Swap to rope | Default recipes need 4 leads for a first cog — accidental slime/trader gate; override sail + ship recipes to Farmer's Delight rope or string at assembly |
| Cannons | Keep, defanged | `shipGeneralCannonDestruction = 0`; optional Sea-of-Thieves-style fun, needs a real use or two (sea threats, naval games/events) to stay — never progression or ordinary-sea harassment |

### Config Needed

Full detail in [SEA_SPEC.md](../docs/specs/SEA_SPEC.md). Summary:

- Fish cook directly (drop fillet step); tone down Neptunium gear.
- Biome-by-biome catch matrix: **authored in full** — SEA_SPEC §4.6 fills all 45 `WaterClass × ClimateBand` cells with junk/treasure/crate pools + crate-weight tiers; §4.7 is the fish-outlier fix list (no plains-lake pufferfish/squid, shroomas mushroom-only, saltwater/freshwater never mix). Datapack build now consumes these tables via the §11.1 injection surface.
- Fish pools require plausible water-class biomes plus open-water checks; irrelevant puddles should mostly produce junk/algae/tiny catches, not full regional fish.
- Recipes should use broad fish tags for staples, with named rare fish reserved for chef specials, quest asks, and market-board demand.
- Small Ships recipe should be first-session reachable; favor sleep/storage/deck utility and sea-life texture over weapons or combat gates.
- Small Ships recipe override: replace lead costs in sail + ship recipes with Farmer's Delight rope or string (datapack/KubeJS at assembly).
- Small Ships cannon config: `shipGeneralCannonDestruction = 0`; keep cannon/cannon-ball recipes craftable, sanity-check damage against players/builds in the boot smoke.
- Small Ships speed target should support comfortable 5k-10k voyages: vanilla-plus, likely low/mid 30s km/h for ordinary ships and mid/high 30s km/h for the fastest long-voyage vessel after playtest.
- Neptune's Armor loot swap → curated crates.
- Scoped ocean threats (depth/monument/cave/night only); shallows stay safe.
- Conduit-as-bridge underwater progression wired into the ocean quest chapter.

### Smoke Test

- New player can fish within 5 minutes.
- Fish can become useful food without weird extra steps.
- Player can craft/use a ship early.
- Ocean trip produces something worth bringing home.
- Dedicated server boots with all ocean mods.

### Quest Notes

- First Cast
- Reel It In
- Set Sail
- Naval Cargo
- The Deep Catalog

### Notes

- v1 loot-datapack smoke done+boot-verified 2026-07-12: `datapacks/newhaven-fishing-v1/` overrides `aquaculture:gameplay/fishing/{fish,neptunium}` and loads on an Aquaculture-only server (`server/compose.aquaculture-smoke.yml`). Details + captain fishing test card in [notes/loot-datapack-smoke-2026-07-12.md](archive/notes/loot-datapack-smoke-2026-07-12.md). Table path is `loot_table/` singular (MC 1.21 rename).
- Design direction lives in [SEA_SPEC.md](../docs/specs/SEA_SPEC.md) (five layers + generative catch matrix). This lane section is the operating summary.
- Lane workspace: [archive/sea/](archive/sea/) — water-mod jars + scraped item catalog (`archive/sea/catalog/`), mirrors the cooking lane's `archive/table/`.
- The sea is the heart; ocean content should invite, not punish.
- Fishing v1 direction: vanilla-feeling catch rhythm, visible anticipation if feasible, biome-correct catches, useful rare jackpot crates, and no mandatory minigame.
- Fish roster direction: keep the current 33 species, but curate by role. Common staples stay stackable and broadly recipe-tagged; regional fish sell biome identity; named rare fish like tuna, halibut, arapaima, tambaqui, piranha, red grouper, lionfish, jellyfish, and shrooma variants become save-worthy chef specials.
- Ship direction: boats are small livable sea vessels, not naval-combat platforms. They should support fishing trips, island hopping, social voyages, modest hauling, and reasons to return to port.
- Boat pace direction: long sea adventures are good. Tune speeds so the ocean remains the preferred first-discovery route for coastal/island content instead of players defaulting to Nether portals for every long trip.
- Fishing Real entities are a feel-test candidate; visible fish should enrich water, not imply empty-looking lakes are unfishable.
- Threats are welcome by weather, depth, structures, caves, and expeditions; ordinary fishing and early sailing stay cozy by default.
- Post-launch collection direction: bucket catching, fish breeding, roe, aquariums, and living trophy displays.
- Inspiration to borrow, not necessarily port: Aquaculture's jackpot chests, Pescatore's fish shadows, Reel Fishing's biome tables/hooks, LocalizedFishingTables' regional loot, Angling's aquarium/breeding fantasy, Tactical Fishing's bucket-catching, Let Fish Love's roe loop, and Dark Waters' storm-event threat.

## 03 Cooking & Seasons

Status: Planning

Goal: Cooking turns the catch into comfort — and the cook into someone the server relies on. Seasons set rhythm, never a lock (winter is the one deliberate exception).

### Scope

| Item | State | Notes |
|------|-------|-------|
| Farmer's Delight | Planned | core cooking framework; Hearty tier + feast-table (TABLE_SPEC §3, §4.3) |
| Cooking for Blockheads | Planned | kitchen UX; the convenience that lets a cook supply the server |
| Ocean's Delight | Planned | sea-to-plate bridge (shared with Lane 02) |
| Let's Do: Beach Party | Keep | coastal foods and drinks (Work Brew, Sailor's Mess inputs); NeoForge 1.21.1 **2.1.4** verified 2026-07-15; Architectury API + Curios API (new dep), no do-api |
| Let's Do: Meadow | Keep | seasonal foraging foods (Forager's Board); NeoForge 1.21.1 **1.4.8** verified 2026-07-15; Architectury API, no do-api |
| Let's Do: Vinery | Keep | wine as feast/prestige good; enters the season + duplicate passes; NeoForge 1.21.1 **1.5.3** verified 2026-07-15; Architectury API, no do-api |
| Signature food layer | Built (data live) | effect map (TABLE_SPEC §4.2, 10 dishes + Feast Spread) is live in the `foodeffects` mod's `food_effects.json` — 11 entries mapped to real FD/OD/Meadow/Vinery/BeachParty items (mapping table in `foodeffects/STATUS.md`); demand engine (§5.1) + recipe-side gates still docs-only |
| Serene Seasons | Planned | season clock; runs winter hard on purpose |
| Better Days | Decided | 25-min day / 5-min night (`MINUTES` mode, SURVIVAL_SPEC §5.1, config.md); never its `SEASON` mode — that's the Serene Seasons conflict; `enableSleepFeature = false` |
| No Night Skip | Decided | authoritative unskippable night — sleep heals/sets spawn/clears phantoms, does not advance time |

### Questions

- Does the Serene Seasons config kill out-of-season crops natively, or does frost-kill need a small datapack? (TABLE_SPEC §11.1)
- What's the clean 1.21.1 surface for attaching effects to modded foods (food component vs KubeJS)? (§11.2 — gates the signature layer)
- ~~Which duplicate foods should be hidden, without collapsing the raw→cooked value gap? (§11.6)~~ **Audited 2026-07-16** (`notes/lane-03-duplicate-item-audit.md`): the cooking mods are additive — no duplicate food ingredients to hide. Real duplicate surface is decor/building/copycats/fish, routed to Lanes 04/07/02. Raw→cooked gap not at risk from item duplication.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Signature buff-food economy | Decided | Core cook-role pillar: food *does something*; top dishes gated on rare/seasonal ingredients so exotic catches get a buyer (TABLE_SPEC §4–§5). |
| The cook is an emergent role | Decided | Specialization falls out of the food economy — nobody is appointed; the food-side of "dissolve the Mayor into systems." |
| Winter is harsh: crops frost-kill, no greenhouse | Decided | Winter drives players back to the sea and is the demand engine for the cook. Frost-kill if cleanly configurable, hard pause as the launch-safe floor. |
| Winter fairness via launch timing | Decided | Launch on the last day of winter → a full farming year before the first winter, so frost-kill lands taught and telegraphed, not as a blindside. |
| Season length | Decided | Serene Seasons default sub-season duration (~24-day seasons, ~72 MC days to first winter). Generous runway; shorten after playtest. |
| Let's Do: Vinery | Keep | Coastal-vineyard flavor; wine is a feast/prestige good; joins season + duplicate passes. |
| Better Days season interaction | Decided | Ship the 25/5 day (`MINUTES` mode); keep the `SEASON` speed mode off — that override is the Serene Seasons conflict (config.md, SURVIVAL_SPEC §5.1). |
| Recipe cleanup level | Open | Keep JEI readable; the duplicate-food pass sets scope and must protect the raw→cooked value gap. |

### Config Needed

Full detail in [TABLE_SPEC.md](../docs/specs/TABLE_SPEC.md) (§6, §8). Summary:

- Signature-food datapack: buff-dish effect components + rare/seasonal-ingredient recipes (§4–§5); align the exotic gate with SEA_SPEC's rare cells via [RECIPE_BOOK.md](../docs/specs/RECIPE_BOOK.md).
- Serene Seasons crop severity: frost-kill (or hard pause as floor) + disable the Greenhouse Glass bypass; frost-kill datapack if no native toggle.
- Serene Seasons season-mapping pass for Still Life biomes (cross-refs Lane 01; finalize once the biome set is stable).
- Starting season = last day of winter at world creation (Lane 10 step — after Chunky pregen, before the whitelist).
- Keep default season length; Better Days at 25/5 `MINUTES` with `SEASON` mode off; `progress_season_while_offline = false`.
- Duplicate-food / JEI pass (FD + Let's Do incl. Vinery) that preserves the raw→cooked gap.

### Smoke Test

- Player can grow, cook, and store food in a normal first session, hand-cooking only (no Create).
- Cooking for Blockheads kitchen forms and serves recipes on a dedicated server.
- Fish → cooked meal works with no fillet/extra step (validates Lane 02 config).
- A signature dish grants its effect on eat, on the dedicated server; at least one is gated on a rare Aquaculture catch (validates the demand engine).
- Advance to winter: out-of-season crops frost-kill (or hard pause), no greenhouse bypass, and fishing still yields food.
- World starts on the last day of winter; spring arrives within the first day or two.
- Better Days day length is active while Serene Seasons still cycles (no override conflict).
- JEI is readable, and no raw ingredient rivals a cooked meal's value.
- Season state is queryable via command/scoreboard (for seasonal dishes + the announcement datapack).

### Quest Notes

- Break Ground → The Cooking Pot → Sea to Plate.
- Autumn Stores — the "prepare for winter" teacher; fires before the first winter.
- Winter Table — completable on fish + stored food alone; never requires out-of-season farming.
- Feast Spread → the Harvest Feast server quest (needs the whole supply chain at once).

### Notes

- Design direction lives in [TABLE_SPEC.md](../docs/specs/TABLE_SPEC.md) (three tiers + signature-dish effect map + demand engine + season config). This section is the operating summary.
- The cook is the second heart to the sea's first: the signature buff-food economy gives cooking purpose beyond hunger, and winter is what makes the cook in-demand.
- Winter runs hard on purpose, only vision-safe because the sea is always-open food — this HARDENS the Lane 02 requirement that winter fishing stays productive. If Lane 02 can't guarantee that, soften winter to a pause.
- Cross-lane flags: Lane 02 — [RECIPE_BOOK.md](../docs/specs/RECIPE_BOOK.md) is the shared recipe contract between the catch matrix, farming gates, and final dish book; Lane 06 — Hearthfolk stands are how the cook advertises demand; Lane 08 — seasonal quest arc + Harvest Feast; Lane 10 — set starting season after Chunky pregen, before the whitelist. Flags, not edits (world isn't built; Lane 01 still hunting the seed).
- Let's Do: Hearth & Timber is decor, not food — tracked under Lane 07 Building Atmosphere, dropped from this lane's scope.

## 04 Create Infrastructure

Status: Planning

Goal: Create serves the settlement. It is not the destination.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Create | In pack | 6.0.10 in `server/data/mods/` |
| Slice & Dice | In pack | 4.3.2; Farmer's Delight automation |
| Steam 'n' Rails | In pack | 0.2.1; huge (409 items / 617 blocks); verify stability before questing |
| Copycats+ | In pack | 3.0.4; biggest vibe win for hidden machinery |
| Create Deco | In pack | 2.1.3; 389 decor blocks, harbor / industrial palette |
| Bells & Whistles | Planned | NOT in pack; v0.4.7 NeoForge 1.21.1 / Create 6+ verified (Mar 2025, mature); recommended add for station detail |
| Create: Interiors | In pack | 0.6.1; matching furniture |
| Central Kitchen | In pack | 2.5.0; recipe/ponder bridge only — adds no items; requires Dragons Plus |
| Create: Dragons Plus | In pack | 1.11.2b; required dep of Central Kitchen, not lane scope on its own |
| Railways Navigator | In pack | beta-0.9.1-C6 — **beta jar**, stability watch item |
| Connected | In pack | 1.3.2; contraption QoL |
| Power Loader | In pack | 2.0.5; cap chunk-loading modestly — policy open |

### Launch Recommendation Matrix

| Mod / addon | Status recommendation | NeoForge 1.21.1 evidence | Dedicated-server risk | Client risk | Config / smoke-test needed |
|-------------|-----------------------|--------------------------|-----------------------|-------------|----------------------------|
| Create | Keep | Pack jar is `create-1.21.1-6.0.10`; Modrinth advertises NeoForge + 1.21.1 | Medium baseline tick cost from contraptions | Medium near large builds | Boot stack; dump generated Create configs; tune starter stress only after config exists |
| Slice & Dice | Keep | Modrinth project lists NeoForge + 1.21.1; pack jar 4.3.2 | Low/medium recipe-automation surface | Low | Verify one Farmer's Delight recipe through Create without replacing signature/manual cooking |
| Steam 'n' Rails | Keep, boot-gated | Official project does not list 1.21.1; pack uses unofficial `railways-0.2.1+neoforge-mc1.21.1` port | High until dedicated-server boot and train route pass | Medium/High asset/render and content volume | Build a two-station route with schedule; do not write quests that require it until green |
| Copycats+ | Keep | Modrinth project lists NeoForge + 1.21.1; pack jar 3.0.4 | Low | Low/medium extra block models | Verify copycat block placement and contraption movement in the boot smoke |
| Create Deco | Keep | Modrinth project lists NeoForge + 1.21.1; pack jar 2.1.3 | Low | Low/medium JEI/block-palette bulk | No special config; use as harbor/industrial palette |
| Create: Interiors | Keep | Modrinth project lists NeoForge + 1.21.1; pack jar 0.6.1 | Low | Low/medium decor model bulk | No special config; confirm recipes are visible and not progression-gated weirdly |
| Create: Connected | Keep | Modrinth project lists NeoForge + 1.21.1; pack jar 1.3.2 | Medium because it changes contraption building surfaces | Medium | Exercise fluid/vault/connectivity blocks in a small contraption during smoke |
| Bells & Whistles | Add if jar is supplied | Modrinth project lists NeoForge + 1.21.1; v0.4.7 is the planned jar | Low | Low/medium station-sign assets | Human drops jar, then `create/scripts/sync_mods.sh --check`; verify station signs/lamps in boot smoke |
| Railways Navigator | Defer | Modrinth project lists NeoForge + 1.21.1, but pack jar is `beta-0.9.1-C6`; upstream notes add DragonLib for 0.9+ | Medium/High optional beta dependency surface | Medium UI/screen risk | Leave out of launch unless the boot smoke proves trains need it and DragonLib dependency is explicit |
| Central Kitchen | Defer | Modrinth project lists NeoForge + 1.21.1; pack jar 2.5.0 | Medium recipe/ponder integration with the food economy | Low | Defer until Lane 03 confirms automation should cover cooking-pot recipes; if deferred, cut Dragons Plus too |
| Create: Dragons Plus | Defer with Central Kitchen | Modrinth project lists NeoForge + 1.21.1; pack jar 1.11.2b | Medium stray dependency if Central Kitchen is not shipping | Low/medium extra content | Keep only as Central Kitchen dependency; otherwise remove from launch trim |
| Power Loader | Keep admin-gated or recipe-disabled | Modrinth project lists NeoForge + 1.21.1; pack jar 2.0.5 | High: chunk loading is server tick budget, not client FPS | Low | Disable player crafting or admin-gate; test loaded-chunk cap under live TPS before public use |

### Questions

- Which addons truly support Create 6.x on NeoForge 1.21.1?
- Is Steam 'n' Rails stable enough for launch quests?
- Are chunk loaders allowed, capped, or admin-gated?
- Do small mills have enough stress for cozy builds?

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Create addon trim | Boot-verified 2026-07-12 | Keep the settlement-facing set (Create, Slice & Dice, Steam 'n' Rails, Copycats+, Create Deco, Interiors, Connected, Bells & Whistles). Defer Railways Navigator and Central Kitchen until a live boot proves they are worth their dependency/stability cost. The 8-addon Keep trim (Bells & Whistles jar pending) co-loaded to `Done (17.4s)` on a dedicated server with zero ModLoadingException; the four deferred addons stayed out cleanly. `notes/create-smoke-2026-07-12.md`. |
| Power Loader policy | Recommendation ready | Launch with admin-gated or recipe-disabled chunk loaders until live tick-budget testing proves a player-facing cap is safe. |
| Generator-output nudge | Blocked on live config dump | Small mills should suffice, but Create stress/output values live in Java and need a booted config dump to tune confidently. |
| Official Steam 'n' Rails 1.21.1 support | Boot cleared, route gate open | The official project metadata still tops out before 1.21.1; the in-pack unofficial NeoForge port **boots and co-loads cleanly** (2026-07-12 smoke, `railways:phantom_track_override` registered). Trains are a launch feature only after the remaining in-world route test — creation, schedule, movement, restart, reconnect. |

### Config Needed

- Create stress / generator pass.
- Power Loader player recipe disabled or admin-only until TPS/cap testing.
- Dedicated-server addon compatibility pass against the recommended trim.
- If Central Kitchen is deferred, remove Dragons Plus with it instead of shipping a stray dependency.
- If Railways Navigator is retained, add and document its DragonLib dependency before pack assembly.

### Smoke Test

- ✅ Dedicated server boots with Create stack. (2026-07-12: Keep trim → `Done (17.4s)`, no ModLoadingException — `notes/create-smoke-2026-07-12.md`.)
- Small waterwheel/windmill powers a useful starter build.
- Farmer's Delight automation works.
- A simple train route works between two points.
- Steam 'n' Rails unofficial port survives route creation, schedule, train movement, restart, and reconnect.
- Chunk loader behavior is understood before players use it.

### Quest Notes

- First Wheel
- Slice & Dice
- Laying Track
- The Network

### Notes

- Do not add energy/oil/weapon tech drift.
- Workspace: `create/` (catalog of 2517 items/blocks + 5286 recipes across the 11 in-pack jars; `create/scripts/sync_mods.sh --check` reports freshness). See `create/README.md`.
- Known gap: Create stress/capacity/speed values live in Java, not jar data — stress planning is heuristic until an in-game dump.
- Read-only compatibility findings: Steam 'n' Rails is the one big launch-core risk worth a real boot test; Railways Navigator's `beta-0.9.1-C6` jar is optional and its upstream docs say `0.9+` also needs DragonLib, which is not documented in the pack notes yet.
- Central Kitchen is Create-6/NeoForge-1.21.1 compatible upstream, but it is still an automation extra, not a launch pillar; if it stays deferred, cut Dragons Plus with it instead of carrying a stray dependency.
- Recommendation summary: settlement-safe launch set is Create, Slice & Dice, Steam 'n' Rails, Copycats+, Create Deco, Interiors, Connected, Bells & Whistles, and Power Loader only if admin-gated/recipe-disabled. Defer Railways Navigator and Central Kitchen/Dragons Plus unless the boot smoke proves they are both stable and needed.
- Resume (2026-07-07, catalog session): workspace + grounded scope table landed (`lane-04-create` @ 1dd6295). Catalog check first: `create/scripts/sync_mods.sh --check`. Next session = the full §04 evaluation, sequenced: (1) keep/cut/defer over the Scope table (Railways Navigator beta and Dragons Plus-without-Central-Kitchen are the cut candidates; Steam 'n' Rails size vs stability is the big call), (2) throwaway dedicated-server boot against the surviving set (compose side-track like `archive/compose.gooddog-test.yml`) — one boot covers the §04 smoke test, harvests Create's generated default configs for the stress/generator-nudge values (kills the Java-values gap), and log-checks the beta Navigator. Bells & Whistles: DECIDED add (2026-07-07) — human drops `bellsandwhistles-0.4.7-1.21.1.jar` into main-tree `server/data/mods/`, then uncomment `bellsandwhistles` in `create/modset.txt` + resync; do this before the trim pass so the set is evaluated once. Guardrail: cozy settlement infrastructure, not tech-grind.
- Resume (2026-07-12, boot-smoke session): the dedicated-server compatibility pass is GREEN (`lane-04-create-smoke`, compose `server/compose.create-smoke.yml`, ports 26220/26230). The 8-addon Keep trim inside the 105-jar core set reached `Done (17.4s)` with no ModLoadingException; the four deferred addons stayed out. Full evidence + ERROR characterization + captain list in `notes/create-smoke-2026-07-12.md`. **Next, in order:** (1) live in-world Steam 'n' Rails route test (creation → schedule → movement → restart → reconnect) — the last train gate; (2) captain calls on the 4 open items — createdeco:placard recipe drop (Keep-tier, uncraftable placard), Power Loader admin-gate/recipe-disable + live TPS cap, and harvesting Create's generated default configs (the throwaway boot writes them into gitignored `create-smoke/data`) for the stress/generator-nudge values that kill the Java-values gap; (3) re-run the smoke with Bells & Whistles once the jar lands.

## 05 Structures & Loot

Status: Built (spacing datapack — flyaround-adjust §9.1 pending captain)

Goal: Settlements are landmarks you find, not clutter you wade through.

Spec: [STRUCTURES_SPEC.md](../docs/specs/STRUCTURES_SPEC.md) — the three-tier spacing model (§4) and
the loot-pressure contract Lane 05 owns (§5). This section is the operating summary;
the spec holds the decisions and escalations.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Tidal Towns | Planned | ocean villages, tune down |
| Towns and Towers | Planned | variety, already near target |
| Villages & Pillages | Planned | village variants |
| Ribbits | Planned | swamp settlements, tune down |
| Repurposed Structures | Planned | variety / standalone extras pass |
| Let's Do Structures | **Blocked (captain: CUT/defer)** | Audited 2026-07-15 (STRUCTURES_SPEC §10.4): all 12 sets are **additive** standalone spawns → would take landmark-tier spacing, **but no NeoForge 1.21.1 build exists** (tops out at 1.7.2 / MC 1.20.1) → can't ship as-is; NEEDS-CAPTAIN CUT-or-defer |
| YUNG's suite | Planned | dungeon/structure replacements |
| Spelunkery | Planned | cave tools and depth feel |
| Friends & Foes | Planned | ambient/world content |
| Lootr | Planned | multiplayer loot fairness |

### Questions

- Ocean-structure spacing numbers (STRUCTURES_SPEC §9.2) — chain to Small Ships
  travel-feel + Cartographer locate re-measure.
- Settlement spacing final lock after the 3-5k flyaround (§9.1).
- Sweety's Archaeology keep/cut — **audited 2026-07-13, verdict DATAPACK-FIXABLE**
  (§9.3); captain call is keep-with-datapack vs cut.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Three-tier spacing model | Decided (STRUCTURES_SPEC §4) | Settlement landmark / ocean voyage / dungeon-default; variety full, frequency turned down |
| Settlement density starting target | Decided; final lock escalated | ~48-64 spacing (config.md); final number needs the flyaround (§9.1) |
| Ocean-structure spacing | Direction decided; numbers escalated | Widen; monuments rarest — exact numbers → §9.2 (Cartographer/Small Ships seam) |
| Loot-pressure contract | Decided (STRUCTURES_SPEC §5) | Rare-ingredient firewall + currency/food caps + Lootr per-player accounting |
| Repurposed Structures extras | Decided | Variants full; thin/disable redundant standalone extras in RS config |
| Sweety's Archaeology | Audited 2026-07-13 → DATAPACK-FIXABLE; captain call | Dig tables drop emeralds/diamond/ores/ingots/tools/armor/food (firewall trip) but all in the mod's own tables → clean same-path override. Keep-with-datapack recommended, CUT fallback (§9.3, `notes/lane-05-sweety-archaeology-audit.md`) |
| Alex's Caves | Audited 2026-07-13 → Keep, firewall-clean; override shipped | Boot gate CLEARED 2026-07-12; loot/density audit (STRUCTURES_SPEC §10.5, `notes/lane-05-alexscaves-audit.md`): zero firewall-tag/economy-mod leakage, so nothing FIREWALL-CAUGHT. Only non-SAFE = vanilla diamond/gold faucet in the mod's own `chests/licowitch_tower_secret.json` → **same-path override shipped 2026-07-13** (`lane-05-alexcaves-currency-override`) dropping diamond w39 + gold_ingot w30, §5.2 #2 breach closed. Minor secondary faucets (`underground_cabin`, barter tables) left for captain. Density §4.3 mod-default (all 14 sets underground/cave), no spacing entry |

### Config Needed

- Tidal Towns spacing pass.
- Ribbits spacing pass.
- Vanilla village spacing pass if retained.
- Repurposed Structures config pass.

### Smoke Test

- Fly or sail 3-5k blocks and count settlements.
- A few-thousand-block sail finds 1-2 towns, not 5-10.
- Lootr works in shared structures.
- Loot does not trivialize fishing, cooking, or shops.

### Quest Notes

- Monument Diver
- Into the Caves
- The Deep Charter

### Notes

- Variety is good; frequency is the danger.

## 06 Multiplayer Economy

Status: Authored (docs)

Goal: Neighbors, not rivals. Systems carry the server so no one has to be mayor.

Config defaults authored 2026-07-14 in [config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)"
— a mod | setting | value | rationale table covering claims, teams, shops, voice, and
spawn protection, ready to hand to Lane 10 (packaging). Three numbers escalated to
[NEEDS-CAPTAIN.md](NEEDS-CAPTAIN.md) §"Lane 06 Economy Config": exact per-player claim
count, spawn/hub server-claim extent, and Plasmo Voice UDP over Cloudflare-tunnel ingress.
Next milestone: captain rulings on the three escalations, then packaging.

### Scope

| Item | State | Notes |
|------|-------|-------|
| FTB Teams | Planned | teams and shared quest progress |
| Open Parties and Claims | Planned | land claiming |
| Player shops | Planned | Hearthfolk player-run stands (docs/specs/HEARTHFOLK_SPEC.md, v2) |
| Plasmo Voice | Planned | proximity voice |
| Lootr | Planned | per-player loot |
| Spawn protection | Planned | protect shared hub |
| Market square | Planned | standing gathering place |

### Questions

Resolved in [config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)" (numbers marked
→captain go to [NEEDS-CAPTAIN.md](NEEDS-CAPTAIN.md)):

- ~~What are the default claim limits?~~ → OPAC `maxPlayerClaims` 144 chunks/player (exact →captain), `maxPlayerClaimForceloads` 0, `partyOwnedClaims` true.
- ~~Are shops available day one?~~ → Yes; villager trade open day-one, no permission node. Player-run stands are deferred.
- ~~Is voice required, optional, or just included?~~ → Included, not required; client mod needed for a player to use it. UDP-over-Cloudflare-tunnel →captain.
- ~~What needs to be protected at spawn?~~ → The market/spawn hub, via an OPAC server claim (vanilla `spawn-protection = 0`); exact extent →captain.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Claim limits | Recommended (number → captain) | `maxPlayerClaims` 144 chunks/player, `maxPlayerClaimForceloads` 0 (Power Loader owns chunk-loading); exact per-player number escalated |
| Shop access | Resolved | Open day-one, no permission node — v1 trade is talking to the villager backed by village stores; player-run stands are deferred (Farmer's Market branch) and gate on OPAC claim + `ShopClaim` owner, not a shop node |
| Voice policy | Resolved (transport → captain) | Plasmo Voice included, not required; Side = Both (client mod needed to hear/speak); UDP-over-Cloudflare-tunnel escalated |
| Teams behavior | Resolved | FTB Teams formable day-one, shared quest progression on (default), invite-only parties |
| Spawn protection | Resolved (extent → captain) | Vanilla `spawn-protection = 0`; OPAC server claim over the hub replaces it; exact hub extent escalated (market square unbuilt) |

### Config Needed

Authored in [config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)":

- Claims defaults — OPAC `maxPlayerClaims` / `maxPlayerClaimForceloads` / `partyOwnedClaims` / server claim over hub.
- Teams behavior — FTB Teams day-one, shared quest progress, invite-only.
- Shop permissions — Hearthfolk villager trade open day-one; deferred stands gate on OPAC claim + `ShopClaim`.
- Spawn protection — vanilla `spawn-protection = 0`, OPAC server claim over the market hub.

### Smoke Test

- Two players can team, claim, trade, and loot separately.
- Claims show correctly on map integration.
- Shop blocks work without admin help.
- Voice works or fails gracefully.

### Quest Notes

- The Harvest Feast
- Iron Horse
- Market / shop intro if needed

### Notes

- The server should not depend on one organizer.

## 07 Building Atmosphere

Status: Authored (docs)

Changelog: 2026-07-15 — NeoForge 1.21.1 availability pass complete (`lane-07-decor-audit`, --docs-only). 21 `latest` rows filled in modlist.md; 3 CUT (Eating Animation Fabric-only, Wearable Lanterns no build, Invisible Item Frames no build); 3 HOLD (Particle Rain beta, Critters and Companions Naturalist-overlap, Trash Cans dep chain); 16 confirmed KEEP. New deps: Moonlight Lib, CreativeCore, Puzzles Lib, Fzzy Config flagged. Slug corrections noted in modlist. Let's Do API (do-api) archived at 1.20.2 — Hearth & Timber 1.0.x uses Architectury API (already in pack). Full evidence in `notes/lane-07-decor-audit.md`. **Cross-lane flag to Lane 03 RESOLVED 2026-07-15** (`lane-03-lets-do-dep-audit`): Beach Party 2.1.4 / Meadow 1.4.8 / Vinery 1.5.3 all have NeoForge 1.21.1 builds and use Architectury API, not do-api — no blocker; Beach Party adds a Curios API dep.

Goal: Atmosphere counts as content. Keep the palette coastal, warm, and lived-in.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Supplementaries | Keep — 1.21.1-3.8.0 | req. Moonlight Lib (new dep, has 1.21.1 build) |
| Fairy Lights | Keep — 8.0.10 | slug `fairy-lights-neoforge` (BC84wYkA); no deps |
| Dusty Decorations | Keep — 1.13 | no required deps declared (GeckoLib may be bundled — verify on boot) |
| Sooty Chimneys | Keep — 1.3.5 | no deps |
| Macaw's Lights & Lamps | Keep — 1.1.5 | no deps |
| Macaw's Paintings | Keep — 1.1.0 | no deps |
| Diagonal Walls / Windows | Keep — v21.1.2 / v21.1.1 | req. Puzzles Lib (new dep, confirmed 1.21.1 build v21.1.52) |
| Storage Labels | Keep — neoforge_1.21-2.0.3 | slug `labels` (not `storage-labels`); no deps |
| Trash Cans | HOLD — 1.0.18c-neoforge-mc1.21 | req. 2 SuperMartijn642 deps; captain decides keep vs cut |
| AmbientSounds / Sound Physics / Cool Rain | Keep — 6.3.8 / neoforge-1.21.1-1.5.1 / 1.0.1 | AmbientSounds req. CreativeCore (new dep); Cool Rain slug `cool-rain-reforged` |
| Not Enough Animations | Keep — 1.12.4 | slug `not-enough-animations`; no deps |
| Eating Animation | CUT — BLOCKED | Fabric-only; no NeoForge port |
| 3D Skin Layers | Keep — 1.11.2 | slug `3dskinlayers`; no deps |
| Particle Rain | HOLD — v4-beta.10 | still in beta; captain feel pass |
| Subtle Effects | Keep — 1.14.3 | req. Fzzy Config (new dep — verify 1.21.1) |
| Critters and Companions | HOLD — 2.6.0 | req. GeckoLib (new dep) + Architectury API; overlaps Naturalist |
| Traveler's Titles | Keep — 1.21.1-NeoForge-5.1.3 | req. YUNG's API (already in pack) |
| Wearable Lanterns | CUT — BLOCKED | no NeoForge 1.21.1 build |
| Camerapture | Keep — 1.10.12+mc1.21.1-neoforge | no required deps |
| Naturalist | Keep (curated) — 1.0.2 | NeoForge 1.21.1 v1.0.2 (Apr 2026); savanna set disabled via Mob Removal config |
| Animal Feeding Trough | Keep — 1.1.2 | req. Architectury API (already in pack) |
| Let's Do: Hearth & Timber | Keep — 1.0.3 | slug `lets-do-hearth-timber`; req. Architectury API (already in pack) |
| Invisible Item Frames | CUT — BLOCKED | no NeoForge 1.21.1 build; Side corrected Client (was Both) |
| Animations / particles / camera / critters (vague row) | Resolved | All items now explicit rows above: Animations = NEA/3DSL; Particles = Particle Rain (HOLD)/Subtle Effects; Camera = Camerapture; Critters = C&C (HOLD)/Naturalist |

### Questions

- ~~Which decor is duplicate filler?~~ **Resolved** — see Decisions; three HOLD calls escalated to captain.
- ~~Does the palette support harbors, kitchens, markets, and homes?~~ **Resolved** — full build-context map in `notes/lane-07-decor-audit.md`; all four contexts covered.
- ~~Which atmosphere mods are client-only and optional?~~ **Resolved** — client-only: AmbientSounds, Sound Physics Remastered, Cool Rain, Not Enough Animations, 3D Skin Layers, Particle Rain (HOLD), Subtle Effects, Traveler's Titles. Both-sided: all others. See `modlist.md` Side column.
- Do any visual mods hurt modest clients? Particle Rain (beta) is the main risk — HOLD pending feel pass. Subtle Effects has per-effect toggles. Other client mods are well-established.
- Do rare longer nights become a nocturnal-ambience reward window? Clock decision, not an animal mod; coordinate with Lane 11's opt-in night fight-mode experiment.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Decor cuts | Recommended (pending captain) | 3 mods CUT (no 1.21.1 builds); 16 KEEP; 3 HOLD need captain calls — see keep/hold/cut table below |
| Spawn palette | Recommended (pending captain) | All four contexts (harbor/kitchen/market/home) have coverage per build-context map (`notes/lane-07-decor-audit.md`); captain walkthrough to pick specific palette pieces for the spawn build |
| Client-only split | Recommended (pending captain) | Client-only: 8 atmosphere mods (AmbientSounds, Sound Physics, Cool Rain, NEA, 3D Skin Layers, Particle Rain, Subtle Effects, Traveler's Titles). Both-sided: all decor/world-feel/building mods. See modlist.md Side column. |
| Animal-mob candidates | Accepted (pending in-game verify) | Naturalist curated keep (savanna mob removal required before launch); Animal Feeding Trough keep (req. Architectury API); Meadow confirmed as Lane 03 — not new here. Full evidence in Notes. |

**Keep / Hold / Cut table (2026-07-15 availability audit):**

| Mod | Version | Side | Rec | Rationale |
|-----|---------|------|-----|-----------|
| AmbientSounds | 6.3.8 | Client | KEEP | Core ambient audio; req. CreativeCore (new dep, verified) |
| Sound Physics Remastered | neoforge-1.21.1-1.5.1 | Client | KEEP | Reverb/occlusion; no new deps |
| Cool Rain | 1.0.1 | Client | KEEP | Slug is `cool-rain-reforged`; no deps |
| Not Enough Animations | 1.12.4 | Client | KEEP | 25 builds, well-maintained; no deps |
| Eating Animation | BLOCKED | Client | **CUT** | Fabric-only; no NeoForge port |
| 3D Skin Layers | 1.11.2 | Client | KEEP | Slug `3dskinlayers`; no deps |
| Particle Rain | v4-beta.10 | Client | **HOLD** | Beta; captain feel + modest-client FPS check before committing |
| Subtle Effects | 1.14.3 | Client | KEEP | Dust/steam/embers; toggleable; req. Fzzy Config (new dep) |
| Critters and Companions | 2.6.0 | Both | **HOLD** | Build confirmed; req. GeckoLib (new dep) + Architectury API; 15 ambient mobs overlaps Naturalist's 22 — captain decides Naturalist-only vs both |
| Traveler's Titles | 1.21.1-NeoForge-5.1.3 | Client | KEEP | YUNG's API dep already in pack |
| Wearable Lanterns | BLOCKED | Both | **CUT** | No NeoForge 1.21.1 build on Modrinth |
| Camerapture | 1.10.12+mc1.21.1-neoforge | Both | KEEP | No required deps; photo keepsake feeds §07 quest prompt |
| Supplementaries | 1.21.1-3.8.0 | Both | KEEP | Harbor/home backbone; req. Moonlight Lib (new dep, verified) |
| Fairy Lights | 8.0.10 | Both | KEEP | Distinct string-light niche vs Supplementaries; no deps |
| Dusty Decorations | 1.13 | Both | KEEP | Port/market blocks; on-theme; no declared deps (verify GeckoLib on boot) |
| Sooty Chimneys | 1.3.5 | Both | KEEP | Kitchen/home context; no deps |
| Let's Do: Hearth & Timber | 1.0.3 | Both | KEEP | Slug `lets-do-hearth-timber`; req. Architectury API (already in pack) — old Let's Do API archived at 1.20.2; 1.0.x uses Architectury instead |
| Diagonal Walls | v21.1.2-1.21.1-NeoForge | Both | KEEP | Req. Puzzles Lib (new dep, confirmed) |
| Diagonal Windows | v21.1.1-1.21.1-NeoForge | Both | KEEP | Req. Puzzles Lib (same dep) |
| Macaw's Paintings | 1.1.0 | Both | KEEP | No deps; vanilla-style art |
| Macaw's Lights & Lamps | 1.1.5 | Both | KEEP | Civic lamps; fills harbor/market gap Supplementaries doesn't cover |
| Invisible Item Frames | BLOCKED | Client | **CUT** | No NeoForge 1.21.1 build; Side was incorrectly "Both" (server_side=unsupported) |
| Storage Labels | neoforge_1.21-2.0.3 | Both | KEEP | Slug `labels`; no deps; pairs with Storage Drawers (already in QoL) |
| Trash Cans | 1.0.18c-neoforge-mc1.21 | Both | **HOLD** | Build exists (mc1.21 jar); req. 2 SuperMartijn642 deps — captain decides if dep cost is worth a simple item-void block |
| Naturalist | 1.0.2 | Both | KEEP (already accepted) | Savanna mobs disabled via Mob Removal config; hippo gate is a launch blocker |
| Animal Feeding Trough | 1.1.2 | Both | KEEP (already accepted) | Req. Architectury API (already in pack) |

### Config Needed

- Client/server split.
- Any noisy particles, titles, or sound settings.
- Spawn palette notes.
- Naturalist Mob Removal config: disable hippo (attacks boats — direct conflict with day-one sailing), lion (unplanned night hunting), elephant, giraffe, rhino, zebra; retain bear, bird, butterfly, catfish, deer, dragonfly, duck, firefly, lizard, snail, snake, tortoise, vulture. Biome spawn also tunable via `tags/worldgen/has_<mob>.json` datapack if config alone is insufficient.

### Smoke Test

- Build a small harbor, kitchen, market stall, and home.
- Confirm no obvious duplicate decor bloat.
- Confirm atmosphere mods do not hurt baseline client performance.
- Naturalist: hippo absent from world after Mob Removal config; bear/butterfly/deer spawn in forest biomes; no savanna mob in a first 5k sail.
- Animal Feeding Trough: trough stocked with seeds causes chickens to path to it and enter love mode without player interaction.

### Quest Notes

- Optional photo / map / settlement keepsake prompts.

### Notes

- The world should look right without shaders.
- Coastal-bird space is thin; no purpose-built harbor-bird mod found for 1.21.1.

**Animal-mob evidence table (Lane 07 deep-dive, 2026-07-07):**

| Mod | Keep/Cut/Defer | NeoForge 1.21.1 | Side | Config Surface | Pack Fit | Risk |
|-----|---------------|-----------------|------|----------------|---------|------|
| Let's Do: Meadow | Keep (Lane 03) | ✓ (Modrinth confirmed) | Client + server | Let's Do API; no animal-specific config | Dairy chain + cow variants fit winter barn-to-table; already in the Let's Do set | Low |
| Animal Feeding Trough | Keep | ✓ v1.1.2+1.21(.1)-neoforge | Client + server | Architectury API dep; no mod-specific config | Single QoL block, zero new mobs, auto-breeds temptable animals | Low — verify with Meadow cow variants |
| Naturalist | Keep (curated) | ✓ v1.0.2 (Apr 2026) | Client + server | Mob Removal config per-mob (removes like Peaceful); biome spawn tags via datapack | Ambient subset (bear, bird, butterfly, deer, duck, firefly, lizard, snail, tortoise) fits coastal/forest; hippo attacks boats — must disable | Medium — hippo gate is a launch blocker |

**Cut list disposition (2026-07-07 — corrects spike where noted):**

| Mod | Spike Verdict | Evidence | Revised Verdict |
|-----|--------------|---------|----------------|
| Alex's Mobs (Unofficial Port) | Too heavy | Port active v1.22.17 (1M+ DL); req. Citadel Unofficial Port; 80+ mobs incl. combat/exotic | Confirm cut — scope and dep chain not worth it when Naturalist covers the ambient niche |
| Re:Animal | Too heavy / conflicting | **NeoForge 1.21.1 confirmed** (May 2026); req. GeckoLib + Octo-Lib — spike compat claim was inaccurate | Revise reason to design/scope: heavy dep chain + exotic mob roster overlaps Naturalist; defer until Naturalist validated |
| Genetic Animals | Too heavy / conflicting | No NeoForge 1.21.1 build found (Fabric-only on 1.21.1); genetics complexity wrong for the pack | Confirm cut — both compat and design grounds |
| Cattlestrophic | Too heavy / conflicting | **NeoForge 1.21.1 v1.3.0 exists** — spike compat claim was inaccurate | Revise reason to design: animal hunger/age mortality creates unwanted farm-maintenance loop; cozy farming should be low-friction |
| Ecliptic Seasons | Competes with Serene Seasons | Confirmed compat conflict — both own the season clock | Confirm cut |

**Sleep-at-dusk side-track definition:**

```
Side-track: sleep-at-dusk
Lane: 07 Building Atmosphere
Purpose: Make animals visibly settle at dusk to sell the 25/5 day/night rhythm (Lane 11
         Better Days) and Naturalist's sleep-cycle behaviors. No existing 1.21.1 mod
         covers this gap. Candidate for the Good Dog mod pipeline (shares the NeoForge
         animal AI surface).
Inputs: Naturalist entity list and any sleep-cycle event hooks it exposes; Better Days
        time-of-day config (25-min day / 5-min night, SURVIVAL_SPEC §5.1); vanilla animal
        entity types (chicken, cow, pig, sheep)
Outputs: NeoForge 1.21.1 micro-mod or mixin: detects dusk (time-of-day threshold) and
         triggers a settle/pause behavior on eligible passive mobs; candidate entities:
         vanilla livestock + Naturalist deer, duck, snail, tortoise, firefly
Safety: No runtime paths (server/, scripts/, seed-test/, compose files); no hostile mob AI
        changes; do not modify Naturalist source — hook via NeoForge events only; test in a
        standalone sandbox world, not the seed-hunt pipeline
Done when: At dusk in a plains/meadow biome, vanilla cows and ≥1 Naturalist mob (deer or
           duck) are visibly settled; hostile mobs unaffected; behavior is server-driven
           with no client-specific code path needed for the trigger
```

Built (2026-07-12, `lane-07-sleep-at-dusk`, queued): the fifth New Haven custom mod
`sleepatdusk/` (Tempo pattern, mod id `sleepatdusk`, MC 1.21.1 / NeoForge 21.1.235,
ports 26040/26050). One server-side `LevelTickEvent.Post` handler samples
`level.getDayTime()`, and on the first settle tick per day per chunk applies a `SettleGoal`
(claims the MOVE/JUMP AI flags + −75% speed, holds the mob within 2 blocks of where night
fell) to covered passive mobs, removing it at dawn. Covers vanilla Cow/Pig/Sheep/Chicken by
`instanceof` and Naturalist deer/ducks by soft-dep class-name check (loads clean without
Naturalist); hostiles never touched. `ModConfigSpec` (`sleepatdusk-common.toml`): `enabled`,
`window.dusk_tick`/`dawn_tick`, and per-kind booleans — **all per-kind flags default false**,
so vanilla-neutral until a pack opts kinds in. 10 JUnit + 4 GameTests green; `sleepatdusk/STATUS.md`
+ `NEEDS-CAPTAIN.md`. Captain calls (non-blocking, gate turning it ON): the on/off + which-kinds
launch decision, and the live acceptance pass on the full pack (the deer/duck path is only
no-op-verified headless — no Naturalist in the test env).

## 08 Quests Onboarding

Status: Built (data)

Goal: Nothing is force-ordered. Quests suggest paths and shared milestones.

### Scope

| Item | State | Notes |
|------|-------|-------|
| FTB Quests | Planned | core quest framework |
| ExtraQuests | Planned | extra task/reward types for per-species tracking (The Full Catalog) |
| Fishing chapter | Built (data) | `config/ftbquests/quests/chapters/fishing.snbt` — 7 quests, 6 MVP |
| Ocean chapter | Built (data) | `config/ftbquests/quests/chapters/ocean.snbt` — 7 quests, 6 MVP; The Deep Catalog is post-launch stub with checkmark task |
| Cooking & Growing chapter | Built (data) | `config/ftbquests/quests/chapters/cooking_growing.snbt` — 7 quests, 3 MVP; seasonal arc post-launch stubs |
| Engineering chapter | Built (data) | `config/ftbquests/quests/chapters/engineering.snbt` — 7 quests, 5 MVP; Full Steam Ahead + The Network post-launch stubs |
| Server quests | Built (data) | `config/ftbquests/quests/chapters/server_quests.snbt` — 5 quests, 2 MVP; all 5 visible at launch (3 post-launch stubs with &c red text) |
| Spawn signs / welcome flow | Planned | Lane 10 setup; requirements listed in quests.md §First-Session Walkthrough |

### Questions

- ~~What is the smallest useful launch quest book?~~ **Resolved** (quests.md §Minimal Launch Set): 19 MVP quests across 5 chapters; 7 post-launch quests deferred on season cycle, route gate, or settlement existence.
- ~~Which rewards are helpful without warping progression?~~ **Resolved** (quests.md per-quest Reward column): helpful starter items, never best-in-slot; emerald rewards teach the Hearthfolk economy loop; signature dish rewards demonstrate the TABLE_SPEC buff-food layer.
- ~~Which seasonal prompts can be automated later?~~ **Resolved** (quests.md §FTBQuests Structure Notes): seasonal flavor lives in `subtitle` + `&e` description prefix only; no FTBQuests `visibility_condition` gates. Post-launch seasonal quests (Spring Run, Spring Planting, Summer Harvest, Autumn Stores, Winter Table, Winter's Bounty) are available year-round with season as narrative context.
- How much onboarding should be signs vs quests? **Partially resolved**: spawn signs point to dock, market, quest book only — three directions, nothing else. Quest book auto-opens on first join (`open_book_on_new_player: true`). The quest text carries the onboarding weight; signs are orientation only.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Launch quest MVP | Decided (quests.md) | 19 quests: all Fishing except Spring Run, all Ocean except The Deep Catalog, Break Ground + The Cooking Pot + Sea to Plate, all Engineering except Full Steam Ahead + The Network, Harvest Feast + Full Catalog |
| Reward philosophy | Decided (quests.md) | Helpful starter items and economy introductions, never best-in-slot; emerald rewards teach Hearthfolk loop; signature dish rewards demonstrate buff-food layer |
| Seasonal automation | Decided | Flavor text only (subtitle + description prefix); no FTBQuests visibility_condition; post-launch seasonal quests are available year-round |
| FTBQuests chapter structure | Decided (quests.md) | 5 .snbt files, one per chapter; auto-open on first join; team/shared progress for server quests only |

### Config Needed

- ~~FTBQuests `.snbt` chapter files — build step (quests.md is the design input).~~ **Done** — 5 files in `config/ftbquests/quests/chapters/`.
- ~~Item ID audit~~ **Done 2026-07-15** — `create:steel_ingot` fixed to `railways:steel_ingot` (×2 engineering.snbt); `#newhaven:chef_fish` fixed to `#newhaven:rare_fish` (fishing.snbt); remaining IDs namespace-checked against modlist: `dustydecorations:cargo_barrel` (candidate — verify on boot), `spelunkery:rope`, `vinery:white_grape_cutting`, `railways:*`, `farmersdelight:*`, `aquaculture:*`, `storagedrawers:oak_drawers`, `cookingforblockheads:cookbook`, `sophisticatedbackpacks:backpack`, `sliceanddice:cutting_board`, `#minecraft:fishes` — all plausible in-pack.
- `open_book_on_new_player: true` in `ftbquests-common.toml`.
- `team_data_only: true` on server quest entries.
- Spawn area setup (Lane 10): fishing dock with open-sky water, Small Ships cog or boat at dock, Hearthfolk market villager, cooking pot in market building, spawn chest with rod + hook + food + quest book link.

### Smoke Test

- New player understands New Haven in 10 minutes.
- Quest book opens automatically on first join; Fishing is the default chapter view.
- Quest book points outward without assigning roles — no quest requires a specific playstyle.
- At least one shared server goal is visible at launch (The Harvest Feast, The Full Catalog).
- Quest progression works with FTB Teams shared progress.
- Seasonal quests are visible year-round; flavor text marks the intended season.

### Quest Notes

- Design input is now `quests.md`; the chapter outline is replaced by the full first-session spec.
- Season tags remain flavor only — confirmed no FTBQuests gate on season state.

### Notes

- Quests are guidance, not gates.
- Next: FTBQuests .snbt build (Lane 10 packaging input). The Deep Catalog and The Deep Charter are stubs until Lane 01 final seed + Lane 05 structure spacing lock.

## 09 Client Performance

Status: Authored (docs) — side matrix + recommended client settings profile

Goal: The server does the heavy lifting; clients render and enjoy.

### Changelog

> 2026-07-16: Lane 09 settings profile authored (`lane-09-client-settings-profile`, --docs-only). Wrote [CLIENT_SETTINGS.md](../docs/specs/CLIENT_SETTINGS.md) at repo root — the recommended client settings the pack ships alongside INSTALL.md: minimum specs (GTX 1070-class, 8 GB RAM, Java 21), the required client mod list (sourced from `modlist.md` Side = Client rows), recommended render settings (6–8 render / 5–6 sim / shaders off), Distant Horizons guidance (in baseline, provisional pending the live LOD/ocean gate), optional extras (shader pack default off + atmosphere mods pending a modest-client pass), a first-join checklist, and known caveats (DH over open ocean, 1070 FPS near Create/harbors). Filled the INSTALL.md §8 "client profile" gate with a pointer to the new doc. No modlist Side changes, no DH keep/cut call — provisional posture recorded as written. This closes the last open §09 item before Lane 10 client-pack assembly.
> 2026-07-14: Lane 09 annotation pass complete. Every row in `modlist.md` now carries an explicit Side value. Totals: **Both = 67, Client = 16, Server = 7** (no Client-Optional rows — all atmosphere mods meet the required-install bar for the pack experience). Surprises: Hearthfolk, Tempo, SleepAtDusk, and FoodEffects are all **server-only** (source code confirms no client events registered); GoodDog is **both** (items need client-side registration). Required client mods (must be in the client pack): Sodium, Iris, ImmediatelyFast, Entity Culling, JEI, AppleSkin, Jade, Xaero's Minimap, Xaero's World Map, ModelFix, AmbientSounds, Sound Physics Remastered, Cool Rain, and all Visual & Animation atmosphere mods. Optional client mods: shader pack (default off). No Night Skip is **server-only** (consistent with the provisional side matrix). The Cross-Lane Contract in `LANES.md` ("Every retained mod needs an explicit side before packaging") is now satisfied — Lane 10 can proceed to packaging using the Side column in `modlist.md` as its input manifest.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Sodium | Recommended | required client baseline |
| Iris | Recommended | required client install; shaders stay default off |
| Distant Horizons | Recommended | keep in the baseline only if the server-side LOD path holds up in live testing |
| ImmediatelyFast | Recommended | client render speedup |
| Entity Culling | Recommended | skip off-screen entities |
| FerriteCore / ModernFix / Noisium / Clumps | Recommended | shared performance stack; verify no startup or worldgen regressions |
| JEI / AppleSkin / Jade | Recommended | required client UX baseline |
| Xaero maps | Recommended | expected navigation baseline; death waypoint pairs with Lane 11 grave recovery |
| Shader pack | Optional | lowkey, default off |

### Questions

- What is required vs optional client-side?
- Is Distant Horizons stable enough to stay in the baseline, or should it become an add-on profile if server LOD serving or ocean play proves fragile?
- What settings are the 1070-class baseline?
- Which atmosphere mods stay in the base install after a modest-client FPS pass, and which move to an optional client extras profile?

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Required client profile | Provisional | Client baseline points at Sodium, Iris, ImmediatelyFast, Entity Culling, JEI, AppleSkin, Jade, and Xaero; this is the smallest profile that still supports the intended loop and onboarding |
| Distant Horizons posture | Provisional | Keep it only if server-side LOD serving and low-render-distance ocean play are reliable on the target floor; otherwise move it to optional client extras |
| Recommended settings | Provisional | 1070-class baseline is 8 GB RAM, 6-8 chunk render distance, 5-6 simulation distance, shaders off, and DH only after the no-shader baseline is stable |
| Shader policy | Accepted | Optional, default off |

### Config Needed

- Lane 10 side manifest: mark world/content/gameplay mods as both-sided unless a mod is purely render/UI/perf or purely server operations.
- Required client-only baseline: Sodium, Iris, ImmediatelyFast, Entity Culling, JEI, AppleSkin, Jade, Xaero Minimap, Xaero World Map.
- Server-only ops baseline: Chunky, ServerCore.
- Shared baseline: Distant Horizons (pending live test), FerriteCore, ModernFix, Noisium, Clumps, Better Days, Plasmo Voice if retained, and all gameplay/content mods.
- Recommended render distance, simulation distance, DH settings, and optional shader note.

### Smoke Test

- Client pack launches reliably.
- GTX 1070-class baseline is playable.
- Low vanilla render distance plus DH gives the intended horizon.
- Shaders can be ignored entirely.
- Client can join and play normally with shaders off and without any optional atmosphere extras.
- If DH stays in the baseline, a fresh client sees server-served distant terrain without stutter spikes or visual corruption over open ocean.

### Quest Notes

- None unless onboarding includes settings guidance.

### Notes

- Performance is accessibility, not polish.
- Provisional side split for Lane 10 packaging: client-only required = render/UI/perf helpers; optional client = shader pack and any atmosphere extras that cost noticeable FPS; server-only = operational world/server helpers; both-sided = every content, worldgen, quest, economy, and travel mod.
- Highest-risk packaging gates are Distant Horizons beta behavior, Alex's Caves dedicated-server boot, Small Ships ARR redistribution boundaries, and any both-sided mod that looks clientish but actually syncs gameplay state.

### Provisional Side Matrix

Use this as Lane 10 input, not a lock. Exact sides still need pack metadata plus a dedicated-server boot and fresh-client join test.

| Mod / group | Required side | Status | Evidence | Risk | Packaging note |
|-------------|---------------|--------|----------|------|----------------|
| Sodium | Client | Required | Render engine in `modlist.md` Performance; Lane 09 required baseline | Client-only; wrong server inclusion can classload-crash | Client pack only |
| Iris | Client | Required | Shader loader; shaders default off but install supports optional shader profile | Shader UI can imply shaders are expected | Client pack only; ship shaders off |
| ImmediatelyFast | Client | Required | Render speedup in Performance stack | Low risk; still verify with Sodium/Iris/DH | Client pack only |
| Entity Culling | Client | Required | Off-screen entity render culling | Visual pop-in if aggressive | Client pack only; defaults first |
| JEI, AppleSkin, Jade | Client | Required | Recipe/food/info UX baseline in Interface and Lane 09 | Missing them makes recipes and food values opaque | Client pack only unless mod metadata requires otherwise |
| Xaero's Minimap, Xaero's World Map | Client | Required | Navigation baseline; death waypoint supports Lane 11 grave recovery | Minimap config/privacy and claims overlay need checking | Client pack only; include shared default config if available |
| Shader pack | Client | Optional | Vision/config say shaders are optional, default off | GTX 1070 floor may dip near Create/harbors | Optional client extras; do not gate support on shaders |
| AmbientSounds, Sound Physics Remastered, Cool Rain | Client | Optional pending test | Atmosphere scope asks which client-only mods stay in base | Audio CPU/noise can bother modest clients | Prefer optional extras if FPS/audio pass shows cost |
| Not Enough Animations, Eating Animation, 3D Skin Layers, Particle Rain, Subtle Effects, Traveler's Titles | Client | Optional pending test | Visual/animation atmosphere mods; no gameplay loop ownership | Particle/animation overhead and visual clutter | Keep out of the required floor until modest-client pass |
| ModelFix | Client | Required if retained | Rendering artifact fix under utility list | Low risk; side must be verified | Likely client pack only; verify metadata |
| Chunky | Server | Required ops | Lane 10 pregen and config baseline move worldgen cost off clients | Running pregen is an ops step, not a client feature | Server pack / launch runbook only |
| ServerCore | Server | Required ops | Server tick/chunk optimization in Performance stack | Config can affect tick/view behavior | Server pack only; document settings with Lane 10 |
| No Night Skip | Server | Required if retained | Sleep/time rule, not a client rendering feature | May conflict with Better Days/season pacing | Server pack first; verify client can join without it if metadata allows |
| Distant Horizons | Both | Provisional required; demote if fragile | Vision/config require true-horizon scale; server serves LODs | Beta behavior, ocean LOD artifacts, stutter, shader interaction | Package both only after live server LOD test; otherwise optional client extras |
| FerriteCore, ModernFix, Noisium, Clumps | Both | Required performance | Shared performance stack in Lane 09; Noisium/Clumps affect world/server behavior | Startup/worldgen regressions; side-specific metadata varies by mod | Put in both packs unless metadata proves a narrower safe side |
| Better Days | Both | Required | Lane 11 decision says 25/5 day and both sides; config.md repeats it | `SEASON` mode conflicts with Serene Seasons if misconfigured | Both packs; force `speedMethod = MINUTES`, never `SEASON` |
| Plasmo Voice | Both | Optional/required if retained | Multiplayer voice policy still open in Lane 06 | Client mic UX plus server plugin/config need testing | Both packs if retained; make voice optional socially, not mechanically |
| Still Life, Lithosphere (datapacks) | Both | Required worldgen | Worldgen core defines New Haven terrain and biomes; retired Tectonic/Terralith/Terratonic stack removed 2026-07-16 | Server boot/worldgen only is not enough if clients need registry sync | Conservative both-sided packaging; verify fresh join before narrowing |
| Dynamic Trees, Dynamic Trees Plus | Both | Required world feel | Living forests replace Falling Trees and affect blocks/entities | Entity/tick cost; validate against Still Life biomes (Terralith addon dropped) | Both packs; dedicated-server boot plus forest growth smoke |
| Serene Seasons, Realistic Bees | Both | Required world/time | Season/farming and bee behavior affect gameplay | Season sync and crop behavior must be visible to clients | Both packs; verify season state and winter behavior |
| Aquaculture 2, Ocean's Delight, Farmer's Delight addons, Fishing Real/Fish of Thieves/Aquaculture Delight/Unusual Fish candidates | Both | Required/candidate by lane state | Adds items, loot, foods, entities, recipes, or catch behavior | Missing client assets/registries; recipe/tag churn | Both packs for any retained item/entity/recipe mod |
| Alex's Caves, YUNG's Better Ocean Monuments, Upgrade Aquatic, Small Ships | Both | Required/candidate by lane state | Adds world content, structures, mobs/items, vessels | Alex's Caves boot gate; Small Ships ARR no-redistribution; entity sync | Both packs; Lane 10 must respect Small Ships distribution limits |
| Cooking for Blockheads, Let's Do: Beach Party/Meadow/Vinery, Let's Do API | Both | Required | Adds blocks/items/recipes and cooking UX | Duplicate-food bloat; API dependency misses | Both packs; lock API/version set together |
| Structures/world content stack: YUNG's suite, Tidal Towns, Towns and Towers, Villages & Pillages, Ribbits, Repurposed Structures, Let's Do Structures, Spelunkery, Friends & Foes, Lootr | Both | Required/planned | Adds structures, blocks/items, mobs, loot behavior | Density/loot pressure and dedicated-server boot | Both packs; structure density remains Lane 05 config |
| Decor/building stack: Supplementaries, Fairy Lights, Critters and Companions, Wearable Lanterns, Camerapture, Dusty Decorations, Sooty Chimneys, Hearth & Timber, Diagonal Walls/Windows, Macaw's, Invisible Item Frames, Storage Labels, Trash Cans | Both | Required/planned unless culled | Adds blocks/items/entities used by builds and keepsakes | Decor bloat and client asset cost | Both packs for retained content; Lane 07 may cull or move pure visual extras |
| Aileron, Right Click Harvest, Universal Bone Meal, Jump Over Fences, Sawmill, Sophisticated Backpacks/Core, Storage Drawers, Carry On, GraveStone (henkelmax), Vein Mining, Elytra Slot, Sit, Comforts, Easy Magic | Both | Required/planned | Gameplay rules, items, containers, death recovery, and interactions | Client/server desync if installed one-sided; grave water recovery needs testing | Both packs; grave mod resolved to GraveStone (Lane 11) — undersea diveability is the remaining live-verify |
| Create and Create addons: Slice & Dice, Steam 'n' Rails, Copycats+, Create Deco, Bells & Whistles, Interiors, Central Kitchen, Railways Navigator, Connected, Power Loader | Both | Required/planned | Blocks, contraptions, trains, schedules, chunk loading | Create 6 addon compatibility; Power Loader server tick cost | Both packs; cap chunk loaders and smoke-test all addons together |
| FTB Teams, Open Parties and Claims, Hearthfolk, FTB Quests, ExtraQuests | Both | Required/planned | Teams, claims, shops/economy, quest book state | Permissions/team sync and custom Hearthfolk maturity | Both packs; Lane 10 needs exact versions plus Hearthfolk build artifact |
| Nature's Spirit, Regions Unexplored, Geophilic | Both | Optional add-back | Optional biome add-back tier in `modlist.md` | Biome injection complexity and season mapping cost | Do not include in launch baseline unless Lane 01 asks for them |
| Natural Charcoal, Gliders/Hang Glider/Paragliders, Sweety's Archaeology, Epic Fight | Both | Candidate | Lane 11 candidate/experiment set | Epic Fight is heavy; Paragliders stamina conflicts with no-stamina direction; loot/travel risks | Keep out of baseline until their lane gates pass |
| Scuba Gear, Dark Waters | Both | Deferred | Deferred in Lane 02/modlist | Port availability and sea-hostility risk | No launch packaging; revisit post-launch |

## 10 Server Packaging

Status: Authored (docs)

Goal: Make the launch reproducible. Keep secrets and runtime data out of git.

Reproducible install procedure and launch checklist authored 2026-07-14 in
[INSTALL.md](../docs/INSTALL.md) — ready for Lane 01 seed and Lane 05 spacing fills.
Next milestone: packwiz build + world creation once `[LANE-01-FINAL-SEED]` and
`[LANE-05-SPACING-NUMBERS]` are delivered.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Server mod list | Authored | 111-jar confirmed-core (minus Stardew Fishing + worldgen swap to Still Life/Lithosphere); candidate overlay in `server/pack-candidates/mods/` |
| Custom mod builds | Authored | 5 mods: gooddog (Both), hearthfolk/tempo/sleepatdusk/foodeffects (Server); build from merged main before shipping |
| Datapack assembly | Authored | 4 gameplay datapacks + `zz_new_haven_still_life_tuning` worldgen overlay; all in `INSTALL.md` §4 |
| Server config | Authored | Better Days 25/5, OPAC claims, FTBQuests auto-open, spawn-protection=0, GraveStone, Aileron, Small Ships, Naturalist Mob Removal; all in `INSTALL.md` §5 |
| World setup sequence | Authored | Seed generation → Chunky pregen → SS starting season → OPAC server claim → spawn area setup; in `INSTALL.md` §6 |
| Launch checklist | Authored | RCON smoke, datapack list, spawn/villager/quest checks; in `INSTALL.md` §7 |
| Post-launch gates | Authored | Plasmo Voice UDP, ocean-structure spacing, client profile, candidate resolutions; in `INSTALL.md` §8 |
| Client pack | Open | packwiz assembly — after Lane 01 seed and Lane 05 spacing |
| Docker compose (production) | Open | Orchard production stack — after worldgen reconciliation |
| `.env` handling | Planned | never commit secrets |
| Backups | Planned | before launch and cadence after |
| Whitelist / opening | Open | After §8 post-launch gates resolved |

### Questions

- ~~What is the reproducible install procedure?~~ **Resolved** — `INSTALL.md`
- What world border and pregen radius ship? **Open** — Lane 01 call
- How do players install the client pack? **Open** — packwiz assembly lane
- What is the backup cadence? **Open** — ops plan
- What must never be committed? Secrets in `.env` files and runtime data under `server/pack/`, `server/pack-candidates/`

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Install procedure | Authored (INSTALL.md) | Prerequisites → mod assembly → custom builds → datapack assembly → server config → world setup → launch checklist → post-launch gates |
| Two fill-in-the-blank values | Open | `[LANE-01-FINAL-SEED]` (Lane 01) and `[LANE-05-SPACING-NUMBERS]` (Lane 05) |
| Stardew Fishing removal | Decided | CUT from `server/pack/mods/`; rode along in the scanning set but modlist marks it CUT |
| Worldgen swap | Executed 2026-07-16 | Retired Tectonic/Terralith/Terratonic stack (tectonic, terralith, dtterralith, terrablender, biolith, climate-rivers, lithostitched) removed from `compose.yml`; Still Life + Lithosphere wired as `datapack:` entries. World regen + boot smoke pending. |
| gooddog/hearthfolk rebuild | Decided | Boot smoke used 2026-07-06 jars; rebuild from merged main before any real pack ships |

### Config Needed

All authored in `INSTALL.md` §5. Open items: exact OPAC claim count (captain), spawn-hub claim extent (captain), Plasmo Voice UDP resolution (captain).

### Smoke Test

Authored in `INSTALL.md` §7. Summary:
- RCON responsive; all 5 datapacks enabled in `datapack list`
- Spawn area present; Hearthfolk market villager trading; cooking pot accessible
- FTBQuests book auto-opens; Fishing chapter default view; First Cast visible
- Day runs 25 min, night 5 min; no night skip
- Custom mod jars are merged-main builds

### Quest Notes

- Launch checklist in `INSTALL.md` §7 cross-references first-session walkthrough from `quests.md`.

### Notes

- Runtime data and secrets do not belong in the repo.
- 2026-07-14 (lane-10-pack-checklist): `INSTALL.md` authored — step-by-step reproducible install procedure and launch checklist. Two fill-in-the-blank values (`[LANE-01-FINAL-SEED]`, `[LANE-05-SPACING-NUMBERS]`) are the only open items before the checklist is fully executable. Status advances Planning → Authored (docs).
- 2026-07-12 (lane-10-pack-boot): confirmed-core boot smoke DONE. The 111-jar
  confirmed-core set (109-jar worldgen `server/data/mods` set + gooddog +
  hearthfolk) co-loads in one NeoForge 21.1.235 JVM and reaches `Done (16.605s)!`
  on a dedicated server — clean on round 1, nothing quarantined. Deliverables:
  `notes/pack-boot-smoke.md` + `server/compose.pack-boot.yml` (ports 26100/26110).
  3 captain lines (Stardew Fishing cut, Tectonic/Terralith-vs-Still-Life worldgen
  reconciliation is Lane 01, rebuild gooddog/hearthfolk from merged main). The
  candidate/feel-test mods are an explicit second boot pass, still open.

## 11 Survival Pressure

Status: Testing

Goal: Add just enough danger, friction, and consequence to make food, shelter, travel, and preparation matter without turning New Haven into a hardcore combat pack.

Boot confirmation is done: all four "Keep testing" candidates co-load and reach
"Done" on the dedicated server (122-jar pack-candidates pass,
`notes/pack-boot-candidates.md`). The remaining work is the captain feel pass —
authored feel-test plan in SURVIVAL_SPEC §6, pending captain play-pass.

### Scope

| Item | State | Notes |
|------|-------|-------|
| Day length / Better Days | Decided | 25-min day / 5-min night, both sides; Serene Seasons verified compatible (SURVIVAL_SPEC §5.1) |
| Night pressure | Decided | Vanilla Normal, no spawn changes at launch; scope-not-density escalation path (SURVIVAL_SPEC §5.2) |
| Food / stamina | Decided | No stamina mod; AppleSkin + Farmer's Delight effects are the system (SURVIVAL_SPEC §5.3) |
| Death recovery | Decided | **GraveStone (henkelmax)** `neoforge-1.21.1-1.0.37`, Both; Xaero death waypoint. Corail Tombstone rejected (not on Modrinth for NeoForge 1.21.1). No float-to-surface — grave-at-death-point + dive + waypoint is the recovery loop (`notes/lane-11-grave-mod-swap.md`, SURVIVAL_SPEC §5.4) |
| Better Respawn | Shelved | Would delete the sail-back; reopen only on the mid-ocean boatless slog |
| Natural Charcoal | Candidate | Verified for 1.21.1; wildfire-to-charcoal loop if fire risk stays controlled |
| Gliders | Candidate | Three verified 1.21.1 options; blocks on Lane 04 travel hierarchy; Paragliders' bundled stamina wheel is a watch item |
| Sweety's Archaeology | Keep — datapack-gated (audited 2026-07-13) | Loot audited (§9.3): firewall trip in the mod's own dig tables → DATAPACK-FIXABLE via same-path override; keep-with-datapack recommended, CUT fallback (captain call) |
| Epic Fight | Curated experiment | Both-sided heavy overhaul — every client installs it even if opt-in; cut if it changes everyday cozy play |
| YUNG's PvE structures | Existing | Already covered in Lane 05; coordinate any danger/loot changes there |

Cut (no NeoForge 1.21.1 path): Stamina mods, Natural Regrowth, Ancient
Manuscripts, 3D Muskets — details in SURVIVAL_SPEC §3.

### Questions

- How much harshness is welcome before the pack stops feeling cozy?
- Is combat feel a small night-time spice, or a lane drift that should be cut?
- Do the decided postures survive playtests? Revisit triggers are defined per
  decision in SURVIVAL_SPEC §5.

### Decisions

| Decision | State | Reason |
|----------|-------|--------|
| Survival pressure lane | Spike done | Keep/cut/defer pass complete; decisions in SURVIVAL_SPEC §5, briefs in notes/survival/ |
| Day-length role | Decided | Better Days 25/5; voyages fit a day, cycle turns ~every 30 real min, Serene Seasons unaffected |
| Night pressure | Decided | Levers the pack already has; measure before tuning, then scope not density |
| Food value | Decided | Visible saturation + meal effects, no stamina meter; meals buy time and resilience |
| Death recovery | Decided | GraveStone (henkelmax) `neoforge-1.21.1-1.0.37` + Xaero waypoint is the loop; NeoForge swap resolved (Lane 11, `notes/lane-11-grave-mod-swap.md`) |
| Combat escalation | Curated experiment | Epic Fight testable only as opt-in fight mode for nights/caves/structures, not the default pack feel |
| Glider role | Open | Needs comparison against Aileron, ships, rail, and elytra policy |

### Config Needed

- Better Days: `speedMethod = MINUTES`, day 25 / night 5, `SEASON` mode off,
  `enableSleepFeature = false` (No Night Skip owns the night);
  Serene Seasons `progress_season_while_offline = false`.
- GraveStone (henkelmax) server config: enable owner-only break (off by default);
  expiry left at default (graves do not expire — no drop-on-expiry needed);
  keep obituary enabled (coords + item list); confirm water is in the
  replaceable-blocks set so undersea deaths place a grave. No float-to-surface —
  recovery is dive-to-grave + Xaero waypoint. Jade optional. All-Rights-Reserved:
  user download, not bundled (INSTALL.md §3).
- AppleSkin server sync enabled; Farmer's Delight effect durations per SURVIVAL_SPEC §5.3.
- Fire spread and charcoal drops if Natural Charcoal is retained.
- Glider speed/range/acquisition settings if retained; no sustained fast travel that displaces ships/rail.
- Epic Fight fight-mode behavior, server/client compatibility, mob/player damage, and control feel if tested.

### Smoke Test

Concrete per-decision tests live in the notes/survival/ briefs; pack-level pass:

- A new player can fish, cook, build, and sail casually with no meter stopping them.
- Food feels more valuable, but starvation/healing does not become a chore loop.
- Day length supports fishing/building/sailing sessions without making nights irrelevant.
- Death at sea remains recoverable without becoming consequence-free.
- A normal night is tense enough to respect, not so punishing that players avoid outdoor settlement life.
- Epic Fight, if tested, behaves like a chosen combat stance and does not change ordinary fishing/building/sailing feel.
- Fire/regrowth behavior does not destroy player builds or uncontrolled forests.
- Dedicated server boots with any retained survival/combat mods.

### Quest Notes

- Keep survival quests optional and tutorial-shaped: first meal, warm shelter, first grave recovery, first safe night.
- Do not gate the fishing, cooking, sailing, or settlement loops behind combat mastery.
- If archaeology/enchanting survives, surface it as discovery flavor rather than mandatory progression.

### Notes

- Working spec: [SURVIVAL_SPEC.md](../docs/specs/SURVIVAL_SPEC.md).
- This lane is a pressure valve for harder ideas. Default to cut/defer if an idea fights the cozy ocean-to-plate core.
- Cross-lane flags: Lane 03 for food/healing value; Lane 04/Config for travel hierarchy; Lane 05 for PvE structure danger and loot; Lane 08 for optional survival onboarding; Lane 10 for server/client compatibility.

## Agent Handoff Template

```text
You own the <lane> workstream for New Haven.

Goal:
Finalize this lane for launch without breaking the cozy ocean-to-plate vision.

Inputs:
Read vision.md, modlist.md, config.md, quests.md, and workstreams.md.

Constraints:
NeoForge 1.21.1. Nothing is locked until we explicitly lock it. Cull before you cram. Prefer launch-safe over perfect.

Output:
1. Keep / cut / defer decisions.
2. Config changes needed.
3. Dedicated-server risks.
4. Client risks.
5. Smoke-test checklist.
6. Quest or onboarding notes.
```
