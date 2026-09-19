package com.newhaven.core;

import net.neoforged.fml.ModList;

/**
 * Shared helper for the soft, optional-mod bridges (OPAC, Chunky, ...): each targets one mod that
 * may or may not be present at runtime, and every call must no-op cleanly when it is absent. The one
 * piece they all share is the lazily-resolved, memoized "is that mod loaded?" check keyed on a mod
 * id; the rest (a direct API call, or a reflection path) is mod-specific and stays in the bridge.
 *
 * <p>Each bridge keeps its own static {@code Boolean present} cache and its own static
 * {@code isLoaded()} entry point (the call-sites use them statically); this just holds the single
 * bit of logic — {@link #resolve} — so it is written once rather than copied per bridge. No mod type
 * is referenced here, so a bridge loads fine without its mod present.
 */
final class SoftBridge {

    private SoftBridge() {}

    /**
     * Resolve, once, whether the given mod is loaded. Callers memoize the result:
     * {@code if (present == null) present = SoftBridge.resolve("modid"); return present;}
     */
    static boolean resolve(String modId) {
        return ModList.get().isLoaded(modId);
    }
}
