# Approved gameplay additions

The 2026-10-20 research pass led to the following implementation. Coastal tides remain deferred. This change prepares a candidate; it does not authorize production promotion.

## Content and exact pins

- JEI **19.39.0.372 / zHNxmOqp** now runs on both sides. Its pinned transfer handler requires server packet handlers for normal inventory recipe autofill. Keep client and loader versions unchanged; cheat settings are unrelated.
- Naturalist **2.0.2 / 5VOUtmLM** supplies `naturalist:fat`. Two shapeless recipes consume one fat plus one string for one vanilla candle, or one fat plus one stick for four vanilla torches. The torch yield equals charcoal. Existing recipes remain available; acquiring fat unlocks the new recipes in the recipe book.
- Corn Delight **1.2.10-1.21.1 / JtT5ioNz** and Mysterious Mountain Lib **1.2.15-1.21.1 / o49zOLis** are pinned on both sides. Retain Farmer’s Delight **1.3.2 / GbNuOZ4S**. The client pin verifier must reject any resolver downgrade or duplicate dependency.
- Design n’ Decor **2.2b / uQsIRky8** carries forward the existing addition. Retain Blocks & Bogies **1.0.6 / pYKBpa97**, server Create **6.0.10-nh1**, and stock client Create **6.0.10 / UjX6dr61**. Skip Extended Bogeys Borked’s incompatible 1.20.1/Create 0.5 generation; no extra decor addon is added.

## Corn starts through chest loot and player farming

World generation is deferred: `corn_delight-common.toml` sets `general.genCornFarm=false`, disabling village farms; the existing crops datapack overrides `corn_delight:wild_corn` with `neoforge:none`, disabling its wild-crop biome modifier. Registered features remain inert so a later explicit worldgen decision can enable them without an upstream jar fork. No regeneration or retro-generation is performed.

The exact Corn jar already appends corn/seeds to vanilla village-house and shipwreck-supply tables using MMLib global loot modifiers. Lootr 1.11.38.123 (`rxFmYTxd`) resolves the container’s original loot table for each player through normal server loot filling; no new parallel loot roll or whole-table replacement is added. Newly generated personal inventories for those tables can obtain corn or seeds in existing terrain. Already generated inventories are not replenished, and other Lootr chest table families do not automatically gain corn. Corn can be crafted into seed; normal upstream trader offers remain intact.

Summer/autumn block and item entries are added to New Haven’s replacement Serene Seasons tags. Spring/winter growth pauses follow the existing fertility policy. Corn is a two-block, pass-through crop: suitable for testing a visual maze, not an impassable wall. Catch-up/yield/diet rebalancing is left unchanged.

## Local dolphin deterrence

The server attaches one priority-0 flee goal to both thrasher variants, independently of the boat-hunt toggle. Living in-water dolphins acquire fear within a **12-block 3D sphere**; a remembered qualifying dolphin retains fear until it leaves **16 blocks**, dies, leaves water or unloads. Named, captive, baby and repopulation-seeded dolphins qualify, with no line-of-sight requirement. Spawning and density are unchanged. A captive dolphin can create a lasting local refuge.

Fear owns MOVE/LOOK/TARGET, interrupts conflicting goals, clears living and sonar detection targets, releases already grabbed victims and blocks new grabs. A lowest-priority mount handler explicitly overrides Upgrade Aquatic 7.0.1’s survival-player dismount lock during fear. Boat acquisition, continuation and final ram each recheck deterrence; a damage backstop closes attack-tick races. Dolphins do not retaliate against these variants while in water.

Escape uses the thrasher’s own water navigation, checks submerged collision clearance, samples at most eight endpoints per ten-tick replan, and prefers increasing minimum separation from the observed dolphins. Large mobs may receive a partial A* path: it is accepted only when its actual end increases separation and all nodes pass water/clearance checks. Trapped thrashers remain unable to hunt while fear applies. No teleporting, chunk tickets, persistent fear state, biome-wide safety flag or spawn suppression is introduced. The existing clear-day targetless-thrasher cull still applies.

Defaults live in `[thrasher_dolphin]` in Core and its complete server override: enabled, radius 12, exit radius 16, flee speed 1.5, panic speed 1.8 within six blocks. Feature-off restores prior aggression. The shipped Core jar has no typed UA API dependency; an optional string-targeted mixin supplies detection-point cleanup. The exact UA **7.0.1 / 3ZycbXog** and Blueprint **8.1.1 / LMGtMapI** are included in the development/GameTest runtime.

## Validation and release gates

Run `mise run setup`, `mise run doctor`, `mise run check` and `mise run mod:check newhaven-core`. The normal Core GameTest gate includes four focused real-UA tests: both-variant spherical boundaries/hysteresis and rejoin attachment; both-variant targeting/damage/grab/boat protection; and underwater retreat for each body size. They use a disposable 36×36 water basin and do not alter shared worlds.

Before shipping, the ordinary beta/client-join gate still must prove the exact full candidate. Keep the manual acceptance pass short and specific:

1. Non-OP survival JEI autofill in player crafting and a crafting table, including a New Haven vanilla-type recipe, missing ingredients and one max-transfer case.
2. Fat crafting and recipe unlocks; normal torch/candle recipes and candle dyeing still work.
3. Distinct players opening supported Lootr tables obtain independent rolls; existing personal inventories remain unchanged. No wild corn or village corn farms appear in newly explored test chunks. Dense planting, both crop halves, harvest, seasonal pause, bonemeal/rich soil and first-person maze visibility work as intended.
4. DnD startup, block/recipe/rendering and persistence; BnB train style selection, assembly/movement/disassembly with the pinned railway addons.
5. Dolphins arriving mid-charge or mid-thrash, blocked escape routes, narrow great-thrasher passages, multiple pods, removal/unloading, boat-hunt disabled, feature disabled, and existing dawn culling. No new dolphin population or ocean-wide safe state.

This is a mixed mod/config/client/data candidate and carries pack version **0.4.0-midsummer.24**. Classify the complete diff against each runtime; do not treat its recipes as a route to promote the Java changes through a warm reload. Production requires explicit artifact promotion and exact compatibility proof. Automatic declarative-data delivery remains off.

Primary version evidence: [Corn](https://api.modrinth.com/v2/version/JtT5ioNz), [MMLib](https://api.modrinth.com/v2/version/o49zOLis), [Naturalist](https://api.modrinth.com/v2/version/5VOUtmLM), [JEI](https://api.modrinth.com/v2/version/zHNxmOqp), [DnD](https://api.modrinth.com/v2/version/uQsIRky8), [BnB](https://api.modrinth.com/v2/version/pYKBpa97), [Upgrade Aquatic](https://api.modrinth.com/v2/version/3ZycbXog), [Blueprint](https://api.modrinth.com/v2/version/LMGtMapI), [Lootr](https://api.modrinth.com/v2/version/rxFmYTxd). Configuration keys, loot paths and the dismount handler were also inspected directly in these pinned release jars.
