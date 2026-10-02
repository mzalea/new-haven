package com.newhaven.followers;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The last known copy of every follower's full entity data, kept in the world's
 * {@code data/} folder apart from the region files the animal itself lives in.
 * If a follower is lost to something other than a runaway (a corrupted chunk, a
 * bad rollback, a mod deleting it), an op runs {@code /followers recover} and the
 * same animal comes home from this copy. Refreshed whenever a follower leaves a
 * level (chunk unload, dimension change, removal) and every few minutes for the
 * loaded followers of online owners. Same layout as gooddog's archive.
 */
@EventBusSubscriber(modid = NewHavenFollowersMod.MOD_ID)
public final class FollowerArchive extends SavedData {

    static final String DATA_NAME = "newhaven_followers_archive";
    /** 5 min between refreshes of loaded followers. */
    private static final int REFRESH_INTERVAL = 6000;

    private final Map<UUID, CompoundTag> byId = new HashMap<>();

    public static FollowerArchive get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<FollowerArchive> factory() {
        return new SavedData.Factory<>(FollowerArchive::new, FollowerArchive::load);
    }

    public FollowerArchive() {}

    public void put(UUID id, CompoundTag body) {
        byId.put(id, body);
        setDirty();
    }

    public Optional<CompoundTag> get(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    public void remove(UUID id) {
        if (byId.remove(id) != null) {
            setDirty();
        }
    }

    /** Copy in every entry of {@code other} this archive doesn't have, then empty it. */
    public int absorb(FollowerArchive other) {
        int added = 0;
        for (Map.Entry<UUID, CompoundTag> e : other.byId.entrySet()) {
            if (byId.putIfAbsent(e.getKey(), e.getValue()) == null) {
                added++;
            }
        }
        if (!other.byId.isEmpty()) {
            other.byId.clear();
            other.setDirty();
        }
        if (added > 0) {
            setDirty();
        }
        return added;
    }

    /** The loaded entity with this UUID in any dimension, or {@code null}. */
    public static Entity findLoaded(MinecraftServer server, UUID entity) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(entity);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            Followers.linked(event.getEntity()).ifPresent(f ->
                    get(level.getServer()).put(f.link().get().followerId(), Roster.snapshot(f)));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % REFRESH_INTERVAL != 0) {
            return;
        }
        FollowerArchive archive = get(server);
        for (ServerPlayer owner : server.getPlayerList().getPlayers()) {
            for (FollowerSlot slot : owner.getData(FollowerAttachments.ROSTER).slots()) {
                if (slot.isHome() && slot.entityUuid().isPresent()) {
                    Followers.linked(findLoaded(server, slot.entityUuid().get()))
                            .ifPresent(f -> archive.put(slot.id(), Roster.snapshot(f)));
                }
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag dogs = new ListTag();
        byId.forEach((id, body) -> {
            CompoundTag d = new CompoundTag();
            d.putUUID("dog", id);
            d.put("body", body);
            dogs.add(d);
        });
        tag.put("dogs", dogs);
        return tag;
    }

    public static FollowerArchive load(CompoundTag tag, HolderLookup.Provider registries) {
        FollowerArchive archive = new FollowerArchive();
        ListTag dogs = tag.getList("dogs", Tag.TAG_COMPOUND);
        for (int i = 0; i < dogs.size(); i++) {
            CompoundTag d = dogs.getCompound(i);
            archive.byId.put(d.getUUID("dog"), d.getCompound("body"));
        }
        return archive;
    }
}
