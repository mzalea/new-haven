package com.newhaven.foodeffects;

import javax.annotation.Nullable;

/**
 * The pure seasonal-gate rule for one {@link EffectSpec}, split out so the eat-time behavior
 * unit-tests without a live server or Serene Seasons.
 *
 * <p>An effect applies unless a gate rules it out:
 * <ul>
 *   <li>{@code season_only} present and not the current season → skip.</li>
 *   <li>{@code season_exclude} present and equal to the current season → skip.</li>
 * </ul>
 * A {@code null} current season (season unknown / unreadable) is treated conservatively: a
 * {@code season_only} effect cannot be confirmed and is skipped, while an ungated or
 * exclude-only effect still applies.
 */
public final class SeasonFilter {

    private SeasonFilter() {}

    /** Whether {@code spec}'s effect should be applied in {@code current} season. */
    public static boolean shouldApply(EffectSpec spec, @Nullable Season current) {
        if (spec.seasonOnly() != null && spec.seasonOnly() != current) {
            return false;
        }
        if (spec.seasonExclude() != null && spec.seasonExclude() == current) {
            return false;
        }
        return true;
    }
}
