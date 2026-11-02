package com.newhaven.core.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps Create's cached generator prediction consistent with the pack's CobbleGen rules. */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.kinetics.drill.CobbleGenOptimisation", remap = false)
public class CreateCobbleGenOptimisationMixin {
    @Inject(
            method = "determineOutput(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lcom/simibubi/create/content/kinetics/drill/CobbleGenOptimisation$CobbleGenBlockConfiguration;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), cancellable = true, require = 1)
    private static void newhaven_core$correctGeneratorPrediction(CallbackInfoReturnable<BlockState> cir) {
        if (!ModList.get().isLoaded("cobblegen")) {
            return;
        }
        BlockState predicted = cir.getReturnValue();
        if (predicted == null) {
            return;
        }
        // A stale cobblestone/stone block now fails Create's equality check and breaks normally.
        // Once CobbleGen regenerates it, the matching deepslate can use cached harvesting again.
        if (predicted.is(Blocks.COBBLESTONE)) {
            cir.setReturnValue(Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        } else if (predicted.is(Blocks.STONE)) {
            cir.setReturnValue(Blocks.DEEPSLATE.defaultBlockState());
        }
    }
}
