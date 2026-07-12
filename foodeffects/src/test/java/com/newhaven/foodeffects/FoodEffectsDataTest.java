package com.newhaven.foodeffects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The pure {@code food_effects.json} parser: valid entries, tolerated malformations, RL checks. */
class FoodEffectsDataTest {

    @Test
    void emptyArrayParsesToEmptyList() {
        assertTrue(FoodEffectsData.parse("[]").isEmpty());
    }

    @Test
    void nullAndBlankParseToEmptyList() {
        assertTrue(FoodEffectsData.parse(null).isEmpty());
        assertTrue(FoodEffectsData.parse("   ").isEmpty());
    }

    @Test
    void malformedJsonParsesToEmptyList() {
        assertTrue(FoodEffectsData.parse("{ not json ]").isEmpty());
    }

    @Test
    void nonArrayTopLevelParsesToEmptyList() {
        assertTrue(FoodEffectsData.parse("{\"item\":\"minecraft:apple\"}").isEmpty());
    }

    @Test
    void validFullEntryParses() {
        String json = """
            [{ "item": "minecraft:apple", "nutrition": 4, "saturation": 0.3,
               "effects": [ { "effect": "minecraft:speed", "duration_ticks": 200, "amplifier": 1,
                              "season_only": "spring", "season_exclude": "winter" } ] }]
            """;
        List<FoodEntry> entries = FoodEffectsData.parse(json);
        assertEquals(1, entries.size());
        FoodEntry e = entries.get(0);
        assertEquals("minecraft:apple", e.item());
        assertEquals(4, e.nutrition().orElseThrow());
        assertEquals(0.3f, e.saturation().orElseThrow());
        assertEquals(1, e.effects().size());
        EffectSpec s = e.effects().get(0);
        assertEquals("minecraft:speed", s.effect());
        assertEquals(200, s.durationTicks());
        assertEquals(1, s.amplifier());
        assertEquals(Season.SPRING, s.seasonOnly());
        assertEquals(Season.WINTER, s.seasonExclude());
        assertTrue(s.isSeasonal());
    }

    @Test
    void entryMissingItemIsSkipped() {
        assertTrue(FoodEffectsData.parse("[{ \"nutrition\": 4 }]").isEmpty());
    }

    @Test
    void entryWithBadResourceLocationItemIsSkipped() {
        assertTrue(FoodEffectsData.parse("[{ \"item\": \"NOT a valid RL!!\" }]").isEmpty());
    }

    @Test
    void effectWithMissingEffectIdIsSkippedButEntryKept() {
        String json = "[{ \"item\": \"minecraft:apple\", \"effects\": [ { \"duration_ticks\": 100 } ] }]";
        List<FoodEntry> entries = FoodEffectsData.parse(json);
        assertEquals(1, entries.size());
        assertTrue(entries.get(0).effects().isEmpty());
    }

    @Test
    void effectWithBadEffectRlIsSkipped() {
        String json = "[{ \"item\": \"minecraft:apple\", \"effects\": [ { \"effect\": \"bad id!\" } ] }]";
        assertTrue(FoodEffectsData.parse(json).get(0).effects().isEmpty());
    }

    @Test
    void nutritionOnlyEntryHasNoEffectsAndNoSaturation() {
        FoodEntry e = FoodEffectsData.parse("[{ \"item\": \"minecraft:bread\", \"nutrition\": 5 }]").get(0);
        assertTrue(e.nutrition().isPresent());
        assertFalse(e.saturation().isPresent());
        assertTrue(e.effects().isEmpty());
        assertTrue(e.hasFoodOverride());
    }

    @Test
    void effectDurationAndAmplifierDefaultToZero() {
        String json = "[{ \"item\": \"minecraft:apple\", \"effects\": [ { \"effect\": \"minecraft:regeneration\" } ] }]";
        EffectSpec s = FoodEffectsData.parse(json).get(0).effects().get(0);
        assertEquals(0, s.durationTicks());
        assertEquals(0, s.amplifier());
        assertFalse(s.isSeasonal());
    }

    @Test
    void negativeDurationAndAmplifierAreClampedToZero() {
        String json = "[{ \"item\": \"minecraft:apple\", \"effects\": [ "
                + "{ \"effect\": \"minecraft:poison\", \"duration_ticks\": -50, \"amplifier\": -2 } ] }]";
        EffectSpec s = FoodEffectsData.parse(json).get(0).effects().get(0);
        assertEquals(0, s.durationTicks());
        assertEquals(0, s.amplifier());
    }

    @Test
    void bareItemPathGetsMinecraftNamespaceAndParses() {
        // "apple" (no namespace) is a valid RL that defaults to minecraft.
        FoodEntry e = FoodEffectsData.parse("[{ \"item\": \"apple\" }]").get(0);
        assertEquals("apple", e.item());
    }

    @Test
    void unknownSeasonNameBecomesNoGate() {
        String json = "[{ \"item\": \"minecraft:apple\", \"effects\": [ "
                + "{ \"effect\": \"minecraft:speed\", \"season_only\": \"harvest\" } ] }]";
        EffectSpec s = FoodEffectsData.parse(json).get(0).effects().get(0);
        assertEquals(null, s.seasonOnly());
        assertFalse(s.isSeasonal());
    }

    @Test
    void multipleEntriesAllParse() {
        String json = "[{ \"item\": \"minecraft:apple\" }, { \"item\": \"minecraft:carrot\" }, "
                + "{ \"item\": \"bad id!\" }, { \"item\": \"minecraft:bread\" }]";
        List<FoodEntry> entries = FoodEffectsData.parse(json);
        assertEquals(3, entries.size()); // the bad one is dropped
    }

    @Test
    void resourceLocationValidatorRejectsUppercaseAndMultipleColons() {
        assertTrue(FoodEffectsData.isValidResourceLocation("minecraft:apple"));
        assertTrue(FoodEffectsData.isValidResourceLocation("farmersdelight:cooked_rice"));
        assertTrue(FoodEffectsData.isValidResourceLocation("apple"));
        assertFalse(FoodEffectsData.isValidResourceLocation("Minecraft:Apple"));
        assertFalse(FoodEffectsData.isValidResourceLocation("mod:path:extra"));
        assertFalse(FoodEffectsData.isValidResourceLocation("has space"));
        assertFalse(FoodEffectsData.isValidResourceLocation(""));
    }
}
