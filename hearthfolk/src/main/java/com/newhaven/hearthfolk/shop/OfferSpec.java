package com.newhaven.hearthfolk.shop;

/**
 * One store-backed trade, Minecraft-free (spec §3.4): sell {@code batchSize} of
 * {@code itemId} for {@code emeraldCost} emeralds, {@code uses} times. Uses are
 * derived from current stock so the offer visibly sells out; the thin MC layer
 * ({@link VillageShop}) turns this into a vanilla {@code MerchantOffer}.
 */
public record OfferSpec(String itemId, int batchSize, int emeraldCost, int uses) {

    public OfferSpec {
        if (batchSize <= 0 || emeraldCost <= 0 || uses <= 0) {
            throw new IllegalArgumentException("offer for " + itemId + " must be positive in all fields");
        }
    }

    /** Items this offer can move before it sells out. Never exceeds stock. */
    public int sellableItems() {
        return batchSize * uses;
    }
}
