package com.newhaven.core.mixin;

import com.newhaven.core.PolygonBorders;
import java.util.Optional;
import java.util.Comparator;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.BlockUtil;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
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

    @ModifyVariable(method = "createPortal", at = @At("HEAD"), argsOnly = true)
    private BlockPos newhaven$fitPortalTarget(BlockPos target, BlockPos original, Direction.Axis axis) {
        if (!PolygonBorders.active(level)) return target;
        return PolygonBorders.portalTarget(level, target, axis).orElse(target);
    }

    @Inject(method = "createPortal", at = @At("HEAD"), cancellable = true)
    private void newhaven$rejectImpossibleFrame(BlockPos target, Direction.Axis axis,
                                                CallbackInfoReturnable<Optional<BlockUtil.FoundRectangle>> callback) {
        if (PolygonBorders.active(level) && PolygonBorders.portalTarget(level, target, axis).isEmpty())
            callback.setReturnValue(Optional.empty());
    }

    @Inject(method = "canHostFrame", at = @At("HEAD"), cancellable = true)
    private void newhaven$keepEntireFrameInside(BlockPos base, BlockPos.MutableBlockPos offset, Direction direction,
                                                int offsetScale, CallbackInfoReturnable<Boolean> callback) {
        if (PolygonBorders.active(level) && !PolygonBorders.frameFits(level, base, direction.getAxis()))
            callback.setReturnValue(false);
    }

    @Inject(method = "findClosestPortalPosition", at = @At("HEAD"), cancellable = true)
    private void newhaven$selectPortalInsidePolygon(BlockPos target, boolean isNether, WorldBorder worldBorder,
                                                     CallbackInfoReturnable<Optional<BlockPos>> callback) {
        if (!PolygonBorders.active(level)) return;
        PoiManager pois = level.getPoiManager();
        int radius = isNether ? 16 : 64;
        pois.ensureLoadedAndValid(level, target, radius);
        callback.setReturnValue(pois.getInSquare(type -> type.is(PoiTypes.NETHER_PORTAL), target, radius,
                        PoiManager.Occupancy.ANY).map(PoiRecord::getPos)
                .filter(worldBorder::isWithinBounds)
                .filter(pos -> level.getBlockState(pos).hasProperty(BlockStateProperties.HORIZONTAL_AXIS))
                .filter(pos -> PolygonBorders.portalInteriorFits(level, pos))
                .min(Comparator.<BlockPos>comparingDouble(pos -> pos.distSqr(target)).thenComparingInt(Vec3i::getY)));
    }
}
