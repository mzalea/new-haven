package com.newhaven.hearthfolk.role.farmer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.farmer.FarmPlan.Action;
import com.newhaven.hearthfolk.village.DayClock.Band;
import org.junit.jupiter.api.Test;

class FarmPlanTest {

    /** Convenience: a summer farmer with a claim, carrying nothing, no target. */
    private static FarmSnapshot base(Band band) {
        return new FarmSnapshot(Season.SUMMER, band, true, false, 0, 8, false);
    }

    @Test
    void nightIsRestAndDuskIsMeetInEverySeason() {
        for (Season season : Season.values()) {
            assertEquals(Action.REST, FarmPlan.next(
                    new FarmSnapshot(season, Band.NIGHT, true, false, 0, 8, false)));
            assertEquals(Action.GO_MEET, FarmPlan.next(
                    new FarmSnapshot(season, Band.DUSK, true, false, 0, 8, false)));
        }
    }

    @Test
    void winterSwapsFieldWorkForFiresideIdle() {
        assertEquals(Action.SEEK_HEAT, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.DAWN, true, false, 0, 8, true)));
        assertEquals(Action.SEEK_HEAT, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.MIDDAY, true, false, 20, 8, true)));
        // Even carrying a full load in winter, it idles by the fire, not the fields.
        assertEquals(Action.GO_MEET, FarmPlan.next(
                new FarmSnapshot(Season.WINTER, Band.DUSK, true, false, 20, 8, true)));
    }

    @Test
    void unclaimedFarmerTakesAnAvailableStandFirst() {
        FarmSnapshot s = new FarmSnapshot(Season.SPRING, Band.DAWN, false, true, 0, 8, true);
        assertEquals(Action.CLAIM_STAND, FarmPlan.next(s));
    }

    @Test
    void unclaimedFarmerWithNoStandStillWorksTheFields() {
        FarmSnapshot s = new FarmSnapshot(Season.SPRING, Band.DAWN, false, false, 0, 8, true);
        assertEquals(Action.TEND_CROPS, FarmPlan.next(s), "no stand is not an error (Law 4)");

        FarmSnapshot idle = new FarmSnapshot(Season.SPRING, Band.DAWN, false, false, 0, 8, false);
        assertEquals(Action.IDLE, FarmPlan.next(idle));
    }

    @Test
    void depositsWhenPackReachesThreshold() {
        FarmSnapshot s = new FarmSnapshot(Season.SUMMER, Band.MORNING, true, false, 8, 8, true);
        assertEquals(Action.DEPOSIT_TO_SHOP, FarmPlan.next(s), "threshold reached → deposit over tend");
    }

    @Test
    void tendsWhenTargetPresentAndPackNotFull() {
        FarmSnapshot s = new FarmSnapshot(Season.SUMMER, Band.MORNING, true, false, 3, 8, true);
        assertEquals(Action.TEND_CROPS, FarmPlan.next(s));
    }

    @Test
    void middaySlotDepositsCarryThenIdles() {
        assertEquals(Action.DEPOSIT_TO_SHOP, FarmPlan.next(
                new FarmSnapshot(Season.SUMMER, Band.MIDDAY, true, false, 3, 8, true)),
                "midday banks whatever is carried");
        assertEquals(Action.IDLE, FarmPlan.next(
                new FarmSnapshot(Season.SUMMER, Band.MIDDAY, true, false, 0, 8, true)),
                "midday with empty pack idles at the composter");
    }

    @Test
    void banksLeftoversWhenFieldsAreExhausted() {
        FarmSnapshot carrying = new FarmSnapshot(Season.SUMMER, Band.AFTERNOON, true, false, 3, 8, false);
        assertEquals(Action.DEPOSIT_TO_SHOP, FarmPlan.next(carrying));

        FarmSnapshot empty = base(Band.AFTERNOON);
        assertEquals(Action.IDLE, FarmPlan.next(empty));
    }
}
