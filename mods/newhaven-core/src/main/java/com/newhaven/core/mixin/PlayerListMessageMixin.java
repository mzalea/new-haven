package com.newhaven.core.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.newhaven.core.Msg;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Restyles the "joined the server" broadcast into New Haven's event line
 * ({@code › Name joined the server}). Replaces only the broadcast component; routing, hidden-chat
 * handling, and every other side effect of joining are untouched. The matching leave line lives in
 * {@link PlayerLeaveMessageMixin} (vanilla broadcasts it from the connection, not here).
 * Config-gated; when off, vanilla wording is broadcast unchanged.
 *
 * <p>{@code require = 0}: if a future mapping ever moves this broadcast, the injection quietly
 * no-ops (vanilla text) rather than failing mod load — a chat cosmetic must never keep the server
 * from booting.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMessageMixin {

    @ModifyArg(
            method = "placeNewPlayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage("
                            + "Lnet/minecraft/network/chat/Component;Z)V"),
            index = 0,
            require = 0)
    private Component newhaven_core$styleJoin(Component original, @Local(argsOnly = true) ServerPlayer player) {
        return NewHavenCoreConfig.CHAT_STYLED_ENABLED.get() && NewHavenCoreConfig.CHAT_STYLED_JOIN_LEAVE.get()
                ? Msg.join(player) : original;
    }
}
