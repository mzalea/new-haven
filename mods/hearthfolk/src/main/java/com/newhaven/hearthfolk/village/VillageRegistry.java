package com.newhaven.hearthfolk.village;

import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.VillageEconomy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Per-{@link ServerLevel} persistent store of villages (spec §3.1). A village is
 * discovered lazily when a role-bearing villager first needs one; v1's bring-up
 * simply creates one around the hand-placed spawn stand. Full POI clustering
 * (bed/bell centroid) is a later refinement (open question §8.1 placement).
 */
public final class VillageRegistry extends SavedData {

    private static final String DATA_NAME = "hearthfolk_villages";
    /** Stands within this horizontal distance of a village center join it. */
    private static final int MERGE_DISTANCE = 96;
    private static final int DEFAULT_RADIUS = 48;

    private final Map<UUID, Village> villages = new HashMap<>();

    public static VillageRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<VillageRegistry> factory() {
        return new SavedData.Factory<>(VillageRegistry::new, VillageRegistry::load);
    }

    public VillageRegistry() {}

    // --- lookup ----------------------------------------------------------

    public Optional<Village> findContaining(BlockPos pos) {
        return villages.values().stream().filter(v -> v.contains(pos)).findFirst();
    }

    /**
     * The village that owns this position, creating one seeded around it if none
     * is close enough to merge into.
     */
    public Village getOrCreateAround(BlockPos pos, LedgerConfig config, long today) {
        Village nearest = null;
        long nearestDistSq = Long.MAX_VALUE;
        for (Village v : villages.values()) {
            long dx = pos.getX() - v.center().getX();
            long dz = pos.getZ() - v.center().getZ();
            long distSq = dx * dx + dz * dz;
            if (distSq <= (long) MERGE_DISTANCE * MERGE_DISTANCE && distSq < nearestDistSq) {
                nearest = v;
                nearestDistSq = distSq;
            }
        }
        if (nearest != null) {
            if (!nearest.contains(pos)) {
                nearest.growToInclude(pos);
                setDirty();
            }
            return nearest;
        }
        Village created = new Village(UUID.randomUUID(), pos.immutable(), DEFAULT_RADIUS,
                VillageEconomy.seed(config, today));
        villages.put(created.id(), created);
        setDirty();
        return created;
    }

    /** Wipes all village records. Only for GameTest isolation — never call in production. */
    public void reset() {
        villages.clear();
        setDirty();
    }

    public List<Village> all() {
        return new ArrayList<>(villages.values());
    }

    public int count() {
        return villages.size();
    }

    // --- persistence -----------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Village village : villages.values()) {
            list.add(village.save());
        }
        tag.put("villages", list);
        return tag;
    }

    public static VillageRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        VillageRegistry registry = new VillageRegistry();
        ListTag list = tag.getList("villages", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Village village = Village.load(list.getCompound(i));
            registry.villages.put(village.id(), village);
        }
        return registry;
    }
}
