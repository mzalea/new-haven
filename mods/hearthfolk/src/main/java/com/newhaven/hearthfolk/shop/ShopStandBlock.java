package com.newhaven.hearthfolk.shop;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The one mod-shipped block (Law 6). Kept intentionally minimal: it owns a
 * {@link ShopStandBlockEntity} and renders as an ordinary model. Interacting
 * shows the wares (and who runs the stall) — it never hands items to anyone,
 * because the stand is a protected container (§3.3). Removal drops the contents.
 */
public class ShopStandBlock extends BaseEntityBlock {

    public static final MapCodec<ShopStandBlock> CODEC = simpleCodec(ShopStandBlock::new);

    public ShopStandBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShopStandBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof ShopStandBlockEntity stand) {
            // Server-side chat is the vanilla-visible wares readout until a
            // block-entity renderer lands (NEEDS-EYES). Never extracts.
            if (!stand.isClaimed()) {
                player.displayClientMessage(Component.literal("An empty market stand, waiting to be claimed."), false);
            } else if (stand.isEmpty()) {
                player.displayClientMessage(Component.literal("The stall is tended but bare today."), false);
            } else {
                player.displayClientMessage(Component.literal("Wares: " + waresSummary(stand)), false);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static String waresSummary(ShopStandBlockEntity stand) {
        StringBuilder sb = new StringBuilder();
        var handler = stand.contents();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack in = handler.getStackInSlot(slot);
            if (!in.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(in.getCount()).append("× ").append(in.getHoverName().getString());
            }
        }
        return sb.toString();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof ShopStandBlockEntity stand) {
                // Stand going missing = drop its stock and clear the claim, no
                // error state (Law 4). Registry claim cleanup is handled by the
                // break/registry hook; the BE clears its own owner here.
                net.minecraft.world.Containers.dropContents(level, pos, stand.asDroppableContainer());
                stand.releaseClaim();
            }
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return null; // dumb block — no per-tick logic (Law 7)
    }
}
