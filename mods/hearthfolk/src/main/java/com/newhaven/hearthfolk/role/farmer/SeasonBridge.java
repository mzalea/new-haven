package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.economy.Season;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import javax.annotation.Nullable;
import org.slf4j.LoggerFactory;

/**
 * Serene Seasons soft dependency (spec §3.7): a single guarded read of the
 * current season, resolving to {@link Season#SPRING} whenever the mod is absent
 * — which is the whole story on the throwaway test server. Reflective so the
 * pack builds and runs with or without Serene Seasons; any lookup failure falls
 * back to spring rather than crashing the tick.
 *
 * <p>Callers should read once per village per wake/day-roll and cache (§3.7),
 * not per villager per tick.
 */
public final class SeasonBridge {

    private static final String SERENE_SEASONS = "sereneseasons";

    private static boolean loggedFailure = false;

    private SeasonBridge() {}

    /** The current {@link Season}, or spring if Serene Seasons isn't present. */
    public static Season current(Level level) {
        if (!ModList.get().isLoaded(SERENE_SEASONS)) {
            return Season.SPRING;
        }
        try {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Object state = helper.getMethod("getSeasonState", net.minecraft.world.level.LevelReader.class)
                    .invoke(null, level);
            Object subSeason = state.getClass().getMethod("getSeason").invoke(state);
            // ISeason.getSeason() returns SPRING/SUMMER/AUTUMN/WINTER by name.
            return fromKey(subSeason.toString());
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!loggedFailure) {
                LoggerFactory.getLogger(SeasonBridge.class)
                        .warn("Serene Seasons present but season read failed; defaulting to spring", e);
                loggedFailure = true;
            }
            return Season.SPRING;
        }
    }

    /**
     * Pure translation from a Serene Seasons season name to a hearthfolk
     * {@link Season}. Null or unknown keys resolve to {@link Season#SPRING} —
     * the "mod absent" contract from spec §3.7. Keyed on the uppercase names
     * that {@code ISeason.getSeason().toString()} yields (SUMMER/AUTUMN/FALL/
     * WINTER); split out here so the mapping is unit-testable without a live
     * NeoForge environment.
     */
    static Season fromKey(@Nullable String sereneKey) {
        if (sereneKey == null) {
            return Season.SPRING;
        }
        return switch (sereneKey) {
            case "SUMMER" -> Season.SUMMER;
            case "AUTUMN", "FALL" -> Season.AUTUMN;
            case "WINTER" -> Season.WINTER;
            default -> Season.SPRING;
        };
    }
}
