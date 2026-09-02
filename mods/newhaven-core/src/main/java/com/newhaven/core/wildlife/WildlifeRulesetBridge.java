package com.newhaven.core.wildlife;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;

/**
 * The Minecraft-aware seam between the pure {@link WildlifeRuleset} (entity-id strings) and the
 * spawn consumers (which want vanilla {@code MobSpawnSettings.SpawnerData}). When the ruleset governs a
 * biome/category it builds the weighted spawn list from the ruleset, resolving each entity id to its
 * {@code EntityType}; otherwise it hands back the biome's own vanilla list — so an ungoverned biome or
 * an unresolvable modded id falls through to vanilla behaviour, never an empty biome.
 */
public final class WildlifeRulesetBridge {

    private WildlifeRulesetBridge() {}

    /** Ruleset spawn list for {@code biome}/{@code category} as a vanilla weighted list, else the vanilla one. */
    public static WeightedRandomList<MobSpawnSettings.SpawnerData> mobs(
            Holder<Biome> biome, MobCategory category, MobSpawnSettings vanilla) {
        String biomeId = biomeId(biome);
        String cat = category.getName();
        if (biomeId == null || !WildlifeRuleset.governs(biomeId, cat)) {
            return vanilla.getMobs(category);
        }
        List<SpawnEntry> entries = WildlifeRuleset.spawns(biomeId, cat);
        List<MobSpawnSettings.SpawnerData> resolved = new ArrayList<>(entries.size());
        for (SpawnEntry e : entries) {
            EntityType<?> type = resolve(e.entity());
            if (type != null) {
                resolved.add(new MobSpawnSettings.SpawnerData(type, e.weight(), e.min(), e.max()));
            }
        }
        if (resolved.isEmpty()) {
            // Governed but nothing resolvable (all mods absent) — vanilla is the safer answer than empty.
            return vanilla.getMobs(category);
        }
        return WeightedRandomList.create(resolved);
    }

    /** Land creature-probability for {@code biome}: ruleset value if set, else the biome's own. */
    public static float creatureProbability(Holder<Biome> biome, MobSpawnSettings vanilla) {
        String biomeId = biomeId(biome);
        if (biomeId == null) {
            return vanilla.getCreatureProbability();
        }
        return WildlifeRuleset.creatureProbability(biomeId, vanilla.getCreatureProbability());
    }

    private static EntityType<?> resolve(String entity) {
        ResourceLocation id = ResourceLocation.tryParse(entity);
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    /** The biome's registry id string (e.g. {@code "still_life:taiga_beach"}), or null if unregistered. */
    public static String biomeId(Holder<Biome> biome) {
        return biome.unwrapKey().map(k -> k.location().toString()).orElse(null);
    }
}
