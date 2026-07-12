package com.newhaven.foodeffects;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The pure seasonal-gate rule that decides whether an eaten food's effect fires. */
class SeasonFilterTest {

    private static EffectSpec spec(Season only, Season exclude) {
        return new EffectSpec("minecraft:speed", 200, 0, only, exclude);
    }

    @Test
    void ungatedEffectAlwaysApplies() {
        EffectSpec s = spec(null, null);
        for (Season season : Season.values()) {
            assertTrue(SeasonFilter.shouldApply(s, season));
        }
        assertTrue(SeasonFilter.shouldApply(s, null));
    }

    @Test
    void seasonOnlyFiresInThatSeason() {
        assertTrue(SeasonFilter.shouldApply(spec(Season.SPRING, null), Season.SPRING));
    }

    @Test
    void seasonOnlySkippedOutOfSeason() {
        // "winter → summer effect skipped" — the brief's canonical case.
        assertFalse(SeasonFilter.shouldApply(spec(Season.SUMMER, null), Season.WINTER));
    }

    @Test
    void seasonExcludeSkippedInThatSeason() {
        assertFalse(SeasonFilter.shouldApply(spec(null, Season.WINTER), Season.WINTER));
    }

    @Test
    void seasonExcludeFiresOutsideThatSeason() {
        assertTrue(SeasonFilter.shouldApply(spec(null, Season.WINTER), Season.SUMMER));
    }

    @Test
    void bothGatesMustPass() {
        // only-summer + exclude-summer can never both hold: only-summer requires summer,
        // exclude-summer forbids summer → never applies.
        assertFalse(SeasonFilter.shouldApply(spec(Season.SUMMER, Season.SUMMER), Season.SUMMER));
        assertFalse(SeasonFilter.shouldApply(spec(Season.SUMMER, Season.SUMMER), Season.WINTER));
    }

    @Test
    void nullSeasonSkipsSeasonOnlyButAllowsUngatedAndExclude() {
        assertFalse(SeasonFilter.shouldApply(spec(Season.SPRING, null), null));
        assertTrue(SeasonFilter.shouldApply(spec(null, Season.WINTER), null));
        assertTrue(SeasonFilter.shouldApply(spec(null, null), null));
    }
}
