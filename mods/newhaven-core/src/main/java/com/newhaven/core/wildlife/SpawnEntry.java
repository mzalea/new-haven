package com.newhaven.core.wildlife;

/**
 * One weighted spawn row in a biome's wildlife ruleset — the data-driven equivalent of a vanilla
 * {@code MobSpawnSettings.SpawnerData}, kept Minecraft-free (a plain entity-id string) so the codec
 * and ruleset parse and unit-test without a server. The consumer side resolves {@link #entity} to an
 * {@code EntityType} at spawn time.
 *
 * @param entity the entity id, e.g. {@code "minecraft:cow"} or {@code "naturalist:deer"}
 * @param weight relative spawn weight within its category (must be &gt; 0)
 * @param min    smallest pack/encounter size
 * @param max    largest pack/encounter size (&gt;= min)
 */
public record SpawnEntry(String entity, int weight, int min, int max) {}
