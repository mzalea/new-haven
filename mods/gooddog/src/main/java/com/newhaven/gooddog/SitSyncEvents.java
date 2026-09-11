package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Intercepts the vanilla right-click sit-toggle (empty main hand on an owned tame animal)
 * for registered companions. Responsibilities:
 * <ul>
 *   <li><b>Park (stand → sit)</b>: always allowed; updates the slot's {@code active} flag to
 *       false, freeing an active-follower slot.</li>
 *   <li><b>Activate (sit → stand)</b>: cap-gated; if all active slots are full, cancels the
 *       toggle and shows a message. Otherwise toggles and sets {@code active=true}.</li>
 * </ul>
 * We cancel the vanilla interaction and drive the sit-state ourselves to keep the entity's
 * sit flag and the roster's {@code active} field in sync.
 *
 * <p>Companions not tracked in either roster pass through to vanilla handling unchanged.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class SitSyncEvents {

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack held = event.getItemStack();
        // Our item handlers (Home Marker, Pet Whistle in core) take priority — don't interfere.
        if (!held.isEmpty()) {
            return;
        }
        if (!(event.getTarget() instanceof TamableAnimal pet) || !pet.isTame()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!pet.isOwnedBy(player)) {
            return;
        }
        // Sneak right-click has different vanilla semantics; don't intercept.
        if (player.isShiftKeyDown()) {
            return;
        }

        // Check if this companion is tracked by us.
        boolean isWolf = pet instanceof Wolf;
        boolean tracked = isWolf
                ? pet.getData(ModAttachments.DOG_ID).isPresent()
                : pet.getData(ModAttachments.PET_ID).isPresent();
        if (!tracked) {
            return; // untracked tame animal — let vanilla handle
        }

        // Determine which way the toggle goes.
        boolean currentlySitting = pet.isOrderedToSit();
        boolean wouldBeActive = currentlySitting; // sitting → standing = going active

        // Take over the interaction from this point.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (wouldBeActive) {
            DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
            PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
            if (PetCapRules.atActiveCap((int) dogs.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get())) {
                player.displayClientMessage(
                        Component.translatable("gooddog.active_cap_full", GoodDogConfig.MAX_DOGS.get())
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
        }

        // Perform the toggle and sync the roster.
        pet.setOrderedToSit(!currentlySitting);
        pet.setTarget(null);
        syncSlot(player, pet, wouldBeActive);
    }

    private static void syncSlot(ServerPlayer player, TamableAnimal pet, boolean active) {
        if (pet instanceof Wolf wolf) {
            Optional<UUID> dogId = wolf.getData(ModAttachments.DOG_ID);
            dogId.ifPresent(id -> {
                DogRoster dogs = player.getData(ModAttachments.DOG_ROSTER);
                dogs.byId(id).ifPresent(slot -> {
                    DogSlot updated = active ? slot.activated() : slot.parked();
                    player.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(updated));
                });
            });
        } else {
            pet.getData(ModAttachments.PET_ID).ifPresent(id -> {
                PetRoster pets = player.getData(ModAttachments.PET_ROSTER);
                pets.byId(id).ifPresent(slot -> {
                    PetSlot updated = active ? slot.activated() : slot.parked();
                    player.setData(ModAttachments.PET_ROSTER, pets.withSlot(updated));
                });
            });
        }
    }

    private SitSyncEvents() {}
}
