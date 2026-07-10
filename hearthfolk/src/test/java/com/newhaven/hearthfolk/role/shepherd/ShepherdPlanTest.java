package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShepherdPlanTest {

    private static final int THRESHOLD = 6;

    private static ShepherdSnapshot snap(
            DayClock.Band band, boolean hasFlock, boolean shearReady, int carriedWool) {
        return new ShepherdSnapshot(Season.SPRING, band, hasFlock, shearReady, carriedWool, THRESHOLD);
    }

    @Test
    void nightAlwaysRests() {
        assertEquals(ShepherdPlan.Action.REST, ShepherdPlan.next(snap(DayClock.Band.NIGHT, true, true, 0)));
        assertEquals(ShepherdPlan.Action.REST, ShepherdPlan.next(snap(DayClock.Band.NIGHT, false, false, 9)));
    }

    @Test
    void duskGoesToMeet() {
        assertEquals(ShepherdPlan.Action.GO_MEET, ShepherdPlan.next(snap(DayClock.Band.DUSK, true, true, 3)));
    }

    @Test
    void dawnCommutesToPenWhenFlockExists() {
        assertEquals(ShepherdPlan.Action.PEN_COMMUTE, ShepherdPlan.next(snap(DayClock.Band.DAWN, true, false, 0)));
    }

    @Test
    void dawnIdlesWithNoFlock() {
        assertEquals(ShepherdPlan.Action.IDLE, ShepherdPlan.next(snap(DayClock.Band.DAWN, false, false, 0)));
    }

    @Test
    void morningShearsWhenASheepIsReady() {
        assertEquals(ShepherdPlan.Action.SHEAR_FLOCK, ShepherdPlan.next(snap(DayClock.Band.MORNING, true, true, 0)));
    }

    @Test
    void morningTendsWhenNothingToShear() {
        assertEquals(ShepherdPlan.Action.TEND_FLOCK, ShepherdPlan.next(snap(DayClock.Band.MORNING, true, false, 0)));
    }

    @Test
    void afternoonTendsWhenNothingToShear() {
        assertEquals(ShepherdPlan.Action.TEND_FLOCK, ShepherdPlan.next(snap(DayClock.Band.AFTERNOON, true, false, 1)));
    }

    @Test
    void middayDepositsCarriedWoolElseTends() {
        assertEquals(ShepherdPlan.Action.DEPOSIT, ShepherdPlan.next(snap(DayClock.Band.MIDDAY, true, false, 1)));
        assertEquals(ShepherdPlan.Action.TEND_FLOCK, ShepherdPlan.next(snap(DayClock.Band.MIDDAY, true, false, 0)));
    }

    @Test
    void fullPackDepositsEarlyInAWorkBand() {
        assertEquals(ShepherdPlan.Action.DEPOSIT, ShepherdPlan.next(snap(DayClock.Band.MORNING, true, true, THRESHOLD)));
        assertEquals(ShepherdPlan.Action.DEPOSIT, ShepherdPlan.next(snap(DayClock.Band.AFTERNOON, true, false, THRESHOLD)));
    }

    @Test
    void winterShelterSuppressesShearingAndTendsInstead() {
        // §5.2.3 winter shelter: no shear trips even with a ready sheep — the shop
        // sells stored wool, breeding is blocked in ShepherdBreeding.
        ShepherdSnapshot winter = new ShepherdSnapshot(
                Season.WINTER, DayClock.Band.MORNING, true, true, 0, THRESHOLD);
        assertEquals(ShepherdPlan.Action.TEND_FLOCK, ShepherdPlan.next(winter));
        // Any other season with a ready sheep still shears.
        for (Season s : Season.values()) {
            ShepherdSnapshot snap = new ShepherdSnapshot(s, DayClock.Band.MORNING, true, true, 0, THRESHOLD);
            ShepherdPlan.Action expected = s == Season.WINTER
                    ? ShepherdPlan.Action.TEND_FLOCK : ShepherdPlan.Action.SHEAR_FLOCK;
            assertEquals(expected, ShepherdPlan.next(snap), "season=" + s);
        }
    }

    @Test
    void noFlockDegradesEveryWorkBandToIdle() {
        // Environment contract (behaviors §1b): no animals → generic job-site beat.
        assertEquals(ShepherdPlan.Action.IDLE, ShepherdPlan.next(snap(DayClock.Band.MORNING, false, false, 0)));
        assertEquals(ShepherdPlan.Action.IDLE, ShepherdPlan.next(snap(DayClock.Band.AFTERNOON, false, false, 0)));
        assertEquals(ShepherdPlan.Action.IDLE, ShepherdPlan.next(snap(DayClock.Band.MIDDAY, false, false, 0)));
    }
}
