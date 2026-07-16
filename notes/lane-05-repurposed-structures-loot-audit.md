# Lane 05 — Repurposed Structures Loot Triage

> 2026-07-16 static follow-up to `notes/loot-table-index.md`. Scope: `repurposed_structures` loot tables from the current `demo/data/mods` jar set. This is not a full probability simulation; it is a direct JSON expected-value estimate over visible item entries, pool roll counts, weights, and `set_count` functions.

## Verdict

**Keep the mod, but Repurposed Structures needs a targeted currency/prestige cap pass before launch.**

The problem is not rare New Haven food leakage. The scan found no rare/trophy fish or prestige cooking ingredient leaks through Repurposed Structures. The problem is vanilla prestige/currency: netherite ingots/scrap, ancient debris, enchanted golden apples, diamond gear, diamonds, emeralds, and metal blocks in many added structure variants. With Lootr, every chest can be copied per player, so even low per-chest odds matter if the structure is accessible or common.

## Method Caveats

| Caveat | Meaning |
|--------|---------|
| Static EV | Estimates expected items from direct table JSON only. It does not run Minecraft's loot engine. |
| No structure frequency | This does not know how often each structure appears. Pair with the structure-grid review. |
| No nested-table expansion | If a table delegates to another table, nested EV may be undercounted. |
| No enchant value | Enchanted gear/books are counted as the base item only; actual utility can be higher. |
| Lootr multiplier | Multiplayer effectively multiplies chest output by eligible players. |

## Highest-Risk Tables

Approximate expected values per generated container/table roll.

| Priority | Table | Notable EV | Why It Matters | Recommendation |
|----------|-------|------------|----------------|----------------|
| 1 | `chests/bastions/underground/treasure.json` | ~1.58 diamonds, ~0.87 each diamond chest/legs/helm/boots, ~0.95 diamond sword, ~0.24 enchanted golden apples, ~2.4 iron blocks, ~4.1 raw copper blocks | Extremely dense prestige/gear table. | Override/cap before launch. Keep flavor, strip bulk diamond gear and reduce raw blocks. |
| 2 | `chests/cities/nether.json` | ~2.35 netherite scrap, ~0.17 netherite ingot, ~0.75 gold blocks, ~0.06 enchanted golden apples | Direct netherite faucet. | Override: remove netherite ingot/scrap or reduce to post-End/post-Nether boss-tier only if structure is rare enough. |
| 3 | `chests/shipwrecks/{crimson,warped}/treasure.json` | Each: ~0.43 netherite ingots, ~0.56 ancient debris, ~0.16 netherite scrap, ~9.2 iron ingots | Shipwreck-shaped loot directly mints netherite/debris. | Override: strip netherite ingot/scrap/ancient debris; keep gold/XP/flavor. |
| 4 | `chests/shipwrecks/nether_bricks/treasure.json` | ~0.93 ancient debris, ~0.31 netherite scrap, ~0.12 netherite ingot | Even stronger debris faucet. | Override with the crimson/warped shipwrecks. |
| 5 | `shulker_boxes/outposts/end.json` | ~3 diamonds, ~0.41 diamond armor pieces, ~1.5 iron blocks | End-only, but very rich and copied by Lootr. | Review with structure frequency; likely cap diamond gear/blocks. |
| 6 | `shulker_boxes/strongholds/end_storage_room.json` | ~4.38 diamonds, ~0.35 diamond chestplate/sword, ~0.12 enchanted golden apples | High End stronghold storage payout. | Review after structure grid; cap if accessible before End. |
| 7 | `shulker_boxes/strongholds/end_hallway.json` | ~2.85 diamonds, ~0.16 enchanted golden apples, ~0.24 each diamond armor/tools | High End stronghold hallway payout. | Same as End storage. |
| 8 | `chests/ruined_portals/end/{large,small}_portal.json` | Large: ~3.45 iron blocks, ~1.77 gold blocks, ~0.27 enchanted golden apples; Small: ~2.12 iron blocks, ~0.97 gold blocks | Bulk metal blocks through portal variant. | Cap metal blocks if End portal variants are common. |
| 9 | `chests/shipwrecks/end/treasure.json` | ~6.47 emeralds, ~1.54 diamonds, ~19.56 iron ingots | End shipwreck treasure is rich but not netherite. | Review with frequency; likely acceptable if End-only/rare. |
| 10 | `trapped_chests/pyramids/end.json` and `chests/pyramids/end.json` | Each: ~2.13 diamonds, ~2.61 emeralds, ~0.02 enchanted golden apples | End pyramid treasure. | Review; cap if structure appears often. |

## Direct Netherite / Ancient Debris Sources

These are the highest-confidence cap targets because vanilla netherite and ancient debris are direct progression/prestige items.

| Table | Approx EV | Recommendation |
|-------|-----------|----------------|
| `chests/cities/nether.json` | ~2.35 netherite scrap, ~0.17 netherite ingot | Strip/cap. |
| `chests/shipwrecks/nether_bricks/treasure.json` | ~0.93 ancient debris, ~0.31 scrap, ~0.12 ingot | Strip/cap. |
| `chests/shipwrecks/crimson/treasure.json` | ~0.56 ancient debris, ~0.16 scrap, ~0.43 ingot | Strip/cap. |
| `chests/shipwrecks/warped/treasure.json` | ~0.56 ancient debris, ~0.16 scrap, ~0.43 ingot | Strip/cap. |
| `trapped_chests/pyramids/nether.json` | ~0.11 scrap | Cap if Nether pyramids are common. |
| `chests/strongholds/nether_hallway.json` | ~0.08 scrap | Low EV; cap with group override if touching Nether strongholds. |
| `chests/strongholds/nether_storage_room.json` | ~0.06 scrap | Low EV; cap with group override if touching Nether strongholds. |
| `chests/temples/{crimson,warped,wasteland,soul,basalt}.json` | ~0.08-0.09 scrap each, basalt lower | Low EV but broad additive surface. |
| `chests/monuments/nether.json` | ~0.16 ancient debris, ~0.28 scrap | Cap if Nether monuments are retained. |
| `chests/outposts/{basalt,crimson,nether_brick,soul,warped}.json` | ~0.36 scrap each | Moderate repeated outpost surface. |
| `chests/ancient_cities/nether.json` | ~0.04 ancient debris | Low EV; less urgent. |
| `chests/villages/{crimson,warped}_weaponsmith.json` | ~0.04 netherite ingot, ~0.04 scrap, plus diamonds | Remove direct netherite from village-accessible tables even if EV is low. |

## Village-Accessible Concerns

These are lower EV than Nether treasure, but they are more dangerous to the economy if structures are encountered early or often.

| Table | Approx EV | Concern | Recommendation |
|-------|-----------|---------|----------------|
| `chests/villages/crimson_weaponsmith.json` | ~0.28 diamonds, ~0.04 netherite ingot, ~0.04 scrap, ~0.85 gold ingots, ~1.06 iron ingots | Village-accessible netherite and diamond faucet. | Override: remove netherite ingot/scrap; consider reducing diamonds. |
| `chests/villages/warped_weaponsmith.json` | Same as crimson weaponsmith | Same. | Same. |
| `chests/villages/mushroom_house.json` | ~5.73 emeralds | Emerald faucet in a village house. | Review with frequency; cap if mushroom villages are common. |
| `chests/villages/ocean_house.json` | ~1.98 emeralds | Ocean settlement economy leak. | Probably acceptable if rare; review after grid. |
| `chests/villages/mountains_house.json` | ~0.73 emeralds | Minor. | Low priority. |
| `chests/villages/swamp_house.json` | ~0.67 emeralds | Minor. | Low priority. |
| `chests/villages/giant_taiga_house.json` | ~0.64 emeralds | Minor. | Low priority. |

## Likely Safe / Lower Priority

| Group | Reason |
|-------|--------|
| Most ordinary biome mineshaft/dungeon variants | Small diamond/emerald/enchanted-apple EV comparable to vanilla dungeon flavor. Review only if structure density is high. |
| Mansion variants | Moderate enchanted-golden-apple / diamond-hoe / diamond-chestplate hits, but mansion-tier structures are expected to be destination loot. |
| End-only variants | Rich, but less urgent if they cannot affect early settlement economy. Still worth cap-checking for multiplayer Lootr. |
| Archaeology variants | Risk hits exist but less severe than direct chest tables in this pass. Audit after chest cap pass. |

## Recommended Override Strategy

Small, launch-safe pass:

1. Create a `newhaven-repurposed-structures-loot-v1` datapack or fold into `newhaven-loot-firewall-v1` if Lane 05 wants one loot pack.
2. Override only the direct netherite/ancient-debris tables first.
3. Strip `minecraft:netherite_ingot`, `minecraft:netherite_scrap`, and `minecraft:ancient_debris` from all Repurposed Structures chest/village tables.
4. Strip direct netherite from `chests/villages/{crimson,warped}_weaponsmith.json` regardless of structure rarity.
5. Leave diamonds/emeralds/enchanted golden apples until the structure-grid review gives frequency and access context.

Broader cap pass, if the grid shows high structure density:

1. Reduce bulk metal blocks from Nether/End portal and bastion variants.
2. Reduce bulk diamond gear in `bastions/underground/treasure.json`.
3. Cap End shulker-box tables only if they are accessible before meaningful End progression.
4. Keep low-volume village emeralds unless they stack with Hearthfolk economy testing.

## Open Questions For The Structure Grid

| Question | Why It Matters |
|----------|----------------|
| Which Repurposed Structures variants actually appear in the generated review grid? | Do not override tables for structures we cut or never ship. |
| Are Nether/End Repurposed Structures enabled in the launch pack? | If not, many highest-risk tables disappear. |
| Do crimson/warped villages appear in the Overworld, Nether, or only special contexts? | Determines whether village weaponsmith netherite is urgent or just off-path. |
| Are Lootr containers replacing these chests? | If yes, multiply expected loot by player count. |
| Are any high-risk tables used by multiple structure pieces? | Shared tables can be worse than one visible structure suggests. |

## Current Status

| Item | Status |
|------|--------|
| Rare/trophy fish leakage | None found in Repurposed Structures source tables. |
| Prestige cooking ingredient leakage | None found in Repurposed Structures source tables. |
| Currency/prestige vanilla leakage | Confirmed; targeted cap pass recommended. |
| Datapack override written | Not yet. This note defines targets but avoids changing loot while the structure-grid review is still running. |
