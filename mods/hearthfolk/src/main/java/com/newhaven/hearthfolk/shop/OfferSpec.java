package com.newhaven.hearthfolk.shop;

/**
 * One store-backed trade, Minecraft-free (spec §3.4). When {@code buy} is false
 * (the default, a sell): the village sells {@code batchSize} of {@code itemId}
 * for {@code emeraldCost} emeralds, {@code uses} times — uses derive from
 * current stock so the offer visibly sells out. When {@code buy} is true (the
 * §4.1.1 buy list): the village <em>pays</em> {@code emeraldCost} emeralds for
 * each {@code batchSize} of {@code itemId} the player brings, {@code uses}
 * times — uses derive from the treasury-funded daily budget. Either way the
 * thin MC layer ({@link VillageShop}) turns this into a vanilla
 * {@code MerchantOffer} (the cost/result slots are swapped for a buy).
 */
public record OfferSpec(String itemId, int batchSize, int emeraldCost, int uses, boolean buy) {

    public OfferSpec {
        if (batchSize <= 0 || emeraldCost <= 0 || uses <= 0) {
            throw new IllegalArgumentException("offer for " + itemId + " must be positive in all fields");
        }
    }

    /** Convenience for the common sell offer. */
    public static OfferSpec sell(String itemId, int batchSize, int emeraldCost, int uses) {
        return new OfferSpec(itemId, batchSize, emeraldCost, uses, false);
    }

    /** Convenience for a §4.1.1 buy offer. */
    public static OfferSpec buy(String itemId, int batchSize, int emeraldPrice, int uses) {
        return new OfferSpec(itemId, batchSize, emeraldPrice, uses, true);
    }

    /**
     * Items this offer moves at full use. For a sell this never exceeds stock;
     * for a buy it is the crops the player can off-load before the day's
     * treasury budget is spent.
     */
    public int sellableItems() {
        return batchSize * uses;
    }

    /** Emeralds this offer moves at full use (paid in for a sell, out for a buy). */
    public int emeraldVolume() {
        return emeraldCost * uses;
    }
}
