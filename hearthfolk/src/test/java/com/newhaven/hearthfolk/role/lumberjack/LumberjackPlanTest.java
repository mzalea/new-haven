package com.newhaven.hearthfolk.role.lumberjack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.Test;

/**
 * The §4.3.2 schedule, §4.3.3 seasonal overrides, and the §1b environment
 * contract as pure decisions — the whole matrix without a server. A snapshot is
 * (season, band, carriedWood, threshold, canPlant, canFell).
 */
class LumberjackPlanTest {

    private static final int THRESHOLD = 6;

    private static LumberjackSnapshot s(Season season, DayClock.Band band, int wood,
                                        boolean canPlant, boolean canFell) {
        return new LumberjackSnapshot(season, band, wood, THRESHOLD, canPlant, canFell);
    }

    @Test
    void nightRestsAndDuskMeets() {
        assertEquals(LumberjackPlan.Action.REST,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.NIGHT, 0, true, true)));
        assertEquals(LumberjackPlan.Action.GO_MEET,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.DUSK, 4, true, true)));
    }

    @Test
    void middayDepositsWhenCarryingElseWorks() {
        assertEquals(LumberjackPlan.Action.DEPOSIT,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.MIDDAY, 1, true, true)));
        // Empty-handed at midday falls through to work (summer midday = plant).
        assertEquals(LumberjackPlan.Action.PLANT_ROUND,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.MIDDAY, 0, true, true)));
    }

    @Test
    void fullPackDepositsEarlyInAnyWorkBand() {
        assertEquals(LumberjackPlan.Action.DEPOSIT,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.MORNING, THRESHOLD, true, true)));
    }

    @Test
    void summerMorningFellsAfternoonPlants() {
        assertEquals(LumberjackPlan.Action.GROVE_TRIP,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.MORNING, 0, true, true)));
        assertEquals(LumberjackPlan.Action.PLANT_ROUND,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.AFTERNOON, 0, true, true)));
    }

    @Test
    void springPlantsFirst() {
        assertEquals(LumberjackPlan.Action.PLANT_ROUND,
                LumberjackPlan.next(s(Season.SPRING, DayClock.Band.MORNING, 0, true, true)));
        // Nowhere to plant → spring still fells if it can.
        assertEquals(LumberjackPlan.Action.GROVE_TRIP,
                LumberjackPlan.next(s(Season.SPRING, DayClock.Band.MORNING, 0, false, true)));
    }

    @Test
    void autumnFellsFirst() {
        assertEquals(LumberjackPlan.Action.GROVE_TRIP,
                LumberjackPlan.next(s(Season.AUTUMN, DayClock.Band.AFTERNOON, 0, true, true)));
        // No tree → autumn still plants if it can.
        assertEquals(LumberjackPlan.Action.PLANT_ROUND,
                LumberjackPlan.next(s(Season.AUTUMN, DayClock.Band.AFTERNOON, 0, true, false)));
    }

    @Test
    void winterNeverPlantsOnlyRareFells() {
        // Winter: DT dormancy — planting is off even when ground is open.
        assertEquals(LumberjackPlan.Action.JOBSITE_BEAT,
                LumberjackPlan.next(s(Season.WINTER, DayClock.Band.MORNING, 0, true, false)));
        assertEquals(LumberjackPlan.Action.GROVE_TRIP,
                LumberjackPlan.next(s(Season.WINTER, DayClock.Band.MORNING, 0, true, true)));
    }

    @Test
    void environmentContractBarrenVillageFloorsToJobsite() {
        // §1b: neither plantable nor fellable → the villager still visibly works,
        // wood honestly zero. Every season, every work band.
        for (Season season : Season.values()) {
            for (DayClock.Band band : new DayClock.Band[]{
                    DayClock.Band.DAWN, DayClock.Band.MORNING, DayClock.Band.AFTERNOON}) {
                assertEquals(LumberjackPlan.Action.JOBSITE_BEAT,
                        LumberjackPlan.next(s(season, band, 0, false, false)),
                        "barren " + season + "/" + band + " must floor to the job-site beat");
            }
        }
    }

    @Test
    void noTreeButPlantableStaysProductive() {
        // The recovery path (lane brief §1): no fellable tree, but he can plant
        // his own future stock — never the barren floor while ground remains.
        assertEquals(LumberjackPlan.Action.PLANT_ROUND,
                LumberjackPlan.next(s(Season.SUMMER, DayClock.Band.MORNING, 0, true, false)));
    }
}
