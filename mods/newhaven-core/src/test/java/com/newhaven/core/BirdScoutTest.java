package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure bird-scout cadence, direction, and message logic — no Minecraft. */
class BirdScoutTest {

    @Test
    void nextScanTick_usesIntervalWhenQuietAndCooldownWhenAlerted() {
        assertEquals(120L, BirdScout.nextScanTick(100L, false, 20, 200), "quiet: short interval");
        assertEquals(300L, BirdScout.nextScanTick(100L, true, 20, 200), "alerted: long cooldown");
    }

    @Test
    void nextScanTick_neverBusyLoopsOnZero() {
        assertEquals(101L, BirdScout.nextScanTick(100L, false, 0, 0), "a 0 cadence is floored to one tick");
    }

    @Test
    void direction_mapsTheEightPrincipalBearings() {
        assertEquals("N", BirdScout.direction(0, -10), "north is -Z");
        assertEquals("S", BirdScout.direction(0, 10), "south is +Z");
        assertEquals("E", BirdScout.direction(10, 0), "east is +X");
        assertEquals("W", BirdScout.direction(-10, 0), "west is -X");
        assertEquals("NE", BirdScout.direction(10, -10));
        assertEquals("SE", BirdScout.direction(10, 10));
        assertEquals("SW", BirdScout.direction(-10, 10));
        assertEquals("NW", BirdScout.direction(-10, -10));
    }

    @Test
    void pingText_readsPlainlyAndPluralizes() {
        assertEquals("Scout: 1 threat near. Nearest 8 blocks NE.",
                BirdScout.pingText(1, 8, "NE"));
        assertEquals("Scout: 3 threats near. Nearest 21 blocks S.",
                BirdScout.pingText(3, 21, "S"));
    }

    @Test
    void isThreat_coversMonstersAndNaturalistPredators() {
        assertTrue(BirdScout.isThreat(true, "minecraft:zombie"), "any MONSTER is a threat");
        // Naturalist predators are CREATURE-category, so the id set must catch them.
        assertTrue(BirdScout.isThreat(false, "naturalist:bear"), "bear (CREATURE) still a threat");
        assertTrue(BirdScout.isThreat(false, "naturalist:lion"), "lion (CREATURE) still a threat");
        assertTrue(BirdScout.isThreat(false, "naturalist:alligator"), "alligator (CREATURE) still a threat");
        assertTrue(BirdScout.isThreat(false, "naturalist:desert_scorpion"), "scorpions hunt players in the dark");
        assertTrue(BirdScout.isThreat(false, "naturalist:jungle_scorpion"), "scorpions hunt players in the dark");
    }

    @Test
    void isThreat_ignoresPassiveAnimals() {
        assertFalse(BirdScout.isThreat(false, "minecraft:cow"), "farm animal is not a threat");
        assertFalse(BirdScout.isThreat(false, "naturalist:deer"), "passive Naturalist animal is not a threat");
        assertFalse(BirdScout.isThreat(false, "naturalist:capybara"), "passive Naturalist animal is not a threat");
    }
}
