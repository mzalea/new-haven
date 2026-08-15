package com.newhaven.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Snow that falls but only sticks in real snow biomes. Vanilla {@code ServerLevel.tickPrecipitation}
 * is the sole seasonal snow/ice accumulation path — Serene Seasons drives it in temperate winter by
 * hooking {@code Biome.shouldSnow}. {@code ServerLevelSnowMixin} cancels that method in biomes not
 * tagged {@code #newhaven_core:accumulates_snow}, so the ground stays clear while the client still
 * renders falling snow (a separate, untouched path). Player-placed snow goes through {@code setBlock},
 * not this method, so it is unaffected.
 */
public final class SnowControl {

    public static final TagKey<Biome> ACCUMULATES_SNOW = TagKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "accumulates_snow"));

    /** True when weather snow/ice accumulation at this column should be suppressed. */
    public static boolean shouldSkipPrecipitation(ServerLevel level, BlockPos pos) {
        if (!NewHavenCoreConfig.SNOW_RESTRICT.get()) {
            return false;
        }
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
        return !level.getBiome(surface).is(ACCUMULATES_SNOW);
    }

    private SnowControl() {}
}
