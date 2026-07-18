package com.newhaven.hearthfolk.role.lumberjack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.economy.Season;
import org.junit.jupiter.api.Test;

/**
 * The asleep production formula (lane brief §3) as pure arithmetic: per-day log
 * yield gates on the surveyed tree count and season, and the closed-form yield
 * tracks the awake {@link DynamicTrees#logYield} range. No Minecraft — the
 * world-touching {@code resolveAsleepDays} body is GameTested/live-verified.
 */
class LumberWorkTest {

    @Test
    void perDayLogsGatesOnSurveyedTrees() {
        // Survey what exists: no trees, no wood — the same shape as the Farmer's
        // planted-crop predicate. (min(trees, cap) drives the base.)
        assertEquals(0, LumberWork.perDayLogs(0, Season.SUMMER, 1));
    }

    @Test
    void perDayLogsHonoursOneTreeRestraintPerCrew() {
        // One tree per Lumberjack per day, even with a whole forest surveyed.
        int one = LumberWork.perDayLogs(50, Season.SUMMER, 1);
        int two = LumberWork.perDayLogs(50, Season.SUMMER, 2);
        assertEquals(LumberWork.ASLEEP_LOGS_PER_TREE, one);
        assertEquals(2 * LumberWork.ASLEEP_LOGS_PER_TREE, two);
    }

    @Test
    void seasonScalesFellingHeavyAutumnOverSpring() {
        int spring = LumberWork.perDayLogs(10, Season.SPRING, 1);
        int summer = LumberWork.perDayLogs(10, Season.SUMMER, 1);
        int autumn = LumberWork.perDayLogs(10, Season.AUTUMN, 1);
        int winter = LumberWork.perDayLogs(10, Season.WINTER, 1);
        assertTrue(spring < summer, "spring plants more, fells less");
        assertTrue(autumn > summer, "autumn is felling-heavy (firewood before winter)");
        assertTrue(winter >= 1 && winter < summer, "winter is rare short trips, never fully zero");
    }
}
