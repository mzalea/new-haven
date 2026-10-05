package com.newhaven.followers;

import java.util.Optional;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

public final class FollowerGoals {

    private static final int HORSE_FOLLOW_PRIORITY = 5;

    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Followers.owned(event.getEntity()).ifPresent(f -> {
            if (f.anchor().isEmpty()) {
                f.anchor(Optional.of(Party.here(f.mob())));
            }
            apply(f);
        });
    }

    // Swap vanilla's follow goal (keyed on sitting) for ours at the same priority; horses have none.
    public static void apply(Follower follower) {
        Mob mob = follower.mob();
        int priority = HORSE_FOLLOW_PRIORITY;
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof PartyFollowGoal) {
                return;
            }
            if (wrapped.getGoal() instanceof FollowOwnerGoal vanilla) {
                priority = wrapped.getPriority();
                mob.goalSelector.removeGoal(vanilla);
                break;
            }
        }
        mob.goalSelector.addGoal(priority, new PartyFollowGoal(follower));
        mob.goalSelector.addGoal(priority, new StayNearAnchorGoal(follower));
    }

    private FollowerGoals() {}
}
