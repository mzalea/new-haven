package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.HearthfolkMod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;

/**
 * The Shepherd's "pen" predicate and flock scan (spec §5.2, behaviors §3.4/§1b).
 * A pen is never assumed: {@link #detectPen} tries to find a fence-enclosed
 * region around the job site by a bounded flood-fill; the caller
 * ({@link ShepherdDriver}) caches the result and revalidates daily (the
 * fishing-spot pattern). No fence loop → the flock is simply the animals within
 * the leash radius (the fallback region). No animals at all → the flock is empty
 * and the shepherd's flock beats skip cleanly, falling through to the generic
 * job-site beat (production honestly zero).
 *
 * <p>The animal scan is tag-driven (lane directive #7): any entity type in the
 * {@code hearthfolk:flock_animals} tag joins the flock, so Lane 07 / modded
 * animals participate through data, not code. Shearing stays sheep-specific in
 * {@link ShepherdWork}; breeding works for whatever the tag admits.
 */
public final class FlockSurvey {

    /** Data-driven flock membership — modded animals join via this tag, not code. */
    public static final TagKey<EntityType<?>> FLOCK_ANIMALS =
            TagKey.create(Registries.ENTITY_TYPE, HearthfolkMod.rl("flock_animals"));

    /** Max Chebyshev cells from the job site a pen flood-fill may span before it
     *  is judged "not enclosed" (open pasture, not a pen). */
    public static final int PEN_MAX_RADIUS = 12;
    /** Vertical span of a detected pen's bounding box, in blocks above the floor. */
    static final int PEN_HEIGHT = 3;

    private FlockSurvey() {}

    /**
     * The flock and its region for this beat. {@code region} is the pen box if a
     * fence loop was found, else the leash AABB; {@code penned} records which.
     */
    public record Flock(List<Animal> animals, BlockPos centroid, boolean penned, AABB region) {
        public int count() {
            return animals.size();
        }

        public boolean isEmpty() {
            return animals.isEmpty();
        }
    }

    /**
     * Scan for the flock around a job site. {@code cachedPen} is the driver's
     * daily-revalidated pen box (empty = no pen found this day); when present it
     * is used as the region, otherwise the leash box centred on {@code jobSite}.
     */
    public static Flock scan(ServerLevel level, BlockPos jobSite, int leashRadius, Optional<AABB> cachedPen) {
        boolean penned = cachedPen.isPresent();
        AABB region = cachedPen.orElseGet(() -> new AABB(jobSite).inflate(leashRadius));
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, region,
                a -> a.isAlive() && a.getType().is(FLOCK_ANIMALS));
        BlockPos centroid = centroidOf(animals, jobSite);
        return new Flock(animals, centroid, penned, region);
    }

    /**
     * Try to detect a fence-enclosed region around {@code origin}: a bounded
     * flood-fill over the floor plane that stops at fences, walls and solid
     * blocks. If the fill closes within {@link #PEN_MAX_RADIUS} <em>and</em>
     * touched at least one fence, the enclosed area is a pen and its bounding box
     * is returned; if the fill escapes the bound (open ground) or found no fence,
     * there is no pen. Synchronous and bounded — the caller must cache the result
     * and only re-run on daily revalidation, never per tick.
     */
    public static Optional<AABB> detectPen(ServerLevel level, BlockPos origin, int maxRadius) {
        int floorY = origin.getY();
        Set<Long> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        BlockPos start = new BlockPos(origin.getX(), floorY, origin.getZ());
        queue.add(start);
        visited.add(colKey(start));

        int minX = start.getX();
        int maxX = start.getX();
        int minZ = start.getZ();
        int maxZ = start.getZ();
        boolean touchedFence = false;
        int cellCap = (2 * maxRadius + 1) * (2 * maxRadius + 1);

        while (!queue.isEmpty()) {
            if (visited.size() > cellCap) {
                return Optional.empty(); // open — the fill never closed
            }
            BlockPos cell = queue.poll();
            minX = Math.min(minX, cell.getX());
            maxX = Math.max(maxX, cell.getX());
            minZ = Math.min(minZ, cell.getZ());
            maxZ = Math.max(maxZ, cell.getZ());

            for (int[] d : NEIGHBOURS) {
                BlockPos n = new BlockPos(cell.getX() + d[0], floorY, cell.getZ() + d[1]);
                if (Math.abs(n.getX() - start.getX()) > maxRadius
                        || Math.abs(n.getZ() - start.getZ()) > maxRadius) {
                    return Optional.empty(); // reached the bound → not enclosed
                }
                if (visited.contains(colKey(n))) {
                    continue;
                }
                if (isBarrier(level, n)) {
                    if (level.getBlockState(n).is(BlockTags.FENCES)) {
                        touchedFence = true;
                    }
                    continue; // a wall — stops the fill, not part of the interior
                }
                visited.add(colKey(n));
                queue.add(n);
            }
        }
        if (!touchedFence) {
            return Optional.empty(); // boxed by terrain only — not a fence pen
        }
        AABB box = new AABB(minX, floorY, minZ, maxX + 1, floorY + PEN_HEIGHT, maxZ + 1);
        return Optional.of(box);
    }

    private static final int[][] NEIGHBOURS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** A block that stops the flood-fill: fence, wall, or a solid full cube. */
    private static boolean isBarrier(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || state.is(BlockTags.FENCE_GATES)) {
            return true;
        }
        return state.isCollisionShapeFullBlock(level, pos);
    }

    private static BlockPos centroidOf(List<Animal> animals, BlockPos fallback) {
        if (animals.isEmpty()) {
            return fallback;
        }
        double x = 0;
        double y = 0;
        double z = 0;
        for (Animal a : animals) {
            x += a.getX();
            y += a.getY();
            z += a.getZ();
        }
        int n = animals.size();
        return BlockPos.containing(x / n, y / n, z / n);
    }

    private static long colKey(BlockPos pos) {
        return ((long) pos.getX() & 0xFFFFFFFFL) << 32 | ((long) pos.getZ() & 0xFFFFFFFFL);
    }

    // Kept for callers that want a fresh flock list without a cached pen.
    static List<Animal> flockIn(ServerLevel level, AABB region) {
        List<Animal> out = new ArrayList<>();
        for (Animal a : level.getEntitiesOfClass(Animal.class, region,
                a -> a.isAlive() && a.getType().is(FLOCK_ANIMALS))) {
            out.add(a);
        }
        return out;
    }
}
