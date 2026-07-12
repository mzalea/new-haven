package com.newhaven.foodeffects;

import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

/**
 * Serene Seasons soft dependency: a single guarded read of the current season, resolving to
 * {@link Season#SPRING} whenever the mod is absent or unreadable. Reflective so the mod builds
 * and loads with or without Serene Seasons on the classpath — no {@code compileOnly} coordinate
 * is configured in this repo and no SS jar is vendored, so this mirrors the proven hearthfolk
 * {@code SeasonBridge} rather than compiling against SS. Any lookup failure falls back to spring
 * rather than crashing the eat handler.
 */
public final class SeasonBridge {

    private static final String SERENE_SEASONS = "sereneseasons";

    private static boolean loggedFailure = false;

    private SeasonBridge() {}

    /** True when Serene Seasons is loaded (so callers can skip the season read entirely). */
    public static boolean seasonsAvailable() {
        return ModList.get().isLoaded(SERENE_SEASONS);
    }

    /** The current {@link Season}, or {@link Season#SPRING} if Serene Seasons isn't present/readable. */
    public static Season current(Level level) {
        if (!seasonsAvailable()) {
            return Season.SPRING;
        }
        try {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Object state = helper.getMethod("getSeasonState", net.minecraft.world.level.LevelReader.class)
                    .invoke(null, level);
            Object subSeason = state.getClass().getMethod("getSeason").invoke(state);
            // ISeason.getSeason() returns SPRING/SUMMER/AUTUMN/WINTER by name.
            return Season.fromSereneKey(subSeason.toString());
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!loggedFailure) {
                LoggerFactory.getLogger(SeasonBridge.class)
                        .warn("Serene Seasons present but season read failed; defaulting to spring", e);
                loggedFailure = true;
            }
            return Season.SPRING;
        }
    }
}
