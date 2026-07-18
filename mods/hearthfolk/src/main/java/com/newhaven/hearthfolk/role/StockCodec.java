package com.newhaven.hearthfolk.role;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure JSON → {@link RoleStock} parser for {@code data/hearthfolk/stock_tables/
 * <role>.json} (behaviors note §4). Minecraft-free so it unit-tests without a
 * server: it validates structure, item-id format, and positive numbers, but
 * does not check the item registry — a well-formed id that names no real item
 * is caught (logged + skipped) later at offer-build time, where the registry
 * is available.
 *
 * <p>Explicit errors, never a crash (lane rule): a malformed row is logged and
 * skipped; a malformed section degrades to empty; the parse always returns a
 * usable {@link RoleStock}.
 *
 * <p>Row shape maps 1:1 onto {@link StockTable.Entry} to preserve the ported
 * economy exactly:
 * <pre>
 * { "item": "minecraft:wheat", "weight": 4, "batch_size": 4, "base_price": 1 }
 * </pre>
 * ({@code base_price} is the per-batch price; for {@code buys} rows the same
 * three numbers read as budget-share / crops-per-trade / emeralds-paid, exactly
 * as the ported {@code FarmerBuy} reused {@link StockTable}.)
 */
public final class StockCodec {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockCodec.class);

    /**
     * A well-formed {@code namespace:path} id (namespace optional, defaults to
     * minecraft), with an optional {@code #variant} potion suffix — the encoding
     * {@code StoreItems} uses to tell night-vision from water-breathing while
     * both stay the one {@code minecraft:potion} item (spec §5.3). Mirrors
     * vanilla {@code ResourceLocation}'s character rules so the parser stays
     * Minecraft-free and unit-testable — real item/potion existence is still
     * checked against the registry at offer-build time.
     */
    private static final Pattern ITEM_ID =
            Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+(?:#(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+)?");

    private StockCodec() {}

    /**
     * The loader keys tables by filename, not by the informational {@code role}
     * field — a file whose field disagrees with its name is an authoring error
     * about to feed the wrong villager. Returns the declared role when it is
     * present and differs from {@code fileKey}; an absent or non-string field is
     * not this check's business.
     */
    public static Optional<String> roleFieldMismatch(JsonObject root, String fileKey) {
        JsonElement role = root.get("role");
        if (role == null || !role.isJsonPrimitive() || !role.getAsJsonPrimitive().isString()) {
            return Optional.empty();
        }
        return role.getAsString().equals(fileKey) ? Optional.empty()
                : Optional.of(role.getAsString());
    }

    /**
     * Parse one role stock file. {@code source} is a human-readable id used only
     * in log messages (e.g. {@code "hearthfolk:farmer"}).
     */
    public static RoleStock parse(JsonObject root, String source) {
        List<StockTable.Entry> sells = parseEntries(root, "sells", source);
        List<StockTable.Entry> buys = parseEntries(root, "buys", source);
        Map<String, Double> seasonMult = parseSeasonMult(root, source);
        return new RoleStock(new StockTable(sells), new StockTable(buys), seasonMult);
    }

    private static List<StockTable.Entry> parseEntries(JsonObject root, String key, String source) {
        List<StockTable.Entry> out = new ArrayList<>();
        if (!root.has(key)) {
            return out; // section absent — a role may sell-only or buy-only
        }
        JsonElement section = root.get(key);
        if (!section.isJsonArray()) {
            LOGGER.error("stock table {}: '{}' must be an array; ignoring section", source, key);
            return out;
        }
        JsonArray rows = section.getAsJsonArray();
        Set<String> seenItems = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            StockTable.Entry entry = parseRow(rows.get(i), key, i, source);
            if (entry != null) {
                if (!seenItems.add(entry.itemId())) {
                    // Kept, not skipped: two rows for one item may one day be a
                    // real design; today it is almost certainly a copy-paste.
                    LOGGER.warn("stock table {}: {}[{}] repeats item '{}'; both rows will serve",
                            source, key, i, entry.itemId());
                }
                out.add(entry);
            }
        }
        return out;
    }

    private static StockTable.Entry parseRow(JsonElement element, String key, int index, String source) {
        if (!element.isJsonObject()) {
            LOGGER.error("stock table {}: {}[{}] is not an object; skipping row", source, key, index);
            return null;
        }
        JsonObject row = element.getAsJsonObject();
        try {
            String item = requireString(row, "item");
            if (!ITEM_ID.matcher(item).matches()) {
                LOGGER.error("stock table {}: {}[{}] item '{}' is not a valid id; skipping row",
                        source, key, index, item);
                return null;
            }
            int weight = requireInt(row, "weight");
            int batchSize = requireInt(row, "batch_size");
            int basePrice = requireInt(row, "base_price");
            // Entry's own constructor enforces non-blank id and positive numbers.
            return new StockTable.Entry(item, weight, batchSize, basePrice);
        } catch (RuntimeException e) {
            LOGGER.error("stock table {}: {}[{}] invalid ({}); skipping row",
                    source, key, index, e.getMessage());
            return null;
        }
    }

    private static Map<String, Double> parseSeasonMult(JsonObject root, String source) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (!root.has("season_mult")) {
            return out;
        }
        JsonElement element = root.get("season_mult");
        if (!element.isJsonObject()) {
            LOGGER.error("stock table {}: 'season_mult' must be an object; ignoring", source);
            return out;
        }
        for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
            try {
                double mult = e.getValue().getAsDouble();
                if (mult <= 0) {
                    throw new IllegalArgumentException("multiplier must be positive");
                }
                out.put(e.getKey(), mult);
            } catch (RuntimeException ex) {
                LOGGER.error("stock table {}: season_mult['{}'] invalid ({}); skipping",
                        source, e.getKey(), ex.getMessage());
            }
        }
        return out;
    }

    private static String requireString(JsonObject row, String field) {
        JsonElement e = row.get(field);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + field + "' must be a string");
        }
        return e.getAsString();
    }

    private static int requireInt(JsonObject row, String field) {
        JsonElement e = row.get(field);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("'" + field + "' must be a number");
        }
        return e.getAsInt();
    }
}
