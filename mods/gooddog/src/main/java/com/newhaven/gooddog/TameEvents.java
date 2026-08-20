package com.newhaven.gooddog;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;

/**
 * Every wolf a player tames auto-joins their pack as a tracked Good Dog — up to
 * the cap. Taming an over-cap wolf is refused: the tame is canceled so the wolf
 * stays wild, and the player is told their pack is full. Registration/cap logic
 * lives in {@link PackRoster}; this is just the vanilla-taming hook.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class TameEvents {

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (!(event.getAnimal() instanceof Wolf dog)
                || !(event.getTamer() instanceof ServerPlayer owner)) {
            return;
        }
        switch (PackRoster.registerOnTame(owner, dog)) {
            case REGISTERED -> owner.displayClientMessage(Component.translatable(
                    "gooddog.joined", dog.getName(),
                    owner.getData(ModAttachments.DOG_ROSTER).count(),
                    GoodDogConfig.MAX_DOGS.get()), true);
            case PACK_FULL -> {
                event.setCanceled(true); // wolf stays wild
                owner.displayClientMessage(Component.translatable(
                        "gooddog.pack_full", GoodDogConfig.MAX_DOGS.get()), true);
            }
            default -> { }
        }
    }

    private TameEvents() {}
}
