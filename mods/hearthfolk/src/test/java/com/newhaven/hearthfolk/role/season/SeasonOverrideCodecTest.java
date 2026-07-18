package com.newhaven.hearthfolk.role.season;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Parser contract for the data-driven season overrides (behaviors note §5): a
 * good file round-trips exactly, and every malformed input degrades gracefully
 * — the bad season row, band name, or multiplier is dropped, the rest survives,
 * and the parse never throws (lane rule: bad row = logged + skipped, never a
 * crash).
 */
class SeasonOverrideCodecTest {

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void parsesBandsAndMultExactly() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                {
                  "role": "fisher",
                  "seasons": {
                    "winter": { "idle_bands": ["dawn", "midday"], "work_mult_percent": 80 },
                    "autumn": { "work_mult_percent": 120 }
                  }
                }
                """), "test:fisher");

        assertEquals(Set.of(DayClock.Band.DAWN, DayClock.Band.MIDDAY),
                o.row(Season.WINTER).idleBands());
        assertEquals(80, o.row(Season.WINTER).workMultPercent());
        assertEquals(Set.of(), o.row(Season.AUTUMN).idleBands());
        assertEquals(120, o.row(Season.AUTUMN).workMultPercent());
    }

    @Test
    void absentSeasonsResolveToTheNoOverrideDefault() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                { "seasons": { "winter": { "work_mult_percent": 80 } } }
                """), "test:role");
        assertEquals(SeasonOverrideRow.DEFAULT, o.row(Season.SPRING));
        assertEquals(SeasonOverrideRow.DEFAULT, o.row(Season.SUMMER));
        assertEquals(SeasonOverrideRow.DEFAULT, o.row(Season.AUTUMN));
        assertEquals(100, SeasonOverrideRow.DEFAULT.workMultPercent());
        assertTrue(SeasonOverrideRow.DEFAULT.idleBands().isEmpty());
    }

    @Test
    void missingOrWrongTypedSeasonsObjectDegradesToEmpty() {
        assertEquals(RoleSeasonOverrides.EMPTY,
                SeasonOverrideCodec.parse(json("{ \"role\": \"fisher\" }"), "test:role"));
        assertEquals(RoleSeasonOverrides.EMPTY,
                SeasonOverrideCodec.parse(json("{ \"seasons\": [1, 2] }"), "test:role"));
    }

    @Test
    void unknownSeasonKeyIsSkippedTheRestSurvives() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                {
                  "seasons": {
                    "wintre": { "work_mult_percent": 50 },
                    "fall":   { "work_mult_percent": 50 },
                    "winter": { "work_mult_percent": 80 }
                  }
                }
                """), "test:role");
        assertEquals(80, o.row(Season.WINTER).workMultPercent());
        assertEquals(100, o.row(Season.AUTUMN).workMultPercent());
        assertEquals(1, o.rows().size());
    }

    @Test
    void badBandNamesAreSkippedGoodOnesSurvive() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                {
                  "seasons": {
                    "winter": { "idle_bands": ["dawn", "elevenses", 7, "midday"] }
                  }
                }
                """), "test:role");
        assertEquals(Set.of(DayClock.Band.DAWN, DayClock.Band.MIDDAY),
                o.row(Season.WINTER).idleBands());
    }

    @Test
    void wrongTypedIdleBandsDegradesToNone() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                { "seasons": { "winter": { "idle_bands": "dawn" } } }
                """), "test:role");
        assertTrue(o.row(Season.WINTER).idleBands().isEmpty());
    }

    @Test
    void nonPositiveOrMistypedMultFallsBackTo100() {
        for (String bad : new String[] {"0", "-20", "\"lots\"", "true"}) {
            RoleSeasonOverrides o = SeasonOverrideCodec.parse(json(
                    "{ \"seasons\": { \"winter\": { \"work_mult_percent\": " + bad + " } } }"),
                    "test:role");
            assertEquals(100, o.row(Season.WINTER).workMultPercent(), "input: " + bad);
        }
    }

    @Test
    void nonObjectSeasonRowIsSkipped() {
        RoleSeasonOverrides o = SeasonOverrideCodec.parse(json("""
                { "seasons": { "winter": 80, "autumn": { "work_mult_percent": 120 } } }
                """), "test:role");
        assertEquals(100, o.row(Season.WINTER).workMultPercent());
        assertEquals(120, o.row(Season.AUTUMN).workMultPercent());
    }
}
