package com.newhaven.tempo;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The live, resolved view of {@link TempoConfig}: turns the parsed {@link TempoOverrides}
 * (plain strings) into Minecraft-typed lookups once per config (re)load, so the hot paths
 * (crop random ticks, per-entity ticks) only do map lookups and tag checks, never re-parse.
 *
 * <p>Rebuilt from {@link #reload()} on config load/reload. Until then it reports vanilla
 * (multiplier 1.0, gestation 0), so a missing config never changes behavior.
 */
public final class TempoTuning {

    private static volatile BlockTuning crops = BlockTuning.vanilla();
    private static volatile BlockTuning trees = BlockTuning.vanilla();
    private static volatile BlockTuning stalks = BlockTuning.vanilla();
    private static volatile EntityTuning baby = EntityTuning.vanilla();
    private static volatile EntityTuning cooldown = EntityTuning.vanilla();
    private static volatile EntityTuning gestation = EntityTuning.vanilla();
    private static volatile EntityTuning milk = EntityTuning.vanilla();
    private static volatile EntityTuning eggLaying = EntityTuning.vanilla();

    private TempoTuning() {}

    /** Rebuild every resolved lookup from the current config values. */
    public static void reload() {
        crops = BlockTuning.from(TempoOverrides.parse(TempoConfig.CROP_DEFAULT.get(), TempoConfig.CROP_OVERRIDES.get()));
        trees = BlockTuning.from(TempoOverrides.parse(TempoConfig.TREE_DEFAULT.get(), TempoConfig.TREE_OVERRIDES.get()));
        stalks = BlockTuning.from(TempoOverrides.parse(TempoConfig.STALK_DEFAULT.get(), TempoConfig.STALK_OVERRIDES.get()));
        baby = EntityTuning.from(TempoOverrides.parse(TempoConfig.BABY_DEFAULT.get(), TempoConfig.BABY_OVERRIDES.get()));
        cooldown = EntityTuning.from(TempoOverrides.parse(TempoConfig.COOLDOWN_DEFAULT.get(), TempoConfig.COOLDOWN_OVERRIDES.get()));
        gestation = EntityTuning.from(TempoOverrides.parse(TempoConfig.GESTATION_DEFAULT.get(), TempoConfig.GESTATION_OVERRIDES.get()));
        milk = EntityTuning.from(TempoOverrides.parse(TempoConfig.MILK_DEFAULT.get(), TempoConfig.MILK_OVERRIDES.get()));
        eggLaying = EntityTuning.from(TempoOverrides.parse(TempoConfig.EGG_DEFAULT.get(), TempoConfig.EGG_OVERRIDES.get()));
    }

    public static double cropMultiplier(BlockState state) {
        return crops.resolve(state);
    }

    /** Growth multiplier for a sapling growing into a tree (keyed by the sapling block). */
    public static double treeMultiplier(BlockState state) {
        return trees.resolve(state);
    }

    /** Growth multiplier for a vertical stalk plant (bamboo, kelp, twisting/weeping vines). */
    public static double stalkMultiplier(BlockState state) {
        return stalks.resolve(state);
    }

    public static double babyGrowthMultiplier(EntityType<?> type) {
        return baby.resolve(type);
    }

    public static double breedCooldownMultiplier(EntityType<?> type) {
        return cooldown.resolve(type);
    }

    /** Gestation delay in ticks for a species; {@code 0} = vanilla instant baby. */
    public static long gestationTicks(EntityType<?> type) {
        return Math.round(gestation.resolve(type));
    }

    /** Rate an adult chicken's egg timer counts down; {@code 1.0} = vanilla. */
    public static double eggLayingMultiplier(EntityType<?> type) {
        return eggLaying.resolve(type);
    }

    /** Milking cooldown in day-clock ticks for a species; {@code 0} = vanilla unlimited milking. */
    public static long milkCooldownTicks(EntityType<?> type) {
        return Math.round(milk.resolve(type));
    }

    /** Resolved block-keyed knob (crops). */
    private record BlockTuning(double def, Map<String, Double> byId, Map<TagKey<Block>, Double> byTag) {
        static BlockTuning vanilla() {
            return new BlockTuning(1.0, Map.of(), Map.of());
        }

        static BlockTuning from(TempoOverrides o) {
            Map<TagKey<Block>, Double> tags = new LinkedHashMap<>();
            for (Map.Entry<String, Double> e : o.byTag().entrySet()) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
                if (rl != null) {
                    tags.put(TagKey.create(Registries.BLOCK, rl), e.getValue());
                }
            }
            return new BlockTuning(o.defaultValue(), Map.copyOf(o.byId()), Map.copyOf(tags));
        }

        double resolve(BlockState state) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            Double direct = byId.get(id.toString());
            if (direct != null) {
                return direct;
            }
            for (Map.Entry<TagKey<Block>, Double> e : byTag.entrySet()) {
                if (state.is(e.getKey())) {
                    return e.getValue();
                }
            }
            return def;
        }
    }

    /** Resolved entity-type-keyed knob (baby growth, breed cooldown, gestation). */
    private record EntityTuning(double def, Map<String, Double> byId, Map<TagKey<EntityType<?>>, Double> byTag) {
        static EntityTuning vanilla() {
            return new EntityTuning(1.0, Map.of(), Map.of());
        }

        static EntityTuning from(TempoOverrides o) {
            Map<TagKey<EntityType<?>>, Double> tags = new LinkedHashMap<>();
            for (Map.Entry<String, Double> e : o.byTag().entrySet()) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
                if (rl != null) {
                    tags.put(TagKey.create(Registries.ENTITY_TYPE, rl), e.getValue());
                }
            }
            return new EntityTuning(o.defaultValue(), Map.copyOf(o.byId()), Map.copyOf(tags));
        }

        double resolve(EntityType<?> type) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            Double direct = byId.get(id.toString());
            if (direct != null) {
                return direct;
            }
            if (!byTag.isEmpty()) {
                var holder = type.builtInRegistryHolder();
                for (Map.Entry<TagKey<EntityType<?>>, Double> e : byTag.entrySet()) {
                    if (holder.is(e.getKey())) {
                        return e.getValue();
                    }
                }
            }
            return def;
        }
    }
}
