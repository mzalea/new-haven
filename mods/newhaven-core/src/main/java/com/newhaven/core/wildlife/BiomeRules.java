package com.newhaven.core.wildlife;

import java.util.List;
import java.util.Map;

/**
 * The wildlife ruleset for one biome: which species spawn in each category and, for land, the
 * creature-probability gate. Minecraft-free (category keys are the lowercase {@code MobCategory} names
 * — {@code creature}, {@code ambient}, {@code water_ambient}, {@code water_creature}, {@code monster})
 * so it parses and unit-tests without a server.
 *
 * <p>A {@code null} {@link #creatureProbability} means "inherit the biome's vanilla probability"; a
 * category absent from {@link #categories} means the ruleset does not govern it here (the consumer
 * falls back to the vanilla table for that category).
 *
 * @param biome               the biome id this rules, e.g. {@code "still_life:taiga_beach"}
 * @param creatureProbability land creature-probability gate (0..1), or {@code null} to inherit vanilla
 * @param categories          category name → its ordered spawn list
 * @param crowdCap            per-biome hostile crowd ceiling, or {@code null} to inherit the global default
 */
public record BiomeRules(String biome, Float creatureProbability, Map<String, List<SpawnEntry>> categories,
                         CrowdCap crowdCap) {

    /** The spawn list for {@code category} (lowercase MobCategory name), or {@code null} if ungoverned. */
    public List<SpawnEntry> spawns(String category) {
        return categories.get(category);
    }

    /** True when this biome's ruleset governs {@code category} (has a — possibly empty — spawn list). */
    public boolean governs(String category) {
        return categories.containsKey(category);
    }
}
