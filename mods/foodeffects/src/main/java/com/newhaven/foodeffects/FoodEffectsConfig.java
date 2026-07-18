package com.newhaven.foodeffects;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The {@code foodeffects-common.toml} surface. One kill switch for the Serene Seasons
 * integration: when {@code seasonal_effects_enabled = false}, season-gated effects are not
 * applied (ungated effects still fire), so a pack can drop the SS dependency or defuse a
 * misbehaving season read without removing the mod. Food-component overrides
 * (nutrition/saturation) are unaffected.
 */
public final class FoodEffectsConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SEASONAL_EFFECTS_ENABLED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment(
                "New Haven Food Effects — JSON-driven food components and season-gated eat effects.",
                "The item→effect map lives in data/foodeffects/food_effects.json, not here.");
        SEASONAL_EFFECTS_ENABLED = b
                .comment("When true, effects with a season_only/season_exclude gate consult Serene",
                        "Seasons on eat. When false, those seasonal effects are skipped (ungated",
                        "effects still apply). Set false to run without Serene Seasons deliberately.")
                .define("seasonal_effects_enabled", true);
        SPEC = b.build();
    }

    private FoodEffectsConfig() {}
}
