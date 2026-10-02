package com.newhaven.followers;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Gives a registered follower its mode-aware goals: the vanilla follow goal (or
 * Naturalist's subclass of it) is swapped for {@link PartyFollowGoal} at the same
 * priority, and {@link StayNearAnchorGoal} is added beside it. Horses, which have
 * no follow goal, get both at priority 5 (above their stroll, below tempting).
 * Idempotent: runs on every join of a linked entity, on registration, on mode
 * change and on homecoming. {@link #restore} undoes it on dismissal.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class FollowerGoals {

    private static final int HORSE_FOLLOW_PRIORITY = 5;

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        LegacyGoodDog.migrate(event.getEntity());
        Followers.linked(event.getEntity()).ifPresent(FollowerGoals::apply);
    }

    public static void apply(Follower follower) {
        Mob mob = follower.mob();
        WrappedGoal vanilla = null;
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof PartyFollowGoal) {
                return; // already ours
            }
            if (wrapped.getGoal() instanceof FollowOwnerGoal && vanilla == null) {
                vanilla = wrapped;
            }
        }
        int priority = HORSE_FOLLOW_PRIORITY;
        FollowOwnerGoal replaced = null;
        if (vanilla != null) {
            priority = vanilla.getPriority();
            replaced = (FollowOwnerGoal) vanilla.getGoal();
            mob.goalSelector.removeGoal(replaced);
        }
        mob.goalSelector.addGoal(priority, new PartyFollowGoal(follower, replaced));
        mob.goalSelector.addGoal(priority, new StayNearAnchorGoal(follower));
    }

    /** Put the vanilla follow goal back and drop ours. */
    public static void restore(Follower follower) {
        Mob mob = follower.mob();
        WrappedGoal party = null;
        WrappedGoal stay = null;
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof PartyFollowGoal) {
                party = wrapped;
            } else if (wrapped.getGoal() instanceof StayNearAnchorGoal) {
                stay = wrapped;
            }
        }
        if (stay != null) {
            mob.goalSelector.removeGoal(stay.getGoal());
        }
        if (party != null) {
            FollowOwnerGoal replaced = ((PartyFollowGoal) party.getGoal()).replacedGoal();
            int priority = party.getPriority();
            mob.goalSelector.removeGoal(party.getGoal());
            if (replaced != null) {
                mob.goalSelector.addGoal(priority, replaced);
            }
        }
    }

    private FollowerGoals() {}
}
