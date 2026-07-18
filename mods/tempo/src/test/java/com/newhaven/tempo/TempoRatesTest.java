package com.newhaven.tempo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Exhaustive checks on the pure tempo math: the probability model has no Minecraft in it, so it
 * is fully deterministic under a supplied roll and testable across the whole knob range.
 */
class TempoRatesTest {

    // --- crop decisions --------------------------------------------------------------------

    @Test
    void cropAtOneIsAlwaysVanillaDefault() {
        for (double roll = 0.0; roll < 1.0; roll += 0.1) {
            assertEquals(TempoRates.Grow.DEFAULT, TempoRates.decideCrop(1.0, roll));
        }
    }

    @Test
    void cropAtZeroNeverGrows() {
        for (double roll = 0.0; roll < 1.0; roll += 0.1) {
            assertEquals(TempoRates.Grow.SUPPRESS, TempoRates.decideCrop(0.0, roll));
        }
    }

    @Test
    void cropHalfSuppressesLowerHalfOfRolls() {
        // M=0.5 → suppressChance 0.5: rolls below 0.5 suppress, at/above defer to vanilla.
        assertEquals(TempoRates.Grow.SUPPRESS, TempoRates.decideCrop(0.5, 0.0));
        assertEquals(TempoRates.Grow.SUPPRESS, TempoRates.decideCrop(0.5, 0.49));
        assertEquals(TempoRates.Grow.DEFAULT, TempoRates.decideCrop(0.5, 0.5));
        assertEquals(TempoRates.Grow.DEFAULT, TempoRates.decideCrop(0.5, 0.99));
    }

    @Test
    void cropAboveOneForcesGrowthOnFractionOfRolls() {
        // M=2.0 → forceChance 1 - 1/2 = 0.5.
        assertEquals(TempoRates.Grow.FORCE, TempoRates.decideCrop(2.0, 0.0));
        assertEquals(TempoRates.Grow.FORCE, TempoRates.decideCrop(2.0, 0.49));
        assertEquals(TempoRates.Grow.DEFAULT, TempoRates.decideCrop(2.0, 0.5));
    }

    @Test
    void cropSuppressRateApproximatesMultiplierOverManyRolls() {
        double multiplier = 0.3;
        int defers = 0;
        int n = 10_000;
        for (int i = 0; i < n; i++) {
            if (TempoRates.decideCrop(multiplier, (i + 0.5) / n) == TempoRates.Grow.DEFAULT) {
                defers++;
            }
        }
        // The fraction that defers to vanilla (i.e. keeps vanilla's rate) is M.
        assertEquals(multiplier, defers / (double) n, 0.01);
    }

    // --- age deltas ------------------------------------------------------------------------

    @Test
    void ageDeltaAtOneIsZero() {
        assertEquals(0, TempoRates.extraAgeDelta(1, 1.0, 0.0));
        assertEquals(0, TempoRates.extraAgeDelta(-1, 1.0, 0.9));
    }

    @Test
    void ageDeltaAtBoundaryIsZero() {
        assertEquals(0, TempoRates.extraAgeDelta(0, 5.0, 0.0));
    }

    @Test
    void babyFasterAddsExtraStepsInGrowthDirection() {
        // dir=+1 (baby), M=3 → extra 2 always (whole part), frac 0.
        assertEquals(2, TempoRates.extraAgeDelta(1, 3.0, 0.0));
        assertEquals(2, TempoRates.extraAgeDelta(1, 3.0, 0.99));
        // M=2.5 → whole 1, frac 0.5: below 0.5 gets the extra step.
        assertEquals(2, TempoRates.extraAgeDelta(1, 2.5, 0.4));
        assertEquals(1, TempoRates.extraAgeDelta(1, 2.5, 0.6));
    }

    @Test
    void babySlowerCancelsVanillaStepOnFractionOfRolls() {
        // dir=+1, M=0.25 → cancelChance 0.75: cancel (return -1) on rolls below 0.75.
        assertEquals(-1, TempoRates.extraAgeDelta(1, 0.25, 0.0));
        assertEquals(-1, TempoRates.extraAgeDelta(1, 0.25, 0.74));
        assertEquals(0, TempoRates.extraAgeDelta(1, 0.25, 0.8));
    }

    @Test
    void cooldownSlowerPushesAgeUpAwayFromZero() {
        // dir=-1 (adult cooling down), M=0.5 → cancel vanilla's -1 by returning +1 half the time.
        assertEquals(1, TempoRates.extraAgeDelta(-1, 0.5, 0.0));
        assertEquals(0, TempoRates.extraAgeDelta(-1, 0.5, 0.9));
    }

    @Test
    void frozenMultiplierAlwaysCancelsVanillaStep() {
        assertEquals(-1, TempoRates.extraAgeDelta(1, 0.0, 0.0));
        assertEquals(-1, TempoRates.extraAgeDelta(1, 0.0, 0.999));
        assertEquals(1, TempoRates.extraAgeDelta(-1, 0.0, 0.5));
    }

    @Test
    void netAgeProgressApproximatesMultiplier() {
        // Over many ticks, vanilla's +1 plus our extra should average to M per tick.
        double multiplier = 1.7;
        long total = 0;
        int n = 10_000;
        for (int i = 0; i < n; i++) {
            total += 1 + TempoRates.extraAgeDelta(1, multiplier, (i + 0.5) / n);
        }
        assertEquals(multiplier, total / (double) n, 0.01);
        assertTrue(total > n, "faster growth should exceed vanilla's one step per tick");
    }
}
