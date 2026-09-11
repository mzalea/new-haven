package com.newhaven.gooddog;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, GoodDogMod.MOD_ID);

    /**
     * Home Marker — right-click your registered companion to bind its home to that spot.
     * Consumed only on success. The stored {@link net.minecraft.core.GlobalPos} is
     * dimension-aware. Handled by {@link HomeMarkerInteractions}.
     */
    public static final DeferredHolder<Item, Item> HOME_MARKER =
            ITEMS.register("home_marker", () -> new Item(new Item.Properties()));

    private ModItems() {}
}
