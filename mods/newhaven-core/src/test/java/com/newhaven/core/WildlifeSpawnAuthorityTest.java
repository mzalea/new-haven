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
 * The composition-veto decision, including the special-spawner exemption: with authority armed over a
 * biome that governs monsters but (like every shipped biome) does not list phantom, an unlisted regular
 * monster is vetoed while a phantom survives — because phantoms come from the insomnia spawner, not a
 * biome mob-spawn table, and the veto would otherwise erase them pack-wide.
 */
class WildlifeSpawnAuthorityTest {

    private static void seedPlainsGovernsMonsterZombieOnly() {
        BiomeRules plains = new BiomeRules("minecraft:plains", 0.2f, Map.of(
                "monster", List.of(new SpawnEntry("minecraft:zombie", 100, 4, 4))), null);
        WildlifeRuleset.replace(Map.of("minecraft:plains", plains));
    }

    @Test
    void unlistedMonsterIsVetoedButPhantomIsExempt() {
        seedPlainsGovernsMonsterZombieOnly();
        assertTrue(WildlifeRuleset.governs("minecraft:plains", "monster"), "precondition: biome governs monster");

        assertTrue(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:creeper"),
                "an unlisted, non-exempt monster is vetoed");
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:phantom"),
                "phantom is exempt (insomnia spawner, never in a biome table) → survives even when unlisted");
        assertFalse(WildlifeSpawnAuthority.vetoesComposition("minecraft:plains", "monster", "minecraft:zombie"),
                "a listed monster is allowed");
    }
}
