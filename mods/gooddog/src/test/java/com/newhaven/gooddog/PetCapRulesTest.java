package com.newhaven.gooddog;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Unit tests for the active-follower cap logic in {@link PetCapRules}. */
class PetCapRulesTest {

    // --- canActivate ---

    @Test
    void canActivateWhenEmpty() {
        assertTrue(PetCapRules.canActivate(0, 0, 3));
    }

    @Test
    void canActivateMixedUnderCap() {
        assertTrue(PetCapRules.canActivate(1, 1, 3)); // 2 active total, cap 3
    }

    @Test
    void canActivateWhenAtCapMinus1() {
        assertTrue(PetCapRules.canActivate(2, 0, 3));
        assertTrue(PetCapRules.canActivate(0, 2, 3));
        assertTrue(PetCapRules.canActivate(1, 1, 3));
    }

    @Test
    void blockedAtExactCap() {
        assertFalse(PetCapRules.canActivate(3, 0, 3));
        assertFalse(PetCapRules.canActivate(0, 3, 3));
        assertFalse(PetCapRules.canActivate(1, 2, 3));
        assertFalse(PetCapRules.canActivate(2, 1, 3));
    }

    @Test
    void blockedOverCap() {
        assertFalse(PetCapRules.canActivate(4, 0, 3));
        assertFalse(PetCapRules.canActivate(2, 2, 3));
    }

    // --- atActiveCap (inverse of canActivate) ---

    @Test
    void atActiveCapMirrorsCanActivate() {
        for (int dogs = 0; dogs <= 4; dogs++) {
            for (int pets = 0; pets <= 4; pets++) {
                assertEquals(!PetCapRules.canActivate(dogs, pets, 3),
                        PetCapRules.atActiveCap(dogs, pets, 3),
                        "dogs=" + dogs + " pets=" + pets);
            }
        }
    }

    // --- activeCount ---

    @Test
    void activeCountSumsCorrectly() {
        assertEquals(0, PetCapRules.activeCount(0, 0));
        assertEquals(3, PetCapRules.activeCount(2, 1));
        assertEquals(5, PetCapRules.activeCount(3, 2));
    }

    // --- custom cap ---

    @Test
    void customCapOf1() {
        assertFalse(PetCapRules.canActivate(1, 0, 1));
        assertFalse(PetCapRules.canActivate(0, 1, 1));
        assertTrue(PetCapRules.canActivate(0, 0, 1));
    }

    // --- parked pets do not count toward cap ---

    @Test
    void parkedPetsDoNotOccupySlot() {
        // Scenario: 3 owned pets, all parked (active=0). A 4th can still activate.
        // Ownership is unrestricted; the cap is only on active followers.
        assertTrue(PetCapRules.canActivate(0, 0, 3),
                "0 active → can activate regardless of how many are owned/parked");
        // Mixed: 2 parked (not counted), 1 active
        assertTrue(PetCapRules.canActivate(1, 0, 3),
                "1 active dog, 0 active pets → 2 more slots available");
    }
}
