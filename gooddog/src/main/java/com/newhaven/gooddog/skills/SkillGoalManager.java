package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.ModAttachments;
import java.util.List;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Re-applies a dog's skill effects — AI goals — from its training data.
 * Called on unlock/reset/retrain and from EntityJoinLevelEvent, so effects
 * survive save/load and take hold the instant a skill changes. Effects are
 * rebuilt from scratch each call (strip ours, then add what's owned), which
 * keeps this the single source of truth and idempotent.
 *
 * <p>The v0.2 proving nodes (Crop Warden goal, Thick Fur attribute modifiers)
 * are retired with the Phase 4 careers slate; this rebuild-from-data pattern
 * is what they proved out. Career-line goals attach here as the lines land.
 *
 * Goal priority note — verified against decompiled Wolf.registerGoals()
 * (NeoForge 21.1.235): 1 float + panic, 2 sit, 3 avoid llama, 4 leap,
 * 5 melee attack, 6 follow owner, 7 breed, 8 stroll, 9 beg, 10 look.
 * Career job goals sit at 7 (like Crop Warden did): combat and following
 * the owner win, so job behaviors run while idling. BreedGoal shares slot 7
 * and is registered first, so breeding takes the tie — intended.
 */
public final class SkillGoalManager {

    /** Slot for career-line job goals (see priority note above). */
    public static final int JOB_PRIORITY = 7;

    // Working-dog arbitration outranks vanilla sit (slot 2): see DogWork for
    // the owner-offline auto-sit quirk this neutralizes.
    public static final int WORK_PRIORITY = 1;

    // Composure bands attach here — far below vanilla's slots 1–10 and inert
    // (canUse=false) in Phase 3, so the level-gated framework can never fight
    // vanilla follow/sit or cause sit-flicker while behaviours are tuned.
    public static final int COMPOSURE_PRIORITY = 20;

    /** Marker for goals owned by this mod, so sync() can strip and re-add them. */
    public interface GoodDogGoal {}

    public static void sync(Wolf dog) {
        if (dog.level().isClientSide) {
            return;
        }
        List<Goal> ours = dog.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof GoodDogGoal)
                .toList();
        ours.forEach(dog.goalSelector::removeGoal);

        boolean tame = dog.isTame();
        DogTraining t = tame ? dog.getData(ModAttachments.DOG_TRAINING) : DogTraining.DEFAULT;

        // Every tame dog can be put to work; the goal is inert unless a system
        // has claimed the dog's legs (DogWork).
        if (tame) {
            dog.goalSelector.addGoal(WORK_PRIORITY, new WorkingDogGoal(dog));
        }

        // Career-line goals (Phase 4 steps 3–6) attach here from t.unlockedSkills().

        // Composure (§4): attach the cumulative band goal-set for this level. Only
        // bonded, trained dogs earn composure; a plain tamed wolf stays vanilla.
        if (tame && t.bonded()) {
            for (ComposureBand band : ComposureBand.bandsFor(t.level())) {
                dog.goalSelector.addGoal(COMPOSURE_PRIORITY, new ComposureGoal(band));
            }
        }
    }

    /** The composure bands currently attached to a dog, in ascending order. */
    public static List<ComposureBand> attachedBands(Wolf dog) {
        return dog.goalSelector.getAvailableGoals().stream()
                .map(WrappedGoal::getGoal)
                .filter(g -> g instanceof ComposureGoal)
                .map(g -> ((ComposureGoal) g).band())
                .sorted()
                .toList();
    }

    private SkillGoalManager() {}
}
