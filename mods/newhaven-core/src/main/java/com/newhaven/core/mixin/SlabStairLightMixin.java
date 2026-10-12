package com.newhaven.core.mixin;

import com.newhaven.core.NewHavenCoreConfig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Light through slabs and stairs, Bedrock style. Vanilla Java gives single slabs and stairs
 * shape-based light occlusion: their solid faces block light, so a torch under a bottom slab
 * leaves the space above it dark and a slab roof casts a full shadow. {@code LightEngine} skips
 * the face shapes entirely when {@link BlockBehaviour.BlockStateBase#useShapeForLightOcclusion()}
 * is false, treating the block as open; this answers false for every single slab and every
 * stair, and leaves double slabs (full blocks) alone. Both sides, since the client lights chunks
 * too. Config-gated; off = vanilla. Same mechanism as the Fabric mod Slab Light.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class SlabStairLightMixin {

    @Inject(method = "useShapeForLightOcclusion", at = @At("HEAD"), cancellable = true)
    private void newhaven_core$letLightThroughSlabsAndStairs(CallbackInfoReturnable<Boolean> cir) {
        if (!NewHavenCoreConfig.SLAB_LIGHT_ENABLED.get()) {
            return;
        }
        BlockBehaviour.BlockStateBase self = (BlockBehaviour.BlockStateBase) (Object) this;
        Block block = self.getBlock();
        if (block instanceof SlabBlock) {
            if (self.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
                cir.setReturnValue(false);
            }
        } else if (block instanceof StairBlock) {
            cir.setReturnValue(false);
        }
    }
}
