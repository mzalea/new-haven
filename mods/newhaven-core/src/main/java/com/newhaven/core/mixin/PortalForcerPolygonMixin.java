package com.newhaven.core.mixin;

import com.newhaven.core.PolygonBorders;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents vanilla portal lookup from selecting an existing exit outside a custom polygon. */
@Mixin(PortalForcer.class)
public abstract class PortalForcerPolygonMixin {
    @Shadow @Final protected ServerLevel level;

    /** Reversed normal-portal scaling makes vanilla's 128-block Overworld reuse radius too broad. */
    @ModifyConstant(method = "findClosestPortalPosition", constant = @Constant(intValue = 128))
    private int newhaven$normalOverworldPortalSearchRadius(int vanillaRadius) {
        return 64;
    }

    @Inject(method = "findClosestPortalPosition", at = @At("RETURN"), cancellable = true)
    private void newhaven$rejectPortalOutsidePolygon(BlockPos target, boolean isNether, WorldBorder worldBorder,
                                                     CallbackInfoReturnable<Optional<BlockPos>> callback) {
        callback.getReturnValue().filter(pos -> !PolygonBorders.contains(level, pos.getX() + 0.5, pos.getZ() + 0.5))
                .ifPresent(pos -> callback.setReturnValue(Optional.empty()));
    }
}
