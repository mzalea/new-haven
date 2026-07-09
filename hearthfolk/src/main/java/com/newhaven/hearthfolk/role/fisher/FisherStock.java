package com.newhaven.hearthfolk.role.fisher;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Fisher's stock table (spec §4.2.1): catches sold through the village
 * stores. Raw and cooked variants; winter shifts the balance toward cooked
 * (smoked/dried emphasis — the §4.2.3 seasonal stock skew is a ledger-level
 * refinement on top of this table, not a separate table). Numbers are
 * §8.2 placeholders — tune once the Fisher loop is playable.
 */
public final class FisherStock {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:cod",           3, 3, 1),
            new StockTable.Entry("minecraft:salmon",        2, 3, 1),
            new StockTable.Entry("minecraft:cooked_cod",    2, 3, 1),
            new StockTable.Entry("minecraft:cooked_salmon", 2, 3, 1),
            new StockTable.Entry("minecraft:tropical_fish", 1, 1, 1)));

    private FisherStock() {}
}
