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
                        DogSlot synced = sitting ? slot.parked() : slot.activated();
                        owner.setData(ModAttachments.DOG_ROSTER, dogs.withSlot(synced));
                    }
                });
            });
        } else {
            Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
            petId.ifPresent(id -> {
                PetRoster pets = owner.getData(ModAttachments.PET_ROSTER);
                pets.byId(id).ifPresent(slot -> {
                    if (slot.active() == sitting) {
                        PetSlot synced = sitting ? slot.parked() : slot.activated();
                        owner.setData(ModAttachments.PET_ROSTER, pets.withSlot(synced));
                    }
                });
            });
        }
    }

    private RosterSyncEvents() {}
}
