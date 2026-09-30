package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Wolf;

/**
 * The one place all pack-roster writes happen. The roster is the authoritative
 * per-player list ({@link ModAttachments#DOG_ROSTER}); the wolf carries a
 * {@link ModAttachments#DOG_ID} back-pointer. The cap is enforced here
 * ({@link PackRules}), so a player's dog count is exact regardless of which
 * chunks are loaded — the fix for the old loaded-entity scan.
 */
public final class PackRoster {

    public enum Register { REGISTERED, PACK_FULL, ALREADY }

    /** Auto-register a freshly tamed wolf into its owner's pack, if under the cap. */
    public static Register registerOnTame(ServerPlayer owner, Wolf dog) {
        if (dog.getData(ModAttachments.DOG_ID).isPresent()) {
            return Register.ALREADY;
        }
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        if (!PackRules.canRegister(roster.count(), GoodDogConfig.MAX_DOGS.get())) {
            return Register.PACK_FULL;
        }
        UUID dogId = UUID.randomUUID();
        String name = dog.hasCustomName() ? dog.getCustomName().getString() : "";
        DogSlot slot = DogSlot.fresh(dogId, name, Optional.of(homeAt(dog)), dog.getUUID());
        owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(slot));
        dog.setData(ModAttachments.DOG_ID, Optional.of(dogId));
        return Register.REGISTERED;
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
                roster.withSlot(slot.get().withName(name).awayUntil(returnDay, Optional.of(snapshot(dog)))));
    }

    /**
     * The wolf's full saved entity data, UUID included, so {@link Homecoming} can
     * load the same wolf back in. The leash is dropped: the knot it was tied to is
     * nowhere near the bed.
     */
    public static CompoundTag snapshot(Wolf dog) {
        CompoundTag body = dog.saveWithoutId(new CompoundTag());
        body.remove("leash");
        return body;
    }

    public enum Recover { STARTED, NO_SUCH_DOG, IS_AWAY, STILL_LOADED }

    /**
     * An op's fix for a dog lost to something other than a runaway: send it AWAY,
     * due now, carrying its last archived copy ({@link DogArchive}), and try to
     * bring it home at once. Refuses while the dog is loaded anywhere or already
     * away. With no archived copy it comes home as a fresh wolf with its name.
     */
    public static Recover recover(ServerPlayer owner, String name) {
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        Optional<DogSlot> slot = roster.slots().stream()
                .filter(s -> s.name().equalsIgnoreCase(name)).findFirst();
        if (slot.isEmpty()) {
            return Recover.NO_SUCH_DOG;
        }
        if (slot.get().isAway()) {
            return Recover.IS_AWAY;
        }
        if (slot.get().lastEntityUuid()
                .map(u -> DogArchive.findLoaded(owner.server, u) != null).orElse(false)) {
            return Recover.STILL_LOADED;
        }
        owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(slot.get().awayUntil(
                0L, DogArchive.get(owner.server).get(slot.get().dogId()))));
        Homecoming.bringHomeNow(owner, slot.get().dogId());
        return Recover.STARTED;
    }

    /** Homecoming: point the slot back at the freshly spawned wolf (HOME). */
    public static void markHome(ServerPlayer owner, UUID dogId, UUID newEntity) {
        DogRoster roster = owner.getData(ModAttachments.DOG_ROSTER);
        roster.byId(dogId).ifPresent(slot ->
                owner.setData(ModAttachments.DOG_ROSTER, roster.withSlot(slot.cameHome(newEntity))));
    }

    /** Dismiss a dog back to the wild: free its slot and untame the wolf. */
    public static void dismissToWild(ServerPlayer owner, Wolf dog) {
        dog.getData(ModAttachments.DOG_ID).ifPresent(id -> {
            owner.setData(ModAttachments.DOG_ROSTER, owner.getData(ModAttachments.DOG_ROSTER).without(id));
            DogArchive.get(owner.server).remove(id);
        });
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
