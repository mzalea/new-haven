package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkMod;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Block registration. v1 ships exactly one block: the shop stand (Law 6). */
public final class HearthfolkBlocks {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(HearthfolkMod.MOD_ID);

    public static final DeferredBlock<ShopStandBlock> SHOP_STAND =
            BLOCKS.registerBlock("shop_stand", ShopStandBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.WOOD)
                            .strength(2.0f)
                            .noOcclusion());

    private HearthfolkBlocks() {}
}
