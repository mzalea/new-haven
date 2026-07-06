package com.newhaven.gooddog;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;

public final class DogXp {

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
                GoodDogConfig.XP_CURVE_BASE.get(), GoodDogConfig.XP_CURVE_STEP.get(), maxLevel);

        dog.setData(ModAttachments.DOG_TRAINING, t.withProgress(r.xp(), r.level(), r.unspentPoints()));
        if (r.leveled()) {
            celebrate(dog);
        }
    }

    private static void celebrate(Wolf dog) {
        ServerLevel level = (ServerLevel) dog.level();
        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.7f, 1.6f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                dog.getX(), dog.getY() + 0.8, dog.getZ(),
                12, 0.4, 0.4, 0.4, 0.02);
    }

    private DogXp() {}
}
