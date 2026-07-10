package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Butcher's stock table (spec §5.1.1): real Farmer's Delight dishes cooked
 * from the stores' raw meat and fish — mid-tier only, signature buff-dishes
 * stay player territory (TABLE_SPEC §3). Item ids verified against the pack's
 * FarmersDelight-1.21.1-1.3.2 jar (behaviors note §6 watch item). Numbers are
 * §8.2 placeholders — tune on a live village.
 *
 * <p>Defined in code like {@code FisherStock} because the data-driven stock
 * loader (feat/hearthfolk-stock-data) has not landed yet; this table ports to
 * {@code data/hearthfolk/stock_tables/butcher.json} at that cutover.
 */
public final class ButcherStock {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("farmersdelight:fish_stew",      2, 1, 4),
            new StockTable.Entry("farmersdelight:baked_cod_stew", 2, 1, 4),
            new StockTable.Entry("farmersdelight:grilled_salmon", 2, 1, 3),
            new StockTable.Entry("farmersdelight:barbecue_stick", 1, 1, 3),
            new StockTable.Entry("farmersdelight:bacon_and_eggs", 1, 1, 4),
            new StockTable.Entry("farmersdelight:mutton_wrap",    1, 1, 4)));

    private ButcherStock() {}
}
