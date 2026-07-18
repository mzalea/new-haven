package com.newhaven.hearthfolk.role.fisher;

import com.newhaven.hearthfolk.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Fisher's {@code LocateFishingSpot} beat (spec §4.2.2): find a solid block
 * adjacent to water ≥2 deep within the village leash, <em>preferring</em>
 * plank/fence blocks (docks) over plain shoreline. Structure-mod docks (Tidal
 * Towns) qualify automatically via the plank preference — zero integration
 * (behaviors note §1b).
 *
 * <p>Docks are a preference, never a requirement: an inland village with no
 * qualifying water returns {@link Optional#empty()} and the Fisher degrades
 * cleanly (no fishing, catch honestly zero) — the scan re-runs on daily
 * revalidation so a player-dug 2-deep pool upgrades him for real.
 *
 * <p>The block/depth qualification is a pure {@link FishSpotScore} function so
 * its logic unit-tests without Minecraft; the world scan around it is
 * GameTested. The scan is bounded to the leash and runs at most once per day
 * per Fisher (driver-gated), never per tick — same discipline as
 * {@link com.newhaven.hearthfolk.role.farmer.FarmlandSurvey}.
 */
public final class LocateFishingSpot {

    /** Y half-extent of the scan relative to the village center. */
    static final int SCAN_Y_HALF = 8;

    private LocateFishingSpot() {}

    /** Scan the leash and return the best fishing spot, or empty if none qualifies. */
    public static Optional<FishingSpot> find(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        long rSq = (long) r * r;
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);

        FishingSpot best = null;
        int bestScore = Integer.MIN_VALUE;
        long bestDistSq = Long.MAX_VALUE;

        BlockPos.MutableBlockPos stand = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                long distSq = dx * dx + dz * dz;
                if (distSq > rSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    stand.set(x, y, z);
                    BlockState state = level.getBlockState(stand);
                    boolean standable = state.isFaceSturdy(level, stand, Direction.UP)
                            && level.getBlockState(stand.above()).isAir();
                    if (!standable) {
                        continue;
                    }
                    BlockPos bob = deepestAdjacentWater(level, x, y, z);
                    if (bob == null) {
                        continue;
                    }
                    boolean dock = state.is(BlockTags.PLANKS) || state.is(BlockTags.FENCES);
                    // deepestAdjacentWater already enforced the depth gate → always present.
                    int s = FishSpotScore.score(true, dock, FishSpotScore.MIN_WATER_DEPTH).orElseThrow();
                    if (s > bestScore || (s == bestScore && distSq < bestDistSq)) {
                        best = new FishingSpot(new BlockPos(x, y, z), bob, dock);
                        bestScore = s;
                        bestDistSq = distSq;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * If any of the four horizontal neighbors of {@code (x,y,z)} is water at
     * least {@link FishSpotScore#MIN_WATER_DEPTH} deep, return that water's surface block;
     * else null. Depth is the count of stacked water blocks from {@code y}
     * downward.
     */
    private static BlockPos deepestAdjacentWater(ServerLevel level, int x, int y, int z) {
        BlockPos bob = null;
        int bestDepth = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int nx = x + dir.getStepX();
            int nz = z + dir.getStepZ();
            p.set(nx, y, nz);
            if (level.getFluidState(p).isEmpty() || !level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)) {
                continue;
            }
            int depth = 0;
            for (int dy = 0; dy < FishSpotScore.MIN_WATER_DEPTH + 2; dy++) {
                p.set(nx, y - dy, nz);
                if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)) {
                    depth++;
                } else {
                    break;
                }
            }
            if (depth >= FishSpotScore.MIN_WATER_DEPTH && depth > bestDepth) {
                bestDepth = depth;
                bob = new BlockPos(nx, y, nz);
            }
        }
        return bob;
    }
}
