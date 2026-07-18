package com.newhaven.foodeffects;

import javax.annotation.Nullable;

/**
 * The four seasons, as the food-effects config names them ({@code "spring"},
 * {@code "summer"}, {@code "autumn"}, {@code "winter"}). Pure and Minecraft-free so the
 * config parser and season-filter logic unit-test without a live server.
 *
 * <p>{@link #fromSereneKey(String)} bridges the Serene Seasons season name (read reflectively
 * by {@link SeasonBridge}); {@link #fromConfigName(String)} parses the lowercase names used in
 * {@code food_effects.json}.
 */
public enum Season {
    SPRING,
    SUMMER,
    AUTUMN,
    WINTER;

    /**
     * Parse a config season token ({@code "spring"}/{@code "summer"}/{@code "autumn"}/
     * {@code "winter"}, case-insensitive). Returns {@code null} for a {@code null} or unknown
     * token so the caller can treat a bad value as "no seasonal gate" rather than crashing.
     */
    @Nullable
    public static Season fromConfigName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        return switch (name.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "spring" -> SPRING;
            case "summer" -> SUMMER;
            case "autumn", "fall" -> AUTUMN;
            case "winter" -> WINTER;
            default -> null;
        };
    }

    /**
     * Translate a Serene Seasons season name ({@code ISeason.getSeason().toString()} yields
     * {@code SPRING}/{@code SUMMER}/{@code AUTUMN}/{@code FALL}/{@code WINTER}). Null or unknown
     * resolves to {@link #SPRING} — the "mod absent / unreadable" contract shared with hearthfolk.
     */
    public static Season fromSereneKey(@Nullable String sereneKey) {
        if (sereneKey == null) {
            return SPRING;
        }
        return switch (sereneKey) {
            case "SUMMER" -> SUMMER;
            case "AUTUMN", "FALL" -> AUTUMN;
            case "WINTER" -> WINTER;
            default -> SPRING;
        };
    }
}
