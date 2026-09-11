package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;

/**
 * Intercepts taming for wolves, naturalist:birds, and vanilla cats, registering them
 * into the owner's roster. There is no cap on how many companions a player may tame;
 * the active-follower cap ({@link GoodDogConfig#MAX_DOGS}) only limits how many follow
 * at once. A companion tamed while the cap is full starts parked (sitting) and does
 * not count until the player unsits it.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class TameEvents {

    static final ResourceLocation NATURALIST_BIRD =
            ResourceLocation.fromNamespaceAndPath("naturalist", "bird");

    @SubscribeEvent
    public static void onTame(AnimalTameEvent event) {
        if (!(event.getTamer() instanceof ServerPlayer owner)) {
            return;
        }
        if (event.getAnimal() instanceof Wolf dog) {
            handleWolfTame(owner, dog);
        } else if (isSupportedPet(event.getAnimal())) {
            handleNonWolfTame(owner, (TamableAnimal) event.getAnimal());
        }
        // Other TamableAnimals (parrots, mod animals) are not tracked.
    }

    private static void handleWolfTame(ServerPlayer owner, Wolf dog) {
        switch (PackRoster.registerOnTame(owner, dog)) {
            case REGISTERED -> owner.displayClientMessage(Component.translatable(
                    "gooddog.joined", DogNames.of(dog),
                    activeCount(owner), GoodDogConfig.MAX_DOGS.get())
                    .withStyle(ChatFormatting.GREEN), true);
            case REGISTERED_PARKED -> owner.displayClientMessage(Component.translatable(
                    "gooddog.joined_parked", DogNames.of(dog), GoodDogConfig.MAX_DOGS.get())
                    .withStyle(ChatFormatting.YELLOW), true);
            default -> { }
        }
    }

    private static void handleNonWolfTame(ServerPlayer owner, TamableAnimal pet) {
        if (pet.getData(ModAttachments.PET_ID).isPresent()) {
            return; // already registered (shouldn't happen on a fresh tame)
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

        if (startActive) {
            owner.displayClientMessage(Component.translatable(
                    "gooddog.pet_joined", petLabel(pet),
                    PetCapRules.activeCount((int) dogs.countActive(), pets.countActive() + 1),
                    GoodDogConfig.MAX_DOGS.get())
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            owner.displayClientMessage(Component.translatable(
                    "gooddog.pet_joined_parked", petLabel(pet), GoodDogConfig.MAX_DOGS.get())
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    /** True if the entity is a species we explicitly track: vanilla cat or naturalist:bird. */
    static boolean isSupportedPet(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof Cat) {
            return true;
        }
        if (entity instanceof TamableAnimal) {
            return NATURALIST_BIRD.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        }
        return false;
    }

    private static int activeCount(ServerPlayer owner) {
        return PetCapRules.activeCount(
                (int) owner.getData(ModAttachments.DOG_ROSTER).countActive(),
                owner.getData(ModAttachments.PET_ROSTER).countActive());
    }

    private static String petLabel(TamableAnimal pet) {
        if (pet.hasCustomName()) {
            return pet.getCustomName().getString();
        }
        return pet instanceof Cat ? "your cat" : "your bird";
    }

    private TameEvents() {}
}
