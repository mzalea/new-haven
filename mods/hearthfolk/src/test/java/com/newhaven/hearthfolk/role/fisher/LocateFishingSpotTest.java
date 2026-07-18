package com.newhaven.hearthfolk.role.fisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure spot-qualification + preference logic (§4.2.2). The world scan around
 * {@link LocateFishingSpot} is GameTested; this pins the {@link FishSpotScore} predicate.
 */
class LocateFishingSpotTest {

    @Test
    void shallowWaterNeverQualifies() {
        assertTrue(FishSpotScore.score(true, true, 1).isEmpty(),
                "1-deep water is below the 2-deep minimum, even at a dock");
        assertTrue(FishSpotScore.score(true, false, 0).isEmpty());
    }

    @Test
    void nothingToStandOnNeverQualifies() {
        assertTrue(FishSpotScore.score(false, true, 5).isEmpty(),
                "no solid stand block means no spot, however deep the water");
    }

    @Test
    void deepEnoughWaterQualifies() {
        assertTrue(FishSpotScore.score(true, false, FishSpotScore.MIN_WATER_DEPTH).isPresent());
    }

    @Test
    void dockOutranksPlainShoreline() {
        int dock = FishSpotScore.score(true, true, 3).orElseThrow();
        int shore = FishSpotScore.score(true, false, 3).orElseThrow();
        assertTrue(dock > shore, "a plank/fence dock must be preferred over plain shoreline");
    }

    @Test
    void scoresAreTheDeclaredConstants() {
        assertEquals(FishSpotScore.DOCK_SCORE, FishSpotScore.score(true, true, 2).orElseThrow());
        assertEquals(FishSpotScore.SHORE_SCORE, FishSpotScore.score(true, false, 2).orElseThrow());
    }
}
