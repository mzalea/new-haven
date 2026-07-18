package com.newhaven.foodeffects;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The pure parser for {@code data/foodeffects/food_effects.json}: turns the raw JSON into a
 * {@link FoodEntry} list with no Minecraft dependency, so the whole config surface unit-tests.
 *
 * <p>Tolerant by design — a single bad entry never fails the whole file. Malformed entries
 * (missing/invalid {@code item}, non-array top level, unparseable effect) are skipped rather
 * than thrown, mirroring the tempo config's "one typo never bricks world load" contract.
 * Resolution of an id to a real registry object happens later at apply time; here we only
 * check id <em>syntax</em> so bad data is dropped early.
 *
 * <p>Schema (each array element):
 * <pre>
 * {
 *   "item": "minecraft:apple",       // required, valid resource location
 *   "nutrition": 4,                    // optional int
 *   "saturation": 0.3,                 // optional float (saturation modifier)
 *   "effects": [
 *     { "effect": "minecraft:speed", "duration_ticks": 200, "amplifier": 0,
 *       "season_only": "spring",       // optional: applies only this season
 *       "season_exclude": "winter" }   // optional: skipped this season
 *   ]
 * }
 * </pre>
 */
public final class FoodEffectsData {

    private FoodEffectsData() {}

    /**
     * Parse the food-effects JSON. Returns an empty list for {@code null}/blank input or a
     * top-level value that is not a JSON array; skips any element that is not a well-formed entry.
     */
    public static List<FoodEntry> parse(String json) {
        List<FoodEntry> out = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return out;
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException ex) {
            return out; // unparseable JSON → treat as empty rather than crash load
        }
        if (root == null || !root.isJsonArray()) {
            return out;
        }
        JsonArray array = root.getAsJsonArray();
        for (JsonElement element : array) {
            FoodEntry entry = parseEntry(element);
            if (entry != null) {
                out.add(entry);
            }
        }
        return out;
    }

    /** Parse one entry, or {@code null} if it is missing/invalid its required {@code item} id. */
    private static FoodEntry parseEntry(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject obj = element.getAsJsonObject();
        String item = optString(obj, "item");
        if (item == null || !isValidResourceLocation(item)) {
            return null;
        }
        Optional<Integer> nutrition = optInt(obj, "nutrition");
        Optional<Float> saturation = optFloat(obj, "saturation");

        List<EffectSpec> effects = new ArrayList<>();
        if (obj.has("effects") && obj.get("effects").isJsonArray()) {
            for (JsonElement e : obj.getAsJsonArray("effects")) {
                EffectSpec spec = parseEffect(e);
                if (spec != null) {
                    effects.add(spec);
                }
            }
        }
        return new FoodEntry(item, nutrition, saturation, effects);
    }

    /** Parse one effect, or {@code null} if its required {@code effect} id is missing/invalid. */
    private static EffectSpec parseEffect(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject obj = element.getAsJsonObject();
        String effect = optString(obj, "effect");
        if (effect == null || !isValidResourceLocation(effect)) {
            return null;
        }
        int duration = optInt(obj, "duration_ticks").orElse(0);
        int amplifier = optInt(obj, "amplifier").orElse(0);
        Season only = Season.fromConfigName(optString(obj, "season_only"));
        Season exclude = Season.fromConfigName(optString(obj, "season_exclude"));
        return new EffectSpec(effect, Math.max(0, duration), Math.max(0, amplifier), only, exclude);
    }

    // --- primitive readers (all null/absent-tolerant) --------------------------------------

    private static String optString(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    private static Optional<Integer> optInt(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return Optional.empty();
        }
        try {
            return Optional.of(obj.get(key).getAsInt());
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private static Optional<Float> optFloat(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return Optional.empty();
        }
        try {
            return Optional.of(obj.get(key).getAsFloat());
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    /**
     * Syntactic resource-location check (namespace {@code [a-z0-9_.-]}, path {@code [a-z0-9_./-]},
     * at most one {@code ':'}). Kept pure so parsing needs no Minecraft {@code ResourceLocation}.
     */
    static boolean isValidResourceLocation(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        int colon = id.indexOf(':');
        if (colon != id.lastIndexOf(':')) {
            return false; // more than one ':'
        }
        String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = colon < 0 ? id : id.substring(colon + 1);
        if (namespace.isEmpty() || path.isEmpty()) {
            return false;
        }
        return namespace.chars().allMatch(FoodEffectsData::isNamespaceChar)
                && path.chars().allMatch(FoodEffectsData::isPathChar);
    }

    private static boolean isNamespaceChar(int c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-';
    }

    private static boolean isPathChar(int c) {
        return isNamespaceChar(c) || c == '/';
    }
}
