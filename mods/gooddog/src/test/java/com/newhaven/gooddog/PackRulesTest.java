package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PackRulesTest {

    @Test
    void canRegister_belowCap() {
        assertTrue(PackRules.canRegister(0, 4));
        assertTrue(PackRules.canRegister(3, 4));
    }

    @Test
    void canRegister_refusedAtAndOverCap() {
        assertFalse(PackRules.canRegister(4, 4));
        assertFalse(PackRules.canRegister(5, 4)); // grandfathered over-cap can't grow
        assertTrue(PackRules.isFull(4, 4));
    }

    @Test
    void returnDay_isNextMorning() {
        assertEquals(1L, PackRules.returnDayFor(0L));       // ran away at dawn day 0 → day 1
        assertEquals(1L, PackRules.returnDayFor(23000L));   // late day 0 → day 1
        assertEquals(4L, PackRules.returnDayFor(3L * 24000L + 5000L)); // midday day 3 → day 4
    }

    @Test
    void returnDue_onlyAtOrAfterReturnDay() {
        assertFalse(PackRules.returnDue(0L, 1L));
        assertTrue(PackRules.returnDue(1L, 1L));
        assertTrue(PackRules.returnDue(2L, 1L));
        assertFalse(PackRules.returnDue(5L, -1L)); // not away
    }
}
