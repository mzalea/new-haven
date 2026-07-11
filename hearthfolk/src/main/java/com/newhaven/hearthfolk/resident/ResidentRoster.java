package com.newhaven.hearthfolk.resident;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * The village's roster of working-role residents (residents design §1),
 * carried inside {@code Village} SavedData. Keyed by the stable
 * {@code residentId}; the entity UUID is a mutable pointer at whoever
 * currently plays the part, so {@link #byEntity} is the event handlers'
 * lookup and {@link #byId} is the attachment's. Ambient-tier villagers are
 * never enrolled — they stay vanilla-mortal.
 */
public final class ResidentRoster {

    private final Map<UUID, Resident> residents = new LinkedHashMap<>();

    public Optional<Resident> byId(UUID residentId) {
        return Optional.ofNullable(residents.get(residentId));
    }

    public Optional<Resident> byEntity(UUID entityUuid) {
        return residents.values().stream()
                .filter(r -> r.entityUuid().equals(entityUuid))
                .findFirst();
    }

    /** Enroll a new resident at generation 1 and return the entry. */
    public Resident enroll(UUID entityUuid, ResourceLocation professionId,
                           Optional<ResourceLocation> appearanceType,
                           ResourceLocation roleId, int roleVersion,
                           Optional<BlockPos> bedPos, Optional<BlockPos> jobSitePos) {
        Resident resident = Resident.enroll(UUID.randomUUID(), entityUuid,
                professionId, appearanceType, roleId, roleVersion, bedPos, jobSitePos);
        residents.put(resident.residentId(), resident);
        return resident;
    }

    /** Swap an entry wholesale (entries are immutable; withers produce the new one). */
    public void put(Resident resident) {
        residents.put(resident.residentId(), resident);
    }

    public void remove(UUID residentId) {
        residents.remove(residentId);
    }

    public List<Resident> all() {
        return new ArrayList<>(residents.values());
    }

    public int count() {
        return residents.size();
    }

    // --- persistence -------------------------------------------------------

    public ListTag save() {
        ListTag list = new ListTag();
        for (Resident resident : residents.values()) {
            list.add(resident.save());
        }
        return list;
    }

    public void load(ListTag list) {
        residents.clear();
        for (int i = 0; i < list.size(); i++) {
            Resident resident = Resident.load(list.getCompound(i));
            residents.put(resident.residentId(), resident);
        }
    }

    /** For test isolation only. */
    public void clear() {
        residents.clear();
    }
}
