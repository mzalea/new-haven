package com.newhaven.hearthfolk.economy;

/**
 * The conserved daily ledger (spec §3.5). One pure function resolves one day;
 * {@link #resolveDays} fast-forwards a hibernation gap in closed form (§3.6).
 * The same code path runs whether the day was performed as visible theater or
 * resolved abstractly — that identity is the honesty guarantee (§9.1).
 *
 * <p>Order of a day: traveler trickle → production → consumption → surplus to
 * stands (capped, full stock halts production) → deficit covered from stock then
 * from famine-insurance imports → anything still unmet is cosmetic.
 *
 * <p>Invariants (property-tested in {@code LedgerTest}):
 * <ul>
 *   <li>Emeralds are never created except by trickle; never paid out beyond what
 *       the treasury holds. Treasury stays ≥ 0.</li>
 *   <li>Food stock stays in {@code [0, stockCap]} and never goes negative.</li>
 *   <li>A self-sufficient village with no players reaches a fixed point and
 *       holds it indefinitely (no growth, no decay).</li>
 * </ul>
 */
public final class Ledger {

    private Ledger() {}

    public static DayResult resolveDay(VillageEconomy econ, EnvironmentSurvey survey,
                                       Season season, LedgerConfig config) {
        int stockCap = config.stockCap(econ.tier());

        // 1. Traveler trickle — a top-up toward the floor, not an emerald pump.
        // Below the floor it drips in; at or above it, nothing. That gives an
        // idle village a genuine fixed point instead of unbounded treasury.
        int trickleIn = 0;
        if (econ.treasury() < config.trickleFloor()) {
            trickleIn = Math.min(config.travelerTrickle(), config.trickleFloor() - econ.treasury());
        }
        int treasury = econ.treasury() + trickleIn;

        // 2. Production and 3. consumption.
        int produced = CapacityCurve.dailyYield(survey, season.yieldMultPercent(), config);
        int consumed = survey.population() * config.consumptionPerVillager();

        int food = econ.foodStock();
        int net = produced - consumed;
        int depositedToStock;
        int importedFood = 0;
        int treasurySpent = 0;
        int unmet = 0;

        if (net >= 0) {
            // Surplus to the stand, capped. Production beyond the cap is halted
            // (performed as leisure days when watched) — simply not created.
            int room = Math.max(0, stockCap - food);
            int added = Math.min(net, room);
            food += added;
            depositedToStock = added;
        } else {
            // Deficit: draw down the stand first, then buy the rest at the
            // unfavorable import rate while the treasury can afford it.
            int deficit = -net;
            int fromStock = Math.min(deficit, food);
            food -= fromStock;
            depositedToStock = -fromStock;

            int remaining = deficit - fromStock;
            if (remaining > 0 && config.emeraldsPerFoodImport() > 0) {
                int affordable = treasury / config.emeraldsPerFoodImport();
                importedFood = Math.min(remaining, affordable);
                treasurySpent = importedFood * config.emeraldsPerFoodImport();
                treasury -= treasurySpent;
                remaining -= importedFood;
            }
            unmet = remaining; // cosmetic: thin stock, no breeding — never death
        }

        VillageEconomy next = new VillageEconomy(treasury, food, econ.lastSimulatedDay() + 1);
        return new DayResult(next, produced, consumed, depositedToStock,
                importedFood, treasurySpent, trickleIn, unmet);
    }

    /**
     * Fast-forward {@code days} of hibernation in closed form (§3.6), assuming a
     * constant survey and season across the gap (survey re-runs weekly, seasons
     * change slowly). Returns the reconciled economy the world is set to on wake.
     */
    public static VillageEconomy resolveDays(VillageEconomy econ, EnvironmentSurvey survey,
                                             Season season, LedgerConfig config, int days) {
        VillageEconomy state = econ;
        for (int i = 0; i < days; i++) {
            state = resolveDay(state, survey, season, config).economy();
        }
        return state;
    }
}
