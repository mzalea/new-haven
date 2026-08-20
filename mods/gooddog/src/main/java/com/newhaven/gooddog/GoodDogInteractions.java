package com.newhaven.gooddog;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Hands-on interactions with your own Good Dog:
 * <ul>
 *   <li><b>Sneak + empty hand</b> → move its home to where it's standing.</li>
 *   <li><b>Shears</b> → dismiss it back to the wild, freeing a pack slot —
 *       two-step: the first shear arms a brief confirm, a second within the
 *       window commits.</li>
 * </ul>
 * Plain (non-sneak, empty-hand) right-click still does vanilla sit/stand.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class GoodDogInteractions {

    /** dog UUID → game tick the dismiss-confirm window closes. In-memory only. */
    private static final Map<UUID, Long> DISMISS_ARMED = new ConcurrentHashMap<>();
    private static final long CONFIRM_TICKS = 100; // 5 s to confirm

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getTarget() instanceof Wolf dog)
                || !dog.isTame() || !dog.isOwnedBy(player)) {
            return;
        }
        ItemStack held = event.getItemStack();
        boolean shears = held.is(Items.SHEARS);
        boolean setHome = held.isEmpty() && player.isShiftKeyDown();
        if (!shears && !setHome) {
            return;
        }
        // Claim the interaction on both sides so vanilla shear/sit never fires.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(player instanceof ServerPlayer owner)
                || dog.getData(ModAttachments.DOG_ID).isEmpty()) {
            return;
        }
        if (shears) {
            handleDismiss(owner, dog);
        } else {
            PackRoster.setHome(owner, dog);
            owner.displayClientMessage(Component.translatable("gooddog.home_set", dog.getName()), true);
        }
    }

    private static void handleDismiss(ServerPlayer owner, Wolf dog) {
        long now = dog.level().getGameTime();
        Long expires = DISMISS_ARMED.remove(dog.getUUID());
        if (expires != null && now <= expires) {
            Component name = dog.getName();
            PackRoster.dismissToWild(owner, dog);
            owner.displayClientMessage(Component.translatable("gooddog.dismissed", name), true);
        } else {
            DISMISS_ARMED.put(dog.getUUID(), now + CONFIRM_TICKS);
            owner.displayClientMessage(
                    Component.translatable("gooddog.dismiss_confirm", dog.getName()), true);
        }
    }

    private GoodDogInteractions() {}
}
