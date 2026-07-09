package com.newhaven.gooddog.skills;

import com.newhaven.gooddog.DogTraining;
import com.newhaven.gooddog.GoodDogConfig;
import com.newhaven.gooddog.ModAttachments;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;

/**
 * Server-authoritative careers-slate rules (§5). Both the {@code /gooddog
 * unlock} debug command and the training-screen spend-point payload funnel
 * through {@link #tryUnlock}, so a dog can never reach a state the rules
 * don't allow, regardless of entry point.
 *
 * <p>Career rule: the three 1pt commands are cross-line, but a line's 2pt job
 * and 4pt ★story lock to the dog's career, declared automatically at the
 * first 2pt buy — one career per dog. Retraining ({@link #retrain}) is the
 * only way out: it refunds career points only; commands persist.
 */
public final class SkillTree {

    /** Outcome of an unlock attempt; only {@link #OK} mutates the dog. */
    public enum UnlockResult {
        OK,
        UNKNOWN_SKILL,
        ALREADY_OWNED,
        MISSING_PREREQ,
        CAREER_LOCKED,
        NOT_ENOUGH_POINTS;

        public boolean isSuccess() {
            return this == OK;
        }
    }

    /**
     * Pure validation of a single known skill against a training snapshot.
     * Prerequisite is checked before the career lock, and both before cost,
     * so a locked branch reports the most useful refusal first.
     */
    public static UnlockResult check(DogTraining t, Skill skill) {
        if (t.hasSkill(skill.id())) {
            return UnlockResult.ALREADY_OWNED;
        }
        if (skill.prereq() != null && !t.hasSkill(skill.prereq())) {
            return UnlockResult.MISSING_PREREQ;
        }
        if (skill.tier().careerLocked()
                && t.career().isPresent() && t.career().get() != skill.line()) {
            return UnlockResult.CAREER_LOCKED;
        }
        if (t.unspentPoints() < skill.cost()) {
            return UnlockResult.NOT_ENOUGH_POINTS;
        }
        return UnlockResult.OK;
    }

    /**
     * Resolve the skill id, validate, and on success spend the points, record
     * the unlock — declaring the career if this is the dog's first
     * career-locked buy — and re-sync the dog's AI goals. Server side only —
     * the caller is responsible for having verified the actor owns this dog.
     * Returns the result so callers can phrase their own feedback.
     */
    public static UnlockResult tryUnlock(Wolf dog, ResourceLocation id) {
        Skill skill = Skills.get(id);
        if (skill == null) {
            return UnlockResult.UNKNOWN_SKILL;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        UnlockResult result = check(t, skill);
        if (result == UnlockResult.OK) {
            DogTraining updated = t.withSkill(id, skill.cost());
            if (skill.tier().careerLocked() && t.career().isEmpty()) {
                updated = updated.withCareer(Optional.of(skill.line()));
            }
            dog.setData(ModAttachments.DOG_TRAINING, updated);
            SkillGoalManager.sync(dog);
        }
        return result;
    }

    /**
     * Debug god-lever behind {@code /gooddog reset}: refund every point the
     * level curve has granted, forget all skills and the career, and re-sync
     * AI goals. Server side only. Players use {@link #retrain} instead.
     */
    public static void reset(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        dog.setData(ModAttachments.DOG_TRAINING, t.reset(GoodDogConfig.pointsForLevel(t.level())));
        SkillGoalManager.sync(dog);
    }

    /**
     * Career-only retraining (§5): forget the career and its 2pt/4pt nodes,
     * refunding exactly their cost; learned cross-line commands persist.
     * Returns the old career (for the collar-tag keepsake), or empty if the
     * dog had none to retrain. Server side only.
     */
    public static Optional<Skill.Line> retrain(Wolf dog) {
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        Optional<Skill.Line> old = t.career();
        if (old.isEmpty()) {
            return Optional.empty();
        }
        Set<ResourceLocation> kept = new HashSet<>();
        int refund = 0;
        for (ResourceLocation id : t.unlockedSkills()) {
            Skill skill = Skills.get(id);
            if (skill != null && skill.tier().careerLocked() && skill.line() == old.get()) {
                refund += skill.cost();
            } else {
                kept.add(id);
            }
        }
        DogTraining updated = t.withSkillsAndPoints(kept, t.unspentPoints() + refund)
                .withCareer(Optional.empty())
                .withRetrainRequestedDay(DogTraining.NO_RETRAIN);
        dog.setData(ModAttachments.DOG_TRAINING, updated);
        SkillGoalManager.sync(dog);
        return old;
    }

    private SkillTree() {}
}
