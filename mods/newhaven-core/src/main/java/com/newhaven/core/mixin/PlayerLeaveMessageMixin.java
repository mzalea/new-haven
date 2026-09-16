package com.newhaven.core.mixin;

import com.newhaven.core.Msg;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Restyles the "left the server" broadcast into New Haven's event line
 * ({@code ‹ Name left the server}). Vanilla sends this from the connection's
 * {@code removePlayerFromWorld}, not from {@code PlayerList.remove}, so the leave line is injected
 * here (the join line stays in {@link PlayerListMessageMixin}). Replaces only the broadcast
 * component; disconnect handling is otherwise untouched. Config-gated; when off, vanilla wording
 * is broadcast unchanged.
 *
 * <p>{@code require = 0}: a mapping change degrades to vanilla text rather than blocking mod load.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerLeaveMessageMixin {

    @Shadow
    public ServerPlayer player;

    @ModifyArg(
            method = "removePlayerFromWorld",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage("
                            + "Lnet/minecraft/network/chat/Component;Z)V"),
            index = 0,
            require = 0)
    private Component newhaven_core$styleLeave(Component original) {
        return NewHavenCoreConfig.CHAT_STYLED_ENABLED.get() && NewHavenCoreConfig.CHAT_STYLED_JOIN_LEAVE.get()
                ? Msg.leave(player) : original;
    }
}
