package com.newhaven.core;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server config for the four New Haven world behaviors. Every feature is individually gated so a
 * problem in one (e.g. the snow mixin) can be turned off without losing the others.
 */
public final class NewHavenCoreConfig {

    public static final ModConfigSpec SPEC;

    // catch-up
    public static final ModConfigSpec.BooleanValue CATCHUP_ENABLED;
    public static final ModConfigSpec.DoubleValue CATCHUP_ANIMAL_MULT;
    public static final ModConfigSpec.IntValue CATCHUP_MAX_TICKS;

    // hibernation
    public static final ModConfigSpec.BooleanValue HIBERNATION_ENABLED;

    // rest
    public static final ModConfigSpec.BooleanValue REST_ENABLED;
    public static final ModConfigSpec.IntValue REST_BUFF_SECONDS;

    // snow
    public static final ModConfigSpec.BooleanValue SNOW_RESTRICT;

    // drops require a killer
    public static final ModConfigSpec.BooleanValue DROPS_REQUIRE_KILLER;

    // tree-log migration
    public static final ModConfigSpec.BooleanValue TREE_MIGRATION_ENABLED;

    // thrasher boat hunt
    public static final ModConfigSpec.BooleanValue THRASHER_BOAT_HUNT_ENABLED;
    public static final ModConfigSpec.DoubleValue THRASHER_BOAT_HUNT_RANGE;
    public static final ModConfigSpec.DoubleValue THRASHER_BOAT_HUNT_SPEED;

    // thrasher weather gate
    public static final ModConfigSpec.BooleanValue THRASHER_WEATHER_GATE_ENABLED;

    // predator aggro range (tighten how far Naturalist predators notice/target the player)
    public static final ModConfigSpec.BooleanValue PREDATOR_AGGRO_ENABLED;
    public static final ModConfigSpec.DoubleValue PREDATOR_AGGRO_FOLLOW_RANGE;

    // fish predator peace
    public static final ModConfigSpec.BooleanValue FISH_PREDATOR_PEACE_ENABLED;

    // tree-artifact cleanup
    public static final ModConfigSpec.BooleanValue TREE_CLEANUP_ENABLED;
    public static final ModConfigSpec.IntValue TREE_CLEANUP_VERSION;
    public static final ModConfigSpec.IntValue TREE_CLEANUP_SUPPORT_RADIUS;

    // wildlife repopulation
    public static final ModConfigSpec.BooleanValue REPOP_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_VERSION;
    public static final ModConfigSpec.DoubleValue REPOP_SPAWN_CHANCE;
    public static final ModConfigSpec.IntValue REPOP_TARGET_PER_CHUNK;
    public static final ModConfigSpec.IntValue REPOP_REWILD_DAYS;

    // passive over-population thinning (water + ambient categories)
    public static final ModConfigSpec.BooleanValue REPOP_THIN_PASSIVE_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_CAP_WATER_CREATURE;
    public static final ModConfigSpec.IntValue REPOP_CAP_WATER_AMBIENT;
    public static final ModConfigSpec.IntValue REPOP_CAP_AMBIENT;

    // chunky auto-pause
    public static final ModConfigSpec.BooleanValue CHUNKY_AUTOPAUSE_ENABLED;
    public static final ModConfigSpec.IntValue CHUNKY_AUTOPAUSE_RESUME_DELAY;

    // buff suppression (neutralize other mods' hardcoded buffs, items stay intact)
    public static final ModConfigSpec.BooleanValue BUFF_SUPPRESSION_ENABLED;
    public static final ModConfigSpec.BooleanValue SUPPRESS_BEACHPARTY;
    public static final ModConfigSpec.BooleanValue SUPPRESS_CRITTERSANDCOMPANIONS;

    // zombie reinforcement nerf
    public static final ModConfigSpec.BooleanValue ZOMBIE_REINFORCEMENT_NERF_ENABLED;
    public static final ModConfigSpec.DoubleValue ZOMBIE_REINFORCEMENT_CHANCE_MULT;

    // partial bonemeal on crops (nudge, not a skip)
    public static final ModConfigSpec.BooleanValue BONEMEAL_PARTIAL_ENABLED;
    public static final ModConfigSpec.IntValue BONEMEAL_CROP_STAGES_PER_USE;

    // funnel tree propagation to Dynamic Trees seeds ("nuts") -- strip sapling drops
    public static final ModConfigSpec.BooleanValue SAPLING_DROPS_DISABLED;

    // Vinery grapevine-stem rebalance (the trellis posts, not the bushes)
    public static final ModConfigSpec.BooleanValue VINERY_STEM_TWEAKS_ENABLED;
    public static final ModConfigSpec.BooleanValue VINERY_STEM_SINGLE_PLACE;
    public static final ModConfigSpec.IntValue VINERY_STEM_GROW_PERCENT_PER_TICK;
    public static final ModConfigSpec.IntValue VINERY_STEM_YIELD_DIVISOR;
    public static final ModConfigSpec.DoubleValue VINERY_STEM_LEAF_SPREAD_CHANCE;

    // in-world calendar surfaces (year / day / season)
    public static final ModConfigSpec.BooleanValue CALENDAR_ENABLED;
    public static final ModConfigSpec.BooleanValue CALENDAR_JOIN_MESSAGE;
    public static final ModConfigSpec.BooleanValue CALENDAR_DAILY_ACTIONBAR;
    public static final ModConfigSpec.BooleanValue CALENDAR_SEASON_ANNOUNCE;

    // pack event channel: in-game commands -> events.jsonl -> sidecar handlers
    public static final ModConfigSpec.BooleanValue EVENTS_ENABLED;
    public static final ModConfigSpec.IntValue EVENTS_MAX_LENGTH;

    // in-game /feedback -> event channel (sidecar files each as a GitHub issue)
    public static final ModConfigSpec.BooleanValue FEEDBACK_ENABLED;
    public static final ModConfigSpec.IntValue FEEDBACK_MAX_LENGTH;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Chunk-load growth catch-up: crops and baby animals advance to the current in-game",
                "time when their chunk reloads, so a farm progresses whether or not you were standing there.");
        b.push("catchup");
        CATCHUP_ENABLED = b
                .comment("Master switch for chunk-load catch-up.")
                .define("enabled", true);
        CATCHUP_ANIMAL_MULT = b
                .comment("Multiplier applied to baby aging / breed-cooldown catch-up. Mirror Tempo's",
                        "animals.baby_growth so catch-up matches live growth (pack default 0.3).")
                .defineInRange("animal_growth_multiplier", 0.3, 0.0, 1000.0);
        CATCHUP_MAX_TICKS = b
                .comment("Cap on simulated random-ticks per crop on reload (keeps a huge time gap cheap;",
                        "a crop only needs a few dozen ticks to reach full growth anyway).")
                .defineInRange("max_random_ticks_per_crop", 512, 1, 100000);
        b.pop();

        b.comment("Full hibernation: when the server has zero players online, skip all world simulation",
                "(dayTime, entities, random ticks) so the season + catch-up clocks pause and the box idles.");
        b.push("hibernation");
        HIBERNATION_ENABLED = b
                .comment("Master switch for empty-server hibernation.")
                .define("enabled", true);
        b.pop();

        b.comment("Rest: beds are usable at any time of day (time never skips), and lying down grants a",
                "gentle Well Rested buff once per in-game day.");
        b.push("rest");
        REST_ENABLED = b
                .comment("Master switch for lie-down-anytime + the Well Rested buff.")
                .define("enabled", true);
        REST_BUFF_SECONDS = b
                .comment("Duration of the Well Rested buff (Regeneration only — rest heals but does not feed),",
                        "in seconds.")
                .defineInRange("well_rested_seconds", 30, 1, 6000);
        b.pop();

        b.comment("Snow: keep the winter snowfall look, but only let snow layers / ice accumulate in",
                "biomes tagged #newhaven_core:accumulates_snow (genuinely snowy biomes).");
        b.push("snow");
        SNOW_RESTRICT = b
                .comment("When true, snow-layer + ice placement is cancelled outside the snow-biome tag.")
                .define("restrict_to_snow_biomes", true);
        b.pop();

        b.comment("Drops only from a real kill (classic pre-1.0 behavior): a mob drops loot only when a",
                "player, mob, or projectile shooter is responsible for its death. Attacker-less deaths",
                "(suffocation, drowning, fall, cactus, sun-burn) drop nothing — this is what keeps rivers",
                "and fresh chunks from filling with floating fish, arrows, and bones from mobs that spawned",
                "and died on their own. Players are always exempt so their inventory still drops.");
        b.push("drops");
        DROPS_REQUIRE_KILLER = b
                .comment("When true, a mob killed with no responsible entity drops no items.")
                .define("require_killer", true);
        b.pop();

        b.comment("Tree-log migration: when a chunk loads, any Dynamic Tree whose placed trunk is a",
                "different wood than its species now maps to (because a species was repointed to another",
                "log) is transformed in place to the correct family — trunk rebuilt at the same shape,",
                "leaves re-skinned — so existing trees drop/look right without replanting. One-time per",
                "tree, spread lazily as the world is explored.");
        b.push("tree_log_migration");
        TREE_MIGRATION_ENABLED = b
                .comment("Master switch for the on-chunk-load tree-log migration.")
                .define("enabled", true);
        b.pop();

        b.comment("Tree-artifact cleanup: on a chunk's first visit, delete floating tree debris left by",
                "worldgen — Dynamic Trees branch fragments with no trunk under them (the bare 'sticks in",
                "the sky', mostly baobab) and leaf clusters that are neither sitting on the ground nor",
                "within reach of a real trunk. A branch is removed only when its connected wood is not",
                "anchored to the ground; a leaf cluster only when it is neither grounded (so bushes are",
                "safe) nor within 'support_radius' of a log or a grounded branch (so canopies and their",
                "gappy fringes are safe). Only leaf/branch blocks are ever touched — never terrain,",
                "structures, or player builds — and components that reach an unloaded neighbour chunk are",
                "kept, so a tree straddling a chunk border is never half-deleted. One-time per chunk.");
        b.push("tree_cleanup");
        TREE_CLEANUP_ENABLED = b
                .comment("Master switch for the on-chunk-load floating-tree-artifact cleanup.")
                .define("enabled", true);
        TREE_CLEANUP_VERSION = b
                .comment("Cleanup ruleset version. A chunk sweeps when its stored version is lower than this,",
                        "then stamps it. 0 = inert (nothing is ever removed). Bump to re-sweep the whole world.")
                .defineInRange("ruleset_version", 1, 0, 1_000_000);
        TREE_CLEANUP_SUPPORT_RADIUS = b
                .comment("How far (blocks, Chebyshev) a leaf may be from a trunk (log or grounded branch) and",
                        "still count as supported. Matches vanilla leaf-decay reach; larger keeps more fringe.")
                .defineInRange("support_radius", 6, 1, 16);
        b.pop();

        b.comment("Thrasher boat hunt: a thrasher (Upgrade Aquatic) also detects a PLAYER-OCCUPIED vanilla",
                "boat / chest boat, swims to it, and rams the rider out into the water — where the thrasher's",
                "own sonar grab then takes over. The boat survives. Small Ships use a different entity class",
                "and are unaffected. Apex-predator exception to the pack's no-combat-on-water rule; since",
                "thrashers only spawn at night, this danger is effectively night-only.");
        b.push("thrasher_boat_hunt");
        THRASHER_BOAT_HUNT_ENABLED = b
                .comment("Master switch. When off, thrashers ignore boats (stock Upgrade Aquatic behavior).")
                .define("enabled", true);
        THRASHER_BOAT_HUNT_RANGE = b
                .comment("How far (blocks) a thrasher detects an occupied boat.")
                .defineInRange("detection_range", 40.0, 4.0, 128.0);
        THRASHER_BOAT_HUNT_SPEED = b
                .comment("Swim-speed multiplier while charging a boat. Kept above 1.0 so the longer",
                        "detection range actually lands — a slow thrasher just trails a moving boat forever.")
                .defineInRange("charge_speed", 1.5, 0.1, 5.0);
        b.pop();

        b.comment("Thrasher weather gate: restrict wild thrasher / great-thrasher spawns to night OR an",
                "active thunderstorm — open water is only dangerous when it should be. Upgrade Aquatic's",
                "\"Thrasher daytime spawn chance\" is set to 1.0 (config-overrides/upgrade_aquatic-common.toml)",
                "so every daytime spawn attempt reaches this gate; clear-daytime spawns are then cancelled",
                "and stormy-daytime spawns are kept. COUPLING: with this gate OFF while that chance is 1.0,",
                "thrashers spawn around the clock — turn the chance back to 0.0 if you disable the gate.");
        b.push("thrasher_spawn");
        THRASHER_WEATHER_GATE_ENABLED = b
                .comment("When true, wild thrashers only spawn at night or during a thunderstorm.")
                .define("weather_gate", true);
        b.pop();

        b.comment("Predator aggro range: Naturalist's bears notice and target the player from their default",
                "follow range (well past melee), which reads as \"charged from across the clearing\" in a cozy",
                "pack. On spawn, each matched predator's FOLLOW_RANGE attribute is clamped to 'follow_range'",
                "blocks so it only reacts once you are close. This changes how far a bear DETECTS a target, not",
                "whether it is neutral — a provoked bear (hit, or near cubs) still fights back. The matched set",
                "is a constant in PredatorAggroEvents (ships bears-only); matched by entity id, so this is a",
                "no-op when Naturalist is absent.");
        b.push("predator_aggro");
        PREDATOR_AGGRO_ENABLED = b
                .comment("Master switch. When off, predators keep Naturalist's stock detection range.")
                .define("enabled", true);
        PREDATOR_AGGRO_FOLLOW_RANGE = b
                .comment("FOLLOW_RANGE (blocks) forced onto each matched predator at spawn. Vanilla land mobs",
                        "sit near 16; Naturalist bears higher. Lower = they notice you only when closer.")
                .defineInRange("follow_range", 12.0, 4.0, 64.0);
        b.pop();

        b.comment("Fish predator peace: keep predatory mobs (Upgrade Aquatic pike, Naturalist anglerfish,",
                "and the like) in the world but stop them killing the passive fish population, so rivers and",
                "oceans don't fill with dying fish. On spawn, a non-otter mob's water-animal target goals are",
                "stripped (it no longer hunts fish), and as a backstop any remaining mob damage to a fish is",
                "cancelled. Otters (the one intended fish-eater) and players can always catch fish; goals that",
                "hunt land mobs or players are untouched, and environmental death is unaffected.");
        b.push("fish_predator_peace");
        FISH_PREDATOR_PEACE_ENABLED = b
                .comment("Master switch. When off, predatory mobs hunt and kill fish as their own mods intend.")
                .define("enabled", true);
        b.pop();

        b.comment("Wildlife repopulation: the world was pre-generated (Chunky), which skips the one-time",
                "worldgen animal spawn — so land animals (the CREATURE category: sheep, cow, deer, bears)",
                "are nearly absent, while bugs and water life self-populate. On a chunk's first player visit",
                "this clears its WILD land animals and replays the biome's worldgen creature spawn once, so",
                "each visited chunk ends with one authentic population (tamed/named/owned animals are spared;",
                "a biome with an empty creature list gets nothing). The same first visit also THINS the",
                "self-populating categories (water life, bugs/bats) down to a per-chunk cap — see below —",
                "so pre-gen-era otter rafts and fish shoals frozen into visited chunks are trimmed instead",
                "of left to pile up. Bumping 'ruleset_version' re-seeds + re-thins every chunk on next load.");
        b.push("repopulation");
        REPOP_ENABLED = b
                .comment("Master switch for chunk-load wildlife repopulation.")
                .define("enabled", true);
        REPOP_VERSION = b
                .comment("Repopulation ruleset version. A chunk seeds when its stored version is lower than",
                        "this, then stamps it. 0 = inert (nothing ever seeds). Bump to re-seed the whole world.")
                .defineInRange("ruleset_version", 1, 0, 1_000_000);
        REPOP_SPAWN_CHANCE = b
                .comment("Per-chunk chance the seeding pass fires at all. 1.0 = every visited chunk gets one",
                        "faithful worldgen roll (natural density); lower = sparser. Ships player-ready at 0.35;",
                        "tune live without a restart via '/repopcal chance <0..1>' (session value), then bake the",
                        "chosen number here. NOTE the biome's own creature-probability adds further sparsity, so",
                        "0.35 is roughly a third of natural density — 1.0 is the faithful clean-and-replace value.")
                .defineInRange("spawn_chance", 0.35, 0.0, 1.0);
        REPOP_TARGET_PER_CHUNK = b
                .comment("Skip a chunk that already holds this many OWNED land animals (tamed/named/leashed —",
                        "so a player's herd or farm is never disturbed). Vanilla creature cap is 10 per chunk.")
                .defineInRange("target_creatures_per_chunk", 4, 1, 10);
        REPOP_REWILD_DAYS = b
                .comment("RESERVED — re-wild-on-abandonment is deferred to a future version; this value has no",
                        "effect yet. (When enabled: in-game days a chunk must have been unloaded before a return",
                        "tops it up, so only long-abandoned frontier refreshes.)")
                .defineInRange("rewild_after_days", 6, 1, 1000);
        REPOP_THIN_PASSIVE_ENABLED = b
                .comment("Thin the self-populating categories on a chunk's first visit. Unlike land animals",
                        "(which were absent and get ADDED), water life and bugs/bats OVER-populate: they spawn",
                        "continuously and freeze into every chunk you pass, so visited rivers/oceans accumulate",
                        "otter rafts and fish shoals far past a natural density. When true, the first visit",
                        "discards each category's WILD members beyond its per-chunk cap (owned/named/leashed/",
                        "tamed spared). This runs on EVERY first visit regardless of 'spawn_chance' — it removes",
                        "excess, it never adds — so already-frozen gluts are trimmed the moment you return.")
                .define("thin_passive_overpopulation", true);
        REPOP_CAP_WATER_CREATURE = b
                .comment("Max WILD WATER_CREATURE per chunk after a first visit (otters, squid, dolphins,",
                        "koi, nautilus, thrashers, whales). Excess is discarded; continuous spawning refills",
                        "to the live cap over time. Live-tune via '/repopcal cap watercreature <n>'.")
                .defineInRange("cap_water_creature_per_chunk", 4, 0, 64);
        REPOP_CAP_WATER_AMBIENT = b
                .comment("Max WILD WATER_AMBIENT per chunk (cod, salmon, tropical fish, pufferfish, and the",
                        "modded fish). Higher than water-creature because fish naturally shoal. Live-tune via",
                        "'/repopcal cap waterambient <n>'.")
                .defineInRange("cap_water_ambient_per_chunk", 8, 0, 64);
        REPOP_CAP_AMBIENT = b
                .comment("Max WILD AMBIENT per chunk (bats + the Critters&Companions / Naturalist bugs).",
                        "Live-tune via '/repopcal cap ambient <n>'.")
                .defineInRange("cap_ambient_per_chunk", 6, 0, 64);
        b.pop();

        b.comment("Chunky Auto-Pause: pregeneration runs ONLY while the server is empty. It pauses the",
                "moment a player joins and resumes after the server has stayed empty for the resume delay",
                "(so a quick disconnect/reconnect doesn't thrash it). While empty with a live pregen task,",
                "hibernation yields just enough to drive chunk generation — time, seasons, crops, weather",
                "and mob spawning stay frozen; only chunks generate. No-op if Chunky isn't installed.");
        b.push("chunky_autopause");
        CHUNKY_AUTOPAUSE_ENABLED = b
                .comment("Master switch for pause-on-join / resume-when-empty and the hibernation pregen yield.")
                .define("enabled", true);
        CHUNKY_AUTOPAUSE_RESUME_DELAY = b
                .comment("Seconds the server must stay empty before pregen resumes (anti rejoin-spam debounce).")
                .defineInRange("resume_delay_seconds", 300, 0, 86400);
        b.pop();

        b.comment("Buff suppression: neutralize hardcoded, non-configurable buffs baked into other mods'",
                "items while leaving those items fully intact (still craftable, wearable, rendered). New",
                "Haven's balance treats these curios/hats as cosmetic. Suppressed here (items keep working,",
                "only the effect is removed): Beachparty's Completionist Banner (Water Breathing aura), Crocs",
                "(walk-on-water), Beach Hat + Sunglasses (fire-damage reduction), Swim Wings (fall-damage +",
                "double-jump), Rubber Rings (swim-speed + float), Trunks/Bikini (swim-speed); and Critters &",
                "Companions' Acorn Hat (+4 max health -- the base 1 armor point is kept). No-op if a mod is",
                "absent. Mixin-based suppressions degrade to a harmless no-op on any signature mismatch.");
        b.push("buff_suppression");
        BUFF_SUPPRESSION_ENABLED = b
                .comment("Master switch for all buff suppression below.")
                .define("enabled", true);
        SUPPRESS_BEACHPARTY = b
                .comment("Suppress Beachparty's hardcoded curio/banner buffs (items stay intact).")
                .define("suppress_beachparty", true);
        SUPPRESS_CRITTERSANDCOMPANIONS = b
                .comment("Strip the Acorn Hat's +4 max-health modifier (keeps its 1 base armor point).")
                .define("suppress_crittersandcompanions", true);
        b.pop();

        b.comment("Zombie reinforcement nerf: on HARD difficulty a hurt zombie rolls once per hit to summon",
                "another zombie (vanilla SPAWN_REINFORCEMENTS_CHANCE — base 0..0.1, but the rare 'leader'",
                "zombie carries +0.5..0.75, pushing it near-certain), which snowballs a single fight into the",
                "night swarm. This scales the per-hit chance so reinforcements still happen, far less often.",
                "Only HARD reinforces at all (Normal/Easy never do), so this leaves Normal/Easy untouched.");
        b.push("zombie_reinforcement");
        ZOMBIE_REINFORCEMENT_NERF_ENABLED = b
                .comment("Master switch. When off, vanilla reinforcement behavior is unchanged.")
                .define("enabled", true);
        ZOMBIE_REINFORCEMENT_CHANCE_MULT = b
                .comment("Multiplier applied to the per-hit reinforcement chance. 1.0 = vanilla, 0.5 = half,",
                        "0.0 = never reinforce. Pack default 0.25 (a quarter of vanilla — 'way nerfed').")
                .defineInRange("chance_multiplier", 0.25, 0.0, 1.0);
        b.pop();

        b.comment("Partial bonemeal on crops: vanilla bonemeal jumps a crop forward a random 2-5 growth",
                "stages, which skips the pack's slow-growth time-gate outright (a stack of bones = instant",
                "fields). This caps how many stages a single bonemeal advances a crop. Every tilled crop --",
                "vanilla wheat/carrots/potatoes/beetroots and Farmer's Delight cabbage/onion/tomato/",
                "rice-panicles all extend CropBlock -- is covered by one hook. Bonemeal still works and is",
                "still consumed; it is a nudge, not a skip. Fruit/berry bushes and other non-CropBlock",
                "growables are unaffected (they do not compound, so they need no cap).");
        b.push("bonemeal");
        BONEMEAL_PARTIAL_ENABLED = b
                .comment("Master switch for capping bonemeal growth on crops.")
                .define("partial_growth_enabled", true);
        BONEMEAL_CROP_STAGES_PER_USE = b
                .comment("Max growth stages a single bonemeal advances a crop (vanilla is a random 2-5).",
                        "1 = one stage per bonemeal (default; a gentle nudge). Raise for a softer nerf; set",
                        "7+ to effectively restore vanilla. 0 = bonemeal does nothing on crops but is still",
                        "consumed.")
                .defineInRange("crop_stages_per_use", 1, 0, 7);
        b.pop();

        b.comment("Sapling drops: the pack propagates trees through Dynamic Trees seeds (the \"nuts\" --",
                "Oak Acorn, Beechnut, Cedar Cone, etc.), which DT's own leaves drop. This strips the",
                "competing vanilla-style SAPLING item from every block drop (leaves broken or decayed, and",
                "anything else), so a felled tree returns its nut and never a sapling. The rule is \"in the",
                "#minecraft:saplings tag AND NOT in #dynamictrees:seeds\" -- DT registers its seeds into",
                "#minecraft:saplings, so that exclusion is what keeps the nuts while removing vanilla, Vinery",
                "(apple/cherry), Ecologics (walnut/coconut), Meadow, Beachparty, and Upgrade Aquatic saplings.",
                "Pairs with Dynamic Trees' replaceVanillaSaplings=true, which makes any stray vanilla sapling",
                "that is still somehow planted grow as its dynamic tree (an oak sapling becomes the Oak Acorn",
                "tree). No-op if the tags are absent.");
        b.push("sapling_drops");
        SAPLING_DROPS_DISABLED = b
                .comment("When true, sapling items are removed from block drops (DT seeds/nuts are kept).")
                .define("disable_sapling_drops", true);
        b.pop();

        b.comment("Vinery grapevine-stem rebalance: Vinery's Grapevine Stems (the trellis posts) are a",
                "second, far stronger grape source than the bushes -- a mature stem drops ~3-4 grapes per",
                "harvest (a bush drops 0-1), it grows on a hardcoded ~98%-per-random-tick path that ignores",
                "Vinery's own grapeGrowthChance config, one placement drops a 2-tall post (costing 2 items),",
                "and a planted red/white stem scatters persistent grapevine_leaves blocks across the ground",
                "around it. Left stock, stems flood the wine chain and litter the landscape. These dials tame",
                "the stem WITHOUT touching the bush (bushes are handled by vinery.toml's grapeGrowthChance).",
                "Server-side mixin on Vinery's PaleStemBlock/StemBlock; a clean no-op if Vinery is absent.");
        b.push("vinery_grapevine_stem");
        VINERY_STEM_TWEAKS_ENABLED = b
                .comment("Master switch for every grapevine-stem tweak below. Off = stock Vinery stems.")
                .define("enabled", true);
        VINERY_STEM_SINGLE_PLACE = b
                .comment("When true, placing a Grapevine Stem places ONE block for ONE item (stock Vinery",
                        "auto-stacks a second stem above and eats a second item). You still stack stems by",
                        "hand to build a taller trellis.")
                .define("single_block_placement", true);
        VINERY_STEM_GROW_PERCENT_PER_TICK = b
                .comment("Chance (percent) a mature-eligible stem advances a growth stage on each random tick.",
                        "Stock Vinery is 98 (near-instant). Pack default 5 -- slower than a nerfed bush, since a",
                        "stem out-yields a bush per harvest. 0 = stems never grow on their own (bonemeal still",
                        "works); 100 = stock-fast.")
                .defineInRange("grow_percent_per_random_tick", 5, 0, 100);
        VINERY_STEM_YIELD_DIVISOR = b
                .comment("Divide a stem's per-harvest grape drop by this (rounded, min 1). 1 = stock (~3-4 on",
                        "a mature stem); 2 = pack default (~2); higher = leaner. Bushes are unaffected.")
                .defineInRange("yield_divisor", 2, 1, 10);
        VINERY_STEM_LEAF_SPREAD_CHANCE = b
                .comment("Per-tile chance a planted red/white stem scatters a decorative grapevine_leaves block",
                        "on the ground around it. Stock Vinery is 0.4 (a persistent leaf carpet). Pack default",
                        "0.0 = stems stay clean posts (no litter, nothing orphaned when the stem is broken).",
                        "Raise toward 0.4 for a sparse-to-stock carpet.")
                .defineInRange("leaf_spread_chance", 0.0, 0.0, 1.0);
        b.pop();

        b.comment("In-world calendar: shows players New Haven's Year / Day / season without a HUD mod.",
                "Day and Year are derived from the world clock (192-day years: 4 seasons x 3 sub-seasons x",
                "16 days); the season name is read live from Serene Seasons. Three quiet surfaces, each",
                "independently toggleable. All are read-only readouts -- none of them change the season,",
                "the time, or gameplay.");
        b.push("calendar");
        CALENDAR_ENABLED = b
                .comment("Master switch for every calendar surface below.")
                .define("enabled", true);
        CALENDAR_JOIN_MESSAGE = b
                .comment("On join, send the player a chat two-liner: today's date, then how much in-game",
                        "time passed while they were away (skipped for a first join or an instant relog).")
                .define("join_message", true);
        CALENDAR_DAILY_ACTIONBAR = b
                .comment("At each in-game dawn, show every online player the date on the action bar (the",
                        "fading text above the hotbar) -- a glance, not chat clutter.")
                .define("daily_actionbar", true);
        CALENDAR_SEASON_ANNOUNCE = b
                .comment("Broadcast a chat line the moment the sub-season changes (~every 16 in-game days).")
                .define("season_announce", true);
        b.pop();

        b.comment("Pack event channel: in-game commands (/feedback, /ping, ...) each append one JSON line to",
                "events.jsonl in the server directory; the Discord sidecar (server/discord-bot) tails it and",
                "dispatches each line by its type to a handler. This mod holds no token and makes no network",
                "call — it only writes the file. This is the master switch for the whole channel; turning it",
                "off closes every event command at once (each still registers, so nothing looks broken).");
        b.push("events");
        EVENTS_ENABLED = b
                .comment("Master switch for the in-game event channel (every command that writes events.jsonl).")
                .define("enabled", true);
        EVENTS_MAX_LENGTH = b
                .comment("Max characters kept from a generic command argument (e.g. /ping's note) before it is",
                        "truncated. /feedback has its own limit below.")
                .defineInRange("max_length", 500, 16, 2000);
        b.pop();

        b.comment("Player feedback: the in-game '/feedback <message>' command emits a 'feedback' event on the",
                "channel above; the sidecar opens a GitHub issue per note — so a note becomes a tracked issue",
                "without leaving the game. Requires the event channel (above) to be enabled. When this switch",
                "is off, the command still registers but tells the player feedback is closed.");
        b.push("feedback");
        FEEDBACK_ENABLED = b
                .comment("Master switch for the /feedback command writing to the outbox.")
                .define("enabled", true);
        FEEDBACK_MAX_LENGTH = b
                .comment("Max characters kept from one /feedback message (longer is truncated). Keeps a stray",
                        "paste from bloating an issue.")
                .defineInRange("max_length", 500, 16, 2000);
        b.pop();

        SPEC = b.build();
    }

    private NewHavenCoreConfig() {}
}
