package com.newhaven.followers;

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

public final class Away extends SavedData {

    static final String DATA_NAME = "newhaven_followers_away";

    public record Runaway(long returnDay, CompoundTag body) {}

    private final Map<UUID, List<Runaway>> byOwner = new HashMap<>();

    public static Away get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Away::new, Away::load), DATA_NAME);
    }

    public void add(UUID owner, long returnDay, CompoundTag body) {
        byOwner.computeIfAbsent(owner, k -> new ArrayList<>()).add(new Runaway(returnDay, body));
        setDirty();
    }

    public List<Runaway> of(UUID owner) {
        return List.copyOf(byOwner.getOrDefault(owner, List.of()));
    }

    public void remove(UUID owner, Runaway runaway) {
        List<Runaway> list = byOwner.get(owner);
        if (list != null && list.remove(runaway)) {
            if (list.isEmpty()) {
                byOwner.remove(owner);
            }
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag owners = new ListTag();
        byOwner.forEach((owner, list) -> {
            CompoundTag o = new CompoundTag();
            o.putUUID("owner", owner);
            ListTag entries = new ListTag();
            for (Runaway r : list) {
                CompoundTag c = new CompoundTag();
                c.putLong("day", r.returnDay());
                c.put("body", r.body());
                entries.add(c);
            }
            o.put("entries", entries);
            owners.add(o);
        });
        tag.put("owners", owners);
        return tag;
    }

    public static Away load(CompoundTag tag, HolderLookup.Provider registries) {
        Away away = new Away();
        ListTag owners = tag.getList("owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < owners.size(); i++) {
            CompoundTag o = owners.getCompound(i);
            ListTag entries = o.getList("entries", Tag.TAG_COMPOUND);
            List<Runaway> list = new ArrayList<>();
            for (int j = 0; j < entries.size(); j++) {
                CompoundTag c = entries.getCompound(j);
                list.add(new Runaway(c.getLong("day"), c.getCompound("body")));
            }
            away.byOwner.put(o.getUUID("owner"), list);
        }
        return away;
    }
}
