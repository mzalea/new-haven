package com.newhaven.hearthfolk.role.butcher;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.season.SeasonOverrides;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Butcher's stores-consuming conversion (spec §5.1.2) — the one new
 * machine: {@code dishYield = min(rawAvailable, cookCap × seasonMult)}. Raw
 * meat and fish in the village stores convert 1:1 into Farmer's Delight
 * dishes, so the stores' aggregate never moves — conversion conserves items by
 * construction, at both fidelities (the same honesty shape as the planted-crop
 * gate, ruling 2026-07-10 §1). No raw input → no dishes.
 *
 * <p>Each dish declares which raw inputs can honestly become it (a grilled
 * salmon never appears in a village that only ever bought chicken). A day's
 * plan round-robins the dish list in stock-table order, consuming one raw unit
 * per dish per pass, until the cap is spent or nothing left is cookable —
 * deterministic, so both fidelities produce identical results from the same
 * stores.
 *
 * <p>Minecraft-free (registry-id strings over a stock snapshot) so the
 * conversion math and its conservation property unit-test without a game
 * (§9.1). Numbers are §8.2 placeholders.
 */
public final class ButcherCook {

    /** Dishes one butcher cooks per day at 100% season mult (§8.2 placeholder). */
    public static final int COOK_CAP = 8;

    /** One dish and the raw inputs that can honestly become it, in preference order. */
    public record Recipe(String dishId, List<String> rawInputs) {
        public Recipe {
            rawInputs = List.copyOf(rawInputs);
        }
    }

    /** One planned cook: {@code rawId} leaves the stores, {@code dishId} enters. */
    public record Conversion(String rawId, String dishId) {}

    // Common staple fish + wetland fish (arapaima/tambaqui → fish_stew as Wetland Pepperpot)
    private static final List<String> ANY_RAW_FISH = List.of(
            "minecraft:cod", "minecraft:salmon",
            "aquaculture:atlantic_cod", "aquaculture:atlantic_herring",
            "aquaculture:rainbow_trout", "aquaculture:carp",
            "aquaculture:perch", "aquaculture:catfish",
            "aquaculture:arapaima", "aquaculture:tambaqui");

    // Rare-fish tiers for signature dishes (TABLE_SPEC §5.1)
    private static final List<String> DEEP_FISH = List.of(
            "aquaculture:atlantic_halibut", "aquaculture:pacific_halibut", "aquaculture:tuna");
    private static final List<String> REEF_FISH = List.of(
            "aquaculture:red_grouper", "upgrade_aquatic:lionfish");
    private static final List<String> CAVE_FISH = List.of(
            "aquaculture:brown_shrooma", "aquaculture:red_shrooma");
    // Cherry/apple wines → Vintner's Reserve (red_wine); red_wine excluded: it IS the output
    private static final List<String> WINES = List.of(
            "vinery:cherry_wine", "vinery:apple_wine");

    /**
     * Dish → raw-input mapping, in {@code butcher.json} sell-table order. Every
     * item on that file's buy list has at least one dish that consumes it, so
     * bought raw stock never sits inert — {@code ButcherCookTest} asserts that
     * coupling against the shipped file.
     *
     * <p>Aquaculture subset (behaviors note §4/§6, verified against
     * Aquaculture-1.21.1-2.7.21): there is no {@code #aquaculture:fish} tag,
     * and {@code MerchantOffer} costs are per-item so a tag couldn't drive buy
     * offers anyway; enumerating all 27 species would shred the daily budget's
     * largest-remainder split into zero-use offers. The buy list carries the
     * vanilla staples plus this curated common-staple subset (SEA_SPEC §4
     * roster doctrine), and these recipes consume exactly that subset.
     */
    public static final List<Recipe> RECIPES = List.of(
            new Recipe("farmersdelight:grilled_salmon", List.of("minecraft:salmon")),
            new Recipe("farmersdelight:barbecue_stick", List.of(
                    "minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken")),
            new Recipe("farmersdelight:bacon_and_eggs", List.of("minecraft:porkchop")),
            new Recipe("farmersdelight:mutton_wrap", List.of("minecraft:mutton")),
            new Recipe("oceansdelight:kelp_encrusted_cod", DEEP_FISH),
            new Recipe("oceansdelight:fugu_roll", REEF_FISH),
            new Recipe("farmersdelight:mushroom_rice", CAVE_FISH),
            new Recipe("farmersdelight:fish_stew", ANY_RAW_FISH),
            new Recipe("farmersdelight:baked_cod_stew",
                    List.of("minecraft:cod", "aquaculture:atlantic_cod")),
            new Recipe("oceansdelight:cabbage_wrapped_elder_guardian",
                    List.of("aquaculture:muskellunge")),
            new Recipe("vinery:red_wine", WINES));

    private ButcherCook() {}

    /** Role key into the season-override data, = {@code RoleInstaller.BUTCHER.getPath()}. */
    private static final String ROLE = "butcher";

    /**
     * The Butcher's seasonal cook multiplier in percent (spec §5.1.3): autumn is
     * glut cooking, winter cooks the larder down at reduced pace — never zero,
     * the hearth IS the fire. The rows ride {@code data/hearthfolk/
     * season_overrides/butcher.json} via {@link SeasonOverrides} (behaviors
     * note §5), not code.
     */
    public static int seasonMultPercent(Season season) {
        return SeasonOverrides.workMultPercent(ROLE, season);
    }

    /** {@code cookCap × seasonMult}, integer-only, for one butcher-day. */
    public static int dailyCap(int cookCap, Season season) {
        return Math.max(0, cookCap * seasonMultPercent(season) / 100);
    }

    /**
     * Plan one day of cooking against a stock snapshot without mutating it.
     * Returns at most {@code cap} conversions, each backed by a raw unit that
     * is really in {@code stock} (net of earlier conversions in the same plan).
     */
    public static List<Conversion> planDay(Map<String, Integer> stock, int cap) {
        List<Conversion> plan = new ArrayList<>();
        if (cap <= 0) {
            return plan;
        }
        Map<String, Integer> remaining = new HashMap<>();
        for (Recipe recipe : RECIPES) {
            for (String raw : recipe.rawInputs()) {
                remaining.putIfAbsent(raw, stock.getOrDefault(raw, 0));
            }
        }
        boolean progress = true;
        while (plan.size() < cap && progress) {
            progress = false;
            for (Recipe recipe : RECIPES) {
                if (plan.size() >= cap) {
                    break;
                }
                String raw = firstAvailable(recipe, remaining);
                if (raw != null) {
                    remaining.merge(raw, -1, Integer::sum);
                    plan.add(new Conversion(raw, recipe.dishId()));
                    progress = true;
                }
            }
        }
        return plan;
    }

    private static String firstAvailable(Recipe recipe, Map<String, Integer> remaining) {
        for (String raw : recipe.rawInputs()) {
            if (remaining.getOrDefault(raw, 0) > 0) {
                return raw;
            }
        }
        return null;
    }
}
