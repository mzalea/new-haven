package com.newhaven.gooddog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure-logic tests for care-scaled regen (DOG_MOD_SPEC §3.3): a run-down dog
 * heals nothing, a well-tended one heals fast, and feeding + bond both help.
 */
class DogRegenTest {

    private static final int BOND_MAX = 100;
    private static final int FED_WINDOW = 6000;
    private static final double MAX_HEAL = 1.0;

    private static double heal(int bond, long ticksSinceFed) {
        return DogRegen.healPerInterval(bond, BOND_MAX, ticksSinceFed, FED_WINDOW, MAX_HEAL);
    }

    @Test
    void runDownDogHealsNothing() {
        // No bond, never fed within the window → run-down → no regen.
        assertEquals(0.0, heal(0, Long.MAX_VALUE / 2), 1e-9);
    }

    @Test
    void wellTendedDogHealsFast() {
        // Full bond and freshly fed → full care → the whole per-interval heal.
        assertEquals(MAX_HEAL, heal(BOND_MAX, 0), 1e-9);
    }

    @Test
    void feedingAndBondBothRaiseRegen() {
        double neglected = heal(0, FED_WINDOW + 1);      // 0
        double bondOnly = heal(BOND_MAX, FED_WINDOW + 1); // bond weight only
        double fedOnly = heal(0, 0);                      // fed weight only
        double both = heal(BOND_MAX, 0);                  // full

        assertTrue(bondOnly > neglected, "bond alone should heal more than neglect");
        assertTrue(fedOnly > neglected, "recent feeding alone should heal more than neglect");
        assertTrue(both > bondOnly, "feeding on top of bond should heal more than bond alone");
        assertTrue(both > fedOnly, "bond on top of feeding should heal more than feeding alone");
    }

    @Test
    void careScoreIsBounded() {
        assertEquals(0.0, DogRegen.careScore(0, BOND_MAX, FED_WINDOW + 1, FED_WINDOW), 1e-9);
        assertEquals(1.0, DogRegen.careScore(BOND_MAX, BOND_MAX, 0, FED_WINDOW), 1e-9);
        // Over-max bond can't push care above 1.
        assertEquals(1.0, DogRegen.careScore(BOND_MAX * 5, BOND_MAX, 0, FED_WINDOW), 1e-9);
    }
}
