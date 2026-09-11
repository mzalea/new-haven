package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;

/**
 * The one place all pack-roster writes happen. The roster is the authoritative
 * per-player list ({@link ModAttachments#DOG_ROSTER}); the wolf carries a
 * {@link ModAttachments#DOG_ID} back-pointer.
 *
 * <p>There is no cap on how many wolves a player may own; the cap ({@link GoodDogConfig#MAX_DOGS})
 * applies to <em>active followers</em> across both rosters. A wolf tamed while the active cap is
 * reached starts parked (sitting) and does not count until the player unsits it.
 */
public final class PackRoster {

    public enum Register { REGISTERED, REGISTERED_PARKED, ALREADY }

    /** Auto-register a freshly tamed wolf. Always succeeds; starts parked if the active cap is full. */
    public static Register registerOnTame(ServerPlayer owner, Wolf dog) {
        if (dog.getData(ModAttachments.DOG_ID).isPresent()) {
            return Register.ALREADY;
        }
        DogRoster dogs = owner.getData(ModAttachments.DOG_ROSTER);
        PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
        boolean startActive = PetCapRules.canActivate(
                (int) dogs.countActive(), pets.countActive(), GoodDogConfig.MAX_DOGS.get());
        UUID dogId = UUID.randomUUID();
        String name = dog.hasCustomName() ? dog.getCustomName().getString() : "";
        DogSlot slot = DogSlot.fresh(dogId, name, Optional.of(homeAt(dog)), dog.getUUID(), startActive);
        owner.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(slot));
        dog.setData(ModAttachments.DOG_ID, Optional.of(dogId));
        if (!startActive) {
            dog.setOrderedToSit(true);
        }
        FollowBehavior.tune(dog);
        return startActive ? Register.REGISTERED : Register.REGISTERED_PARKED;
    }

    /** Runaway: flip the owner's slot to AWAY, refreshing its name snapshot. */
    public static void markAway(ServerPlayer owner, Wolf dog, long returnDay) {
        Optional<UUID> dogId = dog.getData(ModAttachments.DOG_ID);
        if (dogId.isEmpty()) {
            return;
        }
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        Optional<DogSlot> slot = roster.byId(dogId.get());
        if (slot.isEmpty() || slot.get().isAway()) {
            return; // idempotent
        }
        String name = dog.hasCustomName() ? dog.getCustomName().getString() : slot.get().name();
        owner.setData(ModAttachments.DOG_ROSTER,
                roster.withSlot(slot.get().withName(name).awayUntil(returnDay)));
    }

    /** Homecoming: point the slot back at the freshly spawned wolf (HOME). */
    public static void markHome(ServerPlayer owner, UUID dogId, UUID newEntity) {
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        roster.byId(dogId).ifPresent(slot -> {
            PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
            boolean active = PetCapRules.canActivate((int) roster.countActive(), pets.countActive(),
                    GoodDogConfig.MAX_DOGS.get());
            DogSlot returned = slot.cameHome(newEntity);
            owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(active ? returned : returned.parked()));
        });
    }

    /** Dismiss a dog back to the wild: free its slot and untame the wolf. */
    public static void dismissToWild(ServerPlayer owner, Wolf dog) {
        dog.getData(ModAttachments.DOG_ID).ifPresent(id ->
                owner.setData(ModAttachments.DOG_ROSTER,
                        owner.getData(ModAttachments.DOG_ROSTER).without(id)));
        FollowBehavior.restore(dog);
        dog.setData(ModAttachments.DOG_ID, Optional.empty());
        dog.setOrderedToSit(false);
        dog.setTame(false, true);
        dog.setOwnerUUID(null);
        dog.setCustomName(null);
    }

    /** Remove a slot by id without touching any entity (admin/RCON). */
    public static boolean release(ServerPlayer owner, UUID dogId) {
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        if (roster.byId(dogId).isEmpty()) {
            return false;
        }
        owner.setData(ModAttachments.DOG_ROSTER, roster.without(dogId));
        return true;
    }

    private static GlobalPos homeAt(Wolf dog) {
        return GlobalPos.of(dog.level().dimension(), dog.blockPosition());
    }

    private PackRoster() {}
}
