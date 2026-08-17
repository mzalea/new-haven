package com.newhaven.hearthfolk.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.newhaven.hearthfolk.village.DayClock.Band;
import org.junit.jupiter.api.Test;

class DayClockTest {

    @Test
    void everyTickOfDayMapsToExactlyOneBand() {
        for (int t = 0; t < DayClock.TICKS_PER_DAY; t++) {
            Band band = DayClock.bandAt(t);
            assertNotNull(band);
            // Bands must be a clean partition: contained by its own band only.
            int matches = 0;
            for (Band b : Band.values()) {
                if (b.contains(t)) {
                    matches++;
                }
            }
            assertEquals(1, matches, "tick " + t + " matched " + matches + " bands");
        }
    }

    @Test
    void bandBoundariesAreHalfOpen() {
        assertEquals(Band.DAWN, DayClock.bandAt(0));
        assertEquals(Band.DAWN, DayClock.bandAt(1999));
        assertEquals(Band.MORNING, DayClock.bandAt(2000));
        assertEquals(Band.MIDDAY, DayClock.bandAt(6000));
        assertEquals(Band.DUSK, DayClock.bandAt(12000));
        assertEquals(Band.NIGHT, DayClock.bandAt(13000));
        assertEquals(Band.NIGHT, DayClock.bandAt(23999));
    }

    @Test
    void normalizesAcrossDayBoundariesAndNegatives() {
        assertEquals(0, DayClock.tickOfDay(0));
        assertEquals(500, DayClock.tickOfDay(24000 + 500));
        assertEquals(500, DayClock.tickOfDay(240000L + 500));
        // Negative day time (shouldn't happen in vanilla, but must not crash).
        assertEquals(23999, DayClock.tickOfDay(-1));
        assertEquals(Band.MORNING, DayClock.bandAt(24000L * 7 + 3000));
    }
}
