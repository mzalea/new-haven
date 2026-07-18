package com.newhaven.gooddog;

import com.newhaven.gooddog.CareMath.Source;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * The companion-time floor (§3.1, source 3): a slow trickle into a party dog's
 * time bucket for adventuring at your side, granted only while the owner is
 * actually present (a logged-in player), never on wall-clock, so an AFK/absent
 * owner earns the dog nothing. Movement-level "active play" gating is a Phase 5
 * refinement; owner-online is the Phase 3 proxy.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class TimeTicker {

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Wolf dog) || dog.level().isClientSide) {
            return;
        }
        int interval = GoodDogConfig.TIME_TICK_INTERVAL.get();
        if (dog.tickCount % interval != 0) {
            return;
        }
        DogTraining t = dog.getData(ModAttachments.DOG_TRAINING);
        if (!t.bonded() || !t.inParty()) {
            return;
        }
        // Active-play proxy: the owner must be a logged-in player.
        if (!(dog.getOwner() instanceof ServerPlayer)) {
            return;
        }
        DogCare.earn(dog, Source.TIME, GoodDogConfig.TIME_TICK_XP.get());
    }

    private TimeTicker() {}
}
