package com.newhaven.hearthfolk.role.fisher;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FishPlanTest {

    private static FishSnapshot snap(DayClock.Band band, int carried, boolean hasSpot) {
        return new FishSnapshot(Season.SPRING, band, carried, FishWork.DEPOSIT_THRESHOLD, hasSpot, false);
    }

    @Test
    void nightAlwaysRests() {
        assertEquals(FishPlan.Action.REST, FishPlan.next(snap(DayClock.Band.NIGHT, 0, false)));
        assertEquals(FishPlan.Action.REST, FishPlan.next(snap(DayClock.Band.NIGHT, 10, true)));
    }

    @Test
    void duskGoesToMeet() {
        assertEquals(FishPlan.Action.GO_MEET, FishPlan.next(snap(DayClock.Band.DUSK, 0, false)));
        assertEquals(FishPlan.Action.GO_MEET, FishPlan.next(snap(DayClock.Band.DUSK, 3, true)));
    }

    @Test
    void afternoonDepositsIfCarrying() {
        assertEquals(FishPlan.Action.DEPOSIT_CATCH,
                FishPlan.next(snap(DayClock.Band.AFTERNOON, 2, true)));
    }

    @Test
    void afternoonIdlesIfNoCatch() {
        assertEquals(FishPlan.Action.IDLE,
                FishPlan.next(snap(DayClock.Band.AFTERNOON, 0, true)));
    }

    @Test
    void thunderSendsHomeAtAnyWorkingBand() {
        for (DayClock.Band band : DayClock.Band.values()) {
            FishSnapshot s = new FishSnapshot(Season.SPRING, band, 0, 4, true, true);
            FishPlan.Action expected = band == DayClock.Band.NIGHT
                    ? FishPlan.Action.REST : FishPlan.Action.IDLE;
            assertEquals(expected, FishPlan.next(s), "thunderstorm at " + band);
        }
    }

    @Test
    void depositWhenInventoryFull() {
        assertEquals(FishPlan.Action.DEPOSIT_CATCH,
                FishPlan.next(snap(DayClock.Band.MORNING, FishWork.DEPOSIT_THRESHOLD, true)));
    }

    @Test
    void seekSpotWhenNoneKnown() {
        assertEquals(FishPlan.Action.SEEK_SPOT,
                FishPlan.next(snap(DayClock.Band.MORNING, 0, false)));
        assertEquals(FishPlan.Action.SEEK_SPOT,
                FishPlan.next(snap(DayClock.Band.DAWN, 0, false)));
    }

    @Test
    void fishWhenSpotKnownAndLightCatch() {
        assertEquals(FishPlan.Action.FISH,
                FishPlan.next(snap(DayClock.Band.MORNING, 1, true)));
        assertEquals(FishPlan.Action.FISH,
                FishPlan.next(snap(DayClock.Band.MIDDAY, 0, true)));
        assertEquals(FishPlan.Action.FISH,
                FishPlan.next(snap(DayClock.Band.DAWN, 2, true)));
    }

    @Test
    void worksAllSeasonsYearRoundAnchor() {
        // Fisher is the year-round anchor — no winter idle (§4.2.3)
        for (Season s : Season.values()) {
            FishSnapshot snap = new FishSnapshot(s, DayClock.Band.MORNING, 0, 4, true, false);
            assertEquals(FishPlan.Action.FISH, FishPlan.next(snap), "season=" + s);
        }
    }
}
