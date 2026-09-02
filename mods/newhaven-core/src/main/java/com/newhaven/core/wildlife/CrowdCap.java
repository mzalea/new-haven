package com.newhaven.core.wildlife;

/**
 * A local hostile-crowd ceiling for one biome (defuses mob grinders). When a governed {@code MONSTER}
 * would spawn, or a herded pile is being thinned, more than {@link #max} hostiles already within {@link
 * #radius} blocks means "no more here" — the spawn is vetoed and the over-cap pile loses persistence.
 * Minecraft-free (plain ints) so it parses and unit-tests without a server.
 *
 * <p>Normal night threat sits far under the cap (only a handful of hostiles share any 14-block sphere),
 * so ambient danger is untouched; only deliberate concentration hits the ceiling. Read either from a
 * biome's {@code "crowd_cap"} JSON field (hot-reloadable) or the global config default.
 *
 * @param radius sphere radius in blocks around the spawn/mob to count hostiles within (&gt; 0)
 * @param max    most governed hostiles allowed within {@code radius} before new spawns veto / piles thin
 */
public record CrowdCap(int radius, int max) {}
