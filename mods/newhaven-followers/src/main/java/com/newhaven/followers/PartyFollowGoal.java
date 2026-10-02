package com.newhaven.followers;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Walks with the owner while the follower is in {@code PARTY} mode. One goal for
 * every species: it replaces vanilla's {@link FollowOwnerGoal} (which keys on the
 * sitting flag) and gives horses, which have no follow goal, the same walk. The
 * flags, water handling and distances match vanilla; only the gate changes.
 * Tamables fall back on vanilla's teleport; a horse is teleported only when far
 * behind and never while ridden or leashed.
 */
public final class PartyFollowGoal extends Goal {

    private static final double HORSE_TELEPORT_DISTANCE = 24.0;

    private final Follower follower;
    private final Mob mob;
    private final PathNavigation navigation;
    @Nullable
    private final FollowOwnerGoal replaced;
    @Nullable
    private LivingEntity owner;
    private int timeToRecalcPath;
    private float oldWaterCost;

    public PartyFollowGoal(Follower follower, @Nullable FollowOwnerGoal replaced) {
        this.follower = follower;
        this.mob = follower.mob();
        this.navigation = mob.getNavigation();
        this.replaced = replaced;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /** The vanilla goal this one stands in for, so dismissal can put it back. */
    @Nullable
    public FollowOwnerGoal replacedGoal() {
        return replaced;
    }

    @Override
    public boolean canUse() {
        if (follower.link().map(FollowerLink::mode).orElse(FollowerMode.STAY) != FollowerMode.PARTY) {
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
        if (owner == null || navigation.isDone() || follower.unableToMove()) {
            return false;
        }
        if (follower.link().map(FollowerLink::mode).orElse(FollowerMode.STAY) != FollowerMode.PARTY) {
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
                && !mob.isLeashed() && !mob.isVehicle()) {
            if (teleportNear(owner)) {
                return;
            }
        }
        navigation.moveTo(owner, follower.tuning().speed());
    }

    /** The owner, if online in this level and someone the follower can walk to. */
    @Nullable
    private LivingEntity ownerEntity() {
        return follower.ownerUuid()
                .map(id -> mob.level().getPlayerByUUID(id))
                .filter(p -> p.isAlive() && !p.isSpectator())
                .map(p -> (LivingEntity) p)
                .orElse(null);
    }

    /** A short version of vanilla's teleport: a random free spot on solid ground near the owner. */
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

    /** True if this owner is the given player. */
    boolean isOwner(Player player) {
        return follower.isOwnedBy(player);
    }
}
