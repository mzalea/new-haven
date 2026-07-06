package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.ModAttachments;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Server-authoritative skill-unlock rules. Both the {@code /gooddog unlock}
 * debug command and (Phase 2) the training-screen spend-point payload funnel
 * through {@link #tryUnlock}, so a dog can never reach a state the rules don't
 * allow, regardless of entry point.
 */
public final class SkillTree {

    /** Outcome of an unlock attempt; only {@link #OK} mutates the dog. */
    public enum UnlockResult {
        OK,
        UNKNOWN_SKILL,
        ALREADY_OWNED,
        MISSING_PREREQ,
        NOT_ENOUGH_POINTS;

        public boolean isSuccess() {
            return this == OK;
        }
    }

    /**
     * Pure validation of a single known skill against a training snapshot.
     * Prerequisite is checked before cost so a locked branch reports the more
     * useful "missing prereq" rather than "not enough points".
     */
    public static UnlockResult check(DogTraining t, Skill skill) {
        if (t.hasSkill(skill.id())) {
            return UnlockResult.ALREADY_OWNED;
        }
        if (skill.prereq() != null && !t.hasSkill(skill.prereq())) {
            return UnlockResult.MISSING_PREREQ;
        }
        if (t.unspentPoints() < skill.cost()) {
            return UnlockResult.NOT_ENOUGH_POINTS;
        }
        return UnlockResult.OK;
    }

    /**
     * Resolve the skill id, validate, and on success spend the points, record
     * the unlock, and re-sync the dog's AI goals. Server side only — the caller
     * is responsible for having verified the actor owns this dog. Returns the
     * result so callers can phrase their own feedback.
     */
    public static UnlockResult tryUnlock(Wolf dog, ResourceLocation id) {
        Skill skill = Skills.get(id);
        if (skill == null) {
            return UnlockResult.UNKNOWN_SKILL;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        UnlockResult result = check(t, skill);
        if (result == UnlockResult.OK) {
            dog.setData(ModAttachments.DOG_TRAINING, t.withSkill(id, skill.cost()));
            SkillGoalManager.sync(dog);
        }
        return result;
    }

    /** Refund points, forget skills, and re-sync AI goals. Server side only. */
    public static void reset(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        dog.setData(ModAttachments.DOG_TRAINING, t.reset());
        SkillGoalManager.sync(dog);
    }

    private SkillTree() {}
}
