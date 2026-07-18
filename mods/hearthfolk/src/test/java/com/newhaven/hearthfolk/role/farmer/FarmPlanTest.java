package com.newhaven.hearthfolk.role.farmer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.farmer.FarmPlan.Action;
import com.newhaven.hearthfolk.village.DayClock.Band;
import org.junit.jupiter.api.Test;

class FarmPlanTest {

    /** Convenience: a summer farmer carrying nothing, no harvest target. */
    private static FarmSnapshot base(Band band) {
        return new FarmSnapshot(Season.SUMMER, band, 0, 8, false);
    }

    @Test
    void nightIsRestAndDuskIsMeetInEverySeason() {
        for (Season season : Season.values()) {
            assertEquals(Action.REST, FarmPlan.next(
                    new FarmSnapshot(season, Band.NIGHT, 0, 8, false)));
            assertEquals(Action.GO_MEET, FarmPlan.next(
                    new FarmSnapshot(season, Band.DUSK, 0, 8, false)));
        }
    }

    @Test
    void winterSwapsFieldWorkForFiresideIdle() {
        assertEquals(Action.SEEK_HEAT, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.DAWN, 0, 8, true)));
        assertEquals(Action.SEEK_HEAT, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.MIDDAY, 20, 8, true)));
        // Even carrying a full load in winter, it idles by the fire, not the fields.
        assertEquals(Action.GO_MEET, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.DUSK, 20, 8, true)));
    }

    @Test
    void depositsWhenPackReachesThreshold() {
        FarmSnapshot s = new FarmSnapshot(Season.SUMMER, Band.MORNING, 8, 8, true);
        assertEquals(Action.DEPOSIT_TO_STORES, FarmPlan.next(s), "threshold reached → deposit over tend");
    }

    @Test
    void tendsWhenTargetPresentAndPackNotFull() {
        FarmSnapshot s = new FarmSnapshot(Season.SUMMER, Band.MORNING, 3, 8, true);
        assertEquals(Action.TEND_CROPS, FarmPlan.next(s));

        FarmSnapshot idle = new FarmSnapshot(Season.SPRING, Band.DAWN, 0, 8, false);
        assertEquals(Action.IDLE, FarmPlan.next(idle), "no target, nothing carried → idle");
    }

    @Test
    void middaySlotDepositsCarryThenIdles() {
        assertEquals(Action.DEPOSIT_TO_STORES, FarmPlan.next(
                new FarmSnapshot(Season.SUMMER, Band.MIDDAY, 3, 8, true)),
                "midday banks whatever is carried");
        assertEquals(Action.IDLE, FarmPlan.next(
                new FarmSnapshot(Season.SUMMER, Band.MIDDAY, 0, 8, true)),
                "midday with empty pack idles at the composter");
    }

    @Test
    void banksLeftoversWhenFieldsAreExhausted() {
        FarmSnapshot carrying = new FarmSnapshot(Season.SUMMER, Band.AFTERNOON, 3, 8, false);
        assertEquals(Action.DEPOSIT_TO_STORES, FarmPlan.next(carrying));

        FarmSnapshot empty = base(Band.AFTERNOON);
        assertEquals(Action.IDLE, FarmPlan.next(empty));
    }
}
