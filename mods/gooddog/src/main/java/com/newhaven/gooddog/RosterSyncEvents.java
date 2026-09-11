package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * On entity join, reconciles the entity's actual sit/stand state against the roster's
 * {@code active} flag. This corrects saves that predate the {@code active} field: the
 * codec default of {@code true} may be wrong if the entity was actually sitting when
 * it last saved. Idempotent — only writes the roster when the flags disagree.
 *
 * <p>Activation (standing entity, parked slot) is cap-gated: if the owner already has
 * the maximum active followers, the entity is forced to sit and the slot stays parked.
 * This prevents loading a parked companion while the cap is full from silently giving
 * a fourth active follower.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class RosterSyncEvents {

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof TamableAnimal pet)) {
            return;
        }
        if (!(pet.level() instanceof ServerLevel level)) {
            return;
        }
        if (!pet.isTame() || pet.getOwnerUUID() == null) {
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(pet.getOwnerUUID());
        if (owner == null) {
            return;
        }

        // Out-of-sync: sitting entity should have active=false; standing should have active=true.
        // Condition: sitting == slot.active() means they disagree (both same direction is wrong).
        boolean sitting = pet.isOrderedToSit();

        if (pet instanceof Wolf wolf) {
            Optional<UUID> dogId = wolf.getData(ModAttachments.DOG_ID);
            dogId.ifPresent(id -> {
                DogRoster dogs = owner.getData(ModAttachments.DOG_ROSTER);
                dogs.byId(id).ifPresent(slot -> {
                    if (slot.isHome() && slot.active() == sitting) {
                        if (sitting) {
                            // Entity sitting, slot says active → park the slot.
                            owner.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(slot.parked()));
                        } else {
                            // Entity standing, slot says parked → activate, but only if cap allows.
                            PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
                            if (PetCapRules.atActiveCap((int) dogs.countActive(),
                                    pets.countActive(), GoodDogConfig.MAX_DOGS.get())) {
                                wolf.setOrderedToSit(true); // cap full: force sit, slot stays parked
                                return;
                            }
                            owner.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(slot.activated()));
                        }
                    }
                });
            });
        } else {
            Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
            petId.ifPresent(id -> {
                PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
                pets.byId(id).ifPresent(slot -> {
                    if (slot.active() == sitting) {
                        if (sitting) {
                            // Entity sitting, slot says active → park the slot.
                            owner.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.parked()));
                        } else {
                            // Entity standing, slot says parked → activate, but only if cap allows.
                            DogRoster dogs = owner.getData(ModAttachments.DOG_ROSTER);
                            if (PetCapRules.atActiveCap((int) dogs.countActive(),
                                    pets.countActive(), GoodDogConfig.MAX_DOGS.get())) {
                                pet.setOrderedToSit(true); // cap full: force sit, slot stays parked
                                return;
                            }
                            owner.setData(ModAttachments.PET_ROSTER, pets.withSlot(slot.activated()));
                        }
                    }
                });
            });
        }
    }

    /** Package-private: the activation decision used by reconcile, exposed for unit testing. */
    static boolean canReconcileActivate(DogRoster dogs, PetRoster pets, int cap) {
        return PetCapRules.canActivate((int) dogs.countActive(), pets.countActive(), cap);
    }

    private RosterSyncEvents() {}
}
