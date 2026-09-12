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

    // --- spread / formation ---

    // Look ahead 10, hold within 2, lead <= 5, fan out on a 2-block ring.
    private static final Tuning SPREAD2 = new Tuning(10.0, 2.0, 5.0, 2.0);

    /** A single follower ignores spread and aims at the owner. */
    @Test
    void singleFollower_noSpreadOffset() {
        Aim aim = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, SPREAD2, 0, 1);
        assertEquals(10, aim.x(), EPS);
        assertEquals(10, aim.z(), EPS);
    }

    /** Two followers sit on opposite sides of the owner, each spread blocks out. */
    @Test
    void twoFollowers_fanToOppositeSlots() {
        Aim a0 = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, SPREAD2, 0, 2);
        Aim a1 = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, SPREAD2, 1, 2);
        // Each follow spot is 2 blocks from the owner (ignoring the dog's own offset from spot).
        assertEquals(2.0, Math.hypot(a0.x() - 10, a0.z() - 10), 1e-6);
        assertEquals(2.0, Math.hypot(a1.x() - 10, a1.z() - 10), 1e-6);
        // Opposite sides: the two spots are 2*spread apart.
        assertEquals(4.0, Math.hypot(a0.x() - a1.x(), a0.z() - a1.z()), 1e-6);
    }

    /** Spread 0 collapses all followers back onto the owner. */
    @Test
    void zeroSpread_allAimAtOwner() {
        Tuning noSpread = new Tuning(10.0, 2.0, 5.0, 0.0);
        Aim a0 = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, noSpread, 0, 3);
        Aim a1 = FollowPathing.aim(0, 0, 0, 10, 0, 10, 0, 0, noSpread, 1, 3);
        assertEquals(10, a0.x(), EPS);
        assertEquals(10, a1.x(), EPS);
    }

    /** Standoff is measured from the follow spot, not the owner: a dog on its spot holds. */
    @Test
    void holdsWhenOnItsSpreadSpot() {
        // Follower 0 of 2: spot is owner + (2, 0). Put the dog right on that spot.
        Aim aim = FollowPathing.aim(12, 0, 10, 10, 0, 10, 0, 0, SPREAD2, 0, 2);
        assertFalse(aim.move());
        assertEquals(12, aim.x(), EPS);
        assertEquals(10, aim.z(), EPS);
    }
}
