package com.newhaven.inventory.spoke;

import java.util.List;
import net.minecraft.world.inventory.AbstractContainerMenu;

public record ClassNameSpoke(String id, List<String> markers) implements InventorySpoke {
    @Override
    public boolean applies(AbstractContainerMenu menu, String screenClassName) {
        String menuName = menu.getClass().getName().toLowerCase();
        String screenName = screenClassName == null ? "" : screenClassName.toLowerCase();
        for (String marker : markers) {
            String needle = marker.toLowerCase();
            if (menuName.contains(needle) || screenName.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
