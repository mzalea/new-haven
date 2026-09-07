package com.newhaven.gooddog;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * A drop-in replacement for vanilla {@code FollowOwnerGoal} that leads the aim
 * toward where the owner is heading instead of re-pathing to where the owner
 * already is. Flags, water-cost handling, movement checks, and the teleport
 * fallback match the vanilla goal. Only the navigation target changes.
 *
 * <p>Owner velocity is sampled as the owner's displacement between path recalcs
 * (rather than {@code getDeltaMovement()}, which is unreliable for a
 * server-authoritative player), so it needs no client input and no attachment.
 */
public final class AnticipatingFollowOwnerGoal extends Goal {

    private final TamableAnimal tamable;
    @Nullable
    private LivingEntity owner;
    private final double speedModifier;
    private final PathNavigation navigation;
    private int timeToRecalcPath;
    private final float stopDistance;
    private final float startDistance;
    private final FollowOwnerGoal replacedGoal;
    private float oldWaterCost;

    /** Owner position and game-time at the previous recalc, for the velocity estimate. */
    @Nullable
    private Vec3 lastOwnerPos;
    private long lastRecalcTime;

    public AnticipatingFollowOwnerGoal(TamableAnimal tamable, double speedModifier,
                                       float startDistance, float stopDistance,
                                       FollowOwnerGoal replacedGoal) {
        this.tamable = tamable;
        this.speedModifier = speedModifier;
        this.navigation = tamable.getNavigation();
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        this.replacedGoal = replacedGoal;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        if (!(this.navigation instanceof GroundPathNavigation)
                && !(this.navigation instanceof FlyingPathNavigation)) {
            throw new IllegalArgumentException("Unsupported mob type for AnticipatingFollowOwnerGoal");
        }
    }

    FollowOwnerGoal replacedGoal() {
        return this.replacedGoal;
    }

    @Override
    public boolean canUse() {
        LivingEntity candidate = this.tamable.getOwner();
        if (candidate == null || this.tamable.unableToMoveToOwner()
                || this.tamable.distanceToSqr(candidate) < (double) (this.startDistance * this.startDistance)) {
            return false;
        }
        this.owner = candidate;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.navigation.isDone() || this.tamable.unableToMoveToOwner()) {
            return false;
        }
        return this.tamable.distanceToSqr(this.owner) > (double) (this.stopDistance * this.stopDistance);
    }

    @Override
    public void start() {
        this.timeToRecalcPath = 0;
        this.oldWaterCost = this.tamable.getPathfindingMalus(PathType.WATER);
        this.tamable.setPathfindingMalus(PathType.WATER, 0.0F);
        this.lastOwnerPos = null; // re-seed the velocity estimate on each follow
    }

    @Override
    public void stop() {
        this.owner = null;
        this.navigation.stop();
        this.tamable.setPathfindingMalus(PathType.WATER, this.oldWaterCost);
    }

    @Override
    public void tick() {
        boolean teleport = this.tamable.shouldTryTeleportToOwner();
        if (!teleport) {
            this.tamable.getLookControl().setLookAt(this.owner, 10.0F, (float) this.tamable.getMaxHeadXRot());
        }
        if (--this.timeToRecalcPath > 0) {
            return;
        }
        this.timeToRecalcPath = this.adjustedTickDelay(10);
        if (teleport) {
            this.tamable.tryToTeleportToOwner(); // vanilla-safe fallback, unchanged
            this.lastOwnerPos = null;            // don't count the jump as owner motion
            return;
        }
        Vec3 pos = this.owner.position();
        long now = this.tamable.level().getGameTime();
        double velX = 0.0;
        double velZ = 0.0;
        if (this.lastOwnerPos != null && now > this.lastRecalcTime) {
            double dt = now - this.lastRecalcTime;
            velX = (pos.x - this.lastOwnerPos.x) / dt;
            velZ = (pos.z - this.lastOwnerPos.z) / dt;
        }
        this.lastOwnerPos = pos;
        this.lastRecalcTime = now;

        FollowPathing.Aim aim = FollowPathing.aim(
                this.tamable.getX(), this.tamable.getY(), this.tamable.getZ(),
                pos.x, pos.y, pos.z, velX, velZ,
                new FollowPathing.Tuning(GoodDogConfig.LOOKAHEAD_TICKS.get(),
                        this.stopDistance, GoodDogConfig.MAX_PREDICT.get()));
        if (aim.move()) {
            if (!this.navigation.moveTo(aim.x(), aim.y(), aim.z(), this.speedModifier)) {
                this.navigation.moveTo(this.owner, this.speedModifier);
            }
        } else {
            this.navigation.stop();
        }
    }
}
