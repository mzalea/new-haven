package com.newhaven.core;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Loaded per-dimension polygon boundaries and destination clamping. */
public final class PolygonBorders {
    private static volatile Map<ResourceKey<Level>, PolygonBorder> borders = Map.of();

    private PolygonBorders() {
    }

    public static void reload() {
        Map<ResourceKey<Level>, PolygonBorder> loaded = new java.util.HashMap<>();
        add(loaded, Level.OVERWORLD, "overworld", NewHavenCoreConfig.BORDER_OVERWORLD_POINTS.get());
        add(loaded, Level.NETHER, "nether", NewHavenCoreConfig.BORDER_NETHER_POINTS.get());
        add(loaded, Level.END, "end", NewHavenCoreConfig.BORDER_END_POINTS.get());
        borders = Map.copyOf(loaded);
    }

    private static void add(Map<ResourceKey<Level>, PolygonBorder> loaded, ResourceKey<Level> key,
                            String name, java.util.List<? extends String> points) {
        PolygonBorder border = parse(name, points);
        if (border != null) loaded.put(key, border);
    }

    private static PolygonBorder parse(String dimension, java.util.List<? extends String> points) {
        try {
            return PolygonBorder.parse(points);
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Invalid " + dimension + " polygon border: " + error.getMessage(), error);
        }
    }

    public static boolean active(ServerLevel level) {
        return borders.containsKey(level.dimension());
    }

    public static PolygonBorder get(ServerLevel level) {
        return borders.get(level.dimension());
    }

    public static boolean contains(ServerLevel level, double x, double z) {
        PolygonBorder border = borders.get(level.dimension());
        return border == null || border.contains(x, z);
    }

    public static Vec3 clamp(ServerLevel level, Vec3 position) {
        PolygonBorder border = borders.get(level.dimension());
        if (border == null) return position;
        PolygonBorder.Point clamped = border.clamp(position.x, position.z);
        return new Vec3(clamped.x(), position.y, clamped.z());
    }

    public static BlockPos clamp(ServerLevel level, BlockPos position) {
        Vec3 clamped = clamp(level, Vec3.atBottomCenterOf(position));
        return BlockPos.containing(clamped.x, position.getY(), clamped.z);
    }

    /** Keeps a generated portal's frame several blocks inside the playable polygon. */
    public static BlockPos clampPortal(ServerLevel level, BlockPos position) {
        PolygonBorder border = borders.get(level.dimension());
        if (border == null || border.contains(position.getX() + 0.5, position.getZ() + 0.5)) return position;
        PolygonBorder.Point clamped = border.clamp(position.getX() + 0.5, position.getZ() + 0.5, 4.0);
        return BlockPos.containing(clamped.x(), position.getY(), clamped.z());
    }
}
