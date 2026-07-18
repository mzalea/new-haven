package com.newhaven.hearthfolk.role.tinker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The Tinker's forge pick policy (spec §5.4) as a pure decision: which tool the
 * smith forges next, given what the stores already hold. The policy restocks the
 * line furthest below its fair share, so no single tool piles up while others sit
 * empty — the shelf stays broad. The Village-touching {@code forgeOne} deposit and
 * the daily cap are asserted end to end in the GameTests (a real ledger).
 */
class TinkerForgeTest {

    private static final StockTable SELLS = new StockTable(List.of(
            new StockTable.Entry("minecraft:iron_pickaxe", 2, 1, 5),
            new StockTable.Entry("minecraft:iron_axe", 2, 1, 5),
            new StockTable.Entry("minecraft:iron_shovel", 2, 1, 3),
            new StockTable.Entry("minecraft:iron_hoe", 1, 1, 3),
            new StockTable.Entry("minecraft:shears", 1, 1, 2)));

    @Test
    void emptyStoresForgeTheFirstTableEntry() {
        String pick = TinkerForge.nextForge(Map.of(), SELLS).orElseThrow().itemId();
        assertEquals("minecraft:iron_pickaxe", pick, "empty stores forge the first entry (all ratios 0, table order)");
    }

    @Test
    void thinnestLineIsRestockedFirst() {
        // Pickaxe and axe already deep; shovel/hoe/shears empty → forge an empty one.
        Map<String, Integer> stock = new HashMap<>();
        stock.put("minecraft:iron_pickaxe", 10);
        stock.put("minecraft:iron_axe", 10);
        String pick = TinkerForge.nextForge(stock, SELLS).orElseThrow().itemId();
        assertEquals("minecraft:iron_shovel", pick, "a stocked line must not be forged over an empty one");
    }

    @Test
    void weightRaisesTheStockThreshold() {
        // hoe (weight 1) at 2 vs pickaxe (weight 2) at 3: fill ratios 2.0 vs 1.5 →
        // the double-weight pickaxe is the thinner share and gets forged.
        Map<String, Integer> stock = new HashMap<>();
        stock.put("minecraft:iron_pickaxe", 3);
        stock.put("minecraft:iron_axe", 10);
        stock.put("minecraft:iron_shovel", 10);
        stock.put("minecraft:iron_hoe", 2);
        stock.put("minecraft:shears", 10);
        String pick = TinkerForge.nextForge(stock, SELLS).orElseThrow().itemId();
        assertEquals("minecraft:iron_pickaxe", pick, "weight must scale the fair-share threshold");
    }

    @Test
    void repeatedForgingRoundRobinsAcrossTheShelf() {
        // Simulate the deposit loop: forge many batches, tracking stock, and assert
        // every sellable line ends up stocked (no line is ever starved).
        Map<String, Integer> stock = new HashMap<>();
        for (int i = 0; i < 20; i++) {
            StockTable.Entry e = TinkerForge.nextForge(stock, SELLS).orElseThrow();
            stock.merge(e.itemId(), e.batchSize(), Integer::sum);
        }
        for (StockTable.Entry e : SELLS.entries()) {
            assertTrue(stock.getOrDefault(e.itemId(), 0) > 0,
                    "line never forged: " + e.itemId());
        }
    }

    @Test
    void emptyTableForgesNothing() {
        assertTrue(TinkerForge.nextForge(Map.of(), new StockTable(List.of())).isEmpty(),
                "an empty sells table has nothing to forge");
    }
}
