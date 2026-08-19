package com.newhaven.core;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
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
    static String subSeasonKey(Level level, long totalDays) {
        if (!ModList.get().isLoaded(SERENE_SEASONS)) {
            return CalendarMath.computedSubSeasonKey(totalDays);
        }
        try {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Object state = helper.getMethod("getSeasonState", LevelReader.class).invoke(null, level);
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

    /** The shared calendar core: {@code Late Spring · Day 36 · Year 1}. */
    static MutableComponent calendarCore(String subSeasonKey, int dayOfYear, int year) {
        ChatFormatting dot = ChatFormatting.DARK_GRAY;
        return Component.literal(CalendarMath.displaySubSeason(subSeasonKey)).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" · ").withStyle(dot))
                .append(Component.literal("Day ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(Integer.toString(dayOfYear)).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(" · ").withStyle(dot))
                .append(Component.literal("Year ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(Integer.toString(year)).withStyle(ChatFormatting.YELLOW));
    }

    /** The dawn action bar: a soft sun before the calendar core. */
    static MutableComponent dawnActionBar(String subSeasonKey, int dayOfYear, int year) {
        return Component.literal("☀ ").withStyle(ChatFormatting.YELLOW)
                .append(calendarCore(subSeasonKey, dayOfYear, year));
    }

    /** The away-time line for the on-join two-liner, or {@code null} to omit it (see CalendarMath). */
    static MutableComponent elapsedLine(long deltaTicks) {
        String text = CalendarMath.elapsedLine(deltaTicks);
        return text == null ? null : Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    /** The sub-season-change broadcast: {@code Late Spring settles over New Haven.} */
    static MutableComponent seasonChange(String subSeasonKey) {
        return Component.literal(CalendarMath.displaySubSeason(subSeasonKey)).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" settles over New Haven.").withStyle(ChatFormatting.GRAY));
    }
}
