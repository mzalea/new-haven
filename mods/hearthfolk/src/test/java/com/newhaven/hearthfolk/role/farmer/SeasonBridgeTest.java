package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.economy.Season;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeasonBridgeTest {

    @Test
    void nullKeyReturnsSPRING() {
        assertEquals(Season.SPRING, SeasonBridge.fromKey(null));
    }

    @Test
    void springKeyReturnsSPRING() {
        assertEquals(Season.SPRING, SeasonBridge.fromKey("SPRING"));
    }

    @Test
    void knownKeysMapCorrectly() {
        assertEquals(Season.SUMMER, SeasonBridge.fromKey("SUMMER"));
        assertEquals(Season.AUTUMN, SeasonBridge.fromKey("AUTUMN"));
        assertEquals(Season.WINTER, SeasonBridge.fromKey("WINTER"));
    }

    @Test
    void fallAliasesToAUTUMN() {
        assertEquals(Season.AUTUMN, SeasonBridge.fromKey("FALL"));
    }

    @Test
    void unknownKeyFallsBackToSPRING() {
        assertEquals(Season.SPRING, SeasonBridge.fromKey("monsoon"));
    }
}
