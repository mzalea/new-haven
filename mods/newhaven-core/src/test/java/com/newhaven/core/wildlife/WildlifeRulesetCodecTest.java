package com.newhaven.core.wildlife;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pure parse tests for the hot-reloadable wildlife ruleset codec — the part that must never crash on a
 * bad hand-edit (a malformed row is skipped, the rest of the file survives) and must round-trip the
 * shipped shape. Minecraft-free, like {@code SeasonOverrideParityTest}.
 */
class WildlifeRulesetCodecTest {

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void parsesBiomeCompositionAndProbability() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {
                  "biome": "still_life:taiga_beach",
                  "creature_probability": 0.1,
                  "categories": {
                    "creature": [
                      {"entity": "naturalist:crab", "weight": 22, "min": 1, "max": 2},
                      {"entity": "minecraft:turtle", "weight": 8, "min": 1, "max": 2}
                    ],
                    "water_ambient": [{"entity": "minecraft:cod", "weight": 10, "min": 1, "max": 4}]
                  }
                }"""), "test");

        assertEquals("still_life:taiga_beach", r.biome());
        assertEquals(0.1f, r.creatureProbability());
        assertTrue(r.governs("creature"));
        assertTrue(r.governs("water_ambient"));
        assertFalse(r.governs("monster"));

        List<SpawnEntry> creatures = r.spawns("creature");
        assertEquals(2, creatures.size());
        assertEquals(new SpawnEntry("naturalist:crab", 22, 1, 2), creatures.get(0));
        assertNull(r.spawns("monster"));
    }

    @Test
    void probabilityIsNullWhenOmitted() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "categories": {"creature": [
                  {"entity": "minecraft:cow", "weight": 8, "min": 2, "max": 4}]}}"""), "test");
        assertNull(r.creatureProbability(), "no creature_probability → inherit vanilla");
    }

    @Test
    void skipsMalformedRowsButKeepsTheRest() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {
                  "biome": "minecraft:plains",
                  "categories": {
                    "creature": [
                      {"entity": "minecraft:cow", "weight": 8, "min": 2, "max": 4},
                      {"entity": "minecraft:pig", "weight": 0, "min": 1, "max": 1},
                      {"weight": 5, "min": 1, "max": 1},
                      {"entity": "BAD ID", "weight": 3, "min": 1, "max": 1},
                      {"entity": "minecraft:sheep", "weight": 4, "min": 3, "max": 1}
                    ]
                  }
                }"""), "test");
        // Only the valid cow survives: zero weight, missing id, bad id, and max<min are each dropped.
        List<SpawnEntry> creatures = r.spawns("creature");
        assertEquals(1, creatures.size());
        assertEquals("minecraft:cow", creatures.get(0).entity());
    }

    @Test
    void unknownCategoryIsIgnoredNotFatal() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "categories": {
                  "creature": [{"entity": "minecraft:cow", "weight": 8, "min": 1, "max": 1}],
                  "banana": [{"entity": "minecraft:cow", "weight": 1, "min": 1, "max": 1}]}}"""), "test");
        assertTrue(r.governs("creature"));
        assertFalse(r.governs("banana"));
    }

    @Test
    void missingBiomeFieldThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> WildlifeRulesetCodec.parseBiome(json("{\"categories\": {}}"), "test"));
    }

    @Test
    void defaultsMinMaxWhenOmitted() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "categories": {"creature": [
                  {"entity": "minecraft:cow"}]}}"""), "test");
        SpawnEntry e = r.spawns("creature").get(0);
        assertEquals(1, e.weight());
        assertEquals(1, e.min());
        assertEquals(1, e.max());
    }

    @Test
    void parsesCrowdCapWhenPresent() {
        BiomeRules r = WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "crowd_cap": {"radius": 10, "max": 18},
                 "categories": {}}"""), "test");
        assertEquals(10, r.crowdCap().radius());
        assertEquals(18, r.crowdCap().max());
    }

    @Test
    void crowdCapAbsentOrMalformedIsNull() {
        assertNull(WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "categories": {}}"""), "test").crowdCap(),
                "no crowd_cap → inherit the global default");
        assertNull(WildlifeRulesetCodec.parseBiome(json("""
                {"biome": "minecraft:plains", "crowd_cap": {"radius": 0, "max": 18},
                 "categories": {}}"""), "test").crowdCap(),
                "a non-positive radius/max is dropped, not fatal");
    }
}
