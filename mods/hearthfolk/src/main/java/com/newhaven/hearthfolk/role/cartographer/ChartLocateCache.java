package com.newhaven.hearthfolk.role.cartographer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Bounds the cost of the Cartographer's {@code /locate} calls (spec §5.5.2, the
 * lane's watch item): a per-key memo so a structure is located at most once per
 * village per chart target, no matter how many times a player reopens the trade
 * screen. A structure locate scans chunks and can stall the server tick against
 * the pack's widened structure spacing — this cache is what keeps it off the
 * interact path after the first resolution.
 *
 * <p>Both outcomes are cached: a found position <em>and</em> a "searched, nothing
 * in range" miss (an empty {@link Optional}). Caching the miss is deliberate — it
 * stops a coastal village with no monument in range from re-scanning on every
 * interact; the offer is cleanly omitted instead. The entry is only recomputed
 * after {@link #invalidate} (village unload / exhaustion), so "refresh only when
 * exhausted" is literally the cache-miss path.
 *
 * <p>Pure and Minecraft-free (generic over key/value) so the bounding guarantee
 * unit-tests without a world: {@link #locateCount()} counts how many times the
 * locator actually ran.
 *
 * @param <K> the cache key (village id + structure tag in practice)
 * @param <V> the located value (a block position in practice)
 */
public final class ChartLocateCache<K, V> {

    private final Map<K, Optional<V>> cache = new HashMap<>();
    private int locateCount;

    /**
     * Return the cached result for {@code key}, running {@code locator} exactly
     * once on a miss and memoizing its outcome (present or empty).
     */
    public Optional<V> getOrLocate(K key, Supplier<Optional<V>> locator) {
        Optional<V> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        locateCount++;
        Optional<V> result = locator.get();
        cache.put(key, result);
        return result;
    }

    /** True if {@code key} is memoized (found or empty) — the pre-warm skip check. */
    public boolean isCached(K key) {
        return cache.containsKey(key);
    }

    /** Forget {@code key} so the next {@link #getOrLocate} re-runs the locator. */
    public void invalidate(K key) {
        cache.remove(key);
    }

    /** Drop every entry (e.g. on a full reset). */
    public void clear() {
        cache.clear();
        locateCount = 0;
    }

    /** How many times the locator has actually run — the bounding metric. */
    public int locateCount() {
        return locateCount;
    }
}
