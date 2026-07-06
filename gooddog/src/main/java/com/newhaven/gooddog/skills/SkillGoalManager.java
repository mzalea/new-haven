package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.ModAttachments;
import java.util.List;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Applies/removes skill AI goals on a wolf so they survive save/load
 * (called from EntityJoinLevelEvent) and take effect on unlock.
 *
 * Priority note — verified against decompiled Wolf.registerGoals()
 * (NeoForge 21.1.235): 1 float + panic, 2 sit, 3 avoid llama, 4 leap,
 * 5 melee attack, 6 follow owner, 7 breed, 8 stroll, 9 beg, 10 look.
 * Crop Warden sits at 7: combat and following the owner win, so the dog
 * only patrols crops while idling near the farm. BreedGoal shares slot 7
 * and is registered first, so breeding takes the tie — intended.
 */
public final class SkillGoalManager {

    public static final int CROP_WARDEN_PRIORITY = 7;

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

        if (!dog.isTame()) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (t.hasSkill(Skills.CROP_WARDEN)) {
            dog.goalSelector.addGoal(CROP_WARDEN_PRIORITY, new CropWardenGoal(dog));
        }
    }

    private SkillGoalManager() {}
}
