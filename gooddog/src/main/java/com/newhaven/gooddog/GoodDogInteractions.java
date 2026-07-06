package com.newhaven.gooddog;

import com.newhaven.gooddog.network.GoodDogNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Sneak + right-click your own tamed dog with an empty hand to open its
 * training screen. Plain right-click still does vanilla sit/stand — we only
 * intercept the sneaking, empty-handed case.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogInteractions {

    @SubscribeEvent
    public static void onOpenTraining(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !player.isShiftKeyDown()
                || !event.getItemStack().isEmpty()
                || !(event.getTarget() instanceof Wolf dog)
                || !dog.isTame() || !dog.isOwnedBy(player)) {
            return;
        }
        // Claim the interaction on both sides so vanilla sit never fires.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, GoodDogNetwork.snapshot(dog));
        }
    }

    private GoodDogInteractions() {}
}
