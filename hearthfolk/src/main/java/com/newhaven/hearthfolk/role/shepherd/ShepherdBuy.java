package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Shepherd's buy list (spec §5.2, behaviors §3.4): the village buys wheat
 * back from players as flock feed — small and low priority (the Farmer's own
 * faucet is the main crop sink; the shepherd only tops up breeding feed). Bought
 * wheat lands in the village stores and is what {@link ShepherdBreeding} spends
 * as feed surplus when it breeds under the cap.
 *
 * <p>Reuses {@link StockTable}: {@code weight} is the item's share of the day's
 * emerald buy budget, {@code batchSize} is wheat per trade, {@code
 * baseBatchPrice} is emeralds paid per batch. Numbers are §8.2 placeholders.
 */
public final class ShepherdBuy {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 1, 4, 1)));

    private ShepherdBuy() {}
}
