package com.newhaven.hearthfolk.economy;

/**
 * The conserved economic state of one village (spec §3.5). Immutable; every
 * ledger operation returns a fresh instance. This is the single source of truth
 * the world is reconciled against on wake (§3.6) — theater never mutates it
 * directly.
 *
 * @param treasury        emerald account, never negative
 * @param foodStock       food units currently on the village's stands
 * @param lastSimulatedDay day index the ledger has resolved through
 */
public record VillageEconomy(int treasury, int foodStock, long lastSimulatedDay) {

    public VillageEconomy {
        if (treasury < 0) {
            throw new IllegalArgumentException("treasury cannot be negative: " + treasury);
        }
        if (foodStock < 0) {
            throw new IllegalArgumentException("foodStock cannot be negative: " + foodStock);
        }
    }

    public static VillageEconomy seed(LedgerConfig config, long startDay) {
        return new VillageEconomy(config.seedTreasury(), 0, startDay);
    }

    public ProsperityTier tier() {
        return ProsperityTier.forTreasury(treasury);
    }

    /**
     * A completed player purchase: emeralds enter the treasury, sold food leaves
     * the stand. This is the effect of the trade-completion hook (§3.4), the one
     * external income source. Emeralds are only ever created here or by the
     * traveler trickle — never printed by the village itself.
     */
    public VillageEconomy withTrade(int foodSold, int emeraldsPaid) {
        return new VillageEconomy(
                treasury + Math.max(0, emeraldsPaid),
                Math.max(0, foodStock - Math.max(0, foodSold)),
                lastSimulatedDay);
    }
}
