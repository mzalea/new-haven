package com.newhaven.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

/**
 * The Minecraft-facing side of New Haven's in-world calendar: read the live sub-season from Serene
 * Seasons, and build the cozy chat + action-bar lines the pack shows players. All the pure math and
 * phrasing lives in {@link CalendarMath} (unit-tested Minecraft-free); this class only touches it to
 * format Components. Every surface shares {@link #calendarCore} so they stay visually aligned:
 *
 * <ul>
 *   <li>the on-join two-liner (current date + how much in-game time passed while away),</li>
 *   <li>the once-a-day dawn action bar, and</li>
 *   <li>the sub-season-change broadcast.</li>
 * </ul>
 */
public final class Calendar {

    private static final String SERENE_SEASONS = "sereneseasons";
    private static boolean loggedFailure = false;

    private Calendar() {}

    /**
     * The current sub-season key ("LATE_SPRING") read live from Serene Seasons — the authority the
     * crops and weather actually follow — or computed from the day count when Serene Seasons is absent
     * or the reflective read fails. Reflective so the pack builds and runs with or without the mod,
     * mirroring {@code hearthfolk}'s SeasonBridge.
     */
    public static String subSeasonKey(Level level, long totalDays) {
        if (!ModList.get().isLoaded(SERENE_SEASONS)) {
            return CalendarMath.computedSubSeasonKey(totalDays);
        }
        try {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Object state = helper.getMethod("getSeasonState", Level.class).invoke(null, level);
            Object subSeason = state.getClass().getMethod("getSubSeason").invoke(state);
            return ((Enum<?>) subSeason).name();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!loggedFailure) {
                LoggerFactory.getLogger(Calendar.class)
                        .warn("Serene Seasons present but sub-season read failed; computing from day count", e);
                loggedFailure = true;
            }
            return CalendarMath.computedSubSeasonKey(totalDays);
        }
    }

    /**
     * The shared calendar core: {@code ❀ Late Spring · Year 1, Day 36}, in the earthy palette. Labels
     * ("Year", "Day") stay {@code MUTED} and the numerals take {@code BODY} so the eye lands on the
     * numbers; the {@code Year N, Day D} ordering matches the quest-first line's phrasing.
     */
    static MutableComponent calendarCore(String subSeasonKey, int dayOfYear, int year) {
        int season = seasonRgb(subSeasonKey);
        return Msg.tint(CalendarMath.seasonSymbol(subSeasonKey) + " ", season)
                .append(Msg.tint(CalendarMath.displaySubSeason(subSeasonKey), season))
                .append(Msg.tint(" · ", Palette.DIVIDER))
                .append(Msg.tint("Year ", Palette.MUTED))
                .append(Msg.tint(Integer.toString(year), Palette.BODY))
                .append(Msg.tint(", Day ", Palette.MUTED))
                .append(Msg.tint(Integer.toString(dayOfYear), Palette.BODY));
    }

    /** The season's earthy tone: sage spring · honey summer · ember autumn · harbor winter. */
    private static int seasonRgb(String subSeasonKey) {
        return switch (CalendarMath.seasonOf(subSeasonKey)) {
            case "SUMMER" -> NameColor.HONEY.rgb;
            case "AUTUMN" -> NameColor.EMBER.rgb;
            case "WINTER" -> NameColor.HARBOR.rgb;
            default -> NameColor.SAGE.rgb; // spring
        };
    }

    /** The dawn action bar: the calendar core (its season sigil already leads the line). */
    static MutableComponent dawnActionBar(String subSeasonKey, int dayOfYear, int year) {
        return calendarCore(subSeasonKey, dayOfYear, year);
    }

    /** The away-time line for the on-join two-liner, or {@code null} to omit it (see CalendarMath). */
    static MutableComponent elapsedLine(long deltaTicks) {
        String text = CalendarMath.elapsedLine(deltaTicks);
        return text == null ? null : Msg.tint(text, Palette.MUTED);
    }

    /** The sub-season-change broadcast: {@code Late Spring settles over New Haven.} */
    static MutableComponent seasonChange(String subSeasonKey) {
        return Msg.tint(CalendarMath.displaySubSeason(subSeasonKey), seasonRgb(subSeasonKey))
                .append(Msg.tint(" settles over New Haven.", Palette.MUTED));
    }
}
