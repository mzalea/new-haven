package com.newhaven.core.wildlife;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The runtime store's query API — the exact decision the spawn authority relies on: a governed
 * category vetoes species it does not list, an ungoverned biome/category is left to vanilla, and the
 * creature-probability falls back when the ruleset does not set one.
 */
class WildlifeRulesetTest {

    private static void seedPlainsWithCowOnly() {
        BiomeRules plains = new BiomeRules("minecraft:plains", 0.2f, Map.of(
                "creature", List.of(new SpawnEntry("minecraft:cow", 10, 2, 4))), null);
        WildlifeRuleset.replace(Map.of("minecraft:plains", plains));
    }

    @Test
    void governedCategoryVetoesUnlistedSpeciesAllowsListed() {
        seedPlainsWithCowOnly();
        assertTrue(WildlifeRuleset.governs("minecraft:plains", "creature"));
        assertTrue(WildlifeRuleset.allows("minecraft:plains", "creature", "minecraft:cow"),
                "a listed species spawns");
        assertFalse(WildlifeRuleset.allows("minecraft:plains", "creature", "minecraft:pig"),
                "an unlisted species in a governed category is vetoed");
    }

    @Test
    void ungovernedCategoryAndBiomeAreLeftToVanilla() {
        seedPlainsWithCowOnly();
        assertFalse(WildlifeRuleset.governs("minecraft:plains", "monster"));
        assertTrue(WildlifeRuleset.allows("minecraft:plains", "monster", "minecraft:zombie"),
                "an ungoverned category makes no claim → vanilla decides");
        assertTrue(WildlifeRuleset.allows("minecraft:desert", "creature", "minecraft:rabbit"),
                "an ungoverned biome makes no claim → vanilla decides");
    }

    @Test
    void creatureProbabilityUsesRulesetThenFallback() {
        seedPlainsWithCowOnly();
        assertEquals(0.2f, WildlifeRuleset.creatureProbability("minecraft:plains", 0.9f));
        assertEquals(0.9f, WildlifeRuleset.creatureProbability("minecraft:desert", 0.9f),
                "ungoverned biome inherits the vanilla probability");
    }

    @Test
    void replaceSwapsAtomicallyAndReportsCount() {
        WildlifeRuleset.replace(Map.of());
        assertEquals(0, WildlifeRuleset.governedBiomeCount());
        seedPlainsWithCowOnly();
        assertEquals(1, WildlifeRuleset.governedBiomeCount());
        assertEquals(List.of(new SpawnEntry("minecraft:cow", 10, 2, 4)),
                WildlifeRuleset.spawns("minecraft:plains", "creature"));
    }
}
