package com.newhaven.gooddog;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;

/** Shared boundary for actual sit orders, leaving native item/hand interactions intact. */
public final class SitSyncEvents {
    /** Called before the vanilla setter. Only live, registered companion slots participate. */
    public static boolean allowOrder(TamableAnimal pet, boolean sitting) {
        if (pet.level().isClientSide() || !pet.isTame()) return true;
        boolean tracked = pet instanceof Wolf ? pet.getData(ModAttachments.DOG_ID).isPresent()
                : pet.getData(ModAttachments.PET_ID).isPresent();
        if (!tracked) return true;
        ServerPlayer owner = owner(pet);
        if (owner == null) {
            // No roster available offline: do not release a parked follower. Login reconciles loads.
            return sitting || !pet.isOrderedToSit();
        }
        DogRoster dogs = owner.getData(ModAttachments.DOG_ROSTER);
        PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
        DogSlot dog = pet instanceof Wolf ? pet.getData(ModAttachments.DOG_ID)
                .flatMap(dogs::byId).filter(s -> s.isHome()
                        && s.lastEntityUuid().filter(pet.getUUID()::equals).isPresent()).orElse(null) : null;
        PetSlot other = pet instanceof Wolf ? null : pet.getData(ModAttachments.PET_ID)
                .flatMap(pets::byId).filter(s -> s.entityUuid().filter(pet.getUUID()::equals).isPresent())
                .orElse(null);
        if (dog == null && other == null) return true;
        boolean active = dog != null ? dog.active() : other.active();
        long others = dogs.countActive() + pets.countActive() - (active ? 1 : 0);
        if (!sitting && others >= GoodDogConfig.MAX_DOGS.get()) {
            owner.displayClientMessage(Component.translatable("gooddog.active_cap_full",
                    GoodDogConfig.MAX_DOGS.get()).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (active == sitting) {
            if (dog != null) owner.setData(ModAttachments.DOG_ROSTER,
                    dogs.withSlot(sitting ? dog.parked() : dog.activated()));
            else owner.setData(ModAttachments.PET_ROSTER,
                    pets.withSlot(sitting ? other.parked() : other.activated()));
        }
        return true;
    }

    static ServerPlayer owner(TamableAnimal pet) {
        if (pet.getOwner() instanceof ServerPlayer player) return player;
        return pet.getOwnerUUID() == null || pet.getServer() == null ? null
                : pet.getServer().getPlayerList().getPlayer(pet.getOwnerUUID());
    }

    private SitSyncEvents() {}
}
