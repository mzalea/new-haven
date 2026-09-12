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
    public static final ModConfigSpec.DoubleValue CATCHUP_BABY_GROWTH_MULT;
    public static final ModConfigSpec.DoubleValue CATCHUP_BREED_COOLDOWN_MULT;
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
    public static final ModConfigSpec.BooleanValue FISH_DROPS_REQUIRE_PLAYER;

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

    // trained bird scout: a deployed Naturalist bird pulses nearby visible hostiles to its owner
    public static final ModConfigSpec.BooleanValue BIRD_SCOUT_ENABLED;
    public static final ModConfigSpec.DoubleValue BIRD_SCOUT_RANGE;
    public static final ModConfigSpec.IntValue BIRD_SCOUT_SCAN_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue BIRD_SCOUT_ALERT_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue BIRD_SCOUT_DEPLOY_DURATION_TICKS;
    public static final ModConfigSpec.DoubleValue BIRD_SCOUT_STATIONARY_SPEED;
    public static final ModConfigSpec.IntValue BIRD_SCOUT_SETTLE_TICKS;

    // tree-artifact cleanup
    public static final ModConfigSpec.BooleanValue TREE_CLEANUP_ENABLED;
    public static final ModConfigSpec.IntValue TREE_CLEANUP_VERSION;
    public static final ModConfigSpec.IntValue TREE_CLEANUP_SUPPORT_RADIUS;

    // wildlife repopulation
    public static final ModConfigSpec.BooleanValue REPOP_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_VERSION;
    public static final ModConfigSpec.DoubleValue REPOP_SPAWN_CHANCE;
    public static final ModConfigSpec.IntValue REPOP_TARGET_PER_CHUNK;
    public static final ModConfigSpec.IntValue REPOP_ARCHETYPE_SOLO_WEIGHT;
    public static final ModConfigSpec.IntValue REPOP_ARCHETYPE_PARENT_WEIGHT;
    public static final ModConfigSpec.IntValue REPOP_ARCHETYPE_FAMILY_WEIGHT;
    public static final ModConfigSpec.DoubleValue REPOP_FARM_ENCOUNTER_CHANCE;
    public static final ModConfigSpec.IntValue REPOP_REWILD_DAYS;

    // water pass: seed no-despawn shoals + rare water creatures in water chunks
    public static final ModConfigSpec.BooleanValue REPOP_WATER_ENABLED;
    public static final ModConfigSpec.DoubleValue REPOP_WATER_SPAWN_CHANCE;
    public static final ModConfigSpec.IntValue REPOP_TARGET_WATER_AMBIENT;
    public static final ModConfigSpec.IntValue REPOP_TARGET_WATER_CREATURE;

    // opt-in auto-reset: wipe UNCLAIMED wild land animals on a version bump
    public static final ModConfigSpec.IntValue REPOP_RESET_VERSION;

    // opt-in continuous density enforcement: cap each category to its ruleset density on every visit
    public static final ModConfigSpec.BooleanValue REPOP_ENFORCE_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_ENFORCE_CAP_CREATURE;
    public static final ModConfigSpec.IntValue REPOP_ENFORCE_CAP_AMBIENT;
    public static final ModConfigSpec.IntValue REPOP_ENFORCE_CAP_WATER_AMBIENT;
    public static final ModConfigSpec.IntValue REPOP_ENFORCE_CAP_WATER_CREATURE;

    // opt-in spawn authority: veto natural spawns not listed in the wildlife ruleset for the biome
    public static final ModConfigSpec.BooleanValue REPOP_SPAWN_AUTHORITY_ENABLED;
    public static final ModConfigSpec.BooleanValue REPOP_CROWD_CAP_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_CROWD_CAP_RADIUS;
    public static final ModConfigSpec.IntValue REPOP_CROWD_CAP_MAX;

    // calibration-only passive thinning (inert during automatic recovery)
    public static final ModConfigSpec.BooleanValue REPOP_THIN_PASSIVE_ENABLED;
    public static final ModConfigSpec.IntValue REPOP_CAP_WATER_CREATURE;
    public static final ModConfigSpec.IntValue REPOP_CAP_WATER_AMBIENT;
    public static final ModConfigSpec.IntValue REPOP_CAP_AMBIENT;

    // gentle night wolf-pack encounter
    public static final ModConfigSpec.BooleanValue WOLF_ENCOUNTER_ENABLED;
    public static final ModConfigSpec.DoubleValue WOLF_ENCOUNTER_NIGHTLY_CHANCE;
    public static final ModConfigSpec.IntValue WOLF_ENCOUNTER_MIN_DISTANCE;
    public static final ModConfigSpec.IntValue WOLF_ENCOUNTER_MAX_DISTANCE;
    public static final ModConfigSpec.IntValue WOLF_ENCOUNTER_PACK_MIN;
    public static final ModConfigSpec.IntValue WOLF_ENCOUNTER_PACK_MAX;

    // homestead peace: no illager world-spawns on claimed land
    public static final ModConfigSpec.BooleanValue HOMESTEAD_ILLAGER_GATE_ENABLED;

    // structure claim guard: refuse OPAC claims on shared/progression structures
    public static final ModConfigSpec.BooleanValue STRUCTURE_CLAIM_GUARD_ENABLED;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> STRUCTURE_CLAIM_BLOCKLIST;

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

    // quest server-firsts: record + surface the first completion of each FTB quest
    public static final ModConfigSpec.BooleanValue QUEST_FIRSTS_ENABLED;
    public static final ModConfigSpec.BooleanValue QUEST_FIRSTS_SHOW_LINE;

    // pack event channel: in-game commands -> events.jsonl -> sidecar handlers (master switch)
    public static final ModConfigSpec.BooleanValue EVENTS_ENABLED;

    // in-game /feedback -> event channel (sidecar files each as a GitHub issue)
    public static final ModConfigSpec.BooleanValue FEEDBACK_ENABLED;
    public static final ModConfigSpec.IntValue FEEDBACK_MAX_LENGTH;

    // grappling-hook throw cooldown (Critters & Companions grappling_hook)
    public static final ModConfigSpec.BooleanValue GRAPPLE_COOLDOWN_ENABLED;
    public static final ModConfigSpec.IntValue GRAPPLE_COOLDOWN_TICKS;

    // Diet: AppleSeed — zero a player's nutrition on death (respawn)
    public static final ModConfigSpec.BooleanValue DIET_RESET_ON_DEATH_ENABLED;

    // Suppress the vanilla "floating too long" kick (lag/desync false positive)
    public static final ModConfigSpec.BooleanValue ANTI_FLOAT_KICK_ENABLED;

    // travel balance: rowboat + horse speed scaling
    public static final ModConfigSpec.BooleanValue TRAVEL_BALANCE_ENABLED;
    public static final ModConfigSpec.DoubleValue BOAT_SPEED_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue HORSE_SPEED_MULTIPLIER;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Chunk-load growth catch-up: crops and baby animals advance to the current in-game",
                "time when their chunk reloads, so a farm progresses whether or not you were standing there.");
        b.push("catchup");
        CATCHUP_ENABLED = b
                .comment("Master switch for chunk-load catch-up.")
                .define("enabled", true);
        CATCHUP_BABY_GROWTH_MULT = b
                .comment("Multiplier applied to baby-aging catch-up. Mirror Tempo's",
                        "animals.baby_growth so unloaded babies mature at the same rate as loaded ones.",
                        "Pack default 0.0476 = baby -> adult in about 2 in-game weeks.")
                .defineInRange("baby_growth_multiplier", 0.0476, 0.0, 1000.0);
        CATCHUP_BREED_COOLDOWN_MULT = b
                .comment("Multiplier applied to breed-cooldown catch-up. Mirror Tempo's",
                        "animals.breed_cooldown so unloaded parents become breed-ready at the same rate as loaded ones.",
                        "Pack default 0.0119 = breed again in about 2 in-game weeks.")
                .defineInRange("breed_cooldown_multiplier", 0.0119, 0.0, 1000.0);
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
        FISH_DROPS_REQUIRE_PLAYER = b
                .comment("When true, a fish only drops its fish item when a player kills it. A fish taken by a",
                        "predator (otter, dolphin) or dying naturally is eaten/lost, not harvested — no floating",
                        "fish item. Covers vanilla and modded fish (anything extending AbstractFish).")
                .define("fish_require_player", true);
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
                .comment("When true, wild thrashers only spawn at night or during a thunderstorm, and any",
                        "that linger into clear daytime (idle, not hunting a player) clear out of the water,",
                        "so open water genuinely calms down by day instead of staying full of last night's spawns.")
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

        b.comment("Registered Naturalist bird companions report visible threats to their owner's minimap.",
                "Detection runs while standing and stops while parked. The companion stays airborne while",
                "the owner is moving and only settles onto the owner's head once the owner has stopped.",
                "No-op without Naturalist.");
        b.push("bird_scout");
        BIRD_SCOUT_ENABLED = b
                .comment("Master switch for registered bird threat detection.")
                .define("enabled", true);
        BIRD_SCOUT_RANGE = b
                .comment("Search radius (blocks) around the active bird; line of sight is still required, so",
                        "this is an upper bound, not a wallhack radius.")
                .defineInRange("detection_range", 24.0, 4.0, 64.0);
        BIRD_SCOUT_SCAN_INTERVAL_TICKS = b
                .comment("Ticks between scans while quiet (20 = 1s pulse).")
                .defineInRange("scan_interval_ticks", 20, 5, 1200);
        BIRD_SCOUT_ALERT_COOLDOWN_TICKS = b
                .comment("Ticks between threat marker refreshes (200 = 10s). Ambient markers refresh at",
                        "least every 1200 ticks so their client lifetime remains bounded.")
                .defineInRange("alert_cooldown_ticks", 200, 20, 12000);
        BIRD_SCOUT_DEPLOY_DURATION_TICKS = b
                .comment("Legacy command deployment window. Registered ambient companions use their sit order instead.")
                .defineInRange("deploy_duration_ticks", 1200, 100, 24000);
        BIRD_SCOUT_STATIONARY_SPEED = b
                .comment("Owner horizontal speed (blocks/tick) at or below which the owner counts as stopped.",
                        "While the owner moves faster than this the bird stays airborne and never perches;",
                        "walking is ~0.1 blocks/tick, so a small value keeps the bird off your head in motion.")
                .defineInRange("stationary_speed", 0.02, 0.0, 1.0);
        BIRD_SCOUT_SETTLE_TICKS = b
                .comment("Ticks the owner must stay stopped (below stationary_speed) before the bird is allowed",
                        "to settle onto its head / enter scout perch (20 = 1s). Keeps a brief pause from",
                        "instantly landing the bird.")
                .defineInRange("settle_ticks", 40, 0, 1200);
        b.pop();

        b.comment("Add-only wildlife recovery for the pre-generated world. On a chunk's first real-player",
                "visit, and occasionally after a long unloaded gap, it may add at most one biome-weighted",
                "CREATURE using normal placement and spawn checks. By default nothing is ever removed: wild,",
                "owned, named, leashed, ridden, passenger, and boat-transported animals all remain untouched.",
                "The one exception is the opt-in reset below (reset_version > 0), which clears unclaimed wild",
                "animals from abandoned, unclaimed chunks to re-evaluate a new ruleset.");
        b.push("repopulation");
        REPOP_ENABLED = b
                .comment("Master switch for chunk-load wildlife repopulation.")
                .define("enabled", true);
        REPOP_VERSION = b
                .comment("Repopulation ruleset version. A chunk gets one add-only attempt when its stored",
                        "version is lower, then stamps it. 0 = inert. Bump to re-arm first-visit attempts.")
                .defineInRange("ruleset_version", 1, 0, 1_000_000);
        REPOP_SPAWN_CHANCE = b
                .comment("Per-chunk chance the singleton attempt reaches the biome's own creature-probability",
                        "roll; lower = sparser. Ships player-ready at 0.35;",
                        "tune live without a restart via '/repopcal chance <0..1>' (session value), then bake the",
                        "chosen number here. The biome's creature probability adds further sparsity.")
                .defineInRange("spawn_chance", 0.35, 0.0, 1.0);
        REPOP_TARGET_PER_CHUNK = b
                .comment("Per-chunk creature budget: an encounter fills up to this many, and no attempt runs when",
                        "the chunk already holds this many CREATURE mobs. Counts every wild, owned, passenger, and",
                        "vehicle-transported land animal in the chunk. 4 leaves room for a small family without piling up.")
                .defineInRange("target_creatures_per_chunk", 4, 1, 10);
        REPOP_ARCHETYPE_SOLO_WEIGHT = b
                .comment("Encounter mix (relative weights). Solo = one lone animal.")
                .defineInRange("archetype_solo_weight", 60, 0, 1000);
        REPOP_ARCHETYPE_PARENT_WEIGHT = b
                .comment("Weight for a parent + a single young (an adult and its baby, where the species can have one).")
                .defineInRange("archetype_parent_weight", 28, 0, 1000);
        REPOP_ARCHETYPE_FAMILY_WEIGHT = b
                .comment("Weight for a small family: 2-3 of one species clustered together.")
                .defineInRange("archetype_family_weight", 12, 0, 1000);
        REPOP_FARM_ENCOUNTER_CHANCE = b
                .comment("Chance a rolled farm animal (#newhaven_core:farm_animals — cow/pig/sheep/chicken) is kept",
                        "rather than re-rolled toward wilder fauna. Lower = livestock rarer in the wild, so the frontier",
                        "reads as wild animals and ambience and you raise farm stock at home. 0.15 = clearly scarce.")
                .defineInRange("farm_encounter_chance", 0.15, 0.0, 1.0);
        REPOP_REWILD_DAYS = b
                .comment("In-game days a chunk must remain unloaded before a real player's return permits one",
                        "add-only top-up attempt. Every return/attempt stamps the clock to prevent reload rerolls.")
                .defineInRange("rewild_after_days", 6, 1, 1000);
        REPOP_WATER_ENABLED = b
                .comment("Water pass: on the same visits as the land pass, a chunk whose surface is water may",
                        "seed a shoal of the biome's WATER_AMBIENT fish (3-6, clustered) and occasionally a",
                        "WATER_CREATURE pod. Seeded water mobs never natural-despawn (vanilla fish evaporate the",
                        "moment a player looks away, which is why the water reads dead), but they stay WILD:",
                        "clearwild, thinning, and the version-bump reset may all remove them.")
                .define("water_enabled", true);
        REPOP_WATER_SPAWN_CHANCE = b
                .comment("Per-visit chance the water pass runs in a water chunk. There is no biome",
                        "creature-probability multiplier on this path (that is CREATURE-only), so this flat",
                        "value is the whole gate; 0.25 reads clearly livelier than the land pass without",
                        "wall-to-wall fish.")
                .defineInRange("water_spawn_chance", 0.25, 0.0, 1.0);
        REPOP_TARGET_WATER_AMBIENT = b
                .comment("Per-chunk WATER_AMBIENT budget for the water pass: no shoal is seeded into a chunk",
                        "already holding this many, and a seeded shoal is clamped to the remaining room — the",
                        "bound that keeps no-despawn fish from accumulating. 8 fits one full shoal plus strays.")
                .defineInRange("target_water_ambient_per_chunk", 8, 1, 64);
        REPOP_TARGET_WATER_CREATURE = b
                .comment("Per-chunk WATER_CREATURE budget for the water pass (dolphin pods, squid). Small on",
                        "purpose: these are landmark encounters, not schooling fish.")
                .defineInRange("target_water_creature_per_chunk", 3, 1, 64);
        REPOP_RESET_VERSION = b
                .comment("Auto-RESET version for re-evaluating a new wildlife ruleset. 0 = INERT: the automatic",
                        "path stays strictly add-only and never removes anything (the default posture). Bump it to",
                        "arm a one-shot-per-chunk wipe: the next time a player is near an UNCLAIMED chunk, its wild",
                        "land animals are cleared and it re-seeds under the current ruleset. A bump re-evaluates the",
                        "whole world, so every unclaimed chunk is wiped on its next visit regardless of how recently",
                        "it was seen; the per-chunk stamp makes it one-shot (wiped once per bump, not repeatedly).",
                        "The ONLY survivors are the two deliberate exceptions: OPAC-claimed land, and animals a",
                        "player has directly interacted with -- the durable auto-claim marker (fed/bred/leashed/",
                        "name-tagged/saddled/mounted/milked/sheared, inherited by their young) plus the live",
                        "clearly-owned signals (named/tamed/leashed/ridden/saddled/persistent). Nothing else is",
                        "spared: an untouched wild animal in an unclaimed chunk is wiped and reseeded.")
                .defineInRange("reset_version", 0, 0, 1_000_000);
        REPOP_THIN_PASSIVE_ENABLED = b
                .comment("INERT FOR AUTOMATIC RECOVERY. Retained only for the op-only calibration command's",
                        "manual thinning helper; chunk loads never read this field or delete passive mobs.")
                .define("thin_passive_overpopulation", true);
        REPOP_CAP_WATER_CREATURE = b
                .comment("Calibration-only WILD WATER_CREATURE cap. Inert during automatic recovery.",
                        "Live-tune for explicit op calibration via '/repopcal cap watercreature <n>'.")
                .defineInRange("cap_water_creature_per_chunk", 4, 0, 64);
        REPOP_CAP_WATER_AMBIENT = b
                .comment("Calibration-only WILD WATER_AMBIENT cap; inert during automatic recovery. Live-tune via",
                        "'/repopcal cap waterambient <n>'.")
                .defineInRange("cap_water_ambient_per_chunk", 8, 0, 64);
        REPOP_CAP_AMBIENT = b
                .comment("Calibration-only WILD AMBIENT cap; inert during automatic recovery.",
                        "Live-tune via '/repopcal cap ambient <n>'.")
                .defineInRange("cap_ambient_per_chunk", 6, 0, 64);

        REPOP_ENFORCE_ENABLED = b
                .comment("Continuous density enforcement. When ON, EVERY real visit to an UNCLAIMED chunk thins",
                        "each self-populating category down to its enforce cap below, removing only WILD",
                        "(unowned, unengaged) excess with discard() — the same spare list as clearwild (claimed",
                        "land, named/tamed/leashed/ridden/saddled/persistent, and player-engaged animals are",
                        "never touched). This is what makes reset_version the authority over vanilla's DENSITY,",
                        "not just its composition: a herd vanilla over-spawned gets trimmed back to the cap as",
                        "the chunk loads on approach. Caps are generous (a normal herd survives; only runaways",
                        "are trimmed) and separate from the sparse SEEDING targets, so fish stay abundant. OFF by",
                        "default (prod-safe); requires repopulation.enabled and a ruleset_version > 0 to run.")
                .define("enforce_density_enabled", false);
        REPOP_ENFORCE_CAP_CREATURE = b
                .comment("Per-chunk WILD land CREATURE ceiling under enforcement. Generous so a herd reads as a",
                        "herd; only a runaway is trimmed.")
                .defineInRange("enforce_cap_creature_per_chunk", 12, 0, 256);
        REPOP_ENFORCE_CAP_AMBIENT = b
                .comment("Per-chunk WILD AMBIENT (insects/flyers) ceiling under enforcement.")
                .defineInRange("enforce_cap_ambient_per_chunk", 10, 0, 256);
        REPOP_ENFORCE_CAP_WATER_AMBIENT = b
                .comment("Per-chunk WILD WATER_AMBIENT (fish) ceiling under enforcement. Set above the seeding",
                        "target so the deliberately-abundant fishing shoals are never thinned — enforcement only",
                        "clips extreme no-despawn accumulation.")
                .defineInRange("enforce_cap_water_ambient_per_chunk", 16, 0, 256);
        REPOP_ENFORCE_CAP_WATER_CREATURE = b
                .comment("Per-chunk WILD WATER_CREATURE (dolphins/squid/otters) ceiling under enforcement.")
                .defineInRange("enforce_cap_water_creature_per_chunk", 4, 0, 256);
        REPOP_SPAWN_AUTHORITY_ENABLED = b
                .comment("Spawn authority (composition ownership). When ON, a NATURAL or CHUNK_GENERATION spawn",
                        "in an overworld biome the wildlife ruleset governs is VETOED unless that species is",
                        "listed for its category in data/newhaven_core/wildlife/<biome>.json. So editing the",
                        "ruleset removes a species from natural spawning too, not just the reseed — the ruleset",
                        "becomes the authority over WHAT spawns, hot-reloadable via /reload. Only NATURAL/",
                        "CHUNK_GENERATION are gated (spawners, eggs, breeding, /summon, reinforcements pass",
                        "through); ungoverned biomes/categories are left to vanilla. OFF by default (prod-safe);",
                        "live toggle /repopcal authority on|off. Pairs with the ruleset composition ownership.")
                .define("spawn_authority_enabled", false);
        REPOP_CROWD_CAP_ENABLED = b
                .comment("Local hostile crowd cap (defuses mob grinders). Requires spawn_authority_enabled. When ON,",
                        "a governed MONSTER cannot NATURAL/CHUNK_GENERATION-spawn, and herded piles are thinned on",
                        "chunk visit, wherever more than 'crowd_cap_max' hostiles already sit within 'crowd_cap_radius'",
                        "blocks. A real night keeps only a handful of hostiles in any such sphere, so ambient threat is",
                        "untouched — only deliberate hoarding hits the ceiling and a grinder plateaus instead of piling.",
                        "Per-biome data/newhaven_core/wildlife/<biome>.json may override via a",
                        "\"crowd_cap\": {\"radius\": N, \"max\": N} field (hot-reloadable). OFF by default (prod-safe).")
                .define("crowd_cap_enabled", false);
        REPOP_CROWD_CAP_RADIUS = b
                .comment("Global default crowd-cap sphere radius in blocks (a per-biome crowd_cap overrides this).")
                .defineInRange("crowd_cap_radius", 14, 1, 64);
        REPOP_CROWD_CAP_MAX = b
                .comment("Global default: most governed hostiles within the radius before new spawns veto / piles thin.")
                .defineInRange("crowd_cap_max", 24, 1, 512);
        b.pop();

        b.comment("Gentle night wolf-pack encounter: rarely, at night in forest biomes, 2-3 wolves already",
                "angry at a nearby player appear a couple dozen blocks out and press in. One roll per player",
                "per night; never inside OPAC-claimed chunks; unengaged packs are culled at first clear",
                "daylight (a tamed/named/leashed pack wolf is kept). Occasional drama, not a siege.");
        b.push("wolf_encounter");
        WOLF_ENCOUNTER_ENABLED = b
                .comment("Master switch for the night wolf-pack encounter.")
                .define("enabled", true);
        WOLF_ENCOUNTER_NIGHTLY_CHANCE = b
                .comment("Chance per player per night that a pack appears (rolled once, the first time the",
                        "player is checked in a forest that night). 0.15 = roughly one night in seven.")
                .defineInRange("nightly_chance", 0.15, 0.0, 1.0);
        WOLF_ENCOUNTER_MIN_DISTANCE = b
                .comment("Minimum spawn distance from the player, in blocks — far enough to arrive, near",
                        "enough to matter.")
                .defineInRange("min_distance", 24, 8, 64);
        WOLF_ENCOUNTER_MAX_DISTANCE = b
                .comment("Maximum spawn distance from the player, in blocks.")
                .defineInRange("max_distance", 40, 8, 128);
        WOLF_ENCOUNTER_PACK_MIN = b
                .comment("Smallest pack size.")
                .defineInRange("pack_min", 2, 1, 8);
        WOLF_ENCOUNTER_PACK_MAX = b
                .comment("Largest pack size.")
                .defineInRange("pack_max", 3, 1, 8);
        b.pop();

        b.comment("Homestead peace: illagers (pillager, vindicator, evoker, illusioner) do not naturally",
                "spawn inside OPAC-claimed land. Towns & Towers pillager outposts carry vanilla-style",
                "spawn_overrides that respawn pillagers around the tower indefinitely; claiming those chunks",
                "with Open Parties and Claims silences the spawner, so a player can take an outpost over as a",
                "home. The gate is scoped to claimed land, so unclaimed outposts are untouched and stay a",
                "real fight -- it is per-player, not a server-wide declaw. Only world spawns are gated",
                "(natural / chunk-gen / structure / patrol); spawn eggs, /summon, spawners, dispensers and",
                "raids still work on claimed land. No-op when OPAC is absent (every chunk reads unclaimed).");
        b.push("homestead_peace");
        HOMESTEAD_ILLAGER_GATE_ENABLED = b
                .comment("Master switch. When off, illagers spawn on claimed land exactly as vanilla.")
                .define("illager_gate_enabled", true);
        b.pop();

        b.comment("Structure claim guard: refuse Open Parties and Claims land claims on chunks that overlap",
                "a shared, one-time, or progression-critical structure, so no single player can privatize",
                "content everyone needs to reach (an ocean monument, a woodland mansion, the stronghold's end",
                "portal, a nether fortress, etc.). Homestead-friendly structures are deliberately NOT listed --",
                "a pillager outpost (the intended take-over-and-build target), a swamp hut, an igloo, a ruined",
                "portal, a shipwreck, or a village stay freely claimable. The guard runs only on live claim",
                "attempts (single or drag-area, from the map GUI or the /openpac command); it never touches",
                "claims already saved to disk. A blocked chunk is refused with OPAC's no-permission message; in",
                "a drag-area claim only the structure chunks are refused, the surrounding land still claims.",
                "No-op when OPAC is absent. Entries are worldgen structure ids (namespace:path); edit freely to",
                "add modded dungeons or drop one you would rather let players homestead.");
        b.push("structure_claim_guard");
        STRUCTURE_CLAIM_GUARD_ENABLED = b
                .comment("Master switch. When off, OPAC claims behave exactly as vanilla OPAC (any chunk).")
                .define("enabled", true);
        STRUCTURE_CLAIM_BLOCKLIST = b
                .comment("Worldgen structure ids whose chunks cannot be claimed. Default: the shared/",
                        "progression structures. A claimed chunk is blocked if it overlaps any structure in",
                        "this list. Pillager outposts are intentionally absent (homesteading them is the point).")
                .defineListAllowEmpty("blocklist",
                        java.util.List.of(
                                // shared / progression-critical vanilla structures (ids are the structure,
                                // NOT the structure_set: ocean monument = "monument", woodland mansion =
                                // "mansion", jungle temple = "jungle_pyramid").
                                "minecraft:monument",
                                "minecraft:mansion",
                                "minecraft:stronghold",
                                "minecraft:fortress",
                                "minecraft:bastion_remnant",
                                "minecraft:ancient_city",
                                "minecraft:end_city",
                                "minecraft:trial_chambers",
                                // desert & jungle temples: the pack swaps in modded variants (Better Desert/
                                // Jungle Temples); the vanilla ids are kept too so either that generates is
                                // covered.
                                "minecraft:desert_pyramid",
                                "betterdeserttemples:desert_temple",
                                "minecraft:jungle_pyramid",
                                "betterjungletemples:jungle_temple",
                                // Friends & Foes nether illager citadel (a dungeon, not a homestead).
                                "friendsandfoes:citadel"),
                        () -> "minecraft:stronghold",
                        o -> o instanceof String s && s.indexOf(':') > 0);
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

        b.comment("Quest server-firsts: record the first time each FTB quest is completed on this server and",
                "show it in the quest book — 'Server first not yet claimed', 'First completed by NAME -",
                "Sub Season, Year N, Day D', or 'Completed before records began' for quests already done when",
                "tracking began. Records live in New Haven's own save file, independent of FTB, so they survive",
                "restarts and ordinary FTB resets. Integrates only when FTB Quests is present; a complete no-op",
                "otherwise. All read-only bookkeeping — it never changes quest logic, progress, or rewards.");
        b.push("quest_firsts");
        QUEST_FIRSTS_ENABLED = b
                .comment("Master switch for recording and syncing quest server-firsts.")
                .define("enabled", true);
        QUEST_FIRSTS_SHOW_LINE = b
                .comment("Show the server-first line in the quest-detail panel. Turn off to keep recording",
                        "silently without the extra line of text.")
                .define("show_in_quest_book", true);
        b.pop();

        b.comment("Pack event channel: in-game commands (currently /feedback) each append one JSON line to",
                "events.jsonl in the server directory; the Discord sidecar (server/discord-bot) tails it and",
                "dispatches each line by its type to a handler. This mod holds no token and makes no network",
                "call — it only writes the file. This is the master switch for the whole channel; turning it",
                "off closes every event command at once (each still registers, so nothing looks broken).");
        b.push("events");
        EVENTS_ENABLED = b
                .comment("Master switch for the in-game event channel (every command that writes events.jsonl).")
                .define("enabled", true);
        b.pop();

        b.comment("Player feedback: the in-game '/feedback <message>' command emits a 'feedback' event on the",
                "channel above; the sidecar opens a GitHub issue per note — so a note becomes a tracked issue",
                "without leaving the game. Requires the event channel (above) to be enabled. This mod holds no",
                "token and makes no network call; it only writes the file. When this switch is off, the command",
                "still registers but tells the player feedback is closed (so it never looks broken).");
        b.push("feedback");
        FEEDBACK_ENABLED = b
                .comment("Master switch for the /feedback command writing to the outbox.")
                .define("enabled", true);
        FEEDBACK_MAX_LENGTH = b
                .comment("Max characters kept from one /feedback message (longer is truncated). Keeps a stray",
                        "paste from bloating an issue.")
                .defineInRange("max_length", 500, 16, 2000);
        b.pop();

        b.comment("Grappling-hook throw cooldown: the Critters & Companions grappling hook (item",
                "crittersandcompanions:grappling_hook) exposes launch/max speed and a 16-block reach",
                "(config-overrides/crittersandcompanions-common.toml) but no cadence limit, so it can be",
                "spammed to chain 16-block jumps and flatten terrain, cliffs, and careful movement. This",
                "charges a server-authoritative item cooldown on each SUCCESSFUL throw only; reeling an",
                "already-thrown hook back in does NOT charge (it is the same right-click, distinguished by",
                "whether a hook is already out). A throw attempted while on cooldown is rejected server-side",
                "(the throw is cancelled, not merely hidden on the client), so it cannot be bypassed in",
                "multiplayer. Durability/wear is intentionally NOT part of this pass (see issue #59). No-op",
                "if Critters & Companions is absent.");
        b.push("grappling_hook");
        GRAPPLE_COOLDOWN_ENABLED = b
                .comment("Master switch for the grappling-hook throw cooldown. When off, the hook keeps its",
                        "stock spam-throw behavior.")
                .define("cooldown_enabled", true);
        GRAPPLE_COOLDOWN_TICKS = b
                .comment("Cooldown charged on a successful throw, in ticks (20 ticks = 1 second). Default 40",
                        "(2 seconds): a 16-block hop stays a quick, useful move, but chaining hops now costs a",
                        "brief beat between throws so repeated traversal reads as deliberate rather than a",
                        "held-button glide. Reel-in is free. 0 = no delay (effectively disabled).")
                .defineInRange("cooldown_ticks", 40, 0, 12000);
        b.pop();

        b.comment("Diet: AppleSeed nutrition reset on death. When ON, respawning after a death zeroes all",
                "five nutrient groups, so the well-fed attribute bonuses are lost and the diet must be",
                "rebuilt (AppleSeed's own keepNutritions gamerule only falls back to its 50% default).",
                "Returning from the End is not a death and is left alone. No-op unless Diet: AppleSeed is present.");
        b.push("diet");
        DIET_RESET_ON_DEATH_ENABLED = b
                .comment("Master switch for zeroing nutrition on death.")
                .define("reset_on_death", true);
        b.pop();

        b.comment("Anti-float-kick. Vanilla boots a player (or their vehicle) that the server thinks has",
                "been airborne without support for ~80 ticks (\"<name> was kicked for floating too long!\").",
                "On a laggy tick or a client/server desync — common while sailing a Small Ships boat through",
                "dense ocean — a grounded player looks airborne to the server and is wrongly kicked. When ON,",
                "the airborne-tick ceiling is raised to effectively infinite so the false kick never fires;",
                "genuine flight is still governed by the usual flight checks. This only removes the timed",
                "disconnect, not the underlying lag.");
        b.push("anti_float_kick");
        ANTI_FLOAT_KICK_ENABLED = b
                .comment("Master switch for suppressing the \"floating too long\" kick.")
                .define("enabled", true);
        b.pop();

        b.comment("Travel balance: scale vanilla rowboat thrust and horse ride-speed to fit cleanly between",
                "walking (~15 km/h) and purpose-built Ships (Cog/Brigg 32, Galley 33, Drakkar 34 km/h).",
                "Rowboats: only the forward impulse added by controlBoat() each client tick is scaled —",
                "  carry-over velocity is untouched — so terminal speed scales linearly with the multiplier.",
                "  Small Ships are unaffected: their Ship.controlBoat() override is dispatched instead of",
                "  Boat.controlBoat(), so the injection never fires for them.",
                "Horses: getRiddenSpeed() return value is scaled each tick. The MOVEMENT_SPEED attribute",
                "  itself is never written, so bred base values and the genetic min/max range are preserved.",
                "  Speed ordering (min < avg < max) is maintained; only the absolute values shift.");
        b.push("travel_balance");
        TRAVEL_BALANCE_ENABLED = b
                .comment("Master switch for all travel-balance tweaks below.")
                .define("enabled", true);
        BOAT_SPEED_MULTIPLIER = b
                .comment("Multiplier applied to the forward thrust of a vanilla rowboat on each client tick.",
                        "Stock terminal speed ~28.8 km/h (force 0.04 b/tick, water friction 0.9).",
                        "0.75 → ~21.6 km/h — a clear gap below Small Ships Cog at 32 km/h.",
                        "Set to 1.0 to disable (stock speed).")
                .defineInRange("boat_speed_multiplier", 0.75, 0.01, 2.0);
        HORSE_SPEED_MULTIPLIER = b
                .comment("Multiplier applied to getRiddenSpeed() every tick a player rides a horse, donkey,",
                        "or mule. Does NOT rewrite the MOVEMENT_SPEED attribute — existing horses keep their",
                        "bred speed as the genetic base and can breed normally. 0.90 shifts the range:",
                        "  min ~16 km/h (stock ~18), avg ~29 km/h (stock ~32), max ~46 km/h (stock ~51).",
                        "Set to 1.0 to disable (stock speed).")
                .defineInRange("horse_speed_multiplier", 0.90, 0.01, 2.0);
        b.pop();

        SPEC = b.build();
    }

    private NewHavenCoreConfig() {}
}
