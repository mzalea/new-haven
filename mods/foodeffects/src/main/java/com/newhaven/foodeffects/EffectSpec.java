package com.newhaven.foodeffects;

import javax.annotation.Nullable;

/**
 * One potion effect an eaten food may apply: an effect id ({@code "minecraft:speed"}), a
 * {@code durationTicks}, an {@code amplifier}, and at most one seasonal gate. Pure data — the
 * effect id stays a string so this record and {@link FoodEffectsData} unit-test without the
 * Minecraft registries; resolution to a real {@code MobEffect} happens at apply time.
 *
 * @param effect        potion-effect resource location, e.g. {@code "minecraft:regeneration"}
 * @param durationTicks effect duration in ticks (20 = 1 second)
 * @param amplifier     effect amplifier (0 = level I)
 * @param seasonOnly    if non-null, the effect applies ONLY in this season
 * @param seasonExclude if non-null, the effect is skipped in this season
 */
public record EffectSpec(
        String effect,
        int durationTicks,
        int amplifier,
        @Nullable Season seasonOnly,
        @Nullable Season seasonExclude) {

    /** True when this effect carries a seasonal gate (either {@code season_only} or {@code season_exclude}). */
    public boolean isSeasonal() {
        return seasonOnly != null || seasonExclude != null;
    }
}
