package com.newhaven.core;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Changes only the unsigned chat-type decoration; never edits or replaces a PlayerChatMessage. */
public final class ChatPresentation {
    public static final ResourceKey<ChatType> CHAT = ResourceKey.create(
            Registries.CHAT_TYPE, ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "chat"));

    private ChatPresentation() {}

    public static ChatType.Bound decorate(ServerPlayer player, ChatType.Bound original) {
        String color = ChatColorsSavedData.get(player.serverLevel()).effectiveColor(player.getUUID());
        var name = colorName(original.name(), ChatColors.formatting(color));
        return new ChatType.Bound(player.registryAccess().registryOrThrow(Registries.CHAT_TYPE)
                .getHolderOrThrow(CHAT), name, original.targetName());
    }

    /** Apply a color to a display name component for use in chat decoration. */
    public static MutableComponent recolor(Component original, ChatFormatting color) {
        return colorName(original, color);
    }

    private static MutableComponent colorName(Component original, ChatFormatting color) {
        // NeoForge wraps the team-formatted name in a sibling component. Copy each sibling so its
        // explicit team color cannot hide the preference; never mutate the cached display name.
        MutableComponent copy = original.plainCopy().setStyle(original.getStyle().withColor(color));
        original.getSiblings().forEach(sibling -> copy.append(colorName(sibling, color)));
        return copy;
    }
}
