package com.newhaven.hearthfolk.role.lumberjack;

import com.newhaven.hearthfolk.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * The Lumberjack's world survey (spec §4.3.2, behaviors note §1b): one bounded,
 * daily scan of the village leash that answers the two environment-contract
 * questions the {@link LumberjackPlan} gates on — is there a mature DT tree to
 * fell, and is there open ground to plant on — plus the mature-tree count that
 * feeds the asleep production formula (lane brief §3, "survey what exists, not
 * what might").
 *
 * <p>The scan is bounded to the leash and driver-gated to once per day per
 * Lumberjack, never per tick — the same discipline as {@link
 * com.newhaven.hearthfolk.role.fisher.LocateFishingSpot} and {@code
 * FarmlandSurvey}. A mature trunk is a DT branch block (radius ≥ mature) whose
 * block below is not itself a branch — i.e. the base sitting on soil, the block
 * we fell and then replant a sapling onto. Plant spots are open ground on the
 * perimeter ring vetted by the sapling's own {@code canSurvive} (via {@link
 * DynamicTrees#canPlant}) and spaced away from existing trees.
 */
public final class LocateGrove {

    /** Y half-extent of the scan relative to the village center (trunk bases sit near ground). */
    static final int SCAN_Y_HALF = 8;
    /** Saplings plant at least this far from any existing tree/sapling (spec §4.3.2). */
    static final int SPACING = 5;

    private LocateGrove() {}

    /** Scan the leash once and answer the environment-contract questions for today. */
    public static GroveSurvey find(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        long rSq = (long) r * r;
        long innerSq = (long) (r * 2 / 3) * (r * 2 / 3); // perimeter ring, matches plantSpots
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);
        String plantSpecies = DynamicTrees.primarySpecies();

        BlockPos nearestTrunk = null;
        long nearestDistSq = Long.MAX_VALUE;
        int matureTrees = 0;
        boolean canPlant = false;

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                long distSq = dx * dx + dz * dz;
                if (distSq > rSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    p.set(x, y, z);
                    if (DynamicTrees.isMatureTrunk(level, p)
                            && !DynamicTrees.isBranch(level.getBlockState(p.below()))) {
                        matureTrees++;
                        if (distSq < nearestDistSq) {
                            nearestDistSq = distSq;
                            nearestTrunk = new BlockPos(x, y, z);
                        }
                    }
                    if (!canPlant && distSq >= innerSq && !plantSpecies.isEmpty()
                            && DynamicTrees.canPlant(level, p, plantSpecies)) {
                        canPlant = true; // perimeter-ring plantable, matches plantSpots
                    }
                }
            }
        }
        return new GroveSurvey(Optional.ofNullable(nearestTrunk), canPlant, matureTrees);
    }

    /**
     * Up to {@code max} plantable perimeter spots, each at least {@link #SPACING}
     * blocks from every other returned spot and from any existing DT tree — the
     * concrete targets a planting round walks and plants. Scans the perimeter
     * ring (outer third of the leash) so new groves grow at the village edge, not
     * on top of the houses (spec §4.3.2 "plant new groves at the village edge").
     */
    public static List<BlockPos> plantSpots(ServerLevel level, Village village, int max) {
        String species = DynamicTrees.primarySpecies();
        List<BlockPos> spots = new ArrayList<>();
        if (species.isEmpty() || max <= 0) {
            return spots;
        }
        BlockPos center = village.center();
        int r = village.radius();
        long outerSq = (long) r * r;
        long innerSq = (long) (r * 2 / 3) * (r * 2 / 3);
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r && spots.size() < max; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r && spots.size() < max; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                long distSq = dx * dx + dz * dz;
                if (distSq > outerSq || distSq < innerSq) {
                    continue; // perimeter ring only
                }
                for (int y = maxY; y >= minY; y--) { // top-down: first plantable surface
                    p.set(x, y, z);
                    if (!DynamicTrees.canPlant(level, p, species)) {
                        continue;
                    }
                    BlockPos spot = new BlockPos(x, y, z);
                    if (wellSpaced(spot, spots)) {
                        spots.add(spot);
                    }
                    break;
                }
            }
        }
        return spots;
    }

    private static boolean wellSpaced(BlockPos spot, List<BlockPos> chosen) {
        for (BlockPos other : chosen) {
            if (spot.distSqr(other) < (long) SPACING * SPACING) {
                return false;
            }
        }
        return true;
    }

    /**
     * Result of a leash survey (lane brief §1/§3).
     *
     * @param fellTarget  base of the nearest mature DT trunk, or empty
     * @param canPlant    at least one plantable perimeter spot exists
     * @param matureTrees mature fellable trees in the leash — the asleep capacity
     */
    public record GroveSurvey(Optional<BlockPos> fellTarget, boolean canPlant, int matureTrees) {}
}
