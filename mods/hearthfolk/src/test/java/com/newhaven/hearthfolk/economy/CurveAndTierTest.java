package com.newhaven.hearthfolk.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CurveAndTierTest {

    private static final LedgerConfig CFG = LedgerConfig.DEFAULT;

    @Test
    void noWorkersOrWinterMeansNoYield() {
        EnvironmentSurvey full = new EnvironmentSurvey(64, 0, 4);
        assertEquals(0, CapacityCurve.dailyYield(full, Season.SUMMER.yieldMultPercent(), CFG),
                "no workers → no yield");

        EnvironmentSurvey staffed = new EnvironmentSurvey(64, 2, 4);
        assertEquals(0, CapacityCurve.dailyYield(staffed, Season.WINTER.yieldMultPercent(), CFG),
                "winter halts crop yield");
    }

    @Test
    void yieldIsCappedPerWorkerAndScalesWithWorkers() {
        // Capacity 1000 far exceeds one worker's cap of 32.
        EnvironmentSurvey one = new EnvironmentSurvey(1000, 1, 4);
        assertEquals(CFG.perWorkerYieldCap(),
                CapacityCurve.dailyYield(one, 100, CFG));

        EnvironmentSurvey three = new EnvironmentSurvey(1000, 3, 4);
        assertEquals(CFG.perWorkerYieldCap() * 3,
                CapacityCurve.dailyYield(three, 100, CFG));
    }

    @Test
    void yieldIsMonotonicInCapacityAndWorkers() {
        Random rng = new Random(42);
        for (int i = 0; i < 5000; i++) {
            int cap = rng.nextInt(200);
            int workers = rng.nextInt(6);
            int season = new int[] {0, 100, 120, 150}[rng.nextInt(4)];
            int base = CapacityCurve.dailyYield(new EnvironmentSurvey(cap, workers, 4), season, CFG);
            int moreCap = CapacityCurve.dailyYield(new EnvironmentSurvey(cap + 1, workers, 4), season, CFG);
            int moreWorkers = CapacityCurve.dailyYield(new EnvironmentSurvey(cap, workers + 1, 4), season, CFG);
            assertTrue(moreCap >= base, "more capacity must not reduce yield");
            assertTrue(moreWorkers >= base, "more workers must not reduce yield");
            assertTrue(base >= 0, "yield never negative");
        }
    }

    @Test
    void prosperityTierTracksTreasuryMilestones() {
        assertEquals(ProsperityTier.HAMLET, ProsperityTier.forTreasury(0));
        assertEquals(ProsperityTier.HAMLET, ProsperityTier.forTreasury(99));
        assertEquals(ProsperityTier.VILLAGE, ProsperityTier.forTreasury(100));
        assertEquals(ProsperityTier.TOWN, ProsperityTier.forTreasury(300));
        assertEquals(ProsperityTier.HAVEN, ProsperityTier.forTreasury(600));
        assertEquals(ProsperityTier.HAVEN, ProsperityTier.forTreasury(10_000));
    }

    @Test
    void standDepthGrowsWithProsperity() {
        int prev = -1;
        for (ProsperityTier tier : ProsperityTier.values()) {
            int cap = CFG.stockCap(tier);
            assertTrue(cap > prev, "stand depth must increase with tier");
            prev = cap;
        }
    }
}
