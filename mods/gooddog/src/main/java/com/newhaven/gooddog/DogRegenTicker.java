package com.newhaven.gooddog;

import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Applies {@link DogRegen} to bonded dogs. Every {@code regenIntervalTicks} a
 * wounded bonded dog heals by an amount scaled to its care state, so neglect
 * makes a dog frail (heals slowly / not at all) without ever docking its stats.
 * Plain tamed wolves keep vanilla behaviour.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class DogRegenTicker {

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide) {
            return;
        }
        int interval = GoodDogConfig.REGEN_INTERVAL_TICKS.get();
        if (dog.tickCount % interval != 0) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded() || dog.getHealth() >= dog.getMaxHealth()) {
            return;
        }
        // lastFedTime 0 means never fed — without this a young world (game time
        // still inside the fed window) treats every never-fed dog as just-fed.
        long ticksSinceFed = t.lastFedTime() <= 0
                ? -1 : dog.level().getGameTime() - t.lastFedTime();
        double heal = DogRegen.healPerInterval(
                t.bond(), GoodDogConfig.BOND_MAX.get(),
                ticksSinceFed, GoodDogConfig.REGEN_FED_WINDOW_TICKS.get(),
                GoodDogConfig.REGEN_MAX_HEAL.get());
        if (heal > 0.0) {
            dog.heal((float) heal);
        }
    }

    private DogRegenTicker() {}
}
