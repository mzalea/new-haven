package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.core.wildlife.BiomeRules;
import com.newhaven.core.wildlife.SpawnEntry;
import com.newhaven.core.wildlife.WildlifeRuleset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The composition-veto decision. Ownership is scoped to species the ruleset curates somewhere: a
 * species listed in another biome but not this one is vetoed here, a species listed here is allowed,
 * and a species listed in NO biome is a special-spawner mob (phantom insomnia, ocean-monument
 * guardians, the village CatSpawner) that never belongs to a biome table — so it is left to vanilla
 * rather than silently erased pack-wide.
 */
class WildlifeSpawnAuthorityTest {

    /**
     * Plains governs monster (zombie) and creature (cow). Deep ocean also lists creeper, so creeper is
     * a curated species listed <em>somewhere</em> — but not in plains.
     */
    private static void seedRuleset() {
        BiomeRules plains = new BiomeRules("minecraft:plains", 0.2f, Map.of(
                "monster", List.of(new SpawnEntry("minecraft:zombie", 100, 4, 4)),
                "creature", List.of(new SpawnEntry("minecraft:cow", 10, 2, 4))), null);
        BiomeRules ocean = new BiomeRules("minecraft:deep_ocean", null, Map.of(
                "monster", List.of(new SpawnEntry("minecraft:zombie", 100, 4, 4),
                        new SpawnEntry("minecraft:creeper", 100, 4, 4))), null);
        WildlifeRuleset.replace(Map.of("minecraft:plains", plains, "minecraft:deep_ocean", ocean));
    }

    @Test
    void listedHereIsAllowed() {
        seedRuleset();
        assertTrue(WildlifeRuleset.governs("minecraft:plains", "monster"), "precondition: biome governs monster");
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:zombie"),
                "a species listed for this biome+category is allowed");
    }

    @Test
    void curatedElsewhereButNotHereIsVetoed() {
        seedRuleset();
        assertTrue(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:creeper"),
                "creeper is curated (listed in deep_ocean) but not in plains → vetoed here");
    }

    @Test
    void specialSpawnerMobsListedNowhereAreNeverVetoed() {
        seedRuleset();
        // Guardian (ocean-monument NATURAL), phantom (insomnia NATURAL), cat (village CatSpawner NATURAL):
        // none appear in any biome list, so the ruleset makes no claim on them — vanilla decides.
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:guardian"),
                "guardian is listed nowhere → special-spawner mob, never vetoed");
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:phantom"),
                "phantom is listed nowhere → special-spawner mob, never vetoed");
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "creature", "minecraft:cat"),
                "cat is listed nowhere → special-spawner mob, never vetoed");
    }
}
