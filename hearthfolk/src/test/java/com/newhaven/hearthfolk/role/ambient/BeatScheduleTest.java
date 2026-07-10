package com.newhaven.hearthfolk.role.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Band logic: swing/particle cadence and jittered sound interval stay in spec range. */
class BeatScheduleTest {

    @Test
    void swingPeriodStaysInSixtyToHundred() {
        for (long seed = -500; seed <= 500; seed++) {
            int p = new BeatSchedule(seed, 160).swingPeriod();
            assertTrue(p >= 60 && p <= 100, "swing period out of [60,100]: " + p + " (seed " + seed + ")");
        }
    }

    @Test
    void particleCadenceIsTwoOrThree() {
        for (long seed = -500; seed <= 500; seed++) {
            int e = new BeatSchedule(seed, 160).particleEvery();
            assertTrue(e == 2 || e == 3, "particleEvery not in {2,3}: " + e);
        }
    }

    @Test
    void soundIntervalStaysWithinTwentyFivePercent() {
        int base = 160;
        int maxJit = base * 25 / 100;
        for (long seed = -500; seed <= 500; seed++) {
            int i = new BeatSchedule(seed, base).soundInterval();
            assertTrue(i >= base - maxJit && i <= base + maxJit,
                    "sound interval jitter exceeded ±25%: " + i);
        }
    }

    @Test
    void scheduleIsStableForTheSameSeed() {
        BeatSchedule a = new BeatSchedule(1234L, 160);
        BeatSchedule b = new BeatSchedule(1234L, 160);
        assertEquals(a.swingPeriod(), b.swingPeriod());
        assertEquals(a.soundInterval(), b.soundInterval());
        assertEquals(a.particleEvery(), b.particleEvery());
    }

    @Test
    void differentSeedsDesyncSoTwoSmithsDontPhaseLock() {
        // Not a guarantee for every pair, but the mix must not collapse to one value.
        boolean anyDifferent = false;
        int first = new BeatSchedule(0, 160).soundInterval();
        for (long seed = 1; seed <= 50; seed++) {
            if (new BeatSchedule(seed, 160).soundInterval() != first) {
                anyDifferent = true;
                break;
            }
        }
        assertTrue(anyDifferent, "sound intervals never varied across seeds");
    }

    @Test
    void swingDueFiresExactlyOncePerPeriodAcrossAContiguousScan() {
        BeatSchedule s = new BeatSchedule(77L, 160);
        int period = s.swingPeriod();
        long from = 10_000;
        int swings = 0;
        for (long t = from + 1; t <= from + period * 4L; t++) {
            if (s.swingDue(t - 1, t)) {
                swings++;
            }
        }
        assertEquals(4, swings, "expected one swing per period over four periods");
    }

    @Test
    void windowSamplingMatchesPerTickCounting() {
        // A throttled (window) scan must catch exactly the boundaries a per-tick
        // scan would, no more and no fewer.
        BeatSchedule s = new BeatSchedule(-321L, 200);
        long start = 5_000;
        long end = 5_600;
        int perTick = 0;
        for (long t = start + 1; t <= end; t++) {
            if (s.soundDue(t - 1, t)) {
                perTick++;
            }
        }
        int windowed = 0;
        for (long t = start + 10; t <= end; t += 10) {
            if (s.soundDue(t - 10, t)) {
                windowed++;
            }
        }
        assertEquals(perTick, windowed, "windowed sampling missed or double-counted sound boundaries");
    }

    @Test
    void particleOnlyOnEveryNthSwing() {
        BeatSchedule s = new BeatSchedule(9L, 160);
        int period = s.swingPeriod();
        int every = s.particleEvery();
        // Walk the swing boundaries and count particle swings.
        int swingsChecked = 0;
        int particles = 0;
        for (long t = 0; t < period * every * 3L; t++) {
            if (s.swingDue(t - 1, t)) {
                swingsChecked++;
                if (s.particleOnSwingAt(t)) {
                    particles++;
                }
            }
        }
        assertTrue(swingsChecked > 0, "no swings observed");
        // Every Nth swing carries a particle: count is swings/every, ±1 for where
        // the window's first swing index lands relative to the cadence.
        int expected = swingsChecked / every;
        assertTrue(Math.abs(particles - expected) <= 1,
                "particle cadence off: " + particles + " particles for " + swingsChecked
                        + " swings every " + every);
        assertFalse(particles == swingsChecked, "particle fired on every swing");
    }
}
