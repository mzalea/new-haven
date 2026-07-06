package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogMod;
import com.newhaven.gooddog.ModAttachments;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Re-applies a dog's skill effects — AI goals and attribute modifiers — from
 * its training data. Called on unlock/reset and from EntityJoinLevelEvent, so
 * effects survive save/load and take hold the instant a skill changes. Effects
 * are rebuilt from scratch each call (strip ours, then add what's owned), which
 * keeps this the single source of truth and idempotent.
 *
 * Goal priority note — verified against decompiled Wolf.registerGoals()
 * (NeoForge 21.1.235): 1 float + panic, 2 sit, 3 avoid llama, 4 leap,
 * 5 melee attack, 6 follow owner, 7 breed, 8 stroll, 9 beg, 10 look.
 * Crop Warden sits at 7: combat and following the owner win, so the dog
 * only patrols crops while idling near the farm. BreedGoal shares slot 7
 * and is registered first, so breeding takes the tie — intended.
 *
 * Attribute modifiers are transient (not saved) precisely because sync() re-adds
 * them on every load, so they can never double-stack across save/load.
 */
public final class SkillGoalManager {

    public static final int CROP_WARDEN_PRIORITY = 7;

    // Composure bands attach here — far below vanilla's slots 1–10 and inert
    // (canUse=false) in Phase 3, so the level-gated framework can never fight
    // vanilla follow/sit or cause sit-flicker while behaviours are tuned.
    public static final int COMPOSURE_PRIORITY = 20;

    // Thick Fur (C1): +4 max health, +2 armor. Values hardcoded per DOG_MOD_SPEC
    // §4; config exposure is deferred to Phase 4.
    private static final ResourceLocation THICK_FUR_HEALTH = GoodDogMod.rl("thick_fur_health");
    private static final ResourceLocation THICK_FUR_ARMOR = GoodDogMod.rl("thick_fur_armor");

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

        if (tame && t.hasSkill(Skills.CROP_WARDEN)) {
            dog.goalSelector.addGoal(CROP_WARDEN_PRIORITY, new CropWardenGoal(dog));
        }

        boolean thickFur = tame && t.hasSkill(Skills.THICK_FUR);
        setModifier(dog, Attributes.MAX_HEALTH, THICK_FUR_HEALTH, 4.0, thickFur);
        setModifier(dog, Attributes.ARMOR, THICK_FUR_ARMOR, 2.0, thickFur);
        // Clamp current health in case a max-health bonus was just removed.
        dog.setHealth(dog.getHealth());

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

    private static void setModifier(Wolf dog, Holder<Attribute> attribute,
                                    ResourceLocation id, double amount, boolean present) {
        AttributeInstance instance = dog.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(id);
        if (present) {
            instance.addTransientModifier(
                    new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private SkillGoalManager() {}
}
