package com.newhaven.tempo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure milking-cooldown decision logic — no Minecraft. */
class MilkCooldownTest {

    /** Pack default: 12000 day-clock ticks = twice per in-world day. */
    private static final long TICKS = 12000;
    private static final long NEVER = MilkCooldown.NEVER;

    @Test
    void neverMilked_isAllowedAndStamped() {
        MilkCooldown.Decision d = MilkCooldown.decide(TICKS, NEVER, 100_000L);
        assertFalse(d.block, "an animal that has never been milked can be milked");
        assertTrue(d.stamp, "a successful milking stamps the animal");
    }

    @Test
    void withinCooldownWindow_isRefused() {
        long last = 100_000L;
        MilkCooldown.Decision d = MilkCooldown.decide(TICKS, last, last + TICKS - 1);
        assertTrue(d.block, "a milking inside the cooldown window is refused");
        assertFalse(d.stamp, "a refused milking does not re-stamp");
    }

    @Test
    void exactlyAtCooldown_isAllowed() {
        long last = 100_000L;
        MilkCooldown.Decision d = MilkCooldown.decide(TICKS, last, last + TICKS);
        assertFalse(d.block, "the cooldown elapses at exactly cooldownTicks");
        assertTrue(d.stamp);
    }

    @Test
    void afterCooldown_isAllowedAndReStamped() {
        long last = 100_000L;
        MilkCooldown.Decision d = MilkCooldown.decide(TICKS, last, last + TICKS * 3);
        assertFalse(d.block);
        assertTrue(d.stamp, "milk has regenerated, so this milking re-stamps");
    }

    @Test
    void clockRanBackwards_isTreatedAsReady() {
        // Defensive: a stamp in the "future" (e.g. /time set) must not lock the animal forever.
        MilkCooldown.Decision d = MilkCooldown.decide(TICKS, 500_000L, 100_000L);
        assertFalse(d.block, "a now earlier than the stamp is treated as ready, not permanently blocked");
        assertTrue(d.stamp);
    }

    @Test
    void zeroTicks_disablesEnforcement() {
        MilkCooldown.Decision d = MilkCooldown.decide(0, 100_000L, 100_001L);
        assertFalse(d.block, "a 0 cooldown leaves milking unlimited (vanilla)");
        assertFalse(d.stamp, "with no cooldown, nothing is stamped");
    }

    @Test
    void milkingCadence_gatesToTwicePerDay() {
        // Step across two in-world days (48000 ticks) at 1000-tick intervals and count milkings.
        // With a 12000-tick cooldown, milk lands at 0, 12000, 24000, 36000, 48000 → 5 over the window.
        long last = NEVER;
        int milked = 0;
        for (long now = 0; now <= 48000; now += 1000) {
            MilkCooldown.Decision d = MilkCooldown.decide(TICKS, last, now);
            if (!d.block) {
                milked++;
                if (d.stamp) {
                    last = now;
                }
            }
        }
        assertTrue(milked == 5, "expected one milking per 12000-tick window, got " + milked);
    }
}
