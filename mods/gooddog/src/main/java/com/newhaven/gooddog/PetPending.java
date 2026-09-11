package com.newhaven.gooddog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Server-wide queue of non-wolf companion runaways whose owner was offline — the one case
 * a per-player attachment can't record, because it isn't loaded. Drained into the owner's
 * PET_ROSTER on their next login ({@link Homecoming#reconcile}), which flips the slot AWAY
 * so the companion comes home. Mirrors {@link PackPending}.
 */
public final class PetPending extends SavedData {

    private static final String DATA_NAME = "gooddog_pet_pending";

    public record Entry(UUID petId, long returnDay) {}

    private final Map<UUID, List<Entry>> byOwner = new HashMap<>();

    public static PetPending get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<PetPending> factory() {
        return new SavedData.Factory<>(PetPending::new, PetPending::load);
    }

    public PetPending() {}

    public void enqueue(UUID owner, UUID petId, long returnDay) {
        if (owner == null) {
            return;
        }
        byOwner.computeIfAbsent(owner, k -> new ArrayList<>()).add(new Entry(petId, returnDay));
        setDirty();
    }

    /** Remove and return this owner's pending pet deaths (empty if none). */
    public List<Entry> drain(UUID owner) {
        List<Entry> entries = byOwner.remove(owner);
        if (entries != null) {
            setDirty();
            return entries;
        }
        return List.of();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag owners = new ListTag();
        byOwner.forEach((owner, list) -> {
            CompoundTag o = new CompoundTag();
            o.putUUID("owner", owner);
            ListTag entries = new ListTag();
            for (Entry e : list) {
                CompoundTag c = new CompoundTag();
                c.putUUID("pet", e.petId());
                c.putLong("day", e.returnDay());
                entries.add(c);
            }
            o.put("entries", entries);
            owners.add(o);
        });
        tag.put("owners", owners);
        return tag;
    }

    public static PetPending load(CompoundTag tag, HolderLookup.Provider registries) {
        PetPending pending = new PetPending();
        ListTag owners = tag.getList("owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < owners.size(); i++) {
            CompoundTag o = owners.getCompound(i);
            UUID owner = o.getUUID("owner");
            ListTag entries = o.getList("entries", Tag.TAG_COMPOUND);
            List<Entry> list = new ArrayList<>();
            for (int j = 0; j < entries.size(); j++) {
                CompoundTag c = entries.getCompound(j);
                list.add(new Entry(c.getUUID("pet"), c.getLong("day")));
            }
            pending.byOwner.put(owner, list);
        }
        return pending;
    }
}
