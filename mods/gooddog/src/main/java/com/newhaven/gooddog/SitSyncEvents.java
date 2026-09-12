package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Intercepts the vanilla right-click sit-toggle on an owned registered companion.
 * Responsibilities:
 * <ul>
 *   <li><b>Park (stand → sit)</b>: always allowed; updates the slot's {@code active} flag to
 *       false, freeing an active-follower slot.</li>
 *   <li><b>Activate (sit → stand)</b>: cap-gated; if the active cap is full, cancels the
 *       toggle and shows a message. Otherwise toggles and sets {@code active=true}.</li>
 * </ul>
 * We cancel the vanilla interaction and drive the sit-state ourselves to keep the entity's
 * sit flag and the roster's {@code active} field in sync.
 *
 * <p>Runs at {@link EventPriority#LOW} so the Pet Whistle (newhaven-core) and Home Marker
 * handlers fire first at NORMAL priority. If they cancel the event, this listener never fires
 * (canceled events are not delivered to LOW listeners at default receiveCanceled=false).
 *
 * <p>Feeding and utility items (lead, name tag) are passed through to vanilla handling only
 * when the pet will actually eat (health &lt; max). Wolf/Cat.mobInteract falls through to
 * the sit-toggle when health is already at max, so we must NOT pass through food in that case.
 * Companions not tracked in either roster pass through unchanged.
 *
 * <p>OFF_HAND events are canceled (suppressed) for tracked companions to prevent vanilla from
 * applying a second sit-toggle independently of the MAIN_HAND toggle we control.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class SitSyncEvents {

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof TamableAnimal pet) || !pet.isTame()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!pet.isOwnedBy(player)) {
            return;
        }

        // Check if this companion is tracked by us. Must happen before the hand check so
        // OFF_HAND suppression only fires for companions we manage.
        boolean tracked = pet instanceof Wolf
                ? pet.getData(ModAttachments.DOG_ID).isPresent()
                : pet.getData(ModAttachments.PET_ID).isPresent();
        if (!tracked) {
            return; // untracked tame animal — let vanilla handle both hands
        }

        // OFF_HAND: suppress vanilla so it cannot toggle sit independently.
        // The actual toggle happens in the MAIN_HAND branch below.
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // Pass through food only when the pet will actually eat (health < max).
        // Wolf/Cat.mobInteract falls through to the sit-toggle when the pet is at full health,
        // so we must NOT return early in that case — we handle the sit-toggle ourselves.
        ItemStack held = event.getItemStack();
        if (pet instanceof Wolf wolf && wolf.isFood(held) && wolf.getHealth() < wolf.getMaxHealth()) {
            return;
        }
        if (pet instanceof Cat cat && cat.isFood(held) && cat.getHealth() < cat.getMaxHealth()) {
            return;
        }
        if (held.is(Items.LEAD) || held.is(Items.NAME_TAG)) {
            return;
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
