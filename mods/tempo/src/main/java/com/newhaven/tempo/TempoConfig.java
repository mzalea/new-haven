package com.newhaven.tempo;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The {@code tempo-common.toml} surface, built with NeoForge's {@link ModConfigSpec}.
 *
 * <p>Chosen over a datapack for launch: a {@code ModConfigSpec} is the vanilla-simple way to
 * ship a single tunable file, needs no datapack registry or reload plumbing, and a pack's
 * pacing is set once at build time — reload-without-restart buys nothing here. (Justification
 * also recorded in tempo/STATUS.md.)
 *
 * <p>Each knob is a rate multiplier ({@code 1.0} = vanilla; {@code <1} slower, {@code >1}
 * faster) with a per-category default plus an override list. Override entries are
 * {@code "key=value"} strings; a {@code #}-prefixed key is a tag, otherwise a concrete
 * registry id. Gestation is instead a tick <em>count</em> ({@code 0} = vanilla instant baby).
 * See {@link TempoOverrides} for parse/resolve rules.
 */
public final class TempoConfig {

    public static final ModConfigSpec SPEC;

    // crops
    public static final ModConfigSpec.DoubleValue CROP_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CROP_OVERRIDES;

    // trees (saplings growing into features)
    public static final ModConfigSpec.DoubleValue TREE_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TREE_OVERRIDES;

    // stalks (bamboo, kelp, twisting/weeping vines)
    public static final ModConfigSpec.DoubleValue STALK_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> STALK_OVERRIDES;

    // animals.baby_growth
    public static final ModConfigSpec.DoubleValue BABY_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BABY_OVERRIDES;

    // animals.breed_cooldown
    public static final ModConfigSpec.DoubleValue COOLDOWN_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> COOLDOWN_OVERRIDES;

    // animals.gestation
    public static final ModConfigSpec.DoubleValue GESTATION_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GESTATION_OVERRIDES;

    // animals.egg_laying
    public static final ModConfigSpec.DoubleValue EGG_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> EGG_OVERRIDES;

    // animals.milking
    public static final ModConfigSpec.DoubleValue MILK_DEFAULT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MILK_OVERRIDES;

    private static final double MAX_MULTIPLIER = 1000.0;
    private static final double MAX_GESTATION_TICKS = 24_000_000.0; // ~1000 MC days

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment(
                "New Haven Tempo — independently tunable vanilla timers.",
                "Each multiplier: 1.0 = vanilla, <1 slows, >1 speeds. Overrides are \"key=value\"",
                "strings; a '#'-prefixed key is a tag, otherwise a concrete registry id.",
                "A concrete-id override wins over a tag override, which wins over the default.");

        b.push("crops");
        CROP_DEFAULT = b
                .comment("Growth-rate multiplier for vanilla CropBlock crops (Farmer's Delight",
                        "crops resolve through the same growth event). Composes with, never",
                        "overrides, Serene Seasons' winter pause — a paused crop still will not grow.")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        CROP_OVERRIDES = b
                .comment("Per-block overrides, e.g. \"minecraft:wheat=0.5\" or \"#minecraft:crops=0.75\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("trees");
        TREE_DEFAULT = b
                .comment("Growth-rate multiplier for saplings growing into trees (any SaplingBlock:",
                        "vanilla saplings, fungi, azaleas, and modded palm/tropical saplings resolve",
                        "through the same BlockGrowFeatureEvent). Slowdown only: <1 stretches how long",
                        "a sapling takes to become a tree; a value >=1 is treated as vanilla because the",
                        "event fires only when the sapling already decided to grow, so we cannot force",
                        "extra attempts. Composes with Serene Seasons the same way crops do.")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        TREE_OVERRIDES = b
                .comment("Per-block overrides keyed by the SAPLING block, e.g. \"minecraft:oak_sapling=0.5\"",
                        "or \"beachparty:palm_sprout=0.1\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("stalks");
        STALK_DEFAULT = b
                .comment("Growth-rate multiplier for vertical \"stalk\" plants that grow one block taller",
                        "on a random tick and fire no growth event: bamboo, kelp, and twisting/weeping",
                        "vines. Slowdown only: <1 stretches how long they take to reach full height; a",
                        "value >=1 is treated as vanilla (we throttle random-tick growth, we do not add",
                        "extra ticks).")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        STALK_OVERRIDES = b
                .comment("Per-block overrides, e.g. \"minecraft:bamboo=0.25\" or \"minecraft:kelp=0.5\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("animals");

        b.push("baby_growth");
        BABY_DEFAULT = b
                .comment("Rate at which baby animals age toward adulthood. <1 = longer childhood.")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        BABY_OVERRIDES = b
                .comment("Per-entity overrides, e.g. \"minecraft:cow=0.5\" or \"#minecraft:cow=0.5\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("breed_cooldown");
        COOLDOWN_DEFAULT = b
                .comment("Rate at which the post-breed cooldown elapses. <1 = longer wait before",
                        "an animal can breed again (vanilla cooldown is 6000 ticks / 5 minutes).")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        COOLDOWN_OVERRIDES = b
                .comment("Per-entity overrides, e.g. \"minecraft:chicken=0.5\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("gestation");
        GESTATION_DEFAULT = b
                .comment("Gestation delay in TICKS before a bred baby appears (20 ticks = 1 second).",
                        "0 = vanilla instant baby. When >0, the successful breed starts the parents'",
                        "cooldown immediately and the baby spawns at the mother after the delay.")
                .defineInRange("default_ticks", 0.0, 0.0, MAX_GESTATION_TICKS);
        GESTATION_OVERRIDES = b
                .comment("Per-entity overrides in ticks, e.g. \"minecraft:cow=1200\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("egg_laying");
        EGG_DEFAULT = b
                .comment("Rate at which an adult chicken's egg timer counts down. <1 = fewer eggs",
                        "(vanilla lays one every 5-10 minutes). Slowdown only; >=1 is treated as vanilla.",
                        "Each egg can hatch a chick when thrown, so this is the chicken's breeding faucet.")
                .defineInRange("default_multiplier", 1.0, 0.0, MAX_MULTIPLIER);
        EGG_OVERRIDES = b
                .comment("Per-entity overrides, e.g. \"minecraft:chicken=0.5\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.push("milking");
        MILK_DEFAULT = b
                .comment("Cooldown before a cow, mooshroom, or goat can be milked again, in day/night-clock",
                        "ticks (24000 = one in-world day; measured on the day clock so it holds under the pack's",
                        "longer days). Vanilla lets a bucket milk an animal instantly and infinitely; this makes",
                        "milk regenerate over time the way sheep wool regrows after a shear. Default 12000 = twice",
                        "per in-world day, roughly a real dairy cow's cadence. 0 = vanilla unlimited milking.")
                .defineInRange("default_ticks", 12000.0, 0.0, MAX_GESTATION_TICKS);
        MILK_OVERRIDES = b
                .comment("Per-entity overrides in ticks, e.g. \"minecraft:goat=24000\" or \"#minecraft:cow=6000\".")
                .defineListAllowEmpty("overrides", List.of(), TempoConfig::isEntry);
        b.pop();

        b.pop(); // animals

        SPEC = b.build();
    }

    /** Config-list element validator: entries are plain {@code "key=value"} strings. */
    private static boolean isEntry(Object o) {
        return o instanceof String s && s.indexOf('=') > 0;
    }

    private TempoConfig() {}
}
