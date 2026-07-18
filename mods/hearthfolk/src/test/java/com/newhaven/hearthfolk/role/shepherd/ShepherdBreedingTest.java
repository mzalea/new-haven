package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cap invariant is the Shepherd's load-bearing rule (lane directive), so it
 * gets a property test: over thousands of randomized flock/cap/feed/season
 * states, breeding is <b>never</b> permitted at or above the cap, and any
 * permitted breed leaves the post-breed count within the cap.
 */
class ShepherdBreedingTest {

    private static final int FEED = ShepherdBreeding.FEED_PER_BREED;

    @Test
    void neverBreedsAtOrAboveCap() {
        Random rng = new Random(20260710L);
        for (int i = 0; i < 50_000; i++) {
            int cap = rng.nextInt(64);
            int flock = rng.nextInt(80);
            int feed = rng.nextInt(8);
            Season season = Season.values()[rng.nextInt(Season.values().length)];

            boolean allowed = ShepherdBreeding.canBreed(flock, cap, feed, season);
            if (allowed) {
                // The whole invariant: a permitted breed adds one and stays <= cap.
                assertTrue(flock < cap, "bred at/above cap: flock=" + flock + " cap=" + cap);
                assertTrue(flock + 1 <= cap, "post-breed count would exceed cap");
                assertTrue(feed >= FEED, "bred without feed surplus: feed=" + feed);
                assertFalse(season == Season.WINTER, "bred in winter");
            }
        }
    }

    @Test
    void refusesExactlyAtCap() {
        assertFalse(ShepherdBreeding.canBreed(16, 16, 64, Season.SPRING), "at cap must refuse");
        assertTrue(ShepherdBreeding.canBreed(15, 16, 64, Season.SPRING), "just under cap must allow");
    }

    @Test
    void refusesWithoutFeedSurplus() {
        assertFalse(ShepherdBreeding.canBreed(0, 16, FEED - 1, Season.SPRING), "insufficient feed must refuse");
        assertTrue(ShepherdBreeding.canBreed(0, 16, FEED, Season.SPRING), "exact feed must allow");
    }

    @Test
    void refusesInWinter() {
        // Winter shelter: no breeding regardless of cap headroom or feed (§5.2.3).
        assertFalse(ShepherdBreeding.canBreed(0, 16, 64, Season.WINTER), "winter must refuse breeding");
    }

    @Test
    void allowsAcrossNonWinterSeasons() {
        for (Season s : Season.values()) {
            boolean expected = s != Season.WINTER;
            assertTrue(ShepherdBreeding.canBreed(0, 16, 64, s) == expected, "season=" + s);
        }
    }
}
