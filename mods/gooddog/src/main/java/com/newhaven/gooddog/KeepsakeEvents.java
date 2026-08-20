package com.newhaven.gooddog;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * When a registered dog dies it leaves a keepsake collar carrying its owner,
 * name, and home. The dog dies vanilla; the collar is what the owner carries to
 * the dog's home to bring it back. Plain tamed wolves die normally.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class KeepsakeEvents {

    @SubscribeEvent
    public static void onDogDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Wolf dog)
                || !(dog.level() instanceof ServerLevel level)
                || !dog.isTame()
                || !dog.getData(ModAttachments.DOG_STATE).registered()) {
            return;
        }
        ItemStack collar = Revival.keepsakeFor(dog);
        ItemEntity drop = new ItemEntity(level, dog.getX(), dog.getY() + 0.2, dog.getZ(), collar);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);

        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                SoundEvents.WOLF_WHINE, SoundSource.NEUTRAL, 0.8F, 0.8F);
        level.sendParticles(ParticleTypes.SMOKE,
                dog.getX(), dog.getY() + 0.5, dog.getZ(), 12, 0.3, 0.3, 0.3, 0.01);
    }

    private KeepsakeEvents() {}
}
