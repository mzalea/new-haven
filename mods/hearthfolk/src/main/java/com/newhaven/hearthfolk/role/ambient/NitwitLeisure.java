package com.newhaven.hearthfolk.role.ambient;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/**
 * The Nitwit at-leisure chain (behaviors note §2, spec §5.7): the no-job-block
 * case, all reuse and no economy. A nitwit loiters at the water's edge, watches
 * a working neighbour, or hangs near the meeting point — whichever the village
 * actually affords. Every target is a predicate the behavior tests itself
 * (environment contract §1b): nothing here assumes a dock, a bell, or water
 * exists, and when none qualifies the nitwit simply wanders (vanilla stroll) —
 * never errors, never idles dead-eyed.
 *
 * <p>Sitting is cut from the MVP (ruling §3): waterside idle is a standing
 * loiter, no seat entity. The decision core lives in {@link NitwitPlan} (pure,
 * unit-tested); {@link #tick} does the bounded world scan and drives vanilla
 * look/walk memories (no brain surgery, no navigation fight).
 */
public final class NitwitLeisure {

    /** Search radius for a surface-water block to loiter beside (§2 chain a). */
    static final int WATER_SEARCH = 3;
    /** Look for a working neighbour to watch within this range (§2 chain c). */
    static final int WORKER_SEARCH = 10;
    /** Gentle amble speed — a nitwit at leisure, not commuting. */
    private static final float STROLL_SPEED = 0.4f;

    private NitwitLeisure() {}

    /** Run one leisure scan for a nitwit. No-op outside daytime work bands. */
    public static void tick(Villager nitwit, ServerLevel level, DayClock.Band band, Season season) {
        if (!isLeisureBand(band)) {
            return; // dusk MEET / night REST ride vanilla
        }
        if (season == Season.WINTER) {
            // Fireside-first (§2): no campfire/fire POI system exists yet, so winter
            // degrades to ordinary indoor idle — vanilla, no error.
            return;
        }

        BlockPos water = findSurfaceWater(level, nitwit.blockPosition());
        BlockPos meeting = meetingPoint(nitwit);
        Villager worker = findWorker(level, nitwit);
        long seed = seedFor(nitwit, band);

        switch (NitwitPlan.choose(water != null, meeting != null, worker != null, seed)) {
            case WATERSIDE -> lookAndApproach(nitwit, water);
            case WORK_WATCH -> watch(nitwit, worker);
            case LOITER_CENTER -> lookAndApproach(nitwit, meeting);
            case WANDER -> { /* vanilla stroll — set nothing */ }
        }
    }

    // --- effect helpers ----------------------------------------------------

    private static void lookAndApproach(Villager nitwit, BlockPos focus) {
        if (focus == null) {
            return;
        }
        nitwit.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(focus));
        if (nitwit.blockPosition().distSqr(focus) > 4) {
            nitwit.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                    new WalkTarget(focus, STROLL_SPEED, 2));
        }
    }

    private static void watch(Villager nitwit, Villager worker) {
        if (worker == null) {
            return;
        }
        nitwit.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(worker, true));
        if (nitwit.distanceToSqr(worker) > 6 * 6) {
            nitwit.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                    new WalkTarget(worker.blockPosition(), STROLL_SPEED, 5));
        }
    }

    // --- bounded world scans -----------------------------------------------

    /** Nearest surface-water block within {@link #WATER_SEARCH} (air above = surface). */
    private static BlockPos findSurfaceWater(ServerLevel level, BlockPos origin) {
        BlockPos best = null;
        double bestSq = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -WATER_SEARCH; dx <= WATER_SEARCH; dx++) {
            for (int dy = -2; dy <= 1; dy++) {
                for (int dz = -WATER_SEARCH; dz <= WATER_SEARCH; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!level.getFluidState(cursor).is(Fluids.WATER)) {
                        continue;
                    }
                    if (level.getBlockState(cursor.above()).isSolid()) {
                        continue; // buried water — not a shoreline the nitwit can see
                    }
                    double sq = cursor.distSqr(origin);
                    if (sq < bestSq) {
                        bestSq = sq;
                        best = cursor.immutable();
                    }
                }
            }
        }
        return best;
    }

    private static BlockPos meetingPoint(Villager nitwit) {
        return nitwit.getBrain().getMemory(MemoryModuleType.MEETING_POINT)
                .map(GlobalPos::pos)
                .orElse(null);
    }

    /** Nearest other villager currently working a WORK band nearby (§2 chain c). */
    private static Villager findWorker(ServerLevel level, Villager nitwit) {
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        if (!JobSiteBeat.isWorkBand(band)) {
            return null;
        }
        AABB box = nitwit.getBoundingBox().inflate(WORKER_SEARCH);
        Villager best = null;
        double bestSq = Double.MAX_VALUE;
        for (Villager other : level.getEntitiesOfClass(Villager.class, box)) {
            if (other == nitwit) {
                continue;
            }
            AmbientBeats.Kind kind = AmbientBeats.classify(other);
            if (kind != AmbientBeats.Kind.JOB_SITE_BEAT && kind != AmbientBeats.Kind.WORKING_ROLE) {
                continue;
            }
            double sq = nitwit.distanceToSqr(other);
            if (sq < bestSq) {
                bestSq = sq;
                best = other;
            }
        }
        return best;
    }

    // --- pure bits ---------------------------------------------------------

    static boolean isLeisureBand(DayClock.Band band) {
        return JobSiteBeat.isWorkBand(band);
    }

    /** Re-pick per band (behaviors note §2) — seed folds the villager and the band. */
    private static long seedFor(Villager nitwit, DayClock.Band band) {
        return nitwit.getUUID().getLeastSignificantBits() * 31 + band.ordinal();
    }
}
