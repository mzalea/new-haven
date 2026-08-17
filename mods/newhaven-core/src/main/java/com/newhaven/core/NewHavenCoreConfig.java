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

    public static final ModConfigSpec.BooleanValue CHUNKY_AUTOPAUSE_ENABLED;
    public static final ModConfigSpec.IntValue CHUNKY_AUTOPAUSE_RESUME_DELAY;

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
                .comment("Duration of the Well Rested buff (Regeneration + Saturation), in seconds.")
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
                .defineInRange("detection_range", 24.0, 4.0, 128.0);
        THRASHER_BOAT_HUNT_SPEED = b
                .comment("Swim-speed multiplier while charging a boat.")
                .defineInRange("charge_speed", 1.3, 0.1, 5.0);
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

        SPEC = b.build();
    }

    private NewHavenCoreConfig() {}
}
