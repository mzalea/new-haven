package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure test of the Diet perk band math and lookups — the part that must stay in step with the
 * {@code *_ranges} in appleseed-common.toml (60% is the reward floor; below it there is no perk and no
 * status icon).
 */
class DietPerksTest {

    @Test
    void bandBoundariesMatchConfigRanges() {
        assertEquals(0, DietPerks.band(0.0f));
        assertEquals(0, DietPerks.band(0.5f));   // 50% — the default value, no perk
        assertEquals(0, DietPerks.band(0.59f));  // 59% rounds to 59, still below band 1
        assertEquals(1, DietPerks.band(0.60f));  // 60% — enters "60-80"
        assertEquals(1, DietPerks.band(0.80f));  // 80% — top of "60-80"
        assertEquals(2, DietPerks.band(0.81f));  // 81% — enters "81-100"
        assertEquals(2, DietPerks.band(1.0f));
    }

    @Test
    void nourishedTracksTheRewardFloorNotTheTopBand() {
        // The icon shows on/off at the 60% floor, so climbing 60-80 into 81-100 is not a transition.
        assertFalse(DietPerks.nourished(0.59f));
        assertTrue(DietPerks.nourished(0.60f));
        assertTrue(DietPerks.nourished(0.80f));
        assertTrue(DietPerks.nourished(0.81f));
        assertTrue(DietPerks.nourished(1.0f));
    }

    @Test
    void percentRoundsToWhole() {
        assertEquals(96, DietPerks.percent(0.96f));
        assertEquals(60, DietPerks.percent(0.601f));
        assertEquals(0, DietPerks.percent(0.0f));
    }

    @Test
    void theFiveKnownGroupsCarryADistinctColor() {
        assertEquals(5, DietPerks.GROUPS.size());
        for (String group : DietPerks.GROUPS) {
            assertTrue(DietPerks.isKnown(group), group + " should be a known perk");
            assertNotEquals(0xFFFFFF, DietPerks.color(group), group + " should have its own colour");
        }
        assertEquals(0x4A7C23, DietPerks.color("vegetables"));
    }

    @Test
    void unknownGroupIsNotKnownAndFallsBackToWhite() {
        assertFalse(DietPerks.isKnown("mystery"));
        assertEquals(0xFFFFFF, DietPerks.color("mystery"));
    }
}
