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
                        "animals.baby_growth so catch-up matches live growth (pack default 0.7).")
                .defineInRange("animal_growth_multiplier", 0.7, 0.0, 1000.0);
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

        SPEC = b.build();
    }

    private NewHavenCoreConfig() {}
}
