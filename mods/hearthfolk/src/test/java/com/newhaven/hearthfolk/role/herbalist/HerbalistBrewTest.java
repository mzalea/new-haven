package com.newhaven.hearthfolk.role.herbalist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.season.ShippedSeasonOverrides;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The §5.3 brew arithmetic as pure math: the flora gate (honest zero), the
 * seasonal cap, and the round-robin over the two convenience brews. Law 5 is a
 * static property — the allow-list is exactly night vision and water breathing,
 * nothing combat.
 */
class HerbalistBrewTest {

    @BeforeAll
    static void seedShippedSeasonData() {
        // The spring mult rides data now (behaviors note §5); load the shipped
        // file so these tests assert the rows the mod actually ships.
        ShippedSeasonOverrides.seed("herbalist");
    }

    @Test
    void zeroFloraBrewsNothingRegardlessOfSeason() {
        for (Season season : Season.values()) {
            assertEquals(0, HerbalistBrew.brewCapacity(0, season),
                    "no flora must brew nothing in " + season);
        }
    }

    @Test
    void capacityIsFloraClampedByTheSeasonalCap() {
        // Below the cap, flora is the limit; above it, the cap is.
        assertEquals(1, HerbalistBrew.brewCapacity(1, Season.SUMMER));
        assertEquals(HerbalistBrew.dailyCap(HerbalistBrew.BREW_CAP, Season.SUMMER),
                HerbalistBrew.brewCapacity(100, Season.SUMMER));
    }

    @Test
    void springIsTheFloraPeak() {
        assertTrue(HerbalistBrew.dailyCap(HerbalistBrew.BREW_CAP, Season.SPRING)
                        > HerbalistBrew.dailyCap(HerbalistBrew.BREW_CAP, Season.SUMMER),
                "spring should out-yield the flat seasons (§5.3.3)");
    }

    @Test
    void brewRoundRobinsBothConvenienceBrews() {
        assertEquals(HerbalistBrew.BREWS.get(0), HerbalistBrew.brewFor(0));
        assertEquals(HerbalistBrew.BREWS.get(1), HerbalistBrew.brewFor(1));
        assertEquals(HerbalistBrew.BREWS.get(0), HerbalistBrew.brewFor(2));
    }

    @Test
    void allowListIsConvenienceOnly() {
        // Law 5: the brew list names only the diving-comfort line — never a
        // combat/regen/strength brew. Guards against a future widening.
        assertEquals(2, HerbalistBrew.BREWS.size());
        for (String brew : HerbalistBrew.BREWS) {
            assertTrue(brew.contains("night_vision") || brew.contains("water_breathing"),
                    "unexpected brew on the allow-list: " + brew);
        }
    }
}
