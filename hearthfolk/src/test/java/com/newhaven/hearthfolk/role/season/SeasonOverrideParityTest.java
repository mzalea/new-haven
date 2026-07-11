package com.newhaven.hearthfolk.role.season;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.butcher.ButcherCook;
import com.newhaven.hearthfolk.role.fisher.FishPlan;
import com.newhaven.hearthfolk.role.herbalist.HerbalistBrew;
import com.newhaven.hearthfolk.role.fisher.FishSnapshot;
import com.newhaven.hearthfolk.village.DayClock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The lane's parity gate: the shipped {@code season_overrides} data files must
 * reproduce the previously hardcoded seasonal behavior <em>exactly</em>. The
 * oracles below are verbatim re-encodings of the deleted constants — the
 * Fisher's winter switch (fisher-stagecraft, ba37acf) and the Butcher's
 * autumn-120/winter-80 mult (14f8f03). Every season × band × carry/spot/
 * thunder combination is compared; any drift between data and old code fails
 * here by name.
 */
class SeasonOverrideParityTest {

    @BeforeAll
    static void seedShippedData() {
        ShippedSeasonOverrides.seed("fisher", "butcher", "herbalist");
    }

    /** The pre-port FishPlan.next, hardcoded winter rows and all. */
    private static FishPlan.Action legacyFishNext(FishSnapshot s) {
        if (s.thunderstorm()) {
            return s.band() == DayClock.Band.NIGHT ? FishPlan.Action.REST : FishPlan.Action.IDLE;
        }
        boolean winter = s.season() == Season.WINTER;
        return switch (s.band()) {
            case NIGHT -> FishPlan.Action.REST;
            case DUSK -> FishPlan.Action.GO_MEET;
            case AFTERNOON -> s.carriedCatch() > 0
                    ? FishPlan.Action.DEPOSIT_CATCH : FishPlan.Action.IDLE;
            case DAWN, MIDDAY -> winter ? FishPlan.Action.IDLE : legacyWorkingHours(s);
            case MORNING -> legacyWorkingHours(s);
        };
    }

    private static FishPlan.Action legacyWorkingHours(FishSnapshot s) {
        if (s.carriedCatch() >= s.depositThreshold()) {
            return FishPlan.Action.DEPOSIT_CATCH;
        }
        if (!s.hasSpot()) {
            return FishPlan.Action.SEEK_SPOT;
        }
        return FishPlan.Action.FISH;
    }

    /** The pre-port ButcherCook.seasonMultPercent. */
    private static int legacyButcherMult(Season season) {
        return switch (season) {
            case AUTUMN -> 120;
            case WINTER -> 80;
            default -> 100;
        };
    }

    /** The pre-port HerbalistBrew.seasonMultPercent (herbalist lane, 5176431). */
    private static int legacyHerbalistMult(Season season) {
        return season == Season.SPRING ? 120 : 100;
    }

    @Test
    void fisherDataReproducesTheHardcodedScheduleExactly() {
        int threshold = 4;
        for (Season season : Season.values()) {
            for (DayClock.Band band : DayClock.Band.values()) {
                for (int carried : new int[] {0, 1, threshold}) {
                    for (boolean hasSpot : new boolean[] {false, true}) {
                        for (boolean thunder : new boolean[] {false, true}) {
                            FishSnapshot s = new FishSnapshot(
                                    season, band, carried, threshold, hasSpot, thunder);
                            assertEquals(legacyFishNext(s), FishPlan.next(s),
                                    "drift at " + season + "/" + band + " carried=" + carried
                                            + " hasSpot=" + hasSpot + " thunder=" + thunder);
                        }
                    }
                }
            }
        }
    }

    @Test
    void butcherDataReproducesTheHardcodedMultExactly() {
        for (Season season : Season.values()) {
            assertEquals(legacyButcherMult(season), ButcherCook.seasonMultPercent(season),
                    "seasonMultPercent drift in " + season);
            assertEquals(
                    Math.max(0, ButcherCook.COOK_CAP * legacyButcherMult(season) / 100),
                    ButcherCook.dailyCap(ButcherCook.COOK_CAP, season),
                    "dailyCap drift in " + season);
        }
    }

    @Test
    void herbalistDataReproducesTheHardcodedMultExactly() {
        for (Season season : Season.values()) {
            assertEquals(legacyHerbalistMult(season), HerbalistBrew.seasonMultPercent(season),
                    "seasonMultPercent drift in " + season);
            assertEquals(
                    Math.max(0, HerbalistBrew.BREW_CAP * legacyHerbalistMult(season) / 100),
                    HerbalistBrew.dailyCap(HerbalistBrew.BREW_CAP, season),
                    "dailyCap drift in " + season);
        }
    }
}
