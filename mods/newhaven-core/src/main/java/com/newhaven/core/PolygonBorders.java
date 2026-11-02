package com.newhaven.core;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.BlockUtil;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import java.util.Optional;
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

    /** Check the whole footprint, including concave edges, rather than just its center. */
    public static boolean containsBox(ServerLevel level, AABB box) {
        PolygonBorder border = borders.get(level.dimension());
        return border == null || border.containsRectangle(box.minX, box.minZ, box.maxX, box.maxZ);
    }

    /** Vanilla creates a four-wide frame and may clear/build one block on either side. */
    public static boolean frameFits(ServerLevel level, BlockPos base, Direction.Axis axis) {
        Direction across = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        Direction side = across.getClockWise();
        BlockPos a = base.relative(across, -1).relative(side, -1);
        BlockPos b = base.relative(across, 2).relative(side, 1);
        AABB footprint = new AABB(Math.min(a.getX(), b.getX()), level.getMinBuildHeight(), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, level.getMaxBuildHeight(), Math.max(a.getZ(), b.getZ()) + 1);
        return level.getWorldBorder().isWithinBounds(footprint) && containsBox(level, footprint);
    }

    public static boolean portalInteriorFits(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        var axis = state.getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS);
        if (axis.isEmpty()) return false;
        BlockUtil.FoundRectangle rectangle = BlockUtil.getLargestRectangleAround(pos, axis.get(), 21,
                Direction.Axis.Y, 21, candidate -> level.getBlockState(candidate) == state);
        BlockPos end = rectangle.minCorner.relative(Direction.get(Direction.AxisDirection.POSITIVE, axis.get()),
                rectangle.axis1Size - 1).above(rectangle.axis2Size - 1);
        AABB box = new AABB(rectangle.minCorner.getX(), rectangle.minCorner.getY(), rectangle.minCorner.getZ(),
                end.getX() + 1, end.getY() + 1, end.getZ() + 1);
        return level.getWorldBorder().isWithinBounds(box) && containsBox(level, box);
    }

    public static Optional<BlockPos> portalTarget(ServerLevel level, BlockPos wanted, Direction.Axis axis) {
        BlockPos clamped;
        try {
            clamped = clamp(level, wanted);
        } catch (IllegalStateException noInterior) {
            return Optional.empty();
        }
        Direction across = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        for (BlockPos candidate : BlockPos.spiralAround(clamped, 16, Direction.EAST, Direction.SOUTH)) {
            if (frameFits(level, candidate.relative(across, -1), axis)) return Optional.of(candidate.immutable());
        }
        return Optional.empty();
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
        PolygonBorder.Point clamped;
        try {
            clamped = border.clamp(position.getX() + 0.5, position.getZ() + 0.5, 4.0);
        } catch (IllegalStateException noInterior) {
            // Creation/lookup validate full footprints and will cancel rather than force an exit.
            return position;
        }
        return BlockPos.containing(clamped.x(), position.getY(), clamped.z());
    }
}
