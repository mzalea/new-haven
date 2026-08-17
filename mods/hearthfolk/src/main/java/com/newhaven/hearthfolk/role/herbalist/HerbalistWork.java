package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.Village;

/**
 * The Herbalist's economy beat (spec §5.3): net production into the village
 * stores, kept separate from the {@link HerbalistTheater} stagecraft so the
 * effect unit-tests and RCON-asserts without pathfinding timing. Mirror of
 * {@code FishWork}/{@code ButcherWork}. Both fidelities settle through the same
 * arithmetic (§3.6): the awake theater credits one item per cycle as it
 * actually performs the beat; asleep days resolve the identical yield
 * closed-form. Same flora in, same brews out.
 *
 * <p>Producer honesty: the Herbalist adds new goods (unlike the Butcher's
 * stores-conserving conversion), so both berries and brews credit through
 * {@link Village#depositToStores}, which moves the ledger aggregate in lockstep
 * with the per-item stores — the same primitive the Fisher's deposit uses.
 */
public final class HerbalistWork {

    /** Sweet berries banked per bush actually picked (§8.2 placeholder). */
    public static final int BERRIES_PER_BUSH = 2;
    /** Glow berries banked per cave vine actually picked (§8.2 placeholder). */
    public static final int GLOW_BERRIES_PER_VINE = 2;

    public static final String SWEET_BERRIES = "minecraft:sweet_berries";
    public static final String GLOW_BERRIES = "minecraft:glow_berries";

    private HerbalistWork() {}

    /** Credit one picked bush's berries to the stores. Honest gather production. */
    public static void depositBerries(Village village) {
        village.depositToStores(SWEET_BERRIES, BERRIES_PER_BUSH);
    }

    /** Credit one picked cave vine's glow berries to the stores. Honest gather production. */
    public static void depositGlowBerries(Village village) {
        village.depositToStores(GLOW_BERRIES, GLOW_BERRIES_PER_VINE);
    }

    /**
     * Brew one convenience potion into the stores — one brew cycle of the awake
     * theater. {@code brewIndex} round-robins the brew list so night vision and
     * water breathing both accumulate. Returns the brewed store id.
     */
    public static String brewOne(Village village, int brewIndex) {
        String brewId = HerbalistBrew.brewFor(brewIndex);
        village.depositToStores(brewId, 1);
        return brewId;
    }

    /**
     * Resolve a hibernation gap's brewing in closed form (§3.6/§5.3): each asleep
     * day brews {@code brewCapacity(flora, season) × herbalists} potions, gated
     * on the surveyed flora exactly as the awake theater is. Constant season and
     * flora across the gap, same as {@code ButcherWork.resolveAsleepDays}.
     * Returns the total potions brewed.
     */
    public static int resolveAsleepDays(Village village, Season season, long days,
                                        int herbalists, int floraCount) {
        if (days <= 0 || herbalists <= 0) {
            return 0;
        }
        int perDay = HerbalistBrew.brewCapacity(floraCount, season) * herbalists;
        if (perDay <= 0) {
            return 0; // no flora: production honestly zero across the whole gap
        }
        int brewed = 0;
        for (long d = 0; d < days; d++) {
            for (int i = 0; i < perDay; i++) {
                brewOne(village, brewed);
                brewed++;
            }
        }
        return brewed;
    }
}
