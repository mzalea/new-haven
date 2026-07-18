package com.newhaven.hearthfolk.role.herbalist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.Test;

/**
 * The §5.3 schedule and its environment-contract fallbacks as pure decisions:
 * dawn rounds when flora exists (outside winter), the stand brews morning and
 * afternoon, and no-flora / done / winter idle the dawn band cleanly.
 */
class HerbalistPlanTest {

    private static HerbalistSnapshot at(DayClock.Band band) {
        return new HerbalistSnapshot(Season.SPRING, band, true, false);
    }

    @Test
    void scheduleFollowsTheSpec() {
        assertEquals(HerbalistPlan.Action.BERRY_ROUND, HerbalistPlan.next(at(DayClock.Band.DAWN)));
        assertEquals(HerbalistPlan.Action.BREW_LOOP, HerbalistPlan.next(at(DayClock.Band.MORNING)));
        assertEquals(HerbalistPlan.Action.IDLE, HerbalistPlan.next(at(DayClock.Band.MIDDAY)));
        assertEquals(HerbalistPlan.Action.BREW_LOOP, HerbalistPlan.next(at(DayClock.Band.AFTERNOON)));
        assertEquals(HerbalistPlan.Action.GO_MEET, HerbalistPlan.next(at(DayClock.Band.DUSK)));
        assertEquals(HerbalistPlan.Action.REST, HerbalistPlan.next(at(DayClock.Band.NIGHT)));
    }

    @Test
    void noFloraSkipsTheDawnRoundCleanly() {
        // §3.6: zero qualifying flora → idle the dawn band, gather is honest zero.
        HerbalistSnapshot s = new HerbalistSnapshot(Season.SPRING, DayClock.Band.DAWN, false, false);
        assertEquals(HerbalistPlan.Action.IDLE, HerbalistPlan.next(s));
    }

    @Test
    void finishedRoundIdlesTheRestOfDawn() {
        HerbalistSnapshot s = new HerbalistSnapshot(Season.SPRING, DayClock.Band.DAWN, true, true);
        assertEquals(HerbalistPlan.Action.IDLE, HerbalistPlan.next(s));
    }

    @Test
    void winterCancelsTheRoundButNotTheBrew() {
        // §5.3.3: no rounds in winter; the stand still brews stored stock.
        HerbalistSnapshot dawn = new HerbalistSnapshot(Season.WINTER, DayClock.Band.DAWN, true, false);
        assertEquals(HerbalistPlan.Action.IDLE, HerbalistPlan.next(dawn));
        HerbalistSnapshot morning = new HerbalistSnapshot(Season.WINTER, DayClock.Band.MORNING, true, false);
        assertEquals(HerbalistPlan.Action.BREW_LOOP, HerbalistPlan.next(morning));
    }
}
