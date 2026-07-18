package com.newhaven.hearthfolk.village;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.Collections;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Per-item village stock — "what's for sale" (spec §3.3). Registry data only:
 * there is no world block in v1, so goods move exclusively through production
 * (ledger deposits, distributed by a role's {@link StockTable}) and player
 * trades. Nothing to rob, by construction.
 *
 * <p>Deliberately Minecraft-free (items are keyed by their registry-id string)
 * so the conservation invariants unit-test without a game (spec §9.1). Owned by
 * a {@link Village}, which persists it and keeps {@code total()} equal to the
 * ledger's aggregate {@code foodStock} — the per-item view and the conserved
 * ledger are two readings of the same number.
 */
public final class VillageStores {

    /** Sorted for deterministic iteration (offers, drain order, NBT). */
    private final SortedMap<String, Integer> stock = new TreeMap<>();

    /** Current count of one item, 0 if absent. */
    public int count(String itemId) {
        return stock.getOrDefault(itemId, 0);
    }

    /** Sum of all item counts — must always equal the ledger's foodStock. */
    public int total() {
        int sum = 0;
        for (int n : stock.values()) {
            sum += n;
        }
        return sum;
    }

    public boolean isEmpty() {
        return stock.isEmpty();
    }

    /** Read-only view for offer building and reporting. */
    public Map<String, Integer> view() {
        return Collections.unmodifiableSortedMap(stock);
    }

    /** Add {@code n > 0} of an item (a deposit or debug stocking). */
    public void add(String itemId, int n) {
        if (n <= 0) {
            throw new IllegalArgumentException("add requires n > 0, got " + n);
        }
        stock.merge(itemId, n, Integer::sum);
    }

    /**
     * Remove up to {@code n} of an item — the effect of a completed trade.
     * Returns the number actually removed (less than {@code n} if stock ran
     * low, which is fine: offers rebuild from real stock so it self-corrects).
     */
    public int remove(String itemId, int n) {
        if (n < 0) {
            throw new IllegalArgumentException("remove requires n >= 0, got " + n);
        }
        int have = count(itemId);
        int removed = Math.min(have, n);
        if (removed == have) {
            stock.remove(itemId);
        } else if (removed > 0) {
            stock.put(itemId, have - removed);
        }
        return removed;
    }

    /**
     * Distribute {@code units} of abstract ledger surplus into concrete items,
     * weighted by the role's stock table (largest-remainder split, ties broken
     * by table order — fully deterministic). Adds exactly {@code units}.
     */
    public void distribute(int units, StockTable table) {
        if (units < 0) {
            throw new IllegalArgumentException("distribute requires units >= 0, got " + units);
        }
        if (units == 0) {
            return;
        }
        if (table.entries().isEmpty()) {
            throw new IllegalArgumentException("cannot distribute into an empty stock table");
        }
        int totalWeight = table.totalWeight();
        int assigned = 0;
        int[] shares = new int[table.entries().size()];
        long[] remainders = new long[table.entries().size()];
        for (int i = 0; i < table.entries().size(); i++) {
            long exact = (long) units * table.entries().get(i).weight();
            shares[i] = (int) (exact / totalWeight);
            remainders[i] = exact % totalWeight;
            assigned += shares[i];
        }
        // Hand the leftover units to the largest remainders (table order on ties).
        int leftover = units - assigned;
        while (leftover > 0) {
            int best = -1;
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
        for (int i = 0; i < shares.length; i++) {
            if (shares[i] > 0) {
                add(table.entries().get(i).itemId(), shares[i]);
            }
        }
    }

    /**
     * Drain up to {@code units} across all items (ledger deficit / consumption
     * draw-down), taking from the deepest pile first so no single item empties
     * out early. Returns the number actually drained.
     */
    public int drain(int units) {
        if (units < 0) {
            throw new IllegalArgumentException("drain requires units >= 0, got " + units);
        }
        int drained = 0;
        while (drained < units && !stock.isEmpty()) {
            String deepest = null;
            int deepestCount = -1;
            for (Map.Entry<String, Integer> e : stock.entrySet()) {
                if (e.getValue() > deepestCount) {
                    deepest = e.getKey();
                    deepestCount = e.getValue();
                }
            }
            remove(deepest, 1);
            drained++;
        }
        return drained;
    }
}
