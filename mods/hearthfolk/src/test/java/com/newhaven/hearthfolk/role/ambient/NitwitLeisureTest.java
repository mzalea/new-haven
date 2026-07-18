package com.newhaven.hearthfolk.role.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.role.ambient.NitwitPlan.Plan;
import org.junit.jupiter.api.Test;

/** The at-leisure predicate chain: every fallback resolves, nothing errors (§1b). */
class NitwitLeisureTest {

    @Test
    void watersideWithNoWorkerAlwaysLoitersByWater() {
        for (long seed = 0; seed < 200; seed++) {
            assertEquals(Plan.WATERSIDE, NitwitPlan.choose(true, false, false, seed));
        }
    }

    @Test
    void watersideAndWorkerSplitRoughlySixtyForty() {
        int waterside = 0;
        int workWatch = 0;
        for (long seed = 0; seed < 1000; seed++) {
            switch (NitwitPlan.choose(true, true, true, seed)) {
                case WATERSIDE -> waterside++;
                case WORK_WATCH -> workWatch++;
                default -> throw new AssertionError("unexpected plan with waterside+worker");
            }
        }
        // Waterside should dominate (~60%) but work-watch must get a real share (~40%).
        assertTrue(waterside > workWatch, "waterside did not dominate the 60/40 split");
        assertTrue(workWatch > 200, "work-watch share too small: " + workWatch + "/1000");
    }

    @Test
    void noWaterButWorkerWatches() {
        assertEquals(Plan.WORK_WATCH, NitwitPlan.choose(false, true, true, 5));
        assertEquals(Plan.WORK_WATCH, NitwitPlan.choose(false, false, true, 5));
    }

    @Test
    void noWaterNoWorkerLoitersAtMeetingPoint() {
        assertEquals(Plan.LOITER_CENTER, NitwitPlan.choose(false, true, false, 5));
    }

    @Test
    void nothingQualifiesFallsBackToWander() {
        // Bare village: no water, no meeting point, nobody working — never errors.
        assertEquals(Plan.WANDER, NitwitPlan.choose(false, false, false, 5));
    }
}
