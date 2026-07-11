package com.newhaven.hearthfolk.role.cartographer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The locate cache is the lane's watch item (spec §5.5.2): it must bound repeat
 * {@code /locate} calls to one per key, including caching a "nothing found" miss
 * so a village with no in-range structure does not re-scan every interact.
 */
class ChartLocateCacheTest {

    @Test
    void locatesOncePerKeyThenServesFromCache() {
        ChartLocateCache<String, String> cache = new ChartLocateCache<>();

        Optional<String> first = cache.getOrLocate("wreck", () -> Optional.of("pos-1"));
        Optional<String> second = cache.getOrLocate("wreck", () -> Optional.of("pos-2"));

        assertEquals(Optional.of("pos-1"), first);
        assertEquals(Optional.of("pos-1"), second, "second read is served from the cache, not re-located");
        assertEquals(1, cache.locateCount(), "the locator ran exactly once for the key");
    }

    @Test
    void cachesTheMissSoAnEmptyResultDoesNotRescan() {
        ChartLocateCache<String, String> cache = new ChartLocateCache<>();

        assertTrue(cache.getOrLocate("monument", Optional::empty).isEmpty());
        assertTrue(cache.getOrLocate("monument", () -> Optional.of("late")).isEmpty(),
                "a cached miss stays a miss until invalidated");
        assertEquals(1, cache.locateCount(), "a missing structure is scanned once, not on every interact");
    }

    @Test
    void distinctKeysLocateIndependently() {
        ChartLocateCache<String, String> cache = new ChartLocateCache<>();
        cache.getOrLocate("wreck", () -> Optional.of("a"));
        cache.getOrLocate("monument", () -> Optional.of("b"));
        assertEquals(2, cache.locateCount());
    }

    @Test
    void invalidateForcesRelocate() {
        ChartLocateCache<String, String> cache = new ChartLocateCache<>();
        cache.getOrLocate("wreck", () -> Optional.of("a"));
        cache.invalidate("wreck");
        Optional<String> after = cache.getOrLocate("wreck", () -> Optional.of("b"));
        assertEquals(Optional.of("b"), after, "after invalidation the locator runs again");
        assertEquals(2, cache.locateCount());
    }

    @Test
    void clearResetsCountAndEntries() {
        ChartLocateCache<String, String> cache = new ChartLocateCache<>();
        cache.getOrLocate("wreck", () -> Optional.of("a"));
        cache.clear();
        assertEquals(0, cache.locateCount());
        cache.getOrLocate("wreck", () -> Optional.of("b"));
        assertFalse(cache.getOrLocate("wreck", () -> Optional.of("c")).isEmpty());
        assertEquals(1, cache.locateCount());
    }
}
