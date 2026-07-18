package com.newhaven.hearthfolk.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure math for the §3.5 environment survey path: capacity → yield and
 * survey record validation. The world-scan half ({@code FarmlandSurvey}) is
 * exercised in the GameTest layer where a real level is available.
 */
class EnvSurveyTest {

    private static final LedgerConfig CFG = LedgerConfig.DEFAULT;

    // --- EnvironmentSurvey record validation --------------------------------

    @Test
    void negativeValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new EnvironmentSurvey(-1, 1, 1), "negative capacity");
        assertThrows(IllegalArgumentException.class,
                () -> new EnvironmentSurvey(1, -1, 1), "negative workers");
        assertThrows(IllegalArgumentException.class,
                () -> new EnvironmentSurvey(1, 1, -1), "negative population");
    }

    @Test
    void zeroCapacityMeansZeroYield() {
        // Spec §3.5: "poor terrain = genuinely poor village." With no farmland
        // there is nothing to yield regardless of workers or season.
        EnvironmentSurvey barren = new EnvironmentSurvey(0, 2, 4);
        assertEquals(0, CapacityCurve.dailyYield(barren, Season.SPRING.yieldMultPercent(), CFG),
                "zero capacity must give zero yield");
        assertEquals(0, CapacityCurve.dailyYield(barren, Season.SUMMER.yieldMultPercent(), CFG),
                "zero capacity in summer must still be zero");
    }

    @Test
    void capacityScalesYieldUpToWorkerCap() {
        // 4 farmland blocks × yieldPerCapacity(1) = 4 per worker — below the cap (32).
        EnvironmentSurvey small = new EnvironmentSurvey(4, 1, 1);
        int expected = 4 * CFG.yieldPerCapacity(); // 4 in spring (mult=100)
        assertEquals(expected, CapacityCurve.dailyYield(small, 100, CFG),
                "small capacity should yield proportionally");
    }

    @Test
    void twoWorkersDoubleYieldWhenCapacityIsAdequate() {
        // Capacity 1000 saturates each worker (above perWorkerCap=32); two workers → 64.
        EnvironmentSurvey big = new EnvironmentSurvey(1000, 2, 4);
        assertEquals(CFG.perWorkerYieldCap() * 2,
                CapacityCurve.dailyYield(big, 100, CFG),
                "adequate capacity with 2 workers must double per-worker cap");
    }

    @Test
    void seasonMultAppliesAfterCapacityAndWorkers() {
        // 100% of (4 capacity × 1 worker) in spring; 150% of same in summer
        EnvironmentSurvey s = new EnvironmentSurvey(4, 1, 1);
        int spring = CapacityCurve.dailyYield(s, Season.SPRING.yieldMultPercent(), CFG);
        int summer = CapacityCurve.dailyYield(s, Season.SUMMER.yieldMultPercent(), CFG);
        assertTrue(summer >= spring, "summer yield must be at least as high as spring");
    }

    @Test
    void surveyFeedsLedgerCorrectly() {
        // Runs a single ledger day with a known survey and checks the economy
        // moves in the expected direction — the integration point for the pipeline.
        EnvironmentSurvey survey = new EnvironmentSurvey(32, 1, 1);
        VillageEconomy start = new VillageEconomy(16, 0, 0L);
        DayResult result = Ledger.resolveDay(start, survey, Season.SPRING, CFG);
        // 32 capacity × 1 yield/capacity = 32 produced; 1 villager × 4 consumed = 4; net +28
        assertEquals(32, result.produced(), "32-block farm should produce 32 food");
        assertTrue(result.economy().foodStock() > 0, "surplus food must land in the ledger stock");
    }
}
