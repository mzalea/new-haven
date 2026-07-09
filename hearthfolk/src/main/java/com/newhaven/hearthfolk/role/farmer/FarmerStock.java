package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Farmer's stock table (spec §4.1.1): field crops plus bread. Weights skew
 * toward wheat (it's also the bread feedstock flavor-wise); batch sizes keep
 * every offer at whole-emerald prices. Numbers are §8.2 placeholders — tune once
 * the loop is playable.
 */
public final class FarmerStock {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 4, 4, 1),
            new StockTable.Entry("minecraft:carrot", 3, 3, 1),
            new StockTable.Entry("minecraft:potato", 3, 3, 1),
            new StockTable.Entry("minecraft:beetroot", 2, 3, 1),
            new StockTable.Entry("minecraft:bread", 1, 1, 1)));

    private FarmerStock() {}
}
