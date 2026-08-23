package com.newhaven.inventory.spoke;

import com.newhaven.inventory.ops.InventoryAction;
import com.newhaven.inventory.ops.SlotGroup;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public record SlotClassification(List<SlotRole> roles, Set<InventoryAction> actions, String spokeId) {
    public boolean has(SlotGroup group) {
        return roles.stream().anyMatch(role -> role.group() == group);
    }

    public static SlotClassification empty(String spokeId) {
        return new SlotClassification(List.of(), EnumSet.noneOf(InventoryAction.class), spokeId);
    }
}
