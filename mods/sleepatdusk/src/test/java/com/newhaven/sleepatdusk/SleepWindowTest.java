package com.newhaven.sleepatdusk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Exhaustive checks on the pure dusk-window math — no Minecraft, fully deterministic. */
class SleepWindowTest {

    private static final int DUSK = 13000;
    private static final int DAWN = 23000;

    @Test
    void normalizesRawDayTimeToTimeOfDay() {
        assertEquals(0L, SleepWindow.timeOfDay(0));
        assertEquals(13000L, SleepWindow.timeOfDay(13000));
        assertEquals(1000L, SleepWindow.timeOfDay(25000)); // one full day + 1000
        assertEquals(23000L, SleepWindow.timeOfDay(-1000)); // floorMod, never negative
    }

    @Test
    void computesWholeDayIndex() {
        assertEquals(0L, SleepWindow.dayIndex(0));
        assertEquals(0L, SleepWindow.dayIndex(23999));
        assertEquals(1L, SleepWindow.dayIndex(24000));
        assertEquals(5L, SleepWindow.dayIndex(5 * 24000 + 13000));
    }

    @Test
    void dayTimeIsBeforeDusk() {
        assertFalse(SleepWindow.isSettleTime(0, DUSK, DAWN));
        assertFalse(SleepWindow.isSettleTime(6000, DUSK, DAWN)); // noon
        assertFalse(SleepWindow.isSettleTime(12999, DUSK, DAWN)); // one tick before dusk
    }

    @Test
    void duskWindowIsInclusiveStartExclusiveEnd() {
        assertTrue(SleepWindow.isSettleTime(13000, DUSK, DAWN)); // dusk itself settles
        assertTrue(SleepWindow.isSettleTime(18000, DUSK, DAWN)); // midnight
        assertTrue(SleepWindow.isSettleTime(22999, DUSK, DAWN)); // last settling tick
        assertFalse(SleepWindow.isSettleTime(23000, DUSK, DAWN)); // dawn wakes
    }

    @Test
    void emptyWindowNeverSettles() {
        for (long tod = 0; tod < SleepWindow.DAY_LENGTH; tod += 500) {
            assertFalse(SleepWindow.isSettleTime(tod, 13000, 13000), "equal bounds = empty at " + tod);
        }
    }

    @Test
    void windowCanWrapPastMidnight() {
        // dusk 13000 .. dawn 1000: settle through midnight into the small hours.
        assertTrue(SleepWindow.isSettleTime(13000, 13000, 1000));
        assertTrue(SleepWindow.isSettleTime(18000, 13000, 1000));
        assertTrue(SleepWindow.isSettleTime(23900, 13000, 1000));
        assertTrue(SleepWindow.isSettleTime(0, 13000, 1000)); // just past midnight, still settled
        assertTrue(SleepWindow.isSettleTime(999, 13000, 1000));
        assertFalse(SleepWindow.isSettleTime(1000, 13000, 1000)); // wakes at wrapped dawn
        assertFalse(SleepWindow.isSettleTime(6000, 13000, 1000)); // daytime
    }
}
