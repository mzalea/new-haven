package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.village.Village;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Herbalist's world scan (behaviors note §3.6, environment contract §1b):
 * what flora the village actually has, both for the dawn berry round and for the
 * §3.5 asleep-capacity survey. Nothing here is assumed — a village with no
 * bushes and no flowers scans empty and the Herbalist's production is honestly
 * zero (mirror of {@code FarmlandSurvey} and {@code LocateFishingSpot}).
 *
 * <p>Three flora classes, deliberately different:
 * <ul>
 *   <li><b>Pickable bushes</b> — sweet-berry bushes at age ≥ {@value #PICKABLE_AGE}
 *       (the regrowing target). The round swings here, picks berries for real,
 *       and the bush drops back to age 1 — honest, and it regrows.</li>
 *   <li><b>Berrying vines</b> — cave vines carrying glow berries ({@code
 *       CaveVines.BERRIES}), the second regrowing target for this cave-heavy
 *       pack. Picking flips {@code BERRIES} to false — the vine stays, and it
 *       re-berries on its own random tick, a clean mirror of the bush path.</li>
 *   <li><b>Flower stops</b> — blocks in {@code minecraft:flowers}. Pure flavor:
 *       the round walks and poofs, nothing is taken, the world is never
 *       stripped (lane brief scope boundary).</li>
 * </ul>
 *
 * <p>Runs synchronously on the server thread over the village leash, bounded
 * two ways: the stop lists cap at {@code maxStops}, and the capacity count stops
 * at {@value #CAPACITY_SCAN_CAP} (more flora than that changes no decision, since
 * {@link HerbalistBrew#brewCapacity} caps well below it). Callers must run it
 * only at dawn / on wake / weekly, never per-tick — same contract as the other
 * surveys.
 */
public final class HerbalistFlora {

    /** Sweet-berry bushes at or above this age carry pickable berries (0–3 scale). */
    public static final int PICKABLE_AGE = 2;
    /** The age a picked bush drops to — berries gone, plant intact, regrows. */
    public static final int PICKED_AGE = 1;

    /** Y half-extent of the scan relative to the village center (matches FarmlandSurvey). */
    static final int SCAN_Y_HALF = 16;
    /** Stop counting flora past here — no decision depends on a larger count. */
    static final int CAPACITY_SCAN_CAP = 8;

    /** The flora a village offers the Herbalist right now. */
    public record FloraScan(List<BlockPos> pickableBushes, List<BlockPos> pickableVines,
                            List<BlockPos> flowerStops, int capacity) {
        public FloraScan {
            pickableBushes = List.copyOf(pickableBushes);
            pickableVines = List.copyOf(pickableVines);
            flowerStops = List.copyOf(flowerStops);
        }

        /** True when the round has at least one place to go (bush, vine, or flower). */
        public boolean hasStops() {
            return !pickableBushes.isEmpty() || !pickableVines.isEmpty() || !flowerStops.isEmpty();
        }
    }

    private HerbalistFlora() {}

    /**
     * Scan the leash for round stops and total flora capacity. {@code maxStops}
     * caps each stop list (behaviors note §3.6: 3–5 stops per round); pass 0 for
     * a capacity-only survey.
     */
    public static FloraScan scan(ServerLevel level, Village village, int maxStops) {
        BlockPos center = village.center();
        int r = village.radius();
        long rSq = (long) r * r;
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);

        List<BlockPos> bushes = new ArrayList<>();
        List<BlockPos> vines = new ArrayList<>();
        List<BlockPos> flowers = new ArrayList<>();
        int capacity = 0;
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                if (dx * dx + dz * dz > rSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    mutable.set(x, y, z);
                    BlockState state = level.getBlockState(mutable);
                    if (state.is(Blocks.SWEET_BERRY_BUSH)) {
                        capacity = Math.min(CAPACITY_SCAN_CAP, capacity + 1);
                        if (bushes.size() < maxStops
                                && state.getValue(SweetBerryBushBlock.AGE) >= PICKABLE_AGE) {
                            bushes.add(mutable.immutable());
                        }
                    } else if (isBerryingVine(state)) {
                        capacity = Math.min(CAPACITY_SCAN_CAP, capacity + 1);
                        if (vines.size() < maxStops) {
                            vines.add(mutable.immutable());
                        }
                    } else if (state.is(BlockTags.FLOWERS)) {
                        capacity = Math.min(CAPACITY_SCAN_CAP, capacity + 1);
                        if (flowers.size() < maxStops) {
                            flowers.add(mutable.immutable());
                        }
                    }
                }
                if (capacity >= CAPACITY_SCAN_CAP && bushes.size() >= maxStops
                        && vines.size() >= maxStops && flowers.size() >= maxStops) {
                    return new FloraScan(bushes, vines, flowers, capacity); // bounded: nothing more to learn
                }
            }
        }
        return new FloraScan(bushes, vines, flowers, capacity);
    }

    /** A cave vine (tip or plant body) currently carrying glow berries — the pickable state. */
    private static boolean isBerryingVine(BlockState state) {
        return (state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT))
                && state.getValue(CaveVines.BERRIES);
    }

    /** Capacity-only survey for the asleep reconcile (§3.5). */
    public static int surveyCapacity(ServerLevel level, Village village) {
        return scan(level, village, 0).capacity();
    }

    /**
     * Pick a pickable bush for real: age ≥ {@value #PICKABLE_AGE} drops to
     * {@value #PICKED_AGE}. Returns true if a bush was actually picked (it was
     * still ripe when the round arrived) — the caller only credits berries then,
     * so gather production is honest.
     */
    public static boolean pickBush(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.SWEET_BERRY_BUSH)
                || state.getValue(SweetBerryBushBlock.AGE) < PICKABLE_AGE) {
            return false; // grew away or was already picked under us — nothing taken
        }
        level.setBlock(pos, state.setValue(SweetBerryBushBlock.AGE, PICKED_AGE), 2);
        return true;
    }

    /**
     * Pick a berrying cave vine for real: {@code CaveVines.BERRIES} flips to
     * false, the vine block stays put and re-berries on its own random tick.
     * Returns true only if it was still carrying berries when the round arrived
     * (grew away / already picked under us → nothing taken), so gather
     * production stays honest — the exact mirror of {@link #pickBush}.
     */
    public static boolean pickVine(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isBerryingVine(state)) {
            return false;
        }
        level.setBlock(pos, state.setValue(CaveVines.BERRIES, false), 2);
        return true;
    }
}
