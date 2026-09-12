package com.newhaven.core.mixin.create;

import com.newhaven.core.track.TrackSupport;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class TrackItemSupportMixin {
    // TrackBlockItem inherits this gate. Covers direct place(), offhand and ordinary useOn().
    @Inject(method = "canPlace", at = @At("HEAD"), cancellable = true, require = 1)
    private void newhaven$requireSupport(BlockPlaceContext context, BlockState state,
            CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof TrackBlockItem
                && !TrackSupport.supportsBlock(context.getLevel(), context.getClickedPos())) {
            if (context.getPlayer() != null) {
                context.getPlayer().displayClientMessage(Component.translatable(
                        "create.track.newhaven_support"), true);
            }
            cir.setReturnValue(false);
        }
    }
}
