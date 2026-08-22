package com.newhaven.inventory.ops;

import com.newhaven.inventory.spoke.SlotClassification;
import com.newhaven.inventory.spoke.SlotClassifier;
import com.newhaven.inventory.spoke.SlotRole;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class MenuInventoryOps {
    private MenuInventoryOps() {}

    public static void apply(ServerPlayer player, int containerId, InventoryAction action) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == null || menu.containerId != containerId || !menu.getCarried().isEmpty()
                || player.isSpectator() || !menu.stillValid(player)) {
            return;
        }
        SlotClassification classification = SlotClassifier.classify(menu, null);
        if (!classification.actions().contains(action)) {
            return;
        }

        List<ItemStack> beforeAll = snapshot(menu.slots);
        List<Slot> mutableSlots = mutableSlots(classification);
        List<ItemStack> beforeMutable = snapshot(mutableSlots);
        switch (action) {
            case SORT_CONTAINER -> sort(player, classification, SlotGroup.CONTAINER);
            case SORT_PLAYER -> sort(player, classification, SlotGroup.PLAYER_MAIN);
            case PUT_AWAY -> move(player, classification, SlotGroup.PLAYER_MAIN, SlotGroup.CONTAINER, stack -> true);
            case MATCH_IN -> {
                List<ItemStack> present = stacksIn(classification, SlotGroup.CONTAINER);
                move(player, classification, SlotGroup.PLAYER_MAIN, SlotGroup.CONTAINER,
                        stack -> containsSame(present, stack));
            }
            case TAKE_OUT -> move(player, classification, SlotGroup.CONTAINER, SlotGroup.PLAYER_MAIN, stack -> true);
        }

        List<ItemStack> afterAll = snapshot(menu.slots);
        if (!sameTotals(beforeAll, afterAll)) {
            restore(mutableSlots, beforeMutable);
            menu.broadcastChanges();
            return;
        }
        menu.broadcastChanges();
        player.displayClientMessage(Component.translatable(sameSlots(beforeAll, afterAll)
                ? "message.newhaven_inventory.no_change"
                : "message.newhaven_inventory.done"), true);
    }

    private static void sort(ServerPlayer player, SlotClassification classification, SlotGroup group) {
        List<Slot> targets = slots(classification, group).stream().filter(slot -> slot.mayPickup(player)).toList();
        List<ItemStack> original = snapshot(targets);
        List<ItemStack> stacks = new ArrayList<>();
        for (Slot target : targets) {
            ItemStack stack = target.getItem();
            if (!stack.isEmpty() && target.mayPickup(player)) {
                stacks.add(stack.copy());
            }
        }
        List<ItemStack> compacted = compact(stacks, group);
        for (Slot target : targets) {
            if (!target.getItem().isEmpty() && target.mayPickup(player)) {
                set(target, ItemStack.EMPTY);
            }
        }
        List<Slot> plannedTargets = plannedTargets(compacted, targets, group);
        for (ItemStack stack : compacted) {
            ItemStack remaining = stack.copy();
            moveInto(remaining, plannedTargets);
            if (!remaining.isEmpty()) {
                restore(targets, original);
                return;
            }
        }
    }

    private static void move(ServerPlayer player, SlotClassification classification, SlotGroup sourceGroup,
            SlotGroup targetGroup, Predicate<ItemStack> predicate) {
        List<Slot> sources = slots(classification, sourceGroup);
        List<Slot> targets = slots(classification, targetGroup);
        for (Slot source : sources) {
            ItemStack stack = source.getItem();
            if (stack.isEmpty() || !source.mayPickup(player) || !predicate.test(stack)) {
                continue;
            }
            ItemStack remaining = stack.copy();
            moveInto(remaining, targets);
            set(source, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
        }
    }

    private static void moveInto(ItemStack source, List<Slot> targets) {
        for (Slot target : targets) {
            ItemStack targetStack = target.getItem();
            if (source.isEmpty() || targetStack.isEmpty() || !ItemStack.isSameItemSameComponents(source, targetStack)
                    || !canPlace(target, source)) {
                continue;
            }
            int space = maxStackSize(target, source) - targetStack.getCount();
            if (space <= 0) {
                continue;
            }
            int moved = Math.min(space, source.getCount());
            targetStack.grow(moved);
            source.shrink(moved);
            set(target, targetStack);
        }
        for (Slot target : targets) {
            if (source.isEmpty()) {
                return;
            }
            if (!target.getItem().isEmpty() || !canPlace(target, source)) {
                continue;
            }
            int moved = Math.min(maxStackSize(target, source), source.getCount());
            ItemStack placed = source.copy();
            placed.setCount(moved);
            set(target, placed);
            source.shrink(moved);
        }
    }

    private static List<ItemStack> compact(List<ItemStack> stacks, SlotGroup group) {
        stacks.sort(Comparator.comparing(stack -> sortKey(stack, group)));
        List<ItemStack> compacted = new ArrayList<>();
        for (ItemStack stack : stacks) {
            ItemStack remaining = stack.copy();
            for (ItemStack existing : compacted) {
                if (remaining.isEmpty() || !ItemStack.isSameItemSameComponents(existing, remaining)) {
                    continue;
                }
                int space = existing.getMaxStackSize() - existing.getCount();
                if (space <= 0) {
                    continue;
                }
                int moved = Math.min(space, remaining.getCount());
                existing.grow(moved);
                remaining.shrink(moved);
            }
            while (!remaining.isEmpty()) {
                int moved = Math.min(remaining.getMaxStackSize(), remaining.getCount());
                ItemStack placed = remaining.copy();
                placed.setCount(moved);
                compacted.add(placed);
                remaining.shrink(moved);
            }
        }
        return compacted;
    }

    private static List<Slot> plannedTargets(List<ItemStack> stacks, List<Slot> targets, SlotGroup group) {
        int columns = columns(targets);
        if (columns <= 1 || stacks.isEmpty()) {
            return targets;
        }

        List<Slot> primary = new ArrayList<>();
        List<Slot> padding = new ArrayList<>();
        int targetIndex = 0;
        int spare = targets.size() - stacks.size();
        int previousCategory = category(stacks.getFirst(), group);
        int previousCategorySize = categorySize(stacks, 0, group);
        for (ItemStack stack : stacks) {
            int category = category(stack, group);
            if (category != previousCategory && targetIndex % columns != 0) {
                int nextCategorySize = categorySize(stacks, stack, group);
                int pad = columns - targetIndex % columns;
                if (shouldShelfBreak(targets.size(), columns, spare, pad, previousCategorySize, nextCategorySize, group)) {
                    int nextRow = Math.min(targets.size(), targetIndex + pad);
                    padding.addAll(targets.subList(targetIndex, nextRow));
                    targetIndex = nextRow;
                    spare -= pad;
                }
                previousCategorySize = nextCategorySize;
            }
            if (targetIndex >= targets.size()) {
                return targets;
            }
            primary.add(targets.get(targetIndex));
            targetIndex++;
            previousCategory = category;
        }
        primary.addAll(targets.subList(targetIndex, targets.size()));
        primary.addAll(padding);
        return primary;
    }

    private static boolean shouldShelfBreak(int slotCount, int columns, int spare, int pad, int previousSize, int nextSize,
            SlotGroup group) {
        if (pad == columns || spare < pad) {
            return false;
        }
        if (pad > 2) {
            return false;
        }
        if (group == SlotGroup.PLAYER_MAIN) {
            return previousSize >= 4 || nextSize >= 5;
        }
        if (slotCount >= 54) {
            return previousSize >= 3 || nextSize >= 4;
        }
        if (slotCount >= 27) {
            return previousSize >= 4 || nextSize >= 4;
        }
        return previousSize >= Math.max(4, columns / 2) || nextSize >= Math.max(4, columns / 2);
    }

    private static int categorySize(List<ItemStack> stacks, int start, SlotGroup group) {
        return categorySize(stacks, stacks.get(start), group);
    }

    private static int categorySize(List<ItemStack> stacks, ItemStack stack, SlotGroup group) {
        int category = category(stack, group);
        int size = 0;
        for (ItemStack candidate : stacks) {
            if (category(candidate, group) == category) {
                size++;
            }
        }
        return size;
    }

    private static int columns(List<Slot> slots) {
        Map<Integer, Long> xCounts = slots.stream().collect(Collectors.groupingBy(slot -> slot.x, Collectors.counting()));
        long fullRows = xCounts.values().stream().filter(count -> count > 1).count();
        return fullRows >= 2 ? (int) fullRows : slots.size();
    }

    private static int category(ItemStack stack, SlotGroup group) {
        return InventorySortKey.categoryOf(group, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    private static List<Slot> slots(SlotClassification classification, SlotGroup group) {
        return classification.roles().stream()
                .filter(role -> role.group() == group)
                .map(SlotRole::slot)
                .toList();
    }

    private static List<Slot> mutableSlots(SlotClassification classification) {
        return classification.roles().stream()
                .filter(role -> role.group() == SlotGroup.CONTAINER || role.group() == SlotGroup.PLAYER_MAIN)
                .map(SlotRole::slot)
                .toList();
    }

    private static List<ItemStack> stacksIn(SlotClassification classification, SlotGroup group) {
        return slots(classification, group).stream()
                .map(Slot::getItem)
                .filter(stack -> !stack.isEmpty())
                .map(ItemStack::copy)
                .toList();
    }

    private static boolean containsSame(List<ItemStack> stacks, ItemStack stack) {
        return stacks.stream().anyMatch(existing -> ItemStack.isSameItemSameComponents(existing, stack));
    }

    private static boolean canPlace(Slot slot, ItemStack stack) {
        return !stack.isEmpty() && slot.mayPlace(stack) && maxStackSize(slot, stack) > 0;
    }

    private static int maxStackSize(Slot slot, ItemStack stack) {
        return Math.min(stack.getMaxStackSize(), slot.getMaxStackSize(stack));
    }

    private static void set(Slot slot, ItemStack stack) {
        slot.set(stack);
        slot.setChanged();
    }

    private static String sortKey(ItemStack stack, SlotGroup group) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return InventorySortKey.of(group, id) + "|" + stack.getComponents();
    }

    private static List<ItemStack> snapshot(List<Slot> slots) {
        return slots.stream().map(slot -> slot.getItem().copy()).toList();
    }

    private static void restore(List<Slot> slots, List<ItemStack> snapshot) {
        for (int i = 0; i < slots.size(); i++) {
            set(slots.get(i), snapshot.get(i).copy());
        }
    }

    private static boolean sameTotals(List<ItemStack> a, List<ItemStack> b) {
        return piles(a).sameAs(piles(b));
    }

    private static boolean sameSlots(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            ItemStack left = a.get(i);
            ItemStack right = b.get(i);
            if (!ItemStack.isSameItemSameComponents(left, right) || left.getCount() != right.getCount()) {
                return false;
            }
        }
        return true;
    }

    private static Piles piles(List<ItemStack> stacks) {
        Piles piles = new Piles();
        for (ItemStack stack : stacks) {
            piles.add(stack);
        }
        return piles;
    }

    private static final class Piles {
        private final List<ItemStack> stacks = new ArrayList<>();

        void add(ItemStack stack) {
            if (stack.isEmpty()) {
                return;
            }
            for (ItemStack existing : stacks) {
                if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    existing.grow(stack.getCount());
                    return;
                }
            }
            stacks.add(stack.copy());
        }

        boolean sameAs(Piles other) {
            if (stacks.size() != other.stacks.size()) {
                return false;
            }
            for (ItemStack stack : stacks) {
                boolean matched = other.stacks.stream().anyMatch(candidate ->
                        ItemStack.isSameItemSameComponents(stack, candidate)
                                && stack.getCount() == candidate.getCount());
                if (!matched) {
                    return false;
                }
            }
            return true;
        }
    }
}
