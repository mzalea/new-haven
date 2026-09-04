package com.newhaven.core;

/**
 * Pure decision for the thrasher ghost-spawn fix, split out from the mixin so it can be unit-tested
 * without booting Minecraft (mirrors the {@code TempoRates} / {@code MilkCooldown} split).
 *
 * <p>Upgrade Aquatic's {@code Thrasher.finalizeSpawn}, when it rolls the Great Thrasher upgrade on a
 * natural spawn, spawns the Great Thrasher and calls {@code this.discard()} on the placeholder
 * thrasher but still returns normally. The vanilla spawner then hands that already-removed thrasher to
 * {@code ServerLevel.addFreshEntity}, which logs
 * {@code "Tried to add entity upgrade_aquatic:thrasher but it was marked as removed already"} and
 * returns false. This decides whether a given add is that redundant ghost add: an entity that is
 * <em>already removed</em> and is a thrasher.
 *
 * <p>Skipping the add changes no behavior — a removed entity is never added either way
 * ({@code addFreshEntity} returns false for it regardless); we return that same false one step earlier,
 * before the warning fires. The Great Thrasher, added fresh and not removed, never matches.
 */
public final class ThrasherGhostGuard {

    /** Upgrade Aquatic's mod id — matched by string so newhaven-core keeps no dependency on the mod. */
    public static final String UPGRADE_AQUATIC = "upgrade_aquatic";
    /** The placeholder thrasher that discards itself in the Great Thrasher upgrade path. */
    public static final String THRASHER = "thrasher";
    /** Matched too, defensively; the Great Thrasher is never removed at add time, so it never hits this. */
    public static final String GREAT_THRASHER = "great_thrasher";

    private ThrasherGhostGuard() {}

    /**
     * @param isRemoved whether the entity being added is already marked removed
     * @param namespace the entity type's registry namespace
     * @param path      the entity type's registry path
     * @return true when this add is the redundant ghost-thrasher add and should be skipped silently
     */
    public static boolean shouldSuppressAdd(boolean isRemoved, String namespace, String path) {
        if (!isRemoved) {
            return false;
        }
        return UPGRADE_AQUATIC.equals(namespace) && (THRASHER.equals(path) || GREAT_THRASHER.equals(path));
    }
}
