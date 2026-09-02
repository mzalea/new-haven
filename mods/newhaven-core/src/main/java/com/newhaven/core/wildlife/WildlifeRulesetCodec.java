package com.newhaven.core.wildlife;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure JSON → wildlife-ruleset parser for {@code data/newhaven_core/wildlife/*.json}. Minecraft-free
 * (GSON only) so it unit-tests without a server, same doctrine as {@code SeasonOverrideCodec}. Explicit
 * errors, never a crash: a malformed row/field is logged and skipped and the rest of the file survives.
 *
 * <p>Biome file shape:
 * <pre>
 * {
 *   "biome": "still_life:taiga_beach",
 *   "creature_probability": 0.1,
 *   "categories": {
 *     "creature": [ { "entity": "naturalist:crab", "weight": 22, "min": 1, "max": 2 } ],
 *     "water_ambient": [ ... ]
 *   }
 * }
 * </pre>
 * Category keys are lowercase {@code MobCategory} names. {@code defaults.json} has a flat tuning shape
 * (see {@link #parseDefaults}).
 */
public final class WildlifeRulesetCodec {

    private static final Logger LOGGER = LoggerFactory.getLogger(WildlifeRulesetCodec.class);

    /** Recognised category keys (lowercase MobCategory names New Haven governs). */
    private static final List<String> CATEGORIES =
            List.of("creature", "ambient", "water_ambient", "water_creature", "monster");

    private WildlifeRulesetCodec() {}

    /** Parse one biome file. {@code source} is a human-readable id used only in log messages. */
    public static BiomeRules parseBiome(JsonObject root, String source) {
        String biome = requireString(root, "biome", source);
        if (biome == null) {
            throw new IllegalArgumentException("missing 'biome'");
        }
        Float creatureProbability = optionalFloat(root, "creature_probability", source);
        CrowdCap crowdCap = parseCrowdCap(root, source);

        Map<String, List<SpawnEntry>> categories = new HashMap<>();
        JsonObject cats = optionalObject(root, "categories", source);
        if (cats != null) {
            for (String category : CATEGORIES) {
                if (cats.has(category)) {
                    categories.put(category, parseSpawnList(cats.get(category), biome, category, source));
                }
            }
            for (String key : cats.keySet()) {
                if (!CATEGORIES.contains(key)) {
                    LOGGER.error("wildlife {}: unknown category '{}' (want {}); skipping",
                            source, key, CATEGORIES);
                }
            }
        }
        return new BiomeRules(biome, creatureProbability, Map.copyOf(categories), crowdCap);
    }

    /**
     * Parse the optional {@code "crowd_cap": {"radius": N, "max": N}} block. Absent → {@code null} (the
     * biome inherits the global config default). A present-but-bad block is logged and dropped to
     * {@code null} rather than crashing the file.
     */
    private static CrowdCap parseCrowdCap(JsonObject root, String source) {
        JsonObject o = optionalObject(root, "crowd_cap", source);
        if (o == null) {
            return null;
        }
        int radius = optionalInt(o, "radius", 0, source);
        int max = optionalInt(o, "max", 0, source);
        if (radius <= 0 || max <= 0) {
            LOGGER.error("wildlife {}: crowd_cap needs radius>0 and max>0 (got {}/{}); ignoring", source, radius, max);
            return null;
        }
        return new CrowdCap(radius, max);
    }

    private static List<SpawnEntry> parseSpawnList(JsonElement element, String biome, String category,
                                                   String source) {
        List<SpawnEntry> out = new ArrayList<>();
        if (!element.isJsonArray()) {
            LOGGER.error("wildlife {}: categories.{} must be an array; treating as empty", source, category);
            return out;
        }
        JsonArray rows = element.getAsJsonArray();
        for (int i = 0; i < rows.size(); i++) {
            SpawnEntry entry = parseSpawnEntry(rows.get(i), category, i, source);
            if (entry != null) {
                out.add(entry);
            }
        }
        return out;
    }

    private static SpawnEntry parseSpawnEntry(JsonElement element, String category, int index, String source) {
        if (!element.isJsonObject()) {
            LOGGER.error("wildlife {}: {}[{}] is not an object; skipping", source, category, index);
            return null;
        }
        JsonObject row = element.getAsJsonObject();
        String entity = requireString(row, "entity", source);
        if (entity == null || !isEntityId(entity)) {
            LOGGER.error("wildlife {}: {}[{}] has no valid 'entity' id; skipping", source, category, index);
            return null;
        }
        int weight = optionalInt(row, "weight", 1, source);
        int min = optionalInt(row, "min", 1, source);
        int max = optionalInt(row, "max", Math.max(1, min), source);
        if (weight <= 0 || min <= 0 || max < min) {
            LOGGER.error("wildlife {}: {} '{}' has bad weight/min/max ({}/{}/{}); skipping",
                    source, category, entity, weight, min, max);
            return null;
        }
        return new SpawnEntry(entity, weight, min, max);
    }

    // ---- field helpers (null/graceful, mirror SeasonOverrideCodec) -------------------------------

    private static boolean isEntityId(String s) {
        return s.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    }

    private static String requireString(JsonObject o, String key, String source) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isString()) {
            return o.get(key).getAsString();
        }
        return null;
    }

    private static JsonObject optionalObject(JsonObject o, String key, String source) {
        if (o.has(key) && o.get(key).isJsonObject()) {
            return o.getAsJsonObject(key);
        }
        if (o.has(key)) {
            LOGGER.error("wildlife {}: '{}' must be an object; ignoring", source, key);
        }
        return null;
    }

    private static Float optionalFloat(JsonObject o, String key, String source) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber()) {
            return o.get(key).getAsFloat();
        }
        return null;
    }

    private static int optionalInt(JsonObject o, String key, int fallback, String source) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber()) {
            return o.get(key).getAsInt();
        }
        return fallback;
    }

    private static double optionalDouble(JsonObject o, String key, double fallback, String source) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber()) {
            return o.get(key).getAsDouble();
        }
        return fallback;
    }
}
