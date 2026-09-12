package com.newhaven.gooddog;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;

/**
 * Assigns each active companion a stable slot on the spread ring so multiple
 * followers fan out around the owner instead of stacking on one spot. The slot is
 * this companion's index among the owner's active followers (dogs first, then
 * non-wolf pets, each in roster order) together with the total active count. The
 * ordering is derived purely from the persisted rosters, so it's the same on every
 * tick without extra state.
 */
public final class FollowFormation {

    /** {@code [index, count]} for placing this companion on the spread ring. */
    public static int[] slot(TamableAnimal companion, LivingEntity owner) {
        if (!(owner instanceof ServerPlayer player)) {
            return new int[] {0, 1};
        }
        List<UUID> active = activeEntityIds(player);
        int idx = active.indexOf(companion.getUUID());
        if (idx < 0 || active.isEmpty()) {
            return new int[] {0, 1};
        }
        return new int[] {idx, active.size()};
    }

    /** Live entity UUIDs of the owner's active followers: dogs (HOME+active) then active pets. */
    private static List<UUID> activeEntityIds(ServerPlayer owner) {
        List<UUID> ids = new ArrayList<>();
        for (DogSlot slot : owner.getData(ModAttachments.DOG_ROSTER).slots()) {
            if (slot.isHome() && slot.active()) {
                slot.lastEntityUuid().ifPresent(ids::add);
            }
        }
        for (PetSlot slot : owner.getData(ModAttachments.PET_ROSTER).slots()) {
            if (slot.active()) {
                Optional<UUID> id = slot.entityUuid();
                id.ifPresent(ids::add);
            }
        }
        return ids;
    }

    private FollowFormation() {}
}
