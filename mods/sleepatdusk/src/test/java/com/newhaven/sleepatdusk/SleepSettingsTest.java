package com.newhaven.sleepatdusk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The config-resolution logic on the pure {@link SleepSettings} snapshot. */
class SleepSettingsTest {

    @Test
    void vanillaDefaultSettlesNothing() {
        SleepSettings s = SleepSettings.VANILLA;
        assertTrue(s.enabled(), "master switch defaults on");
        assertFalse(s.anyEnabled(), "but no kind is enabled by default");
        for (MobKind kind : MobKind.values()) {
            assertFalse(s.settles(kind), kind + " must not settle at vanilla defaults");
        }
    }

    @Test
    void perKindFlagsGateIndependently() {
        SleepSettings s = new SleepSettings(true, 13000, 23000,
                true, false, false, false, true, false); // cow + deer on
        assertTrue(s.anyEnabled());
        assertTrue(s.settles(MobKind.COW));
        assertTrue(s.settles(MobKind.DEER));
        assertFalse(s.settles(MobKind.PIG));
        assertFalse(s.settles(MobKind.SHEEP));
        assertFalse(s.settles(MobKind.CHICKEN));
        assertFalse(s.settles(MobKind.DUCK));
    }

    @Test
    void masterDisableSuppressesTheWholeWindow() {
        SleepSettings on = new SleepSettings(true, 13000, 23000, true, true, true, true, true, true);
        SleepSettings off = new SleepSettings(false, 13000, 23000, true, true, true, true, true, true);
        long midnight = 18000;
        assertTrue(on.isSettleTime(midnight));
        assertFalse(off.isSettleTime(midnight), "disabled config is never settle-time");
    }

    @Test
    void isSettleTimeReflectsTheWindowAcrossADay() {
        SleepSettings s = new SleepSettings(true, 13000, 23000, true, false, false, false, false, false);
        assertFalse(s.isSettleTime(6000));   // noon
        assertTrue(s.isSettleTime(13000));    // dusk
        assertTrue(s.isSettleTime(18000));    // midnight
        assertFalse(s.isSettleTime(23000));   // dawn
        assertTrue(s.isSettleTime(24000 + 18000)); // next night, raw time > one day
    }
}
