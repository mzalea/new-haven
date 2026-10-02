package com.newhaven.followers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReviveRulesTest {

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
