# Recipe Book Contract

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-06: Added the shared Lane 02/03 artifact for fish roles, rare ingredient gates, and final recipe-book integration notes.
> 2026-07-06: Promoted from rare-ingredient contract to the broader recipe-book assembly point for fish, farming, vineyards, staple meals, signature dishes, and cross-lane integrations.
> 2026-07-06: Expanded into a practical recipe-planning and balance worksheet: filters, data fields, launch dish matrix, food-value bands, day-length assumptions, and balancing questions.
> 2026-07-06: Synced balance assumptions with Lane 11 decisions — grave mod is GraveStone/Corail (not Universal Graves), day length is the decided Better Days 25/10.
> 2026-07-17: Updated grave mod reference — GraveStone (henkelmax) only; Corail Tombstone rejected (no NeoForge 1.21.1 build). No float-to-surface; recovery is dive-to-grave + Xaero waypoint.
> 2026-07-12: Lane 03 — filled the cooking-side sections to launch-real: Farming Inputs + new Farming Gates (launch crop set + Serene Seasons seasonal availability), Vineyard & Drink Inputs, Staple/Non-Fish/Signature matrices aligned to the concrete TABLE_SPEC §4.2 launch effect map and §5.1 prices (effect authority stays in TABLE_SPEC; this book owns recipe shape/inputs). Fish rows untouched (Lane 02).

Shared artifact for the final New Haven recipe book.
Lane 02 Fishing & Oceans owns what the sea provides and how often. Lane 03 Cooking &
Seasons owns crops, seasons, prepared meals, and food effects. Other lanes plug into
the book where recipes become quests, shops, automation, loot pressure, or survival
pressure.

Use this file to plan specific food items before authoring datapack/KubeJS recipes.
The generated catalogs in `table/catalog/` and `sea/catalog/` answer "what exists";
this document answers "what role should it play, how valuable should it be, and what
server pressure does it balance."

## Rule

Fish provides volume. Farming provides completion. Rarity provides value.

Common and uncommon fish may arrive by the chestful. The chef should be able to burn
through them into staple food, but the meals that matter should still require crops,
rice, sauce, eggs, drinks, or seasonal produce so farming stays relevant.

## How To Use This Artifact

When adding, changing, hiding, or balancing food, fill the row shape below first. If a
food cannot be assigned a role, leave the mod recipe alone but do not build quests,
shops, or rare economy around it.

| Field | Meaning | Example |
|-------|---------|---------|
| Item / dish | exact output item or proposed new item | `farmersdelight:fish_stew`, `newhaven:deep_seafood_platter` |
| Tier | Fuel, Staple, Hearty, Signature, Feast, Drink, Utility | Signature |
| Supply source | fishing, farming, animal, forage, vineyard, loot, shop | deep fishing + rice farming |
| Main sink | eating, quest, shop demand, crate reward, automation, storage | diver food + shop demand |
| Inputs | exact items or tags | `#newhaven:deep_fish`, rice, egg, kelp |
| Scarcity gate | none, farm gate, season gate, named fish, structure, prestige | named fish |
| Food value band | low, medium, high, feast; see value bands below | high |
| Effect role | none, comfort, travel, mining, diving, building, social | diving |
| Server pressure | hunger, winter, long voyages, Create sessions, market, quests | monument prep |
| Availability | day one, farmed, expedition, seasonal, post-launch | expedition |
| JEI treatment | show, tag bridge, hide duplicate, quest-highlight | show + quest-highlight |
| Risk | too cheap, too strong, too many duplicates, off-vibe, awkward UX | Water Breathing too available |

## Planning Filters

Use these filters when reading `table/catalog/INGREDIENTS.md`, `table/catalog/recipes.md`,
and `sea/catalog/recipes.md`. The goal is not to catalog every edible by hand; it is to
decide which foods matter to the server economy.

| Filter | Keep / elevate | Hide / ignore | Balance use |
|--------|----------------|---------------|-------------|
| Common seafood | cod-like, herring/perch/trout/bass-style fish, mussels | individually named common fish recipes that create sorting chores | day-one meals, winter food floor |
| Named rare seafood | tuna, halibut, arapaima, tambaqui, red grouper, lionfish, shrooma | rare fish in bulk staple recipes | signature dishes, shop asks, prestige |
| Farm backbone | rice, onion, tomato sauce, cabbage, potato, egg | recipes that skip all farm gates while being strong | keeps farming relevant |
| Stored winter food | roots, cabbage, rice, preserved fish, cooked meals | out-of-season fresh-only recipes for winter quests | winter survival and cook demand |
| Drinks | wine, cider, mead, cocktails, coconut drinks, coffee/tea if present | duplicate drinks with no role or effect | social food, work sessions, feast gates |
| Forage / meadow | cheese, honey, berries, Meadow comfort foods | decorative flowers misclassified as food | cozy builder foods, seasonal luxury |
| Existing strong meals | Farmer's Delight soups, stews, rolls, pies | exact duplicate foods with worse UX | baseline for food-value bands |
| Combat-leaning buffs | only mild comfort/resistance if social/prestige | Strength meta, permanent resistance, combat-required foods | prevents difficulty-pack drift |

## Balance Assumptions

These assumptions let food tuning line up with hunger, seasons, travel, and day length.
Revise them after the first dedicated-server food smoke test.

| Axis | Launch assumption | Recipe-book consequence |
|------|-------------------|-------------------------|
| Player session | 60-120 real minutes is a normal evening | a stack of staple meals should support a relaxed session without constant cooking |
| Day length | Better Days ships 25-min days / 10-min nights (SURVIVAL_SPEC §5.1); Serene Seasons still owns the season clock | travel/building foods can last longer, but do not tune hunger around permanent buffs |
| Hunger pressure | vanilla-adjacent unless Lane 11 stamina changes it | prepared meals should feel good, not mandatory for casual fishing/building |
| Winter | harsh farming pause/frost-kill; sea remains productive | Winter Table must be fish + stored-food completable |
| Voyages | ships are day-one cargo homes | portable fish/rice foods and drinks matter more than raw saturation spikes |
| Create sessions | long stationary work should benefit from food/drinks | Work Brew and hearty meals support building without becoming automation fuel |
| Death/recovery | GraveStone (henkelmax) graves + Xaero death waypoints keep sea deaths recoverable (SURVIVAL_SPEC §5.4) | no recipe should assume death is rare or brutally punishing |
| Multiplayer economy | Hearthfolk stands expose demand | named rare fish and signature dishes need clear buy/sell roles |

## Food Value Bands

Use bands instead of exact values until the running prototype confirms real hunger,
saturation, and food-component behavior. Exact numbers come later from a JEI or `/data`
dump.

| Band | Intended feel | Hunger / saturation target | Effects | Examples |
|------|---------------|----------------------------|---------|----------|
| Low fuel | edible floor, emergency food | raw/simple cooked; below real meals | none | raw fish, berries, simple cooked seafood |
| Medium staple | reliable daily food | good enough for routine play, stackable | none or existing mild FD value | fish stew, rice rolls, baked fish meal |
| High hearty | cook's normal shop stock | better saturation, bowl/plate UX accepted | existing Nourishment-style comfort is okay | FD stews, pies, stuffed meals |
| Signature | activity prep and market demand | not necessarily higher than hearty | one themed helpful effect | Deep Seafood Platter, Miner's Fry-Up |
| Feast | shared social centerpiece | multiple servings; high total value | shared or long comfort effect | Feast Spread / Harvest Feast dish |
| Drink | side utility / social good | low food value | short, narrow effect or prestige | Work Brew, Vintner's Reserve, cocktails |

Guardrail: a signature dish earns value through effect + rarity, not by making every
other food obsolete.

## Ingredient Pillars

| Pillar | Source | Recipe-book role |
|--------|--------|------------------|
| Fish and seafood | Aquaculture, Ocean's Delight, Upgrade Aquatic | year-round food volume, regional identity, rare chef gates |
| Crops and produce | Farmer's Delight, vanilla, Serene Seasons | completion gate for staple and hearty meals |
| Rice, grains, dough | Farmer's Delight, vanilla | bulk conversion, portable food, cooked-meal backbone |
| Kelp, seaweed, coastal plants | vanilla, Ocean's Delight, Upgrade Aquatic | sea-to-plate flavor, rolls, preservation, coastal dishes |
| Eggs, dairy, animal products | vanilla, Farmer's Delight, Meadow | hearty-food support and non-fish backstop |
| Forage and meadow foods | Let's Do: Meadow | seasonal comfort foods and Forager's Board |
| Vineyard goods | Let's Do: Vinery | prestige, feast, tavern, and Trophy Dish gates |
| Beach/coastal drinks | Let's Do: Beach Party | Sailor's Mess, Work Brew, social drinks |
| Rare catches | Aquaculture, Upgrade Aquatic, crates | signature dishes, shop demand, quests |

## Recipe Tiers

| Tier | Inputs | Output role | Guardrail |
|------|--------|-------------|-----------|
| Fuel | raw fish, raw crops, simple cooked items | survival floor | never better than cooked meals |
| Staple | common fish + basic crops/rice/sauce | bulk server food | burns volume, still needs farming |
| Hearty | regional fish or meat + several farm inputs | everyday shop stock | better saturation, not a buff meta |
| Signature | named rare fish or seasonal/prestige inputs | activity buffs and social demand | useful edge, never mandatory |
| Feast | mixed fish + crops + signature/prestige component | shared event food | needs the whole supply chain |

## Fish Roles

| Role | Use in recipes | Examples / notes |
|------|----------------|------------------|
| Common staples | Bulk meals through broad tags | everyday cod/herring/perch/trout/bass-style fish |
| Regional fish | Broad tags plus biome flavor | lake, river, wetland, reef, coast, open-ocean identity |
| Chef fish | Named gates for valuable dishes | save-worthy, not spammed |
| Trophy/special fish | Named gates for strong cozy buffs, quests, or market demand | rare catch should make the table/shop react |
| Weird fish | Collection, odd recipes, flavor | low-volume; do not make staple spam |

## Launch Tag Targets

Author these as datapack/KubeJS item tags once the catch matrix is filled:

| Tag | Intended recipe use |
|-----|---------------------|
| `#newhaven:common_fish` | high-volume staple meals |
| `#newhaven:freshwater_fish` | lake/river stews, comfort dishes |
| `#newhaven:ocean_fish` | harbor meals, sailor dishes |
| `#newhaven:white_fish` | mild bulk recipes, pies, rolls |
| `#newhaven:oily_fish` | richer meals, smoked/preserved variants |
| `#newhaven:wetland_fish` | swamp/warm comfort dishes |
| `#newhaven:deep_fish` | diving and monument dishes |
| `#newhaven:cave_fish` | mining/spelunking dishes |
| `#newhaven:rare_fish` | signature dishes only |
| `#newhaven:trophy_fish` | prestige, quests, market-board asks |

Also bridge common fish into the relevant conventional tags used by Farmer's Delight
recipes, especially `#c:foods/safe_raw_fish`, after verifying the exact item-tag shape
in a running prototype.

## Farming Inputs

These are the crop-side gates that keep fish volume from replacing farming.

| Input family | Existing examples | Recipe-book use |
|--------------|-------------------|-----------------|
| Onion / tomato / tomato sauce | `farmersdelight:onion`, `farmersdelight:tomato`, `farmersdelight:tomato_sauce` | default savory gate for stews, pasta, stuffed fish |
| Rice | `farmersdelight:rice`, `farmersdelight:cooked_rice` | roll/rice bowl backbone, portable fish meals |
| Potato / root crops | vanilla potato, beetroot, carrot | winter stores, baked fish meals |
| Cabbage / leafy greens | `farmersdelight:cabbage`, cabbage leaf | wraps, hearty meals, Feast Spread |
| Eggs | vanilla eggs | baked meals, guardian soup, premium fish dishes |
| Mushrooms | vanilla, Farmer's Delight colonies, shrooma outputs | cave dishes, wetland comfort meals |
| Kelp / seagrass | vanilla, Ocean's Delight | coastal rolls, preservation flavor, sea identity |

## Farming Gates

Lane 03 owns **which crops launch, how seasonal availability gates them, and which
recipe tier each backs** — it does **not** set growth tick rates (the Tempo mod owns
those, `feat/tempo-mod`). Seasonal columns are Serene Seasons growing windows; winter is
the §6.2 crop-severity pause (frost-kill / hard-pause floor) so **no row grows in
winter**. A crop grown and stored in-season stays valid all winter (no spoilage, §2) —
that stockpile *is* the winter gate (TABLE_SPEC §7).

| Crop (launch set) | Source | Grows in (Serene Seasons) | Winter | Gate role — what it unlocks |
|-------------------|--------|---------------------------|--------|-----------------------------|
| Rice | `farmersdelight:rice` | spring–summer | stored only | roll/rice-bowl backbone, portable voyage food, Wetland Pepperpot second gate |
| Onion | `farmersdelight:onion` | spring–autumn | stored only | savory stew base (Harbor Fish Stew, gumbos) |
| Tomato → sauce | `farmersdelight:tomato` → `tomato_sauce` | summer–autumn | stored/sauce only | default savory gate for stews, Pepperpot |
| Cabbage | `farmersdelight:cabbage` | spring–autumn | stored only | wraps, hearty meals, Hearthfire Stew, Feast Spread bundle |
| Potato | vanilla | spring–autumn | stored only | baked fish meals, Miner's Fry-Up second gate, winter roots |
| Carrot / beetroot | vanilla | spring–autumn | stored only | winter stores, Root Cellar Stew, Hearthfire Stew |
| Mushrooms | vanilla / FD colonies | year-round (indoor/cave) | available | cave dishes, wetland comfort; the season-agnostic vegetable |
| Grapes | `vinery:*_grape` | summer–autumn (biome-varietal) | stored/aged | wine ageing → Vintner's Reserve, Feast Spread prestige (Vineyard Inputs) |
| Cherry / apple | `vinery:cherry`, apple tree | spring flower → autumn fruit | stored only | cider, seasonal sweets, Forager's Board fruit |
| Meadow forage (berries/honey) | vanilla `sweet_berries`/`honey_bottle` + `meadow:` dairy | summer–autumn foraged | stored only | Forager's Board, seasonal luxury (TABLE_SPEC §4.4 winter flip) |

**Gate doctrine.** Every Hearty and Signature dish must pass through at least one crop
gate above so fish volume never fully replaces farming (the "Rule" at the top of this
book). Fuel and pure-fish staples may skip crop gates — that's what keeps them Fuel.

## Vineyard And Drink Inputs

Vinery and Beach Party should support social/prestige food, not become a parallel
mandatory progression system.

| Input family | Source (exact) | Recipe-book use |
|--------------|----------------|-----------------|
| Aged wine | `vinery:red_wine`, `vinery:cherry_wine`, `vinery:apple_wine` (and the named reserve wines) | Vintner's Reserve gate, Feast Spread prestige component, Trophy Dish prestige input; §5.1 buy ask (mid, 4–7 ea) |
| Grapes / juice | `vinery:*_grape`, `vinery:apple_juice`, `vinery:melon_juice` | seasonal sweets, sauces, non-buff social foods |
| Cider / mead | `vinery:apple_cider`, `farmersdelight:apple_cider`, `vinery:mead`, `vinery:kelp_cider` | tavern goods, feast sideboard, coastal cider flavor |
| Coconut / cocktails / beach drinks | `beachparty:coconut_open`, `beachparty:coconut_cocktail`, `beachparty:honey_cocktail` | Sailor's Mess second gate, Reef Platter, coastal social food |
| Work drink | `beachparty:cocoa_cocktail` | **Work Brew** (short Haste). No coffee/tea exists in the mod set — the cocoa cocktail is the Haste vehicle; not automation fuel |

## Named Fish Gates

These should usually be excluded from high-volume staple recipes unless the specific
dish is intentionally premium.

| Ingredient | Likely lane-02 source | Recipe-book direction |
|------------|-----------------------|-----------------------|
| `aquaculture:tuna` | open ocean / deep | Sailor's Mess, premium platter |
| `aquaculture:atlantic_halibut` | cold ocean / deep | Deep Seafood Platter, winter table special |
| `aquaculture:pacific_halibut` | cold ocean / deep | Deep Seafood Platter, winter table special |
| `aquaculture:arapaima` | tropical river / wetland | expedition dish, trophy dish |
| `aquaculture:tambaqui` | warm wetland / tropical freshwater | Hearthfire or wetland specialty |
| `aquaculture:piranha` | warm wetland / river | risky/novelty chef special, not staple food |
| `aquaculture:red_grouper` | reef / warm ocean | diving or reef platter |
| `upgrade_aquatic:lionfish` | reef / warm ocean | careful specialty; not broad staple |
| `aquaculture:jellyfish` | ocean / exotic | odd utility dish or ingredient, not ordinary meal |
| `aquaculture:brown_shrooma` | cave / mushroom/exotic | Miner's Fry-Up, cave dish |
| `aquaculture:red_shrooma` | cave / mushroom/exotic | Miner's Fry-Up, cave dish |

## Staple Recipe Shape

Use existing Farmer's Delight and Ocean's Delight foods where possible, but add or
retag recipes so Aquaculture fish flow into them.

| Recipe family | Fish input | Farm/other input | Design purpose |
|---------------|------------|------------------|----------------|
| Harbor stew / fish stew | 2-4 `#newhaven:common_fish` or `#c:foods/safe_raw_fish` | onion, tomato sauce, rice/potato | burn chestfuls into everyday food |
| Fish pie / baked fish meal | `#newhaven:white_fish` | potato, egg, tomato/cabbage | bulk hearty meals |
| Rice rolls / fisherman's rice | `#newhaven:ocean_fish` or `#newhaven:freshwater_fish` | cooked rice, kelp/seaweed | portable food, fishing-trip stock |
| Preserved fish | common/regional fish | smoke/salt/drying stand-in if available | winter larder and storage compression |
| Feast spread component | mixed fish tags | crops plus signature component | Harvest Feast supply-chain check |

## Launch Staple Matrix

This is the **launch staple set** — the bulk-food backbone the cook's stand sells at the
§5.1 low band (1–3 ea, no rare-ingredient ask). Prefer retagging existing Farmer's
Delight / Ocean's Delight foods when the shape already exists; add New Haven recipes only
where a server role is missing. Every Hearty row passes a Farming Gate (above) so fish
volume never fully displaces farming.

| Working dish | Output strategy | Core inputs | Food band | Why it exists | Balance notes |
|--------------|-----------------|-------------|-----------|---------------|---------------|
| Harbor Fish Stew | retag or add cooking-pot recipe | 2x `#newhaven:common_fish`, tomato sauce, onion | Medium staple | burns common fish into day-one server food | should be easy once farming starts; not a rare dish |
| Dockside Rice Rolls | retag FD roll family or add shapeless/cooking recipe | `#newhaven:ocean_fish`, cooked rice, kelp/seagrass | Medium staple | portable voyage food | make stackable and low-friction for ship trips |
| Lake Supper Bowl | add cooking-pot recipe if no FD equivalent | `#newhaven:freshwater_fish`, potato/carrot, cabbage | Medium staple | inland players still feed the table | lower prestige than ocean/deep foods |
| Baked White Fish Meal | retag baked cod/stuffed fish pattern | `#newhaven:white_fish`, egg, potato, tomato | High hearty | cook's everyday shop plate | farm gate keeps fish volume honest |
| Smoked Catch / Preserved Fish | add smoking/campfire/preservation recipe | any common fish, fuel/salt stand-in if available | Medium staple | winter larder and storage compression | avoid adding spoilage; preservation is convenience/value |
| Kelp Fish Wrap | retag/add roll recipe | `#newhaven:common_fish`, dried kelp, rice/cabbage | Medium staple | sea identity, cheap travel food | good first-session quest candidate |
| Wetland Gumbo | add cooking-pot recipe | `#newhaven:wetland_fish`, mushrooms, rice, onion | High hearty | swamp/wetland identity | wetland fish should be uncommon but not trophy-only |
| Cave Pan Fry | add cooking/campfire recipe | `#newhaven:cave_fish`, mushroom, potato | High hearty | underground food bridge before signature tier | no strong effects here; signature version is Miner's Fry-Up |
| Winter Fish Stew | add winter-larder recipe | common fish, stored root crop, cabbage/onion | High hearty | Winter Table backbone | must not require fresh out-of-season crops |
| Market Fish Crate Meal | add bulk recipe or quest delivery category | 8+ mixed common fish, rice/crops | Feast component | Harvest Feast consumes volume | quest/shop sink, not necessarily a direct edible item |

## Non-Fish Staple Shape

These keep the recipe book from becoming fish-only while preserving the ocean-to-plate
center.

| Recipe family | Main input | Second gate | Design purpose |
|---------------|------------|-------------|----------------|
| Vegetable soup / winter stew | stored roots + cabbage/onion | optional fish or broth | winter food without fresh crops |
| Rice bowls | rice + crop | optional fish/meat/egg | flexible bulk food for chefs |
| Meadow board | seasonal forage + cheese/dairy | honey/fruit | cozy builder food, seasonal luxury |
| Vineyard plate | bread/cheese/fruit | wine/grapes | tavern and feast identity |
| Work meal | grain/rice + protein | Beach Party drink or sauce | long building/Create sessions |

## Launch Non-Fish Matrix

This is the **launch non-fish set**. Non-fish foods keep the table from becoming
monoculture, and they anchor baseline prices: if fish meals beat these too cheaply,
farming loses its job. Each row leans on the Farming Gates (above), so these are also
the winter-larder backstops (TABLE_SPEC §7, priorities 2 and 4).

| Working dish | Output strategy | Core inputs | Food band | Server role | Balance notes |
|--------------|-----------------|-------------|-----------|-------------|---------------|
| Root Cellar Stew | existing vegetable soup or add variant | potato/carrot/beet, cabbage/onion | Medium staple | winter backstop | should be weaker than fish + farm meals but reliable |
| Farmer's Rice Bowl | existing fried rice/mushroom rice bridge | rice, egg/vegetable, optional protein | Medium staple | bulk farm conversion | useful for cooks with crop surplus |
| Cheese Board | Meadow/Vinery plate or add shapeless recipe | cheese, bread, fruit/honey | High hearty | builder/social food | no rare fish gate; cozy luxury |
| Vintner's Plate | Vinery goods + bread/cheese/fruit | wine/grapes, bread, cheese | High hearty / Drink side | tavern identity | prestige but not required progression |
| Autumn Stores Bundle | quest category, not necessarily a single recipe | roots, rice, cabbage, cooked meals | Quest supply | teaches winter prep | measure food supply in days, not just item count |
| Worker's Lunch | existing sandwich/wrap + drink | bread/rice, protein, sauce/drink | High hearty | long Create/build sessions | supports day length without adding permanent Haste |

## Signature Recipe Shape

| Dish | Fish gate | Crop / second gate | Effect direction |
|------|-----------|--------------------|------------------|
| Deep Seafood Platter | halibut, tuna, red grouper, or `#newhaven:deep_fish` | rice/kelp/egg | Water Breathing + Night Vision |
| Sailor's Mess | tuna or `#newhaven:ocean_fish` | Beach Party staple | water travel edge |
| Hearthfire Stew | cold-band fish tag | stored autumn crops | winter comfort / recovery |
| Miner's Fry-Up | shrooma or `#newhaven:cave_fish` | farm staple | Haste + Night Vision |
| Trophy Dish | one named rare fish | Vinery/seasonal/prestige input | long comfort buff, no combat meta |

## Launch Signature Matrix

This is the **locked launch set of ten signature dishes** (plus the Feast Spread, below)
— the recipe-shape side of the concrete effect map in **TABLE_SPEC §4.2**. TABLE_SPEC is
the single source of truth for the exact effect, duration band, and level; **§5.1 owns
the buy/sell prices**. This table owns the *inputs and the recipe reason*. Duration bands
here mirror §4.2: **short ≈ 2:00 / medium ≈ 4:00 / long ≈ 8:00**, level I unless §4.2
says otherwise.

| Dish | Fish gate | Second gate (exact) | Effect (see §4.2) | Band | Who buys it | Balance guardrail |
|------|-----------|---------------------|-------------------|------|-------------|-------------------|
| Deep Seafood Platter | `#newhaven:deep_fish` (`aquaculture:tuna`/`atlantic_halibut`) | egg + `farmersdelight:cooked_rice` + kelp | Water Breathing + Night Vision | short | divers, monument runners | never replaces conduit/potions for long projects |
| Sailor's Mess | `#newhaven:ocean_fish` | `beachparty:coconut_cocktail` | Dolphin's Grace, on water only | short | ship crews | helpful on water, ordinary on land |
| Hearthfire Stew *(winter)* | `cold`-band fish (`aquaculture:atlantic_halibut` / cold `#newhaven:freshwater_fish`) | stored roots + `farmersdelight:cabbage`/onion | Fire Resistance + short Regen | medium | everyone in winter | winter useful, not combat meta |
| Miner's Fry-Up | `#newhaven:cave_fish` (`aquaculture:brown_shrooma`/`red_shrooma`) | mushroom + potato | Haste + Night Vision | medium | miners, Create tunnelers | weaker than beacon/potions; not always-on |
| Wetland Pepperpot | `#newhaven:wetland_fish` (`aquaculture:arapaima`/`tambaqui`) | `farmersdelight:rice` + `tomato_sauce`/onion | short Regen + comfort | short+medium | swamp explorers, cooks | piranha stays novelty, not staple |
| Reef Platter | `#newhaven:reef_fish` (`aquaculture:red_grouper`/`upgrade_aquatic:lionfish`) | `beachparty:coconut_open` + rice | Night Vision + Water Breathing | short | reef/diving trips | lionfish is careful specialty, not broad food |
| Forager's Board *(seasonal)* | none (non-fish) | `meadow:cheese_wheel` + `sweet_berries`/`honey_bottle` | Saturation-lock + slow Regen | long | builders, decorators | no rare fish; seasonal luxury |
| Vintner's Reserve | none (non-fish) | aged wine (`vinery:red_wine`/`cherry_wine`) + `meadow:cheese_wheel` + bread | Resistance + long comfort | short+long | tavern/feast buyers | avoid Strength meta |
| Work Brew *(drink)* | none | `beachparty:cocoa_cocktail` | Haste | short | builders/Create players | drink helper, not automation fuel |
| Trophy Dish | one named one-of catch (`aquaculture:muskellunge`/`arapaima`) | Vinery or seasonal prestige input | long comfort only | long | collectors, market flex | no combat power; high price is the point |

**Feast Spread** (TABLE_SPEC §4.3) is the shared-buff centerpiece: mixed
`#newhaven:common_fish` + a farm bundle (cabbage + roots + `cooked_rice`) + one prestige
component (aged wine or `meadow:cheese_wheel`), served from a Farmer's Delight feast
block; Saturation + Regen to everyone who eats. It is the Harvest Feast quest backbone,
not a solo daily.

## Recipe Data Review Workflow

Run this whenever the mod set changes or before making balance calls for hunger,
stamina, shops, winter, or day length.

| Step | Input | Output | Decision it supports |
|------|-------|--------|----------------------|
| 1. Refresh catalogs | `table/scripts/sync_mods.sh`, `sea/scripts/sync_mods.sh` if needed | fresh `catalog/recipes.md`, `INGREDIENTS.md`, CSVs | current item/recipe universe |
| 2. Filter edibles | `table/catalog/INGREDIENTS.md` categories | edible shortlist by seafood, crops, dishes, drinks | what can enter the food economy |
| 3. Mark staple candidates | recipe inputs containing `#c:foods/safe_raw_fish`, rice, cabbage, onion, tomato, potato | staple/hearty candidates | what can be tag-bridged instead of custom-authored |
| 4. Mark rare gates | named fish, guardian/elder guardian, Vinery specials, Meadow cheese/forage | signature ingredient list | shop demand and quest targets |
| 5. Detect duplicates | same role + same ingredients + same food band | hide/keep/quest-highlight list | JEI readability |
| 6. Assign value bands | each important food row gets Low/Medium/High/Signature/Feast | balance table | hunger and stamina tuning |
| 7. Assign pressure hooks | winter, voyage, diving, mining, building, feast, market | server-pressure map | day length, quest, shop, and survival tuning |
| 8. Prototype truth pass | JEI or `/data` dump from running server | exact hunger/saturation/effects | final numeric balancing |

Recommended CSV columns for a later `FOOD_BALANCE.csv` or generated markdown view:

| Column | Purpose |
|--------|---------|
| `item_id` | exact output item |
| `name` | readable item name |
| `source_mod` | mod ownership |
| `recipe_type` | crafting, cooking pot, smoking, drink mixing, serving, etc. |
| `inputs` | flattened input ids/tags |
| `tier` | Fuel, Staple, Hearty, Signature, Feast, Drink, Utility |
| `supply_source` | fish, farm, animal, forage, vineyard, loot, shop |
| `scarcity_gate` | none, crop, season, named fish, expedition, prestige |
| `food_band` | Low, Medium, High, Signature, Feast |
| `hunger` | prototype truth value, blank until known |
| `saturation` | prototype truth value, blank until known |
| `effects` | prototype truth value, blank until known |
| `pressure_hook` | winter, voyage, diving, mining, building, market, quest |
| `jei_action` | show, hide duplicate, quest-highlight, tag-bridge |
| `balance_note` | concise reason for any tweak |

## Balance Questions By System

Use these questions to make sure food balance is driving the rest of the server, not
being tuned in isolation.

| System | Question | Recipe-book signal | Action if wrong |
|--------|----------|--------------------|-----------------|
| Hunger | Do players eat prepared meals because they feel better, not because raw food is useless? | staples and hearty foods are convenient, raw food remains emergency | adjust recipe value or raw/cooked gap |
| Day length | Does a longer day make voyages/building pleasant without requiring permanent food buffs? | portable staples + short drinks cover sessions | shorten drink effects or improve staple portability |
| Winter | Can players complete winter from fish + stored food? | Winter Table has multiple fish/stored-crop paths | add winter stew/preserved fish paths or soften winter |
| Stamina | If retained, does stamina increase meal demand without annoying casual play? | hearty/signature foods support recovery but staples still work | lower stamina drain or widen staple effects |
| Shops | Does a rare fish have an obvious buyer? | each named rare gate maps to a dish/shop ask | add dish sink or downgrade fish from rare economy |
| Fishing volume | Can chestfuls of common fish leave inventory quickly? | common fish tags feed several bulk recipes | add tag bridge or bulk recipe |
| Farming | Does cooking still need farmers? | best everyday foods require rice/sauce/eggs/cabbage | add farm gates to strong fish recipes |
| Loot | Do structures/crates flood ingredients that should come from fishing/farming? | rare gates are not common loot | adjust Lane 05 loot tables |
| Create | Does automation serve kitchens without replacing cooks? | Slice & Dice/Central Kitchen automate staples, not rare signatures | keep signature gates manual or ingredient-limited |
| Quests | Do quests teach loops without locking roles? | quest categories accept tags and multiple dish options | broaden accepted foods |

## Duplicate And JEI Policy

Do not hide foods just because they are similar. Hide or de-emphasize only when the
choice creates noise without a meaningful role.

| Case | Default action | Reason |
|------|----------------|--------|
| Same ingredients, same value, same role | hide one duplicate | reduces JEI noise |
| Same ingredients, different role/effect | keep both | useful distinction |
| Same dish fantasy, different supply source | keep if it supports different playstyles | fish/farm/forage diversity is good |
| Low-value raw/simple foods | show unless overwhelming | players need to understand the raw-to-cooked gap |
| Signature dishes | always show and quest-highlight | these drive demand |
| Decor or non-food misclassified as food | ignore or hide if JEI-noisy | catalog classifier is heuristic |

## Authoring Priority

Do this in order. Stop once launch has enough coverage; do not fill every possible
cell just because the matrix exists.

| Priority | Work | Done when |
|----------|------|-----------|
| 1 | Tag bridge common Aquaculture fish into existing FD/Ocean's Delight recipes | common fish becomes useful food with no fillet chore |
| 2 | Add 4-6 staple/hearty bulk recipes | common fish, rice, and crops have obvious sinks |
| 3 | Add 6-8 signature recipes | each core activity has one food worth buying |
| 4 | Add Winter Table paths | winter is playable from fish + stored food |
| 5 | Add Harvest Feast path | server quest consumes fish + crops + prestige component |
| 6 | Run duplicate/JEI pass | recipe book is readable in JEI |
| 7 | Tune exact values after prototype truth dump | hunger/saturation/effects are confirmed, not guessed |

## Quest And Shop Planning Matrix

Use this to connect recipe planning to multiplayer balance. Each quest/shop hook should
name categories first and exact item IDs second, so the book survives mod churn.

| Hook | Accepts | Teaches / balances | Avoid |
|------|---------|--------------------|-------|
| Sea to Plate | one staple fish meal + one crop gate | fish becomes food through cooking, not raw spam | requiring rare fish early |
| Autumn Stores | roots, rice, cabbage, cooked staple meals | stockpile before winter | fresh-only or season-locked ingredients |
| Winter Table | winter fish stew, preserved fish, stored crop meals | winter is harsh but fair | greenhouse-only or out-of-season crops |
| Harvest Feast | mixed fish + crops + Feast/Signature component | whole supply chain at once | single-player grind item dump |
| Rare Catch Shop Ask | named rare fish | rare fish gets a price | asking for fish with no dish sink |
| Cook's Daily Stock | staple/hearty meals | cook can supply normal play | too many unique SKUs |
| Diver Prep Stand | Deep Seafood Platter ingredients or finished dish | expeditions need preparation | making buffs mandatory for shallow water |
| Work Crew Stand | Work Brew + hearty meals | long builds/rail/Create work | permanent Haste economy |

## Final Recipe-Book Assembly Checklist

- Keep existing Farmer's Delight and Ocean's Delight recipes where they already match
  the food economy.
- Add tag bridges so Aquaculture fish can enter staple recipes without a fillet chore.
- Add a small number of New Haven staple recipes that intentionally consume multiple
  common fish plus farm inputs.
- Add a small number of signature recipes with named rare fish, seasonal produce, or
  vineyard/prestige gates.
- Hide or de-emphasize duplicate foods in JEI only after the full recipe set is visible.
- Preserve the raw-to-cooked value gap: raw fish and raw crops should not rival meals.
- Make Winter Table completable from fish plus stored food alone.
- Make Harvest Feast require fish, crops, and at least one signature/prestige component.

## Other Recipe-Book Integrations To Track

| Lane / mod | Integration | Why it matters |
|------------|-------------|----------------|
| Lane 03 / Farmer's Delight | Core cooking-pot recipes and feast-table serving | main recipe book backbone |
| Lane 03 / Cooking for Blockheads | Kitchen UX should see New Haven recipes | chef can process bulk food sanely |
| Lane 03 / Ocean's Delight | Sea-to-plate recipes | direct bridge for ocean ingredients |
| Lane 03 / Beach Party | coastal drinks and Sailor's Mess inputs | ship-trip and social food identity |
| Lane 03 / Meadow | seasonal forage and comfort dishes | Forager's Board and seasonal scarcity |
| Lane 03 / Vinery | wine/prestige gate | feast goods and Trophy Dish inputs |
| Lane 04 / Slice & Dice, Central Kitchen | optional automation of Farmer's Delight recipes | Create serves the kitchen, not the reverse |
| Lane 06 / Hearthfolk stands | buying/selling rare fish and prepared meals | turns rare fish into priced demand |
| Lane 08 / FTB Quests | Sea to Plate, Winter Table, Harvest Feast | recipe book teaches the loop |
| Lane 11 / Stamina or food-pressure mods | tune only after food values are known | prepared meals should matter without becoming mandatory |
| Lane 05 / loot and structures | avoid flooding rare ingredients through loot | protects fishing and chef economy |
| Lane 09 / JEI + AppleSkin | recipe visibility and food value visibility | required for a large recipe book |

## Open Checks

- Confirm Aquaculture fish tags in a running prototype; the current catalogs are heuristic.
- Confirm whether Aquaculture Delight is worth adding or whether tags/KubeJS are simpler.
- Confirm the 1.21.1 food-effect surface for signature dish effects.
- Keep rare fish, crate rewards, and structure loot aligned so no non-fishing source
  floods the chef-special ingredients.
