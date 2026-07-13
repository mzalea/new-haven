package com.newhaven.foodeffects;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Parser and runtime state for the catch-wrapper JSON configs. Loaded once at mod construction
 * from the classpath; installable directly in tests via the package-private {@code install*}
 * methods. Until loaded, falls back to the {@code default_cell} and zero crate probability so a
 * missing config never crashes world load.
 */
public final class CatchWrapperConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(CatchWrapperConfig.class);
    private static final String BIOME_MAP_PATH   = "/data/foodeffects/biome_cell_map.json";
    private static final String WRAPPER_CFG_PATH = "/data/foodeffects/catch_wrapper_config.json";

    private static volatile Map<String, BiomeCell> biomeCellMap = Map.of();
    private static volatile BiomeCell defaultCell = new BiomeCell("lake", "temperate");
    private static volatile Map<String, String>  cellTiers    = Map.of();
    private static volatile Map<String, Double>  crateWeights = Map.of();

    private CatchWrapperConfig() {}

    public static void loadFromClasspath() {
        String biomeCellJson = readClasspath(BIOME_MAP_PATH);
        if (biomeCellJson != null) {
            parseBiomeCellMap(biomeCellJson);
        }
        String wrapperCfgJson = readClasspath(WRAPPER_CFG_PATH);
        if (wrapperCfgJson != null) {
            parseWrapperConfig(wrapperCfgJson);
        }
        LOGGER.info("Catch Wrapper: loaded {} biome entries, {} cell tiers",
                biomeCellMap.size(), cellTiers.size());
    }

    /** Returns the {@link BiomeCell} for {@code biomeId}, or the default cell if not found. */
    public static BiomeCell cellForBiome(@Nullable String biomeId) {
        if (biomeId == null) {
            return defaultCell;
        }
        return biomeCellMap.getOrDefault(biomeId, defaultCell);
    }

    /**
     * Returns the lockbox-drop probability for {@code cell}. Falls back to the default cell's
     * tier, then to 0.0 so an unconfigured cell never crashes but also never drops.
     */
    public static double crateWeightForCell(BiomeCell cell) {
        String tier = cellTiers.get(cell.key());
        if (tier == null) {
            tier = cellTiers.get(defaultCell.key());
        }
        if (tier == null) {
            return 0.0;
        }
        return crateWeights.getOrDefault(tier, 0.0);
    }

    // package-private install methods for unit tests

    static void installBiomeCellMap(Map<String, BiomeCell> map, BiomeCell defCell) {
        biomeCellMap = Map.copyOf(map);
        defaultCell  = defCell;
    }

    static void installWrapperConfig(Map<String, String> tiers, Map<String, Double> weights) {
        cellTiers    = Map.copyOf(tiers);
        crateWeights = Map.copyOf(weights);
    }

    // --- parsers -------------------------------------------------------------------------

    private static void parseBiomeCellMap(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            Map<String, BiomeCell> map = new LinkedHashMap<>();
            if (root.has("entries") && root.get("entries").isJsonArray()) {
                for (JsonElement el : root.getAsJsonArray("entries")) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject obj = el.getAsJsonObject();
                    String biome = optString(obj, "biome");
                    String wc    = optString(obj, "water_class");
                    String cb    = optString(obj, "climate_band");
                    if (biome != null && wc != null && cb != null) {
                        map.put(biome, new BiomeCell(wc, cb));
                    }
                }
            }
            BiomeCell def = defaultCell;
            if (root.has("default_cell") && root.get("default_cell").isJsonObject()) {
                JsonObject dc = root.getAsJsonObject("default_cell");
                String wc = optString(dc, "water_class");
                String cb = optString(dc, "climate_band");
                if (wc != null && cb != null) {
                    def = new BiomeCell(wc, cb);
                }
            }
            installBiomeCellMap(map, def);
        } catch (Exception ex) {
            LOGGER.warn("Catch Wrapper: failed to parse {}; biome lookup will use default cell",
                    BIOME_MAP_PATH, ex);
        }
    }

    private static void parseWrapperConfig(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            Map<String, Double> weights = new LinkedHashMap<>();
            if (root.has("crate_weights") && root.get("crate_weights").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("crate_weights").entrySet()) {
                    try {
                        weights.put(e.getKey(), e.getValue().getAsDouble());
                    } catch (Exception ignored) {
                        // skip malformed weight entry
                    }
                }
            }
            Map<String, String> tiers = new LinkedHashMap<>();
            if (root.has("cell_crate_tiers") && root.get("cell_crate_tiers").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("cell_crate_tiers").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        tiers.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            }
            installWrapperConfig(tiers, weights);
        } catch (Exception ex) {
            LOGGER.warn("Catch Wrapper: failed to parse {}; lockbox will not drop",
                    WRAPPER_CFG_PATH, ex);
        }
    }

    // --- helpers -------------------------------------------------------------------------

    @Nullable
    private static String optString(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    @Nullable
    private static String readClasspath(String path) {
        try (InputStream in = CatchWrapperConfig.class.getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warn("Catch Wrapper: {} not found on classpath; running vanilla-neutral", path);
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            LOGGER.warn("Catch Wrapper: failed to read {}; running vanilla-neutral", path, ex);
            return null;
        }
    }
}
