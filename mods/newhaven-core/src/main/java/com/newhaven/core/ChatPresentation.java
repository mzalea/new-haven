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
        String color = ChatColorsSavedData.get(player.serverLevel()).get(player.getUUID());
        var name = color.equals("default") ? original.name().copy()
                : colorName(original.name(), ChatColors.formatting(color));
        // A plain default name stays white rather than inheriting the gray body. Existing team/name
        // style, identity hover and insertion/click actions remain attached to the copied component.
        if (name.getStyle().getColor() == null) name.withStyle(ChatFormatting.WHITE);
        return new ChatType.Bound(player.registryAccess().registryOrThrow(Registries.CHAT_TYPE)
                .getHolderOrThrow(CHAT), name, original.targetName());
    }

    private static MutableComponent colorName(Component original, ChatFormatting color) {
        // NeoForge wraps the team-formatted name in a sibling component. Copy each sibling so its
        // explicit team color cannot hide the preference; never mutate the cached display name.
        MutableComponent copy = original.plainCopy().setStyle(original.getStyle().withColor(color));
        original.getSiblings().forEach(sibling -> copy.append(colorName(sibling, color)));
        return copy;
    }
}
