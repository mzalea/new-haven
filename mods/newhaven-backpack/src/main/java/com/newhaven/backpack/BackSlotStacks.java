package com.newhaven.backpack;

import java.util.AbstractList;
import java.util.List;

import com.mrcrayfish.backpacked.item.BackpackItem;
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
    public static NonNullList<ItemStack> view(Player player, IDynamicStackHandler handler) {
        List<ItemStack> backing = new AbstractList<>() {
            @Override
            public ItemStack get(int index) {
                ItemStack stack = index >= 0 && index < handler.getSlots()
                        ? handler.getStackInSlot(index)
                        : ItemStack.EMPTY;
                // The Curios "back" slot also accepts other back-worn curios (an elytra, say).
                // Backpacked casts every non-empty stack this list yields straight to BackpackItem
                // (streamNonNullBackpackInventories -> GetBackpackInventory, every tick), so a
                // non-backpack here crashes the player tick. Expose only real backpacks to Backpacked;
                // anything else reads as EMPTY so Backpacked skips it while Curios keeps handling it.
                return stack.getItem() instanceof BackpackItem ? stack : ItemStack.EMPTY;
            }

            @Override
            public ItemStack set(int index, ItemStack value) {
                if (index < 0 || index >= handler.getSlots()) {
                    return ItemStack.EMPTY;
                }
                ItemStack previous = handler.getStackInSlot(index);
                // Shared-slot guard. The "back" slot also holds an elytra (or any non-backpack curio).
                // Backpacked equips by writing its stack here and discarding set()'s return value
                // (setBackpackStack pops it); worse, get() hides the elytra from it, so it believes the
                // slot was empty. A backpack equipped over an elytra would therefore silently destroy the
                // elytra. Hand the evicted non-backpack back to the player instead, so equipping a
                // backpack *swaps* the elytra off rather than eating it. Server-side only — the client's
                // view is re-synced by Curios, and mutating the client inventory here would desync.
                if (!value.isEmpty() && !previous.isEmpty()
                        && !(previous.getItem() instanceof BackpackItem)
                        && !player.level().isClientSide) {
                    ItemStack evicted = previous.copy();
                    if (!player.getInventory().add(evicted)) {
                        player.drop(evicted, false);
                    }
                }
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
