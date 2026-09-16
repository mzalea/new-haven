package com.newhaven.core.mixin;

import com.newhaven.core.Msg;
import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Wraps the broadcast death message in New Haven's death tone with the leading divider bar
 * ({@code │ Zeno was slain by ...}), keeping Mojang's full death-message variety and its
 * attacker/name hovers intact — {@link Msg#death} only recolors uncolored text and prepends the bar.
 * The player's own death screen (the combat-kill packet) is left untouched.
 *
 * <p>Targets only the all-players {@code broadcastSystemMessage(Component, boolean)} path in
 * {@code die}; team-scoped death visibility keeps vanilla wording. {@code require = 0} so a mapping
 * change degrades to vanilla text rather than blocking mod load.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathMessageMixin {

    @ModifyArg(
            method = "die",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage("
                            + "Lnet/minecraft/network/chat/Component;Z)V"),
            index = 0,
            require = 0)
    private Component newhaven_core$styleDeath(Component original) {
        if (!NewHavenCoreConfig.CHAT_STYLED_ENABLED.get() || !NewHavenCoreConfig.CHAT_STYLED_DEATH.get()) {
            return original;
        }
        return Msg.death(original);
    }
}
