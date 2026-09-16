package com.newhaven.core;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** UUID-keyed, overworld-owned name-color preferences; independent of player entities, teams and dimensions. */
public final class ChatColorsSavedData extends SavedData {
    private final Map<UUID, String> colors = new HashMap<>();

    public static ChatColorsSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(ChatColorsSavedData::new, ChatColorsSavedData::load), "newhaven_chat_colors");
    }

    /** The stored selector, or "default" when the player has never chosen one. */
    public String get(UUID player) {
        return colors.getOrDefault(player, ChatColors.DEFAULT);
    }

    /** The concrete color key in effect — the stored choice, or the stable UUID default. */
    public String effectiveColor(UUID player) {
        String preference = get(player);
        return preference.equals(ChatColors.DEFAULT) ? ChatColors.defaultColor(player) : preference;
    }

    /** The effective color as a {@link NameColor}, ready for truecolor rendering. */
    public NameColor nameColor(UUID player) {
        return NameColor.of(effectiveColor(player)).orElse(NameColor.defaultFor(player));
    }

    public void set(UUID player, String input) {
        String color = ChatColors.parse(input).orElseThrow(() -> new IllegalArgumentException("Invalid chat color"));
        if (get(player).equals(color)) return;
        if (color.equals(ChatColors.DEFAULT)) colors.remove(player);
        else colors.put(player, color);
        setDirty();
    }

    public static ChatColorsSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ChatColorsSavedData data = new ChatColorsSavedData();
        CompoundTag entries = tag.getCompound("colors");
        for (String key : entries.getAllKeys()) {
            try {
                data.set(UUID.fromString(key), entries.getString(key));
            } catch (IllegalArgumentException exception) {
                LogUtils.getLogger().warn("Skipping invalid saved chat color for UUID {}", key, exception);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag entries = new CompoundTag();
        colors.forEach((uuid, color) -> entries.putString(uuid.toString(), color));
        tag.put("colors", entries);
        return tag;
    }
}
