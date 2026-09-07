package com.newhaven.core.quests;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * New Haven's own persistent store for quest server-firsts, kept on the overworld's data storage
 * (a {@code data/newhaven_quest_firsts.dat} in the world save). Deliberately independent of FTB's own
 * quest/team data: it survives a normal server restart (SavedData) AND an ordinary FTB reset (which
 * clears FTB team progress but never touches this file), which is what lets a claimed first outlive a
 * reset.
 *
 * <p>The whole ledger serializes as one JSON string (see {@link QuestFirstsLedger}); this class is a
 * thin NBT adapter so all the record logic stays pure and unit-tested.
 */
public final class QuestFirstsSavedData extends SavedData {

    private static final String DATA_NAME = "newhaven_quest_firsts";
    private static final String LEDGER_KEY = "ledger";

    private final QuestFirstsLedger ledger;

    public QuestFirstsSavedData() {
        this.ledger = new QuestFirstsLedger();
    }

    private QuestFirstsSavedData(QuestFirstsLedger ledger) {
        this.ledger = ledger;
    }

    /** The shared store, always resolved on the overworld so every level sees one ledger. */
    public static QuestFirstsSavedData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    public static SavedData.Factory<QuestFirstsSavedData> factory() {
        return new SavedData.Factory<>(QuestFirstsSavedData::new, QuestFirstsSavedData::load);
    }

    public static QuestFirstsSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        return new QuestFirstsSavedData(QuestFirstsLedger.fromJson(tag.getString(LEDGER_KEY)));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString(LEDGER_KEY, ledger.toJsonString());
        return tag;
    }

    public QuestFirstsLedger ledger() {
        return ledger;
    }
}
