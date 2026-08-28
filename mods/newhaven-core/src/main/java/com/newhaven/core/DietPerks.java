package com.newhaven.core;

import java.util.List;
import java.util.Map;

/**
 * Pure lookup for the Diet: AppleSeed nutrient groups New Haven surfaces, kept Minecraft-free so the
 * band math is unit-tested (see src/test/java). AppleSeed stores each of the five groups as a 0.0–1.0
 * value and applies attribute bonuses by integer-percent range; the live ranges are configured in
 * {@code config-overrides/appleseed-common.toml} (Effects_Override). This class mirrors the reward
 * threshold and the group colours so {@link DietStatusEffects} can register one marker status effect
 * per group and {@link DietStatusSync} can decide, from a player's synced nutrition value, whether that
 * group's icon should be showing.
 *
 * <p>INVARIANT: {@link #BAND1_MIN} must stay in step with the "60-80" floor in those {@code *_ranges}
 * lines. This is a readout, not the source of truth for what AppleSeed applies. The status effects carry
 * NO gameplay modifiers — the real bonuses stay in AppleSeed's attribute config; the icon is only a
 * legible "you are well fed on this" marker.
 */
public final class DietPerks {

    /** Percent (inclusive) at which a group enters its first reward band. Matches the "60-80" range. */
    static final int BAND1_MIN = 60;
    /** Percent (inclusive) at which a group enters its top reward band. Matches the "81-100" range. */
    static final int BAND2_MIN = 81;

    /** The five AppleSeed nutrient group ids New Haven surfaces, in a stable display order. */
    static final List<String> GROUPS = List.of("grains", "fruits", "vegetables", "proteins", "sugars");

    // Group name colours AppleSeed ships (data/appleseed/diet/groups/*.json), reused to tint each
    // group's status-effect entry so the tray reads at a glance.
    private static final Map<String, Integer> COLORS = Map.of(
            "grains", 0xD4A017,
            "fruits", 0x9E2A2B,
            "vegetables", 0x4A7C23,
            "proteins", 0xA35F39,
            "sugars", 0xE8E8E8);

    private DietPerks() {}

    /**
     * The reward band a stored nutrient value falls in: 0 (no perk, below 60%), 1 (nourished, 60–80%),
     * or 2 (well nourished, 81–100%). Rounds the 0–1 value to a whole percent to match how the ranges
     * read, and clamps out-of-range input. A group's perk (and its icon) is "on" whenever the band is ≥1.
     */
    static int band(float value01) {
        int pct = Math.round(value01 * 100.0f);
        if (pct >= BAND2_MIN) {
            return 2;
        }
        if (pct >= BAND1_MIN) {
            return 1;
        }
        return 0;
    }

    /** True when a stored value sits in a reward band — its attribute bonus is applied and its icon shows. */
    static boolean nourished(float value01) {
        return band(value01) >= 1;
    }

    /** The value as a whole percent, for display/tests. */
    static int percent(float value01) {
        return Math.round(value01 * 100.0f);
    }

    /** True when this group id is one of the five New Haven perks (guards unknown/foreign groups). */
    static boolean isKnown(String group) {
        return COLORS.containsKey(group);
    }

    /** ARGB-less RGB colour for the group's status-effect name, or white if unknown. */
    static int color(String group) {
        return COLORS.getOrDefault(group, 0xFFFFFF);
    }
}
