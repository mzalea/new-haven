package com.newhaven.hearthfolk.role;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * Parser contract for the data-driven stock tables (behaviors note §4): a good
 * file round-trips to the exact ported {@link StockTable}, and every malformed
 * input degrades gracefully — the bad row (or section) is dropped, the rest
 * survives, and the parse never throws (lane rule: bad row = logged + skipped,
 * never a crash).
 */
class StockCodecTest {

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void parsesSellsAndBuysWithExactNumbers() {
        RoleStock stock = StockCodec.parse(json("""
                {
                  "role": "farmer",
                  "sells": [
                    { "item": "minecraft:wheat", "weight": 4, "batch_size": 4, "base_price": 1 },
                    { "item": "minecraft:bread", "weight": 1, "batch_size": 1, "base_price": 2 }
                  ],
                  "buys": [
                    { "item": "minecraft:wheat", "weight": 1, "batch_size": 4, "base_price": 1 }
                  ]
                }
                """), "test:farmer");

        assertEquals(2, stock.sells().entries().size());
        StockTable.Entry wheat = stock.sells().entries().get(0);
        assertEquals("minecraft:wheat", wheat.itemId());
        assertEquals(4, wheat.weight());
        assertEquals(4, wheat.batchSize());
        assertEquals(1, wheat.baseBatchPrice());
        assertEquals(2, stock.sells().entries().get(1).baseBatchPrice());

        assertEquals(1, stock.buys().entries().size());
        assertEquals(4, stock.buys().entries().get(0).batchSize());
    }

    @Test
    void missingSectionsYieldEmptyTablesNotErrors() {
        RoleStock stock = StockCodec.parse(json("""
                { "role": "fisher", "sells": [
                  { "item": "minecraft:cod", "weight": 3, "batch_size": 3, "base_price": 1 } ] }
                """), "test:fisher");
        assertEquals(1, stock.sells().entries().size());
        assertTrue(stock.buys().entries().isEmpty(), "absent buys section is an empty table, not an error");
    }

    @Test
    void skipsRowWithInvalidItemIdKeepsRest() {
        RoleStock stock = StockCodec.parse(json("""
                { "sells": [
                  { "item": "not a valid id!", "weight": 1, "batch_size": 1, "base_price": 1 },
                  { "item": "minecraft:cod",   "weight": 3, "batch_size": 3, "base_price": 1 } ] }
                """), "test:bad-id");
        assertEquals(1, stock.sells().entries().size());
        assertEquals("minecraft:cod", stock.sells().entries().get(0).itemId());
    }

    @Test
    void skipsRowWithNegativeOrZeroNumbers() {
        RoleStock stock = StockCodec.parse(json("""
                { "sells": [
                  { "item": "minecraft:cod",    "weight": -1, "batch_size": 3, "base_price": 1 },
                  { "item": "minecraft:salmon", "weight": 2,  "batch_size": 0, "base_price": 1 },
                  { "item": "minecraft:kelp",   "weight": 2,  "batch_size": 3, "base_price": 2 } ] }
                """), "test:bad-numbers");
        assertEquals(1, stock.sells().entries().size());
        assertEquals("minecraft:kelp", stock.sells().entries().get(0).itemId());
    }

    @Test
    void skipsRowWithMissingOrMistypedFields() {
        RoleStock stock = StockCodec.parse(json("""
                { "sells": [
                  { "item": "minecraft:cod", "batch_size": 3, "base_price": 1 },
                  { "item": "minecraft:salmon", "weight": "two", "batch_size": 3, "base_price": 1 },
                  42,
                  { "item": "minecraft:kelp", "weight": 2, "batch_size": 3, "base_price": 2 } ] }
                """), "test:mistyped");
        assertEquals(1, stock.sells().entries().size());
        assertEquals("minecraft:kelp", stock.sells().entries().get(0).itemId());
    }

    @Test
    void nonArraySectionDegradesToEmpty() {
        RoleStock stock = StockCodec.parse(json("""
                { "sells": { "item": "minecraft:cod" } }
                """), "test:non-array");
        assertTrue(stock.sells().entries().isEmpty());
    }

    @Test
    void duplicateItemRowsAreKeptNotSkipped() {
        // The dup is a logged authoring tripwire, never a rejection — both rows
        // must keep serving so a deliberate two-price design stays possible.
        RoleStock stock = StockCodec.parse(json("""
                { "sells": [
                  { "item": "minecraft:cod", "weight": 3, "batch_size": 3, "base_price": 1 },
                  { "item": "minecraft:cod", "weight": 1, "batch_size": 16, "base_price": 4 } ] }
                """), "test:dup");
        assertEquals(2, stock.sells().entries().size());
        assertEquals(16, stock.sells().entries().get(1).batchSize());
    }

    @Test
    void roleFieldMismatchFlagsOnlyARealDisagreement() {
        // The loader keys by filename; a disagreeing `role` field is flagged.
        assertEquals("farmer",
                StockCodec.roleFieldMismatch(json("{ \"role\": \"farmer\" }"), "butcher").orElseThrow());
        // Agreement, an absent field, and a mistyped field are all silent —
        // structure errors are the row parser's business, not this check's.
        assertTrue(StockCodec.roleFieldMismatch(json("{ \"role\": \"butcher\" }"), "butcher").isEmpty());
        assertTrue(StockCodec.roleFieldMismatch(json("{ \"sells\": [] }"), "butcher").isEmpty());
        assertTrue(StockCodec.roleFieldMismatch(json("{ \"role\": 7 }"), "butcher").isEmpty());
    }

    @Test
    void parsesAndValidatesSeasonMult() {
        RoleStock stock = StockCodec.parse(json("""
                { "sells": [], "season_mult": { "winter": 0.8, "summer": -1 } }
                """), "test:season");
        assertEquals(1, stock.seasonMult().size(), "the invalid negative multiplier is dropped");
        assertEquals(0.8, stock.seasonMult().get("winter"));
    }
}
