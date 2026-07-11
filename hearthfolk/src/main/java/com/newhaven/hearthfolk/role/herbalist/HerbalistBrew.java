package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.season.SeasonOverrides;
import java.util.List;

/**
 * The Herbalist's pure brew arithmetic (spec §5.3): how many convenience brews a
 * day of standing at the brewing stand yields, and which brew each one is.
 * Minecraft-free (registry-id strings over an integer flora count) so the
 * capacity math and its honesty gate unit-test without a game (§9.1). Numbers
 * are §8.2 placeholders — tune on a live village.
 *
 * <p><b>Convenience tier only (Law 5).</b> The Herbalist sells night vision and
 * water breathing — the diving-comfort line from modlist.md — and nothing that
 * touches combat, regen, or strength. The brew list is the whole allow-list; it
 * is deliberately not data-driven for potion <em>effects</em> so a datapack can
 * never widen it into combat power.
 *
 * <p>Production is honestly gated on flora (§3.5, the same shape as the Fisher's
 * no-water zero and the Butcher's no-raw zero): {@link #brewCapacity} is the
 * per-day yield, {@code min(surveyed flora, seasonal cap)} — a flowerless,
 * berryless village brews nothing until a player grows it something to gather.
 */
public final class HerbalistBrew {

    /**
     * Brews one Herbalist produces per day at 100% season mult (§8.2
     * placeholder). Chosen so the spring +20% peak clears an integer step.
     */
    public static final int BREW_CAP = 5;

    /**
     * The convenience brews the Herbalist sells, as {@link com.newhaven.hearthfolk.shop.StoreItems}
     * store ids (fully-qualified potion variants so the id round-trips exactly
     * through trade completion). Round-robined so both accumulate in the stores.
     */
    public static final List<String> BREWS = List.of(
            "minecraft:potion#minecraft:night_vision",
            "minecraft:potion#minecraft:water_breathing");

    private HerbalistBrew() {}

    /** Role key into the season-override data, = {@code RoleInstaller.HERBALIST.getPath()}. */
    private static final String ROLE = "herbalist";

    /**
     * The Herbalist's seasonal brew multiplier in percent (spec §5.3.3): spring
     * is the flora peak — richest rounds and stock — the rest of the year is
     * flat, and winter still brews stored stock at the base rate (no rounds, but
     * the stand never goes cold). The rows ride {@code data/hearthfolk/
     * season_overrides/herbalist.json} via {@link SeasonOverrides} (behaviors
     * note §5), not code.
     */
    public static int seasonMultPercent(Season season) {
        return SeasonOverrides.workMultPercent(ROLE, season);
    }

    /** {@code brewCap × seasonMult}, integer-only, for one herbalist-day. */
    public static int dailyCap(int brewCap, Season season) {
        return Math.max(0, brewCap * seasonMultPercent(season) / 100);
    }

    /**
     * The honest per-day brew yield: the seasonal cap, clamped down by the
     * surveyed flora count (§3.5). Zero flora → zero brews, no matter the
     * season — production is honestly zero, the theater and shop still run from
     * whatever stock already exists.
     */
    public static int brewCapacity(int floraCount, Season season) {
        return Math.max(0, Math.min(floraCount, dailyCap(BREW_CAP, season)));
    }

    /** Which brew the {@code index}-th potion of a run is (round-robin over {@link #BREWS}). */
    public static String brewFor(int index) {
        return BREWS.get(Math.floorMod(index, BREWS.size()));
    }
}
