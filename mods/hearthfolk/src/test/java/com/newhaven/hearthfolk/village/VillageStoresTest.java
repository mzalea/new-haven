package com.newhaven.hearthfolk.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The §9.1 item-conservation invariants on the per-item stores: distribution
 * adds exactly what the ledger says, drains remove exactly what they claim, and
 * no operation sequence creates, destroys, or negates stock.
 */
class VillageStoresTest {

    private static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:wheat", 4, 4, 1),
            new StockTable.Entry("minecraft:carrot", 3, 3, 1),
            new StockTable.Entry("minecraft:potato", 3, 3, 1),
            new StockTable.Entry("minecraft:beetroot", 2, 3, 1),
            new StockTable.Entry("minecraft:bread", 1, 1, 1)));

    @Test
    void distributeAddsExactlyTheRequestedUnits() {
        VillageStores stores = new VillageStores();
        // Awkward unit counts that don't divide by the total weight (13).
        for (int units : new int[] {1, 2, 7, 13, 14, 100, 999}) {
            int before = stores.total();
            stores.distribute(units, TABLE);
            assertEquals(before + units, stores.total(), "distribute(" + units + ") not exact");
        }
    }

    @Test
    void distributeIsDeterministicAndWeighted() {
        VillageStores a = new VillageStores();
        VillageStores b = new VillageStores();
        a.distribute(130, TABLE);
        b.distribute(130, TABLE);
        assertEquals(a.view(), b.view(), "same input must give the same split");
        // 130 units over weights 4:3:3:2:1 (sum 13) splits exactly.
        assertEquals(40, a.count("minecraft:wheat"));
        assertEquals(30, a.count("minecraft:carrot"));
        assertEquals(30, a.count("minecraft:potato"));
        assertEquals(20, a.count("minecraft:beetroot"));
        assertEquals(10, a.count("minecraft:bread"));
    }

    @Test
    void removeNeverGoesNegativeAndReportsActuals() {
        VillageStores stores = new VillageStores();
        stores.add("minecraft:wheat", 5);
        assertEquals(5, stores.remove("minecraft:wheat", 20), "over-remove returns only what's there");
        assertEquals(0, stores.count("minecraft:wheat"));
        assertEquals(0, stores.remove("minecraft:wheat", 3), "removing from empty is 0, not an error");
        assertEquals(0, stores.remove("minecraft:carrot", 1), "unknown item is 0, not an error");
        assertTrue(stores.isEmpty());
    }

    @Test
    void drainRemovesExactlyUpToWhatExists() {
        VillageStores stores = new VillageStores();
        stores.distribute(50, TABLE);
        assertEquals(20, stores.drain(20));
        assertEquals(30, stores.total());
        assertEquals(30, stores.drain(100), "drain past empty returns only what existed");
        assertTrue(stores.isEmpty());
        assertEquals(0, stores.drain(5));
    }

    @Test
    void invalidArgumentsFailLoudly() {
        VillageStores stores = new VillageStores();
        assertThrows(IllegalArgumentException.class, () -> stores.add("minecraft:wheat", 0));
        assertThrows(IllegalArgumentException.class, () -> stores.remove("minecraft:wheat", -1));
        assertThrows(IllegalArgumentException.class, () -> stores.distribute(-1, TABLE));
        assertThrows(IllegalArgumentException.class, () -> stores.drain(-1));
        assertThrows(IllegalArgumentException.class,
                () -> stores.distribute(1, new StockTable(List.of())));
    }

    /** Randomized operation sequences: totals always balance, never negative. */
    @Test
    void itemConservationHoldsUnderRandomOperationSequences() {
        for (long seed = 0; seed < 100; seed++) {
            Random rng = new Random(seed);
            VillageStores stores = new VillageStores();
            long expectedTotal = 0;
            for (int step = 0; step < 300; step++) {
                switch (rng.nextInt(4)) {
                    case 0 -> {
                        int units = rng.nextInt(40);
                        stores.distribute(units, TABLE);
                        expectedTotal += units;
                    }
                    case 1 -> {
                        int units = 1 + rng.nextInt(20);
                        String item = TABLE.entries().get(rng.nextInt(TABLE.entries().size())).itemId();
                        stores.add(item, units);
                        expectedTotal += units;
                    }
                    case 2 -> {
                        String item = TABLE.entries().get(rng.nextInt(TABLE.entries().size())).itemId();
                        expectedTotal -= stores.remove(item, rng.nextInt(30));
                    }
                    default -> expectedTotal -= stores.drain(rng.nextInt(60));
                }
                assertEquals(expectedTotal, stores.total(),
                        "conservation broken at seed " + seed + " step " + step);
                for (int n : stores.view().values()) {
                    assertTrue(n > 0, "zero/negative entry kept in the map at seed " + seed);
                }
            }
        }
    }
}
