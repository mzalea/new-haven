package com.newhaven.followers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PartyRulesTest {

    @Test
    void canJoin_belowCap() {
        assertTrue(PartyRules.canJoin(0, 4));
        assertTrue(PartyRules.canJoin(3, 4));
    }

    @Test
    void canJoin_refusedAtAndOverCap() {
        assertFalse(PartyRules.canJoin(4, 4));
        assertFalse(PartyRules.canJoin(5, 4)); // an over-cap party (cap lowered) can't grow
        assertTrue(PartyRules.isFull(4, 4));
    }

    @Test
    void returnDay_isNextMorning() {
        assertEquals(1L, PartyRules.returnDayFor(0L));       // ran away at dawn day 0 -> day 1
        assertEquals(1L, PartyRules.returnDayFor(23000L));   // late day 0 -> day 1
        assertEquals(4L, PartyRules.returnDayFor(3L * 24000L + 5000L)); // midday day 3 -> day 4
    }

    @Test
    void returnDue_onlyAtOrAfterReturnDay() {
        assertFalse(PartyRules.returnDue(0L, 1L));
        assertTrue(PartyRules.returnDue(1L, 1L));
        assertTrue(PartyRules.returnDue(2L, 1L));
        assertFalse(PartyRules.returnDue(5L, -1L)); // not away
    }
}
