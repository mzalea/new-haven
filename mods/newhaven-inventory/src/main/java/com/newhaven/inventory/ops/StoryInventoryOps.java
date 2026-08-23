package com.newhaven.inventory.ops;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class StoryInventoryOps {
    private StoryInventoryOps() {}

    public static void apply(List<StorySlot> slots, InventoryAction action) {
        switch (action) {
            case SORT_CONTAINER -> sort(slots, SlotGroup.CONTAINER);
            case SORT_PLAYER -> sort(slots, SlotGroup.PLAYER_MAIN);
            case PUT_AWAY -> move(slots, SlotGroup.PLAYER_MAIN, SlotGroup.CONTAINER, stack -> true);
            case MATCH_IN -> {
                Set<String> present = keysIn(slots, SlotGroup.CONTAINER);
                move(slots, SlotGroup.PLAYER_MAIN, SlotGroup.CONTAINER, stack -> present.contains(stack.key()));
            }
            case TAKE_OUT -> move(slots, SlotGroup.CONTAINER, SlotGroup.PLAYER_MAIN, stack -> true);
        }
    }

    private static void sort(List<StorySlot> slots, SlotGroup group) {
        List<StorySlot> targets = slots.stream().filter(slot -> slot.group() == group).toList();
        List<StoryStack> original = targets.stream().map(slot -> slot.stack().copy()).toList();
        List<StoryStack> stacks = new ArrayList<>();
        for (StorySlot slot : targets) {
            if (!slot.stack().isEmpty()) {
                stacks.add(slot.stack().copy());
            }
        }
        List<StoryStack> compacted = compact(stacks, group);
        for (StorySlot slot : targets) {
            slot.setStack(StoryStack.EMPTY);
        }
        List<StorySlot> paddedTargets = plannedTargets(compacted, targets, group);
        for (StoryStack stack : compacted) {
            StoryStack remaining = stack.copy();
            int leftover = moveInto(remaining, paddedTargets);
            if (leftover > 0) {
                for (int i = 0; i < targets.size(); i++) {
                    targets.get(i).setStack(original.get(i));
                }
                return;
            }
        }
    }

    private static void move(List<StorySlot> slots, SlotGroup sourceGroup, SlotGroup targetGroup,
            Predicate<StoryStack> predicate) {
        List<StorySlot> sources = slots.stream().filter(slot -> slot.group() == sourceGroup).toList();
        List<StorySlot> targets = slots.stream().filter(slot -> slot.group() == targetGroup).toList();
        for (StorySlot source : sources) {
            StoryStack stack = source.stack();
            if (stack.isEmpty() || !predicate.test(stack)) {
                continue;
            }
            int remaining = moveInto(stack, targets);
            source.setStack(remaining <= 0 ? StoryStack.EMPTY : new StoryStack(stack.key(), remaining, stack.maxStackSize()));
        }
    }

    private static int moveInto(StoryStack source, List<StorySlot> targets) {
        int remaining = source.count();
        for (StorySlot target : targets) {
            StoryStack targetStack = target.stack();
            if (targetStack.isEmpty() || !targetStack.key().equals(source.key()) || !target.accepts(source)) {
                continue;
            }
            int space = target.limitFor(source) - targetStack.count();
            if (space <= 0) {
                continue;
            }
            int moved = Math.min(space, remaining);
            targetStack.setCount(targetStack.count() + moved);
            remaining -= moved;
            if (remaining <= 0) {
                return 0;
            }
        }
        for (StorySlot target : targets) {
            if (!target.stack().isEmpty() || !target.accepts(source)) {
                continue;
            }
            int moved = Math.min(target.limitFor(source), remaining);
            target.setStack(new StoryStack(source.key(), moved, source.maxStackSize()));
            remaining -= moved;
            if (remaining <= 0) {
                return 0;
            }
        }
        return remaining;
    }

    private static List<StoryStack> compact(List<StoryStack> stacks, SlotGroup group) {
        stacks.sort(Comparator.comparing(stack -> InventorySortKey.of(group, stack.key())));
        List<StoryStack> compacted = new ArrayList<>();
        for (StoryStack stack : stacks) {
            int remaining = stack.count();
            for (StoryStack existing : compacted) {
                if (!existing.key().equals(stack.key())) {
                    continue;
                }
                int space = existing.maxStackSize() - existing.count();
                if (space <= 0) {
                    continue;
                }
                int moved = Math.min(space, remaining);
                existing.setCount(existing.count() + moved);
                remaining -= moved;
                if (remaining <= 0) {
                    break;
                }
            }
            while (remaining > 0) {
                int moved = Math.min(stack.maxStackSize(), remaining);
                compacted.add(new StoryStack(stack.key(), moved, stack.maxStackSize()));
                remaining -= moved;
            }
        }
        return compacted;
    }

    private static List<StorySlot> plannedTargets(List<StoryStack> stacks, List<StorySlot> targets, SlotGroup group) {
        int columns = columns(targets);
        if (columns <= 1 || stacks.isEmpty()) {
            return targets;
        }

        List<StorySlot> primary = new ArrayList<>();
        List<StorySlot> padding = new ArrayList<>();
        int targetIndex = 0;
        int spare = targets.size() - stacks.size();
        int previousCategory = InventorySortKey.categoryOf(group, stacks.getFirst().key());
        int previousCategorySize = categorySize(stacks, stacks.getFirst(), group);
        for (StoryStack stack : stacks) {
            int category = InventorySortKey.categoryOf(group, stack.key());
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

    private static int categorySize(List<StoryStack> stacks, StoryStack stack, SlotGroup group) {
        int category = InventorySortKey.categoryOf(group, stack.key());
        int size = 0;
        for (StoryStack candidate : stacks) {
            if (InventorySortKey.categoryOf(group, candidate.key()) == category) {
                size++;
            }
        }
        return size;
    }

    private static int columns(List<StorySlot> slots) {
        return Math.min(9, slots.size());
    }

    private static Set<String> keysIn(List<StorySlot> slots, SlotGroup group) {
        Set<String> keys = new HashSet<>();
        for (StorySlot slot : slots) {
            if (slot.group() == group && !slot.stack().isEmpty()) {
                keys.add(slot.stack().key());
            }
        }
        return keys;
    }
}
