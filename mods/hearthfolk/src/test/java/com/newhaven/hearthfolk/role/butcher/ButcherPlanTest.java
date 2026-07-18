package com.newhaven.hearthfolk.role.butcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.Test;

/**
 * The §5.1.1 schedule and the behaviors-note §3.3 fallbacks as pure decisions:
 * dawn walks when a target exists and starts the hearth early when none does;
 * midday displays only a dish that really exists.
 */
class ButcherPlanTest {

    private static ButcherSnapshot at(DayClock.Band band) {
        return new ButcherSnapshot(band, true, false, true, false);
    }

    @Test
    void scheduleFollowsTheSpec() {
        assertEquals(ButcherPlan.Action.MARKET_WALK, ButcherPlan.next(at(DayClock.Band.DAWN)));
        assertEquals(ButcherPlan.Action.HEARTH_LOOP, ButcherPlan.next(at(DayClock.Band.MORNING)));
        assertEquals(ButcherPlan.Action.MEAL_DISPLAY, ButcherPlan.next(at(DayClock.Band.MIDDAY)));
        assertEquals(ButcherPlan.Action.HEARTH_LOOP, ButcherPlan.next(at(DayClock.Band.AFTERNOON)));
        assertEquals(ButcherPlan.Action.GO_MEET, ButcherPlan.next(at(DayClock.Band.DUSK)));
        assertEquals(ButcherPlan.Action.REST, ButcherPlan.next(at(DayClock.Band.NIGHT)));
    }

    @Test
    void noMarketTargetStartsTheHearthEarly() {
        // §3.3: neither Fisher nor Farmer nor meeting point → skip the beat.
        ButcherSnapshot s = new ButcherSnapshot(DayClock.Band.DAWN, false, false, true, false);
        assertEquals(ButcherPlan.Action.HEARTH_LOOP, ButcherPlan.next(s));
    }

    @Test
    void finishedMarketWalkHandsDawnToTheHearth() {
        ButcherSnapshot s = new ButcherSnapshot(DayClock.Band.DAWN, true, true, true, false);
        assertEquals(ButcherPlan.Action.HEARTH_LOOP, ButcherPlan.next(s));
    }

    @Test
    void middayWithoutADishSkipsTheDisplayCleanly() {
        ButcherSnapshot s = new ButcherSnapshot(DayClock.Band.MIDDAY, true, true, false, false);
        assertEquals(ButcherPlan.Action.IDLE, ButcherPlan.next(s));
    }

    @Test
    void displayRunsOncePerDay() {
        ButcherSnapshot s = new ButcherSnapshot(DayClock.Band.MIDDAY, true, true, true, true);
        assertEquals(ButcherPlan.Action.IDLE, ButcherPlan.next(s));
    }
}
