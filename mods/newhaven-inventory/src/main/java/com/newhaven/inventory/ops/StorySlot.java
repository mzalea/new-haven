package com.newhaven.inventory.ops;

import java.util.Objects;
import java.util.function.Predicate;

public final class StorySlot {
    private final SlotGroup group;
    private final int slotLimit;
    private final Predicate<StoryStack> accepts;
    private StoryStack stack;

    public StorySlot(SlotGroup group, StoryStack stack) {
        this(group, stack, 64, ignored -> true);
    }

    public StorySlot(SlotGroup group, StoryStack stack, int slotLimit, Predicate<StoryStack> accepts) {
        this.group = Objects.requireNonNull(group);
        this.stack = stack == null ? StoryStack.EMPTY : stack;
        this.slotLimit = slotLimit;
        this.accepts = Objects.requireNonNull(accepts);
    }

    public SlotGroup group() {
        return group;
    }

    public StoryStack stack() {
        return stack;
    }

    public void setStack(StoryStack stack) {
        this.stack = stack == null ? StoryStack.EMPTY : stack;
    }

    public int limitFor(StoryStack stack) {
        return Math.min(slotLimit, stack.maxStackSize());
    }

    public boolean accepts(StoryStack stack) {
        return accepts.test(stack);
    }
}
