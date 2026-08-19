package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Pure calendar math + phrasing — no Minecraft. */
class CalendarTest {

    private static final long DAY = CalendarMath.TICKS_PER_DAY;
    private static final long HOUR = CalendarMath.TICKS_PER_HOUR;

    @Test
    void yearAndDay_matchProdState() {
        // Prod at 35 elapsed days -> Year 1, Day 36.
        long totalDays = CalendarMath.totalDays(35 * DAY);
        assertEquals(35, totalDays);
        assertEquals(1, CalendarMath.yearOf(totalDays));
        assertEquals(36, CalendarMath.dayOfYear(totalDays));
    }

    @Test
    void yearRollover() {
        assertEquals(1, CalendarMath.yearOf(191), "last day of year 1");
        assertEquals(192, CalendarMath.dayOfYear(191));
        assertEquals(2, CalendarMath.yearOf(192), "first day of year 2");
        assertEquals(1, CalendarMath.dayOfYear(192));
    }

    @Test
    void computedSubSeason_startsEarlySpring_matchesProd() {
        assertEquals("EARLY_SPRING", CalendarMath.computedSubSeasonKey(0));
        assertEquals("LATE_SPRING", CalendarMath.computedSubSeasonKey(35), "prod is Late Spring");
        assertEquals("EARLY_SUMMER", CalendarMath.computedSubSeasonKey(48), "day 48 = 3rd sub-season boundary");
        assertEquals("EARLY_SPRING", CalendarMath.computedSubSeasonKey(192), "wraps at the year");
    }

    @Test
    void indexOf_roundTrips() {
        assertEquals(2, CalendarMath.indexOf("LATE_SPRING"));
        assertEquals(0, CalendarMath.indexOf("EARLY_SPRING"));
        assertEquals(11, CalendarMath.indexOf("LATE_WINTER"));
        assertEquals(-1, CalendarMath.indexOf("NONSENSE"));
        assertEquals(-1, CalendarMath.indexOf(null));
    }

    @Test
    void displaySubSeason_titleCases() {
        assertEquals("Late Spring", CalendarMath.displaySubSeason("LATE_SPRING"));
        assertEquals("Early Winter", CalendarMath.displaySubSeason("EARLY_WINTER"));
        assertEquals("Spring", CalendarMath.displaySubSeason(null), "absent falls back to Spring");
        assertEquals("Spring", CalendarMath.displaySubSeason(""));
    }

    @Test
    void ordinal_suffixes() {
        assertEquals("1st", CalendarMath.ordinal(1));
        assertEquals("2nd", CalendarMath.ordinal(2));
        assertEquals("3rd", CalendarMath.ordinal(3));
        assertEquals("4th", CalendarMath.ordinal(4));
        assertEquals("11th", CalendarMath.ordinal(11), "teens are always -th");
        assertEquals("12th", CalendarMath.ordinal(12));
        assertEquals("13th", CalendarMath.ordinal(13));
        assertEquals("21st", CalendarMath.ordinal(21));
        assertEquals("22nd", CalendarMath.ordinal(22));
        assertEquals("36th", CalendarMath.ordinal(36), "prod day-of-year");
        assertEquals("192nd", CalendarMath.ordinal(192), "last day of the year");
    }

    @Test
    void seasonOf_mapsSubSeasons() {
        assertEquals("SPRING", CalendarMath.seasonOf("EARLY_SPRING"));
        assertEquals("SUMMER", CalendarMath.seasonOf("EARLY_SUMMER"));
        assertEquals("AUTUMN", CalendarMath.seasonOf("MID_AUTUMN"));
        assertEquals("WINTER", CalendarMath.seasonOf("LATE_WINTER"));
        assertEquals("SPRING", CalendarMath.seasonOf(null), "unknown falls back to Spring");
        assertEquals("SPRING", CalendarMath.seasonOf("NONSENSE"));
    }

    @Test
    void seasonSymbol_perSeason() {
        assertEquals("❀", CalendarMath.seasonSymbol("MID_SPRING"));
        assertEquals("☀", CalendarMath.seasonSymbol("EARLY_SUMMER"));
        assertEquals("❧", CalendarMath.seasonSymbol("LATE_AUTUMN"));
        assertEquals("❄", CalendarMath.seasonSymbol("MID_WINTER"));
    }

    @Test
    void elapsedLine_daysPluralization() {
        assertEquals("1 day has passed in New Haven.", CalendarMath.elapsedLine(DAY));
        assertEquals("3 days have passed in New Haven.", CalendarMath.elapsedLine(3 * DAY));
        assertEquals("3 days have passed in New Haven.", CalendarMath.elapsedLine(3 * DAY + 5 * HOUR),
                "partial day is dropped, not rounded up");
    }

    @Test
    void elapsedLine_hoursWhenUnderADay() {
        assertEquals("1 hour has passed in New Haven.", CalendarMath.elapsedLine(HOUR));
        assertEquals("5 hours have passed in New Haven.", CalendarMath.elapsedLine(5 * HOUR));
        assertEquals("23 hours have passed in New Haven.", CalendarMath.elapsedLine(DAY - HOUR));
    }

    @Test
    void elapsedLine_skipsUnderAnHour() {
        assertNull(CalendarMath.elapsedLine(0), "instant relog");
        assertNull(CalendarMath.elapsedLine(HOUR - 1), "just under an hour");
        assertNull(CalendarMath.elapsedLine(-500), "backward clock");
    }
}
