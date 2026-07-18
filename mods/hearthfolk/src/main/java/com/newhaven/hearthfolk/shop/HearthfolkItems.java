package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkMod;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Item registration — the block item for the shop stand. */
public final class HearthfolkItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(HearthfolkMod.MOD_ID);

    public static final DeferredItem<BlockItem> SHOP_STAND =
            ITEMS.registerSimpleBlockItem("shop_stand", HearthfolkBlocks.SHOP_STAND);

    private HearthfolkItems() {}
}
