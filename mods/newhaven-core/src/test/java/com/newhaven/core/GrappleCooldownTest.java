package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure grappling-hook cooldown decision logic — no Minecraft. */
class GrappleCooldownTest {

    private static final int TICKS = 40;

    @Test
    void freshThrow_offCooldown_chargesAndAllows() {
        GrappleCooldown.Decision d = GrappleCooldown.decide(true, TICKS, false, false);
        assertFalse(d.block, "a first throw is never blocked");
        assertTrue(d.charge, "a successful throw charges the cooldown");
    }

    @Test
    void throw_whileOnCooldown_isRejected() {
        GrappleCooldown.Decision d = GrappleCooldown.decide(true, TICKS, false, true);
        assertTrue(d.block, "a throw during the cooldown window is rejected");
        assertFalse(d.charge, "a rejected throw does not re-charge");
    }

    @Test
    void reelIn_neverCharges_andIsNeverBlocked() {
        // Reel-in off cooldown: allowed, no charge.
        GrappleCooldown.Decision reelFresh = GrappleCooldown.decide(true, TICKS, true, false);
        assertFalse(reelFresh.block);
        assertFalse(reelFresh.charge, "reeling in must not charge the cooldown");

        // Reel-in while the item happens to be on cooldown (from the throw that put the hook out):
        // still allowed, still no charge — you can always retrieve your hook.
        GrappleCooldown.Decision reelDuring = GrappleCooldown.decide(true, TICKS, true, true);
        assertFalse(reelDuring.block, "reeling in is never blocked, even during the cooldown");
        assertFalse(reelDuring.charge);
    }

    @Test
    void disabledFlag_disablesEnforcement() {
        GrappleCooldown.Decision d = GrappleCooldown.decide(false, TICKS, false, true);
        assertFalse(d.block, "with the feature off, a throw is never blocked");
        assertFalse(d.charge, "with the feature off, nothing is charged");
    }

    @Test
    void zeroTicks_disablesEnforcement() {
        GrappleCooldown.Decision d = GrappleCooldown.decide(true, 0, false, false);
        assertFalse(d.block);
        assertFalse(d.charge, "a zero-tick cooldown never charges");
    }

    @Test
    void throwCadence_withCooldown_gatesRepeatedThrows() {
        // Model a spam of right-clicks against a simple cooldown timer and count how many THROWS land.
        // Without the cooldown (feature off) every click that isn't a reel-in throws; with it, throws
        // are gated to one per TICKS. Reel-in clicks are interleaved but never charge.
        assertEquals(241, landedThrowsOverWindow(false, TICKS, 240),
                "stock: every mashed attempt over 241 ticks throws (no gate)");
        assertEquals(7, landedThrowsOverWindow(true, TICKS, 240),
                "gated: at most one throw per 40-tick window over 240 ticks (t=0,40,...,240)");
    }

    /**
     * Simulate a player mashing the throw at every tick over {@code windowTicks} and count landed throws.
     * A landed throw sets the cooldown; while on cooldown further throw attempts are rejected. This is the
     * before/after cadence the GameTest also asserts against a real player.
     */
    private static int landedThrowsOverWindow(boolean enabled, int cooldownTicks, int windowTicks) {
        int landed = 0;
        int cooldownUntil = -1; // tick through which the item is still cooling down
        for (int t = 0; t <= windowTicks; t++) {
            boolean onCooldown = t <= cooldownUntil;
            GrappleCooldown.Decision d = GrappleCooldown.decide(enabled, cooldownTicks, false, onCooldown);
            if (!d.block) {
                landed++;
                if (d.charge) {
                    cooldownUntil = t + cooldownTicks - 1;
                }
            }
        }
        return landed;
    }
}
