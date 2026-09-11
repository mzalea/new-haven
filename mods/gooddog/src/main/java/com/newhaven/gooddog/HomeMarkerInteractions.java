package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * Home Marker interaction: right-click an owned companion to bind its home to the companion's
 * current position. If the companion is owned but not yet registered (e.g. tamed before the
 * mod was installed), it is adopted into the roster first. The item is consumed only on success.
 *
 * <ul>
 *   <li><b>Wolf (Good Dog)</b> — updates {@link DogSlot#home()} in {@link ModAttachments#DOG_ROSTER}.
 *       Dogs spawning home will use this position instead of the owner's bed.</li>
 *   <li><b>Cat / bird</b> — updates {@link PetSlot#home()} in {@link ModAttachments#PET_ROSTER}.
 *       Home position is stored for dimension-aware use; no automatic homecoming mechanic.</li>
 * </ul>
 *
 * Fails (no consume, no state change) if:
 * <ul>
 *   <li>the player is not the owner</li>
 *   <li>the companion is an unsupported species and is not already registered</li>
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
            // Adopt if this wolf was tamed before the mod was installed.
            if (wolf.getData(ModAttachments.DOG_ID).isEmpty()) {
                PackRoster.registerOnTame(owner, wolf);
            }
            if (!bindWolfHome(owner, wolf, home)) {
                owner.displayClientMessage(
                        Component.translatable("gooddog.home_not_tracked")
                                .withStyle(ChatFormatting.GRAY), true);
                return;
            }
        } else {
            // Adopt supported species (cat, Naturalist bird) not yet in the roster.
            if (pet.getData(ModAttachments.PET_ID).isEmpty()) {
                if (!TameEvents.isSupportedPet(pet)) {
                    owner.displayClientMessage(
                            Component.translatable("gooddog.home_not_tracked")
                                    .withStyle(ChatFormatting.GRAY), true);
                    return;
                }
                adoptPet(owner, pet);
            }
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

    /**
     * Register a non-wolf tame animal into the owner's PET_ROSTER. Mirrors
     * {@code TameEvents.handleNonWolfTame} without showing a tame message — the caller
     * provides its own feedback.
     */
    public static void adoptPet(ServerPlayer owner, TamableAnimal pet) {
        if (pet.getData(ModAttachments.PET_ID).isPresent()) {
            return; // already registered
        }
        DogRoster dogs = owner.getData(ModAttachments.DOG_ROSTER);
        PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
        boolean startActive = PetCapRules.canActivate(
                (int) dogs.countActive(), pets.countActive(), GoodDogConfig.MAX_DOGS.get());

        UUID petId = UUID.randomUUID();
        String name = pet.hasCustomName() ? pet.getCustomName().getString() : "";
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(pet.getType()).toString();
        PetSlot slot = PetSlot.fresh(petId, type, name, pet.getUUID(), startActive);
        owner.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot));
        pet.setData(ModAttachments.PET_ID, Optional.of(petId));

        if (!startActive) {
            pet.setOrderedToSit(true);
        }
    }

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
        owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(slot.get().withHome(home)));
        return true;
    }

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
        owner.setData(ModAttachments.PET_ROSTER, roster.withSlot(slot.get().withHome(home)));
        return true;
    }

    private HomeMarkerInteractions() {}
}
