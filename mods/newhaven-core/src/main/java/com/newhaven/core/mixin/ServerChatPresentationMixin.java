package com.newhaven.core.mixin;

import com.newhaven.core.ChatPresentation;
import net.minecraft.network.chat.ChatType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Normal public player chat only: keep vanilla's broadcast, signatures, filter masks and reporting. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerChatPresentationMixin {
    @Shadow public ServerPlayer player;

    @ModifyArg(method = "broadcastChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V"),
            index = 2)
    private ChatType.Bound newhaven$styleChat(ChatType.Bound original) {
        return ChatPresentation.decorate(player, original);
    }
}
