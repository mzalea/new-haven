package com.newhaven.gooddog.skills;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Holds the MOVE + JUMP flags while a Good Dog system drives this dog's
 * navigation (see {@link DogWork} for why: vanilla's sit-when-ordered goal
 * auto-runs for owner-offline tamed mobs and stops navigation on every
 * restart). The goal itself does nothing — the tick systems own the actual
 * pathing; this is pure goal-arbitration so nothing else grabs the legs.
 */
public class WorkingDogGoal extends Goal implements SkillGoalManager.GoodDogGoal {

    private final Wolf dog;

    public WorkingDogGoal(Wolf dog) {
        this.dog = dog;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return DogWork.busy(dog);
    }

    @Override
    public boolean canContinueToUse() {
        return DogWork.busy(dog);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
