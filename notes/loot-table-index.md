# Loot Table Index

> Source: current `demo/data/mods` jar set plus committed `datapacks/`, scanned 2026-07-16 and refreshed after removing the cut `stardew_fishing` jar from demo staging. This is a triage index for pack refinement, not a full probability model. It inventories loot-table surfaces and flags economy-sensitive IDs that need review against the New Haven loot-pressure contract.

## Reading This List

| Term | Meaning |
|------|---------|
| Risk hit | Text hit for economy/firewall-sensitive item IDs in a loot table. |
| Source table | Chest, archaeology, fishing, gameplay, barrel, shulker-box, trapped-chest, village, or similar table that can create items. Block drops and entity drops are separated because most are expected. |
| Firewall item | Item in or near the `#newhaven:loot_firewall` concept: rare fish, trophy fish, or prestige cooking ingredients. |
| Currency/prestige | Diamonds, emeralds, netherite, ancient debris, enchanted golden apples, bulk gold/iron/copper, gear, or blocks of those materials. |
| Already mitigated | A committed datapack override or global loot modifier already targets the risk. |

## Scan Caveats

| Caveat | Impact |
|--------|--------|
| This is a static text scan of loot-table JSON. | It identifies review targets; it does not compute exact expected value per chest. |
| Nested references are not fully expanded. | A table that calls another loot table may inherit risk not listed on its own row. |
| Block and entity drops are noisy. | Ore block drops and fish entity drops are expected, so source-table findings matter more. |
| Current demo jars are not identical to every planned/candidate mod. | Alex's Caves and Sweety's Archaeology overrides are present, but their jars are not in the current `demo/data/mods` set scanned here. |
| `Lootr` multiplies curated loot per player. | Any chest-table faucet matters more on multiplayer because each player may receive a copy. |

## Current Mitigations

| Mechanism | Status | What It Covers | What It Does Not Cover |
|-----------|--------|----------------|------------------------|
| `foodeffects:loot_firewall` global loot modifier | Implemented in `foodeffects`; registered by `data/neoforge/loot_modifiers/global_loot_modifiers.json` | Any dropped item tagged by `#newhaven:loot_firewall` | Diamonds, emeralds, metals, armor/tools, enchanted golden apples, ordinary food volume |
| `datapacks/newhaven-loot-firewall-v1/data/newhaven/tags/item/loot_firewall.json` | Present | Nests rare fish, trophy fish, and prestige ingredients | Needs tag maintenance when new rare/prestige ingredients are added |
| Sweety's Archaeology overrides | Present | Four audited dig tables: unsafe emeralds, diamond, ores/ingots, raw blocks, tools/armor/food stripped | Only applies if the Sweety jar is present and paths still match |
| Alex's Caves `licowitch_tower_secret` override | Present | Removes the audited diamond/gold faucet from that one chest | Minor Alex secondary faucets remain captain-deferred per `notes/lane-05-alexscaves-audit.md` |
| Aquaculture fishing neptunium override | Present | Empties `aquaculture:gameplay/fishing/neptunium` | Does not remove deliberate lockbox `neptunium_ingot` w1 |
| Aquaculture lockbox override | Present | Replaces lockbox contents with New Haven curated rewards | Still creates emeralds and one rare neptunium ingot by design; tune if too rich |

## Table Surface Summary

Approximate loot-table JSON counts by namespace in the current demo jar set plus same-path committed overrides.

| Namespace | Count | Main Surface | Read |
|-----------|------:|--------------|------|
| `create` | 644 | Block drops | Mostly low-risk block-drop noise. |
| `railways` | 615 | Block drops | Mostly compat/block-drop noise; boot logs already characterize absent-mod table errors as benign. |
| `dustydecorations` | 472 | Block drops | Decor block-drop surface, low loot-pressure concern. |
| `createdeco` | 389 | Block drops | Decor block-drop surface. |
| `hearth_and_timber` | 303 | Block drops | Decor/building block drops. |
| `upgrade_aquatic` | 295 | Mostly block/entity drops | Aquatic entity drops matter for rare fish/entity sourcing; few source tables. |
| `supplementaries` | 221 | Blocks plus galleon/urn loot | Galleon and urn loot need review. |
| `spelunkery` | 193 | Blocks plus gameplay tables | Gameplay tables include polishing/sluice reward sources; review economy. |
| `repurposed_structures` | 179 | Chests, archaeology, shulker boxes, trapped chests | Largest unaudited structure-loot pressure surface. |
| `dtterralith` | 165 | Trees/blocks | Mostly worldgen/tree drops. |
| `meadow` | 154 | Blocks/entities | Ore block drops and cheese blocks; not a structure loot leak. |
| `farmersdelight` | 112 | Blocks plus village chests | Food/chest surface, lower priority than structure mods. |
| `vinery` | 109 | Blocks | Wine-rack block drops caused string hits; no actual prestige wine source leak found in source tables. |
| `aquaculture` | 57 | Fishing, boxes, entities | Core fishing reward surface; partially overridden by New Haven. |
| `friendsandfoes` | 46 | Blocks, entities, barrels/chests | Small structure/barrel surface; review once. |
| `betterstrongholds` | 10 | Chests | High-value vanilla-style dungeon loot. |
| `betterdungeons` | 8 | Chests | High-value vanilla-style dungeon loot. |

## Risk Hit Summary

Text scan for currency/prestige IDs found **298 total hit tables**. After excluding block, entity, and tree drops, **228 source tables** remain for review.

| Namespace | Risk Hit Tables | Important Surface | Triage |
|-----------|----------------:|-------------------|--------|
| `repurposed_structures` | 153 total, 130 chest hits | Variant dungeons, mansions, mineshafts, outposts, villages, Nether/End structures | Highest priority unaudited pack surface. |
| `aquaculture` | 19 total | Fishing, boxes, fish entity drops | Core loop; known/intentional New Haven overrides exist. |
| `terralith` | 24 total | Village/spire/mage/underground tables | Current demo staging includes retired worldgen path; decide whether to remove instead of tuning. |
| `spelunkery` | 15 total | Gameplay polishing/sluice plus blocks | Review because gameplay can mint gems/metals outside structures. |
| `kaisyn` | 10 total | Village/outpost/archeology tables | Structure-grid review should identify which mod owns these generated structures. |
| `betterstrongholds` | 7 | Stronghold chests | Vanilla-style high-tier loot; likely acceptable but cap-check. |
| `betterdungeons` | 7 | Dungeon chests | Vanilla-style high-tier loot; cap-check. |
| `friendsandfoes` | 6 | Barrels/chests/entities | Small surface; review barrels in Citadel/cabins/shacks. |
| `supplementaries` | 5 | Galleon and urn loot | Review galleon safe/chest and urn rarity tiers. |

## High-Priority Findings

| Finding | Evidence | Risk | Recommended Action |
|---------|----------|------|--------------------|
| `repurposed_structures` is the main unaudited loot faucet. | 153 risk-hit tables, including 130 chest tables and hits for diamonds, emeralds, enchanted golden apples, netherite, ancient debris, metal blocks, gear, and ores. | Multiplayer Lootr amplification plus many additive structure variants can flood vanilla currency/prestige items. | Audit with the structure grid. Start with Nether/End variants, villages, mansions, mineshafts, and ocean/shipwreck tables. Consider a same-path datapack cap pass for the worst tables. |
| Aquaculture lockbox is a deliberate but tunable economy faucet. | New Haven override includes `minecraft:emerald` w12 count 1-3 and `aquaculture:neptunium_ingot` w1. | This is not a structure leak, but it affects fishing reward economy. | Captain/playtest call: keep as jackpot flavor or reduce emerald count/weight and decide neptunium-ingot trophy posture. |
| YUNG dungeon/stronghold/jungle tables contain high-tier vanilla loot. | `betterdungeons`, `betterstrongholds`, `betterjungletemples` hit diamonds, emeralds, enchanted golden apples, and diamond/gold/iron gear. | Probably acceptable as destination loot, but not automatically economy-safe with Lootr. | Review after the structure grid shows frequency and accessibility. Cap only if they appear too common. |
| Terralith loot tables are active in the current demo scan. | `terralith` has 24 risk hits across villages/spires/mage/underground tables. | Docs say the Terralith path is retired for launch; tuning retired content wastes effort. | Confirm whether Terralith is intentionally in this demo. If not, remove from staging; if yes, audit village/spire tables. |
| Spelunkery has non-structure gameplay reward tables. | Reviewed statically: rough diamond/emerald polishing converts rough gems into vanilla gems plus XP bottles; lava sluice passive table has `minecraft:netherite_scrap` at weight 1, gated to Nether Wastes/Basalt Deltas, plus a fortress-gated wither-skeleton skull at weight 1. | Player-repeatable processing can matter more than one-time chests, but the immediate risk is narrower than the raw scan implied. | No immediate override; verify lava-sluice throughput/rate in play or config before launch. |
| Supplementaries galleon/urn loot needs a quick pass. | `supplementaries/loot/galleon/{chest,safe}` and `urn_loot/{uncommon,rare,epic}` hit high-value items. | Small but potentially common ambience loot can bypass the intended economy. | Audit once; cap if galleons/urns are frequent in structure grid or world review. |

## Firewall Results

| Query | Result | Read |
|-------|--------|------|
| Rare/trophy fish and prestige ingredient IDs in source tables outside Aquaculture fishing/entity drops | No structure/chest/archaeology leak found in the current scan | Good. The main New Haven rare-food economy is not visibly leaking through current structure chests. |
| `aquaculture` rare fish in Aquaculture fish tables/entities | Present | Expected: these are the fish source surfaces. |
| `upgrade_aquatic:lionfish` | Entity drop only | Expected: entity source, not a structure chest leak. |
| Vinery prestige wines | No actual wine item leak found in source tables; hits were wine-rack block drops | Good. No immediate prestige-wine loot leak. |
| Meadow cheese prestige item | Hits were cheese-form/rack block drops, not source tables | Good. No immediate cheese loot leak. |

## Source Tables To Review First

| Priority | Table Group | Why |
|----------|-------------|-----|
| 1 | `repurposed_structures/chests/bastions/underground/*`, `cities/nether`, `shipwrecks/*/treasure`, `temples/{crimson,soul,warped,wasteland}`, `trapped_chests/pyramids/nether` | Nether/ancient-debris/netherite/metal-block risk. |
| 2 | `repurposed_structures/chests/villages/*`, especially crimson/warped weaponsmith and house tables | Village-accessible metals/gear can become early economy faucets. |
| 3 | `repurposed_structures/chests/mansions/*`, `dungeons/*`, `mineshafts/*`, `pyramids/*` | Large count of overworld high-value table variants; Lootr multiplier matters. |
| 4 | `betterdungeons/**/chests/*.json`, `betterstrongholds/chests/*.json`, `betterjungletemples/chests/*.json` | YUNG suite is kept; high-tier loot may be acceptable but needs cap awareness. |
| 5 | `aquaculture/box/lockbox.json` override | Intentional New Haven crate economy. Tune after fishing feel test. |
| 6 | `spelunkery/gameplay/**` | Repeatable gameplay rewards. |
| 7 | `friendsandfoes/barrels/*`, `supplementaries/loot/**`, `beachparty/gameplay/seashell.json` | Small side surfaces that can surprise the economy if frequent. |

## Handled Findings

| Finding | Status | Evidence |
|---------|--------|----------|
| `stardew_fishing` was present despite being cut | Handled in this worktree | Removed `demo/data/mods/stardew_fishing-3.7-1.21.1.jar`; refreshed scan has zero `stardew_fishing` loot tables and risk counts fell from 301/231 to 298/228. |
| Retired Tectonic/Terralith worldgen stack is present in demo staging | Confirmed, not changed here | Existing boot notes identify this as a Lane 01 reconciliation call. Do not remove worldgen jars while another prompt is generating a structure/world review from this staging set. |
| Spelunkery repeatable loot risk | Reviewed, no immediate edit | `diamond_grindstone_polishing` is conversion from rough gems, not a free source. `sluice/lava/passive` can roll netherite scrap only at weight 1 in Nether Wastes/Basalt Deltas; keep as a live-rate/config check. |

## Already-Audited Or Already-Overridden Tables

| Table / Area | Status | Note |
|--------------|--------|------|
| Sweety's Archaeology dig tables | Override shipped | Four unsafe dig tables cleaned under `datapacks/newhaven-loot-firewall-v1/data/sweety_archaeology/loot_table/archaeology/`. |
| Alex's Caves `chests/licowitch_tower_secret` | Override shipped | Diamond/gold entries removed. Alex's jar is not in current demo scan, but override is present. |
| Repurposed Structures | Static triage complete | See `notes/lane-05-repurposed-structures-loot-audit.md`; direct netherite/ancient-debris sources are identified and ready for a targeted override pass after structure-grid context. |
| Aquaculture `gameplay/fishing/neptunium` | Override shipped | Emptied to remove direct Neptunium bonus fishing. |
| Aquaculture `gameplay/fishing/fish` | Override shipped | Starts biome-correct fish pass and excludes specific outliers. |
| Aquaculture `box/lockbox` | Override shipped | New Haven curated crate vehicle; tune, do not treat as accidental leak. |

## Next Useful Passes

| Pass | Output |
|------|--------|
| Repurposed Structures structure-grid cross-check | Static EV triage is done in `notes/lane-05-repurposed-structures-loot-audit.md`; next step is matching those target tables to structures that actually appear in the grid. |
| Structure-grid cross-check | For each visually reviewed structure, attach its loot table group and risk tier. |
| Live datapack-merged dump | Boot server, dump resolved loot table registry after datapacks and GLMs, then verify overrides win. |
| Minecraft-engine loot sampler | If static EV is not enough, roll the highest-risk chests through Minecraft's real loot engine to account for nested tables/functions exactly. |
| Staging drift cleanup | Compare current `demo/data/mods` against `modlist.md` decisions; the cut Stardew jar is removed, but retired worldgen jars still need coordinated Lane 01 handling. |
