package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure-logic tests for the XP/level curve. These are the defaults from
 * DOG_MOD_SPEC.md §3.1; GoodDogConfig exposes the same knobs to server admins.
 */
class LevelCurveTest {

    // Mirrors the config defaults so a test failure flags an unintended curve change.
    private static final int BASE = 25;
    private static final int STEP = 15;
    private static final int MAX = 15;

    private static LevelCurve.Result apply(int xp, int level, int points, int gained) {
        return LevelCurve.applyXp(xp, level, points, gained, BASE, STEP, MAX);
    }

    @Test
    void curveMatchesSpec() {
        assertEquals(25, LevelCurve.xpForLevel(1, BASE, STEP));
        assertEquals(40, LevelCurve.xpForLevel(2, BASE, STEP));
        assertEquals(55, LevelCurve.xpForLevel(3, BASE, STEP));
    }

    @Test
    void totalToMaxLevelMatchesSpec() {
        int total = 0;
        for (int n = 1; n <= MAX; n++) {
            total += LevelCurve.xpForLevel(n, BASE, STEP);
        }
        assertEquals(1950, total, "Spec §3.1 quotes ~1,950 XP to reach level 15");
    }

    @Test
    void gainBelowThresholdJustAccumulatesXp() {
        LevelCurve.Result r = apply(0, 0, 0, 10);
        assertEquals(10, r.xp());
        assertEquals(0, r.level());
        assertEquals(0, r.unspentPoints());
        assertFalse(r.leveled());
    }

    @Test
    void crossingOneThresholdLevelsUpAndGrantsPoint() {
        LevelCurve.Result r = apply(0, 0, 0, 25);
        assertEquals(0, r.xp());
        assertEquals(1, r.level());
        assertEquals(1, r.unspentPoints());
        assertEquals(1, r.levelsGained());
        assertTrue(r.leveled());
    }

    @Test
    void leftoverXpCarriesIntoNextLevel() {
        // 30 XP: 25 buys level 1, 5 remains toward level 2 (cost 40).
        LevelCurve.Result r = apply(0, 0, 0, 30);
        assertEquals(1, r.level());
        assertEquals(5, r.xp());
    }

    @Test
    void singleGrantCanRollMultipleLevels() {
        // 25 + 40 + 55 = 120 buys three levels exactly.
        LevelCurve.Result r = apply(0, 0, 0, 120);
        assertEquals(3, r.level());
        assertEquals(3, r.unspentPoints());
        assertEquals(3, r.levelsGained());
        assertEquals(0, r.xp());
    }

    @Test
    void existingProgressAndPointsArePreserved() {
        // Already level 2 with 4 unspent points and 10 banked XP; +30 buys level 3 (cost 55).
        LevelCurve.Result r = apply(10, 2, 4, 45);
        assertEquals(3, r.level());
        assertEquals(0, r.xp());
        assertEquals(5, r.unspentPoints());
    }

    @Test
    void reachingMaxLevelZeroesLeftoverXp() {
        // Enormous grant from level 14 should cap at MAX with no overflow XP.
        LevelCurve.Result r = apply(0, MAX - 1, 0, 1_000_000);
        assertEquals(MAX, r.level());
        assertEquals(0, r.xp());
        assertEquals(1, r.levelsGained());
    }

    @Test
    void alreadyMaxedDogIsInert() {
        LevelCurve.Result r = apply(0, MAX, 7, 500);
        assertEquals(MAX, r.level());
        assertEquals(0, r.xp());
        assertEquals(7, r.unspentPoints(), "points untouched");
        assertFalse(r.leveled());
    }

    @Test
    void negativeGainIsTreatedAsZero() {
        LevelCurve.Result r = apply(12, 1, 1, -100);
        assertEquals(12, r.xp());
        assertEquals(1, r.level());
        assertEquals(1, r.unspentPoints());
        assertFalse(r.leveled());
    }
}
