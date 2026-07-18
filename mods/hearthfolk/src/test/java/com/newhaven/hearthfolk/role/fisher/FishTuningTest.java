package com.newhaven.hearthfolk.role.fisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure catch-interval logic (§4.2.2 rain bonus). */
class FishTuningTest {

    @Test
    void rainShortensTheCatchInterval() {
        assertTrue(FishTuning.catchIntervalTicks(true) < FishTuning.catchIntervalTicks(false),
                "rain must shorten the wait between catches");
    }

    @Test
    void clearWeatherUsesTheBaseInterval() {
        assertEquals(FishTuning.BASE_CATCH_INTERVAL, FishTuning.catchIntervalTicks(false));
        assertEquals(FishTuning.RAIN_CATCH_INTERVAL, FishTuning.catchIntervalTicks(true));
    }
}
