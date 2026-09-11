package com.newhaven.core;

import javax.annotation.Nullable;

/**
 * Pure New Haven calendar math + phrasing — no Minecraft, no Serene Seasons — so it unit-tests without
 * a live server. Year / Day-of-year are derived from the overworld {@code dayTime}; sub-season keys and
 * the "how long you were away" sentence are computed here too. The Minecraft-facing side (live season
 * read, chat/action-bar Components) lives in {@link Calendar}, which delegates to this class.
 */
public final class CalendarMath {

    static final long TICKS_PER_DAY = 24000L;
    static final long TICKS_PER_HOUR = 1000L; // a Minecraft hour
    static final int SUBSEASON_DAYS = 16;     // config-overrides/sereneseasons: sub_season_duration
    static final int SUBSEASONS_PER_YEAR = 12;
    static final int DAYS_PER_YEAR = SUBSEASON_DAYS * SUBSEASONS_PER_YEAR; // 192

    // Serene Seasons SubSeason order (ordinal 0..11). Our sub_season_duration=16 and starting_sub_season=1
    // (Early Spring at day 0), so the fallback index is (totalDays/16) % 12 with no offset.
    static final String[] SUBSEASONS = {
            "EARLY_SPRING", "MID_SPRING", "LATE_SPRING",
            "EARLY_SUMMER", "MID_SUMMER", "LATE_SUMMER",
            "EARLY_AUTUMN", "MID_AUTUMN", "LATE_AUTUMN",
            "EARLY_WINTER", "MID_WINTER", "LATE_WINTER",
    };

    private CalendarMath() {}

    /** Total in-game days elapsed since world creation. */
    public static long totalDays(long dayTime) {
        return dayTime / TICKS_PER_DAY;
    }

    /** 1-indexed year (Year 1 is the first 192 days). */
    public static int yearOf(long totalDays) {
        return (int) (totalDays / DAYS_PER_YEAR) + 1;
    }

    /** 1-indexed day within the current year (Day 1..192). */
    public static int dayOfYear(long totalDays) {
        return (int) (totalDays % DAYS_PER_YEAR) + 1;
    }

    /** Fallback sub-season key from the day count, used only when Serene Seasons is absent. */
    static String computedSubSeasonKey(long totalDays) {
        int idx = (int) ((totalDays / SUBSEASON_DAYS) % SUBSEASONS_PER_YEAR);
        return SUBSEASONS[idx];
    }

    /** Index 0..11 of a Serene Seasons sub-season key, or -1 if unknown. */
    static int indexOf(@Nullable String subSeasonKey) {
        if (subSeasonKey == null) {
            return -1;
        }
        for (int i = 0; i < SUBSEASONS.length; i++) {
            if (SUBSEASONS[i].equals(subSeasonKey)) {
                return i;
            }
        }
        return -1;
    }

    /** "LATE_SPRING" -> "Late Spring". Unknown/blank keys resolve to "Spring". */
    public static String displaySubSeason(@Nullable String subSeasonKey) {
        if (subSeasonKey == null || subSeasonKey.isBlank()) {
            return "Spring";
        }
        StringBuilder out = new StringBuilder(subSeasonKey.length());
        for (String word : subSeasonKey.toLowerCase().split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** Ordinal form of a day number: 1 -> "1st", 2 -> "2nd", 3 -> "3rd", 11 -> "11th", 36 -> "36th". */
    static String ordinal(int n) {
        int mod100 = Math.abs(n) % 100;
        String suffix;
        if (mod100 >= 11 && mod100 <= 13) {
            suffix = "th";
        } else {
            switch (Math.abs(n) % 10) {
                case 1 -> suffix = "st";
                case 2 -> suffix = "nd";
                case 3 -> suffix = "rd";
                default -> suffix = "th";
            }
        }
        return n + suffix;
    }

    /** The base season of a sub-season key: "SPRING" / "SUMMER" / "AUTUMN" / "WINTER" (Spring if unknown). */
    static String seasonOf(@Nullable String subSeasonKey) {
        if (subSeasonKey != null) {
            String u = subSeasonKey.toUpperCase();
            if (u.contains("SUMMER")) {
                return "SUMMER";
            }
            if (u.contains("AUTUMN") || u.contains("FALL")) {
                return "AUTUMN";
            }
            if (u.contains("WINTER")) {
                return "WINTER";
            }
        }
        return "SPRING";
    }

    /** The per-season sigil shown before the season name: flower / sun / leaf / snowflake. */
    static String seasonSymbol(@Nullable String subSeasonKey) {
        return switch (seasonOf(subSeasonKey)) {
            case "SUMMER" -> "☀"; // sun
            case "AUTUMN" -> "❧"; // rotated floral heart (leaf)
            case "WINTER" -> "❄"; // snowflake
            default -> "❀";       // florette (spring flower)
        };
    }

    /**
     * The "how long you were away" sentence, grounded in New Haven's calendar so it reads as in-game
     * time. Whole in-game days once a day has passed, otherwise in-game hours, and {@code null} under an
     * hour — an instant relog shouldn't earn a line. Never negative (a backward clock reads as null).
     */
    @Nullable
    static String elapsedLine(long deltaTicks) {
        if (deltaTicks < TICKS_PER_HOUR) {
            return null;
        }
        long days = deltaTicks / TICKS_PER_DAY;
        if (days >= 1) {
            return days + (days == 1 ? " day has" : " days have") + " passed in New Haven.";
        }
        long hours = deltaTicks / TICKS_PER_HOUR;
        return hours + (hours == 1 ? " hour has" : " hours have") + " passed in New Haven.";
    }
}
