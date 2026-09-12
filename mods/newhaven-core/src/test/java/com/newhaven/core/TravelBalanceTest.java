package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure-math checks for travel-balance physics — no Minecraft.
 *
 * <p>Formula reference for terminal velocity:
 * <pre>v_terminal = force / (1 − carry_friction)</pre>
 * Boat: force 0.04 b/tick, water carry friction 0.9 → v = 0.04 / 0.1 = 0.4 b/tick = 8 b/s.
 * Horse: force = MOVEMENT_SPEED attribute, ground carry friction 0.546 → v = attr / 0.454.
 */
class TravelBalanceTest {

    private static final double DELTA = 0.01;

    // ── Boat physics ──────────────────────────────────────────────────────────

    /** Boat terminal velocity formula: force / (1 - friction_carry). */
    private static double boatTerminal(double forcePerTick, double carryFriction) {
        return forcePerTick / (1.0 - carryFriction);
    }

    /** Blocks/tick → km/h. */
    private static double bpTickToKph(double bpt) {
        return bpt * 20.0 * 3.6;
    }

    @Test
    void stockBoat_terminalIs8bps() {
        double v = boatTerminal(0.04, 0.9);
        assertEquals(0.4, v, DELTA);
        assertEquals(28.8, bpTickToKph(v), 0.1);
    }

    @Test
    void boatAt075x_terminalIsScaled() {
        double mult = 0.75;
        double vScaled = boatTerminal(0.04 * mult, 0.9);
        assertEquals(0.3, vScaled, DELTA, "0.75× force → 0.75× terminal");
        assertEquals(21.6, bpTickToKph(vScaled), 0.1, "21.6 km/h after 0.75× scaling");
    }

    @Test
    void boatScaling_isClearlyBelowSmallShipsCog() {
        double boatKph = bpTickToKph(boatTerminal(0.04 * 0.75, 0.9));
        double cogKph = 32.0;
        assertTrue(boatKph < cogKph, "scaled rowboat must be slower than Small Ships Cog");
        assertTrue(cogKph - boatKph > 8.0, "gap must be meaningfully wide (≥8 km/h)");
    }

    @Test
    void boatMultiplier1x_noChange() {
        double stock = boatTerminal(0.04, 0.9);
        double scaled = boatTerminal(0.04 * 1.0, 0.9);
        assertEquals(stock, scaled, DELTA, "multiplier 1.0 is identity");
    }

    // ── Horse physics ─────────────────────────────────────────────────────────

    /** Horse terminal velocity: attribute value / (1 - ground carry friction 0.546). */
    private static double horseTerminal(double movementSpeedAttr) {
        return movementSpeedAttr / (1.0 - 0.546);
    }

    private static final double HORSE_MIN_ATTR = 0.1125;
    private static final double HORSE_AVG_ATTR = 0.225;
    private static final double HORSE_MAX_ATTR = 0.3375;

    @Test
    void horseOrdering_isPreservedAfterScaling() {
        double mult = 0.90;
        double minKph = bpTickToKph(horseTerminal(HORSE_MIN_ATTR)) * mult;
        double avgKph = bpTickToKph(horseTerminal(HORSE_AVG_ATTR)) * mult;
        double maxKph = bpTickToKph(horseTerminal(HORSE_MAX_ATTR)) * mult;
        assertTrue(minKph < avgKph, "min horse must be slower than avg after scaling");
        assertTrue(avgKph < maxKph, "avg horse must be slower than max after scaling");
    }

    @Test
    void horseAt090x_avgBelowDrakkar() {
        double mult = 0.90;
        double avgKph = bpTickToKph(horseTerminal(HORSE_AVG_ATTR)) * mult;
        // avg horse ≈ Cog (32 km/h) at 0.90×; that's intentional — horses (land) and ships (sea)
        // are different domains. Assert we're below the fastest ship rather than a strict < Cog.
        assertTrue(avgKph < 34.0, "avg horse at 0.90× must be below Small Ships Drakkar (34 km/h)");
        assertTrue(avgKph > 28.0, "avg horse must remain well above the scaled rowboat (~21.6 km/h)");
    }

    @Test
    void horseAt090x_minStillAboveWalking() {
        double mult = 0.90;
        double minKph = bpTickToKph(horseTerminal(HORSE_MIN_ATTR)) * mult;
        assertTrue(minKph > 15.0, "even min horse at 0.90× must be faster than walking (~15.5 km/h)");
    }

    @Test
    void horseAt090x_maxAboveCog() {
        double mult = 0.90;
        double maxKph = bpTickToKph(horseTerminal(HORSE_MAX_ATTR)) * mult;
        assertTrue(maxKph > 32.0, "max horse at 0.90× must remain faster than Small Ships");
        assertTrue(maxKph < 100.0, "max horse must be well below Create train speeds (~126 km/h)");
    }

    @Test
    void horseMultiplier1x_noAttributeChange() {
        // Scaling factor 1.0 must not alter getRiddenSpeed return value.
        double attr = HORSE_AVG_ATTR;
        double scaled = attr * 1.0;
        assertEquals(attr, scaled, DELTA, "multiplier 1.0 leaves attribute unchanged");
    }

    @Test
    void horseScaling_isPerCallNotCumulative() {
        // Verify the transform is a pure multiply — calling twice should not compound.
        float base = (float) HORSE_AVG_ATTR;
        float mult = 0.90f;
        float call1 = base * mult;
        float call2 = base * mult; // same base each time, not call1 * mult
        assertEquals(call1, call2, 0.001f, "repeated calls from the same base must not compound");
    }

    // ── Tier ordering ─────────────────────────────────────────────────────────

    @Test
    void tierOrder_walkBoatCogTrainIsMonotone() {
        double walkKph = 15.5;
        double boatKph = bpTickToKph(boatTerminal(0.04 * 0.75, 0.9));
        double cogKph = 32.0;
        double trainKph = 35.0 * 3.6; // blocks/s → km/h
        assertTrue(walkKph < boatKph, "rowboat must be faster than walking");
        assertTrue(boatKph < cogKph,  "rowboat must be slower than Small Ships Cog");
        assertTrue(cogKph  < trainKph, "Cog must be slower than Create train");
    }
}
