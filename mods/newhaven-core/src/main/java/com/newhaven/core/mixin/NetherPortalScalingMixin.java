package com.newhaven.core.mixin;

import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Reverses vanilla coordinate scaling for ordinary Nether portal blocks. */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalScalingMixin {
    @Redirect(
            method = "getPortalDestination",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;getTeleportationScale(Lnet/minecraft/world/level/dimension/DimensionType;Lnet/minecraft/world/level/dimension/DimensionType;)D")
    )
    private double newhaven$reversePortalScale(DimensionType source, DimensionType destination) {
        return 1.0 / DimensionType.getTeleportationScale(source, destination);
    }
}
