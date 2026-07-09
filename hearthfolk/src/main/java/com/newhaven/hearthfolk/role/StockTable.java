package com.newhaven.hearthfolk.role;

import java.util.List;
import java.util.Optional;

/**
 * What a role's village stores accumulate and how it sells (spec §3.2/§3.3).
 * One entry per sellable item: a distribution weight (how the ledger's abstract
 * surplus splits into concrete items), a batch size (items per trade), and a
 * base price for that batch in emeralds. The scarcity/prosperity pricing on top
 * lives in {@code OfferBuilder}.
 *
 * <p>Minecraft-free (registry-id strings) so distribution and pricing stay
 * unit-testable; roles are defined in code for v1 (no datapack layer yet).
 */
public record StockTable(List<Entry> entries) {

    /**
     * @param itemId         registry id, e.g. {@code "minecraft:wheat"}
     * @param weight         share of ledger surplus routed to this item
     * @param batchSize      items sold per trade use
     * @param baseBatchPrice emeralds per batch before scarcity/prosperity
     */
    public record Entry(String itemId, int weight, int batchSize, int baseBatchPrice) {
        public Entry {
            if (itemId == null || itemId.isBlank()) {
                throw new IllegalArgumentException("itemId must be set");
            }
            if (weight <= 0 || batchSize <= 0 || baseBatchPrice <= 0) {
                throw new IllegalArgumentException(
                        "weight, batchSize and baseBatchPrice must be positive for " + itemId);
            }
        }
    }

    public StockTable {
        entries = List.copyOf(entries);
    }

    public int totalWeight() {
        int sum = 0;
        for (Entry e : entries) {
            sum += e.weight();
        }
        return sum;
    }

    public Optional<Entry> entryFor(String itemId) {
        return entries.stream().filter(e -> e.itemId().equals(itemId)).findFirst();
    }
}
