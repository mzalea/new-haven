package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure-logic tests for the care loop (DOG_MOD_SPEC §3.1–3.2): the Liebig level
 * gate over the three buckets, daily-cap application, and craving rotation.
 */
class CareMathTest {

    private static final int BASE = 25;
    private static final int STEP = 15;
    private static final int MAX = 15;
    // The §5 careers slate's full-life spend (see LevelCurveTest).
    private static final int LIFE = 9;

    @Test
    void feedSpamStallsAtTheGate() {
        // A huge meal bucket with empty activity/time buckets can't level at all —
        // the neglected bucket gates it.
        CareMath.LiebigResult r = CareMath.applyLiebig(10_000, 0, 0, 0, 0, BASE, STEP, MAX, LIFE);
        assertFalse(r.leveled(), "feed-spam alone must not level a dog");
        assertEquals(0, r.level());
        assertEquals(10_000, r.meal(), "unspent meal XP is retained");
    }

    @Test
    void balancedBucketsLevelUpOnTheFloor() {
        // 25 in every bucket = exactly level 1 (cost 25); buckets drain to 0.
        // Level 1 grants no point on the §5 points curve (first point at level 2).
        CareMath.LiebigResult r = CareMath.applyLiebig(25, 25, 25, 0, 0, BASE, STEP, MAX, LIFE);
        assertTrue(r.leveled());
        assertEquals(1, r.level());
        assertEquals(0, r.points());
        assertEquals(0, r.meal());
        assertEquals(0, r.activity());
        assertEquals(0, r.time());
    }

    @Test
    void levelsOnlyAsFarAsTheSmallestBucketAllows() {
        // meal/activity are deep, but time only covers level 1 (25), not level 2 (+40).
        CareMath.LiebigResult r = CareMath.applyLiebig(200, 200, 25, 0, 0, BASE, STEP, MAX, LIFE);
        assertEquals(1, r.level(), "the neglected (time) bucket caps progress at level 1");
        assertEquals(175, r.meal());
        assertEquals(0, r.time());
    }

    @Test
    void capApplyRespectsDailyRoom() {
        assertEquals(50, CareMath.capApply(0, 50, 120), "under the cap, full amount lands");
        assertEquals(20, CareMath.capApply(100, 50, 120), "only the remaining room lands");
        assertEquals(0, CareMath.capApply(120, 50, 120), "at the cap nothing lands");
        assertEquals(50, CareMath.capApply(9999, 50, 0), "cap 0 means uncapped");
    }

    @Test
    void cravingRotatesThroughAllThree() {
        assertEquals(DogTraining.CRAVING_WORK, CareMath.nextCraving(DogTraining.CRAVING_MEAL));
        assertEquals(DogTraining.CRAVING_WALK, CareMath.nextCraving(DogTraining.CRAVING_WORK));
        assertEquals(DogTraining.CRAVING_MEAL, CareMath.nextCraving(DogTraining.CRAVING_WALK));
    }
}
