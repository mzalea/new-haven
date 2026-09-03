package com.newhaven.core.wildlife;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime access point for the data-driven wildlife ruleset — the single source of truth the reseed,
 * enforcement, and (phase 2) spawn-authority read. {@link WildlifeRulesetLoader} republishes it on
 * every server datapack reload (server start and each {@code /reload}), so tuning the JSON and running
 * {@code /reload} takes effect with no restart.
 *
 * <p>Minecraft-free (biome + category keyed by string) so the pure logic stays unit-testable; the
 * consumer side resolves entity-id strings to {@code EntityType} at spawn time. Query by the biome's
 * {@code ResourceLocation#toString()} (e.g. {@code "still_life:taiga_beach"}). An ungoverned biome or
 * category returns {@code null}/absent so callers fall back to vanilla — safe partial adoption.
 */
public final class WildlifeRuleset {

    private static final Logger LOGGER = LoggerFactory.getLogger(WildlifeRuleset.class);

    private static volatile Map<String, BiomeRules> biomes = Map.of();

    private WildlifeRuleset() {}

    /** Called by the loader with freshly parsed files; tests seed here too. */
    public static void replace(Map<String, BiomeRules> parsedBiomes) {
        biomes = Map.copyOf(parsedBiomes);
    }

    /** True when the ruleset governs {@code category} in {@code biome} (else fall back to vanilla). */
    public static boolean governs(String biome, String category) {
        BiomeRules rules = biomes.get(biome);
        return rules != null && rules.governs(category);
    }

    /** The ruleset spawn list for {@code biome}/{@code category}, or {@code null} if ungoverned. */
    public static List<SpawnEntry> spawns(String biome, String category) {
        BiomeRules rules = biomes.get(biome);
        return rules == null ? null : rules.spawns(category);
    }

    /**
     * The land creature-probability for {@code biome}: the ruleset's value if it set one, else {@code
     * vanillaFallback} (the biome's own probability). Only meaningful when the biome governs creatures.
     */
    public static float creatureProbability(String biome, float vanillaFallback) {
        BiomeRules rules = biomes.get(biome);
        if (rules != null && rules.creatureProbability() != null) {
            return rules.creatureProbability();
        }
        return vanillaFallback;
    }

    /** True when {@code entity} is listed for {@code biome}/{@code category} (used by spawn authority). */
    public static boolean allows(String biome, String category, String entity) {
        List<SpawnEntry> list = spawns(biome, category);
        if (list == null) {
            return true; // ungoverned → the ruleset makes no claim, vanilla decides
        }
        for (SpawnEntry e : list) {
            if (e.entity().equals(entity)) {
                return true;
            }
        }
        return false;
    }

    /** The per-biome hostile crowd cap, or {@code null} when the biome sets none (use the global default). */
    public static CrowdCap crowdCap(String biome) {
        BiomeRules rules = biomes.get(biome);
        return rules == null ? null : rules.crowdCap();
    }

    /** Governed biome count, for command readouts / logging. */
    public static int governedBiomeCount() {
        return biomes.size();
    }

    /** Log a one-line summary (used at load and by {@code /repopcal ruleset}). */
    public static String summary() {
        return "wildlife ruleset: " + biomes.size() + " biomes governed (composition owned by datapack)";
    }

    static void logLoad() {
        LOGGER.info(summary());
    }
}
