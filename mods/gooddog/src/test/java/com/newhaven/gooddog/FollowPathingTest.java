package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.gooddog.FollowPathing.Aim;
import com.newhaven.gooddog.FollowPathing.Tuning;
import org.junit.jupiter.api.Test;

class FollowPathingTest {

    // Look ahead 10 ticks, hold within 2 blocks, and lead at most 5 blocks.
    private static final Tuning DEFAULTS = new Tuning(10.0, 2.0, 5.0);
    private static final double EPS = 1.0e-9;

    /** A far, still owner: aim straight at them and move (no lead to add). */
    @Test
    void stillOwner_aimsAtOwnerAndMoves() {
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, DEFAULTS);
        assertTrue(aim.move());
        assertEquals(10, aim.x(), EPS);
        assertEquals(10, aim.z(), EPS);
    }

    /** Owner walking +X: the aim leads ahead of the owner along +X, level on Z. */
    @Test
    void movingOwner_leadsAheadInTravelDirection() {
        double vel = 0.2; // blocks/tick; 0.2 * 10 lookahead = 2 blocks of lead, under the 5 cap
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 0, vel, 0, DEFAULTS);
        assertTrue(aim.move());
        assertEquals(12.0, aim.x(), EPS); // 2 blocks ahead of the owner
        assertEquals(0.0, aim.z(), EPS);  // no cross-track drift
    }

    /** The lead points along the velocity vector (diagonal keeps its direction). */
    @Test
    void diagonalOwner_leadIsParallelToVelocity() {
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0.1, 0.2, DEFAULTS);
        double leadX = aim.x() - 10;
        double leadZ = aim.z() - 10;
        // Same direction as velocity (0.1, 0.2): leadX/leadZ == vx/vz, and both are positive.
        assertTrue(leadX > 0 && leadZ > 0);
        assertEquals(0.1 / 0.2, leadX / leadZ, EPS);
    }

    /** Inside the stop distance, hold instead of moving or leading. */
    @Test
    void closeOwner_holdsAndDoesNotLead() {
        Aim aim = FollowPathing.aim(9, 0, 10, 10, 0, 10, 0.5, 0, DEFAULTS); // 1 block away, < stop 2
        assertFalse(aim.move());
        assertEquals(10, aim.x(), EPS); // aim stays on the owner, ignoring velocity
        assertEquals(10, aim.z(), EPS);
    }

    /** Exactly at the stop distance is still "close" (boundary holds). */
    @Test
    void atStopDistance_holds() {
        Aim aim = FollowPathing.aim(8, 0, 10, 10, 0, 10, 0, 0, DEFAULTS); // exactly 2 blocks
        assertFalse(aim.move());
    }

    @Test
    void verticalSeparation_stillMoves() {
        Aim aim = FollowPathing.aim(10, 0, 10, 10, 3, 10, 0, 0, DEFAULTS);
        assertTrue(aim.move());
        assertEquals(3, aim.y(), EPS);
    }

    /** A speed spike can't fling the aim past the cap: lead magnitude is bounded. */
    @Test
    void hugeVelocity_leadIsCappedAtMaxPredict() {
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 0, 100.0, 0, DEFAULTS); // absurd velocity
        double lead = aim.x() - 10;
        assertTrue(aim.move());
        assertEquals(5.0, lead, EPS); // clamped to maxPredictBlocks, not 100*10
    }

    /** Capping preserves direction: a huge diagonal lead has magnitude == cap. */
    @Test
    void hugeDiagonalVelocity_capsMagnitudeKeepsDirection() {
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 10, 30.0, 40.0, DEFAULTS);
        double leadX = aim.x() - 10;
        double leadZ = aim.z() - 10;
        assertEquals(5.0, Math.hypot(leadX, leadZ), EPS); // magnitude clamped to the cap
        assertEquals(30.0 / 40.0, leadX / leadZ, EPS);    // direction unchanged
    }

    /** Lookahead 0 disables anticipation: aim straight at a moving owner. */
    @Test
    void zeroLookahead_disablesLead() {
        Tuning noLead = new Tuning(0.0, 2.0, 5.0);
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 0, 0.5, 0.5, noLead);
        assertTrue(aim.move());
        assertEquals(10, aim.x(), EPS);
        assertEquals(0, aim.z(), EPS);
    }
}
