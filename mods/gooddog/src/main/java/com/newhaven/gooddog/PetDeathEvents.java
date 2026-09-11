package com.newhaven.gooddog;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Clears a companion's entity UUID in the owner's PET_ROSTER when the pet dies, so dead
 * pets don't permanently block the companion cap. The slot remains in the roster (as a
 * tombstone) until the owner dismisses it.
 *
 * <p>Wolves are handled by {@link RunawayEvents} (they never die — they run off instead).
 *
 * <p>If the owner is offline, the death is queued in {@link PetPending} and drained into
 * the roster by {@link Homecoming#reconcile} on the owner's next login.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class PetDeathEvents {

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Wolf) {
            return; // wolves have their own RunawayEvents handler
        }
        if (!(event.getEntity() instanceof TamableAnimal pet)
                || !(pet.level() instanceof ServerLevel level)) {
            return;
        }
        Optional<UUID> petId = pet.getData(ModAttachments.PET_ID);
        if (petId.isEmpty()) {
            return;
        }
        // Find the online owner to update their roster immediately.
        UUID ownerUuid = pet.getOwnerUUID();
        if (ownerUuid == null) {
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner == null) {
            // Owner offline — queue the death for reconciliation on their next login.
            PetPending.get(level.getServer()).enqueue(ownerUuid, petId.get());
            return;
        }
        PetRoster roster = owner.getData(ModAttachments.PET_ROSTER);
        Optional<PetSlot> slot = roster.byId(petId.get());
        if (slot.isEmpty()) {
            return;
        }
        // Mark entity gone (cleared UUID) but keep the slot so cap is still occupied.
        owner.setData(ModAttachments.PET_ROSTER, roster.withSlot(slot.get().cleared()));
    }

    private PetDeathEvents() {}
}
