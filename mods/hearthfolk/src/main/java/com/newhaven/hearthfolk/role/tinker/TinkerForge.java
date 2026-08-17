package com.newhaven.hearthfolk.role.tinker;

import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.village.Village;
import java.util.Map;
import java.util.Optional;

/**
 * The Tinker's production arithmetic (spec §5.4): the smith forges a small,
 * daily-capped trickle of iron-tier tools into the village stores, so the
 * shopfront actually has tools to sell. Kept pure (a function of the stores
 * snapshot and the sells table) so the pick policy and cap unit-test without a
 * server — mirror of the split between {@code ButcherCook} and the theater.
 *
 * <p>Unlike the Farmer (crops from surveyed farmland) or the Fisher (catch from
 * water), the Tinker has no real harvested input: mining is not the pack's loop
 * (maintainer, roster ruling 2026-07-10). Forging is therefore abstract — like the
 * Fisher's catch, deposited straight to the stores — and bounded by
 * {@link #DAILY_FORGE_CAP} so a smith can never mint tools without limit (Law 5:
 * convenience, never a bypass of player effort). The coal/raw_iron buy faucet is
 * a decoupled demand line (§5.4.1 "keep tiny or skip"), not a production input in
 * v1; consuming bought minerals is a post-launch refinement (STATUS.md).
 */
public final class TinkerForge {

    /** Tool batches a single Tinker forges into the stores per day (§8.2 placeholder). */
    public static final int DAILY_FORGE_CAP = 6;

    private TinkerForge() {}

    /**
     * The next tool to forge: the sell entry whose current stock is furthest
     * below its fair share of the table (lowest {@code stock/weight} ratio),
     * table order breaking ties. This restocks the thinnest line first, so a
     * Tinker keeps every tool on the shelf rather than piling one high — a
     * deterministic, testable round-robin that needs no stored cursor.
     * Empty when the table has no sellable entries.
     */
    public static Optional<StockTable.Entry> nextForge(Map<String, Integer> stock, StockTable sells) {
        StockTable.Entry best = null;
        long bestNum = 0; // best fill ratio as stock*bestWeight vs best*entryWeight (cross-multiplied)
        int bestWeight = 1;
        for (StockTable.Entry e : sells.entries()) {
            int have = stock.getOrDefault(e.itemId(), 0);
            if (best == null) {
                best = e;
                bestNum = have;
                bestWeight = e.weight();
                continue;
            }
            // Compare have/e.weight() < bestNum/bestWeight without floating point.
            if ((long) have * bestWeight < bestNum * e.weight()) {
                best = e;
                bestNum = have;
                bestWeight = e.weight();
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Forge one batch of the thinnest tool into the stores, if the day's cap is
     * not yet spent. Returns the item id forged, or empty when the cap is hit or
     * the table is empty. The caller owns the per-day count and the "at a claimed
     * smithing POI" gate; this just performs one honest deposit.
     */
    public static Optional<String> forgeOne(Village village, StockTable sells, int forgedToday) {
        if (forgedToday >= DAILY_FORGE_CAP) {
            return Optional.empty();
        }
        Optional<StockTable.Entry> pick = nextForge(village.stores().view(), sells);
        if (pick.isEmpty()) {
            return Optional.empty();
        }
        StockTable.Entry entry = pick.get();
        village.depositToStores(entry.itemId(), entry.batchSize());
        return Optional.of(entry.itemId());
    }
}
