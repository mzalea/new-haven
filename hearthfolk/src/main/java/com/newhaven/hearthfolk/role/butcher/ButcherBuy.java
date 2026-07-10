package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Butcher's buy list (spec §5.1.1) — the pack's headline emerald faucet:
 * raw meats and fish bought from players at treasury-funded, daily-capped
 * prices (§3.5), landing in the stores as real cooking input for the hearth
 * conversion. Reuses the Farmer's buy-offer machinery (§3.4/§4.1.1) unchanged.
 *
 * <p>Aquaculture note (behaviors note §4/§6, verified against
 * Aquaculture-1.21.1-2.7.21): there is no {@code #aquaculture:fish} tag — the
 * jar ships {@code #c:foods/raw_fish} with 27 species, but {@code MerchantOffer}
 * costs are per-item, so a tag can't drive buy offers anyway. Enumerating all
 * 27 would shred the daily budget's largest-remainder split into zero-use
 * offers, so the list carries the vanilla staples plus a curated common-staple
 * subset per the SEA_SPEC §4 roster doctrine. Weights favor the vanilla
 * staples; all numbers are §8.2 placeholders.
 */
public final class ButcherBuy {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:cod",      2, 4, 1),
            new StockTable.Entry("minecraft:salmon",   2, 4, 1),
            new StockTable.Entry("minecraft:beef",     2, 4, 1),
            new StockTable.Entry("minecraft:porkchop", 2, 4, 1),
            new StockTable.Entry("minecraft:mutton",   2, 4, 1),
            new StockTable.Entry("minecraft:chicken",  2, 4, 1),
            new StockTable.Entry("aquaculture:atlantic_cod",     1, 4, 1),
            new StockTable.Entry("aquaculture:atlantic_herring", 1, 4, 1),
            new StockTable.Entry("aquaculture:rainbow_trout",    1, 4, 1),
            new StockTable.Entry("aquaculture:carp",             1, 4, 1),
            new StockTable.Entry("aquaculture:perch",            1, 4, 1),
            new StockTable.Entry("aquaculture:catfish",          1, 4, 1)));

    private ButcherBuy() {}
}
