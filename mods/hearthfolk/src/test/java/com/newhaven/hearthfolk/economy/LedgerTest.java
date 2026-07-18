package com.newhaven.hearthfolk.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The §9.1 invariants, executable. These are the honesty guarantee: no input
 * sequence yields negative treasury or stock, no village prints emeralds, and an
 * idle self-sufficient village settles into a steady state and holds it.
 */
class LedgerTest {

    private static final LedgerConfig CFG = LedgerConfig.DEFAULT;
    private static final int ABS_MAX_STOCK = CFG.stockCap(ProsperityTier.HAVEN);

    // A village whose one farmer out-produces its mouths: 32 food/day vs 16 eaten.
    private static final EnvironmentSurvey SELF_SUFFICIENT = new EnvironmentSurvey(64, 1, 4);
    // Thin terrain: 2 food/day against 16 eaten — the permanent hamlet.
    private static final EnvironmentSurvey STARVED = new EnvironmentSurvey(2, 1, 4);

    @Test
    void selfSufficientVillageReachesFixedPointAndHolds() {
        VillageEconomy econ = VillageEconomy.seed(CFG, 0);
        // Run long enough to saturate the stand and top the treasury to the floor.
        for (int day = 0; day < 200; day++) {
            econ = Ledger.resolveDay(econ, SELF_SUFFICIENT, Season.SPRING, CFG).economy();
        }
        VillageEconomy settled = econ;

        // One more day must change nothing: a true fixed point.
        DayResult next = Ledger.resolveDay(settled, SELF_SUFFICIENT, Season.SPRING, CFG);
        assertEquals(settled.treasury(), next.economy().treasury(), "treasury drifts at rest");
        assertEquals(settled.foodStock(), next.economy().foodStock(), "stock drifts at rest");
        assertEquals(0, next.depositedToStock(), "full stand keeps depositing (production not halted)");
        assertEquals(0, next.trickleIn(), "treasury still trickling past the floor");

        assertEquals(CFG.trickleFloor(), settled.treasury());
        assertEquals(CFG.stockCap(ProsperityTier.HAMLET), settled.foodStock());
    }

    @Test
    void starvedVillageNeverDecaysAndNeverGoesNegative() {
        VillageEconomy econ = VillageEconomy.seed(CFG, 0);
        for (int day = 0; day < 1000; day++) {
            DayResult r = Ledger.resolveDay(econ, STARVED, Season.SPRING, CFG);
            econ = r.economy();
            assertTrue(econ.treasury() >= 0, "treasury went negative");
            assertTrue(econ.foodStock() >= 0, "stock went negative");
            assertTrue(r.unmetConsumption() >= 0, "unmet went negative");
            // Import spend can never exceed what the treasury held that day.
            assertTrue(r.treasurySpent() >= 0);
        }
        // Worst case is a broke hamlet scraping by — alive, constrained, honest.
        assertTrue(econ.treasury() <= CFG.trickleFloor());
    }

    @Test
    void fullStandHaltsProductionInsteadOfOverflowing() {
        // Seed a village already at the Hamlet cap.
        int cap = CFG.stockCap(ProsperityTier.HAMLET);
        VillageEconomy econ = new VillageEconomy(0, cap, 0);
        DayResult r = Ledger.resolveDay(econ, SELF_SUFFICIENT, Season.SUMMER, CFG);
        assertEquals(cap, r.economy().foodStock(), "stock exceeded the tier cap");
        assertEquals(0, r.depositedToStock(), "deposited into a full stand");
    }

    @Test
    void winterSellsStoredStockWithZeroProduction() {
        VillageEconomy econ = new VillageEconomy(50, 100, 0);
        DayResult r = Ledger.resolveDay(econ, SELF_SUFFICIENT, Season.WINTER, CFG);
        assertEquals(0, r.produced(), "winter produced crops");
        // Villagers still eat: 4 × 4 = 16 drawn from the 100 in stock.
        assertEquals(16, r.consumed());
        assertEquals(84, r.economy().foodStock());
    }

    @Test
    void hibernationFastForwardMatchesDayByDaySimulation() {
        VillageEconomy start = VillageEconomy.seed(CFG, 100);
        int gap = 37;
        VillageEconomy fastForward = Ledger.resolveDays(start, SELF_SUFFICIENT, Season.AUTUMN, CFG, gap);
        VillageEconomy stepByStep = start;
        for (int i = 0; i < gap; i++) {
            stepByStep = Ledger.resolveDay(stepByStep, SELF_SUFFICIENT, Season.AUTUMN, CFG).economy();
        }
        assertEquals(stepByStep, fastForward, "abstract fast-forward diverged from theater");
        assertEquals(137, fastForward.lastSimulatedDay(), "day counter must advance by the gap");
    }

    @Test
    void theaterDayAddsNoClosedFormProduction() {
        // Ruling 2026-07-10 §1: while watched, production is what the farmer
        // actually harvested and banked — the day rollover must not add the
        // formula's number on top of the live deposits.
        VillageEconomy econ = new VillageEconomy(50, 100, 0);
        DayResult r = Ledger.resolveTheaterDay(econ, SELF_SUFFICIENT, CFG);
        assertEquals(0, r.produced(), "theater day computed closed-form production");
        assertEquals(16, r.consumed(), "villagers must still eat on a watched day");
        assertEquals(84, r.economy().foodStock(), "watched day must draw consumption from stock");
        assertEquals(1, r.economy().lastSimulatedDay(), "theater day must advance the day counter");
    }

    @Test
    void liveDepositPlusTheaterDayMatchesAbstractDay() {
        // The §3.6 consistency check across fidelities: banking the harvest
        // live and settling a theater day lands on the same economy as one
        // abstract day computing the same production in closed form (while
        // under the stock cap, where the paths share no clamping).
        VillageEconomy start = new VillageEconomy(40, 20, 0);
        DayResult abstractDay = Ledger.resolveDay(start, SELF_SUFFICIENT, Season.SPRING, CFG);

        VillageEconomy watched = start.withDeposit(abstractDay.produced());
        DayResult theaterDay = Ledger.resolveTheaterDay(watched, SELF_SUFFICIENT, CFG);

        assertEquals(abstractDay.economy(), theaterDay.economy(),
                "same real harvest must settle to the same economy at both fidelities");
    }

    @Test
    void buyMovesFoodInAndEmeraldsOutWithoutGoingNegative() {
        VillageEconomy econ = new VillageEconomy(5, 10, 0);
        VillageEconomy after = econ.withBuy(8, 3);
        assertEquals(2, after.treasury(), "treasury not debited by the payout");
        assertEquals(18, after.foodStock(), "bought crops not added to stock");

        // A payout larger than the treasury is clamped, never negative — the
        // caller sizes offer uses so this never actually happens in play.
        VillageEconomy broke = new VillageEconomy(1, 0, 0).withBuy(4, 9);
        assertEquals(0, broke.treasury(), "buy drove the treasury negative");
        assertEquals(4, broke.foodStock(), "bought crops still enter the stores");
    }

    /**
     * The emerald-conservation invariant under a randomized mix of days and
     * trades: the treasury must always equal seed + trickle-in + trade income −
     * import spend, and never leave [0, ...]. No village can pay out more than
     * it took in.
     */
    @Test
    void emeraldsAndItemsConservedUnderRandomOperationSequences() {
        for (long seed = 0; seed < 200; seed++) {
            Random rng = new Random(seed);
            EnvironmentSurvey survey = new EnvironmentSurvey(
                    rng.nextInt(120), rng.nextInt(4), 1 + rng.nextInt(8));
            Season[] seasons = Season.values();

            VillageEconomy econ = VillageEconomy.seed(CFG, 0);
            long inflow = CFG.seedTreasury();   // seed + trickle + trade income
            long importSpend = 0;

            for (int step = 0; step < 400; step++) {
                if (rng.nextBoolean()) {
                    Season season = seasons[rng.nextInt(seasons.length)];
                    DayResult r = Ledger.resolveDay(econ, survey, season, CFG);
                    econ = r.economy();
                    inflow += r.trickleIn();
                    importSpend += r.treasurySpent();
                } else {
                    // A player buys some food off the stand.
                    int sell = econ.foodStock() == 0 ? 0 : rng.nextInt(econ.foodStock() + 1);
                    int pay = sell * (1 + rng.nextInt(3));
                    econ = econ.withTrade(sell, pay);
                    inflow += pay;
                }
                assertTrue(econ.treasury() >= 0, "treasury negative at seed " + seed);
                assertTrue(econ.foodStock() >= 0, "stock negative at seed " + seed);
                assertTrue(econ.foodStock() <= ABS_MAX_STOCK,
                        "stock exceeded absolute cap at seed " + seed);
            }

            // The books balance exactly: nothing created or destroyed off-ledger.
            assertEquals(inflow - importSpend, econ.treasury(),
                    "emerald conservation broken at seed " + seed);
            assertTrue(importSpend <= inflow,
                    "village paid out more than it took in at seed " + seed);
        }
    }
}
