package com.newhaven.tempo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Exhaustive checks on the pure bee crop-acceleration math. Documents the vanilla per-pollination
 * budget and its linear scaling with hive population — the arithmetic behind the #64 verdict.
 */
class BeeCropRatesTest {

    @Test
    void perBeeCapMatchesVanilla() {
        assertEquals(10, BeeCropRates.CROPS_PER_POLLINATION,
                "vanilla BeeGrowCropGoal caps a bee at 10 growth-stages per pollination");
    }

    @Test
    void throughputScalesLinearlyWithHivePopulation() {
        assertEquals(0, BeeCropRates.cropsPerCycle(0));
        assertEquals(10, BeeCropRates.cropsPerCycle(1));
        assertEquals(100, BeeCropRates.cropsPerCycle(10));
        // Realistic Bees raises hive space to 20 → a full hive's worst-case cycle throughput.
        assertEquals(200, BeeCropRates.cropsPerCycle(20),
                "a 20-bee hive can force 200 growth-stages per pollination cycle, ungated");
    }

    @Test
    void negativeBeeCountRejected() {
        assertThrows(IllegalArgumentException.class, () -> BeeCropRates.cropsPerCycle(-1));
    }

    @Test
    void oneBeeFullyGrowsAnyVanillaCropInOneCycle() {
        // Wheat matures in 7 stages; potatoes/carrots/beetroot all <= 10. One nectar-load suffices.
        assertEquals(1, BeeCropRates.cyclesToMature(7, 1), "one bee fully grows wheat in one cycle");
        assertEquals(1, BeeCropRates.cyclesToMature(3, 1), "one bee fully grows beetroot in one cycle");
        assertEquals(1, BeeCropRates.cyclesToMature(10, 1), "one bee fully grows a 10-stage crop in one cycle");
    }

    @Test
    void moreStagesThanBudgetTakesMultipleCycles() {
        // Hypothetical 25-stage crop with a single bee: ceil(25/10) = 3 cycles.
        assertEquals(3, BeeCropRates.cyclesToMature(25, 1));
        // Same crop, two bees over the plot: ceil(25/20) = 2 cycles.
        assertEquals(2, BeeCropRates.cyclesToMature(25, 2));
    }

    @Test
    void invalidCyclesArgsRejected() {
        assertThrows(IllegalArgumentException.class, () -> BeeCropRates.cyclesToMature(7, 0));
        assertThrows(IllegalArgumentException.class, () -> BeeCropRates.cyclesToMature(-1, 1));
    }
}
