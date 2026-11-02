package com.newhaven.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Bounded, non-destructive landing search. No safe ground means no teleport. */
public final class SafePortalLanding {
    private SafePortalLanding() {}

    public static boolean safe(ServerLevel level, Entity entity, Vec3 feet) {
        AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(feet);
        if (box.minY < level.getMinBuildHeight() || box.maxY >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box)
                || !PolygonBorders.containsBox(level, box)
                || !level.noCollision(entity, box) || level.containsAnyLiquid(box)) return false;
        BlockPos floor = BlockPos.containing(feet.x, feet.y - 0.01, feet.z);
        var ground = level.getBlockState(floor);
        if (!ground.isFaceSturdy(level, floor, Direction.UP) || !ground.getFluidState().isEmpty()
                || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CAMPFIRE)
                || ground.is(Blocks.SOUL_CAMPFIRE) || ground.is(Blocks.CACTUS)) return false;
        // Damage blocks without collision (fire, berry bushes, powder snow) are not safe either.
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.SWEET_BERRY_BUSH)
                    || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE)) return false;
        }
        return true;
    }

    public static Optional<Vec3> find(ServerLevel level, Entity entity, Vec3 wanted) {
        if (safe(level, entity, wanted)) return Optional.of(wanted);
        Vec3 clamped;
        try {
            clamped = PolygonBorders.clamp(level, wanted);
        } catch (IllegalStateException noInterior) {
            return Optional.empty();
        }
        BlockPos origin = BlockPos.containing(clamped);
        // Stay local and preserve caves/Nether floors: never jump to a heightmap roof.
        for (int radius = 0; radius <= 8; radius++) {
            for (int dy = 0; dy <= 16; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        Vec3 above = Vec3.atBottomCenterOf(origin.offset(dx, dy, dz));
                        if (safe(level, entity, above)) return Optional.of(above);
                        if (dy != 0) {
                            Vec3 below = Vec3.atBottomCenterOf(origin.offset(dx, -dy, dz));
                            if (safe(level, entity, below)) return Optional.of(below);
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }
}
