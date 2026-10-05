package com.newhaven.followers;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class PartyFollowGoal extends Goal {

    private static final double HORSE_TELEPORT_DISTANCE = 24.0;

    private final Follower follower;
    private final Mob mob;
    private final PathNavigation navigation;
    @Nullable
    private LivingEntity owner;
    private int timeToRecalcPath;
    private float oldWaterCost;

    public PartyFollowGoal(Follower follower) {
        this.follower = follower;
        this.mob = follower.mob();
        this.navigation = mob.getNavigation();
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Party.walking(follower)) {
            return false;
        }
        LivingEntity candidate = ownerEntity();
        if (candidate == null || follower.unableToMove()) {
            return false;
        }
        if (mob.distanceToSqr(candidate) < square(follower.tuning().start())) {
            return false;
        }
        owner = candidate;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (owner == null || navigation.isDone() || follower.unableToMove() || !Party.walking(follower)) {
            return false;
        }
        return mob.distanceToSqr(owner) > square(follower.tuning().stop());
    }

    @Override
    public void start() {
        timeToRecalcPath = 0;
        oldWaterCost = mob.getPathfindingMalus(PathType.WATER);
        mob.setPathfindingMalus(PathType.WATER, 0.0F);
    }

    @Override
    public void stop() {
        owner = null;
        navigation.stop();
        mob.setPathfindingMalus(PathType.WATER, oldWaterCost);
    }

    @Override
    public void tick() {
        if (owner == null) {
            return;
        }
        mob.getLookControl().setLookAt(owner, 10.0F, mob.getMaxHeadXRot());
        if (--timeToRecalcPath > 0) {
            return;
        }
        timeToRecalcPath = adjustedTickDelay(10);
        if (mob instanceof TamableAnimal tamable) {
            if (tamable.shouldTryTeleportToOwner()) {
                tamable.tryToTeleportToOwner();
            } else {
                navigation.moveTo(owner, follower.tuning().speed());
            }
            return;
        }
        if (mob.distanceToSqr(owner) > HORSE_TELEPORT_DISTANCE * HORSE_TELEPORT_DISTANCE
                && !mob.isLeashed() && !mob.isVehicle() && teleportNear(owner)) {
            return;
        }
        navigation.moveTo(owner, follower.tuning().speed());
    }

    @Nullable
    private LivingEntity ownerEntity() {
        return follower.ownerUuid()
                .map(id -> mob.level().getPlayerByUUID(id))
                .filter(p -> p.isAlive() && !p.isSpectator())
                .map(p -> (LivingEntity) p)
                .orElse(null);
    }

    private boolean teleportNear(LivingEntity target) {
        BlockPos base = target.blockPosition();
        for (int i = 0; i < 10; i++) {
            int dx = mob.getRandom().nextIntBetweenInclusive(-3, 3);
            int dz = mob.getRandom().nextIntBetweenInclusive(-3, 3);
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) {
                continue;
            }
            BlockPos pos = base.offset(dx, mob.getRandom().nextIntBetweenInclusive(-1, 1), dz);
            if (!mob.level().getBlockState(pos.below()).blocksMotion()) {
                continue;
            }
            Vec3 to = Vec3.atBottomCenterOf(pos);
            if (!mob.level().noCollision(mob, mob.getBoundingBox().move(to.subtract(mob.position())))) {
                continue;
            }
            mob.moveTo(to.x, to.y, to.z, mob.getYRot(), mob.getXRot());
            navigation.stop();
            return true;
        }
        return false;
    }

    private static double square(float value) {
        return (double) value * value;
    }
}
