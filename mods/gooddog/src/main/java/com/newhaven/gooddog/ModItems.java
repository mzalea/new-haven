package com.newhaven.gooddog;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(GoodDogMod.MOD_ID);

    public static final DeferredItem<Item> RETRAINING_BISCUIT =
            ITEMS.register("retraining_biscuit",
                    () -> new RetrainingBiscuitItem(new Item.Properties()));

    public static final DeferredItem<Item> KEEPSAKE_COLLAR =
            ITEMS.register("keepsake_collar",
                    () -> new KeepsakeCollarItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> RESCUE_WHISTLE =
            ITEMS.register("rescue_whistle",
                    () -> new RescueWhistleItem(new Item.Properties().stacksTo(1)));

    private ModItems() {}
}
