package com.newhaven.inventory.spoke;

import com.newhaven.inventory.ops.SlotGroup;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public interface InventorySpoke {
    String id();

    boolean applies(AbstractContainerMenu menu, String screenClassName);

    default SlotGroup groupFor(AbstractContainerMenu menu, Slot slot, SlotGroup generic) {
        return generic;
    }
}
