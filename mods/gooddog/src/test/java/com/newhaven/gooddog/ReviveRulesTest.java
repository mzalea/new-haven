package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReviveRulesTest {

    @Test
    void withinHome_zeroRadiusIsAnywhere() {
        assertTrue(ReviveRules.withinHome(1_000_000.0, 0));
        assertTrue(ReviveRules.withinHome(1_000_000.0, -1));
    }

    @Test
    void withinHome_insideAndOnBoundaryPass() {
        assertTrue(ReviveRules.withinHome(0.0, 16));
        assertTrue(ReviveRules.withinHome(16.0 * 16.0, 16)); // exactly on the boundary
    }

    @Test
    void withinHome_outsideFails() {
        assertFalse(ReviveRules.withinHome(16.0 * 16.0 + 0.1, 16));
    }

    @Test
    void reviveHealth_flooredAtOneHp() {
        assertEquals(1.0f, ReviveRules.clampReviveHealth(0.5, 40.0));
    }

    @Test
    void reviveHealth_cappedAtMaxHealth() {
        assertEquals(20.0f, ReviveRules.clampReviveHealth(999.0, 20.0));
    }

    @Test
    void reviveHealth_passesThroughOneHeart() {
        assertEquals(2.0f, ReviveRules.clampReviveHealth(2.0, 40.0));
    }
}
