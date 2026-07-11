package com.newhaven.hearthfolk.role.cartographer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure JSON → {@link ChartTarget} parser for {@code data/hearthfolk/chart_targets/
 * <name>.json} (behaviors §3.8, spec §5.5). Minecraft-free so it unit-tests
 * without a server: it validates structure, id shape, and positive numbers, but
 * does not touch the structure/decoration registries — those are resolved (and a
 * missing tag omitted) at offer-build time in {@link SeaChartOffers}, exactly the
 * split {@link com.newhaven.hearthfolk.role.StockCodec} uses for item ids.
 *
 * <p>Explicit errors, never a crash (lane rule): a malformed file is logged and
 * skipped, returning empty.
 *
 * <pre>
 * {
 *   "order": 0,
 *   "structure_tag": "hearthfolk:chart_shipwrecks",
 *   "distance_tier": "near",
 *   "emerald_cost": 8,
 *   "decoration": "minecraft:red_x",
 *   "name": "item.hearthfolk.sea_chart.shipwreck",
 *   "search_chunks": 50,   // optional — defaults to the tier's radius
 *   "skip_known": true      // optional — defaults true
 * }
 * </pre>
 */
public final class ChartTargetCodec {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChartTargetCodec.class);

    /** A well-formed {@code namespace:path} id (namespace optional → minecraft). */
    private static final Pattern RESOURCE_ID =
            Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    private ChartTargetCodec() {}

    /**
     * Parse one chart-target file. {@code source} is a human-readable id used only
     * in log messages (e.g. {@code "hearthfolk:shipwreck"}).
     */
    public static Optional<ChartTarget> parse(JsonElement element, String source) {
        if (element == null || !element.isJsonObject()) {
            LOGGER.error("chart target {}: not a JSON object; skipping", source);
            return Optional.empty();
        }
        JsonObject root = element.getAsJsonObject();
        try {
            int order = optInt(root, "order", 0);
            String structureTag = requireId(root, "structure_tag");
            int emeraldCost = requireInt(root, "emerald_cost");
            String tierName = requireString(root, "distance_tier");
            DistanceTier tier = DistanceTier.byName(tierName).orElseThrow(
                    () -> new IllegalArgumentException("unknown distance_tier '" + tierName + "'"));
            int searchChunks = optInt(root, "search_chunks", tier.defaultSearchChunks());
            boolean skipKnown = optBool(root, "skip_known", true);
            String decoration = requireId(root, "decoration");
            String name = requireString(root, "name");
            return Optional.of(new ChartTarget(
                    order, structureTag, emeraldCost, tier, searchChunks, skipKnown, decoration, name));
        } catch (RuntimeException e) {
            LOGGER.error("chart target {}: invalid ({}); skipping", source, e.getMessage());
            return Optional.empty();
        }
    }

    private static String requireId(JsonObject root, String field) {
        String value = requireString(root, field);
        if (!RESOURCE_ID.matcher(value).matches()) {
            throw new IllegalArgumentException("'" + field + "' is not a valid id: '" + value + "'");
        }
        return value;
    }

    private static String requireString(JsonObject root, String field) {
        JsonElement e = root.get(field);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + field + "' must be a string");
        }
        return e.getAsString();
    }

    private static int requireInt(JsonObject root, String field) {
        JsonElement e = root.get(field);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("'" + field + "' must be a number");
        }
        return e.getAsInt();
    }

    private static int optInt(JsonObject root, String field, int fallback) {
        JsonElement e = root.get(field);
        if (e == null) {
            return fallback;
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("'" + field + "' must be a number");
        }
        return e.getAsInt();
    }

    private static boolean optBool(JsonObject root, String field, boolean fallback) {
        JsonElement e = root.get(field);
        if (e == null) {
            return fallback;
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("'" + field + "' must be a boolean");
        }
        return e.getAsBoolean();
    }
}
