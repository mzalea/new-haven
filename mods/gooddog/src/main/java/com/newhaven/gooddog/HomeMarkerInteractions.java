package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Home Marker interaction: right-click an owned registered companion to bind its home
 * to the companion's current position. The item is consumed only on success.
 *
 * <ul>
 *   <li><b>Wolf (Good Dog)</b> — updates the {@link DogSlot#home()} in the owner's
 *       {@link ModAttachments#DOG_ROSTER}. Overrides the default bed-position homecoming.</li>
 *   <li><b>Cat / bird</b> — updates the {@link PetSlot#home()} in the owner's
 *       {@link ModAttachments#PET_ROSTER}.</li>
 * </ul>
 *
 * Fails silently (no consume, no state change) if:
 * <ul>
 *   <li>the target is not a registered companion</li>
 *   <li>the player is not the owner</li>
 *   <li>the companion is not tracked in any roster</li>
 * </ul>
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class HomeMarkerInteractions {

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND
                || !event.getItemStack().is(ModItems.HOME_MARKER.get())
                || !(event.getTarget() instanceof TamableAnimal pet)
                || !pet.isTame()
                || !(event.getEntity() instanceof ServerPlayer owner)) {
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!pet.isOwnedBy(owner)) {
            owner.displayClientMessage(
                    Component.translatable("gooddog.not_yours").withStyle(ChatFormatting.RED), true);
            return;
        }

        GlobalPos home = GlobalPos.of(pet.level().dimension(), pet.blockPosition());

        if (pet instanceof Wolf wolf) {
            if (!bindWolfHome(owner, wolf, home)) {
                owner.displayClientMessage(
                        Component.translatable("gooddog.home_not_tracked")
                                .withStyle(ChatFormatting.GRAY), true);
                return;
            }
        } else {
            if (!bindPetHome(owner, pet, home)) {
                owner.displayClientMessage(
                        Component.translatable("gooddog.home_not_tracked")
                                .withStyle(ChatFormatting.GRAY), true);
                return;
            }
        }

        // Success: consume one item.
        event.getItemStack().shrink(1);
        owner.displayClientMessage(
                Component.translatable("gooddog.home_set",
                        home.pos().getX(), home.pos().getY(), home.pos().getZ())
                        .withStyle(ChatFormatting.GREEN), true);
    }

    /** Returns true if the wolf was found in the roster and updated. */
    private static boolean bindWolfHome(ServerPlayer owner, Wolf wolf, GlobalPos home) {
        Optional<UUID> dogId = wolf.getData(ModAttachments.DOG_ID);
        if (dogId.isEmpty()) {
            return false;
        }
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        Optional<DogSlot> slot = roster.byId(dogId.get());
        if (slot.isEmpty()) {
            return false;
        }
        owner.setData(ModAttachments.DOG_ROSTER,
                roster.withSlot(slot.get().withHome(home)));
        return true;
    }

    /** Returns true if the pet was found in PET_ROSTER and updated. */
    private static boolean bindPetHome(ServerPlayer owner, TamableAnimal pet, GlobalPos home) {
        Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
        if (petId.isEmpty()) {
            return false;
        }
        PetRoster roster = owner.getData(ModAttachments.PET_ROSTER);
        Optional<PetSlot> slot = roster.byId(petId.get());
        if (slot.isEmpty()) {
            return false;
        }
        owner.setData(ModAttachments.PET_ROSTER,
                roster.withSlot(slot.get().withHome(home)));
        return true;
    }

    private HomeMarkerInteractions() {}
}
