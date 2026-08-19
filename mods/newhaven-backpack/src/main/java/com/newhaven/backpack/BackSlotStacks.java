package com.newhaven.backpack;

import java.util.AbstractList;
import java.util.List;

import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Bridges Backpacked's equipped-stack storage onto the Curios "back" slot.
 *
 * <p>Backpacked funnels every read and write of "which stack is the equipped backpack" through
 * {@code BackpackHelper.getBackpacks(Player)}. {@link com.newhaven.backpack.mixin.BackpackHelperMixin}
 * repoints that one method at {@link #view(IDynamicStackHandler)}, so open, right-click equip,
 * in-place {@code saveItemsToStack()} persistence, and the render cosmetic feed all follow the
 * Curios slot with no further changes.
 */
public final class BackSlotStacks {

    /** The Curios slot identifier we live in. Matches data/newhaven_backpack/curios/entities/back.json. */
    public static final String SLOT = "back";

    private BackSlotStacks() {}

    /** The live back-slot handler, or {@code null} if the Curios inventory isn't resolvable yet. */
    public static IDynamicStackHandler handler(Player player) {
        return CuriosApi.getCuriosInventory(player)
                .flatMap(inventory -> inventory.getStacksHandler(SLOT))
                .map(ICurioStacksHandler::getStacks)
                .orElse(null);
    }

    /**
     * A {@link NonNullList} whose elements <em>are</em> the live back-slot stacks:
     * {@code get}/{@code set}/{@code size} delegate straight to the handler. Backpacked's
     * getBackpackStack / setBackpackStack / equipBackpack read and write through it, and its
     * {@code saveItemsToStack()} mutates the very {@link ItemStack} instance the handler holds
     * (in place), so contents persist when Curios serializes the slot — no copy, no divergence.
     *
     * <p>Accesses are range-guarded rather than assuming a size. Backpacked's getBackpackStack
     * gates on its {@code maxEquipable} config (default 5), then indexes this list — so it can ask
     * for indices past the single back slot. Out-of-range reads return EMPTY and writes no-op,
     * making the repoint correct regardless of how {@code maxEquipable} is configured.
     */
    public static NonNullList<ItemStack> view(IDynamicStackHandler handler) {
        List<ItemStack> backing = new AbstractList<>() {
            @Override
            public ItemStack get(int index) {
                return index >= 0 && index < handler.getSlots()
                        ? handler.getStackInSlot(index)
                        : ItemStack.EMPTY;
            }

            @Override
            public ItemStack set(int index, ItemStack value) {
                if (index < 0 || index >= handler.getSlots()) {
                    return ItemStack.EMPTY;
                }
                ItemStack previous = handler.getStackInSlot(index);
                handler.setStackInSlot(index, value);
                return previous;
            }

            @Override
            public int size() {
                return handler.getSlots();
            }
        };
        return new BackSlotList(backing);
    }

    /** Exposes NonNullList's protected list-backed constructor so the view above can wrap the handler. */
    private static final class BackSlotList extends NonNullList<ItemStack> {
        private BackSlotList(List<ItemStack> backing) {
            super(backing, ItemStack.EMPTY);
        }
    }
}
