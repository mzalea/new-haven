package com.newhaven.gooddog;

import com.newhaven.gooddog.skills.SkillGoalManager;
import com.newhaven.gooddog.skills.Skills;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;

public final class DogXp {

    /**
     * Earn XP from living/working alongside the owner (§3.1). Only <b>party</b>
     * dogs learn: a plain tamed wolf isn't bonded, and a bonded dog left home
     * isn't at your side, so neither earns. The in-world XP event handlers and
     * the {@code /gooddog earn} debug command both go through this gate; the
     * unconditional {@link #addXp} is for admin/forced grants only.
     *
     * @return true if the dog was eligible and the XP was applied.
     */
    public static boolean earn(Wolf dog, int amount) {
        if (dog.level().isClientSide) {
            return false;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded() || !t.inParty()) {
            return false;
        }
        addXp(dog, amount);
        return true;
    }

    public static void addXp(Wolf dog, int amount) {
        if (amount <= 0 || dog.level().isClientSide) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        int maxLevel = GoodDogConfig.MAX_LEVEL.get();
        if (t.level() >= maxLevel) {
            return;
        }

        LevelCurve.Result r = LevelCurve.applyXp(t.xp(), t.level(), t.unspentPoints(), amount,
                GoodDogConfig.XP_CURVE_BASE.get(), GoodDogConfig.XP_CURVE_STEP.get(), maxLevel,
                Skills.fullLifeSpend());

        dog.setData(ModAttachments.DOG_TRAINING, t.withProgress(r.xp(), r.level(), r.unspentPoints()));
        if (r.leveled()) {
            celebrate(dog);
            // Composure bands are level-gated; re-sync so the right band goal-set
            // attaches the instant a dog levels, whatever path added the XP.
            SkillGoalManager.sync(dog);
        }
    }

    static void celebrate(Wolf dog) {
        ServerLevel level = (ServerLevel) dog.level();
        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7f, 1.6f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                dog.getX(), dog.getY() + 0.8, dog.getZ(),
                12, 0.4, 0.4, 0.4, 0.02);
    }

    private DogXp() {}
}
