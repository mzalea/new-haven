package com.newhaven.core.mixin.create;

import com.llamalad7.mixinextras.sugar.Local;
import com.newhaven.core.track.TrackSupport;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TrackPlacement.class, remap = false)
public abstract class TrackPlacementSupportMixin {
    @Shadow public static TrackPlacement.PlacementInfo cached;

    @Inject(method = "tryConnect", at = @At("HEAD"), require = 1)
    private static void newhaven$refreshPreview(Level level, Player player, BlockPos pos,
            BlockState state, ItemStack stack, boolean girder, boolean maximiseTurn,
            CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir) {
        // Create's cache key excludes the deck. Recompute when blocks are added/removed under
        // a stationary preview; the server already recomputes every request.
        if (level.isClientSide) {
            cached = null;
        }
    }

    // The first call is simulation, after geometry is final and before inventory/pavement/world edits.
    @Inject(method = "tryConnect", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/simibubi/create/content/trains/track/TrackPlacement;placeTracks(Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Z)Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;"),
            cancellable = true, require = 1)
    private static void newhaven$requireSupport(Level level, Player player, BlockPos pos,
            BlockState state, ItemStack stack, boolean girder, boolean maximiseTurn,
            CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir,
            @Local TrackPlacement.PlacementInfo info) {
        if (!TrackSupport.supportsPlan(level, (PlacementInfoAccessor) info)) {
            ((PlacementInfoAccessor) info).newhaven$valid(false);
            cir.setReturnValue(info.withMessage("newhaven_support"));
        }
    }
}
