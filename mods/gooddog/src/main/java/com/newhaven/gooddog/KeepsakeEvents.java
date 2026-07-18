package com.newhaven.gooddog;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * When a bonded dog is downed (§3.3) it leaves a keepsake collar carrying its
 * banked identity, and its courier saddlebag (§5 C2) spills beside it — the
 * dog itself dies vanilla; nothing is deleted, the investment rides home on
 * the collar and the cargo waits on the ground.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class KeepsakeEvents {

    @SubscribeEvent
    public static void onDogDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Wolf dog)
                || !(dog.level() instanceof ServerLevel level)
                || !dog.isTame()) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded()) {
            return;
        }
        ItemStack collar = Revival.keepsakeFor(dog);
        ItemEntity drop = new ItemEntity(level, dog.getX(), dog.getY() + 0.2, dog.getZ(), collar);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        com.newhaven.gooddog.trail.Saddlebag.spill(dog, level);

        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                SoundEvents.WOLF_WHINE, SoundSource.NEUTRAL, 0.8F, 0.8F);
        level.sendParticles(ParticleTypes.SMOKE,
                dog.getX(), dog.getY() + 0.5, dog.getZ(), 12, 0.3, 0.3, 0.3, 0.01);
    }

    private KeepsakeEvents() {}
}
