package com.newhaven.core.mixin;

import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Suppress the vanilla "floating too long" kick. {@code getMaximumFlyingTicks} is the airborne-tick
 * ceiling both the player check and the vehicle check compare against; once a client the server
 * believes is unsupported exceeds it, the player is disconnected ("{@code <name> was kicked for
 * floating too long!}"). On a laggy tick or a client/server position desync — routine while sailing a
 * Small Ships boat through dense ocean — a grounded player reads as airborne and is wrongly kicked.
 *
 * <p>When {@link NewHavenCoreConfig#ANTI_FLOAT_KICK_ENABLED} is on, force the ceiling to {@link
 * Integer#MAX_VALUE} so the timed kick can never fire. Legitimate flight is still bounded by the
 * normal flight/movement checks; this removes only the false disconnect, not the underlying lag.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketFloatKickMixin {

    @Inject(method = "getMaximumFlyingTicks", at = @At("HEAD"), cancellable = true)
    private void newhaven_core$suppressFloatKick(Entity entity, CallbackInfoReturnable<Integer> cir) {
        if (NewHavenCoreConfig.ANTI_FLOAT_KICK_ENABLED.get()) {
            cir.setReturnValue(Integer.MAX_VALUE);
        }
    }
}
