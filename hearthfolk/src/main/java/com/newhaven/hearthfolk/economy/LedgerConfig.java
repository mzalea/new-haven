package com.newhaven.hearthfolk.economy;

/**
 * Tunable constants for the daily ledger (spec §3.5). Every value here is a
 * placeholder per open question §8.2 — the shape is fixed, the numbers get
 * tuned once the Farmer loop is playable for "self-sufficient steady state
 * without players, visible growth with them."
 *
 * <p>Food is tracked in abstract "food units"; one unit ≈ one sellable produce
 * item. Stand depth is {@code standStacks × stackSize} food units.
 *
 * @param consumptionPerVillager food units each villager eats per day
 * @param yieldPerCapacity       food units produced per unit of surveyed
 *                               capacity (e.g. per hydrated farmland block),
 *                               before season and worker scaling
 * @param perWorkerYieldCap      soft cap on one worker's daily production —
 *                               diminishing returns, "convenient never free"
 * @param stackSize              food units per stack (vanilla 64)
 * @param emeraldsPerFoodImport  famine-insurance import rate; deliberately
 *                               unfavorable so struggling villages stay broke
 *                               rather than starve (spec §3.5 import floor)
 * @param travelerTrickle        emeralds/day topped up toward {@link #trickleFloor}
 * @param trickleFloor           the trickle only tops the treasury up to here,
 *                               so an idle village reaches a true fixed point
 *                               instead of printing emeralds forever
 * @param seedTreasury           starting emeralds for a freshly discovered village
 * @param dailyBuyCap            most emeralds a village will pay players for
 *                               their crops in one day (§3.4/§3.5 daily volume
 *                               cap). Buy-offer uses are capped by this and by
 *                               the treasury balance, whichever is lower — the
 *                               village never pays out more than it holds.
 */
public record LedgerConfig(
        int consumptionPerVillager,
        int yieldPerCapacity,
        int perWorkerYieldCap,
        int stackSize,
        int emeraldsPerFoodImport,
        int travelerTrickle,
        int trickleFloor,
        int seedTreasury,
        int dailyBuyCap
) {
    /** Placeholder tuning (§8.2). */
    public static final LedgerConfig DEFAULT = new LedgerConfig(
            /* consumptionPerVillager */ 4,
            /* yieldPerCapacity        */ 1,
            /* perWorkerYieldCap       */ 32,
            /* stackSize               */ 64,
            /* emeraldsPerFoodImport   */ 2,
            /* travelerTrickle         */ 1,
            /* trickleFloor            */ 32,
            /* seedTreasury            */ 16,
            /* dailyBuyCap             */ 8
    );

    /** Stand food-unit capacity at the given prosperity tier. */
    public int stockCap(ProsperityTier tier) {
        return tier.standStacks() * stackSize;
    }
}
