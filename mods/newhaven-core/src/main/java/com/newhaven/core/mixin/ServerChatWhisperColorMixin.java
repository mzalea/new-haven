package com.newhaven.core.mixin;

import com.newhaven.core.ChatColorsSavedData;
import com.newhaven.core.ChatPresentation;
import com.newhaven.core.NewHavenCoreConfig;
import java.util.Optional;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Applies the player's chosen name color from {@link ChatColors} to /tell, /msg, and /w sender
 * names, matching the same coloring used for public chat in {@link ServerChatPresentationMixin}.
 *
 * <p>Only the chat-type decoration is modified — recipient routing, message content, signatures,
 * and filter masks are all untouched. Whispers remain private: this mixin runs inside
 * {@code ServerPlayer.sendChatMessage}, which is called individually for sender and recipient only,
 * never via {@code PlayerList.broadcastChatMessage}.
 *
 * <p>Chat type semantics for private messages:
 * <ul>
 *   <li>{@code MSG_COMMAND_INCOMING} (recipient sees "[sender → you]"): {@code name()} = sender's
 *       display name → apply sender's color.</li>
 *   <li>{@code MSG_COMMAND_OUTGOING} (sender sees "[you → recipient]"): {@code targetName()} =
 *       recipient's display name → apply recipient's color.</li>
 * </ul>
 */
@Mixin(ServerPlayer.class)
public abstract class ServerChatWhisperColorMixin {

    @Shadow
    public abstract ServerLevel serverLevel();

    @ModifyArg(
            method = "sendChatMessage",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/chat/OutgoingChatMessage;sendToPlayer("
                            + "Lnet/minecraft/server/level/ServerPlayer;Z"
                            + "Lnet/minecraft/network/chat/ChatType$Bound;)V"),
            index = 2)
    private ChatType.Bound newhaven_core$colorWhisperName(ChatType.Bound bound) {
        if (!NewHavenCoreConfig.CHAT_STYLED_ENABLED.get()) {
            return bound;
        }
        ResourceKey<ChatType> key = bound.chatType().unwrapKey().orElse(null);
        if (key == null) {
            return bound;
        }
        MinecraftServer server = serverLevel().getServer();
        if (ChatType.MSG_COMMAND_INCOMING.equals(key)) {
            return recolorNameComponent(bound, bound.name(), server);
        }
        if (ChatType.MSG_COMMAND_OUTGOING.equals(key)) {
            Optional<Component> target = bound.targetName();
            if (target.isEmpty()) {
                return bound;
            }
            Component colored = recolorComponent(target.get(), server);
            return new ChatType.Bound(bound.chatType(), bound.name(), Optional.of(colored));
        }
        return bound;
    }

    private static ChatType.Bound recolorNameComponent(ChatType.Bound bound, Component name,
            MinecraftServer server) {
        Component colored = recolorComponent(name, server);
        return colored == name ? bound
                : new ChatType.Bound(bound.chatType(), colored, bound.targetName());
    }

    private static Component recolorComponent(Component name, MinecraftServer server) {
        ServerPlayer named = server.getPlayerList().getPlayerByName(name.getString());
        if (named == null) {
            return name;
        }
        int rgb = ChatColorsSavedData.get(named.serverLevel()).nameColor(named.getUUID()).rgb;
        return ChatPresentation.recolor(name, rgb);
    }
}
