package com.newhaven.followers;

import java.util.EnumSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

public final class StayNearAnchorGoal extends Goal {

    private final Follower follower;
    private final Mob mob;
    private final PathNavigation navigation;
    private int checkCooldown;

    public StayNearAnchorGoal(Follower follower) {
        this.follower = follower;
        this.mob = follower.mob();
        this.navigation = mob.getNavigation();
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (--checkCooldown > 0) {
            return false;
        }
        checkCooldown = adjustedTickDelay(20);
        return anchor().filter(a -> !follower.unableToMove())
                .map(a -> mob.blockPosition().distSqr(a) > square(FollowersConfig.STAY_RADIUS.get()))
                .orElse(false);
    }

    @Override
    public boolean canContinueToUse() {
        return !navigation.isDone() && anchor().isPresent() && !follower.unableToMove();
    }

    @Override
    public void start() {
        anchor().ifPresent(a -> navigation.moveTo(a.getX() + 0.5, a.getY(), a.getZ() + 0.5, 1.0));
    }

    @Override
    public void stop() {
        navigation.stop();
    }

    private Optional<BlockPos> anchor() {
        if (Party.walking(follower)) {
            return Optional.empty();
        }
        return follower.anchor()
                .filter(g -> g.dimension().equals(mob.level().dimension()))
                .map(GlobalPos::pos);
    }

    private static double square(int value) {
        return (double) value * value;
    }
}
