package com.newhaven.sleepatdusk;

import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Monster;

/**
 * Maps live entities to {@link MobKind}s and applies/removes the {@link SettleGoal}. This is the
 * only place that touches Minecraft entity types; the decision of <em>whether</em> a kind settles
 * lives in the pure {@link SleepSettings}.
 */
public final class SleepMobs {

    /** Priority slot for the settle goal — below panic (1) so a scared animal still flees. */
    public static final int SETTLE_PRIORITY = 4;

    private SleepMobs() {}

    /**
     * The {@link MobKind} this entity is, if it is one this mod can ever settle. Hostiles
     * ({@link Monster} and subclasses) always return empty, so they can never be settled regardless
     * of config. Naturalist deer/ducks resolve through the {@link NaturalistSoftDep} class check.
     */
    public static Optional<MobKind> kindOf(Entity entity) {
        if (entity instanceof Monster) {
            return Optional.empty();
        }
        if (entity instanceof Cow) {
            return Optional.of(MobKind.COW);
        }
        if (entity instanceof Pig) {
            return Optional.of(MobKind.PIG);
        }
        if (entity instanceof Sheep) {
            return Optional.of(MobKind.SHEEP);
        }
        if (entity instanceof Chicken) {
            return Optional.of(MobKind.CHICKEN);
        }
        if (NaturalistSoftDep.isDeer(entity)) {
            return Optional.of(MobKind.DEER);
        }
        if (NaturalistSoftDep.isDuck(entity)) {
            return Optional.of(MobKind.DUCK);
        }
        return Optional.empty();
    }

    /** Should this entity settle right now: a covered kind whose config flag is on. */
    public static boolean isCovered(Entity entity, SleepSettings settings) {
        return kindOf(entity).map(settings::settles).orElse(false);
    }

    /** Add a settle goal if the mob is not already settled. Returns true if it newly settled. */
    public static boolean settle(PathfinderMob mob) {
        if (findGoal(mob) != null) {
            return false;
        }
        mob.goalSelector.addGoal(SETTLE_PRIORITY, new SettleGoal(mob));
        return true;
    }

    /** Remove the settle goal if present. Returns true if the mob was settled. */
    public static boolean wake(Mob mob) {
        SettleGoal goal = findGoal(mob);
        if (goal == null) {
            return false;
        }
        mob.goalSelector.removeGoal(goal);
        return true;
    }

    /** Is this mob currently running the settle goal? */
    public static boolean isSettled(Mob mob) {
        return findGoal(mob) != null;
    }

    private static SettleGoal findGoal(Mob mob) {
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof SettleGoal settle) {
                return settle;
            }
        }
        return null;
    }
}
