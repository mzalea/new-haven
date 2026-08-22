package com.newhaven.inventory.spoke;

import com.newhaven.inventory.ops.SlotGroup;
import net.minecraft.world.inventory.Slot;

public record SlotRole(Slot slot, SlotGroup group) {}
