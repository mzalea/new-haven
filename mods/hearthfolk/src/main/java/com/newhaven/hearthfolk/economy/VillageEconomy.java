package com.newhaven.hearthfolk.economy;

/**
 * The conserved economic state of one village (spec §3.5). Immutable; every
 * ledger operation returns a fresh instance. This is the single source of truth
 * the world is reconciled against on wake (§3.6) — theater never mutates it
 * directly.
 *
 * @param treasury        emerald account, never negative
 * @param foodStock       food units currently in the village stores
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
     * A worker deposit (or debug stocking): food units enter the village
     * stores. The per-item breakdown lives in {@code VillageStores}; this keeps
     * the conserved aggregate moving with it.
     */
    public VillageEconomy withDeposit(int foodAdded) {
        return new VillageEconomy(treasury, foodStock + Math.max(0, foodAdded), lastSimulatedDay);
    }

    /**
     * A completed player purchase: emeralds enter the treasury, sold food leaves
     * the stores. This is the effect of the trade-completion hook (§3.4), the one
     * external income source. Emeralds are only ever created here or by the
     * traveler trickle — never printed by the village itself.
     */
    public VillageEconomy withTrade(int foodSold, int emeraldsPaid) {
        return new VillageEconomy(
                treasury + Math.max(0, emeraldsPaid),
                Math.max(0, foodStock - Math.max(0, foodSold)),
                lastSimulatedDay);
    }

    /**
     * A completed player <em>sell</em> to the village — the buy-offer path
     * (§3.4/§4.1.1): the player's crops enter the stores as resellable stock
     * and the treasury pays the emeralds out. The village can only spend
     * emeralds it holds, so the payout is clamped to the treasury; the caller
     * ({@link com.newhaven.hearthfolk.village.Village#applyBuy}) sizes offer
     * uses so this clamp never actually bites. Treasury stays ≥ 0 — the
     * structural kill of the villager-emerald-printing exploit.
     */
    public VillageEconomy withBuy(int foodBought, int emeraldsPaid) {
        int paid = Math.min(Math.max(0, emeraldsPaid), treasury);
        return new VillageEconomy(
                treasury - paid,
                foodStock + Math.max(0, foodBought),
                lastSimulatedDay);
    }
}
