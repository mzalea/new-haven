# Needs captain — lane-03-crop-death-datapack

## §6.2 crop-death tag datapack (datapacks/newhaven-crops-v1/)

### Certain (verified from jars, no live check needed)
- **FD crops**: FarmersDelight-1.21.1-1.3.2.jar ships its own SS integration but adds
  **only `farmersdelight:onions`** to `unbreakable_infertile_crops`. Rice, tomatoes,
  and cabbages are in FD's SS *seasonal* tags (summer/autumn/winter) but NOT protected —
  so they currently **die** out of season. Our datapack adds them (block IDs verified
  from FD `data/minecraft/tags/block/crops.json` + blockstate names):
  `rice`, `rice_panicles`, `onions` (redundant, harmless), `tomatoes`,
  `budding_tomatoes`, `tomatoes_on_rope`, `cabbages`.
- **Vanilla crops**: SS base `unbreakable_infertile_crops` (read from the SS jar) does
  NOT contain `wheat`, `potatoes`, `carrots`, `beetroots` — they are in SS seasonal
  tags and die out of season. Added all four.

### Uncertain — needs live-server confirmation
- **Vinery grapes** (`vinery:*_grape_bush*`, 8 biome-varietal bush blocks): Vinery
  1.5.3 ships **no** SS integration (no `data/sereneseasons/` tags in the jar) and the
  grape bushes are in no SS seasonal tag. SS's crop-death mechanic only fires on blocks
  it treats as seasonal crops, so grapes likely grow **year-round** under SS today and
  adding them to `unbreakable_infertile_crops` is a **harmless protective no-op** until
  the §6.5 season-mapping lane puts them in a seasonal tag. Included as a belt-and-braces
  measure. **Confirm**: whether SS actually kills grape bushes out of season (it may not).
- **Vinery cherry**: cherry is a **tree** crop (`vinery:dark_cherry_sapling` →
  `vinery:dark_cherry_leaves`), not a farmland crop. SS's crop-death targets farmland
  crops, and `minecraft:cherry_sapling` is already in the SS base tag. **Not added** —
  a leaves block is not the kind of crop SS breaks. Confirm this is acceptable.
- **Meadow forage**: letsdo-meadow 1.4.8 has **no crop block** — its "forage" is vanilla
  `sweet_berry_bush`/`honey` + Meadow dairy (RECIPE_BOOK §Farming Gates row). Meadow's
  own plant blocks are decorative flowers (alpine_poppy, delphinium, etc.), which
  RECIPE_BOOK warns against misclassifying as food. **Nothing added** for Meadow.

### Path note
- SS jar uses the 1.21 singular directory `data/sereneseasons/tags/block/` (not the
  `.../blocks/` the brief wrote). Datapack matches the jar (singular). Confirmed against
  the existing `datapacks/newhaven-fishing-v1` which also uses singular (`loot_table/`).

# Needs captain — lane-03-food-effects-datapack

## §4.2 effect-map item mappings (foodeffects/src/main/resources/data/foodeffects/food_effects.json)

Full mapping table + rationale in `foodeffects/STATUS.md` §4.2 Effect Map. The
ambiguous calls, proceeding with best guess per standing rules (none blocking):

- **Sailor's Mess → `oceansdelight:cooked_stuffed_cod`.** No FD/OD dish combines
  ocean fish with the `beachparty:coconut_cocktail` the §4.2 gate names; picked the
  heartiest OD crew-meal fish dish and left the cocktail as recipe-side flavor.
  Alternative reading: attach Dolphin's Grace to `beachparty:coconut_cocktail`
  itself (drink-vehicle, mirroring Work Brew). Confirm which.
- **Trophy Dish → `oceansdelight:cabbage_wrapped_elder_guardian`.** §4.2 names
  muskellunge/arapaima trophy catches, but Aquaculture fish cook into generic
  fillets — there is no muskellunge dish item. The elder-guardian showpiece is the
  only real one-of trophy dish in the set. Confirm, or commission a custom item later.
- **Feast Spread → `farmersdelight:stuffed_pumpkin`** (serving item of the feast
  block). No FD feast block has a fish gate; picked the harvest-bundle centerpiece
  over `farmersdelight:roast_chicken`. The §4.3 "fish + farm + prestige" gate must
  come recipe-side later.
- **Vintner's Reserve loses its Saturation-lock half.** The wine is a placeable
  drink block-item; writing a `minecraft:food` component onto it is untested
  surface, so it carries Resistance only. Accept, or re-vehicle the dish onto an
  edible (e.g. `meadow:cheese_sandwich`) which would carry both halves but reads
  less prestige.
- **Live verify needed for drinks:** effects fire on `LivingEntityUseItemEvent.Finish`;
  Let's Do cocktails/wines use their own consume paths, and whether they emit
  `Finish` is unverified headless. Test card: drink `beachparty:cocoa_cocktail`
  (expect Haste 2:00) and `vinery:red_wine` (expect Resistance 2:00) on a live server.

# Needs captain — lane-03-demand-engine-stock

## §5.1 demand-engine stock wiring (hearthfolk stock_tables/butcher.json)

- **Hearthfire Stew ships year-round, not winter-only.** TABLE_SPEC §5.1 frames
  Hearthfire Stew (`farmersdelight:baked_cod_stew`, sell @6) and its
  roots-and-cabbage buy ask as a *winter* market, but StockTable entries have no
  per-item season condition — the season-override machinery
  (`season_overrides/<role>.json`) gates idle bands and work multipliers per role,
  not individual stock rows. The dish (and the stored-roots buy ask, which was NOT
  added for this reason) currently has no season gate. If strict winter-only
  Hearthfire Stew is wanted, a Java lane is needed to add an optional
  `season` field to StockTable.Entry/StockCodec. Ruling: accept year-round at
  launch, or dispatch the Java lane?
- **`red_shrooma` resolved — no action needed.** The brief flagged it as possibly
  missing from Aquaculture 2.7.21, but `sea/catalog/items.csv` line 107 lists
  `aquaculture:red_shrooma` (Aquaculture-1.21.1-2.7.21.jar). Added as a cave-fish
  buy row @5 alongside `brown_shrooma`. FYI only.

# Needs captain — lane-03-recipe-ingredient-gates

## §5.2 recipe-side gates — deferred dishes

Six dishes from NEEDS-CAPTAIN.md §4.2 / TABLE_SPEC §4/§5.1 are out of scope for this lane. Reason and status for each:

- **Hearthfire Stew (`farmersdelight:baked_cod_stew`):** Winter-only gate requires a Serene Seasons recipe condition or a Java `IRecipeCondition` implementation. No datapack-only mechanism exists in NeoForge 1.21.1. Captain ruling needed: accept year-round (no gate), or dispatch a Java lane.
- **Forager's Board (`farmersdelight:sweet_berry_cheesecake_slice`):** Seasonal summer+autumn gate for `meadow:cheese_wheel` requires the same season-predicate mechanism as Hearthfire Stew. Captain ruling needed.
- **Feast Spread (`farmersdelight:stuffed_pumpkin`):** Fish + farm + prestige gate on a feast-block item. Explicitly deferred in NEEDS-CAPTAIN.md — multi-ingredient gate across disparate sources is a design call before implementation.
- **Vintner's Reserve (`vinery:red_wine`):** Vehicle ambiguous — `red_wine` is an ingredient in other recipes, not a distinct dish item. Gate target unclear. Needs captain ruling on vehicle before implementing.
- **Trophy Dish (`oceansdelight:cabbage_wrapped_elder_guardian`):** Trophy fish (muskellunge, arapaima) cook into generic fillets with no direct OD dish. No recipe path from trophy catch to a named dish item exists without a custom item.
- **Sailor's Mess (`oceansdelight:cooked_stuffed_cod`):** Gate vehicle uncertain per NEEDS-CAPTAIN.md. Skip until vehicle is confirmed.

# Needs captain — lane-05-lds-audit

## Let's Do Structures — CUT or defer? No NeoForge 1.21.1 build exists

The §10.4 additive-vs-variant audit is **resolved: additive** (all 12 structure sets are
standalone `random_spread` spawns of the mod's own jigsaw structures, zero variants into
vanilla pools — full evidence in STRUCTURES_SPEC §10.4). That answer was supposed to decide
whether the mod takes landmark-tier spacing. It would — **but the mod can't ship at all in
its current state**, which is the actual blocker:

- The mod is **[Let's Do Addon] Structures** (Modrinth `lets-do-addon-structures` /
  project `2PaVx3ow`). Its **entire** release history (checked via the Modrinth API,
  2026-07-15) tops out at **1.7.2 on MC 1.20.1**, loaders forge/fabric/quilt (+ a 1.20.1
  datapack build). The other game version is 1.19.2. There is **no NeoForge loader** and
  **no 1.21.1 game version** anywhere. New Haven is locked to NeoForge 1.21.1, so it is not
  installable today.
- The rest of the Let's Do set (Beach Party, Meadow, Vinery, Hearth & Timber) all have
  NeoForge 1.21.1 builds — only this addon lacks one.

**Ruling needed:** CUT Let's Do Structures from the launch set, or defer it pending a future
1.21.1 port (watch the Modrinth project)? Recommendation: **defer-watch, not core** — it's a
cosmetic aesthetic-fit add-on, not part of the ocean-to-plate loop, so it should never block
launch; drop it from the shipping modset now and re-audit if/when a 1.21.1 build appears. The
factual spacing answer is already banked (§10.4): if it is later ported, the spacing config
pass adds landmark-tier `random_spread` overrides for all 12 sets (baseline values in §10.4).
The modlist row and STRUCTURES_SPEC §3.1 currently read "Blocked — CUT/defer (captain)"
pending this call.

# Needs captain — lane-06-economy-config

## Lane 06 Economy Config

The Lane 06 config-defaults pass ([config.md](../docs/specs/config.md) §"Multiplayer economy (Lane 06)")
resolved all four §06 open questions except these three numbers/decisions, which are
captain calls — recommendations are given but not committed as final.

- **Exact per-player claim limit.** OPAC `maxPlayerClaims` is recommended at **144
  chunks/player** (down from the 500 upstream default; ≈ a 12×12-chunk / 192×192-block
  homestead each) with `maxPlayerClaimForceloads = 0`. The 144 is a reasoned starting
  value, not a measured one — it should be sanity-checked against the actual player
  count and the finalist world's coastline density before launch. **Ruling needed:**
  accept 144, or set a different number? (Everything else in the claims row is committed.)
- **Spawn / market-hub server-claim extent.** The recommendation is to protect spawn
  with an **OPAC server claim over the hub chunks** (vanilla `spawn-protection = 0`),
  not a fixed radius. The exact set of chunks depends on the market square, which is
  not built yet (§06 "Market square | Planned"). **Ruling needed** once the hub is
  built: which chunks get claimed as server-owned, and whether any interactions inside
  it need explicit allow-listing.
- **Plasmo Voice UDP vs Cloudflare-tunnel-only ingress.** Plasmo Voice carries audio
  over **UDP**. The ship's ingress is **Cloudflare Tunnel only, zero port forwards**
  (global infra decision), which does not proxy arbitrary UDP game traffic. As it
  stands, proximity voice **will not reach remote players** and the §06 "voice works or
  fails gracefully" smoke test cannot pass. **Ruling needed:** stand up a dedicated
  relay host/port for Plasmo Voice (outside the tunnel), accept voice as LAN-only, or
  cut Plasmo Voice from the launch set. This is an infra decision, not a mod-config one.

# Needs captain — lane-05-rs-loot-override

## Deferred Repurposed Structures loot tables (frequency-data call)

The RS netherite/ancient-debris overrides shipped (STRUCTURES_SPEC §10.6, 6 tables
stripped). Three RS tables were **left untouched by directive**, pending structure
frequency data before deciding whether to cap:

- **Priority 1 — `bastion/underground/treasure.json`** (diamond gear). RS bastion
  variant treasure. Diamond-gear faucet; whether it needs a currency/prestige cap
  depends on how often RS bastions generate under the §4 spacing pass. **Not modified.**
- **`mushroom_house.json`** (emerald). Emerald leakage vs the Hearthfolk earn-by-selling
  loop (§5.2 #2), but structure frequency unknown. **Not modified.**
- **`ocean_house.json`** (emerald). Same as above. **Not modified.**

**Ask:** once RS structure spacing / frequency is locked (chains to §9.2 ocean-structure
numbers), decide whether each of the three needs a same-path override. If yes, it's the
same mechanical treatment as the shipped six — one file each, no Java.

# Needs captain — lane-item-census

## Staging set drift: stardew_fishing still in server/data/mods

`stardew_fishing-3.7-1.21.1.jar` was cut from the modlist and removed from
`demo/data/mods/` (AGENTS.md 2026-07-16), but is **still present** in
`server/data/mods/`. The item census counts its 16 items + 1 entity. Once
confirmed cut, remove it from `server/data/mods/` to keep the staging set clean.

**Ask:** Confirm cut and run `rm server/data/mods/stardew_fishing-3.7-1.21.1.jar`.

## Custom mods absent from item census

The six custom New Haven mods (gooddog, hearthfolk, foodeffects, tempo, sleepatdusk,
newhaven-trees) are built from source in this repo but are **not** in
`server/data/mods/`, so their items/blocks/entities are missing from the
census. To get full coverage, either:
- Run a booted server and use `/neoforge dump`, or
- Add built jars to a supplementary scan after each lane lands.

# Needs captain — lane-modlists

## 12 shipping-listed mods missing from server compose AND server/data/mods

The new reconciliation audit (`docs/modlists/server-only.md` footer, generated
by `scripts/gen-modlists.py`) found 12 mods marked shipping Both/Server in
modlist.md that are in neither `server/compose.yml` (MODRINTH_PROJECTS / CDN /
bind-mounts) nor `server/data/mods/`:

Alex's Caves (Unofficial Port), Animal Feeding Trough, Create: Bells &
Whistles, ExtraQuests, GraveStone (henkelmax), Let's Do Structures, Naturalist,
NewHaven Trees, Right Click Harvest, Sit, Vein Mining, Wearable Lanterns.

Known-explained: GraveStone is ARR (user-download, not bundled — but the
*server* still needs the jar installed manually); NewHaven Trees wiring is
already tracked (beta compose adds it; main compose pending DT feel-pass).
The other 10 need a per-mod call: add the slug to compose, or flip the
modlist row to wishlist/cut.

**Ask:** go down the 12-name list — add-to-compose vs re-classify each.

# Needs captain — custom mods (launch feel-pass & tuning)

Consolidated from the per-mod docs during the strip-core lane. None block
landing a mod (all are vanilla-neutral or already RCON-proven server-side);
these gate the launch feel/tuning pass.

## Good Dog (gooddog)

- **Spec §5 point-math (design call):** the locked ladder sums to 9 (3×1pt
  commands + 2pt job + 4pt story), but spec text says "exactly 10 at max." Ships
  as 9. Fix the spec wording, or add a 1-point cost somewhere.
- **Composure behaviors (build-or-not):** all five bands attach/detach correctly
  but are inert (`canUse()==false`) — a level-15 dog still crowds/begs/drowns
  like level 1. Watch a vanilla wolf and decide which behaviors each band tames
  (suggested first: Manners follow-distance).
- **Keepsake revival gate:** revival works anywhere today — decide whether it
  should require being near the dog's home/bed.
- **Craving/care tells:** no in-world particle/sound when a dog wants a meal or
  walk (it's all in `/gooddog info`) — decide the read-and-satisfy tell.
- **Client feel pass:** career collar tint/tag, Pack Howl audio+visual, keepsake
  collar model (placeholder = vanilla lead), praise-pet animation, retrain vs
  death collar art — all server-proven, none eyes-verified.

## Hearthfolk (hearthfolk)

Four robustness rulings block the launch playtest:
- **Cold-start:** with no crop and no seed in hand, a Farmer can't re-seed a bare
  field (permanent zero). Self-provision seeds / add a PLANT action / make it a
  player job?
- **`doDaylightCycle false` freezes the whole economy** (day counter reads
  `getDayTime()`). Drive cadence off `getGameTime()`, detect the gamerule, or
  document "daylight must be on"?
- **Census is an unconditional resurrection engine** — a wiped village
  repopulates forever. Keep immortal cast, cap after N generations/deaths, or add
  a village-abandonment state?
- **Destroyed job-site block pins the role to rubble** (census re-claims the
  stored `jobSitePos`). Clear a stale pos and re-acquire a nearby POI, or require
  in-place replacement?

Tuning (defer to feel-pass/playtest): chart prices vs. Small Ships travel time;
Cartographer locate-cost re-measure after Lane 05 spacing; Butcher Aquaculture
buy-list curation; shared Farmer+Butcher daily buy budget; ledger/§8.2 numbers;
awake-vs-asleep fidelity divergences; a real "midday fireside" beat.

Visual checks (need a stock unmodded client): store-backed trading rhythm;
Fisher stagecraft reads at ~20 blocks; Fisher on a structure-mod dock;
ambient job-site item render; Lumberjack fell-trip on the real Dynamic Trees jar.

## Tempo (tempo)

- **Set the pacing numbers in `tempo-common.toml`** (ships all-vanilla):
  `crops.default_multiplier`, `animals.baby_growth.default_multiplier`,
  `animals.breed_cooldown.default_multiplier`, and whether
  `animals.gestation.default_ticks` is on at launch at all (`0` = vanilla).
- **Live-verify Serene Seasons composition** on the full pack (a winter-paused
  crop must stay unadvanced under a `crops` multiplier — design guarantees it at
  `≤1`, eyeball once; SS isn't in the tempo-test env).
- **Wolf/Shepherd exclusions:** if gestation/baby-growth is set pack-wide it also
  hits wolves (Good Dog pups) and delays the Shepherd's expected lamb — add
  `minecraft:wolf`/sheep overrides if it reads wrong.

## Food Effects (foodeffects)

- **Vintner's Reserve** ships effect-only; its saturation-lock half was dropped
  because writing `minecraft:food` onto placeable drink block-items is untested —
  confirm acceptable or pick a different vehicle.
- **Live smoke of the filled §4.2 effect map** is unrun (GameTests use test items
  only) — verify the real Vinery/Beach Party consume paths on a live server.
- Catch-wrapper items (seasonal band shift, per-cell junk variation, tackle
  modifier) deferred to V2 per SEA_SPEC §11.1.

## Sleep at Dusk (sleepatdusk)

- **On/off + which-kinds launch call:** every `mobs.*` flag ships `false` — decide
  whether settle-at-dusk is on at launch and for which kinds (a small set reads
  as "some animals bed down" rather than the whole farm freezing).
- **Live full-pack acceptance (deer/duck):** proven only as a no-op headless (no
  Naturalist in the test env) — confirm on the real pack that configured cows +
  a Naturalist deer/duck visibly settle and wake, and that the `NaturalistSoftDep`
  class names still match the shipped jar.

## New Haven Trees (newhaven_trees)

- **Captain feel-pass in real Still Life worldgen** (the flat test world can't
  generate SL biomes): confirm feature cancellers suppress SL trees only where DT
  places its own (no double-stacking, tropical palms intact), then density-tune
  per biome and wire the mod into the main pack.

## DECISION PENDING — remove the `foodeffects` custom mod (2026-07-18)

Captain asked to "get rid of foodeffects." The mod is misnamed — it bundles four
landed mechanics, three of which are launch behavior that dies with it:

1. **Food effects** — season-gated potion + nutrition/saturation via `food_effects.json`
   (11-entry map lives inside the mod).
2. **Loot firewall** — the `foodeffects:loot_firewall` GLM. Its item tags live in
   `pack/datapacks/newhaven-loot-firewall-v1/`; removing the mod leaves those tags
   **with no consumer**, so rare/trophy chef fish start leaking into vanilla loot
   chests again.
3. **Catch-matrix V1** — the `ItemFishedEvent` biome/season catch wrapper.
4. **Tropical season biome-map** — `SeasonBridge` + `biome_cell_map.json` (SS soft-dep).

**Blast radius already scoped (nothing in `pack/` references the `foodeffects:`
namespace — no worldload red-error).** Removal = delete `mods/foodeffects/` (39
files) + fix functional wiring: `scripts/build-custom-mods.sh:11`,
`server/compose.yml:184`, `server/beta/compose.beta.yml:188`,
`server/beta/bring-up.sh:43,113`; then bring docs current (README, docs/modlist,
docs/modlists/{csv,shared}, docs/INSTALL, ops boards). `archive/*` left frozen.

**Two captain calls before executing (both are launch behavior):**
- **A.** Delete the now-orphaned `pack/datapacks/newhaven-loot-firewall-v1/` too, or
  leave it as dead tags? (Recommend delete — dead tags are clutter.)
- **B.** Confirm the catch-matrix + tropical season-map are meant to disappear, not
  be rehomed into another mod first.

On green light: run as one `lane-strip-foodeffects` branch through
`scripts/lane-land.sh` with a build + `docker compose config -q` verify.
