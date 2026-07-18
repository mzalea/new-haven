package com.newhaven.hearthfolk.role.cartographer;

import com.newhaven.hearthfolk.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The Cartographer's {@code SurveyIdle} beat (spec §5.5, behaviors §3.8, MORNING):
 * the cartographer stands and gazes out to sea with a map in hand, reading as
 * someone plotting the next voyage. Pure theater — no economy.
 *
 * <p>Standing spot is an environment-contract predicate chain (behaviors §1b):
 * <ol>
 *   <li><b>waterside</b> — the Fisher's spot shape with no depth gate: a standable
 *       block adjacent to any water within the leash, so a shore, dock, or pond
 *       edge all qualify. Nearest to the village center wins.</li>
 *   <li><b>job-site perch</b> — else the villager's claimed cartography-table POI
 *       (the highest walkable claimed block it's guaranteed to have).</li>
 *   <li><b>skip</b> — else nothing this band; the AFTERNOON ambient job-site beat
 *       still gives the role its craft read. No error, re-tested next day.</li>
 * </ol>
 *
 * <p>Standing only (rulings §3: sitting is cut). The held {@code minecraft:map}
 * is cleared by {@link #release} outside the beat so it never orphans.
 */
public final class SurveyIdle {

    /** Y half-extent of the waterside scan relative to the village center. */
    static final int SCAN_Y_HALF = 8;
    /** Within this squared distance of the stand block the cartographer is "at" it. */
    static final double AT_SPOT_SQ = 4.0;
    static final double WALK_SPEED = 0.5;
    /** How far out the horizon look-at point sits (blocks) — a level, distant gaze. */
    static final int HORIZON_DISTANCE = 48;

    private SurveyIdle() {}

    /**
     * Resolve the standing spot via the predicate chain, or empty to skip the band.
     * Bounded, meant to run at most once per day per cartographer (driver-cached),
     * never per tick — same discipline as {@link
     * com.newhaven.hearthfolk.role.fisher.LocateFishingSpot}.
     */
    public static Optional<BlockPos> findStandingSpot(ServerLevel level, Village village, Villager villager) {
        Optional<BlockPos> waterside = waterside(level, village);
        if (waterside.isPresent()) {
            return waterside;
        }
        return jobSitePerch(villager); // (b); empty here means (c) skip
    }

    /** (a) Nearest standable block adjacent to any water within the leash. */
    private static Optional<BlockPos> waterside(ServerLevel level, Village village) {
        BlockPos center = village.center();
        int r = village.radius();
        long rSq = (long) r * r;
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - SCAN_Y_HALF);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + SCAN_Y_HALF);

        BlockPos best = null;
        long bestDistSq = Long.MAX_VALUE;
        BlockPos.MutableBlockPos stand = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                long dx = x - center.getX();
                long dz = z - center.getZ();
                long distSq = dx * dx + dz * dz;
                if (distSq > rSq || distSq >= bestDistSq) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    stand.set(x, y, z);
                    boolean standable = level.getBlockState(stand).isFaceSturdy(level, stand, Direction.UP)
                            && level.getBlockState(stand.above()).isAir();
                    if (standable && adjacentToWater(level, x, y, z)) {
                        best = new BlockPos(x, y, z);
                        bestDistSq = distSq;
                        break;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** True if any of the four horizontal neighbors at eye level is water (no depth gate). */
    private static boolean adjacentToWater(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            p.set(x + dir.getStepX(), y, z + dir.getStepZ());
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** (b) The villager's claimed job-site block, if any. */
    private static Optional<BlockPos> jobSitePerch(Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::pos);
    }

    /**
     * Run the beat: walk onto {@code stand}, hold a map, and look out to a distant
     * horizon point at eye height. No-op-safe to call every driver sample.
     */
    public static void tick(Villager villager, BlockPos stand) {
        equipMap(villager);
        Vec3 standCenter = Vec3.atBottomCenterOf(stand.above());
        if (villager.distanceToSqr(standCenter) > AT_SPOT_SQ) {
            villager.getNavigation().moveTo(standCenter.x, standCenter.y, standCenter.z, WALK_SPEED);
            return;
        }
        villager.getNavigation().stop();
        Vec3 eye = villager.getEyePosition();
        double rad = Math.toRadians(villager.getYRot());
        double dirX = -Math.sin(rad);
        double dirZ = Math.cos(rad);
        villager.getLookControl().setLookAt(
                eye.x + dirX * HORIZON_DISTANCE, eye.y, eye.z + dirZ * HORIZON_DISTANCE);
    }

    /** Equip the survey map once (never dropped on death). */
    private static void equipMap(Villager villager) {
        if (!villager.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.MAP)) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MAP));
            villager.setDropChance(EquipmentSlot.MAINHAND, 0f);
        }
    }

    /** Clear the held map when the beat ends — only if it's the map we placed. */
    public static void release(Villager villager) {
        villager.getNavigation().stop();
        if (villager.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.MAP)) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }
}
