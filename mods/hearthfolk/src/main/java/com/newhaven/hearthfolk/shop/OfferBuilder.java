package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.economy.ProsperityTier;
import com.newhaven.hearthfolk.role.StockTable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rebuilds a role villager's offers from actual store stock (spec §3.4). Pure —
 * a function of the stock snapshot, the role's {@link StockTable}, and the
 * village's prosperity — so pricing and sell-out arithmetic unit-test without
 * Minecraft. Cheap and lazy: called on player interact, never on tick.
 *
 * <p>Price = base batch price × scarcity multiplier (thin stock is pricier;
 * Town+ shaves the ceiling, §4.1.4). The vanilla gossip discount rides on top
 * for free in the trading screen — not reimplemented here (§3.4).
 */
public final class OfferBuilder {

    /** Stock below this fraction of the cap is scarce (percent). */
    private static final int SCARCE_BELOW_PERCENT = 25;
    /** Stock below this fraction of the cap is merely thin (percent). */
    private static final int THIN_BELOW_PERCENT = 50;
    private static final int SCARCE_MULT_PERCENT = 200;
    private static final int THIN_MULT_PERCENT = 150;
    /** Town and above cap the scarcity multiplier here (§4.1.4). */
    private static final int PROSPEROUS_CEILING_PERCENT = 150;

    private OfferBuilder() {}

    /**
     * One offer per in-stock table entry, in table order. Entries with less
     * stock than one batch are omitted — sold out until the next deposit.
     *
     * @param stock    per-item stock snapshot ({@code VillageStores#view()})
     * @param table    the role's stock table
     * @param stockCap the village's current stock cap (scarcity reference)
     * @param tier     the village's prosperity tier
     */
    public static List<OfferSpec> build(Map<String, Integer> stock, StockTable table,
                                        int stockCap, ProsperityTier tier) {
        if (stockCap <= 0) {
            throw new IllegalArgumentException("stockCap must be positive, got " + stockCap);
        }
        List<OfferSpec> offers = new ArrayList<>();
        int totalWeight = table.totalWeight();
        for (StockTable.Entry entry : table.entries()) {
            int have = stock.getOrDefault(entry.itemId(), 0);
            int uses = have / entry.batchSize();
            if (uses == 0) {
                continue; // sold out — visibly absent until restock
            }
            // Scarcity is judged against this item's fair share of the cap, so
            // a low-weight item at its expected depth isn't "scarce".
            int itemCap = Math.max(1, stockCap * entry.weight() / totalWeight);
            offers.add(OfferSpec.sell(entry.itemId(), entry.batchSize(),
                    price(entry.baseBatchPrice(), have, itemCap, tier), uses));
        }
        return offers;
    }

    /**
     * The role's buy list as items-for-emeralds offers (spec §3.4/§4.1.1) —
     * the early-game emerald faucet. Pure: a function of the buy table and the
     * day's emerald {@code budget} (the village's treasury balance capped by its
     * daily volume cap, computed by
     * {@link com.newhaven.hearthfolk.village.Village#buyBudgetToday}).
     *
     * <p>The budget is split across the buy entries by weight (largest-remainder,
     * table order on ties — the same deterministic split
     * {@code VillageStores#distribute} uses), then each entry's share funds
     * {@code share / price} uses. The sum of every buy offer's payout therefore
     * never exceeds the budget, and the budget never exceeds the treasury: even
     * if a player maxes every buy offer in one visit, the village pays out no
     * more than it holds. That is the structural exploit kill, enforced in the
     * offer uses rather than clawed back after the fact.
     *
     * @param buyTable the role's buy list (weight = budget share, batchSize =
     *                 crops per use, baseBatchPrice = emeralds paid per batch)
     * @param budget   emeralds the village can spend buying today (≥ 0)
     */
    public static List<OfferSpec> buildBuys(StockTable buyTable, int budget) {
        List<OfferSpec> offers = new ArrayList<>();
        if (budget <= 0 || buyTable.entries().isEmpty()) {
            return offers;
        }
        int[] shares = splitByWeight(budget, buyTable);
        List<StockTable.Entry> entries = buyTable.entries();
        for (int i = 0; i < entries.size(); i++) {
            StockTable.Entry entry = entries.get(i);
            int uses = shares[i] / entry.baseBatchPrice();
            if (uses > 0) {
                offers.add(OfferSpec.buy(entry.itemId(), entry.batchSize(),
                        entry.baseBatchPrice(), uses));
            }
        }
        return offers;
    }

    /**
     * Split {@code total} across the table's entries proportional to weight,
     * largest-remainder (table order breaks ties). Sums to exactly {@code total}.
     */
    private static int[] splitByWeight(int total, StockTable table) {
        List<StockTable.Entry> entries = table.entries();
        int totalWeight = table.totalWeight();
        int[] shares = new int[entries.size()];
        long[] remainders = new long[entries.size()];
        int assigned = 0;
        for (int i = 0; i < entries.size(); i++) {
            long exact = (long) total * entries.get(i).weight();
            shares[i] = (int) (exact / totalWeight);
            remainders[i] = exact % totalWeight;
            assigned += shares[i];
        }
        int leftover = total - assigned;
        while (leftover > 0) {
            int best = 0;
            long bestRemainder = -1;
            for (int i = 0; i < remainders.length; i++) {
                if (remainders[i] > bestRemainder) {
                    bestRemainder = remainders[i];
                    best = i;
                }
            }
            shares[best]++;
            remainders[best] = -2; // consumed
            leftover--;
        }
        return shares;
    }

    /** Scarcity-scaled batch price, integer-only, never below 1 emerald. */
    public static int price(int baseBatchPrice, int itemStock, int itemCap, ProsperityTier tier) {
        int fillPercent = (int) ((long) itemStock * 100 / itemCap);
        int mult = fillPercent < SCARCE_BELOW_PERCENT ? SCARCE_MULT_PERCENT
                : fillPercent < THIN_BELOW_PERCENT ? THIN_MULT_PERCENT
                : 100;
        if (tier.ordinal() >= ProsperityTier.TOWN.ordinal()) {
            mult = Math.min(mult, PROSPEROUS_CEILING_PERCENT);
        }
        return Math.max(1, baseBatchPrice * mult / 100);
    }
}
