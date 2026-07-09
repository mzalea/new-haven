package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Farmer's buy list (spec §4.1.1): the village buys wheat, carrots,
 * potatoes and beetroot back from players at modest, treasury-funded prices —
 * the early-game emerald faucet (promoted into v1, 2026-07-06). Bought crops
 * land in the village stores as real resellable stock.
 *
 * <p>Reuses {@link StockTable}: {@code weight} is each item's share of the
 * day's emerald buy budget, {@code batchSize} is crops per trade, and
 * {@code baseBatchPrice} is the emeralds the village pays for that batch. No
 * bread or seeds on the buy list — the village makes those, it doesn't import
 * them. Numbers are §8.2 placeholders — tune once the loop is playable.
 */
public final class FarmerBuy {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 1, 4, 1),
            new StockTable.Entry("minecraft:carrot", 1, 4, 1),
            new StockTable.Entry("minecraft:potato", 1, 4, 1),
            new StockTable.Entry("minecraft:beetroot", 1, 4, 1)));

    private FarmerBuy() {}
}
