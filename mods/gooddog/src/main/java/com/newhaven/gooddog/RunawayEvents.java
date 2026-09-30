package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * A registered Good Dog never dies — when it takes fatal damage it runs away
 * instead: the death is canceled, the wolf's full entity data is saved, the
 * entity is removed (no body, no drop), and its slot flips to AWAY. It trots home the next morning ({@link Homecoming}).
 * If the owner is offline, the runaway is queued in {@link PackPending} and
 * folded in on their next login. Plain tamed wolves die normally.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class RunawayEvents {

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Wolf dog)
                || !(dog.level() instanceof ServerLevel level)) {
            return;
        }
        Optional<UUID> dogId = dog.getData(ModAttachments.DOG_ID);
        if (dogId.isEmpty()) {
            return;
        }
        // It's a Good Dog: it runs off, it doesn't die.
        event.setCanceled(true);
        long returnDay = PackRules.returnDayFor(level.getDayTime());
        Component name = DogNames.of(dog);
        if (dog.getOwner() instanceof ServerPlayer owner) {
            PackRoster.markAway(owner, dog, returnDay);
            // Name the bed rule once, here — and nudge them to make one if they have none.
            String key = owner.getRespawnPosition() != null
                    ? "gooddog.ran_away" : "gooddog.ran_away_no_bed";
            owner.displayClientMessage(Component.translatable(key, name)
                    .withStyle(ChatFormatting.GOLD), false);
        } else {
            PackPending.get(level.getServer()).enqueue(dog.getOwnerUUID(), dogId.get(), returnDay, PackRoster.snapshot(dog));
        }
        level.playSound(null, dog.getX(), dog.getY(), dog.getZ(),
                SoundEvents.WOLF_WHINE, SoundSource.NEUTRAL, 0.8F, 1.2F);
        level.sendParticles(ParticleTypes.POOF,
                dog.getX(), dog.getY() + 0.4, dog.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
        dog.discard();
    }

    private RunawayEvents() {}
}
