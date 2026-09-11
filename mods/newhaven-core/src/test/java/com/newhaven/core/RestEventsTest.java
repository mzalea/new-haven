package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Behavior tests for RestMath.isNight — the night-gate used by RestEvents to block day-time bed use.
 *
 * <p>These guard the night window so a broken gate (accidentally allowing daytime sleep or blocking
 * night sleep) is caught before beta. The SereneSeasons clock-race bug that motivated the gate is
 * documented in RestEvents.
 */
class RestEventsTest {

    @Test
    void midnightIsNight() {
        // Day-time 18000 is midnight — well inside the sleepable window.
        assertTrue(RestMath.isNight(18000), "midnight must be within the sleepable night window");
    }

    @Test
    void noonIsNotNight() {
        assertFalse(RestMath.isNight(6000), "noon must be blocked — only actual night is sleepable");
    }

    @Test
    void earlyMorningIsNotNight() {
        assertFalse(RestMath.isNight(1000), "early morning must be blocked");
    }

    @Test
    void nightStartBoundaryIsInclusive() {
        assertTrue(RestMath.isNight(12542), "NIGHT_START tick must be sleepable");
        assertFalse(RestMath.isNight(12541), "one tick before NIGHT_START must be blocked");
    }

    @Test
    void nightEndBoundaryIsInclusive() {
        assertTrue(RestMath.isNight(23458), "NIGHT_END tick must be sleepable");
        assertFalse(RestMath.isNight(23459), "one tick after NIGHT_END must be blocked");
    }

    @Test
    void thunderstormDaytimeIsStillBlocked() {
        // Vanilla allows thunderstorm sleep even during daytime — our gate must veto it.
        // Any daytime value (< NIGHT_START or > NIGHT_END) represents this case.
        assertFalse(RestMath.isNight(6000), "thunderstorm daytime must be blocked");
        assertFalse(RestMath.isNight(500), "pre-dawn must be blocked");
    }
}
