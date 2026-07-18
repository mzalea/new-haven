package com.newhaven.hearthfolk.role.cartographer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Parser contract for the data-driven sea-chart targets (spec §5.5): a good file
 * round-trips to an exact {@link ChartTarget} with the tier's default search
 * radius applied, and every malformed input degrades to empty without throwing
 * (lane rule: bad file = logged + skipped, never a crash).
 */
class ChartTargetCodecTest {

    private static JsonElement json(String s) {
        return JsonParser.parseString(s);
    }

    @Test
    void parsesAllFieldsAndAppliesTierDefaultRadius() {
        ChartTarget t = ChartTargetCodec.parse(json("""
                {
                  "order": 2,
                  "structure_tag": "hearthfolk:chart_monuments",
                  "distance_tier": "far",
                  "emerald_cost": 22,
                  "decoration": "minecraft:monument",
                  "name": "item.hearthfolk.sea_chart.monument"
                }
                """), "test:monument").orElseThrow();

        assertEquals(2, t.order());
        assertEquals("hearthfolk:chart_monuments", t.structureTag());
        assertEquals(22, t.emeraldCost());
        assertEquals(DistanceTier.FAR, t.tier());
        assertEquals(DistanceTier.FAR.defaultSearchChunks(), t.searchChunks(),
                "search radius defaults to the tier when unset");
        assertTrue(t.skipKnown(), "skip_known defaults to true");
        assertEquals("minecraft:monument", t.decoration());
        assertEquals("item.hearthfolk.sea_chart.monument", t.nameKey());
    }

    @Test
    void honoursExplicitSearchChunksAndSkipKnown() {
        ChartTarget t = ChartTargetCodec.parse(json("""
                {
                  "structure_tag": "hearthfolk:chart_shipwrecks",
                  "distance_tier": "near",
                  "emerald_cost": 8,
                  "decoration": "minecraft:red_x",
                  "name": "n",
                  "search_chunks": 12,
                  "skip_known": false
                }
                """), "test:override").orElseThrow();
        assertEquals(12, t.searchChunks());
        assertFalse(t.skipKnown());
        assertEquals(0, t.order(), "order defaults to 0 when absent");
    }

    @Test
    void unknownDistanceTierIsSkipped() {
        Optional<ChartTarget> t = ChartTargetCodec.parse(json("""
                { "structure_tag": "a:b", "distance_tier": "middling",
                  "emerald_cost": 5, "decoration": "a:b", "name": "n" }
                """), "test:bad-tier");
        assertTrue(t.isEmpty());
    }

    @Test
    void invalidStructureTagIdIsSkipped() {
        Optional<ChartTarget> t = ChartTargetCodec.parse(json("""
                { "structure_tag": "not a valid id!", "distance_tier": "near",
                  "emerald_cost": 5, "decoration": "a:b", "name": "n" }
                """), "test:bad-id");
        assertTrue(t.isEmpty());
    }

    @Test
    void nonPositiveEmeraldCostIsSkipped() {
        Optional<ChartTarget> t = ChartTargetCodec.parse(json("""
                { "structure_tag": "a:b", "distance_tier": "near",
                  "emerald_cost": 0, "decoration": "a:b", "name": "n" }
                """), "test:zero-cost");
        assertTrue(t.isEmpty());
    }

    @Test
    void missingRequiredFieldIsSkipped() {
        assertTrue(ChartTargetCodec.parse(json("""
                { "distance_tier": "near", "emerald_cost": 5, "decoration": "a:b", "name": "n" }
                """), "test:no-tag").isEmpty());
    }

    @Test
    void nonObjectIsSkipped() {
        assertTrue(ChartTargetCodec.parse(json("42"), "test:scalar").isEmpty());
    }
}
