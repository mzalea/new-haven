package com.newhaven.gooddog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * A tiny server-wide queue of runaways whose owner was <em>offline</em> when the
 * dog ran away — the one case a per-player attachment can't record, because it
 * isn't loaded. Drained into the owner's roster on their next login
 * ({@link Homecoming#reconcile}).
 */
public final class PackPending extends SavedData {

    private static final String DATA_NAME = "gooddog_pending";

    /** {@code body} is the wolf's saved entity data (see {@link DogSlot#body}). */
    public record Entry(UUID dogId, long returnDay, Optional<CompoundTag> body) {}

    private final Map<UUID, List<Entry>> byOwner = new HashMap<>();

    public static PackPending get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<PackPending> factory() {
        return new SavedData.Factory<>(PackPending::new, PackPending::load);
    }

    public PackPending() {}

    public void enqueue(UUID owner, UUID dogId, long returnDay, CompoundTag body) {
        if (owner == null) {
            return;
        }
        byOwner.computeIfAbsent(owner, k -> new ArrayList<>()).add(new Entry(dogId, returnDay, Optional.of(body)));
        setDirty();
    }

    /** Remove and return this owner's pending runaways (empty if none). */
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
                c.putUUID("dog", e.dogId());
                c.putLong("day", e.returnDay());
                e.body().ifPresent(b -> c.put("body", b));
                entries.add(c);
            }
            o.put("entries", entries);
            owners.add(o);
        });
        tag.put("owners", owners);
        return tag;
    }

    public static PackPending load(CompoundTag tag, HolderLookup.Provider registries) {
        PackPending pending = new PackPending();
        ListTag owners = tag.getList("owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < owners.size(); i++) {
            CompoundTag o = owners.getCompound(i);
            UUID owner = o.getUUID("owner");
            ListTag entries = o.getList("entries", Tag.TAG_COMPOUND);
            List<Entry> list = new ArrayList<>();
            for (int j = 0; j < entries.size(); j++) {
                CompoundTag c = entries.getCompound(j);
                list.add(new Entry(c.getUUID("dog"), c.getLong("day"),
                        c.contains("body", Tag.TAG_COMPOUND)
                                ? Optional.of(c.getCompound("body")) : Optional.empty()));
            }
            pending.byOwner.put(owner, list);
        }
        return pending;
    }
}
