package com.newhaven.hearthfolk.role.season;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure JSON → {@link RoleSeasonOverrides} parser for {@code data/hearthfolk/
 * season_overrides/<role>.json} (behaviors note §5). Minecraft-free so it
 * unit-tests without a server, same doctrine as {@code StockCodec}.
 *
 * <p>File shape — a file states only its exceptions from the no-override
 * default (no idle bands, 100%):
 * <pre>
 * {
 *   "role": "fisher",
 *   "seasons": {
 *     "winter": { "idle_bands": ["dawn", "midday"], "work_mult_percent": 80 }
 *   }
 * }
 * </pre>
 * Season keys are the lowercase {@link Season} names; {@code idle_bands}
 * entries are the lowercase {@link DayClock.Band} names. Both fields are
 * optional per season.
 *
 * <p>Explicit errors, never a crash (lane rule): a malformed season row, band
 * name, or multiplier is logged and skipped; the rest of the file survives and
 * the parse always returns a usable {@link RoleSeasonOverrides}.
 */
public final class SeasonOverrideCodec {

    private static final Logger LOGGER = LoggerFactory.getLogger(SeasonOverrideCodec.class);

    private SeasonOverrideCodec() {}

    /**
     * Parse one role's season-override file. {@code source} is a human-readable
     * id used only in log messages (e.g. {@code "hearthfolk:fisher"}).
     */
    public static RoleSeasonOverrides parse(JsonObject root, String source) {
        Map<Season, SeasonOverrideRow> rows = new EnumMap<>(Season.class);
        if (!root.has("seasons")) {
            LOGGER.warn("season overrides {}: no 'seasons' object; file has no effect", source);
            return RoleSeasonOverrides.EMPTY;
        }
        JsonElement seasons = root.get("seasons");
        if (!seasons.isJsonObject()) {
            LOGGER.error("season overrides {}: 'seasons' must be an object; ignoring file", source);
            return RoleSeasonOverrides.EMPTY;
        }
        for (Map.Entry<String, JsonElement> e : seasons.getAsJsonObject().entrySet()) {
            Season season = seasonFor(e.getKey(), source);
            if (season == null) {
                continue;
            }
            SeasonOverrideRow row = parseRow(e.getValue(), e.getKey(), source);
            if (row != null) {
                rows.put(season, row);
            }
        }
        return new RoleSeasonOverrides(rows);
    }

    private static Season seasonFor(String key, String source) {
        for (Season s : Season.values()) {
            if (s.name().toLowerCase(Locale.ROOT).equals(key)) {
                return s;
            }
        }
        LOGGER.error("season overrides {}: '{}' is not a season (want spring/summer/autumn/winter); skipping row",
                source, key);
        return null;
    }

    private static SeasonOverrideRow parseRow(JsonElement element, String seasonKey, String source) {
        if (!element.isJsonObject()) {
            LOGGER.error("season overrides {}: seasons['{}'] is not an object; skipping row",
                    source, seasonKey);
            return null;
        }
        JsonObject row = element.getAsJsonObject();
        Set<DayClock.Band> idleBands = parseIdleBands(row, seasonKey, source);
        int workMultPercent = parseWorkMult(row, seasonKey, source);
        return new SeasonOverrideRow(idleBands, workMultPercent);
    }

    private static Set<DayClock.Band> parseIdleBands(JsonObject row, String seasonKey, String source) {
        Set<DayClock.Band> out = EnumSet.noneOf(DayClock.Band.class);
        if (!row.has("idle_bands")) {
            return out;
        }
        JsonElement element = row.get("idle_bands");
        if (!element.isJsonArray()) {
            LOGGER.error("season overrides {}: seasons['{}'].idle_bands must be an array; ignoring",
                    source, seasonKey);
            return out;
        }
        JsonArray bands = element.getAsJsonArray();
        for (int i = 0; i < bands.size(); i++) {
            DayClock.Band band = bandFor(bands.get(i), seasonKey, i, source);
            if (band != null) {
                out.add(band);
            }
        }
        return out;
    }

    private static DayClock.Band bandFor(JsonElement element, String seasonKey, int index, String source) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String key = element.getAsString();
            for (DayClock.Band b : DayClock.Band.values()) {
                if (b.name().toLowerCase(Locale.ROOT).equals(key)) {
                    return b;
                }
            }
        }
        LOGGER.error("season overrides {}: seasons['{}'].idle_bands[{}] '{}' is not a schedule band "
                        + "(want dawn/morning/midday/afternoon/dusk/night); skipping band",
                source, seasonKey, index, element);
        return null;
    }

    private static int parseWorkMult(JsonObject row, String seasonKey, String source) {
        if (!row.has("work_mult_percent")) {
            return SeasonOverrideRow.DEFAULT.workMultPercent();
        }
        JsonElement element = row.get("work_mult_percent");
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            int percent = element.getAsInt();
            if (percent > 0) {
                return percent;
            }
        }
        LOGGER.error("season overrides {}: seasons['{}'].work_mult_percent '{}' must be a positive "
                        + "integer percent; using 100", source, seasonKey, element);
        return SeasonOverrideRow.DEFAULT.workMultPercent();
    }
}
