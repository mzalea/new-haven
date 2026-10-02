package com.newhaven.followers;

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
 * A small server-wide queue of runaways whose owner was offline when it happened
 * (the one case a per-player attachment can't record, because it isn't loaded).
 * Drained into the owner's roster on their next login ({@link Homecoming#reconcile}).
 * Same layout as gooddog's {@code gooddog_pending}, so that file loads here too.
 */
public final class Pending extends SavedData {

    static final String DATA_NAME = "newhaven_followers_pending";

    /** {@code body} is the follower's saved entity data (see {@link FollowerSlot#body}). */
    public record Entry(UUID followerId, long returnDay, Optional<CompoundTag> body) {}

    private final Map<UUID, List<Entry>> byOwner = new HashMap<>();

    public static Pending get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<Pending> factory() {
        return new SavedData.Factory<>(Pending::new, Pending::load);
    }

    public Pending() {}

    public void enqueue(UUID owner, UUID followerId, long returnDay, CompoundTag body) {
        if (owner == null) {
            return;
        }
        byOwner.computeIfAbsent(owner, k -> new ArrayList<>()).add(new Entry(followerId, returnDay, Optional.of(body)));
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

    /** Move every entry out of {@code other} into this queue. */
    public int absorb(Pending other) {
        int moved = 0;
        for (Map.Entry<UUID, List<Entry>> e : other.byOwner.entrySet()) {
            byOwner.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
            moved += e.getValue().size();
        }
        if (moved > 0) {
            setDirty();
            other.byOwner.clear();
            other.setDirty();
        }
        return moved;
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
                c.putUUID("dog", e.followerId());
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

    public static Pending load(CompoundTag tag, HolderLookup.Provider registries) {
        Pending pending = new Pending();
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
