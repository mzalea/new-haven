package com.newhaven.foodeffects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Season name parsing in both directions (config JSON names, Serene Seasons keys). */
class SeasonTest {

    @Test
    void configNamesParse() {
        assertEquals(Season.SPRING, Season.fromConfigName("spring"));
        assertEquals(Season.SUMMER, Season.fromConfigName("summer"));
        assertEquals(Season.AUTUMN, Season.fromConfigName("autumn"));
        assertEquals(Season.WINTER, Season.fromConfigName("winter"));
    }

    @Test
    void configNamesAreCaseInsensitiveAndTrimmed() {
        assertEquals(Season.SUMMER, Season.fromConfigName("  SUMMER "));
        assertEquals(Season.AUTUMN, Season.fromConfigName("Fall"));
    }

    @Test
    void unknownOrNullConfigNameIsNull() {
        assertNull(Season.fromConfigName(null));
        assertNull(Season.fromConfigName("harvest"));
        assertNull(Season.fromConfigName(""));
    }

    @Test
    void sereneKeysMapWithSpringFallback() {
        assertEquals(Season.SUMMER, Season.fromSereneKey("SUMMER"));
        assertEquals(Season.AUTUMN, Season.fromSereneKey("AUTUMN"));
        assertEquals(Season.AUTUMN, Season.fromSereneKey("FALL"));
        assertEquals(Season.WINTER, Season.fromSereneKey("WINTER"));
        assertEquals(Season.SPRING, Season.fromSereneKey("SPRING"));
    }

    @Test
    void unknownOrNullSereneKeyFallsBackToSpring() {
        assertEquals(Season.SPRING, Season.fromSereneKey(null));
        assertEquals(Season.SPRING, Season.fromSereneKey("MUD_SEASON"));
    }
}
