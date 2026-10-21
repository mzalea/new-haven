package com.newhaven.core;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local water-safe retreat. Hunting stays suppressed even when a trapped thrasher has no path. */
public final class ThrasherDolphinFleeGoal extends Goal {
    private final Mob mob;
    private Dolphin threat;
    private List<Dolphin> threats = List.of();
    private int nextScan = Integer.MIN_VALUE;
    private int nextPath;

    public ThrasherDolphinFleeGoal(Mob mob) {
        this.mob = mob;
        // Thrash is LOOK-only; MOVE alone cannot interrupt it or sonar acquisition.
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
    }

    /** Critical attack boundaries force a fresh scan; normal AI scans at most once per five ticks. */
    public boolean isRepelled(boolean immediate) {
        if (!NewHavenCoreConfig.THRASHER_DOLPHIN_ENABLED.get()) {
            threat = null;
            threats = List.of();
            return false;
        }
        double radius = NewHavenCoreConfig.THRASHER_DOLPHIN_RADIUS.get();
        double exit = Math.max(radius, NewHavenCoreConfig.THRASHER_DOLPHIN_EXIT_RADIUS.get());
        if (threat != null && (!validDolphin(threat) || mob.distanceToSqr(threat) > exit * exit)) {
            threat = null;
        }
        if (immediate || mob.tickCount >= nextScan) {
            nextScan = mob.tickCount + 5;
            List<Dolphin> found = new ArrayList<>(mob.level().getEntitiesOfClass(Dolphin.class,
                    AABB.ofSize(mob.position(), radius * 2, radius * 2, radius * 2),
                    d -> validDolphin(d) && mob.distanceToSqr(d) <= radius * radius));
            if (threat != null && !found.contains(threat)) found.add(threat);
            threat = found.stream().min(java.util.Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
            threats = found;
        }
        return threat != null;
    }

    private boolean validDolphin(Dolphin dolphin) {
        return dolphin.isAlive() && !dolphin.isRemoved() && dolphin.isInWater()
                && dolphin.level() == mob.level();
    }

    @Override
    public boolean canUse() { return isRepelled(false); }

    @Override
    public boolean canContinueToUse() { return isRepelled(false); }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        mob.getNavigation().stop();
        // GoalSelector has stopped conflicting goals first. Detection search's stop() can write
        // a detection point, so clear it after that cleanup rather than only at target acquisition.
        ThrasherDolphinEvents.clearHunt(mob);
        nextPath = mob.tickCount;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        threat = null;
        threats = List.of();
        nextScan = Integer.MIN_VALUE;
    }

    @Override
    public void tick() {
        if (!isRepelled(false)) return;
        ThrasherDolphinEvents.clearHunt(mob);
        if (mob.tickCount < nextPath) return;
        nextPath = mob.tickCount + 10;
        Path path = escapePath();
        if (path != null) {
            double speed = mob.distanceToSqr(threat) < 36
                    ? NewHavenCoreConfig.THRASHER_DOLPHIN_PANIC_SPEED.get()
                    : NewHavenCoreConfig.THRASHER_DOLPHIN_SPEED.get();
            mob.getNavigation().moveTo(path, speed);
        }
    }

    private double separation(Vec3 position) {
        return threats.stream().filter(this::validDolphin)
                .mapToDouble(d -> d.position().distanceToSqr(position)).min().orElse(0);
    }

    private Path escapePath() {
        Vec3 away = mob.position().subtract(threat.position());
        double heading = Math.atan2(away.z, away.x);
        if (away.horizontalDistanceSqr() < 0.01) heading = mob.getRandom().nextDouble() * Math.PI * 2;
        double best = separation(mob.position());
        Path selected = null;
        // A bounded away-facing cone: no unbounded random search or chunk loading.
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = heading + (mob.getRandom().nextDouble() - 0.5) * Math.PI * 2 / 3;
            double distance = 6 + mob.getRandom().nextDouble() * 6;
            Vec3 endpoint = mob.position().add(Math.cos(angle) * distance,
                    mob.getRandom().nextInt(9) - 4, Math.sin(angle) * distance);
            double score = separation(endpoint);
            if (score <= best || !waterClearance(endpoint)) continue;
            Path path = mob.getNavigation().createPath(BlockPos.containing(endpoint), 0);
            if (path == null || path.getNodeCount() < 2) continue;
            // Large swimming mobs often exhaust the search budget before reaching the sampled
            // block. A submerged partial path is useful only if its actual end increases separation.
            score = separation(path.getEntityPosAtNode(mob, path.getNodeCount() - 1));
            if (score <= best) continue;
            boolean submerged = true;
            for (int i = 0; i < path.getNodeCount(); i++) {
                if (!waterClearance(path.getEntityPosAtNode(mob, i))) {
                    submerged = false;
                    break;
                }
            }
            if (submerged) {
                best = score;
                selected = path;
            }
        }
        return selected;
    }

    private boolean waterClearance(Vec3 position) {
        BlockPos bottom = BlockPos.containing(position);
        BlockPos top = BlockPos.containing(position.add(0, mob.getBbHeight() - 0.01, 0));
        return mob.level().hasChunkAt(bottom) && mob.level().hasChunkAt(top)
                && mob.level().getFluidState(bottom).is(FluidTags.WATER)
                && mob.level().getFluidState(top).is(FluidTags.WATER)
                && mob.level().noCollision(mob, mob.getBoundingBox().move(position.subtract(mob.position())));
    }
}
