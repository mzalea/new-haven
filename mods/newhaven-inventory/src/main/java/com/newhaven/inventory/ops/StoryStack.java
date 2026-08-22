package com.newhaven.inventory.ops;

import java.util.Objects;

public final class StoryStack {
    public static final StoryStack EMPTY = new StoryStack("", 0, 64);

    private final String key;
    private int count;
    private final int maxStackSize;

    public StoryStack(String key, int count, int maxStackSize) {
        this.key = Objects.requireNonNull(key);
        this.count = count;
        this.maxStackSize = maxStackSize;
    }

    public static StoryStack of(String key, int count) {
        return new StoryStack(key, count, 64);
    }

    public boolean isEmpty() {
        return count <= 0 || key.isEmpty();
    }

    public String key() {
        return key;
    }

    public int count() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }

    public int maxStackSize() {
        return maxStackSize;
    }

    public StoryStack copy() {
        return isEmpty() ? EMPTY : new StoryStack(key, count, maxStackSize);
    }
}
