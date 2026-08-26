package com.newhaven.core;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import xaero.pac.common.server.api.OpenPACServerAPI;

/**
 * Soft bridge to Open Parties and Claims (OPAC): is a chunk inside any land claim? Used by the
 * wildlife auto-reset so claimed land is never purged. OPAC is a compile-time-only dependency; the
 * pack provides it at runtime. When it is absent (e.g. the GameTest), {@link #isLoaded} is false and
 * every chunk reports unclaimed — the correct answer for a claimless world.
 *
 * <p>Any unexpected API error fails <em>safe</em>: the chunk is treated as claimed (spared), so a
 * version mismatch can only ever under-purge, never delete animals it shouldn't. No OPAC type is
 * referenced until after the {@link #isLoaded} gate, so the class loads fine without the mod present.
 */
public final class OpacBridge {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static Boolean present;   // lazily resolved: is OPAC loaded?
    private static boolean warned;    // one-shot warning on an API failure

    private OpacBridge() {}

    /** True when the Open Parties and Claims mod is present. Cheap after the first call. */
    public static boolean isLoaded() {
        if (present == null) {
            present = ModList.get().isLoaded("openpartiesandclaims");
        }
        return present;
    }

    /**
     * True if this overworld chunk is inside any OPAC claim (player or server). False when OPAC is
     * absent; true (fail-safe, spare it) if the claim lookup throws.
     */
    public static boolean isChunkClaimed(ServerLevel level, ChunkPos cpos) {
        if (!isLoaded()) {
            return false;
        }
        try {
            return claimLookup(level, cpos);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                LOGGER.warn("OPAC claim lookup failed; treating chunks as claimed (no wildlife reset)", t);
            }
            return true;
        }
    }

    /** Isolated so no OPAC type is touched unless the mod is loaded. */
    private static boolean claimLookup(ServerLevel level, ChunkPos cpos) {
        return OpenPACServerAPI.get(level.getServer())
                .getServerClaimsManager()
                .get(level.dimension().location(), cpos.x, cpos.z) != null;
    }
}
