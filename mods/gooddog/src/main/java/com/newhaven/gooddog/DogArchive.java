package com.newhaven.gooddog;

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
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The last known copy of every Good Dog's full entity data, kept in the world's
 * {@code data/} folder apart from the region files the dog itself lives in. If a
 * dog is lost to something other than a runaway (a corrupted chunk, a bad
 * rollback, a mod deleting it), an op runs {@code /gooddog recover} and the same
 * wolf comes home from this copy. Refreshed whenever a dog leaves a level (chunk
 * unload, dimension change, removal) and every few minutes for loaded dogs of
 * online owners.
 */
@EventBusSubscriber(modid = GoodDogMod.MOD_ID)
public final class DogArchive extends SavedData {

    private static final String DATA_NAME = "gooddog_archive";
    /** 5 min between refreshes of loaded dogs. */
    private static final int REFRESH_INTERVAL = 6000;

    private final Map<UUID, CompoundTag> byDog = new HashMap<>();

    public static DogArchive get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<DogArchive> factory() {
        return new SavedData.Factory<>(DogArchive::new, DogArchive::load);
    }

    public DogArchive() {}

    public void put(UUID dogId, CompoundTag body) {
        byDog.put(dogId, body);
        setDirty();
    }

    public Optional<CompoundTag> get(UUID dogId) {
        return Optional.ofNullable(byDog.get(dogId));
    }

    public void remove(UUID dogId) {
        if (byDog.remove(dogId) != null) {
            setDirty();
        }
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
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Wolf dog) {
            dog.getData(ModAttachments.DOG_ID).ifPresent(id ->
                    get(level.getServer()).put(id, PackRoster.snapshot(dog)));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % REFRESH_INTERVAL != 0) {
            return;
        }
        DogArchive archive = get(server);
        for (ServerPlayer owner : server.getPlayerList().getPlayers()) {
            for (DogSlot slot : owner.getData(ModAttachments.DOG_ROSTER).slots()) {
                if (slot.isHome() && slot.lastEntityUuid().isPresent()
                        && findLoaded(server, slot.lastEntityUuid().get()) instanceof Wolf dog) {
                    archive.put(slot.dogId(), PackRoster.snapshot(dog));
                }
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag dogs = new ListTag();
        byDog.forEach((id, body) -> {
            CompoundTag d = new CompoundTag();
            d.putUUID("dog", id);
            d.put("body", body);
            dogs.add(d);
        });
        tag.put("dogs", dogs);
        return tag;
    }

    public static DogArchive load(CompoundTag tag, HolderLookup.Provider registries) {
        DogArchive archive = new DogArchive();
        ListTag dogs = tag.getList("dogs", Tag.TAG_COMPOUND);
        for (int i = 0; i < dogs.size(); i++) {
            CompoundTag d = dogs.getCompound(i);
            archive.byDog.put(d.getUUID("dog"), d.getCompound("body"));
        }
        return archive;
    }
}
