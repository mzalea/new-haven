package com.newhaven.gooddog;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Sneak + right-click your own tamed dog with an empty hand to register it as a
 * Good Dog and set its home to where it's standing. Registering marks it as
 * tracked and makes it drop a keepsake collar when it dies; the collar brings it
 * back here. Sneak-interacting an already-registered dog re-sets its home to the
 * current spot. Plain (non-sneak) right-click still does vanilla sit/stand.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogInteractions {

    @SubscribeEvent
    public static void onRegister(PlayerInteractEvent.EntityInteract event) {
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
        if (player.level().isClientSide) {
            return;
        }
        DogState s = dog.getData(ModAttachments.DOG_STATE);
        Optional<BlockPos> here = Optional.of(dog.blockPosition());
        if (s.registered()) {
            dog.setData(ModAttachments.DOG_STATE, s.withHome(here));
            player.displayClientMessage(Component.translatable(
                    "gooddog.home_set", dog.getName()), true);
        } else {
            dog.setData(ModAttachments.DOG_STATE, new DogState(true, here));
            player.displayClientMessage(Component.translatable(
                    "gooddog.registered", dog.getName()), true);
        }
    }

    private GoodDogInteractions() {}
}
