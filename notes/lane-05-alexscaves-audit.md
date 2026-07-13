# Lane 05 — Alex's Caves loot & density audit

Resolves STRUCTURES_SPEC §10 open-question #5 (and adds §10.5): after Alex's Caves
cleared its Lane 02/10 boot gate, inspect its loot tables against the firewall
(§5.1–5.2) and its cave-structure generation density against §4.3.

## 1. Summary & verdict

**Keep — gated → RESOLVED. Firewall-clean; one DATAPACK-FIXABLE currency-cap override
recommended; density stays §4.3 mod-default (no spacing action).**

Alex's Caves is materially cleaner than Sweety's Archaeology (the other §5 audit):

- **Nothing trips the tag firewall (§5.2 #1).** Not one item in any Alex's Caves loot
  table is in `#newhaven:loot_firewall` (or its nested `rare_fish` / `trophy_fish` /
  `prestige_ingredient` sets). So **nothing is FIREWALL-CAUGHT** — the runtime GLM has
  nothing to strip here. Verified by grepping every table against the committed tag
  files in `datapacks/newhaven-loot-firewall-v1/`.
- **Zero New Haven economy-mod leakage.** No `aquaculture:` / `oceansdelight:` /
  `upgrade_aquatic:` / `farmersdelight:` / `vinery:` / `meadow:` / `beachparty:` item
  appears anywhere in its loot. No rare fish, no chef fish, no prestige wine/cheese, no
  emeralds. It does not double-source the fishing or prestige economy (§6.1/§6.2 seam
  is clean — cleaner than Sweety's, which leaked emeralds + ores + tools).
- **One §5.2 #2 currency-cap concern, DATAPACK-FIXABLE.** The entire high-value-vanilla
  footprint is tiny and concentrated: `minecraft:diamond` in 3 tables, `minecraft:gold_ingot`
  in 1. The real faucet is **`chests/licowitch_tower_secret.json`**: `diamond` weight 39
  + `gold_ingot` weight 30 over 12–14 rolls (≈3 diamonds + ≈2 gold ingots per chest,
  multiplied per-player by Lootr). That is a bulk vanilla currency/prestige faucet that
  breaches the §5.2 #2 currency cap. Every unsafe item lives in the **mod's own** chest
  tables, so a same-path datapack override strips it cleanly — no GLM, same posture as
  Sweety's. Verdict for these = **DATAPACK-FIXABLE**; writing the override is the
  follow-on lane (out of scope here per the brief).
- **Density is not a problem (§4.3).** All 14 structure sets are the mod's own registered
  sets generating at `underground_structures` / `raw_generation` steps inside Alex's Caves
  cave biomes — no surface landmarks, no additive clutter competing with the §4.1
  settlement tier. Leave at mod defaults per §4.3. The boot test showed no over-generation
  (the only §4.3 revisit trigger).

**Recommendation:** flip the §3.2 row from "Keep — gated" to **"Keep — gated (audited
2026-07-13)"**. No captain escalation is strictly required (nothing trips the launch-critical
tag firewall), but the `licowitch_tower_secret` diamond/gold faucet is flagged as a
captain-visible currency-cap item — the recommended fix is a single same-path override,
identical in shape to the Sweety's follow-on.

## 2. Jar inspection method

| Field | Value |
|-------|-------|
| Mod | Alex's Caves (Unofficial Port) 2.0.10 |
| Modrinth project | `kSsLSjEt` (slug `alexs-caves-(unofficial-port)`) |
| Version | `pC1MYhqR` (`alexscaves-2.0.10.jar`) |
| Loader / MC | neoforge / 1.21.1 |
| File | `alexscaves-2.0.10.jar` (74.9 MB) |
| Required dep | Citadel — already in `server/data/mods/citadel-2.7.0-1.21.1.jar`; no extra deps |
| Boot gate | **CLEARED 2026-07-12** — 122-jar candidate overlay reached `Done (39.168s)!` (`notes/pack-boot-candidates.md`) |

Jar downloaded to `/tmp/alexscaves-2.0.10.jar` for inspection only — **not committed**
(runtime artifact, gitignored). Extracted and enumerated:

- Loot tables: `data/alexscaves/loot_table/**` — 17 `chests/`, 44 `entities/`, 4
  `gameplay/` barter/digestion tables, ~330 `blocks/` (all drop-self decor/material).
- Structure sets: `data/alexscaves/worldgen/structure_set/*.json` (14) + the structure
  definitions `data/alexscaves/worldgen/structure/*.json` (read `step` / `biomes`).
- Cross-checked every table's items against the firewall tag files:
  - Item-namespace sweep for high-value vanilla + every New Haven economy mod namespace.
  - Direct name match against `rare_fish.json`, `trophy_fish.json`,
    `prestige_ingredient.json`, `loot_firewall.json` — **zero hits.**

Blocks tables are all `drop-self` decor/material (limestone, gingerbread, radrock,
guanostone, candy, pewen/thornwood wood sets, etc.) and carry no economy items — not
listed individually below. Entity tables drop mod-native mob materials (bones, hides,
scrap, mod ingredients) with no firewall or economy hits.

## 3. Loot table classified listing (chests + barter — the audit surface)

Classification per the brief: **SAFE** (vanilla/common or mod-native, no firewall trip) ·
**FIREWALL-CAUGHT** (trips the GLM) · **DATAPACK-FIXABLE** (mod's own table, override-able) ·
**ESCALATE**. No table is FIREWALL-CAUGHT (no tagged items exist). The only non-SAFE
entries are the vanilla currency/prestige metals, all DATAPACK-FIXABLE.

### The concentrated concern — `chests/licowitch_tower_secret.json`
Pool rolls 12–14. Weights: cave_tablet 12, candy_cane 15, disc_fragment_tasty 12,
radiant_essence 36, **`minecraft:diamond` 39**, **`minecraft:gold_ingot` 30**,
alex_meal 3, book 18 (total 165). Diamond ≈ 23.6%/roll → **≈3 diamonds/chest**; gold
≈18%/roll → **≈2.4 ingots/chest**, ×N via Lootr. **DATAPACK-FIXABLE (§5.2 #2 currency cap)** —
this is the one table worth an override. The licowitch tower is rare (set spacing 21/16)
and this is its hidden "secret" room, but per-chest magnitude is the issue.

### Other chest tables (all SAFE except noted)
| Table | Firewall-relevant contents | Class |
|-------|----------------------------|-------|
| `underground_cabin.json` | vanilla materials (paper, torch, coal, cobble, copper/raw_iron/iron_ingot), enchanted iron/stone pickaxe + iron helmet (mod-default enchant), `glow_berries` ×1–2, **`diamond` w2 (rolls 0–1)** | Mostly SAFE materials; the lone rare diamond (w2) → minor DATAPACK-FIXABLE if the captain wants it zeroed |
| `underground_cabin_*.json` (6 biome variants) | reference `->TABLE alexscaves:chests/underground_cabin` + cave_tablet | Inherit the cabin table above |
| `abyssal_ruins.json` | mod fish `tripodfish`/`lanternfish`, pearl, diving armor, sherds, muck/marine_snow, copper_ingot, enchanted book | SAFE — mod-native; fish are Alex's own, not New Haven catch economy (§6.1 clean) |
| `caveman_house.json` | mod tools/food (limestone_spear, dinosaur_nugget, pine_nuts, tree_star, primordial armor), bone/flint/charcoal | SAFE — mod-native, small counts |
| `forlorn_ruins.json` | bone, string, mod items (moth_ball, occult_gem, guano, dark_tatters) | SAFE |
| `gingerbread_town.json` | candy/dessert novelty foods (candy_cane, cookie, bread, ice-cream scoops, caramel_apple) | SAFE — flavor food, small counts (§5.2 #3) |
| `licowitch_tower.json` | candy/dessert foods, mod drinks, radiant_essence, name_tag, book | SAFE — flavor food; radiant_essence is mod crafting mat |
| `magnetic_ruins.json` | iron_ingot/raw_iron (materials), mod neodymium ores/ingots, scrap, TNT, arrows, smithing template | SAFE — building/material tier; vanilla iron is materials, not a currency faucet |
| `toxic_ruins.json` | mod foods/materials (spelunkie, slam, green_soylent, cinder brick/block, uranium_rod, hazmat armor), poisonous_potato, rotten_flesh, music_disc_11 | SAFE — mod-native + junk food |
| `witch_hut.json` | vanilla brewing staples (gunpowder, sugar, redstone, glowstone), `golden_carrot` w4, `glistering_melon_slice` w4, rabbit_foot | SAFE — small-count brewing food, not bulk staples (§5.2 #3) |

### Gameplay / barter tables
| Table | Firewall-relevant contents | Class |
|-------|----------------------------|-------|
| `gameplay/deep_one_barter.json` | vanilla `cod`/`salmon` (basic fish, not rare/chef), kelp, sponge, mod anemones/pearl | SAFE — player-effort-gated barter; basic fish, no §6.1 seam conflict |
| `gameplay/deep_one_mage_barter.json` | `raw_gold` w10, **`diamond` w6**, prismarine set, lapis, experience_bottle, mod sea_staff | Low-volume, effort-gated barter faucet; the diamond/raw_gold → minor DATAPACK-FIXABLE if the captain wants barter faucets capped too |
| `gameplay/deep_one_knight_barter.json` / `sea_pig_digestion.json` | mod-native / junk | SAFE |

## 4. Structure density posture (§4.3)

**Alex's Caves registers its own 14 structure sets** (not biome-modifier injections into
vanilla structure sets), all under `data/alexscaves/worldgen/structure_set/`. Every one
of the 14 structure **definitions** declares:

- `step`: `underground_structures` (abyssal_ruins, acid_pit, donut_arch, forlorn_bridge,
  gingerbread_town, licowitch_tower, soda_bottle, underground_cabin, volcano) or
  `raw_generation` (cake_cave, dino_bowl, ferrocave, forlorn_canyon, ocean_trench).
  **None use `surface_structures`.**
- `biomes`: `#alexscaves:has_cave_structures` (= `#minecraft:is_overworld`), but placement
  is inside the mod's Citadel-injected **deep cave biomes**, so realized generation is
  underground, not on the surface. `underground_cabin` additionally uses a `neoforge:and`
  biome filter.

So all 14 are **§4.3 underground/cave content you dig into, not surface landmarks you
sail to** — exactly the tier STRUCTURES_SPEC §4.3 says to leave at mod defaults. They add
**no** additive density to the §4.1 settlement tier and are **not** §4.2 voyage/chart-target
structures (including `ocean_trench`, which is an Abyssal-Chasm ocean-floor cave feature,
not a Cartographer chart target).

Spacing/separation (chunks), for the record:

| Set | spacing / sep | Set | spacing / sep |
|-----|---------------|-----|---------------|
| ocean_trench | 2 / 1 | soda_bottle | 8 / 3 |
| dino_bowl | 4 / 2 | forlorn_bridge | 8 / 7 |
| forlorn_canyon | 4 / 2 | underground_cabin | 10 / 2 |
| abyssal_ruins | 5 / 3 | donut_arch | 11 / 7 |
| acid_pit | 6 / 3 | gingerbread_town | 13 / 11 |
| cake_cave | 6 / 5 | volcano | 14 / 8 |
| ferrocave | 6 / 3 | licowitch_tower | 21 / 16 |

The tight ones (ocean_trench 2/1, dino_bowl/forlorn_canyon 4/2) only realize **where the
matching cave biome exists**, so effective density is gated by cave-biome rarity, not by
chunk spacing — no "wading through clutter" problem. Per §4.3 the only revisit trigger is
proven over-generation on the dedicated server; the 122-jar boot test reached `Done` cleanly
with no such flag. **Decision: leave at mod defaults, no spacing datapack entry.**

## 5. Recommended STRUCTURES_SPEC / modlist changes

1. **STRUCTURES_SPEC §10 open-question #5 → resolved**, pointing to a new **§10.5** that
   records this audit (firewall-clean; `licowitch_tower_secret` currency-cap override
   recommended; density §4.3 mod-default).
2. **STRUCTURES_SPEC §3.2 Alex's Caves row:** "Keep — gated" → **"Keep — gated (audited
   2026-07-13)"** with the firewall-clean + DATAPACK-FIXABLE-currency-cap note and a
   pointer to this file.
3. **modlist.md** Alex's Caves row: add version `2.0.10`.
4. **workstreams.md** §05 changelog + Status Board + Scope/Decisions row.
5. **MERGE-QUEUE.md** `--docs-only` queued entry.

**Follow-on lane (out of scope here, mirrors the Sweety's follow-on):** ship a New Haven
datapack overriding `data/alexscaves/loot_table/chests/licowitch_tower_secret.json` at the
mod's own path with the `diamond`/`gold_ingot` weights cut to the §5.2 #2 currency cap
(optionally also zero the `underground_cabin` diamond and cap the two `deep_one_*_barter`
metal faucets). No GLM needed — same-path override is the clean fix because every unsafe
item is in the mod's own tables. Nothing here touches the tag firewall.
