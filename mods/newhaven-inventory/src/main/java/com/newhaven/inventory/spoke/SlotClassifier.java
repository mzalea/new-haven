package com.newhaven.inventory.spoke;

import com.newhaven.inventory.ops.InventoryAction;
import com.newhaven.inventory.ops.SlotGroup;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public final class SlotClassifier {
    private static final List<InventorySpoke> SPOKES = List.of(
            new ClassNameSpoke("backpacked", List.of("backpacked", "backpack")),
            new ClassNameSpoke("small_ships", List.of("smallships", "small_ships", "ship")),
            new ClassNameSpoke("lootr", List.of("lootr")),
            new ClassNameSpoke("supplementaries", List.of("supplementaries", "shelf")),
            new ClassNameSpoke("storage_drawers", List.of("storagedrawers", "storage_drawers", "drawer")));

    private SlotClassifier() {}

    public static SlotClassification classify(AbstractContainerMenu menu, String screenClassName) {
        InventorySpoke spoke = SPOKES.stream()
                .filter(candidate -> candidate.applies(menu, null))
                .findFirst()
                .orElse(null);
        String spokeId = spoke == null ? "generic" : spoke.id();

        List<SlotRole> roles = new ArrayList<>();
        boolean hasContainer = false;
        boolean hasPlayerMain = false;
        for (Slot slot : menu.slots) {
            SlotGroup generic = genericGroup(menu, slot);
            SlotGroup group = spoke == null ? generic : spoke.groupFor(menu, slot, generic);
            if (group == SlotGroup.CONTAINER) {
                hasContainer = true;
            } else if (group == SlotGroup.PLAYER_MAIN) {
                hasPlayerMain = true;
            }
            roles.add(new SlotRole(slot, group));
        }

        EnumSet<InventoryAction> actions = EnumSet.noneOf(InventoryAction.class);
        if (hasPlayerMain) {
            actions.add(InventoryAction.SORT_PLAYER);
        }
        if (hasContainer && isStorageLike(menu)) {
            actions.add(InventoryAction.SORT_CONTAINER);
            actions.add(InventoryAction.PUT_AWAY);
            actions.add(InventoryAction.MATCH_IN);
            actions.add(InventoryAction.TAKE_OUT);
        }
        return new SlotClassification(List.copyOf(roles), actions, spokeId);
    }

    private static SlotGroup genericGroup(AbstractContainerMenu menu, Slot slot) {
        if (isIgnoredSlot(slot)) {
            return SlotGroup.IGNORED;
        }
        if (slot.container instanceof Inventory) {
            int index = slot.getContainerSlot();
            if (index >= 0 && index < 9) {
                return SlotGroup.HOTBAR;
            }
            if (index >= 9 && index < 36) {
                return SlotGroup.PLAYER_MAIN;
            }
            return SlotGroup.IGNORED;
        }
        return SlotGroup.CONTAINER;
    }

    private static boolean isIgnoredSlot(Slot slot) {
        String slotName = slot.getClass().getName().toLowerCase();
        String containerName = slot.container.getClass().getName().toLowerCase();
        return slotName.contains("result")
                || slotName.contains("output")
                || slotName.contains("fake")
                || slotName.contains("ghost")
                || slotName.contains("upgrade")
                || slotName.contains("deleted")
                || containerName.contains("result")
                || containerName.contains("crafting")
                || containerName.contains("filter")
                || containerName.contains("upgrade");
    }

    private static boolean isStorageLike(AbstractContainerMenu menu) {
        String menuName = menu.getClass().getName().toLowerCase();
        if (isDeniedStorageMenu(menuName)) {
            return false;
        }
        return menuName.contains("chestmenu")
                || menuName.contains("shulkerboxmenu")
                || menuName.contains("hoppermenu")
                || menuName.contains("dispensermenu")
                || menuName.contains("backpackcontainermenu")
                || menuName.contains("backpackshelfmenu")
                || menuName.contains("shipcontainermenu")
                || menuName.contains("sackcontainermenu")
                || menuName.contains("safecontainermenu")
                || menuName.contains("presentcontainermenu")
                || menuName.contains("variablesizecontainermenu")
                || menuName.contains("fridgemenu")
                || menuName.contains("countermenu")
                || menuName.contains("spicerackmenu")
                || menuName.contains("fruitbasketmenu")
                || menuName.contains("lootr");
    }

    private static boolean isDeniedStorageMenu(String menuName) {
        return menuName.contains("trash")
                || menuName.contains("kitchenmenu")
                || menuName.contains("ovenmenu")
                || menuName.contains("backpackmanagementmenu")
                || menuName.contains("containerdrawers")
                || menuName.contains("framing")
                || menuName.contains("cannon")
                || menuName.contains("noticeboard")
                || menuName.contains("pulley")
                || menuName.contains("crafting")
                || menuName.contains("furnace")
                || menuName.contains("smoker")
                || menuName.contains("blastfurnace")
                || menuName.contains("merchant")
                || menuName.contains("trade")
                || menuName.contains("anvil")
                || menuName.contains("smithing")
                || menuName.contains("grindstone")
                || menuName.contains("enchant")
                || menuName.contains("brewing")
                || menuName.contains("loom")
                || menuName.contains("stonecutter")
                || menuName.contains("beacon");
    }
}
