package com.newhaven.hearthfolk.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.economy.ProsperityTier;
import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Offer arithmetic (spec §3.4): remaining uses derive from real stock so offers
 * can never sell more than the stores hold, sold-out items vanish, and scarcity
 * pricing is monotonic (thinner stock is never cheaper).
 */
class OfferBuilderTest {

    private static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 4, 4, 1),
            new StockTable.Entry("minecraft:carrot", 3, 3, 1),
            new StockTable.Entry("minecraft:bread", 1, 1, 2)));

    private static final int CAP = 192; // Hamlet: 3 stacks × 64

    @Test
    void usesDeriveFromStockAndNeverOversell() {
        Map<String, Integer> stock = Map.of(
                "minecraft:wheat", 42,   // batch 4 → 10 uses, 2 stranded
                "minecraft:carrot", 3,   // batch 3 → 1 use
                "minecraft:bread", 7);   // batch 1 → 7 uses
        List<OfferSpec> offers = OfferBuilder.build(stock, TABLE, CAP, ProsperityTier.HAMLET);
        assertEquals(3, offers.size());
        for (OfferSpec offer : offers) {
            assertTrue(offer.sellableItems() <= stock.get(offer.itemId()),
                    offer.itemId() + " offer can oversell its stock");
        }
        assertEquals(10, offers.get(0).uses());
        assertEquals(1, offers.get(1).uses());
        assertEquals(7, offers.get(2).uses());
    }

    @Test
    void soldOutAndSubBatchItemsAreOmitted() {
        // 2 wheat is less than one 4-batch; carrot absent entirely.
        Map<String, Integer> stock = Map.of("minecraft:wheat", 2, "minecraft:bread", 1);
        List<OfferSpec> offers = OfferBuilder.build(stock, TABLE, CAP, ProsperityTier.HAMLET);
        assertEquals(1, offers.size());
        assertEquals("minecraft:bread", offers.get(0).itemId());
    }

    @Test
    void emptyStoresYieldNoOffers() {
        assertTrue(OfferBuilder.build(Map.of(), TABLE, CAP, ProsperityTier.HAMLET).isEmpty(),
                "bare stall must have zero offers, not an error (Law 4)");
    }

    @Test
    void scarcityPricingIsMonotonicInStock() {
        int itemCap = 96;
        int previous = Integer.MAX_VALUE;
        for (int stock = 1; stock <= itemCap; stock++) {
            int price = OfferBuilder.price(4, stock, itemCap, ProsperityTier.HAMLET);
            assertTrue(price <= previous, "price rose as stock deepened at " + stock);
            assertTrue(price >= 1, "price fell below one emerald");
            previous = price;
        }
        // The three plateaus: scarce ×2, thin ×1.5, healthy ×1.
        assertEquals(8, OfferBuilder.price(4, 10, itemCap, ProsperityTier.HAMLET));
        assertEquals(6, OfferBuilder.price(4, 30, itemCap, ProsperityTier.HAMLET));
        assertEquals(4, OfferBuilder.price(4, 60, itemCap, ProsperityTier.HAMLET));
    }

    @Test
    void prosperityShavesTheScarcityCeiling() {
        int itemCap = 96;
        // Scarce stock: Hamlet pays ×2, Town+ is capped at ×1.5 (§4.1.4).
        assertEquals(8, OfferBuilder.price(4, 5, itemCap, ProsperityTier.HAMLET));
        assertEquals(8, OfferBuilder.price(4, 5, itemCap, ProsperityTier.VILLAGE));
        assertEquals(6, OfferBuilder.price(4, 5, itemCap, ProsperityTier.TOWN));
        assertEquals(6, OfferBuilder.price(4, 5, itemCap, ProsperityTier.HAVEN));
    }

    @Test
    void invalidCapFailsLoudly() {
        assertThrows(IllegalArgumentException.class,
                () -> OfferBuilder.build(Map.of(), TABLE, 0, ProsperityTier.HAMLET));
    }

    // --- buy offers (§3.4/§4.1.1) ------------------------------------------

    private static final StockTable BUY = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 1, 4, 1),
            new StockTable.Entry("minecraft:carrot", 1, 4, 1),
            new StockTable.Entry("minecraft:potato", 1, 4, 1),
            new StockTable.Entry("minecraft:beetroot", 1, 4, 1)));

    @Test
    void buyOffersAreFlaggedAndPayFromBudget() {
        List<OfferSpec> buys = OfferBuilder.buildBuys(BUY, 8);
        assertEquals(4, buys.size(), "an even budget funds every buy entry");
        for (OfferSpec buy : buys) {
            assertTrue(buy.buy(), "buildBuys must flag every offer as a buy");
            assertEquals(2, buy.uses(), "share 2 / price 1 = 2 uses");
        }
    }

    @Test
    void totalBuyPayoutNeverExceedsTheBudget() {
        // Every budget from empty to well-funded: the sum of what the village
        // could pay out across all buy offers must stay within the budget —
        // the structural kill of villager-emerald printing.
        for (int budget = 0; budget <= 200; budget++) {
            int payout = 0;
            for (OfferSpec buy : OfferBuilder.buildBuys(BUY, budget)) {
                payout += buy.emeraldVolume();
            }
            assertTrue(payout <= budget,
                    "buy payout " + payout + " exceeded budget " + budget);
        }
    }

    @Test
    void zeroOrNegativeBudgetYieldsNoBuyOffers() {
        assertTrue(OfferBuilder.buildBuys(BUY, 0).isEmpty(), "no budget, no buy offers");
        assertTrue(OfferBuilder.buildBuys(BUY, -5).isEmpty(), "negative budget is empty, not an error");
    }

    @Test
    void aBudgetTooThinForAnyBatchBuysNothing() {
        // Four entries priced at 1 each; a budget of 3 can't fund all four but
        // never over-funds: at most 3 emeralds of buy volume, no fractional use.
        List<OfferSpec> buys = OfferBuilder.buildBuys(BUY, 3);
        int payout = buys.stream().mapToInt(OfferSpec::emeraldVolume).sum();
        assertTrue(payout <= 3, "thin budget over-funded buys");
    }
}
