package com.newhaven.core.mixin;

import com.newhaven.core.PortalReturnRouting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reverses vanilla coordinate scaling for ordinary Nether portal blocks. */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalScalingMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void newhaven$returnPlayersToElderAnchor(ServerLevel level, Entity entity, BlockPos entryPos,
                                                     CallbackInfoReturnable<DimensionTransition> callback) {
        if (level.dimension() == Level.NETHER && entity instanceof ServerPlayer player) {
            callback.setReturnValue(PortalReturnRouting.returnToAnchorOrSpawn(level, player, entryPos));
        }
    }

    @Redirect(
            method = "getPortalDestination",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;getTeleportationScale(Lnet/minecraft/world/level/dimension/DimensionType;Lnet/minecraft/world/level/dimension/DimensionType;)D")
    )
    private double newhaven$reversePortalScale(DimensionType source, DimensionType destination) {
        return 1.0 / DimensionType.getTeleportationScale(source, destination);
    }
}
