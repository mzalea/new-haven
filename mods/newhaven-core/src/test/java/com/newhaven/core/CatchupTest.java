package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Pure catch-up math — no Minecraft. */
class CatchupTest {

    @Test
    void expectedRandomTicks_scalesWithGapAndSpeed() {
        // 24000-tick day at randomTickSpeed 3 → ~18 expected random ticks.
        assertEquals(18, Catchup.expectedRandomTicks(24000, 3, 512));
        // One section's worth at speed 1 → exactly 1.
        assertEquals(1, Catchup.expectedRandomTicks(4096, 1, 512));
    }

    @Test
    void expectedRandomTicks_edges() {
        assertEquals(0, Catchup.expectedRandomTicks(0, 3, 512), "no gap");
        assertEquals(0, Catchup.expectedRandomTicks(-100, 3, 512), "negative gap");
        assertEquals(0, Catchup.expectedRandomTicks(24000, 0, 512), "randomTickSpeed 0");
        assertEquals(512, Catchup.expectedRandomTicks(Long.MAX_VALUE / 2, 3, 512), "capped");
    }

    @Test
    void ageStep_mirrorsMultiplier() {
        assertEquals(70, Catchup.ageStep(100, 0.7));
        assertEquals(0, Catchup.ageStep(100, 0.0));
        assertEquals(0, Catchup.ageStep(0, 0.7));
        assertEquals(Integer.MAX_VALUE, Catchup.ageStep(Long.MAX_VALUE, 1000.0), "huge gaps saturate safely");
    }

    @Test
    void elapsedGameTicks_rejectsMissingRollbackAndMalformedClocks() {
        assertEquals(0, Catchup.elapsedGameTicks(100, NewHavenCoreAttachments.UNSTAMPED), "old save");
        assertEquals(0, Catchup.elapsedGameTicks(100, 100), "same tick");
        assertEquals(0, Catchup.elapsedGameTicks(100, 101), "clock rollback");
        assertEquals(0, Catchup.elapsedGameTicks(-1, 0), "malformed current clock");
        assertEquals(100, Catchup.elapsedGameTicks(200, 100), "ordinary gap");
        assertEquals(Long.MAX_VALUE, Catchup.elapsedGameTicks(Long.MAX_VALUE, 0), "maximum gap");
    }

    @Test
    void shippedAnimalRatesReachTheirBoundariesAfterTheSameElapsedTime() {
        long twoWeekServerTicks = 504_202;
        int babyStep = Catchup.ageStep(twoWeekServerTicks, 0.0476);
        int cooldownStep = Catchup.ageStep(twoWeekServerTicks, 0.0119);

        assertEquals(24_000, babyStep);
        assertEquals(6_000, cooldownStep);
        assertEquals(0, Catchup.ageTowardZero(-24_000, babyStep), "baby reaches adulthood");
        assertEquals(0, Catchup.ageTowardZero(6_000, cooldownStep), "parent becomes breed-ready");
    }

    @Test
    void ageTowardZero_babyGrowsUp() {
        assertEquals(-70, Catchup.ageTowardZero(-100, 30), "partial growth stays a baby");
        assertEquals(0, Catchup.ageTowardZero(-100, 200), "big gap clamps to adult, never overshoots");
    }

    @Test
    void ageTowardZero_cooldownDrains() {
        assertEquals(70, Catchup.ageTowardZero(100, 30), "cooldown ticks down");
        assertEquals(0, Catchup.ageTowardZero(100, 200), "big gap clears the cooldown, never negative");
    }

    @Test
    void ageTowardZero_noopCases() {
        assertEquals(0, Catchup.ageTowardZero(0, 500), "adult stays adult");
        assertEquals(-50, Catchup.ageTowardZero(-50, 0), "zero step is a no-op");
    }
}
